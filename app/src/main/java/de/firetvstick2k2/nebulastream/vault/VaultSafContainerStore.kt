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
            NebulaVaultContainer.create(encryptedStage, emptyList(), password)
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
