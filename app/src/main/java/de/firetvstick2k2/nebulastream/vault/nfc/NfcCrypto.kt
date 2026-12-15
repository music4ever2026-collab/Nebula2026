package de.firetvstick2k2.nebulastream.vault.nfc

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic building blocks for the new NFC format.
 *
 * This class is deliberately independent of the Explorer archive implementation.
 * Callers own and must clear returned key material when it is no longer needed.
 */
internal object NfcCrypto {
    const val SALT_BYTES = 16
    const val KEY_BYTES = 32
    const val NONCE_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val ARGON2_MEMORY_KIB = 64 * 1024
    const val ARGON2_ITERATIONS = 3
    const val ARGON2_PARALLELISM = 1

    private val random = SecureRandom()

    data class SealedPayload(
        val nonce: ByteArray,
        val ciphertextAndTag: ByteArray
    )

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    fun deriveKey(password: CharArray, salt: ByteArray): ByteArray {
        require(password.isNotEmpty()) { "Das Passwort darf nicht leer sein." }
        require(salt.size == SALT_BYTES) { "Ungültige NFC-Salt-Länge." }

        val encoded = StandardCharsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .encode(CharBuffer.wrap(password))
        val passwordBytes = ByteArray(encoded.remaining())
        encoded.get(passwordBytes)
        val key = ByteArray(KEY_BYTES)
        try {
            val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withIterations(ARGON2_ITERATIONS)
                .withMemoryAsKB(ARGON2_MEMORY_KIB)
                .withParallelism(ARGON2_PARALLELISM)
                .withSalt(salt)
                .build()
            Argon2BytesGenerator().apply { init(parameters) }.generateBytes(passwordBytes, key)
            return key
        } catch (failure: Throwable) {
            key.fill(0)
            throw failure
        } finally {
            passwordBytes.fill(0)
            if (encoded.hasArray()) encoded.array().fill(0)
        }
    }

    fun seal(key: ByteArray, plaintext: ByteArray, associatedData: ByteArray): SealedPayload {
        require(key.size == KEY_BYTES) { "Ungültige NFC-Schlüssellänge." }
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(associatedData)
        return SealedPayload(nonce, cipher.doFinal(plaintext))
    }

    fun open(key: ByteArray, payload: SealedPayload, associatedData: ByteArray): ByteArray {
        require(key.size == KEY_BYTES) { "Ungültige NFC-Schlüssellänge." }
        require(payload.nonce.size == NONCE_BYTES) { "Ungültige NFC-Nonce-Länge." }
        require(payload.ciphertextAndTag.size >= GCM_TAG_BITS / 8) { "NFC-Datensatz ist unvollständig." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, payload.nonce)
        )
        cipher.updateAAD(associatedData)
        return cipher.doFinal(payload.ciphertextAndTag)
    }
}
