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
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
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

    @Test
    fun passwordNfcNormalizationProducesIdenticalUtf8Bytes() {
        val composed = "caf\u00e9".toCharArray()
        val decomposed = "cafe\u0301".toCharArray()
        val first = VaultKdfInputPolicySpike.normalizeAndEncode(composed)
        val second = VaultKdfInputPolicySpike.normalizeAndEncode(decomposed)
        try {
            assertArrayEquals(first, second)
            assertArrayEquals("caf\u00e9".toByteArray(Charsets.UTF_8), first)
        } finally {
            composed.fill('\u0000')
            decomposed.fill('\u0000')
            first.fill(0)
            second.fill(0)
        }
    }

    @Test
    fun passwordUtf8EncoderRejectsUnpairedSurrogates() {
        val malformed = charArrayOf('x', '\uD800', 'y')
        try {
            val failure = runCatching {
                VaultKdfInputPolicySpike.normalizeAndEncode(malformed)
            }.exceptionOrNull()
            assertNotNull("Malformed UTF-16 must not be silently replaced", failure)
        } finally {
            malformed.fill('\u0000')
        }
    }

    @Test
    fun argon2idHeaderPolicyAcceptsOnlyBoundedParametersWithoutDeriving() {
        val valid = VaultKdfInputPolicySpike.Parameters(
            version = 0x13,
            memoryKiB = 64 * 1024,
            iterations = 3,
            parallelism = 4,
            saltLength = 16
        )
        VaultKdfInputPolicySpike.validate(valid)

        val invalid = listOf(
            valid.copy(version = 0x10),
            valid.copy(memoryKiB = 8191),
            valid.copy(memoryKiB = 128 * 1024 + 1),
            valid.copy(iterations = 0),
            valid.copy(iterations = 11),
            valid.copy(parallelism = 0),
            valid.copy(parallelism = 5),
            valid.copy(saltLength = 15),
            valid.copy(saltLength = 65),
        )
        invalid.forEach { candidate ->
            val failure = runCatching {
                VaultKdfInputPolicySpike.validate(candidate)
            }.exceptionOrNull()
            assertNotNull("Out-of-policy KDF header must be rejected: $candidate", failure)
        }
    }

    @Test
    fun argon2idHeaderPolicyAcceptsDocumentedBoundaryValues() {
        val minimum = VaultKdfInputPolicySpike.Parameters(
            version = 0x13,
            memoryKiB = 8 * 1024,
            iterations = 1,
            parallelism = 1,
            saltLength = 16
        )
        val maximum = VaultKdfInputPolicySpike.Parameters(
            version = 0x13,
            memoryKiB = 128 * 1024,
            iterations = 10,
            parallelism = 4,
            saltLength = 64
        )
        VaultKdfInputPolicySpike.validate(minimum)
        VaultKdfInputPolicySpike.validate(maximum)
        // The global 8 MiB floor is already far above Argon2's 8 KiB-per-lane minimum.
        for (parallelism in 1..4) {
            VaultKdfInputPolicySpike.validate(minimum.copy(parallelism = parallelism))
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


/**
 * Test-only input and header policy spike. Bounds are defensive review candidates,
 * not approved production format parameters. Validation performs no KDF allocation.
 */
internal object VaultKdfInputPolicySpike {
    data class Parameters(
        val version: Int,
        val memoryKiB: Int,
        val iterations: Int,
        val parallelism: Int,
        val saltLength: Int
    )

    fun normalizeAndEncode(password: CharArray): ByteArray {
        val normalized = Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC)
        val encoder = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val encoded = encoder.encode(CharBuffer.wrap(normalized))
        return ByteArray(encoded.remaining()).also(encoded::get)
    }

    fun validate(parameters: Parameters) {
        require(parameters.version == 0x13) { "Unsupported Argon2 version" }
        require(parameters.memoryKiB in MIN_MEMORY_KIB..MAX_MEMORY_KIB) {
            "Argon2 memory is outside the defensive policy bounds"
        }
        require(parameters.iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Argon2 iterations are outside the defensive policy bounds"
        }
        require(parameters.parallelism in MIN_PARALLELISM..MAX_PARALLELISM) {
            "Argon2 parallelism is outside the defensive policy bounds"
        }
        require(parameters.saltLength in MIN_SALT_BYTES..MAX_SALT_BYTES) {
            "Argon2 salt length is outside the defensive policy bounds"
        }
        require(parameters.memoryKiB >= 8 * parameters.parallelism) {
            "Argon2 memory is below the algorithmic minimum for parallelism"
        }
    }

    private const val MIN_MEMORY_KIB = 8 * 1024
    private const val MAX_MEMORY_KIB = 128 * 1024
    private const val MIN_ITERATIONS = 1
    private const val MAX_ITERATIONS = 10
    private const val MIN_PARALLELISM = 1
    private const val MAX_PARALLELISM = 4
    private const val MIN_SALT_BYTES = 16
    private const val MAX_SALT_BYTES = 64
}
