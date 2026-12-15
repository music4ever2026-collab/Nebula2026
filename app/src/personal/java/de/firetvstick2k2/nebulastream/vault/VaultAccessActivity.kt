package de.firetvstick2k2.nebulastream.vault

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val NfcBlack = Color(0xFF05080D)
private val NfcPanel = Color(0xFF101A27)
private val NfcBlue = Color(0xFF00A8FF)

class VaultAccessActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!de.firetvstick2k2.nebulastream.BuildConfig.PERSONAL_EDITION) {
            finish()
            return
        }
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = NfcBlue,
                background = NfcBlack,
                surface = NfcPanel,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                NfcRestartScreen()
            }
        }
    }
}

@Composable
private fun NfcRestartScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = NfcBlack) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "NEBULA",
                    color = NfcBlue,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 6.sp
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Privater Container",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Hier entsteht das neue NEBULA-Dateiformat.",
                    color = Color(0xFFB8C7D6),
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(30.dp))
                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = Color(0xFF18364A),
                        disabledContentColor = Color(0xFF8FCFF2)
                    )
                ) {
                    Text(
                        text = "Container erstellen",
                        modifier = Modifier.padding(vertical = 8.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Das neue .NFC-Format wird von Grund auf entwickelt. " +
                        "Die bisherige Tresor-Technik ist nicht mehr aktiv.",
                    color = Color(0xFF8293A5),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
