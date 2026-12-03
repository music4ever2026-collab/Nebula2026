package de.firetvstick2k2.nebulastream

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import java.util.UUID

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

data class TvPlaylist(
    val id: String,
    val name: String,
    val channels: List<TvChannel>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val localePrefs = getSharedPreferences("nebula_settings", MODE_PRIVATE)
        val savedLocale = localePrefs.getString("app_language", null)
        if (savedLocale == null) {
            localePrefs.edit().putString("app_language", "de").apply()
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("de"))
        } else {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(savedLocale))
        }
        val library = loadPlaylists()
        setContent {
            NebulaTheme {
                NebulaLicenseGate {
                    NebulaHome(
                        initialPlaylists = library.first,
                        initialActiveId = library.second,
                        onImportText = ::importFromUrl,
                        onImportFile = ::importFromFile,
                        onPlaylistsChanged = ::savePlaylists
                    )
                }
            }
        }
    }

    private fun loadPlaylists(): Pair<List<TvPlaylist>, String?> {
        val prefs = getSharedPreferences("nebula_library", MODE_PRIVATE)
        val saved = prefs.getString("playlists", null)
        if (saved != null) {
            return try {
                val array = JSONArray(saved)
                val lists = (0 until array.length()).map { i ->
                    val item = array.getJSONObject(i)
                    val entries = item.optJSONArray("channels") ?: JSONArray()
                    val channels = (0 until entries.length()).map { j ->
                        val c = entries.getJSONObject(j)
                        TvChannel(c.optString("name"), c.optString("url"),
                            c.optString("group", "Allgemein"), c.optString("logo"), c.optString("tvgId"))
                    }
                    TvPlaylist(item.optString("id", UUID.randomUUID().toString()),
                        item.optString("name", "Playlist"), channels)
                }
                lists to prefs.getString("active_playlist", lists.firstOrNull()?.id)
            } catch (_: Exception) { emptyList<TvPlaylist>() to null }
        }
        // Migrate the previous single-playlist library without losing its contents.
        val legacy = prefs.getString("channels", null) ?: return emptyList<TvPlaylist>() to null
        return try {
            val array = JSONArray(legacy)
            val channels = (0 until array.length()).map { i ->
                val c = array.getJSONObject(i)
                TvChannel(c.optString("name"), c.optString("url"),
                    c.optString("group", "Allgemein"), c.optString("logo"), c.optString("tvgId"))
            }
            if (channels.isEmpty()) emptyList<TvPlaylist>() to null
            else {
                val migrated = TvPlaylist(UUID.randomUUID().toString(), "Meine Playlist", channels)
                listOf(migrated) to migrated.id
            }
        } catch (_: Exception) { emptyList<TvPlaylist>() to null }
    }

    private fun savePlaylists(playlists: List<TvPlaylist>, activeId: String?) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val channels = JSONArray()
            playlist.channels.forEach { c ->
                channels.put(JSONObject().apply {
                    put("name", c.name); put("url", c.streamUrl); put("group", c.group)
                    put("logo", c.logo); put("tvgId", c.tvgId)
                })
            }
            array.put(JSONObject().apply {
                put("id", playlist.id); put("name", playlist.name); put("channels", channels)
            })
        }
        getSharedPreferences("nebula_library", MODE_PRIVATE).edit()
            .putString("playlists", array.toString())
            .putString("active_playlist", activeId)
            .apply()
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
                        parseM3u(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                    } finally { connection.disconnect() }
                }
            }
            onResult(result)
        }
    }
}

