package de.firetvstick2k2.nebulastream.vault

import com.google.crypto.tink.Aead
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.JsonKeysetReader
import com.google.crypto.tink.JsonKeysetWriter
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Dependency/API smoke tests only.
 *
 * These tests do not define the final Vault format, production KDF parameters,
 * keyset persistence, SAF behavior, or Android-device compatibility.
 */
class VaultCryptoSpikeTest {

    @Test
    fun tinkAes256StreamingAeadRoundTripsAndRejectsTampering() {
        StreamingAeadConfig.register()
        val keyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM_HKDF_1MB"))
        val streamingAead = keyset.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)

        // More than one segment exercises the streaming path without loading a real file.
        val plaintext = ByteArray(1_500_000) { index -> (index * 31).toByte() }
        val associatedData = "NEBULA-Vault-spike-v1".toByteArray(Charsets.UTF_8)

        val ciphertext = ByteArrayOutputStream().use { output ->
            streamingAead.newEncryptingStream(output, associatedData).use { encrypted ->
                encrypted.write(plaintext)
            }
            output.toByteArray()
        }

        assertFalse(plaintext.contentEquals(ciphertext))

        val restored = streamingAead.newDecryptingStream(
            ByteArrayInputStream(ciphertext),
            associatedData
        ).use { it.readBytes() }
        assertArrayEquals(plaintext, restored)

        val tampered = ciphertext.copyOf()
        val tamperIndex = tampered.size / 2
        tampered[tamperIndex] = (tampered[tamperIndex].toInt() xor 0x01).toByte()

        val tamperFailure = runCatching {
            streamingAead.newDecryptingStream(
                ByteArrayInputStream(tampered),
                associatedData
            ).use { it.readBytes() }
        }.exceptionOrNull()

        assertNotNull("Tampered ciphertext must not decrypt successfully", tamperFailure)
        val wrongAssociatedDataFailure = runCatching {
            streamingAead.newDecryptingStream(
                ByteArrayInputStream(ciphertext),
                "different-associated-data".toByteArray(Charsets.UTF_8)
            ).use { it.readBytes() }
        }.exceptionOrNull()
        assertNotNull("Ciphertext must not decrypt with different associated data", wrongAssociatedDataFailure)

        val truncated = ciphertext.copyOf(ciphertext.size - 1)
        val truncationFailure = runCatching {
            streamingAead.newDecryptingStream(
                ByteArrayInputStream(truncated),
                associatedData
            ).use { it.readBytes() }
        }.exceptionOrNull()
        assertNotNull("Truncated ciphertext must not be accepted as a complete stream", truncationFailure)
    }

    @Test
    fun tinkKeysetCanBePersistedEncryptedAndRestoredWithWrappingAead() {
        AeadConfig.register()
        StreamingAeadConfig.register()
        val wrappingKeyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
        val wrappingAead = wrappingKeyset.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        val dataKeyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM_HKDF_1MB"))

        // The serialized keyset is encrypted by Tink with a separate wrapping AEAD.
        val encryptedKeyset = ByteArrayOutputStream().use { output ->
            dataKeyset.write(JsonKeysetWriter.withOutputStream(output), wrappingAead)
            output.toByteArray()
        }

        val restoredKeyset = KeysetHandle.read(
            JsonKeysetReader.withInputStream(ByteArrayInputStream(encryptedKeyset)),
            wrappingAead
        )
        val restoredStreamingAead = restoredKeyset.getPrimitive(
            RegistryConfiguration.get(), StreamingAead::class.java
        )
        val plaintext = "portable encrypted keyset test".toByteArray(Charsets.UTF_8)
        val ciphertext = ByteArrayOutputStream().use { output ->
            restoredStreamingAead.newEncryptingStream(output, ByteArray(0)).use { it.write(plaintext) }
            output.toByteArray()
        }
        val roundTrip = restoredStreamingAead.newDecryptingStream(
            ByteArrayInputStream(ciphertext), ByteArray(0)
        ).use { it.readBytes() }
        assertArrayEquals(plaintext, roundTrip)

        val wrongWrappingKeyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
        val wrongWrappingAead = wrongWrappingKeyset.getPrimitive(
            RegistryConfiguration.get(), Aead::class.java
        )
        val wrongKeyFailure = runCatching {
            KeysetHandle.read(
                JsonKeysetReader.withInputStream(ByteArrayInputStream(encryptedKeyset)),
                wrongWrappingAead
            )
        }.exceptionOrNull()
        assertNotNull("Encrypted keyset must not open with a different wrapping key", wrongKeyFailure)
    }

    @Test
    fun bouncyCastleArgon2idDerivesSaltBoundKeyMaterial() {
        val password = "Vault-spike-password".toCharArray()
        val saltA = ByteArray(16) { (it + 1).toByte() }
        val saltB = ByteArray(16) { (it + 33).toByte() }

        val first = deriveArgon2idForSmokeTest(password, saltA)
        val repeated = deriveArgon2idForSmokeTest(password, saltA)
        val differentSalt = deriveArgon2idForSmokeTest(password, saltB)

        assertArrayEquals(first, repeated)
        assertFalse("Different salts must produce different derived keys", first.contentEquals(differentSalt))

        password.fill('\u0000')
        first.fill(0)
        repeated.fill(0)
        differentSalt.fill(0)
    }

    private fun deriveArgon2idForSmokeTest(password: CharArray, salt: ByteArray): ByteArray {
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(1)
            .withMemoryAsKB(8 * 1024)
            .withParallelism(1)
            .withSalt(salt)

        val parameters = builder.build()
        return try {
            val output = ByteArray(32)
            Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password, output)
            output
        } finally {
            parameters.clear()
            builder.clear()
        }
    }
}
