package de.firetvstick2k2.nebulastream.vault

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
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
 * The header contains only format parameters, salt and nonce. This is intentionally
 * a small first milestone, not yet the final long-term container format.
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

    private val random = SecureRandom()

    @Throws(IOException::class)
    fun create(container: File, sourceFiles: List<File>, password: CharArray) {
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(sourceFiles.isNotEmpty()) { "At least one file is required" }
        require(!container.exists()) { "Container already exists; refusing to overwrite it" }
        val canonicalInputs = sourceFiles.map { source ->
            require(source.isFile && source.canRead()) { "Source is not a readable file" }
            source.canonicalFile
        }
        val names = canonicalInputs.map { it.name }
        require(names.toSet().size == names.size) { "Source filenames must be unique" }
        container.parentFile?.let { require(it.exists() || it.mkdirs()) { "Cannot create container directory" } }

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
        try {
            val cipher = newCipher(Cipher.ENCRYPT_MODE, key, nonce, header)
            FileOutputStream(container, false).use { fileOut ->
                fileOut.write(header)
                CipherOutputStream(BufferedOutputStream(fileOut), cipher).use { cipherOut ->
                    ZipOutputStream(cipherOut).use { zipOut ->
                        canonicalInputs.forEach { source ->
                            zipOut.putNextEntry(ZipEntry(source.name))
                            FileInputStream(source).use { input -> input.copyTo(zipOut, BUFFER_BYTES) }
                            zipOut.closeEntry()
                        }
                    }
                }
            }
        } catch (failure: Exception) {
            container.delete()
            throw failure
        } finally {
            key.fill(0)
            salt.fill(0)
            nonce.fill(0)
        }
    }

    /**
     * Authenticates the entire encrypted payload before writing any extracted file.
     * The second pass decrypts and extracts the already-authenticated ZIP stream.
     */
    @Throws(IOException::class)
    fun extract(container: File, destinationDirectory: File, password: CharArray) {
        require(password.isNotEmpty()) { "Password must not be empty" }
        require(container.isFile && container.canRead()) { "Container cannot be read" }
        require(!destinationDirectory.exists() || destinationDirectory.isDirectory) {
            "Destination must be a directory"
        }

        val header = readHeader(container)
        val salt = header.copyOfRange(13, 13 + SALT_BYTES)
        val nonce = header.copyOfRange(13 + SALT_BYTES, HEADER_BYTES)
        val iterations = ByteBuffer.wrap(header, 9, 4).order(ByteOrder.BIG_ENDIAN).int
        val key = deriveKey(password, salt, iterations)
        try {
            verifyPayload(container, header, key, nonce)
            if (!destinationDirectory.exists()) {
                require(destinationDirectory.mkdirs()) { "Cannot create destination directory" }
            }
            extractAuthenticatedPayload(container, header, destinationDirectory, key, nonce)
        } finally {
            key.fill(0)
            salt.fill(0)
            nonce.fill(0)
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
                while (decrypted.read(buffer) != -1) {
                    // Drain the stream so AES-GCM verifies its authentication tag before extraction.
                }
                buffer.fill(0)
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
        FileInputStream(container).use { raw ->
            skipFully(raw, HEADER_BYTES.toLong())
            CipherInputStream(BufferedInputStream(raw), cipher).use { decrypted ->
                ZipInputStream(BufferedInputStream(decrypted)).use { zip ->
                    val seen = HashSet<String>()
                    var count = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        count += 1
                        require(count <= MAX_ENTRIES) { "Container has too many entries" }
                        require(!entry.isDirectory) { "Directory entries are not supported in this prototype" }
                        val name = entry.name
                        require(name.isNotBlank() && name == File(name).name && name != "." && name != "..") {
                            "Unsafe or unsupported file path in container"
                        }
                        require(seen.add(name)) { "Duplicate filename in container" }
                        val output = File(destination, name)
                        require(output.canonicalFile.parentFile == destination.canonicalFile) {
                            "Entry would leave the destination directory"
                        }
                        require(!output.exists()) { "Refusing to overwrite an existing file: $name" }
                        FileOutputStream(output, false).use { fileOut ->
                            val buffer = ByteArray(BUFFER_BYTES)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                fileOut.write(buffer, 0, read)
                            }
                            buffer.fill(0)
                        }
                        zip.closeEntry()
                    }
                }
            }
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