internal fun parseM3u(content: String): List<TvChannel> {
    // Be forgiving with real-world IPTV exports: BOM, blank lines, CRLF and a
    // missing #EXTM3U header are common. We still require at least one usable URL.
    val lines = content.removePrefix("\uFEFF")
        .lineSequence()
        .map { it.trim().removePrefix("\uFEFF").trim() }
        .filter { it.isNotBlank() }
        .toList()

    val channels = mutableListOf<TvChannel>()
    var pendingName: String? = null
    var pendingGroup = "Allgemein"
    var pendingLogo = ""
    var pendingTvgId = ""

    fun resetPending() {
        pendingName = null
        pendingGroup = "Allgemein"
        pendingLogo = ""
        pendingTvgId = ""
    }

    for (line in lines) {
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                val comma = line.indexOf(',')
                val attributes = if (comma >= 0) line.substring(0, comma) else line
                pendingName = if (comma >= 0) line.substring(comma + 1).trim()
                    .ifBlank { "Unbekannter Sender" } else "Unbekannter Sender"
                pendingGroup = Regex("""group-title="([^"]*)"""").find(attributes)
                    ?.groupValues?.get(1)?.ifBlank { "Allgemein" } ?: "Allgemein"
                pendingLogo = Regex("""tvg-logo="([^"]*)"""").find(attributes)
                    ?.groupValues?.get(1).orEmpty()
                pendingTvgId = Regex("""tvg-id="([^"]*)"""").find(attributes)
                    ?.groupValues?.get(1).orEmpty()
            }
            line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                pendingGroup = line.substringAfter(':').trim().ifBlank { "Allgemein" }
            }
            line.startsWith("#") -> {
                // Ignore optional IPTV/VLC/Kodi metadata lines we do not need.
            }
            line.startsWith("http://", true) ||
                line.startsWith("https://", true) ||
                line.startsWith("rtsp://", true) -> {
                val name = pendingName?.ifBlank { "Unbekannter Sender" }
                    ?: line.substringBefore('#')
                        .substringBefore('?')
                        .trimEnd('/')
                        .substringAfterLast('/')
                        .ifBlank { line.substringAfter("://").substringBefore('/').ifBlank { "Sender ${channels.size + 1}" } }
                channels += TvChannel(name, line, pendingGroup, pendingLogo, pendingTvgId)
                resetPending()
            }
            else -> {
                // Ignore unrecognized lines instead of aborting the whole import.
            }
        }
    }

    require(channels.isNotEmpty()) {
        "Keine lesbaren Sender gefunden. Bitte eine M3U/M3U8-Datei mit Stream-Adressen wählen."
    }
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
        ), content = content
    )
}

