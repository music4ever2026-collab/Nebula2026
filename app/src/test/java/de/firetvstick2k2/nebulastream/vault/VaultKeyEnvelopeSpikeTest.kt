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
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Isolated key-envelope regression tests only.
 *
 * The KDF values are intentionally weak smoke-test parameters. This file does not
 * define production header fields, production KDF settings, or a Vault file format.
 */
class VaultKeyEnvelopeSpikeTest {

    @Test
    fun passwordChangeRewrapsVmkWithoutReencryptingObjectData() {
        AeadConfig.register()
        StreamingAeadConfig.register()

        val oldPassword = "Old-portable-vault-password".toCharArray()
        val newPassword = "New-portable-vault-password".toCharArray()
        val oldSalt = ByteArray(16) { (it + 3).toByte() }
        val newSalt = ByteArray(16) { (it + 53).toByte() }
        val vaultId = ByteArray(16) { (it + 91).toByte() }
        val oldKek = deriveKek(oldPassword, oldSalt)
        val newKek = deriveKek(newPassword, newSalt)

        try {
            val oldPasswordAead = JcaAesGcmAead(oldKek, vmkContext(vaultId))
            val newPasswordAead = JcaAesGcmAead(newKek, vmkContext(vaultId))

            val vmkKeyset = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            val originalVmkEnvelope = serializeEncryptedKeyset(vmkKeyset, oldPasswordAead)

            val vmkBeforeChange = restoreEncryptedKeyset(originalVmkEnvelope, oldPasswordAead)
            val vmkAeadBeforeChange = vmkBeforeChange.getPrimitive(
                RegistryConfiguration.get(), Aead::class.java
            )

            // Create one object keyset and ciphertext before changing the password.
            val objectId = ByteArray(16) { (it + 121).toByte() }
            val objectKeysetAead = ContextBoundAead(
                vmkAeadBeforeChange,
                objectContext(vaultId, objectId)
            )
            val objectKeyset = KeysetHandle.generateNew(
                KeyTemplates.get("AES256_GCM_HKDF_1MB")
            )
            val objectEnvelope = serializeEncryptedKeyset(objectKeyset, objectKeysetAead)
            val objectStreamingAead = objectKeyset.getPrimitive(
                RegistryConfiguration.get(), StreamingAead::class.java
            )
            val originalPlaintext = "Object data remains unchanged after password rotation".toByteArray()
            val originalObjectCiphertext = ByteArrayOutputStream().use { output ->
                objectStreamingAead.newEncryptingStream(output, objectId).use { it.write(originalPlaintext) }
                output.toByteArray()
            }

            // Password rotation re-wraps the same VMK keyset with a fresh salt and KEK.
            val newVmkEnvelope = serializeEncryptedKeyset(vmkBeforeChange, newPasswordAead)
            val vmkAfterChange = restoreEncryptedKeyset(newVmkEnvelope, newPasswordAead)
            val vmkAeadAfterChange = vmkAfterChange.getPrimitive(
                RegistryConfiguration.get(), Aead::class.java
            )

            val oldPasswordFailure = runCatching {
                restoreEncryptedKeyset(newVmkEnvelope, oldPasswordAead)
            }.exceptionOrNull()
            assertNotNull("The old password must not open the rotated VMK envelope", oldPasswordFailure)

            // The pre-existing object envelope and ciphertext still work with the restored VMK.
            val objectKeysetAfterChange = restoreEncryptedKeyset(
                objectEnvelope,
                ContextBoundAead(vmkAeadAfterChange, objectContext(vaultId, objectId))
            )
            val streamingAfterChange = objectKeysetAfterChange.getPrimitive(
                RegistryConfiguration.get(), StreamingAead::class.java
            )
            val restoredPlaintext = streamingAfterChange.newDecryptingStream(
                ByteArrayInputStream(originalObjectCiphertext), objectId
            ).use { it.readBytes() }
            assertArrayEquals(originalPlaintext, restoredPlaintext)
        } finally {
            oldPassword.fill('\u0000')
            newPassword.fill('\u0000')
            oldKek.fill(0)
            newKek.fill(0)
        }
    }

    @Test
    fun vmkEnvelopeRejectsDifferentVaultId() {
        AeadConfig.register()

        val password = "Vault-context-binding-password".toCharArray()
        val salt = ByteArray(16) { (it + 9).toByte() }
        val vaultId = ByteArray(16) { (it + 29).toByte() }
        val otherVaultId = vaultId.copyOf().also { it[0] = (it[0].toInt() xor 0x40).toByte() }
        val kek = deriveKek(password, salt)

        try {
            val correctAead = JcaAesGcmAead(kek, vmkContext(vaultId))
            val wrongVaultAead = JcaAesGcmAead(kek, vmkContext(otherVaultId))
            val vmk = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            val envelope = serializeEncryptedKeyset(vmk, correctAead)

            val failure = runCatching {
                restoreEncryptedKeyset(envelope, wrongVaultAead)
            }.exceptionOrNull()
            assertNotNull("A VMK envelope must be bound to its original Vault ID", failure)
        } finally {
            password.fill('\u0000')
            kek.fill(0)
        }
    }

