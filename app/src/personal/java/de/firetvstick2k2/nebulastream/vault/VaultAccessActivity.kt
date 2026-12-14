package de.firetvstick2k2.nebulastream.vault

import android.os.Bundle
import android.view.WindowManager
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.firetvstick2k2.nebulastream.BuildConfig
import de.firetvstick2k2.nebulastream.NebulaDiagnosticLogger
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val VaultBlack = Color(0xFF05080D)
private val VaultPanel = Color(0xFF0B1420)
private val VaultBlue = Color(0xFF00A8FF)
private val VaultBlueSoft = Color(0xFF69C9FF)
private val VaultText = Color(0xFFEAF4FC)
private val VaultMuted = Color(0xFF91A4B5)
private const val PREFS = "nebula_vault_access"
private const val SALT_KEY = "access_salt"
private const val HASH_KEY = "access_hash"
private const val KDF_ITERATIONS = 310_000

class VaultAccessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.PERSONAL_EDITION) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        NebulaDiagnosticLogger.registerModule("VAULT", "NEBULA Vault")
        NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Private area authentication screen opened")
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = VaultBlue, secondary = VaultBlueSoft,
                background = VaultBlack, surface = VaultPanel,
                onPrimary = Color.White, onBackground = VaultText, onSurface = VaultText
            )) {
                Surface(Modifier.fillMaxSize(), color = VaultBlack) {
                    VaultAccessScreen(
                        hasPassword = hasAccessPassword(),
                        onAuthenticated = {
                            NebulaDiagnosticLogger.writeAsync(this, "VAULT", "Private area authentication succeeded")
                            setContent {
                                MaterialTheme(colorScheme = darkColorScheme(
                                    primary = VaultBlue, secondary = VaultBlueSoft,
                                    background = VaultBlack, surface = VaultPanel,
                                    onPrimary = Color.White, onBackground = VaultText, onSurface = VaultText
                                )) {
                                    Surface(Modifier.fillMaxSize(), color = VaultBlack) {
                                        NebulaVaultOverview()
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    private fun hasAccessPassword(): Boolean =
        getSharedPreferences(PREFS, MODE_PRIVATE).contains(HASH_KEY)

    private fun saveAccessPassword(password: CharArray) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(password, salt)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(SALT_KEY, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(HASH_KEY, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        salt.fill(0)
        hash.fill(0)
    }

    private fun verifyAccessPassword(password: CharArray): Boolean {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val salt = prefs.getString(SALT_KEY, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val expected = prefs.getString(HASH_KEY, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val actual = derive(password, salt)
        val valid = java.security.MessageDigest.isEqual(expected, actual)
        salt.fill(0)
        expected.fill(0)
        actual.fill(0)
        return valid
    }

    private fun derive(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, KDF_ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    @Composable
    private fun VaultAccessScreen(hasPassword: Boolean, onAuthenticated: () -> Unit) {
        var password by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val creating = !hasPassword
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = VaultBlueSoft, modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(16.dp))
            Text("NEBULA VAULT", color = VaultBlueSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            Text("Privater Bereich", color = VaultText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(26.dp))
            Text(if (creating) "Lege dein persönliches Zugangspasswort fest." else "Bitte gib dein Zugangspasswort ein.",
                color = VaultMuted, fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = password, onValueChange = { password = it; error = null },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Passwort") }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
            )
            if (creating) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = confirmation, onValueChange = { confirmation = it; error = null },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Passwort wiederholen") }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
            }
            error?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 10.dp)) }
            Spacer(Modifier.height(18.dp))
            Button(
                enabled = !busy && password.isNotEmpty() && (!creating || confirmation == password),
                onClick = {
                    busy = true
                    val chars = password.toCharArray()
                    val accepted = if (creating) { saveAccessPassword(chars); true } else verifyAccessPassword(chars)
                    chars.fill('\u0000')
                    busy = false
                    if (accepted) onAuthenticated() else {
                        error = "Das Passwort ist nicht korrekt."
                        NebulaDiagnosticLogger.writeAsync(this@VaultAccessActivity, "VAULT", "Private area authentication rejected", "WARN")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VaultBlue),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (creating) "Zugang einrichten" else "Entsperren", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun NebulaVaultOverview() {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(VaultBlack)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("NEBULA", color = VaultBlueSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("VAULT", color = VaultText, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Icon(Icons.Outlined.Lock, contentDescription = "Privater Bereich", tint = VaultBlueSoft, modifier = Modifier.size(25.dp))
            }
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = VaultPanel)
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PRIVATER BEREICH", color = VaultBlueSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                        Spacer(Modifier.height(5.dp))
                        Text("Deine Tresore", color = VaultText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("0", color = VaultBlueSoft, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(104.dp).background(Color(0xFF0D2031), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = VaultBlueSoft, modifier = Modifier.size(48.dp))
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("Noch keine Tresore", color = VaultText, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(9.dp))
                    Text("Deine .nfault-Container aus dem Download-Ordner erscheinen hier.", color = VaultMuted, fontSize = 14.sp, lineHeight = 21.sp)
                    Spacer(Modifier.height(22.dp))
                    Button(onClick = {
                        NebulaDiagnosticLogger.writeAsync(context, "VAULT", "Create container action selected")
                    }, colors = ButtonDefaults.buttonColors(containerColor = VaultBlue), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("  Ersten Tresor erstellen", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text("GESCHÜTZTER PRIVATBEREICH", color = VaultMuted, fontSize = 10.sp, letterSpacing = 1.4.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 22.dp))
        }
    }
}
