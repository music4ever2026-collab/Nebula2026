package de.firetvstick2k2.nebulastream.vault

import android.os.Bundle
import android.view.WindowManager
import android.util.Base64
import javax.crypto.Cipher
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import de.firetvstick2k2.nebulastream.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val PREFS = "nebula_private_vault_v2"
private const val SALT = "password_salt"
private const val WRAPPED_KEY = "wrapped_data_key"
private const val BIOMETRIC = "biometric_enabled"
private const val BIOMETRIC_WRAPPED_KEY = "biometric_wrapped_data_key"

class VaultAccessActivity : ComponentActivity() {
    private var prompt: BiometricPrompt? = null
    private var biometricSuccess: ((BiometricPrompt.AuthenticationResult) -> Unit)? = null
    private var biometricFailure: (() -> Unit)? = null
    private var sessionKey: VaultCryptoStore.SessionKey? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) { finish(); return }
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    biometricSuccess?.invoke(result)
                    biometricSuccess = null
                    biometricFailure = null
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    biometricSuccess = null
                    biometricFailure?.invoke()
                    biometricFailure = null
                }
            })
        setContent {
            MaterialTheme {
                VaultAuthScreen(
                    hasPassword = hasPassword(),
                    biometricEnabled = isBiometricEnabled(),
                    onCreatePassword = { password, enable ->
                        lifecycleScope.launch {
                            val saved = withContext(Dispatchers.IO) { createVaultKey(password) }
                            password.fill('\u0000')
                            if (saved) {
                                if (enable) enrollBiometric(
                                    success = { showVaultHome() },
                                    unavailable = { disableBiometric(); showVaultHome() }
                                ) else { disableBiometric(); showVaultHome() }
                            }
                        }
                    },
                    onPasswordUnlock = { password, result ->
                        lifecycleScope.launch {
                            val valid = withContext(Dispatchers.IO) { unlockVaultKey(password) }
                            password.fill('\u0000')
                            if (valid) showVaultHome() else result(false)
                        }
                    },
                    onBiometricUnlock = { authenticateBiometric() },
                    onBiometricToggle = { enabled ->
                        if (enabled) enrollBiometric(
                            success = { showVaultHome() },
                            unavailable = { disableBiometric(); showVaultHome() }
                        ) else { disableBiometric(); showVaultHome() }
                    }
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            sessionKey?.close()
            sessionKey = null
            finish()
        }
    }

    override fun onDestroy() {
        sessionKey?.close()
        sessionKey = null
        super.onDestroy()
    }

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)
    private fun hasPassword() = prefs().contains(SALT) && prefs().contains(WRAPPED_KEY)
    private fun isBiometricEnabled() = prefs().getBoolean(BIOMETRIC, false)
    private fun setBiometric(value: Boolean) { prefs().edit().putBoolean(BIOMETRIC, value).apply() }

    private fun createVaultKey(password: CharArray): Boolean = runCatching {
        val (material, key) = VaultCryptoStore.create(password)
        val saved = prefs().edit()
            .putString(SALT, Base64.encodeToString(material.salt, Base64.NO_WRAP))
            .putString(WRAPPED_KEY, Base64.encodeToString(material.wrappedKey, Base64.NO_WRAP))
            .putBoolean(BIOMETRIC, false)
            .commit()
        if (saved) {
            sessionKey?.close()
            sessionKey = key
        } else {
            key.close()
        }
        saved
    }.getOrDefault(false)

    private fun unlockVaultKey(password: CharArray): Boolean = runCatching {
        val salt = Base64.decode(prefs().getString(SALT, null) ?: return false, Base64.NO_WRAP)
        val wrapped = Base64.decode(prefs().getString(WRAPPED_KEY, null) ?: return false, Base64.NO_WRAP)
        val key = VaultCryptoStore.unlock(password, VaultCryptoStore.KeyMaterial(salt, wrapped))
        sessionKey?.close()
        sessionKey = key
        true
    }.getOrDefault(false)

    private fun enrollBiometric(success: () -> Unit, unavailable: () -> Unit) {
        val activeKey = sessionKey
        if (activeKey == null || BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            != BiometricManager.BIOMETRIC_SUCCESS) { unavailable(); return }
        try {
            val cipher = VaultBiometricKeyStore.createEnrollmentCipher(this)
            biometricSuccess = { result ->
                runCatching {
                    val authenticatedCipher = result.cryptoObject?.cipher
                        ?: throw SecurityException("Biometric cipher missing")
                    val wrapped = VaultBiometricKeyStore.finishEnrollment(authenticatedCipher, activeKey.bytes)
                    check(prefs().edit()
                        .putString(BIOMETRIC_WRAPPED_KEY, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                        .putBoolean(BIOMETRIC, true).commit())
                    success()
                }.onFailure {
                    VaultBiometricKeyStore.removeKey()
                    prefs().edit().remove(BIOMETRIC_WRAPPED_KEY).putBoolean(BIOMETRIC, false).apply()
                    unavailable()
                }
            }
            biometricFailure = {
                VaultBiometricKeyStore.removeKey()
                prefs().edit().remove(BIOMETRIC_WRAPPED_KEY).putBoolean(BIOMETRIC, false).apply()
                unavailable()
            }
            prompt?.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(getString(R.string.vault_biometric_title))
                    .setSubtitle(getString(R.string.vault_biometric_setup_subtitle))
                    .setNegativeButtonText(getString(R.string.vault_biometric_not_now))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build(),
                BiometricPrompt.CryptoObject(cipher)
            )
        } catch (_: Exception) {
            VaultBiometricKeyStore.removeKey()
            unavailable()
        }
    }

    private fun authenticateBiometric() {
        val encoded = prefs().getString(BIOMETRIC_WRAPPED_KEY, null) ?: return
        if (BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            != BiometricManager.BIOMETRIC_SUCCESS) return
        try {
            val wrapped = Base64.decode(encoded, Base64.NO_WRAP)
            val cipher = VaultBiometricKeyStore.createUnlockCipher(this, wrapped)
            biometricSuccess = { result ->
                runCatching {
                    val authenticatedCipher = result.cryptoObject?.cipher
                        ?: throw SecurityException("Biometric cipher missing")
                    val keyBytes = VaultBiometricKeyStore.finishUnlock(authenticatedCipher, wrapped)
                    sessionKey?.close()
                    sessionKey = VaultCryptoStore.SessionKey(keyBytes)
                    showVaultHome()
                }.onFailure {
                    VaultBiometricKeyStore.removeKey()
                    prefs().edit().remove(BIOMETRIC_WRAPPED_KEY).putBoolean(BIOMETRIC, false).apply()
                }
            }
            biometricFailure = { /* Keep password fallback and enrollment state intact. */ }
            prompt?.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(getString(R.string.vault_biometric_title))
                    .setSubtitle(getString(R.string.vault_biometric_unlock_subtitle))
                    .setNegativeButtonText(getString(R.string.vault_use_password))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build(),
                BiometricPrompt.CryptoObject(cipher)
            )
        } catch (_: Exception) {
            VaultBiometricKeyStore.removeKey()
            prefs().edit().remove(BIOMETRIC_WRAPPED_KEY).putBoolean(BIOMETRIC, false).apply()
        }
    }

    private fun disableBiometric() {
        VaultBiometricKeyStore.removeKey()
        prefs().edit().remove(BIOMETRIC_WRAPPED_KEY).putBoolean(BIOMETRIC, false).apply()
    }

    private fun showVaultHome() {
        if (sessionKey == null) { finish(); return }
        val dir = File(noBackupFilesDir, "private_vault").apply { mkdirs() }
        setContent {
            MaterialTheme {
                VaultHomeScreen(
                    biometricEnabled = isBiometricEnabled(),
                    itemCount = dir.listFiles()?.size ?: 0,
                    onBiometricChanged = { enabled ->
                        if (enabled) enrollBiometric(
                            success = { showVaultHome() },
                            unavailable = { disableBiometric(); showVaultHome() }
                        ) else { setBiometric(false); showVaultHome() }
                    },
                    onClose = { finish() }
                )
            }
        }
    }
}

