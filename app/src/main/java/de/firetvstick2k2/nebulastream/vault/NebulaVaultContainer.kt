package de.firetvstick2k2.nebulastream.vault

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.UUID
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * First isolated NEBULA Vault container prototype.
 *
 * The complete ZIP stream (including filenames) is encrypted as one AES-GCM payload.
 * This intentionally small first milestone is not the final long-term container format.
 *
 * Files are streamed; no plaintext ZIP intermediate is created. This prototype uses
 * local File handles and is not yet a SAF/DocumentProvider storage implementation.
 */
object NebulaVaultContainer {
    private val MAGIC = byteArrayOf(0x4e, 0x46, 0x41, 0x55, 0x4c, 0x54, 0x30, 0x31) // NFAULT01
    private const val VERSION = 1
    private const val ITERATIONS = 310_000
    private const val MIN_ITERATIONS = 100_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val HEADER_BYTES = 8 + 1 + 4 + SALT_BYTES + NONCE_BYTES
    private const val BUFFER_BYTES = 64 * 1024
    private const val MAX_ENTRIES = 100_000
    /** Hard ceiling for one container and its total restored plaintext: 10 GiB. */
    const val MAX_CONTAINER_BYTES: Long = 10L * 1024L * 1024L * 1024L
    private const val MAX_TOTAL_PLAINTEXT_BYTES = MAX_CONTAINER_BYTES

    private val random = SecureRandom()

    @Throws(IOException::class)
    fun create(container: File, sourceFiles: List<File>, password: CharArray) {
        require(password.isNotEmpty()) { "Password must not be empty" }
        val canonicalInputs = sourceFiles.map { source ->
            require(source.isFile && source.canRead()) { "Source is not a readable file" }
            source.canonicalFile
        }
        val names = canonicalInputs.map { it.name }
        require(names.toSet().size == names.size) { "Source filenames must be unique" }
        canonicalInputs.fold(0L) { total, source ->
            val size = source.length()
            require(size <= MAX_TOTAL_PLAINTEXT_BYTES - total) {
                "Container content exceeds the 10 GiB limit"
            }
            total + size
        }

        container.parentFile?.let { parent ->
            require(parent.exists() || parent.mkdirs()) { "Cannot create container directory" }
            require(parent.isDirectory) { "Container parent is not a directory" }
        }

        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN).apply {
            put(MAGIC)
            put(VERSION.toByte())
            putInt(ITERATIONS)
            put(salt)
            put(nonce)
        }.array()

