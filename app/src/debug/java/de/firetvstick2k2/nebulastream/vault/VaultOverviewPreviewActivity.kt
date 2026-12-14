package de.firetvstick2k2.nebulastream.vault

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VaultBlack = Color(0xFF05080D)
private val VaultPanel = Color(0xFF0B1420)
private val VaultBlue = Color(0xFF00A8FF)
private val VaultBlueSoft = Color(0xFF69C9FF)
private val VaultText = Color(0xFFEAF4FC)
private val VaultMuted = Color(0xFF91A4B5)

class VaultOverviewPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(5, 8, 13)
        window.navigationBarColor = android.graphics.Color.rgb(5, 8, 13)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = VaultBlue, secondary = VaultBlueSoft,
                background = VaultBlack, surface = VaultPanel,
                onPrimary = Color.White, onBackground = VaultText, onSurface = VaultText
            )) {
                Surface(Modifier.fillMaxSize(), color = VaultBlack) {
                    NebulaVaultOverviewPreview()
                }
            }
        }
    }
}

@Composable
private fun NebulaVaultOverviewPreview() {
    var showCreateInfo by remember { mutableStateOf(false) }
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
                    Button(
                        onClick = { showCreateInfo = true },
                        colors = ButtonDefaults.buttonColors(containerColor = VaultBlue),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("  Ersten Tresor erstellen", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text("GESCHÜTZTER PRIVATBEREICH", color = VaultMuted, fontSize = 10.sp, letterSpacing = 1.4.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 22.dp))
        }
        FloatingActionButton(
            onClick = { showCreateInfo = true }, containerColor = VaultBlue, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 58.dp)
        ) { Icon(Icons.Filled.Add, contentDescription = "Tresor erstellen") }
        if (showCreateInfo) {
            AlertDialog(
                onDismissRequest = { showCreateInfo = false },
                title = { Text("Tresor erstellen") },
                text = { Text("Dies ist zunächst die reine Oberflächenvorschau. Die Erstellung im Download-Ordner und die Verschlüsselung werden in einem späteren Schritt angebunden.") },
                confirmButton = { TextButton(onClick = { showCreateInfo = false }) { Text("Verstanden") } },
                containerColor = VaultPanel, titleContentColor = VaultText, textContentColor = VaultMuted
            )
        }
    }
}