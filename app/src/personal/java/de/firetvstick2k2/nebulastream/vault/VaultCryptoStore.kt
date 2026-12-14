package de.firetvstick2k2.nebulastream.vault

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-wrapped random vault key and authenticated per-file AES-256-GCM.
 * File format: NVF1 magic (4 bytes), nonce (12 bytes), ciphertext and GCM tag.
 * Decrypted output is staged and published only after GCM authentication succeeds.
 */
internal object VaultCryptoStore {
    private const val MAGIC = 0x4E564631
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val ITERATIONS = 310_000
    private const val BUFFER_SIZE = 64 * 1024

    data class KeyMaterial(val salt: ByteArray, val wrappedKey: ByteArray)
    class SessionKey internal constructor(internal val bytes: ByteArray) : AutoCloseable {
        override fun close() { bytes.fill(0) }
    }

    fun create(password: CharArray): Pair<KeyMaterial, SessionKey> {
        require(password.isNotEmpty())
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val dataKey = ByteArray(KEY_BITS / 8).also { SecureRandom().nextBytes(it) }
        val wrappingKey = derive(password, salt)
        return try {
            val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD("NEBULA-VAULT-KEY-V1".toByteArray(Charsets.UTF_8))
            KeyMaterial(salt, nonce + cipher.doFinal(dataKey)) to SessionKey(dataKey)
        } catch (error: Throwable) {
            dataKey.fill(0)
            throw error
        } finally { wrappingKey.fill(0) }
    }

    fun unlock(password: CharArray, material: KeyMaterial): SessionKey {
        require(material.salt.size == SALT_BYTES)
        require(material.wrappedKey.size == NONCE_BYTES + 32 + TAG_BITS / 8)
        val wrappingKey = derive(password, material.salt)
        return try {
            val nonce = material.wrappedKey.copyOfRange(0, NONCE_BYTES)
            val encrypted = material.wrappedKey.copyOfRange(NONCE_BYTES, material.wrappedKey.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD("NEBULA-VAULT-KEY-V1".toByteArray(Charsets.UTF_8))
            SessionKey(cipher.doFinal(encrypted))
        } catch (error: AEADBadTagException) {
            throw SecurityException("Incorrect password or damaged vault key", error)
        } finally { wrappingKey.fill(0) }
    }

    fun encryptFile(source: File, encryptedStage: File, originalName: String, key: SessionKey) {
        require(source.isFile && source.canonicalFile != encryptedStage.canonicalFile)
        encryptedStage.parentFile?.mkdirs()
        val temp = File(encryptedStage.parentFile, encryptedStage.name + ".partial")
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.bytes, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(fileAad(originalName))
            FileInputStream(source).use { input ->
                FileOutputStream(temp).use { output ->
                    output.write(byteArrayOf((MAGIC ushr 24).toByte(), (MAGIC ushr 16).toByte(), (MAGIC ushr 8).toByte(), MAGIC.toByte()))
                    output.write(nonce)
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        cipher.update(buffer, 0, count)?.let(output::write)
                    }
                    output.write(cipher.doFinal())
                    output.fd.sync()
                    buffer.fill(0)
                }
            }
            if (encryptedStage.exists()) check(encryptedStage.delete())
            check(temp.renameTo(encryptedStage))
        } catch (error: Throwable) {
            temp.delete(); encryptedStage.delete(); throw error
        }
    }

    fun decryptFile(encryptedFile: File, plaintextStage: File, originalName: String, key: SessionKey) {
        require(encryptedFile.isFile)
        plaintextStage.parentFile?.mkdirs()
        val temp = File(plaintextStage.parentFile, plaintextStage.name + ".partial")
        try {
            FileInputStream(encryptedFile).use { input ->
                val header = ByteArray(4)
                check(input.read(header) == 4) { "Truncated vault file" }
                val magic = ((header[0].toInt() and 255) shl 24) or ((header[1].toInt() and 255) shl 16) or
                    ((header[2].toInt() and 255) shl 8) or (header[3].toInt() and 255)
                check(magic == MAGIC) { "Unsupported vault file format" }
                val nonce = ByteArray(NONCE_BYTES)
                var offset = 0
                while (offset < nonce.size) {
                    val count = input.read(nonce, offset, nonce.size - offset)
                    check(count > 0) { "Truncated vault nonce" }
                    offset += count
                }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key.bytes, "AES"), GCMParameterSpec(TAG_BITS, nonce))
                cipher.updateAAD(fileAad(originalName))
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        cipher.update(buffer, 0, count)?.let(output::write)
                    }
                    // doFinal validates the GCM tag. Never publish before this succeeds.
                    output.write(cipher.doFinal())
                    output.fd.sync()
                    buffer.fill(0)
                }
            }
            if (plaintextStage.exists()) check(plaintextStage.delete())
            check(temp.renameTo(plaintextStage))
        } catch (error: Throwable) {
            temp.delete(); plaintextStage.delete(); throw error
        }
    }

    private fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_BITS)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun fileAad(name: String) = ("NEBULA-VAULT-FILE-V1\u0000" + name).toByteArray(Charsets.UTF_8)
}