@Composable
private fun VaultAuthScreen(
    hasPassword: Boolean,
    biometricEnabled: Boolean,
    onCreatePassword: (CharArray, Boolean) -> Unit,
    onPasswordUnlock: (CharArray, (Boolean) -> Unit) -> Unit,
    onBiometricUnlock: () -> Unit,
    onBiometricToggle: (Boolean) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var askBiometric by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color(0xFF05080D)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Default.Lock, null, tint = androidx.compose.ui.graphics.Color(0xFF55C8FF), modifier = Modifier.size(58.dp))
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(if (hasPassword) R.string.vault_enter_password else R.string.vault_create_password))
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(password, { password = it; error = false },
                label = { Text(stringResource(R.string.vault_password)) },
                visualTransformation = PasswordVisualTransformation(), singleLine = true)
            if (!hasPassword) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(confirmation, { confirmation = it; error = false },
                    label = { Text(stringResource(R.string.vault_confirm_password)) },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true)
            }
            if (error) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(if (hasPassword) R.string.vault_password_invalid else R.string.vault_password_mismatch),
                    color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(18.dp))
            Button(modifier = Modifier.fillMaxWidth(), onClick = {
                if (password.isBlank()) error = true
                else if (hasPassword) onPasswordUnlock(password.toCharArray()) { valid -> if (!valid) error = true }
                else if (password == confirmation) askBiometric = true else error = true
            }) { Text(stringResource(if (hasPassword) R.string.vault_unlock else R.string.vault_create)) }
            if (hasPassword && biometricEnabled) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onBiometricUnlock, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Fingerprint, null); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.vault_unlock_fingerprint))
                }
            }
        }
    }
    if (askBiometric) AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.vault_biometric_question)) },
        text = { Text(stringResource(R.string.vault_biometric_explanation)) },
        confirmButton = { TextButton(onClick = {
            askBiometric = false; onCreatePassword(password.toCharArray(), true); password = ""; confirmation = ""
        }) { Text(stringResource(R.string.vault_biometric_enable)) } },
        dismissButton = { TextButton(onClick = {
            askBiometric = false; onCreatePassword(password.toCharArray(), false); password = ""; confirmation = ""
        }) { Text(stringResource(R.string.vault_biometric_skip)) } }
    )
}

@Composable
private fun VaultHomeScreen(
    biometricEnabled: Boolean,
    itemCount: Int,
    onBiometricChanged: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color(0xFF05080D)) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(stringResource(R.string.vault_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.vault_private_storage_ready, itemCount))
            HorizontalDivider()
            Text(stringResource(R.string.vault_settings), style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.vault_biometric_setting))
                    Text(stringResource(R.string.vault_biometric_setting_hint), style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = biometricEnabled, onCheckedChange = onBiometricChanged)
            }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.vault_phase_notice), style = MaterialTheme.typography.bodySmall)
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.vault_close)) }
        }
    }
}
