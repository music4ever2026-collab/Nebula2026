package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PlayerBlue = Color(0xFF087BFF)
private val PlayerCyan = Color(0xFF65E6FF)
private val PlayerMuted = Color(0xFF929EAF)
private val PlayerPanel = Color(0xFF0A1428)

@Composable
fun NebulaMusicPlayerScreen(
    onOpenEqualizer: () -> Unit,
    onOpenLibrary: () -> Unit = {}
) {
    var showBoost by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var boost by remember { mutableIntStateOf(100) }
    var sleepMinutes by remember { mutableIntStateOf(30) }

    Column(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF02050B), Color(0xFF08142B), Color(0xFF080F20)))
        ).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NEBULA MUSIC", color = PlayerBlue, fontSize = 11.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("MP3 PLAYER", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onOpenLibrary) {
                Icon(Icons.Default.FolderOpen, contentDescription = "Musik-Kartei",
                    tint = PlayerCyan, modifier = Modifier.size(25.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().weight(0.9f).clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF102B52), Color(0xFF050A16))))
                .border(1.dp, PlayerBlue.copy(alpha = .55f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Album, contentDescription = null,
                    tint = PlayerBlue.copy(alpha = .8f), modifier = Modifier.size(88.dp))
                Spacer(Modifier.height(8.dp))
                Text("NEBULA AUDIO", color = PlayerCyan, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF102B68), Color(0xFF063E79), Color(0xFF102B68))))
                .border(2.dp, PlayerCyan, RoundedCornerShape(40.dp))
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {}, enabled = false) { Icon(Icons.Default.Shuffle, null, tint = PlayerMuted) }
            IconButton(onClick = {}, enabled = false) { Icon(Icons.Default.SkipPrevious, null, tint = PlayerCyan, modifier = Modifier.size(29.dp)) }
            Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFFE6007E))
                .border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Wiedergabe",
                    tint = Color.White, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = {}, enabled = false) { Icon(Icons.Default.SkipNext, null, tint = PlayerCyan, modifier = Modifier.size(29.dp)) }
            IconButton(onClick = {}, enabled = false) { Icon(Icons.Default.Repeat, null, tint = PlayerMuted) }
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {}, enabled = false) {
                Icon(Icons.Default.FavoriteBorder, null, tint = Color.White, modifier = Modifier.size(27.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Noch kein Titel ausgewählt", color = Color.White, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
                Text("Wähle Musik aus deiner Kartei", color = PlayerMuted, fontSize = 13.sp)
            }
            IconButton(onClick = { showPlaylist = true }) {
                Icon(Icons.Default.PlaylistAdd, null, tint = Color.White, modifier = Modifier.size(27.dp))
            }
        }

        Spacer(Modifier.height(18.dp))
        Slider(value = 0f, onValueChange = {}, enabled = false,
            colors = SliderDefaults.colors(thumbColor = Color.White, disabledThumbColor = Color.White,
                disabledActiveTrackColor = Color.White, disabledInactiveTrackColor = PlayerMuted.copy(alpha = .35f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("00:00", color = PlayerMuted, fontSize = 12.sp)
            Text("--:--", color = PlayerMuted, fontSize = 12.sp)
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            ToolIcon(Icons.Default.Equalizer, "EQ", onOpenEqualizer)
            ToolIcon(Icons.Default.VolumeUp, "BOOST", { showBoost = true })
            ToolIcon(Icons.Default.Timer, "SLEEP", { showSleep = true })
            ToolIcon(Icons.Default.QueueMusic, "TRACKS", { showPlaylist = true })
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showBoost) {
        AlertDialog(
            onDismissRequest = { showBoost = false },
            containerColor = PlayerPanel,
            title = { Text("Lautstärke-Booster", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("$boost %", color = PlayerCyan, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Slider(value = boost.toFloat(), onValueChange = { boost = it.toInt() },
                        valueRange = 0f..200f, steps = 199,
                        colors = SliderDefaults.colors(thumbColor = PlayerBlue, activeTrackColor = PlayerBlue))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(100, 105, 110, 125, 150, 175, 200).forEach { value ->
                            TextButton(onClick = { boost = value }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Text("$value", color = if (boost == value) PlayerCyan else PlayerMuted, fontSize = 10.sp)
                            }
                        }
                    }
                    Text("Über 100 % kann die Klangqualität je nach Gerät und Aufnahme beeinträchtigt werden.",
                        color = PlayerMuted, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showBoost = false }) { Text("OK", color = PlayerCyan) } }
        )
    }

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false }, containerColor = PlayerPanel,
            title = { Text("Sleep-Timer", color = Color.White) },
            text = {
                Column {
                    Text("$sleepMinutes Minuten", color = PlayerCyan, fontSize = 24.sp)
                    Slider(value = sleepMinutes.toFloat(), onValueChange = { sleepMinutes = it.toInt() },
                        valueRange = 5f..180f, steps = 34)
                    Text("Der Timer wird mit der Wiedergabesteuerung verbunden.", color = PlayerMuted, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showSleep = false }) { Text("OK", color = PlayerCyan) } }
        )
    }

    if (showPlaylist) {
        AlertDialog(
            onDismissRequest = { showPlaylist = false }, containerColor = PlayerPanel,
            title = { Text("Aktuelle Playlist / Ordner", color = Color.White) },
            text = { Text("Sobald Titel geladen sind, erscheint hier die Trackliste. Der laufende Titel wird automatisch markiert.", color = PlayerMuted) },
            confirmButton = { TextButton(onClick = { showPlaylist = false }) { Text("SCHLIESSEN", color = PlayerCyan) } }
        )
    }
}

@Composable
private fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Icon(icon, contentDescription = label, tint = PlayerMuted, modifier = Modifier.size(27.dp))
        Text(label, color = PlayerMuted, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}
