package de.firetvstick2k2.nebulastream.licensing

import de.firetvstick2k2.nebulastream.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val LicenseBlue = Color(0xFF00A8FF)
private val LicenseMuted = Color(0xFFB8C5D1)
private val LicenseFieldText = Color(0xFFF4F8FC)
private val LicenseButtonDisabled = Color(0xFF174A66)

@Composable
fun NebulaLicenseGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { SecureLicenseStore(context) }
    var license by remember { mutableStateOf<NebulaLicense?>(null) }
    var restored by remember { mutableStateOf(false) }
    var tokenInput by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(store) {
        val storedToken = store.read()
        if (storedToken != null) {
            val restoredLicense = Tsl1LicenseVerifier.verify(storedToken, allowExpired = true)
            if (restoredLicense == null) {
                store.clear()
            } else if (restoredLicense.expiresAt == null ||
                restoredLicense.expiresAt > System.currentTimeMillis() / 1000L) {
                license = restoredLicense
            }
        }
        restored = true
    }

    LaunchedEffect(license?.expiresAt) {
        val expiry = license?.expiresAt ?: return@LaunchedEffect
        val remainingMillis = expiry * 1000L - System.currentTimeMillis()
        if (remainingMillis > 0L) delay(remainingMillis)
        if (System.currentTimeMillis() / 1000L >= expiry) license = null
    }

    if (license != null) {
        content()
    } else if (restored) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(stringResource(R.string.app_name), color = LicenseBlue, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.license_title), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.license_prompt),
                color = LicenseMuted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.license_serial_label)) },
                placeholder = { Text(stringResource(R.string.license_serial_placeholder)) },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = LicenseFieldText,
                    unfocusedTextColor = LicenseFieldText,
                    focusedContainerColor = Color(0xFF080B12),
                    unfocusedContainerColor = Color(0xFF080B12),
                    focusedBorderColor = LicenseBlue,
                    unfocusedBorderColor = LicenseMuted,
                    focusedLabelColor = LicenseBlue,
                    unfocusedLabelColor = LicenseMuted,
                    focusedPlaceholderColor = LicenseMuted,
                    unfocusedPlaceholderColor = LicenseMuted,
                    cursorColor = LicenseBlue
                )
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Color(0xFFFF8A80), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val candidate = tokenInput.trim()
                    val verified = Tsl1LicenseVerifier.verify(candidate)
                    if (verified == null) {
                        error = context.getString(R.string.license_invalid_or_expired)
                    } else if (!store.write(candidate)) {
                        error = context.getString(R.string.license_save_failed)
                    } else {
                        license = verified
                        tokenInput = ""
                    }
                },
                enabled = tokenInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LicenseBlue,
                    contentColor = Color(0xFF00111D),
                    disabledContainerColor = LicenseButtonDisabled,
                    disabledContentColor = Color(0xFFE5F3FC)
                )
            ) { Text(stringResource(R.string.license_unlock)) }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.license_security_note),
                color = LicenseMuted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
    }
}
