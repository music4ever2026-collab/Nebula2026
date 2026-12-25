package de.firetvstick2k2.nebulastream.vault

import android.content.Intent
import android.os.Bundle
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class VaultGateActivity : FragmentActivity() {
    private val prefs by lazy { getSharedPreferences("nebula_vault_gate", MODE_PRIVATE) }
    private var password by mutableStateOf("")
    private var status by mutableStateOf("Der private Bereich ist zusätzlich geschützt.")
    private var showBiometricOffer by mutableStateOf(false)
    private var biometricAvailable = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) { finish(); return }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        biometricAvailable = BiometricManager.from(this).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        ) == BiometricManager.BIOMETRIC_SUCCESS
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = androidx.compose.ui.graphics.Color(0xFF00A8FF))) {
                Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color(0xFF05080D)) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Rocky Media Center", color = androidx.compose.ui.graphics.Color(0xFF00A8FF), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(12.dp))
                        Text("Geschützter Bereich", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (prefs.getString("password_hash", null) == null)
                                "Lege ein eigenes Zugangspasswort fest. Dieses schützt den Einstieg unabhängig von den Container-Passwörtern."
                            else "Bitte bestätige den Zugang zum privaten Bereich.",
                            color = androidx.compose.ui.graphics.Color.LightGray
                        )
                        Spacer(Modifier.height(20.dp))
                        OutlinedTextField(
                            value = password, onValueChange = { password = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (prefs.getString("password_hash", null) == null) "Neues Zugangspasswort (mind. 8 Zeichen)" else "Zugangspasswort") },
                            singleLine = true, visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { verifyOrCreatePassword() }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (prefs.getString("password_hash", null) == null) "Passwort festlegen" else "Mit Passwort fortfahren")
                        }
                        if (prefs.getBoolean("biometric_enabled", false)) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { authenticateBiometric() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Mit Fingerabdruck entsperren")
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(status, color = androidx.compose.ui.graphics.Color(0xFF9EADBC))
                        TextButton(onClick = { finish() }) { Text("Abbrechen") }
                    }
                }
                if (showBiometricOffer) {
                    AlertDialog(
                        onDismissRequest = { showBiometricOffer = false; enterVault() },
                        title = { Text("Fingerabdruck verwenden?") },
                        text = { Text("Möchtest du den Zugang zum versteckten Bereich künftig zusätzlich bequem per Fingerabdruck bestätigen? Das Zugangspasswort bleibt als Alternative erhalten.") },
                        confirmButton = {
                            TextButton(onClick = {
                                showBiometricOffer = false
                                if (biometricAvailable) {
                                    prefs.edit().putBoolean("biometric_enabled", true).apply()
                                    authenticateBiometric()
                                } else {
                                    status = "Auf diesem Gerät ist kein starker Fingerabdruck verfügbar. Du kannst weiterhin das Passwort verwenden."
                                    enterVault()
                                }
                            }) { Text("Ja, aktivieren") }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showBiometricOffer = false
                                prefs.edit().putBoolean("biometric_enabled", false).apply()
                                enterVault()
                            }) { Text("Vorerst nicht") }
                        },
                        containerColor = androidx.compose.ui.graphics.Color(0xFF101A27),
                        titleContentColor = androidx.compose.ui.graphics.Color.White,
                        textContentColor = androidx.compose.ui.graphics.Color.White
                    )
                }
            }
        }
        if (prefs.getBoolean("biometric_enabled", false)) {
            window.decorView.post { authenticateBiometric() }
        }
    }

    private fun verifyOrCreatePassword() {
        val entered = password
        val savedHash = prefs.getString("password_hash", null)
        if (savedHash == null) {
            if (entered.length < 8) { status = "Das Zugangspasswort muss mindestens 8 Zeichen lang sein."; return }
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val hash = hashPassword(entered, salt)
            prefs.edit()
                .putString("password_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("password_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
                .apply()
            password = ""
            showBiometricOffer = true
            return
        }
        val salt = Base64.decode(prefs.getString("password_salt", "") ?: "", Base64.NO_WRAP)
        val expected = Base64.decode(savedHash, Base64.NO_WRAP)
        val actual = hashPassword(entered, salt)
        if (MessageDigest.isEqual(expected, actual)) {
            password = ""
            if (!prefs.getBoolean("biometric_enabled", false) && biometricAvailable) showBiometricOffer = true
            else enterVault()
        } else {
            password = ""
            status = "Das Zugangspasswort ist nicht korrekt."
        }
    }

    private fun hashPassword(value: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(value.toCharArray(), salt, 180_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }

    private fun authenticateBiometric() {
        if (!biometricAvailable) { status = "Fingerabdruck ist auf diesem Gerät nicht verfügbar."; return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    enterVault()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    status = "Fingerabdruck nicht bestätigt. Du kannst stattdessen dein Zugangspasswort verwenden."
                }
                override fun onAuthenticationFailed() {
                    status = "Fingerabdruck wurde nicht erkannt. Bitte erneut versuchen oder Passwort verwenden."
                }
            })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Rocky Media Center – geschützter Bereich")
            .setSubtitle("Fingerabdruck zum Öffnen bestätigen")
            .setNegativeButtonText("Abbrechen")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        prompt.authenticate(info)
    }

    private fun enterVault() {
        startActivity(Intent(this, VaultAccessActivity::class.java))
        finish()
    }
}
