package de.firetvstick2k2.nebulastream

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.lifecycleScope
import de.firetvstick2k2.nebulastream.licensing.NebulaLicenseGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val NebulaBlack = Color(0xFF000000)
private val NebulaPanel = Color(0xFF080B12)
private val NeonBlue = Color(0xFF00A8FF)
private val NeonBlueSoft = Color(0xFF69C9FF)
private val MutedText = Color(0xFF9AA9B8)

data class TvChannel(
    val name: String,
    val streamUrl: String,
    val group: String = "Allgemein",
    val logo: String = "",
    val tvgId: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NebulaTheme {
                NebulaLicenseGate {
                    NebulaHome(
                        initialChannels = loadChannels(),
                        onImportText = ::importFromUrl,
                        onImportFile = ::importFromFile,
                        onChannelsChanged = ::saveChannels
                    )
                }
            }
        }
    }

    private fun loadChannels(): List<TvChannel> {
        val raw = getSharedPreferences("nebula_library", MODE_PRIVATE)
            .getString("channels", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                TvChannel(item.optString("name"), item.optString("url"),
                    item.optString("group", "Allgemein"), item.optString("logo"),
                    item.optString("tvgId"))
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun saveChannels(channels: List<TvChannel>) {
        val array = JSONArray()
        channels.forEach { channel ->
            array.put(JSONObject().apply {
                put("name", channel.name)
                put("url", channel.streamUrl)
                put("group", channel.group)
                put("logo", channel.logo)
                put("tvgId", channel.tvgId)
            })
        }
        getSharedPreferences("nebula_library", MODE_PRIVATE)
            .edit().putString("channels", array.toString()).apply()
    }

    private fun importFromFile(uri: Uri, onResult: (Result<List<TvChannel>>) -> Unit) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        parseM3u(it.readText())
                    } ?: error("Die Datei konnte nicht geöffnet werden.")
                }
            }
            onResult(result)
        }
    }

    private fun importFromUrl(address: String, onResult: (Result<List<TvChannel>>) -> Unit) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val parsed = Uri.parse(address.trim())
                    require(parsed.scheme == "https" || parsed.scheme == "http") {
                        "Bitte eine gültige HTTP- oder HTTPS-Playlist-Adresse eingeben."
                    }
                    val connection = URL(address.trim()).openConnection() as HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 20000
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", "NebulaStream/0.1 Android")
                    try {
                        require(connection.responseCode in 200..299) {
                            "Serverantwort: HTTP ${connection.responseCode}"
                        }
                        val content = connection.inputStream.bufferedReader(Charsets.UTF_8).use {
                            it.readText()
                        }
                        parseM3u(content)
                    } finally { connection.disconnect() }
                }
            }
            onResult(result)
        }
    }
}

internal fun parseM3u(content: String): List<TvChannel> {
    val lines = content.removePrefix("\uFEFF").lineSequence().map { it.trim() }.toList()
    require(lines.any { it.equals("#EXTM3U", ignoreCase = true) }) {
        "Das ist keine gültige M3U/M3U8-Playlist (Kopfzeile #EXTM3U fehlt)."
    }
    val channels = mutableListOf<TvChannel>()
    var pendingName: String? = null
    var pendingGroup = "Allgemein"
    var pendingLogo = ""
    var pendingTvgId = ""
    for (line in lines) {
        if (line.isBlank()) continue
        if (line.startsWith("#EXTINF", ignoreCase = true)) {
            val comma = line.indexOf(',')
            val attributes = if (comma >= 0) line.substring(0, comma) else line
            pendingName = if (comma >= 0) line.substring(comma + 1).trim() else "Unbekannter Sender"
            pendingGroup = Regex("""group-title="([^"]*)"""").find(attributes)
                ?.groupValues?.get(1)?.ifBlank { "Allgemein" } ?: "Allgemein"
            pendingLogo = Regex("""tvg-logo="([^"]*)"""").find(attributes)?.groupValues?.get(1).orEmpty()
            pendingTvgId = Regex("""tvg-id="([^"]*)"""").find(attributes)?.groupValues?.get(1).orEmpty()
        } else if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
            pendingGroup = line.substringAfter(':').trim().ifBlank { "Allgemein" }
        } else if (!line.startsWith("#") && pendingName != null) {
            if (line.startsWith("http://", true) || line.startsWith("https://", true) ||
                line.startsWith("rtsp://", true)) {
                channels += TvChannel(pendingName!!.ifBlank { "Unbekannter Sender" },
                    line, pendingGroup, pendingLogo, pendingTvgId)
            }
            pendingName = null
            pendingGroup = "Allgemein"
            pendingLogo = ""
            pendingTvgId = ""
        }
    }
    require(channels.isNotEmpty()) { "Die Playlist enthält keine lesbaren Sender mit Stream-Adressen." }
    return channels
}

@Composable
private fun NebulaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NeonBlue, onPrimary = NebulaBlack, secondary = NeonBlueSoft,
            background = NebulaBlack, surface = NebulaPanel,
            onBackground = Color.White, onSurface = Color.White,
            onSurfaceVariant = MutedText, outline = NeonBlue.copy(alpha = 0.65f)
        ),
        content = content
    )
}