    @Test
    fun vmkEnvelopeRejectsModifiedCiphertextAndAuthenticationTag() {
        AeadConfig.register()

        val password = "Envelope-integrity-test-password".toCharArray()
        val salt = ByteArray(16) { (it + 17).toByte() }
        val vaultId = ByteArray(16) { (it + 67).toByte() }
        val kek = deriveKek(password, salt)

        try {
            val aead = JcaAesGcmAead(kek, vmkContext(vaultId))
            val protectedPayload = "serialized VMK keyset test payload".toByteArray()
            val envelope = aead.encrypt(protectedPayload, ByteArray(0))

            // Flip one byte in the encrypted payload and one byte in the GCM tag.
            val damagedCiphertext = envelope.copyOf().also {
                it[12] = (it[12].toInt() xor 0x01).toByte()
            }
            val damagedTag = envelope.copyOf().also {
                it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte()
            }

            val ciphertextFailure = runCatching {
                aead.decrypt(damagedCiphertext, ByteArray(0))
            }.exceptionOrNull()
            val tagFailure = runCatching {
                aead.decrypt(damagedTag, ByteArray(0))
            }.exceptionOrNull()

            assertNotNull("Modified VMK envelope ciphertext must be rejected", ciphertextFailure)
            assertNotNull("Modified VMK envelope authentication tag must be rejected", tagFailure)
        } finally {
            password.fill('\u0000')
            kek.fill(0)
        }
    }

    @Test
    fun changedKdfHeaderParametersCannotOpenExistingVmkEnvelope() {
        AeadConfig.register()

        val password = "Kdf-header-binding-test-password".toCharArray()
        val salt = ByteArray(16) { (it + 37).toByte() }
        val vaultId = ByteArray(16) { (it + 77).toByte() }
        val correctKek = deriveKek(password, salt, iterations = 1, memoryKiB = 8 * 1024)
        // Simulates a modified KDF iteration field in the public header.
        val alteredHeaderKek = deriveKek(password, salt, iterations = 2, memoryKiB = 8 * 1024)

        try {
            val correctAead = JcaAesGcmAead(correctKek, vmkContext(vaultId))
            val alteredHeaderAead = JcaAesGcmAead(alteredHeaderKek, vmkContext(vaultId))
            val vmk = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            val envelope = serializeEncryptedKeyset(vmk, correctAead)

            val failure = runCatching {
                restoreEncryptedKeyset(envelope, alteredHeaderAead)
            }.exceptionOrNull()
            assertNotNull("Changing authenticated KDF parameters must prevent VMK recovery", failure)
        } finally {
            password.fill('\u0000')
            correctKek.fill(0)
            alteredHeaderKek.fill(0)
        }
    }

    private fun serializeEncryptedKeyset(keyset: KeysetHandle, aead: Aead): ByteArray =
        ByteArrayOutputStream().use { output ->
            keyset.write(JsonKeysetWriter.withOutputStream(output), aead)
            output.toByteArray()
        }

    private fun restoreEncryptedKeyset(envelope: ByteArray, aead: Aead): KeysetHandle =
        KeysetHandle.read(
            JsonKeysetReader.withInputStream(ByteArrayInputStream(envelope)),
            aead
        )

    private fun vmkContext(vaultId: ByteArray): ByteArray =
        "NEBULA|Vault|format-v1|VMK-keyset|".toByteArray(Charsets.UTF_8) + vaultId

    private fun objectContext(vaultId: ByteArray, objectId: ByteArray): ByteArray =
        "NEBULA|Vault|format-v1|object-keyset|".toByteArray(Charsets.UTF_8) +
            vaultId + objectId

    private fun deriveKek(
        password: CharArray,
        salt: ByteArray,
        iterations: Int = 1,
        memoryKiB: Int = 8 * 1024
    ): ByteArray {
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(iterations)
            .withMemoryAsKB(memoryKiB)
            .withParallelism(1)
            .withSalt(salt)

        val parameters = builder.build()
        return try {
            ByteArray(32).also { output ->
                Argon2BytesGenerator().apply { init(parameters) }.generateBytes(password, output)
            }
        } finally {
            parameters.clear()
            builder.clear()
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
            java.nio.ByteBuffer.allocate(4 + context.size + associatedData.size)
                .putInt(context.size)
                .put(context)
                .put(associatedData)
                .array()
    }

    /** Test-only adapter; AES-GCM itself is provided by the platform JCA provider. */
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
}
