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
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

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
    fun passwordDerivedKekWrapsVmkAndVmkWrapsObjectKeyset() {
        AeadConfig.register()
        StreamingAeadConfig.register()

        val password = "Portable-Vault-test-password".toCharArray()
        val wrongPassword = "Different-Vault-test-password".toCharArray()
        val salt = ByteArray(16) { (it + 7).toByte() }
        val vaultId = ByteArray(16) { (it + 41).toByte() }
        val kek = deriveArgon2idForSmokeTest(password, salt)
        val wrongKek = deriveArgon2idForSmokeTest(wrongPassword, salt)

        try {
            // The password-derived KEK protects the random Tink VMK keyset.
            val passwordWrapAead = JcaAesGcmAead(
                kek,
                "NEBULA|Vault|v1|VMK-keyset|".toByteArray(Charsets.UTF_8) + vaultId
            )
            val vmkKeyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            val encryptedVmkKeyset = ByteArrayOutputStream().use { output ->
                vmkKeyset.write(JsonKeysetWriter.withOutputStream(output), passwordWrapAead)
                output.toByteArray()
            }
            val restoredVmkKeyset = KeysetHandle.read(
                JsonKeysetReader.withInputStream(ByteArrayInputStream(encryptedVmkKeyset)),
                passwordWrapAead
            )
            val vmkAead = restoredVmkKeyset.getPrimitive(
                RegistryConfiguration.get(), Aead::class.java
            )

            // The VMK then protects an individual Streaming AEAD object keyset.
            val objectId = ByteArray(16) { (it + 83).toByte() }
            val objectKeysetAead = ContextBoundAead(
                vmkAead,
                "NEBULA|Vault|v1|object-keyset|".toByteArray(Charsets.UTF_8) + vaultId + objectId
            )
            val objectKeyset = KeysetHandle.generateNew(
                KeyTemplates.get("AES256_GCM_HKDF_1MB")
            )
            val encryptedObjectKeyset = ByteArrayOutputStream().use { output ->
                objectKeyset.write(JsonKeysetWriter.withOutputStream(output), objectKeysetAead)
                output.toByteArray()
            }
            val restoredObjectKeyset = KeysetHandle.read(
                JsonKeysetReader.withInputStream(ByteArrayInputStream(encryptedObjectKeyset)),
                objectKeysetAead
            )
            val streamingAead = restoredObjectKeyset.getPrimitive(
                RegistryConfiguration.get(), StreamingAead::class.java
            )
            val plaintext = "password to VMK to object-keyset round trip".toByteArray(Charsets.UTF_8)
            val ciphertext = ByteArrayOutputStream().use { output ->
                streamingAead.newEncryptingStream(output, objectId).use { it.write(plaintext) }
                output.toByteArray()
            }
            val restored = streamingAead.newDecryptingStream(
                ByteArrayInputStream(ciphertext), objectId
            ).use { it.readBytes() }
            assertArrayEquals(plaintext, restored)

            val wrongPasswordAead = JcaAesGcmAead(
                wrongKek,
                "NEBULA|Vault|v1|VMK-keyset|".toByteArray(Charsets.UTF_8) + vaultId
            )
            val wrongPasswordFailure = runCatching {
                KeysetHandle.read(
                    JsonKeysetReader.withInputStream(ByteArrayInputStream(encryptedVmkKeyset)),
                    wrongPasswordAead
                )
            }.exceptionOrNull()
            assertNotNull("A different password-derived KEK must not unwrap the VMK", wrongPasswordFailure)

            val wrongObjectContext = ContextBoundAead(
                vmkAead,
                "NEBULA|Vault|v1|different-object|".toByteArray(Charsets.UTF_8) + vaultId + objectId
            )
            val wrongContextFailure = runCatching {
                KeysetHandle.read(
                    JsonKeysetReader.withInputStream(ByteArrayInputStream(encryptedObjectKeyset)),
                    wrongObjectContext
                )
            }.exceptionOrNull()
            assertNotNull("An object keyset must remain bound to its vault and object context", wrongContextFailure)
        } finally {
            password.fill('\\u0000')
            wrongPassword.fill('\\u0000')
            kek.fill(0)
            wrongKek.fill(0)
        }
    }

    private class ContextBoundAead(
        private val delegate: Aead,
        private val context: ByteArray
    ) : Aead {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
            delegate.encrypt(plaintext, bindContext(associatedData))

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray =
            delegate.decrypt(ciphertext, bindContext(associatedData))

        private fun bindContext(associatedData: ByteArray): ByteArray =
            ByteBuffer.allocate(4 + context.size + associatedData.size)
                .putInt(context.size)
                .put(context)
                .put(associatedData)
                .array()
    }

    /**
     * Test-only adapter: delegates AES-GCM to the platform JCA provider.
     * This is glue for the API spike, not a production crypto implementation.
     */
    private class JcaAesGcmAead(
        private val key: ByteArray,
        private val context: ByteArray,
        private val random: SecureRandom = SecureRandom()
    ) : Aead {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
            val nonce = ByteArray(12).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(context)
            cipher.updateAAD(associatedData)
            return nonce + cipher.doFinal(plaintext)
        }

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
            if (ciphertext.size < 28) {
                throw GeneralSecurityException("Ciphertext is shorter than nonce and GCM tag")
            }
            val nonce = ciphertext.copyOfRange(0, 12)
            val encrypted = ciphertext.copyOfRange(12, ciphertext.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(context)
            cipher.updateAAD(associatedData)
            return cipher.doFinal(encrypted)
        }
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
