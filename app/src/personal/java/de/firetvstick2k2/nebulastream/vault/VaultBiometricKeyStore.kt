package de.firetvstick2k2.nebulastream.vault

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Biometric-gated wrapping of the random vault data key.
 * The Android Keystore key is non-exportable and requires strong biometric
 * authentication for every AES-GCM operation.
 */
internal object VaultBiometricKeyStore {
    private const val PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "nebula_private_vault_biometric_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128

    fun createEnrollmentCipher(context: Context): Cipher {
        removeKey()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationValidityDurationSeconds(-1)
                .setInvalidatedByBiometricEnrollment(true)
                .build()
        )
        generator.generateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, loadKey())
        return cipher
    }

    fun finishEnrollment(cipher: Cipher, dataKey: ByteArray): ByteArray {
        require(dataKey.size == 32)
        val nonce = cipher.iv ?: throw IllegalStateException("Keystore nonce missing")
        require(nonce.size == NONCE_BYTES)
        cipher.updateAAD("NEBULA-VAULT-BIOMETRIC-V1".toByteArray(Charsets.UTF_8))
        return nonce + cipher.doFinal(dataKey)
    }

    fun createUnlockCipher(context: Context, wrapped: ByteArray): Cipher {
        require(wrapped.size == NONCE_BYTES + 32 + TAG_BITS / 8)
        val nonce = wrapped.copyOfRange(0, NONCE_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, loadKey(), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD("NEBULA-VAULT-BIOMETRIC-V1".toByteArray(Charsets.UTF_8))
        return cipher
    }

    fun finishUnlock(cipher: Cipher, wrapped: ByteArray): ByteArray =
        cipher.doFinal(wrapped, NONCE_BYTES, wrapped.size - NONCE_BYTES)

    fun removeKey() {
        runCatching {
            val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
            if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
        }
    }

    private fun loadKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        return store.getKey(ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("Biometric vault key unavailable")
    }
}
