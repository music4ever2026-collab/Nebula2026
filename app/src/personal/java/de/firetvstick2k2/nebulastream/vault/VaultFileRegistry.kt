package de.firetvstick2k2.nebulastream.vault

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Encrypted index for the app-private Vault.
 *
 * The index is stored as immutable encrypted generations. A tiny pointer containing
 * only a random generation UUID is atomically replaced after the new generation has
 * been written, decrypted and validated. A failed write therefore leaves the previous
 * committed generation addressable. Old generations are retained for recovery.
 *
 * This class manages metadata only; it never imports, moves or deletes user files.
 */
internal class VaultFileRegistry(
    private val vaultDirectory: File,
    private val sessionKey: VaultCryptoStore.SessionKey
) {
    data class Entry(
        val id: String,
        val storageName: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val createdAtEpochMillis: Long
    )

    private val pointer = File(vaultDirectory, POINTER_NAME)

    init {
        check(vaultDirectory.exists() || vaultDirectory.mkdirs()) { "Vault directory unavailable" }
        check(vaultDirectory.isDirectory) { "Vault path is not a directory" }
    }

    @Synchronized
    fun list(): List<Entry> = readCommitted()

    @Synchronized
    fun register(displayName: String, mimeType: String, sizeBytes: Long): Entry {
        require(displayName.isNotBlank() && displayName.length <= MAX_TEXT_LENGTH)
        require(mimeType.isNotBlank() && mimeType.length <= MAX_TEXT_LENGTH)
        require(sizeBytes >= 0)
        val current = readCommitted()
        check(current.size < MAX_ENTRIES) { "Vault item limit reached" }
        val entry = Entry(
            id = UUID.randomUUID().toString(),
            storageName = UUID.randomUUID().toString() + FILE_SUFFIX,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            createdAtEpochMillis = System.currentTimeMillis()
        )
        writeCommitted(current + entry)
        return entry
    }

    @Synchronized
    fun remove(id: String): Entry? {
        val current = readCommitted()
        val removed = current.firstOrNull { it.id == id } ?: return null
        writeCommitted(current.filterNot { it.id == id })
        return removed
    }

    private fun readCommitted(): List<Entry> {
        if (!pointer.exists()) return emptyList()
        val generation = readPointer()
        val encrypted = File(vaultDirectory, generationFileName(generation))
        check(encrypted.isFile) { "Vault index generation is missing" }
        val plain = File(vaultDirectory, ".index-read-${UUID.randomUUID()}.tmp")
        return try {
            VaultCryptoStore.decryptFile(encrypted, plain, INDEX_AAD, sessionKey)
            decode(plain.readBytes())
        } finally {
            plain.delete()
        }
    }

    private fun writeCommitted(entries: List<Entry>) {
        val generation = UUID.randomUUID().toString()
        val encrypted = File(vaultDirectory, generationFileName(generation))
        val plain = File(vaultDirectory, ".index-write-$generation.tmp")
        val pointerTemp = File(vaultDirectory, ".pointer-$generation.tmp")
        try {
            plain.writeBytes(encode(entries))
            FileOutputStream(plain, true).use { it.fd.sync() }
            VaultCryptoStore.encryptFile(plain, encrypted, INDEX_AAD, sessionKey)

            // Verify the exact encrypted generation before making it current.
            val verify = File(vaultDirectory, ".index-verify-$generation.tmp")
            try {
                VaultCryptoStore.decryptFile(encrypted, verify, INDEX_AAD, sessionKey)
                check(decode(verify.readBytes()) == entries) { "Vault index verification failed" }
            } finally {
                verify.delete()
            }

            FileOutputStream(pointerTemp).use { output ->
                output.write((POINTER_MAGIC + "\n" + generation + "\n").toByteArray(Charsets.US_ASCII))
                output.fd.sync()
            }
            // Fail closed if the filesystem cannot atomically publish the new pointer.
            Files.move(
                pointerTemp.toPath(),
                pointer.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } catch (error: Throwable) {
            // If publication already succeeded, do not remove the committed generation.
            if (runCatching { readPointer() }.getOrNull() != generation) encrypted.delete()
            throw error
        } finally {
            plain.delete()
            pointerTemp.delete()
        }
    }

    private fun readPointer(): String {
        val lines = pointer.readLines(Charsets.US_ASCII)
        check(lines.size == 2 && lines[0] == POINTER_MAGIC) { "Invalid Vault index pointer" }
        val id = lines[1]
        check(runCatching { UUID.fromString(id) }.isSuccess) { "Invalid Vault index generation" }
        return id
    }

    private fun encode(entries: List<Entry>): ByteArray {
        require(entries.size <= MAX_ENTRIES)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(INDEX_MAGIC)
            out.writeInt(FORMAT_VERSION)
            out.writeInt(entries.size)
            entries.forEach { entry ->
                out.writeUTF(entry.id)
                out.writeUTF(entry.storageName)
                out.writeUTF(entry.displayName)
                out.writeUTF(entry.mimeType)
                out.writeLong(entry.sizeBytes)
                out.writeLong(entry.createdAtEpochMillis)
            }
        }
        return bytes.toByteArray()
    }

    private fun decode(bytes: ByteArray): List<Entry> {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            check(input.readInt() == INDEX_MAGIC) { "Invalid Vault index format" }
            check(input.readInt() == FORMAT_VERSION) { "Unsupported Vault index version" }
            val count = input.readInt()
            check(count in 0..MAX_ENTRIES) { "Invalid Vault index entry count" }
            val entries = ArrayList<Entry>(count)
            repeat(count) {
                val entry = Entry(
                    id = input.readUTF(),
                    storageName = input.readUTF(),
                    displayName = input.readUTF(),
                    mimeType = input.readUTF(),
                    sizeBytes = input.readLong(),
                    createdAtEpochMillis = input.readLong()
                )
                check(runCatching { UUID.fromString(entry.id) }.isSuccess)
                check(entry.storageName.endsWith(FILE_SUFFIX))
                check(runCatching { UUID.fromString(entry.storageName.removeSuffix(FILE_SUFFIX)) }.isSuccess)
                check(entry.displayName.isNotBlank() && entry.displayName.length <= MAX_TEXT_LENGTH)
                check(entry.mimeType.isNotBlank() && entry.mimeType.length <= MAX_TEXT_LENGTH)
                check(entry.sizeBytes >= 0 && entry.createdAtEpochMillis >= 0)
                entries += entry
            }
            check(input.available() == 0) { "Trailing Vault index data" }
            check(entries.map { it.id }.toSet().size == entries.size) { "Duplicate Vault item ID" }
            check(entries.map { it.storageName }.toSet().size == entries.size) { "Duplicate Vault storage name" }
            return entries
        }
    }

    private fun generationFileName(id: String) = "index-$id$FILE_SUFFIX"

    private companion object {
        const val POINTER_NAME = "index.current"
        const val POINTER_MAGIC = "NEBULA-VAULT-INDEX-POINTER-V1"
        const val INDEX_AAD = "NEBULA-VAULT-INDEX-V1"
        const val INDEX_MAGIC = 0x4E564952 // NVIR
        const val FORMAT_VERSION = 1
        const val MAX_ENTRIES = 10_000
        const val MAX_TEXT_LENGTH = 4_096
        const val FILE_SUFFIX = ".nvf"
    }
}
