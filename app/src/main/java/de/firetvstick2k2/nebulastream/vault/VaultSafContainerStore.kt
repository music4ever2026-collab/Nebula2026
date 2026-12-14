package de.firetvstick2k2.nebulastream.vault

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * SAF bridge for encrypted .nfault documents.
 * Only ciphertext is staged in the app cache. The completed document is read back,
 * compared byte-for-byte, and authenticated before the operation succeeds.
 * Call from an IO dispatcher.
 */
object VaultSafContainerStore {
    private const val BUFFER_SIZE = 64 * 1024

    @Throws(IOException::class)
    fun createEmptyAndVerify(
        resolver: ContentResolver,
        destination: Uri,
        privateCacheDirectory: File,
        password: CharArray
    ) = createFromFilesAndVerify(resolver, destination, privateCacheDirectory, password, emptyList())

    @Throws(IOException::class)
    fun createFromFilesAndVerify(
        resolver: ContentResolver,
        destination: Uri,
        privateCacheDirectory: File,
        password: CharArray,
        sourceFiles: List<File>
    ) {
        require(destination.scheme == ContentResolver.SCHEME_CONTENT) { "A SAF content URI is required" }
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(privateCacheDirectory.isDirectory || privateCacheDirectory.mkdirs()) {
            "Private staging directory is unavailable"
        }

        val encryptedStage = File.createTempFile("vault-encrypted-", ".stage", privateCacheDirectory)
        val readBackStage = File.createTempFile("vault-readback-", ".stage", privateCacheDirectory)
        try {
            // Container creation requires a path that does not exist yet.
            require(encryptedStage.delete()) { "Cannot prepare private encrypted staging file" }
            NebulaVaultContainer.create(encryptedStage, sourceFiles, password)
            val expectedLength = encryptedStage.length()
            require(expectedLength in 58L..NebulaVaultContainer.MAX_CONTAINER_BYTES) {
                "Locally generated container has invalid size: $expectedLength bytes"
            }

            val output = resolver.openOutputStream(destination, "wt")
                ?: throw IOException("The selected storage provider cannot write this document")
            output.use { target ->
                FileInputStream(encryptedStage).use { input -> input.copyTo(target, BUFFER_SIZE) }
                target.flush()
            }

            val input = resolver.openInputStream(destination)
                ?: throw IOException("The selected storage provider cannot read the created document")
            input.use { source ->
                FileOutputStream(readBackStage, false).use { target ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var total = 0L
                    try {
                        while (true) {
                            val count = source.read(buffer)
                            if (count < 0) break
                            require(count.toLong() <= NebulaVaultContainer.MAX_CONTAINER_BYTES - total) {
                                "Read-back document exceeds the 10 GiB limit"
                            }
                            target.write(buffer, 0, count)
                            total += count
                        }
                        target.fd.sync()
                    } finally {
                        buffer.fill(0)
                    }
                }
            }

            val actualLength = readBackStage.length()
            require(expectedLength == actualLength) {
                "Storage read-back size mismatch: expected $expectedLength bytes, received $actualLength bytes"
            }
            require(sha256(encryptedStage).contentEquals(sha256(readBackStage))) {
                "Storage read-back checksum mismatch"
            }
            NebulaVaultContainer.verify(readBackStage, password)
        } catch (failure: Throwable) {
            try {
                DocumentsContract.deleteDocument(resolver, destination)
            } catch (_: Exception) {
                // Some providers cannot delete. The incomplete document must never be registered.
            }
            throw failure
        } finally {
            encryptedStage.delete()
            readBackStage.delete()
        }
    }


    data class OpenedVault(
        val sessionDirectory: File,
        val files: List<ExtractedFile>
    )

    data class ExtractedFile(
        val name: String,
        val file: File,
        val mimeType: String,
        val size: Long
    )

    /**
     * Copies an encrypted SAF document into app-private cache, authenticates it,
     * and extracts only after AES-GCM verification. The returned session directory
     * contains plaintext and must be deleted when the Vault view closes.
     */
    @Throws(IOException::class)
    fun openAndExtract(
        resolver: ContentResolver,
        source: Uri,
        privateCacheDirectory: File,
        password: CharArray
    ): OpenedVault {
        require(source.scheme == ContentResolver.SCHEME_CONTENT) { "A SAF content URI is required" }
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(privateCacheDirectory.isDirectory || privateCacheDirectory.mkdirs()) {
            "Private staging directory is unavailable"
        }

        val session = File.createTempFile("nebula-vault-session-", ".work", privateCacheDirectory)
        require(session.delete() && session.mkdirs()) { "Cannot create private Vault session" }
        try {
            val encrypted = File(session, "container.nfault")
            val input = resolver.openInputStream(source)
                ?: throw IOException("The selected Vault cannot be read")
            input.use { stream ->
                FileOutputStream(encrypted, false).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var total = 0L
                    try {
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            require(count.toLong() <= NebulaVaultContainer.MAX_CONTAINER_BYTES - total) {
                                "Encrypted container exceeds the 10 GiB limit"
                            }
                            output.write(buffer, 0, count)
                            total += count
                        }
                        output.fd.sync()
                    } finally {
                        buffer.fill(0)
                    }
                }
            }

            // Authenticate the complete encrypted payload before any plaintext is published.
            NebulaVaultContainer.verify(encrypted, password)
            val contents = File(session, "contents")
            val privateWork = File(session, "restore-work")
            require(contents.mkdirs()) { "Cannot prepare private Vault contents" }
            require(privateWork.mkdirs()) { "Cannot prepare private Vault work area" }
            NebulaVaultContainer.extract(encrypted, contents, privateWork, password)

            val mimeMap = android.webkit.MimeTypeMap.getSingleton()
            val files = contents.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }
                ?.map { file ->
                    val extension = file.extension.lowercase()
                    ExtractedFile(
                        name = file.name,
                        file = file,
                        mimeType = mimeMap.getMimeTypeFromExtension(extension) ?: "application/octet-stream",
                        size = file.length()
                    )
                } ?: emptyList()
            return OpenedVault(session, files)
        } catch (failure: Throwable) {
            session.deleteRecursively()
            throw failure
        }
    }

    private fun sha256(file: File): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            try {
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            } finally {
                buffer.fill(0)
            }
        }
        return digest.digest()
    }
}
