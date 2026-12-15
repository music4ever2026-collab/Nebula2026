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
    private const val CATEGORY_MANIFEST = ".nebula-vault-categories-v1"
    private val VALID_CATEGORIES = setOf("images", "videos", "files")

    /**
     * Writes an updated vault as a separate SAF document.
     *
     * The original document is opened read-only and is never passed to an output API.
     * The caller must obtain [destination] from a fresh ACTION_CREATE_DOCUMENT flow.
     * The new document is read back, byte-compared and authenticated before success.
     * On failure only the newly-created destination is eligible for cleanup.
     *
     * This deliberately does not attempt in-place updates: SAF providers do not offer
     * consistent guarantees for truncation, seeking, atomic replacement or rollback.
     */
    @Throws(IOException::class)
    fun createNewVersionAndVerify(
        resolver: ContentResolver,
        original: Uri,
        destination: Uri,
        privateCacheDirectory: File,
        password: CharArray,
        sourceFiles: List<File>,
        categories: Map<String, String> = emptyMap()
    ) {
        require(original.scheme == ContentResolver.SCHEME_CONTENT) { "A SAF source URI is required" }
        require(destination.scheme == ContentResolver.SCHEME_CONTENT) { "A SAF destination URI is required" }
        requireDifferentDocuments(original, destination)

        require(password.isNotEmpty()) { "Password must not be empty" }
        require(privateCacheDirectory.isDirectory || privateCacheDirectory.mkdirs()) {
            "Private staging directory is unavailable"
        }

        // Authenticate a complete private snapshot of the original before creating a
        // new version. Merely checking that the SAF stream is readable is not sufficient:
        // a stale session or a wrong password must never produce a replacement candidate.
        val originalSnapshot = File.createTempFile("vault-original-", ".snapshot", privateCacheDirectory)
        try {
            val input = resolver.openInputStream(original)
                ?: throw IOException("The original Vault cannot be read")
            input.use { source ->
                FileOutputStream(originalSnapshot, false).use { target ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var total = 0L
                    try {
                        while (true) {
                            val count = source.read(buffer)
                            if (count < 0) break
                            require(count.toLong() <= NebulaVaultContainer.MAX_CONTAINER_BYTES - total) {
                                "Original Vault exceeds the 10 GiB limit"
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
            NebulaVaultContainer.verify(originalSnapshot, password)

            createFromFilesAndVerify(
                resolver = resolver,
                destination = destination,
                privateCacheDirectory = privateCacheDirectory,
                password = password,
                sourceFiles = sourceFiles,
                categories = categories,
                authenticateAfterWrite = true
            )
        } finally {
            originalSnapshot.delete()
        }
    }

    /**
     * Fail closed when source and destination resolve to the same SAF document.
     * For the same provider, document IDs are compared as well as URI strings.
     */
    private fun requireDifferentDocuments(original: Uri, destination: Uri) {
        require(original != destination && original.toString() != destination.toString()) {
            "The new Vault version must be a separate document"
        }
        if (original.authority == destination.authority) {
            val originalId = runCatching { DocumentsContract.getDocumentId(original) }.getOrNull()
            val destinationId = runCatching { DocumentsContract.getDocumentId(destination) }.getOrNull()
            require(originalId != null && destinationId != null) {
                "Cannot safely distinguish the original Vault from the new version"
            }
            require(originalId != destinationId) {
                "The new Vault version must not overwrite the original document"
            }
        }
    }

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
        sourceFiles: List<File>,
        categories: Map<String, String> = emptyMap(),
        authenticateAfterWrite: Boolean = true
    ) {
        require(destination.scheme == ContentResolver.SCHEME_CONTENT) { "A SAF content URI is required" }
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(privateCacheDirectory.isDirectory || privateCacheDirectory.mkdirs()) {
            "Private staging directory is unavailable"
        }

        require(sourceFiles.none { it.name == CATEGORY_MANIFEST }) { "Reserved Vault metadata filename is not allowed" }
        require(categories.values.all { it in VALID_CATEGORIES }) { "Unknown Vault category" }
        val manifestDirectory = File.createTempFile("vault-category-", ".work", privateCacheDirectory)
        require(manifestDirectory.delete() && manifestDirectory.mkdirs()) { "Cannot prepare Vault category metadata" }
        val manifest = File(manifestDirectory, CATEGORY_MANIFEST)
        val encryptedStage = File.createTempFile("vault-encrypted-", ".stage", privateCacheDirectory)
        val readBackStage = File.createTempFile("vault-readback-", ".stage", privateCacheDirectory)
        try {
            val encodedManifest = sourceFiles.mapNotNull { file ->
                val category = categories[file.name] ?: return@mapNotNull null
                val encodedName = android.util.Base64.encodeToString(file.name.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                "$encodedName\t$category"
            }
            manifest.writeText(encodedManifest.joinToString("\n"), Charsets.UTF_8)
            // The manifest is part of the encrypted ZIP payload and never exposed in the file list.
            require(encryptedStage.delete()) { "Cannot prepare private encrypted staging file" }
            NebulaVaultContainer.create(encryptedStage, sourceFiles + manifest, password)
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
            if (authenticateAfterWrite) {
                NebulaVaultContainer.verify(readBackStage, password)
            }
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
            manifestDirectory.deleteRecursively()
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
        val size: Long,
        val category: String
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

            // extract() authenticates AES-GCM while writing only to private staging.
            // It publishes nothing until the complete authenticated stream has been read.
            val contents = File(session, "contents")
            val privateWork = File(session, "restore-work")
            require(contents.mkdirs()) { "Cannot prepare private Vault contents" }
            require(privateWork.mkdirs()) { "Cannot prepare private Vault work area" }
            NebulaVaultContainer.extract(encrypted, contents, privateWork, password)

            val mimeMap = android.webkit.MimeTypeMap.getSingleton()
            val manifest = File(contents, CATEGORY_MANIFEST)
            val storedCategories = linkedMapOf<String, String>()
            if (manifest.isFile) {
                require(manifest.length() <= 1024L * 1024L) { "Vault category metadata is too large" }
                manifest.readLines(Charsets.UTF_8).forEach { line ->
                    if (line.isBlank()) return@forEach
                    val separator = line.lastIndexOf('\t')
                    require(separator > 0) { "Vault category metadata is malformed" }
                    val name = String(android.util.Base64.decode(line.substring(0, separator), android.util.Base64.NO_WRAP), Charsets.UTF_8)
                    val category = line.substring(separator + 1)
                    require(name.isNotBlank() && name == File(name).name && category in VALID_CATEGORIES) {
                        "Vault category metadata contains an invalid entry"
                    }
                    require(storedCategories.put(name, category) == null) { "Duplicate Vault category metadata entry" }
                }
                require(manifest.delete()) { "Cannot hide Vault category metadata" }
            }
            val files = contents.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }
                ?.map { file ->
                    val extension = file.extension.lowercase()
                    val mime = mimeMap.getMimeTypeFromExtension(extension) ?: "application/octet-stream"
                    val legacyCategory = when {
                        mime.startsWith("image/") -> "images"
                        mime.startsWith("video/") -> "videos"
                        else -> "files"
                    }
                    ExtractedFile(
                        name = file.name,
                        file = file,
                        mimeType = mime,
                        size = file.length(),
                        category = storedCategories[file.name] ?: legacyCategory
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
