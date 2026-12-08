package de.firetvstick2k2.nebulastream

import android.net.Uri
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import android.os.Bundle
import android.os.Build
import android.app.PictureInPictureParams
import android.util.Rational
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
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

data class TvStreamSource(
    val url: String,
    val provider: String
)

data class TvChannel(
    val name: String,
    val streamUrl: String,
    val group: String = "Allgemein",
    val logo: String = "",
    val tvgId: String = "",
    val sources: List<TvStreamSource> = emptyList()
)

data class TvPlaylist(
    val id: String,
    val name: String,
    val channels: List<TvChannel>
)

class MainActivity : ComponentActivity() {
    var isInPipMode by mutableStateOf(false)
        private set
    private var videoPipActive = false

    fun setVideoPipActive(active: Boolean) {
        videoPipActive = active
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setAutoEnterEnabled(active)
            }
            runCatching { setPictureInPictureParams(params.build()) }
        }
    }

    override fun onStart() {
        super.onStart()
        NebulaWidgetLog.writeAsync(this, "APP_LIFECYCLE", "onStart")
    }

    override fun onResume() {
        super.onResume()
        NebulaWidgetLog.writeAsync(this, "APP_LIFECYCLE", "onResume")
    }

    override fun onPause() {
        NebulaWidgetLog.writeAsync(this, "APP_LIFECYCLE", "onPause")
        super.onPause()
    }

    override fun onStop() {
        NebulaWidgetLog.writeAsync(this, "APP_LIFECYCLE", "onStop")
        super.onStop()
    }

    override fun onUserLeaveHint() {
        NebulaWidgetLog.writeAsync(this, "APP_LIFECYCLE", "onUserLeaveHint")
        super.onUserLeaveHint()
        if (videoPipActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NebulaWidgetLog.installCrashHandler(this)
        NebulaWidgetLog.writeAsync(this, "APP_LIFECYCLE", "onCreate savedInstanceState=${savedInstanceState != null}")
        NebulaDiagnosticLogger.writeAsync(this, "SYSTEM", "Device=" + Build.MANUFACTURER + " " + Build.MODEL + "; Android=" + Build.VERSION.RELEASE + "; SDK=" + Build.VERSION.SDK_INT)
        val localePrefs = getSharedPreferences("nebula_settings", MODE_PRIVATE)
        val savedLocale = localePrefs.getString("app_language", null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ owns the app language through LocaleManager.
            // Restore the legacy preference only when no app locale has been set yet.
            val localeManager = getSystemService(android.app.LocaleManager::class.java)
            val systemAppLocales = localeManager.applicationLocales
            if (systemAppLocales.isEmpty) {
                val initialLocale = savedLocale ?: "de"
                localePrefs.edit().putString("app_language", initialLocale).apply()
                localeManager.applicationLocales = android.os.LocaleList.forLanguageTags(initialLocale)
            } else {
                localePrefs.edit().putString("app_language", systemAppLocales[0].language).apply()
            }
        } else {
            val legacyLocale = savedLocale ?: "de"
            localePrefs.edit().putString("app_language", legacyLocale).apply()
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(legacyLocale))
        }
        val library = loadPlaylists()
        val cachedLiveTv = loadCachedLiveTv()
        val liveTvCacheUpdated = getSharedPreferences("nebula_library", MODE_PRIVATE)
            .getLong("live_tv_cache_updated", 0L)
        setContent {
            NebulaTheme {
                NebulaLicenseGate {
                    NebulaPermissionAssistant {
                    NebulaHome(
                        initialPlaylists = library.first,
                        initialActiveId = library.second,
                        initialLiveTvChannels = cachedLiveTv,
                        initialLiveTvUpdatedAt = liveTvCacheUpdated,
                        onImportText = ::importFromUrl,
                        onImportFile = ::importFromFile,
                        onLoadLiveTv = ::loadNebulaLiveTv,
                        onPlaylistsChanged = ::savePlaylists
                    )
                    }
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

    private fun loadCachedLiveTv(): List<TvChannel> {
        val saved = getSharedPreferences("nebula_library", MODE_PRIVATE)
            .getString("live_tv_cache", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(saved)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val alternatives = item.optJSONArray("sources") ?: JSONArray()
                val streamSources = (0 until alternatives.length()).map { sourceIndex ->
                    val source = alternatives.getJSONObject(sourceIndex)
                    TvStreamSource(source.optString("url"), source.optString("provider", "Unbekannte Quelle"))
                }.filter { it.url.isNotBlank() }
                TvChannel(item.optString("name"), item.optString("url"),
                    item.optString("group", "Weitere Sprachen"), item.optString("logo"),
                    item.optString("tvgId"), streamSources)
            }
        }.getOrDefault(emptyList())
    }

    private fun loadNebulaLiveTv(onResult: (Result<List<TvChannel>>) -> Unit) {
        NebulaDiagnosticLogger.writeAsync(this, "NETWORK", "Live-TV refresh started")
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val sources = listOf(
                    "Broadcast Atlas" to "https://broadcastatlas.com/data/playlists/DE.m3u",
                    "M3U Player Pro" to "https://m3uplayerpro.com/free-streams/de/playlist.m3u"
                )
                val combined = mutableListOf<TvChannel>()
                val sourceErrors = mutableListOf<String>()
                sources.forEach { (provider, address) ->
                    runCatching {
                        val connection = URL(address).openConnection() as HttpURLConnection
                        connection.connectTimeout = 12000
                        connection.readTimeout = 18000
                        connection.instanceFollowRedirects = true
                        connection.setRequestProperty("User-Agent", "NebulaStream/1.0 Android")
                        try {
                            require(connection.responseCode in 200..299) {
                                "HTTP ${connection.responseCode}"
                            }
                            parseM3u(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                                .map { channel ->
                                    channel.copy(sources = listOf(TvStreamSource(channel.streamUrl, provider)))
                                }
                        } finally { connection.disconnect() }
                    }.onSuccess { combined += it }
                        .onFailure { sourceErrors += "${provider}: ${it.message ?: "unbekannter Fehler"}" }
                }

                val grouped = linkedMapOf<String, MutableList<TvChannel>>()
                combined.asSequence()
                    .filter { it.streamUrl.startsWith("https://", true) }
                    .filterNot {
                        val value = "${it.name} ${it.streamUrl}".lowercase()
                        value.contains("youtube.com") || value.contains("googlevideo.com") ||
                            value.contains("dazn") || value.contains("drm") ||
                            value.contains("visit-x") || value.contains("adult")
                    }
                    .forEach { channel ->
                        val key = channel.tvgId.trim().lowercase().ifBlank {
                            channel.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                        }
                        if (key.isNotBlank()) grouped.getOrPut(key) { mutableListOf() }.add(channel)
                    }

                val fresh = grouped.values.map { matches ->
                    val first = matches.first()
                    val variants = matches.flatMap { entry ->
                        entry.sources.ifEmpty { listOf(TvStreamSource(entry.streamUrl, "Unbekannte Quelle")) }
                    }.groupBy { it.url.trim().lowercase() }
                        .map { (_, sameUrl) ->
                            TvStreamSource(
                                sameUrl.first().url,
                                sameUrl.map { it.provider }.distinct().joinToString(" + ")
                            )
                        }
                    first.copy(
                        group = liveTvLanguage(first),
                        sources = variants
                    )
                }

                if (fresh.isNotEmpty()) {
                    val cache = JSONArray()
                    fresh.forEach { channel ->
                        cache.put(JSONObject().apply {
                            put("name", channel.name)
                            put("url", channel.streamUrl)
                            put("group", channel.group)
                            put("logo", channel.logo)
                            put("tvgId", channel.tvgId)
                            put("sources", JSONArray().apply {
                                channel.sources.forEach { source ->
                                    put(JSONObject().apply {
                                        put("url", source.url)
                                        put("provider", source.provider)
                                    })
                                }
                            })
                        })
                    }
                    getSharedPreferences("nebula_library", MODE_PRIVATE).edit()
                        .putString("live_tv_cache", cache.toString())
                        .putLong("live_tv_cache_updated", System.currentTimeMillis())
                        .apply()
                    Result.success(fresh)
                } else {
                    Result.failure(IllegalStateException(
                        if (sourceErrors.isNotEmpty())
                            "Aktualisierung fehlgeschlagen: ${sourceErrors.joinToString("; ")}"
                        else "Die Quellen haben keine geeigneten HTTPS-Sender geliefert."
                    ))
                }
            }
            result.onSuccess { NebulaDiagnosticLogger.writeAsync(this@MainActivity, "NETWORK", "Live-TV refresh completed; channels=" + it.size) }
                .onFailure { NebulaDiagnosticLogger.writeAsync(this@MainActivity, "NETWORK", "Live-TV refresh failed: " + (it.message ?: "unknown"), "ERROR") }
            onResult(result)
        }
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
        NebulaDiagnosticLogger.writeAsync(this, "PLAYLIST", "Playlist URL import started")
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

private fun liveTvLanguage(channel: TvChannel): String {
    val value = "${channel.name} ${channel.group} ${channel.tvgId}".lowercase()
    val compact = value.replace(Regex("[^a-z0-9]+"), " ").trim()
    return when {
        Regex("""(^|\\s)(de|deu|ger|german|deutsch|germany|deutschland)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".de", true) ||
            listOf("ard", "das erste", "zdf", "3sat", "arte", "phoenix", "kika", "ndr", "wdr", "swr", "br fernsehen", "hr fernsehen", "mdr", "rbb", "tagesschau", "welt", "ntv", "rtl", "prosieben", "sat 1", "kabel eins", "vox", "super rtl", "sixx", "servus tv").any { it in value } -> "Deutsch"
        Regex("""(^|\\s)(en|eng|engb|english|uk|gb|us|usa|united kingdom|united states)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".uk", true) || channel.tvgId.endsWith(".us", true) ||
            listOf("bbc", "itv", "channel 4", "sky news", "cnn", "fox news", "abc news", "cbs", "nbc", "bloomberg", "cnbc", "discovery channel").any { it in value } -> "Englisch"
        Regex("""(^|\\s)(fr|fra|fre|french|france)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".fr", true) || listOf("france 2", "france 3", "tf1", "bfm tv", "cnews").any { it in value } -> "Französisch"
        Regex("""(^|\\s)(es|spa|spanish|spain|espana)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".es", true) || listOf("rtve", "antena 3", "la sexta", "telecinco").any { it in value } -> "Spanisch"
        Regex("""(^|\\s)(it|ita|italian|italy|italia)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".it", true) || listOf("rai 1", "rai 2", "canale 5", "italia 1").any { it in value } -> "Italienisch"
        Regex("""(^|\\s)(nl|nld|dut|dutch|netherlands|nederland)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".nl", true) || listOf("npo 1", "npo 2", "rtl nederland").any { it in value } -> "Niederländisch"
        Regex("""(^|\\s)(pl|pol|polish|poland|polska)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".pl", true) -> "Polnisch"
        Regex("""(^|\\s)(tr|tur|turkish|turkey|turkiye)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".tr", true) -> "Türkisch"
        Regex("""(^|\\s)(ru|rus|russian|russia)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".ru", true) -> "Russisch"
        Regex("""(^|\\s)(pt|por|portuguese|portugal|br|brazil)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".pt", true) || channel.tvgId.endsWith(".br", true) -> "Portugiesisch"
        Regex("""(^|\\s)(ar|ara|arabic|arab)(\\s|$)""").containsMatchIn(compact) ||
            channel.tvgId.endsWith(".ar", true) -> "Arabisch"
        else -> "Weitere Sprachen"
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
    initialLiveTvChannels: List<TvChannel>,
    initialLiveTvUpdatedAt: Long,
    onImportText: (String, (Result<List<TvChannel>>) -> Unit) -> Unit,
    onImportFile: (Uri, (Result<List<TvChannel>>) -> Unit) -> Unit,
    onLoadLiveTv: ((Result<List<TvChannel>>) -> Unit) -> Unit,
    onPlaylistsChanged: (List<TvPlaylist>, String?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val playlists = remember { mutableStateListOf<TvPlaylist>().apply { addAll(initialPlaylists) } }
    var activeId by remember { mutableStateOf(initialActiveId ?: initialPlaylists.firstOrNull()?.id) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showMainMenu by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEpg by remember { mutableStateOf(false) }
    var showEpgSettings by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var logoGalleryChannel by remember { mutableStateOf<TvChannel?>(null) }
    var showBrowser by remember { mutableStateOf(false) }
    var showDiscovery by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf("TV") }
    LaunchedEffect(selectedSection) {
        NebulaWidgetLog.writeAsync(context, "MENU", "section selected=$selectedSection")
        val module = when (selectedSection) {
            "Browser" -> "BROWSER"
            "Radio" -> "INTERNET_RADIO"
            "DivX" -> "AUDIO_VIDEO"
            "Aktuell" -> "EPG"
            else -> "APP"
        }
        NebulaDiagnosticLogger.writeAsync(context, module, "Section opened: " + selectedSection)
    }
    var deletePlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedChannel by remember { mutableStateOf<TvChannel?>(null) }
    var playerFullscreen by remember { mutableStateOf(false) }
    var divxFullscreenActive by remember { mutableStateOf(false) }
    var playlistUrl by remember { mutableStateOf("") }
    var playlistName by remember { mutableStateOf("") }
    var renameValue by remember { mutableStateOf("") }
    var pendingChannels by remember { mutableStateOf<List<TvChannel>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedGroup by remember { mutableStateOf("Alle") }
    var isNebulaLiveTv by remember { mutableStateOf(false) }
    var liveChannels by remember { mutableStateOf(initialLiveTvChannels) }
    var liveLoading by remember { mutableStateOf(false) }
    var liveUpdatedAt by remember { mutableLongStateOf(initialLiveTvUpdatedAt) }
    var liveMessage by remember { mutableStateOf<String?>(null) }
    var liveSearchQuery by remember { mutableStateOf("") }
    var liveTvPanelExpanded by remember { mutableStateOf(true) }

    val isLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val activePlaylist = playlists.firstOrNull { it.id == activeId } ?: playlists.firstOrNull()
    val channels = if (isNebulaLiveTv) liveChannels else activePlaylist?.channels.orEmpty()
    fun persist(updated: List<TvPlaylist>, selected: String?) {
        NebulaDiagnosticLogger.writeAsync(context, "PLAYLIST", "Playlist library changed; playlists=" + updated.size)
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
    val groupFilteredChannels = if (selectedGroup == "Alle") channels else channels.filter { it.group == selectedGroup }
    val searchTerm = liveSearchQuery.trim()
    val visibleChannels = if (searchTerm.isBlank()) groupFilteredChannels else groupFilteredChannels.filter { channel ->
        val searchableText = buildString {
            append(channel.name).append(' ')
            append(channel.group).append(' ')
            append(channel.tvgId).append(' ')
            append(channel.logo).append(' ')
            channel.sources.forEach { append(it.provider).append(' ') }
        }
        searchableText.contains(searchTerm, ignoreCase = true)
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .background(NebulaBlack)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            if (!divxFullscreenActive) Row(
                Modifier.fillMaxWidth().background(NebulaPanel)
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("☰", color = NeonBlue, fontSize = 27.sp,
                    modifier = Modifier.clickable { showMainMenu = true }.padding(end = 16.dp))
                Column(Modifier.weight(1f)) {
                    Text("NEBULA", color = NeonBlue, fontSize = 15.sp,
                        fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                    Text(selectedSection, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }

            when (selectedSection) {
                "TV" -> {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                        if (!playerFullscreen) selectedChannel?.let { channel ->
                            NebulaPlayerScreen(
                                channel = channel,
                                playlistChannels = channels,
                                embedded = true,
                                onChannelSelected = { selectedChannel = it },
                                onFullscreen = { playerFullscreen = true },
                                onClose = { selectedChannel = null; playerFullscreen = false }
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                playlists.forEach { playlist ->
                                    Text(
                                        playlist.name,
                                        color = if (!isNebulaLiveTv && playlist.id == activePlaylist?.id) NebulaBlack else NeonBlueSoft,
                                        modifier = Modifier.background(
                                            if (!isNebulaLiveTv && playlist.id == activePlaylist?.id) NeonBlue else NebulaPanel,
                                            RoundedCornerShape(50)
                                        ).clickable {
                                            isNebulaLiveTv = false
                                            activeId = playlist.id
                                            selectedGroup = "Alle"
                                            onPlaylistsChanged(playlists.toList(), activeId)
                                        }.padding(horizontal = 13.dp, vertical = 9.dp),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Text(
                                    "NEBULA Live TV",
                                    color = if (isNebulaLiveTv) NebulaBlack else NeonBlueSoft,
                                    modifier = Modifier.background(
                                        if (isNebulaLiveTv) NeonBlue else NebulaPanel,
                                        RoundedCornerShape(50.dp)
                                    ).clickable {
                                        isNebulaLiveTv = true
                                        selectedGroup = "Alle"
                                        liveMessage = if (liveChannels.isEmpty()) {
                                            "Noch keine gespeicherte Senderliste. Bitte manuell aktualisieren."
                                        } else {
                                            "${liveChannels.size} gespeicherte Sender · automatisches Update deaktiviert"
                                        }
                                    }.padding(horizontal = 13.dp, vertical = 9.dp),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Text(
                                if (liveTvPanelExpanded) "⌃" else "⌄",
                                color = NeonBlue,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(NebulaPanel, RoundedCornerShape(50))
                                    .clickable { liveTvPanelExpanded = !liveTvPanelExpanded }
                                    .padding(horizontal = 15.dp, vertical = 5.dp)
                            )
                        }
                        if (liveTvPanelExpanded) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isNebulaLiveTv) "NEBULA LIVE TV" else "SENDER", color = NeonBlue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text(if (isNebulaLiveTv) "${channels.size} Sender" else "${channels.size} gespeichert", color = MutedText,
                                style = MaterialTheme.typography.labelMedium)
                        }
                        if (isNebulaLiveTv) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (liveUpdatedAt > 0L) "Zuletzt aktualisiert: " +
                                            java.text.DateFormat.getDateTimeInstance(
                                                java.text.DateFormat.SHORT,
                                                java.text.DateFormat.SHORT
                                            ).format(java.util.Date(liveUpdatedAt))
                                        else "Noch keine Senderliste gespeichert",
                                        color = MutedText,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Text(stringResource(R.string.tv_update_off), color = NeonBlueSoft,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                                Button(
                                    enabled = !liveLoading,
                                    onClick = {
                                        liveLoading = true
                                        liveMessage = "Senderliste wird manuell aktualisiert …"
                                        onLoadLiveTv { result ->
                                            liveLoading = false
                                            result.onSuccess {
                                                liveChannels = it
                                                liveUpdatedAt = System.currentTimeMillis()
                                                liveMessage = "${it.size} Sender gespeichert · Update abgeschlossen"
                                            }.onFailure {
                                                liveMessage = (it.message ?: "Update fehlgeschlagen.") +
                                                    " Die bisher gespeicherte Liste bleibt erhalten."
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonBlue, contentColor = NebulaBlack
                                    )
                                ) { Text(if (liveLoading) "Aktualisiere …" else stringResource(R.string.tv_refresh_stations)) }
                            }
                            OutlinedTextField(
                                value = liveSearchQuery,
                                onValueChange = { liveSearchQuery = it },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                singleLine = true,
                                placeholder = { Text(stringResource(R.string.tv_search_hint), color = MutedText) },
                                trailingIcon = {
                                    if (liveSearchQuery.isNotEmpty()) {
                                        TextButton(onClick = { liveSearchQuery = "" }) { Text("Löschen", color = NeonBlue) }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = NeonBlue,
                                    unfocusedBorderColor = NeonBlue.copy(alpha = 0.45f),
                                    cursorColor = NeonBlue,
                                    focusedPlaceholderColor = MutedText,
                                    unfocusedPlaceholderColor = MutedText
                                )
                            )
                        }
                        }
                        if (groups.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }
                        if (liveLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                CircularProgressIndicator(color = NeonBlue, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.tv_loading_live), color = NeonBlueSoft)
                            }
                        }
                        liveMessage?.let { Text(it, color = NeonBlueSoft, style = MaterialTheme.typography.labelSmall) }
                        if (loading) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                CircularProgressIndicator(color = NeonBlue,
                                    modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.tv_loading_playlist), color = NeonBlueSoft)
                            }
                        }
                        message?.let { Text(it, color = NeonBlueSoft, style = MaterialTheme.typography.labelSmall) }
                        if (visibleChannels.isEmpty() && !liveLoading) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (isNebulaLiveTv && searchTerm.isNotBlank()) "Keine Sender für „$searchTerm“ gefunden."
                                    else if (isNebulaLiveTv) "NEBULA Live TV konnte keine Sender laden.\nBitte Internetverbindung prüfen."
                                    else if (playlists.isEmpty()) "Noch keine Playlist vorhanden.\nImport über das Menü möglich."
                                    else "In dieser Kategorie sind keine Sender vorhanden.",
                                    color = MutedText
                                )
                            }
                        } else if (visibleChannels.isNotEmpty()) {
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(visibleChannels) { channel ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            NebulaDiagnosticLogger.writeAsync(context, "LIVE_TV", "Channel selected: " + channel.name)
                                            selectedChannel = channel; playerFullscreen = false
                                        },
                                        colors = CardDefaults.cardColors(containerColor = NebulaPanel),
                                        border = BorderStroke(1.dp, if (selectedChannel?.streamUrl == channel.streamUrl) NeonBlue else NeonBlue.copy(alpha = 0.35f)),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth().padding(13.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            TvChannelLogo(channel, onClick = { logoGalleryChannel = channel })
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(channel.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                Text(
                                                    if (isNebulaLiveTv && channel.sources.size > 1)
                                                        "${channel.group} · ${channel.sources.size} Stream-Quellen"
                                                    else channel.group,
                                                    color = NeonBlueSoft,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            Text(stringResource(R.string.tv_play), color = MutedText,
                                                style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "Aktuell" -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    EpgScreen(onClose = { selectedSection = "TV" }, onChooseLogo = { logoGalleryChannel = it })
                }
                "Radio" -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    NebulaRadioScreen()
                }
                "Browser" -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    NebulaBrowserScreen(onClose = { selectedSection = "TV" })
                }
                "Discovery" -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    NebulaDiscoveryScreen(
                        onClose = { selectedSection = "TV" },
                        onPlay = { channel -> selectedChannel = channel; selectedSection = "TV" },
                        onSave = ::saveDiscoveryItem
                    )
                }
                "DivX" -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    NebulaDivxScreen(onFullscreenChanged = { divxFullscreenActive = it })
                }
                "Explorer" -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    NebulaExplorerScreen()
                }
                "MP3" -> Box(Modifier.weight(1f).fillMaxSize()) {
                    var showMusicEqualizer by remember { mutableStateOf(false) }
                    var showMusicLibrary by remember { mutableStateOf(false) }
                    when {
                        showMusicLibrary -> NebulaMusicLibraryScreen(onBack = { showMusicLibrary = false })
                        showMusicEqualizer -> NebulaMusicEqualizerScreen(onClose = { showMusicEqualizer = false })
                        else -> NebulaMusicPlayerScreen(
                            onOpenEqualizer = { showMusicEqualizer = true },
                            onOpenLibrary = { showMusicLibrary = true }
                        )
                    }
                }
            }

            if (!divxFullscreenActive && !playerFullscreen && !(selectedSection == "Aktuell" && isLandscape)) {
                Row(
                    Modifier.fillMaxWidth()
                        .height(43.dp)
                        .background(NebulaPanel)
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            "TV" to "📺",
                            "Aktuell" to "📰",
                            "Radio" to "📻",
                            "Browser" to "🌐",
                            "Discovery" to "✨",
                            "DivX" to "🎬",
                            "MP3" to "🎵",
                            "Explorer" to "📁"
                        ).forEach { (label, glyph) ->
                            val selected = selectedSection == label
                            Column(
                                Modifier.weight(1f).fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) Color(0xFF071A28) else Color.Transparent)
                                    .clickable {
                                        NebulaWidgetLog.writeAsync(context, "MENU",
                                            "tap from=$selectedSection to=$label")
                                        selectedSection = label
                                    }
                                    .padding(vertical = 1.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(glyph, fontSize = 16.sp, lineHeight = 17.sp,
                                    color = if (selected) NeonBlue else MutedText)
                                Text(
                                    label,
                                    maxLines = 1,
                                    fontSize = 8.sp,
                                    lineHeight = 9.sp,
                                    color = if (selected) NeonBlue else MutedText,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }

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
                    selectedSection = "TV"
                    onPlaylistsChanged(playlists.toList(), activeId)
                },
                onImportFile = {
                    showMainMenu = false
                    filePicker.launch(arrayOf("application/x-mpegURL", "audio/x-mpegurl", "text/plain", "*/*"))
                },
                onImportUrl = { showMainMenu = false; showUrlDialog = true },
                onOpenEpg = { showMainMenu = false; selectedSection = "Aktuell" },
                onOpenEpgSettings = { showMainMenu = false; showEpgSettings = true },
                onOpenBackup = {
                    NebulaDiagnosticLogger.writeAsync(context, "BACKUP", "Backup screen opened")
                    showMainMenu = false; showBackup = true
                },
                onSelectGroup = { selectedGroup = it; selectedSection = "TV"; showMainMenu = false },
                onOpenBrowser = { showMainMenu = false; selectedSection = "Browser" },
                onOpenDiscovery = { showMainMenu = false; selectedSection = "Discovery" },
                onOpenPlayer = { showMainMenu = false; selectedSection = "DivX" },
                onDeletePlaylist = { playlist -> deletePlaylistId = playlist.id; showDeleteDialog = true }
            )
        }
    }

    if (playerFullscreen) selectedChannel?.let { channel ->
        Dialog(onDismissRequest = { playerFullscreen = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = NebulaBlack) {
                NebulaPlayerScreen(
                    channel = channel,
                    playlistChannels = channels,
                    onChannelSelected = { selectedChannel = it },
                    onClose = { playerFullscreen = false; selectedChannel = null }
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

    if (showBackup) NebulaBackupDialog(onDismiss = { showBackup = false })

    logoGalleryChannel?.let { channel ->
        TvLogoGalleryDialog(
            channel = channel,
            onDismiss = { logoGalleryChannel = null },
            onChanged = { NebulaDiagnosticLogger.writeAsync(context, "LIVE_TV_LOGO", "Logo assignment updated for " + channel.name) }
        )
    }

    if (showEpgSettings) Dialog(onDismissRequest = { showEpgSettings = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = NebulaBlack) { EpgSettingsScreen(onClose = { showEpgSettings = false }) }
    }

    if (showEpg) Dialog(onDismissRequest = { showEpg = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = NebulaBlack) { EpgScreen(onClose = { showEpg = false }, onChooseLogo = { logoGalleryChannel = it }) }
    }

    if (showUrlDialog) AlertDialog(
        onDismissRequest = { showUrlDialog = false }, containerColor = NebulaPanel,
        title = { Text(stringResource(R.string.playlist_add_url), color = NeonBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = playlistName, onValueChange = { playlistName = it },
                    label = { Text(stringResource(R.string.playlist_url_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = playlistUrl, onValueChange = { playlistUrl = it },
                    label = { Text(stringResource(R.string.playlist_url_hint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = playlistUrl.isNotBlank() && playlistName.isNotBlank() && !loading, onClick = {
            showUrlDialog = false; loading = true
            onImportText(playlistUrl) { result ->
                loading = false
                result.onSuccess { addImported(playlistName, it); playlistUrl = ""; playlistName = "" }
                    .onFailure { message = it.message ?: "Import fehlgeschlagen." }
            }
        }) { Text(stringResource(R.string.playlist_import), color = NeonBlue) } },
        dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text(stringResource(R.string.playlist_cancel), color = MutedText) } }
    )

    if (showNameDialog) AlertDialog(
        onDismissRequest = { showNameDialog = false; pendingChannels = null }, containerColor = NebulaPanel,
        title = { Text(stringResource(R.string.playlist_name_title), color = NeonBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${pendingChannels?.size ?: 0} Sender wurden gefunden.")
                OutlinedTextField(value = playlistName, onValueChange = { playlistName = it },
                    label = { Text(stringResource(R.string.playlist_url_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = playlistName.isNotBlank(), onClick = {
            pendingChannels?.let { addImported(playlistName, it) }
            pendingChannels = null; playlistName = ""; showNameDialog = false
        }) { Text(stringResource(R.string.playlist_save), color = NeonBlue) } },
        dismissButton = { TextButton(onClick = { showNameDialog = false; pendingChannels = null }) { Text(stringResource(R.string.playlist_cancel), color = MutedText) } }
    )

    if (showRenameDialog) AlertDialog(
        onDismissRequest = { showRenameDialog = false }, containerColor = NebulaPanel,
        title = { Text(stringResource(R.string.playlist_rename_title), color = NeonBlue) },
        text = { OutlinedTextField(value = renameValue, onValueChange = { renameValue = it },
            label = { Text(stringResource(R.string.playlist_new_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = renameValue.isNotBlank(), onClick = {
            val updated = playlists.map { if (it.id == activeId) it.copy(name = renameValue.trim()) else it }
            persist(updated, activeId); showRenameDialog = false
        }) { Text(stringResource(R.string.playlist_save), color = NeonBlue) } },
        dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text(stringResource(R.string.playlist_cancel), color = MutedText) } }
    )

    if (showDeleteDialog) AlertDialog(
        onDismissRequest = { showDeleteDialog = false }, containerColor = NebulaPanel,
        title = { Text(stringResource(R.string.playlist_delete_confirm), color = Color(0xFFFF8A80)) },
        text = { Text("„${playlists.firstOrNull { it.id == deletePlaylistId }?.name ?: "Playlist"}“ und ihre gespeicherten Sender werden gelöscht. Andere Playlists bleiben erhalten.") },
        confirmButton = { TextButton(onClick = {
            val targetId = deletePlaylistId
            val remaining = playlists.filterNot { it.id == targetId }
            val nextId = remaining.firstOrNull()?.id
            persist(remaining, nextId); selectedGroup = "Alle"; showDeleteDialog = false; deletePlaylistId = null
            message = if (remaining.isEmpty()) "Alle Playlists wurden gelöscht." else "Playlist gelöscht."
        }) { Text(stringResource(R.string.playlist_delete_final), color = Color(0xFFFF8A80)) } },
        dismissButton = { TextButton(onClick = { showDeleteDialog = false; deletePlaylistId = null }) { Text(stringResource(R.string.playlist_cancel), color = MutedText) } }
    )
}

private enum class NebulaPermissionStep { MICROPHONE, AUDIO, VIDEO, NOTIFICATIONS, EXACT_ALARMS, EXPLORER }

@Composable
private fun NebulaPermissionAssistant(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? ComponentActivity
    val prefs = remember { context.getSharedPreferences("nebula_permission_assistant", Context.MODE_PRIVATE) }
    var finished by remember { mutableStateOf(prefs.getBoolean("completed", false)) }
    var currentStep by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var completedSteps by remember { mutableStateOf<Set<NebulaPermissionStep>>(emptySet()) }
    val steps = remember {
        buildList {
            add(NebulaPermissionStep.MICROPHONE)
            add(NebulaPermissionStep.AUDIO)
            add(NebulaPermissionStep.VIDEO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(NebulaPermissionStep.NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(NebulaPermissionStep.EXACT_ALARMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(NebulaPermissionStep.EXPLORER)
        }
    }

    fun granted(step: NebulaPermissionStep): Boolean = when (step) {
        NebulaPermissionStep.MICROPHONE -> ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        NebulaPermissionStep.AUDIO -> if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        NebulaPermissionStep.VIDEO -> if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        NebulaPermissionStep.NOTIFICATIONS -> Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        NebulaPermissionStep.EXACT_ALARMS -> Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
        NebulaPermissionStep.EXPLORER -> Build.VERSION.SDK_INT < Build.VERSION_CODES.R || android.os.Environment.isExternalStorageManager()
    }

    val runtimeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }

    fun request(step: NebulaPermissionStep) {
        when (step) {
            NebulaPermissionStep.MICROPHONE -> runtimeLauncher.launch(Manifest.permission.RECORD_AUDIO)
            NebulaPermissionStep.AUDIO -> runtimeLauncher.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
            NebulaPermissionStep.VIDEO -> runtimeLauncher.launch(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE)
            NebulaPermissionStep.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) runtimeLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            NebulaPermissionStep.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
                runCatching { settingsLauncher.launch(intent) }.onFailure { refresh++ }
            }
            NebulaPermissionStep.EXPLORER -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName))
                runCatching { settingsLauncher.launch(intent) }.onFailure { refresh++ }
            }
        }
    }

    fun finishAssistant() {
        prefs.edit().putBoolean("completed", true).putLong("completed_at", System.currentTimeMillis()).apply()
        finished = true
    }

    LaunchedEffect(finished, currentStep, refresh) {
        if (!finished) {
            completedSteps = completedSteps + steps.filter { granted(it) }
            while (currentStep < steps.size && steps[currentStep] in completedSteps) currentStep++
            if (currentStep >= steps.size) finishAssistant()
        }
    }

    DisposableEffect(activity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refresh++
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    content()

    if (!finished && currentStep < steps.size) {
        val step = steps[currentStep]
        val (titleId, bodyId) = when (step) {
            NebulaPermissionStep.MICROPHONE -> R.string.permission_microphone_title to R.string.permission_microphone_body
            NebulaPermissionStep.AUDIO -> R.string.permission_audio_title to R.string.permission_audio_body
            NebulaPermissionStep.VIDEO -> R.string.permission_video_title to R.string.permission_video_body
            NebulaPermissionStep.NOTIFICATIONS -> R.string.permission_notifications_title to R.string.permission_notifications_body
            NebulaPermissionStep.EXACT_ALARMS -> R.string.permission_exact_alarm_title to R.string.permission_exact_alarm_body
            NebulaPermissionStep.EXPLORER -> R.string.permission_storage_title to R.string.permission_storage_body
        }
        AlertDialog(
            onDismissRequest = { completedSteps = completedSteps + step; currentStep++; if (currentStep >= steps.size) finishAssistant() },
            title = { Text(stringResource(R.string.permissions_title), color = NeonBlue) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.permissions_step_of, currentStep + 1, steps.size), color = NeonBlueSoft, style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(titleId), fontWeight = FontWeight.Bold)
                    Text(stringResource(bodyId), color = MutedText)
                    if (step == NebulaPermissionStep.EXPLORER) Text(stringResource(R.string.permissions_optional), color = MutedText, style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.permissions_intro), color = MutedText, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { request(step) }) {
                    Text(if (step == NebulaPermissionStep.EXPLORER) stringResource(R.string.permission_all_files_open)
                        else if (step == NebulaPermissionStep.EXACT_ALARMS) stringResource(R.string.permissions_settings)
                        else stringResource(R.string.permissions_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { completedSteps = completedSteps + step; currentStep++; if (currentStep >= steps.size) finishAssistant() else refresh++ }) {
                    Text(stringResource(R.string.permissions_skip), color = MutedText)
                }
            },
            containerColor = NebulaPanel,
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
}