@Composable
private fun NebulaHome(
    initialPlaylists: List<TvPlaylist>,
    initialActiveId: String?,
    onImportText: (String, (Result<List<TvChannel>>) -> Unit) -> Unit,
    onImportFile: (Uri, (Result<List<TvChannel>>) -> Unit) -> Unit,
    onPlaylistsChanged: (List<TvPlaylist>, String?) -> Unit
) {
    val playlists = remember { mutableStateListOf<TvPlaylist>().apply { addAll(initialPlaylists) } }
    var activeId by remember { mutableStateOf(initialActiveId ?: initialPlaylists.firstOrNull()?.id) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showMainMenu by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEpg by remember { mutableStateOf(false) }
    var showBrowser by remember { mutableStateOf(false) }
    var showDiscovery by remember { mutableStateOf(false) }
    var deletePlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedChannel by remember { mutableStateOf<TvChannel?>(null) }
    var playlistUrl by remember { mutableStateOf("") }
    var playlistName by remember { mutableStateOf("") }
    var renameValue by remember { mutableStateOf("") }
    var pendingChannels by remember { mutableStateOf<List<TvChannel>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedGroup by remember { mutableStateOf("Alle") }

    val activePlaylist = playlists.firstOrNull { it.id == activeId } ?: playlists.firstOrNull()
    val channels = activePlaylist?.channels.orEmpty()
    fun persist(updated: List<TvPlaylist>, selected: String?) {
        playlists.clear(); playlists.addAll(updated); activeId = selected
        onPlaylistsChanged(updated, selected)
    }
    fun addImported(name: String, imported: List<TvChannel>) {
        val cleanName = name.trim().ifBlank { "Neue Playlist" }
        val entry = TvPlaylist(UUID.randomUUID().toString(), cleanName, imported)
        persist(playlists.toList() + entry, entry.id)
        selectedGroup = "Alle"
        message = "${imported.size} Sender in „${cleanName}“ gespeichert."
    }

    fun saveDiscoveryItem(channel: TvChannel) {
        val current = playlists.firstOrNull { it.id == activeId }
        if (current != null) {
            if (current.channels.none { it.streamUrl == channel.streamUrl }) {
                persist(playlists.map { if (it.id == current.id) it.copy(channels = it.channels + channel) else it }, current.id)
            }
        } else {
            val entry = TvPlaylist(UUID.randomUUID().toString(), "Nebula Discovery – Dokus", listOf(channel))
            persist(playlists.toList() + entry, entry.id)
        }
        message = "Dokumentation in deiner Playlist gespeichert."
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loading = true
            onImportFile(uri) { result ->
                loading = false
                result.onSuccess {
                    pendingChannels = it
                    playlistName = ""
                    showNameDialog = true
                }.onFailure { message = it.message ?: "Import fehlgeschlagen." }
            }
        }
    }
    val groups = listOf("Alle") + channels.map { it.group }.distinct().sorted()
    val visibleChannels = if (selectedGroup == "Alle") channels else channels.filter { it.group == selectedGroup }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        if (showMainMenu) {
            NebulaMenuDialog(
                playlists = playlists.toList(),
                activePlaylistId = activePlaylist?.id,
                groups = groups,
                selectedGroup = selectedGroup,
                onDismiss = { showMainMenu = false },
                onSelectPlaylist = { playlist ->
                    activeId = playlist.id
                    selectedGroup = "Alle"
                    onPlaylistsChanged(playlists.toList(), activeId)
                },
                onImportFile = {
                    showMainMenu = false
                    filePicker.launch(arrayOf("application/x-mpegURL", "audio/x-mpegurl", "text/plain", "*/*"))
                },
                onImportUrl = { showMainMenu = false; showUrlDialog = true },
                onOpenEpg = { showMainMenu = false; showEpg = true },
                onSelectGroup = { selectedGroup = it; showMainMenu = false },
                onOpenBrowser = { showMainMenu = false; showBrowser = true },
                onDeletePlaylist = { playlist -> deletePlaylistId = playlist.id; showDeleteDialog = true }
            )
        }
        if (landscape) {
            Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
                Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.fillMaxHeight().fillMaxWidth(0.30f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("NEBULA", color = NeonBlue, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                            Text("Deine Medienwelt.", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = NebulaPanel),
                            border = BorderStroke(1.dp, NeonBlue.copy(alpha = 0.75f)), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("PLAYLIST-VERWALTUNG", color = NeonBlue, fontWeight = FontWeight.Bold)
                                Button(onClick = { filePicker.launch(arrayOf("application/x-mpegURL", "audio/x-mpegurl", "text/plain", "*/*")) },
                                    modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 5.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonBlue, contentColor = NebulaBlack)) { Text("Neue Playlist aus Datei") }
                                OutlinedButton(onClick = { showUrlDialog = true }, modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 5.dp), border = BorderStroke(1.dp, NeonBlue),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonBlueSoft)) { Text("Neue Playlist per URL") }
                                OutlinedButton(onClick = { showEpg = true }, modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 5.dp), border = BorderStroke(1.dp, NeonBlue),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonBlueSoft)) { Text("Programmübersicht / EPG") }
                                Button(onClick = { showDiscovery = true }, modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 5.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonBlue, contentColor = NebulaBlack)) {
                                    Text("Dokumentationen entdecken")
                                }
                                if (loading) Text("Playlist wird eingelesen …", color = NeonBlueSoft)
                                message?.let { Text(it, color = NeonBlueSoft, style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("MEINE PLAYLISTS", color = NeonBlue, fontWeight = FontWeight.Bold)
                            Text("${playlists.size}", color = MutedText)
                        }
                        if (playlists.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Noch keine Playlist vorhanden.", color = MutedText)
                        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(playlists, key = { it.id }) { playlist ->
                                Row(Modifier.fillMaxWidth().background(
                                    if (playlist.id == activePlaylist?.id) Color(0xFF071A28) else NebulaPanel,
                                    RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).clickable {
                                        activeId = playlist.id; selectedGroup = "Alle"
                                        onPlaylistsChanged(playlists.toList(), activeId)
                                    }.padding(vertical = 4.dp)) {
                                        Text(playlist.name, color = if (playlist.id == activePlaylist?.id) NeonBlue else Color.White,
                                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text("${playlist.channels.size} Sender", color = MutedText, style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(onClick = { renameValue = playlist.name; activeId = playlist.id; showRenameDialog = true },
                                        contentPadding = PaddingValues(horizontal = 4.dp)) { Text("✎", color = NeonBlueSoft) }
                                    TextButton(onClick = { deletePlaylistId = playlist.id; showDeleteDialog = true },
                                        contentPadding = PaddingValues(horizontal = 4.dp)) { Text("×", color = Color(0xFFFF8A80)) }
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("SENDER", color = NeonBlue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, fontSize = 16.sp)
                            Text("${channels.size} Sender", color = MutedText)
                        }
                        if (channels.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(if (playlists.isEmpty()) "Importiere links deine erste Playlist." else "Diese Playlist enthält keine Sender.", color = MutedText)
                        } else {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                groups.forEach { group ->
                                    Text(group, color = if (selectedGroup == group) NebulaBlack else NeonBlueSoft,
                                        modifier = Modifier.background(if (selectedGroup == group) NeonBlue else NebulaPanel, RoundedCornerShape(50))
                                            .clickable { selectedGroup = group }.padding(horizontal = 13.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                items(visibleChannels) { channel ->
                                    Card(modifier = Modifier.fillMaxWidth().clickable { selectedChannel = channel },
                                        colors = CardDefaults.cardColors(containerColor = NebulaPanel),
                                        border = BorderStroke(0.7.dp, NeonBlue.copy(alpha = 0.35f)), shape = RoundedCornerShape(12.dp)) {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(channel.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                Text(channel.group, color = NeonBlueSoft, style = MaterialTheme.typography.labelSmall)
                                            }
                                            Text("Abspielen  ›", color = MutedText, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
        Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(42.dp), contentAlignment = Alignment.Center) {
                    Text("NEBULA", color = NeonBlue, fontSize = 18.sp,
                        fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                        Button(
                            onClick = { showDiscovery = true }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonBlue, contentColor = NebulaBlack)
                        ) { Text("Dokumentationen entdecken", fontWeight = FontWeight.Bold) }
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
        }
        // Keep the menu trigger above the full-screen content surface.
        Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
            Text("☰", color = NeonBlue, fontSize = 28.sp,
                modifier = Modifier.clickable { showMainMenu = true }.padding(8.dp))
        }
    }

    selectedChannel?.let { channel ->
        Dialog(onDismissRequest = { selectedChannel = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
                NebulaPlayerScreen(
                    channel = channel,
                    playlistChannels = channels,
                    onChannelSelected = { selectedChannel = it },
                    onClose = { selectedChannel = null }
                )
            }
        }
    }
    if (showBrowser) Dialog(onDismissRequest = { showBrowser = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = NebulaBlack) { NebulaBrowserScreen(onClose = { showBrowser = false }) }
    }

    if (showDiscovery) Dialog(onDismissRequest = { showDiscovery = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        NebulaDiscoveryScreen(
            onClose = { showDiscovery = false },
            onPlay = { channel -> selectedChannel = channel; showDiscovery = false },
            onSave = ::saveDiscoveryItem
        )
    }

    if (showEpg) Dialog(onDismissRequest = { showEpg = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = NebulaBlack) { EpgScreen(channels = channels, onClose = { showEpg = false }) }
    }

    if (showUrlDialog) AlertDialog(
        onDismissRequest = { showUrlDialog = false }, containerColor = NebulaPanel,
        title = { Text("Neue Playlist per URL", color = NeonBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = playlistName, onValueChange = { playlistName = it },
                    label = { Text("Name der Playlist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = playlistUrl, onValueChange = { playlistUrl = it },
                    label = { Text("https://…/playlist.m3u") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = playlistUrl.isNotBlank() && playlistName.isNotBlank() && !loading, onClick = {
            showUrlDialog = false; loading = true
            onImportText(playlistUrl) { result ->
                loading = false
                result.onSuccess { addImported(playlistName, it); playlistUrl = ""; playlistName = "" }
                    .onFailure { message = it.message ?: "Import fehlgeschlagen." }
            }
        }) { Text("Importieren", color = NeonBlue) } },
        dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text("Abbrechen", color = MutedText) } }
    )

    if (showNameDialog) AlertDialog(
        onDismissRequest = { showNameDialog = false; pendingChannels = null }, containerColor = NebulaPanel,
        title = { Text("Playlist benennen", color = NeonBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${pendingChannels?.size ?: 0} Sender wurden gefunden.")
                OutlinedTextField(value = playlistName, onValueChange = { playlistName = it },
                    label = { Text("Name der Playlist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = playlistName.isNotBlank(), onClick = {
            pendingChannels?.let { addImported(playlistName, it) }
            pendingChannels = null; playlistName = ""; showNameDialog = false
        }) { Text("Speichern", color = NeonBlue) } },
        dismissButton = { TextButton(onClick = { showNameDialog = false; pendingChannels = null }) { Text("Abbrechen", color = MutedText) } }
    )

    if (showRenameDialog) AlertDialog(
        onDismissRequest = { showRenameDialog = false }, containerColor = NebulaPanel,
        title = { Text("Playlist umbenennen", color = NeonBlue) },
        text = { OutlinedTextField(value = renameValue, onValueChange = { renameValue = it },
            label = { Text("Neuer Name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = renameValue.isNotBlank(), onClick = {
            val updated = playlists.map { if (it.id == activeId) it.copy(name = renameValue.trim()) else it }
            persist(updated, activeId); showRenameDialog = false
        }) { Text("Speichern", color = NeonBlue) } },
        dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Abbrechen", color = MutedText) } }
    )

    if (showDeleteDialog) AlertDialog(
        onDismissRequest = { showDeleteDialog = false }, containerColor = NebulaPanel,
        title = { Text("Playlist löschen?", color = Color(0xFFFF8A80)) },
        text = { Text("„${playlists.firstOrNull { it.id == deletePlaylistId }?.name ?: "Playlist"}“ und ihre gespeicherten Sender werden gelöscht. Andere Playlists bleiben erhalten.") },
        confirmButton = { TextButton(onClick = {
            val targetId = deletePlaylistId
            val remaining = playlists.filterNot { it.id == targetId }
            val nextId = remaining.firstOrNull()?.id
            persist(remaining, nextId); selectedGroup = "Alle"; showDeleteDialog = false; deletePlaylistId = null
            message = if (remaining.isEmpty()) "Alle Playlists wurden gelöscht." else "Playlist gelöscht."
        }) { Text("Endgültig löschen", color = Color(0xFFFF8A80)) } },
        dismissButton = { TextButton(onClick = { showDeleteDialog = false; deletePlaylistId = null }) { Text("Abbrechen", color = MutedText) } }
    )
}