        val key = deriveKey(password, salt, ITERATIONS)
        var createdByThisCall = false
        try {
            // createNewFile is an exclusive create: never truncate a file that appeared
            // after an earlier existence check or that belongs to another operation.
            require(container.createNewFile()) { "Container already exists; refusing to overwrite it" }
            createdByThisCall = true

            val cipher = newCipher(Cipher.ENCRYPT_MODE, key, nonce, header)
            val copiedPlaintext = longArrayOf(0L)
            FileOutputStream(container, false).use { fileOut ->
                fileOut.write(header)
                ZipOutputStream(CipherOutputStream(BufferedOutputStream(fileOut), cipher)).use { zipOut ->
                    canonicalInputs.forEach { source ->
                        zipOut.putNextEntry(ZipEntry(source.name))
                        FileInputStream(source).use { input ->
                            copyLimited(input, zipOut, copiedPlaintext, MAX_TOTAL_PLAINTEXT_BYTES,
                                "Container content exceeds the 10 GiB limit")
                        }
                        zipOut.closeEntry()
                    }
                }
            }
            require(container.length() <= MAX_CONTAINER_BYTES) {
                "Encrypted container exceeds the 10 GiB limit"
            }
        } catch (failure: Throwable) {
            if (createdByThisCall) container.delete()
            throw failure
        } finally {
            key.fill(0)
            salt.fill(0)
            nonce.fill(0)
        }
    }

    /** Authenticates a container without extracting or writing plaintext. */
    @Throws(IOException::class)
    fun verify(container: File, password: CharArray) {
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(container.isFile && container.canRead()) { "Container cannot be read" }
        val containerLength = container.length()
        require(containerLength in (HEADER_BYTES + 17L)..MAX_CONTAINER_BYTES) {
            "Container size is invalid: $containerLength bytes"
        }
        val header = readHeader(container)
        val salt = header.copyOfRange(13, 13 + SALT_BYTES)
        val nonce = header.copyOfRange(13 + SALT_BYTES, HEADER_BYTES)
        val iterations = ByteBuffer.wrap(header, 9, 4).order(ByteOrder.BIG_ENDIAN).int
        val key = deriveKey(password, salt, iterations)
        try {
            verifyPayload(container, header, key, nonce)
        } finally {
            key.fill(0)
            salt.fill(0)
            nonce.fill(0)
        }
    }

    /**
     * Restores through an app-private work directory. The encrypted input is snapshotted
     * once, and all authentication, validation and extraction passes use that same copy.
     * Plaintext is staged privately and published only after the complete payload succeeds.
     *
     * The caller must supply an app-private directory (for example cacheDir or
     * noBackupFilesDir), never shared/external storage.
     */
    @Throws(IOException::class)
    fun extract(
        container: File,
        destinationDirectory: File,
        privateWorkDirectory: File,
        password: CharArray
    ) {
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(container.isFile && container.canRead()) { "Container cannot be read" }
        require(!destinationDirectory.exists() || destinationDirectory.isDirectory) {
            "Destination must be a directory"
        }
        val privateRoot = privateWorkDirectory.canonicalFile
        val destinationRoot = destinationDirectory.canonicalFile
        val privatePath = privateRoot.toPath()
        val destinationPath = destinationRoot.toPath()
        require(
            privatePath != destinationPath &&
                !privatePath.startsWith(destinationPath) &&
                !destinationPath.startsWith(privatePath)
        ) {
            "Private work directory and destination must not contain one another"
        }
        if (!privateWorkDirectory.exists()) {
            require(privateWorkDirectory.mkdirs()) { "Cannot create private work directory" }
        }
        require(privateWorkDirectory.isDirectory && privateWorkDirectory.canWrite()) {
            "Private work directory is not writable"
        }

        val work = Files.createTempDirectory(privateWorkDirectory.toPath(), "nebula-vault-").toFile()
        try {
            val snapshot = File(work, "container.snapshot")
            val staged = File(work, "restored").apply {
                require(mkdirs()) { "Cannot create private extraction staging directory" }
            }
            // Snapshot encrypted bytes once; every later pass uses this exact file.
            FileInputStream(container).use { input ->
                FileOutputStream(snapshot).use { output ->
                    copyLimited(input, output, longArrayOf(0L), MAX_CONTAINER_BYTES,
                        "Encrypted container exceeds the 10 GiB limit")
                }
            }
            require(snapshot.length() > HEADER_BYTES + 16L) { "Container is too small or incomplete" }
            val header = readHeader(snapshot)
            val salt = header.copyOfRange(13, 13 + SALT_BYTES)
            val nonce = header.copyOfRange(13 + SALT_BYTES, HEADER_BYTES)
            val iterations = ByteBuffer.wrap(header, 9, 4).order(ByteOrder.BIG_ENDIAN).int
            val key = deriveKey(password, salt, iterations)
            try {
                // Authenticate the complete ciphertext first. ZIP readers may stop at the
                // central directory before CipherInputStream reaches the GCM tag, so this
                // dedicated pass is required before any plaintext can be published.
                verifyPayload(snapshot, header, key, nonce)
                // Entry/path/duplicate validation is performed while writing only to private staging.
                extractAuthenticatedPayload(snapshot, header, staged, key, nonce)
                publishStagedFiles(staged, destinationDirectory)
            } finally {
                key.fill(0)
                salt.fill(0)
                nonce.fill(0)
            }
        } finally {
            // Best-effort cleanup; the JVM/filesystem cannot promise secure erasure.
            work.deleteRecursively()
        }
    }

    /**
     * Copies staged data to temporary siblings and publishes with no-replace moves.
     * On failure, this operation's temporary and already-published files are rolled back
     * on a best-effort basis.
     */
    private fun publishStagedFiles(staging: File, destination: File) {
        val files = staging.listFiles()?.sortedBy { it.name }
            ?: throw IOException("Cannot list staged files")
        if (!destination.exists()) {
            require(destination.mkdirs()) { "Cannot create destination directory" }
        }
        require(destination.isDirectory && destination.canWrite()) {
            "Destination directory is not writable"
        }
        val temporaryFiles = mutableListOf<File>()
        val publishedFiles = mutableListOf<File>()
        try {
            files.forEach { stagedFile ->
                require(stagedFile.isFile) { "Unexpected non-file in staging directory" }
                val target = File(destination, stagedFile.name)
                require(!target.exists()) {
                    "Refusing to overwrite an existing file: ${stagedFile.name}"
                }
                val temporary = File(destination, ".nfault-${UUID.randomUUID()}.tmp")
                require(temporary.createNewFile()) { "Cannot create destination staging file" }
                temporaryFiles += temporary
                FileInputStream(stagedFile).use { input ->
                    FileOutputStream(temporary).use { output ->
                        input.copyTo(output, BUFFER_BYTES)
                        output.fd.sync()
                    }
                }
                require(temporary.length() == stagedFile.length()) {
                    "Destination verification failed: ${stagedFile.name}"
                }
                // No REPLACE_EXISTING: a concurrent file creation must fail closed.
                Files.move(temporary.toPath(), target.toPath())
                temporaryFiles.remove(temporary)
                publishedFiles += target
            }
        } catch (failure: Throwable) {
            temporaryFiles.forEach { it.delete() }
            publishedFiles.forEach { it.delete() }
            throw failure
        }
    }

    private fun readHeader(container: File): ByteArray {
        require(container.length() > HEADER_BYTES + 16L) { "Container is too small or incomplete" }
        val header = ByteArray(HEADER_BYTES)
        FileInputStream(container).use { input ->
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) throw IOException("Truncated container header")
                offset += count
            }
        }
        val input = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(MAGIC.size).also(input::get)
        require(magic.contentEquals(MAGIC)) { "Not a NEBULA Vault container" }
        require((input.get().toInt() and 0xff) == VERSION) { "Unsupported container version" }
        val iterations = input.int
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Invalid password derivation parameters" }
        return header
    }

    private fun verifyPayload(container: File, header: ByteArray, key: ByteArray, nonce: ByteArray) {
        val cipher = newCipher(Cipher.DECRYPT_MODE, key, nonce, header)
        FileInputStream(container).use { raw ->
            skipFully(raw, HEADER_BYTES.toLong())
            CipherInputStream(BufferedInputStream(raw), cipher).use { decrypted ->
                val buffer = ByteArray(BUFFER_BYTES)
                try {
                    while (decrypted.read(buffer) != -1) {
                        // Drain the stream so AES-GCM verifies its authentication tag.
                    }
                } finally {
                    buffer.fill(0)
                }
            }
        }
    }

    private fun validateEntriesBeforeWriting(
        container: File,
        header: ByteArray,
        destination: File,
        key: ByteArray,
        nonce: ByteArray
    ) {
        val cipher = newCipher(Cipher.DECRYPT_MODE, key, nonce, header)
        FileInputStream(container).use { raw ->
            skipFully(raw, HEADER_BYTES.toLong())
            ZipInputStream(CipherInputStream(BufferedInputStream(raw), cipher)).use { zip ->
                val seen = HashSet<String>()
                var count = 0
                var totalPlaintext = 0L
                val buffer = ByteArray(BUFFER_BYTES)
                try {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count += 1
                    require(count <= MAX_ENTRIES) { "Container has too many entries" }
                    val name = entry.name
                    require(isSafeFlatName(name)) { "Unsafe or unsupported file path in container" }
                    require(seen.add(name)) { "Duplicate filename in container" }
                    require(!File(destination, name).exists()) {
                        "Refusing to overwrite an existing file: $name"
                    }
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        require(read.toLong() <= MAX_TOTAL_PLAINTEXT_BYTES - totalPlaintext) {
                            "Restored content exceeds the 10 GiB limit"
                        }
                        totalPlaintext += read
                    }
                    zip.closeEntry()
                }
                } finally {
                    buffer.fill(0)
                }
            }
        }
    }

    private fun extractAuthenticatedPayload(
        container: File,
        header: ByteArray,
        destination: File,
        key: ByteArray,
        nonce: ByteArray
    ) {
        val cipher = newCipher(Cipher.DECRYPT_MODE, key, nonce, header)
        val createdFiles = mutableListOf<File>()
        var totalPlaintext = 0L
        val seenNames = HashSet<String>()
        var entryCount = 0
        try {
            FileInputStream(container).use { raw ->
                skipFully(raw, HEADER_BYTES.toLong())
                ZipInputStream(CipherInputStream(BufferedInputStream(raw), cipher)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entryCount += 1
                        require(entryCount <= MAX_ENTRIES) { "Container has too many entries" }
                        val name = entry.name
                        require(isSafeFlatName(name)) { "Unsafe or unsupported file path in container" }
                        require(seenNames.add(name)) { "Duplicate filename in container" }
                        val output = File(destination, name)
                        require(output.canonicalFile.parentFile == destination.canonicalFile) {
                            "Entry would leave the destination directory"
                        }
                        require(output.createNewFile()) {
                            "Refusing to overwrite an existing file: $name"
                        }
                        createdFiles += output
                        FileOutputStream(output, false).use { fileOut ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            try {
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read < 0) break
                                    require(read.toLong() <= MAX_TOTAL_PLAINTEXT_BYTES - totalPlaintext) {
                                        "Restored content exceeds the 10 GiB limit"
                                    }
                                    totalPlaintext += read
                                    fileOut.write(buffer, 0, read)
                                }
                            } finally {
                                buffer.fill(0)
                            }
                        }
                        zip.closeEntry()
                    }
                }
            }
        } catch (failure: Throwable) {
            createdFiles.forEach { it.delete() }
            throw failure
        }
    }

    private fun isSafeFlatName(name: String): Boolean =
        name.isNotBlank() &&
            name != "." &&
            name != ".." &&
            !name.contains('/') &&
            !name.contains('\\') &&
            !name.contains('\u0000')

    private fun copyLimited(
        input: InputStream,
        output: OutputStream,
        counter: LongArray,
        limit: Long,
        errorMessage: String
    ) {
        val buffer = ByteArray(BUFFER_BYTES)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                require(read.toLong() <= limit - counter[0]) { errorMessage }
                output.write(buffer, 0, read)
                counter[0] += read
            }
        } finally {
            buffer.fill(0)
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun newCipher(mode: Int, key: ByteArray, nonce: ByteArray, aad: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(aad)
        }

    private fun skipFully(input: FileInputStream, byteCount: Long) {
        var remaining = byteCount
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped <= 0) {
                if (input.read() < 0) throw IOException("Truncated container")
                remaining -= 1
            } else {
                remaining -= skipped
            }
        }
    }
}
