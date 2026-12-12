package de.firetvstick2k2.nebulastream.vault

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.JsonKeysetReader
import com.google.crypto.tink.JsonKeysetWriter
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * On-device compatibility smoke test for Android API 26+.
 *
 * The deliberately low Argon2id cost is for compatibility testing only.
 * It is not a production password-hardening configuration.
 */
@RunWith(AndroidJUnit4::class)
class VaultAndroidCryptoCompatibilityTest {

    @Test
    fun androidJcaArgon2idAndTinkKeyHierarchyRoundTrip() {
        AeadConfig.register()
        StreamingAeadConfig.register()

        val random = SecureRandom()
        val password = "NEBULA-Android-compatibility-test".toCharArray()
        val wrongPassword = "NEBULA-wrong-password".toCharArray()
        val salt = ByteArray(16).also(random::nextBytes)
        val vaultId = ByteArray(16).also(random::nextBytes)
        val kek = deriveSmokeKey(password, salt)
        val wrongKek = deriveSmokeKey(wrongPassword, salt)

        try {
            val vmkKeyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            val passwordAead = JcaAesGcmAead(kek, "NEBULA|v1|VMK|".toByteArray() + vaultId)
            val wrappedVmk = ByteArrayOutputStream().use { output ->
                vmkKeyset.write(JsonKeysetWriter.withOutputStream(output), passwordAead)
                output.toByteArray()
            }
            val restoredVmk = KeysetHandle.read(
                JsonKeysetReader.withInputStream(ByteArrayInputStream(wrappedVmk)),
                passwordAead
            )
            val vmkAead = restoredVmk.getPrimitive(RegistryConfiguration.get(), Aead::class.java)

            val objectId = ByteArray(16).also(random::nextBytes)
            val objectAead = ContextBoundAead(
                vmkAead,
                "NEBULA|v1|OBJECT-KEYSET|".toByteArray() + vaultId + objectId
            )
            val objectKeyset = KeysetHandle.generateNew(
                KeyTemplates.get("AES256_GCM_HKDF_1MB")
            )
            val wrappedObjectKeyset = ByteArrayOutputStream().use { output ->
                objectKeyset.write(JsonKeysetWriter.withOutputStream(output), objectAead)
                output.toByteArray()
            }
            val restoredObjectKeyset = KeysetHandle.read(
                JsonKeysetReader.withInputStream(ByteArrayInputStream(wrappedObjectKeyset)),
                objectAead
            )
            val streamingAead = restoredObjectKeyset.getPrimitive(
                RegistryConfiguration.get(), StreamingAead::class.java
            )

            val plaintext = ByteArray(1_200_000) { index -> (index * 17).toByte() }
            val ciphertext = ByteArrayOutputStream().use { output ->
                streamingAead.newEncryptingStream(output, objectId).use { it.write(plaintext) }
                output.toByteArray()
            }
            val restored = streamingAead.newDecryptingStream(
                ByteArrayInputStream(ciphertext), objectId
            ).use { it.readBytes() }
            assertArrayEquals(plaintext, restored)

            val wrongPasswordAead = JcaAesGcmAead(
                wrongKek, "NEBULA|v1|VMK|".toByteArray() + vaultId
            )
            val wrongPasswordFailure = runCatching {
                KeysetHandle.read(
                    JsonKeysetReader.withInputStream(ByteArrayInputStream(wrappedVmk)),
                    wrongPasswordAead
                )
            }.exceptionOrNull()
            assertNotNull("Wrong password must not unwrap the VMK on Android", wrongPasswordFailure)
        } finally {
            password.fill('\u0000')
            wrongPassword.fill('\u0000')
            kek.fill(0)
            wrongKek.fill(0)
        }
    }

    private fun deriveSmokeKey(password: CharArray, salt: ByteArray): ByteArray {
        val parameters = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(1)
            .withMemoryAsKB(8 * 1024)
            .withParallelism(1)
            .withSalt(salt.copyOf())
            .build()
        return ByteArray(32).also { output ->
            val generator = Argon2BytesGenerator()
            generator.init(parameters)
            generator.generateBytes(password.concatToString().toByteArray(Charsets.UTF_8), output)
        }
    }

    private class ContextBoundAead(
        private val delegate: Aead,
        private val context: ByteArray
    ) : Aead {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
            delegate.encrypt(plaintext, bind(associatedData))

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray =
            delegate.decrypt(ciphertext, bind(associatedData))

        private fun bind(associatedData: ByteArray): ByteArray =
            ByteBuffer.allocate(4 + context.size + associatedData.size)
                .putInt(context.size)
                .put(context)
                .put(associatedData)
                .array()
    }

    /** Test adapter only; AES-GCM itself is provided by Android/JCA. */
    private class JcaAesGcmAead(
        private val key: ByteArray,
        private val context: ByteArray
    ) : Aead {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
            val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(context)
            cipher.updateAAD(associatedData)
            return nonce + cipher.doFinal(plaintext)
        }

        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
            if (ciphertext.size < 28) throw GeneralSecurityException("Ciphertext too short")
            val nonce = ciphertext.copyOfRange(0, 12)
            val payload = ciphertext.copyOfRange(12, ciphertext.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            cipher.updateAAD(context)
            cipher.updateAAD(associatedData)
            return cipher.doFinal(payload)
        }
    }
}