@Composable
private fun NebulaHome(
    initialChannels: List<TvChannel>,
    onImportText: (String, (Result<List<TvChannel>>) -> Unit) -> Unit,
    onImportFile: (Uri, (Result<List<TvChannel>>) -> Unit) -> Unit,
    onChannelsChanged: (List<TvChannel>) -> Unit
) {
    val channels = remember { mutableStateListOf<TvChannel>().apply { addAll(initialChannels) } }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showEpg by remember { mutableStateOf(false) }
    var selectedChannel by remember { mutableStateOf<TvChannel?>(null) }
    var playlistUrl by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedGroup by remember { mutableStateOf("Alle") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loading = true
            onImportFile(uri) { result ->
                loading = false
                result.onSuccess { imported ->
                    channels.clear(); channels.addAll(imported); onChannelsChanged(imported)
                    selectedGroup = "Alle"; message = "${imported.size} Sender erfolgreich importiert."
                }.onFailure { message = it.message ?: "Import fehlgeschlagen." }
            }
        }
    }
    val groups = listOf("Alle") + channels.map { it.group }.distinct().sorted()
    val visibleChannels = if (selectedGroup == "Alle") channels.toList()
        else channels.filter { it.group == selectedGroup }

    Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("NEBULA", color = NeonBlue, fontSize = 15.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                Text("Deine Medienwelt.", fontSize = 29.sp, fontWeight = FontWeight.Bold)
                Text("Tiefschwarz. Neonblau. Ganz deine Welt.",
                    color = NeonBlueSoft, style = MaterialTheme.typography.bodyMedium)
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = NebulaPanel),
                border = BorderStroke(1.dp, NeonBlue.copy(alpha = 0.75f)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("PLAYLIST IMPORT", color = NeonBlue, fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp)
                    Text("M3U und M3U8 – per Datei oder Internetadresse", color = MutedText)
                    Button(
                        onClick = { filePicker.launch(arrayOf("application/x-mpegURL", "audio/x-mpegurl", "text/plain", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonBlue, contentColor = NebulaBlack)
                    ) { Text("Datei auswählen", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { showUrlDialog = true }, modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, NeonBlue),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonBlueSoft)
                    ) { Text("Playlist-URL hinzufügen") }
                    OutlinedButton(
                        onClick = { showEpg = true }, modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, NeonBlue),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonBlueSoft)
                    ) { Text("Programmübersicht / EPG") }
                    if (loading) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = NeonBlue,
                                modifier = Modifier.width(22.dp).height(22.dp), strokeWidth = 2.dp)
                            Text("Playlist wird eingelesen …", color = NeonBlueSoft)
                        }
                    }
                    message?.let {
                        Text(it, color = if (it.contains("erfolgreich")) NeonBlueSoft else Color(0xFFFF8A80))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("SENDER", color = NeonBlue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("${channels.size} gespeichert", color = MutedText,
                    style = MaterialTheme.typography.labelMedium)
            }
            if (channels.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Noch keine Sender vorhanden.\nImportiere deine erste Playlist.", color = MutedText)
                }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { group ->
                        Text(group,
                            color = if (selectedGroup == group) NebulaBlack else NeonBlueSoft,
                            modifier = Modifier.background(
                                if (selectedGroup == group) NeonBlue else NebulaPanel,
                                RoundedCornerShape(50)
                            ).clickable { selectedGroup = group }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(visibleChannels) { channel ->
                        Card(
                            modifier = Modifier.clickable { selectedChannel = channel },
                            colors = CardDefaults.cardColors(containerColor = NebulaPanel),
                            border = BorderStroke(0.7.dp, NeonBlue.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(13.dp)) {
                                Text(channel.name, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(3.dp))
                                Text(channel.group, color = NeonBlueSoft,
                                    style = MaterialTheme.typography.labelSmall)
                                Text("Tippen zum Abspielen", color = MutedText,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedChannel?.let { channel ->
        Dialog(
            onDismissRequest = { selectedChannel = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
                NebulaPlayerScreen(channel = channel, onClose = { selectedChannel = null })
            }
        }
    }

    if (showEpg) {
        Dialog(
            onDismissRequest = { showEpg = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
                EpgScreen(channels = channels.toList(), onClose = { showEpg = false })
            }
        }
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = NebulaPanel,
            title = { Text("Playlist per URL", color = NeonBlue) },
            text = {
                OutlinedTextField(
                    value = playlistUrl, onValueChange = { playlistUrl = it },
                    label = { Text("https://…/playlist.m3u") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = playlistUrl.isNotBlank() && !loading, onClick = {
                    showUrlDialog = false
                    loading = true
                    onImportText(playlistUrl) { result ->
                        loading = false
                        result.onSuccess { imported ->
                            channels.clear(); channels.addAll(imported); onChannelsChanged(imported)
                            selectedGroup = "Alle"; message = "${imported.size} Sender erfolgreich importiert."
                        }.onFailure { message = it.message ?: "Import fehlgeschlagen." }
                    }
                }) { Text("Importieren", color = NeonBlue) }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) { Text("Abbrechen", color = MutedText) }
            }
        )
    }
}
