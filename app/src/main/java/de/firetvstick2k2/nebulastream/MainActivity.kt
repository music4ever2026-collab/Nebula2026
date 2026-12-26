package de.firetvstick2k2.nebulastream

import android.net.Uri
import android.graphics.BitmapFactory
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.zip.ZipFile
import java.net.URLDecoder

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
    val sources: List<TvStreamSource> = emptyList(),
    val tvgType: String = ""
)

private fun isRadioStream(channel: TvChannel): Boolean {
    val type = channel.tvgType.trim().lowercase()
    if (type in setOf("radio", "audio", "webradio")) return true
    if (type in setOf("tv", "television", "video")) return false
    val description = "${channel.name} ${channel.group} ${channel.tvgId}".lowercase()
    val terms = listOf("radio", "webradio", "web radio", "internet radio", "radio station", "deutschlandfunk", "deutschlandradio", "bbc radio", "wdr 2", "wdr 3", "wdr 4", "wdr 5", "hr info", "ndr info", "br24", "swr1", "swr2")
    if (terms.any { it in description }) return true
    val path = channel.streamUrl.substringBefore('?').substringBefore('#').lowercase()
    return listOf(".mp3", ".aac", ".m4a", ".ogg", ".oga", ".opus", ".flac", ".wav", ".wma", ".pls").any(path::endsWith)
}

data class EbookLibraryItem(
    val uri: String,
    val title: String,
    val format: String,
    val coverPath: String? = null,
    val sourceUri: String? = null,
    val embeddedCoverPath: String? = null,
    val catalogCoverPath: String? = null
)

private fun persistEbookLibrary(context: Context, books: List<EbookLibraryItem>) {
    val json = JSONArray()
    books.forEach { book ->
        json.put(JSONObject().apply {
            put("uri", book.uri)
            put("title", book.title)
            put("format", book.format)
            put("coverPath", book.coverPath ?: "")
            put("sourceUri", book.sourceUri ?: "")
            put("embeddedCoverPath", book.embeddedCoverPath ?: "")
            put("catalogCoverPath", book.catalogCoverPath ?: "")
        })
    }
    context.getSharedPreferences("nebula_ebook_library", Context.MODE_PRIVATE)
        .edit().putString("books", json.toString()).apply()
}

private fun copyEbookToInternalStorage(context: Context, source: Uri, displayName: String, format: String): File {
    val directory = File(context.filesDir, "ebooks").apply { mkdirs() }
    require(directory.isDirectory) { "Der interne Bücherordner konnte nicht angelegt werden." }
    val extension = when (format) { "EPUB" -> "epub"; "PDF" -> "pdf"; else -> "txt" }
    val safeBase = displayName.substringBeforeLast('.', displayName)
        .replace(Regex("[^A-Za-z0-9ÄÖÜäöüß _-]"), "_").trim()
        .take(70).ifBlank { "Buch" }
    val target = File(directory, safeBase + "_" + UUID.randomUUID().toString().take(8) + "." + extension)
    val temporary = File(directory, target.name + ".part")
    try {
        val input = context.contentResolver.openInputStream(source)
            ?: error("Die ausgewählte Datei konnte nicht geöffnet werden.")
        input.use { from -> temporary.outputStream().use { to -> from.copyTo(to) } }
        require(temporary.length() > 0L) { "Die ausgewählte Buchdatei ist leer." }
        if (format == "EPUB") {
            temporary.inputStream().use { stream ->
                val signature = ByteArray(2)
                require(stream.read(signature) == 2 && signature[0] == 0x50.toByte() && signature[1] == 0x4B.toByte()) {
                    "Die Datei enthält kein gültiges EPUB/ZIP-Format."
                }
            }
        } else if (format == "PDF") {
            temporary.inputStream().use { stream ->
                val signature = ByteArray(5)
                require(stream.read(signature) == 5 && String(signature, Charsets.US_ASCII) == "%PDF-") {
                    "Die Datei enthält kein gültiges PDF-Format."
                }
            }
        }
        check(temporary.renameTo(target)) { "Die Buchdatei konnte nicht vollständig gespeichert werden." }
        return target
    } catch (error: Throwable) {
        temporary.delete()
        target.delete()
        throw error
    }
}



private fun extractEpubCoverToInternalStorage(epubFile: File, filesDir: File): String? = runCatching {
    val directory = File(filesDir, "ebook_covers").apply { mkdirs() }
    ZipFile(epubFile).use { zip ->
        val containerEntry = zip.getEntry("META-INF/container.xml") ?: return@use null
        val containerText = zip.getInputStream(containerEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val opfPath = Regex("full-path=[\\\"']([^\\\"']+)[\\\"']", RegexOption.IGNORE_CASE)
            .find(containerText)?.groupValues?.get(1) ?: return@use null
        val opfEntry = zip.getEntry(opfPath) ?: return@use null
        val opfText = zip.getInputStream(opfEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val itemTags = Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(opfText).map { it.value }.toList()
        val coverId = Regex("<meta\\b[^>]*name=[\\\"']cover[\\\"'][^>]*content=[\\\"']([^\\\"']+)", RegexOption.IGNORE_CASE)
            .find(opfText)?.groupValues?.get(1)
        val selected = itemTags.firstOrNull { tag ->
            Regex("properties=[\\\"'][^\\\"']*cover-image", RegexOption.IGNORE_CASE).containsMatchIn(tag)
        } ?: coverId?.let { id ->
            itemTags.firstOrNull { tag -> Regex("id=[\\\"']${Regex.escape(id)}[\\\"']", RegexOption.IGNORE_CASE).containsMatchIn(tag) }
        } ?: itemTags.firstOrNull { tag ->
            Regex("id=[\\\"'][^\\\"']*cover", RegexOption.IGNORE_CASE).containsMatchIn(tag) &&
                Regex("media-type=[\\\"']image/", RegexOption.IGNORE_CASE).containsMatchIn(tag)
        }
        val href = selected?.let { Regex("href=[\\\"']([^\\\"']+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
            ?: return@use null
        val opfDirectory = opfPath.substringBeforeLast('/', "")
        val decodedHref = URLDecoder.decode(href.substringBefore('#').substringBefore('?'), "UTF-8")
        val pathParts = mutableListOf<String>()
        var invalidPath = false
        (opfDirectory + "/" + decodedHref).split('/').forEach { part ->
            when (part) {
                "", "." -> Unit
                ".." -> if (pathParts.isEmpty()) invalidPath = true else pathParts.removeAt(pathParts.lastIndex)
                else -> pathParts += part
            }
        }
        if (invalidPath || pathParts.isEmpty()) return@use null
        val normalized = pathParts.joinToString("/")
        val coverEntry = zip.getEntry(normalized) ?: return@use null
        if (coverEntry.size <= 0L || coverEntry.size > 15L * 1024L * 1024L) return@use null
        val bytes = zip.getInputStream(coverEntry).use { it.readBytes() }
        if (bytes.size !in 1..(15 * 1024 * 1024)) return@use null
        val extension = when {
            coverEntry.name.endsWith(".png", true) -> ".png"
            coverEntry.name.endsWith(".webp", true) -> ".webp"
            else -> ".jpg"
        }
        val target = File(directory, "epub_cover_" + UUID.randomUUID().toString() + extension)
        val temp = File(directory, target.name + ".part")
        temp.writeBytes(bytes)
        check(temp.renameTo(target))
        target.absolutePath
    }
}.getOrNull()

data class TvPlaylist(
    val id: String,
    val name: String,
    val channels: List<TvChannel>
)

class MainActivity : ComponentActivity() {
    var isInPipMode by mutableStateOf(false)
        private set
    private var videoPipActive = false
    private val playlistStorageGate = Any()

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
                    NebulaPermissionNotice {
                    NebulaHome(
                        initialPlaylists = library.first,
                        initialActiveId = library.second,
                        initialLiveTvChannels = cachedLiveTv,
                        initialLiveTvUpdatedAt = liveTvCacheUpdated,
                        onImportText = ::importFromUrl,
                        onImportFile = ::importFromFile,
                        onLoadLiveTv = ::loadNebulaLiveTv,
                        onPlaylistsChanged = ::savePlaylists,
                        onPlaylistNameChanged = ::savePlaylistNameOnly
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
                            c.optString("group", "Allgemein"), c.optString("logo"), c.optString("tvgId"),
                            tvgType = c.optString("tvgType"))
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
                    c.optString("group", "Allgemein"), c.optString("logo"), c.optString("tvgId"),
                    tvgType = c.optString("tvgType"))
            }
            if (channels.isEmpty()) emptyList<TvPlaylist>() to null
            else {
                val migrated = TvPlaylist(UUID.randomUUID().toString(), "Meine Playlist", channels)
                listOf(migrated) to migrated.id
            }
        } catch (_: Exception) { emptyList<TvPlaylist>() to null }
    }

    private fun serializePlaylists(playlists: List<TvPlaylist>): String {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val channels = JSONArray()
            playlist.channels.forEach { c ->
                channels.put(JSONObject().apply {
                    put("name", c.name); put("url", c.streamUrl); put("group", c.group)
                    put("logo", c.logo); put("tvgId", c.tvgId); put("tvgType", c.tvgType)
                })
            }
            array.put(JSONObject().apply {
                put("id", playlist.id); put("name", playlist.name); put("channels", channels)
            })
        }
        return array.toString()
    }

    private fun savePlaylists(playlists: List<TvPlaylist>, activeId: String?) {
        val serialized = serializePlaylists(playlists)
        synchronized(playlistStorageGate) {
            getSharedPreferences("nebula_library", MODE_PRIVATE).edit()
                .putString("playlists", serialized)
                .putString("active_playlist", activeId)
                .apply()
        }
    }

    // Rename only the selected entry. Preserve stored unknown fields, all
    // channel/source objects and active selection. Called on Dispatchers.IO.
    private fun savePlaylistNameOnly(snapshot: List<TvPlaylist>, activeId: String?, id: String, name: String): Boolean {
        val updated = renamePlaylistById(snapshot, id, name) ?: return false
        if (updated === snapshot) return true
        val prefs = getSharedPreferences("nebula_library", MODE_PRIVATE)
        val raw = prefs.getString("playlists", null)
        val legacy = if (raw == null) prefs.getString("channels", null) else null
        val patched = if (raw != null) patchPlaylistNameJson(raw, snapshot, id, name)
            else if (legacy != null && snapshot.size == 1) serializePlaylists(updated) else null
        if (patched == null) return false
        return synchronized(playlistStorageGate) {
            if (prefs.getString("playlists", null) != raw ||
                (raw == null && prefs.getString("channels", null) != legacy)) return@synchronized false
            val editor = prefs.edit().putString("playlists", patched)
            if (raw == null) editor.putString("active_playlist", activeId)
            editor.commit()
        }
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
                    item.optString("tvgId"), streamSources, item.optString("tvgType"))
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
                        val identity = channel.tvgId.trim().lowercase().ifBlank {
                            channel.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                        }
                        val key = (if (isRadioStream(channel)) "radio:" else "tv:") + identity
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
                        group = if (isRadioStream(first)) first.group else liveTvLanguage(first),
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
                            put("tvgType", channel.tvgType)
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
    var pendingTvgType = ""

    fun resetPending() {
        pendingName = null
        pendingGroup = "Allgemein"
        pendingLogo = ""
        pendingTvgId = ""
        pendingTvgType = ""
    }

    for (line in lines) {
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                val comma = m3uMetadataComma(line)
                val attributes = if (comma >= 0) line.substring(0, comma) else line
                pendingName = if (comma >= 0) line.substring(comma + 1).trim()
                    .ifBlank { "Unbekannter Sender" } else "Unbekannter Sender"
                pendingGroup = Regex("""group-title="([^"]*)"""").find(attributes)
                    ?.groupValues?.get(1)?.ifBlank { "Allgemein" } ?: "Allgemein"
                pendingLogo = Regex("""tvg-logo="([^"]*)"""").find(attributes)
                    ?.groupValues?.get(1).orEmpty()
                pendingTvgId = Regex("""tvg-id="([^"]*)"""").find(attributes)
                    ?.groupValues?.get(1).orEmpty()
                pendingTvgType = Regex("""tvg-type="([^"]*)"""").find(attributes)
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
                channels += TvChannel(name, line, pendingGroup, pendingLogo, pendingTvgId, tvgType = pendingTvgType)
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
    onPlaylistsChanged: (List<TvPlaylist>, String?) -> Unit,
    onPlaylistNameChanged: (List<TvPlaylist>, String?, String, String) -> Boolean
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val playlists = remember { mutableStateListOf<TvPlaylist>().apply { addAll(initialPlaylists) } }
    var activeId by remember { mutableStateOf(initialActiveId ?: initialPlaylists.firstOrNull()?.id) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var showMainMenu by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renamePlaylistId by remember { mutableStateOf<String?>(null) }
    var renameBusy by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf(false) }
    val renameScope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEpg by remember { mutableStateOf(false) }
    var showEpgSettings by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var logoGalleryChannel by remember { mutableStateOf<TvChannel?>(null) }
    var showBrowser by remember { mutableStateOf(false) }
    var showDiscovery by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf("TV") }
    val commanderLandscape = selectedSection == "Explorer" &&
        LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val hostActivity = context as? ComponentActivity
    DisposableEffect(commanderLandscape, hostActivity) {
        val activityWindow = hostActivity?.window
        val controller = activityWindow?.let { WindowInsetsControllerCompat(it, hostActivity.window.decorView) }
        if (activityWindow != null && controller != null) {
            if (commanderLandscape) {
                WindowCompat.setDecorFitsSystemWindows(activityWindow, false)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(activityWindow, true)
            }
        }
        onDispose {
            if (activityWindow != null && controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(activityWindow, true)
            }
        }
    }
    var vaultHeaderTapCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(vaultHeaderTapCount) {
        if (vaultHeaderTapCount > 0) {
            delay(2200)
            vaultHeaderTapCount = 0
        }
    }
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
    var exportId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var confirmExport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var exportBusy by remember { mutableStateOf(false) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        val snapshot = playlists.firstOrNull { it.id == exportId }
        exportId = null
        if (uri != null && snapshot != null) {
            exportBusy = true
            renameScope.launch {
                try {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            val temp = File.createTempFile("m3u_export_", ".tmp", context.cacheDir)
                            try {
                                temp.outputStream().buffered().use { writeM3u(snapshot, it) }
                                val output = context.contentResolver.openOutputStream(uri, "wt")
                                    ?: error("No output")
                                output.use { to -> temp.inputStream().use { from -> from.copyTo(to) } }
                            } finally { temp.delete() }
                        }.isSuccess
                    }
                    val feedback = context.getString(if (saved) R.string.playlist_export_saved else R.string.playlist_export_error)
                    android.widget.Toast.makeText(context, feedback, android.widget.Toast.LENGTH_LONG).show()
                } finally { exportBusy = false }
            }
        }
    }
    if (confirmExport) {
        AlertDialog(
            onDismissRequest = { confirmExport = false; exportId = null },
            title = { Text(stringResource(R.string.menu_export_playlist)) },
            text = { Text(stringResource(R.string.playlist_export_hint)) },
            confirmButton = { TextButton(onClick = {
                confirmExport = false
                val selected = playlists.firstOrNull { it.id == exportId }
                if (selected != null) {
                    try { exportPicker.launch(m3uExportFileName(selected.name)) }
                    catch (_: Exception) {
                        exportId = null
                        android.widget.Toast.makeText(context, R.string.playlist_export_error, android.widget.Toast.LENGTH_LONG).show()
                    }
                } else exportId = null
            }) { Text(stringResource(R.string.menu_export_playlist)) } },
            dismissButton = { TextButton(onClick = { confirmExport = false; exportId = null }) {
                Text(stringResource(R.string.playlist_cancel))
            } }
        )
    }
    var ebookLibrary by remember {
        mutableStateOf(runCatching {
            val saved = context.getSharedPreferences("nebula_ebook_library", Context.MODE_PRIVATE).getString("books", "[]") ?: "[]"
            val array = JSONArray(saved)
            (0 until array.length()).map { i -> val item = array.getJSONObject(i); EbookLibraryItem(item.getString("uri"), item.getString("title"), item.getString("format"), item.optString("coverPath").takeIf { it.isNotBlank() }, item.optString("sourceUri").takeIf { it.isNotBlank() }, item.optString("embeddedCoverPath").takeIf { it.isNotBlank() }, item.optString("catalogCoverPath").takeIf { it.isNotBlank() }) }
        }.getOrDefault(emptyList()))
    }
    LaunchedEffect(Unit) {
        val migrated = withContext(Dispatchers.IO) {
            var changed = false
            val result = ebookLibrary.map { book ->
                runCatching {
                    val currentUri = Uri.parse(book.uri)
                    val currentFile = if (currentUri.scheme == "file") File(currentUri.path.orEmpty()) else null
                    val ownedRoot = File(context.filesDir, "ebooks").canonicalFile
                    val alreadyOwned = currentFile?.let { file ->
                        runCatching { file.canonicalFile.parentFile == ownedRoot && file.isFile }.getOrDefault(false)
                    } == true
                    if (alreadyOwned) book
                    else {
                        val source = if (currentUri.scheme == "content" || currentUri.scheme == "file") currentUri else null
                        if (source == null) book else {
                            val migratedFile = copyEbookToInternalStorage(context, source, book.title, book.format)
                            changed = true
                            book.copy(uri = Uri.fromFile(migratedFile).toString(), sourceUri = book.sourceUri ?: book.uri)
                        }
                    }
                }.getOrElse { book }
            }
            if (changed) result else null
        }
        if (migrated != null) {
            persistEbookLibrary(context, migrated)
            ebookLibrary = migrated
        }
    }
    var selectedGroup by remember { mutableStateOf("Alle") }
    var isNebulaLiveTv by remember { mutableStateOf(false) }
    var liveChannels by remember { mutableStateOf(initialLiveTvChannels) }
    var liveLoading by remember { mutableStateOf(false) }
    var liveUpdatedAt by remember { mutableLongStateOf(initialLiveTvUpdatedAt) }
    var liveMessage by remember { mutableStateOf<String?>(null) }
    var liveSearchQuery by remember { mutableStateOf("") }
    var liveMediaFilter by remember { mutableStateOf("Alle") }
    var liveTvPanelExpanded by remember { mutableStateOf(true) }

    val isLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val activePlaylist = playlists.firstOrNull { it.id == activeId } ?: playlists.firstOrNull()
    val channels = if (isNebulaLiveTv) liveChannels.filter { channel ->
        when (liveMediaFilter) {
            "Fernsehen" -> !isRadioStream(channel)
            "Radio" -> isRadioStream(channel)
            else -> true
        }
    } else activePlaylist?.channels.orEmpty()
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
        message = context.getString(R.string.playlist_import_saved, imported.size, cleanName)
    }

    fun saveDiscoveryItem(channel: TvChannel) {
        val current = playlists.firstOrNull { it.id == activeId }
        if (current != null) {
            if (current.channels.none { it.streamUrl == channel.streamUrl }) {
                persist(playlists.map { if (it.id == current.id) it.copy(channels = it.channels + channel) else it }, current.id)
            }
        } else {
            val entry = TvPlaylist(UUID.randomUUID().toString(), "Rocky Discovery – Dokus", listOf(channel))
            persist(playlists.toList() + entry, entry.id)
        }
        message = context.getString(R.string.discovery_saved_to_playlist)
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
                }.onFailure { message = it.message ?: context.getString(R.string.playlist_import_failed) }
            }
        }
    }
    var pendingCoverBook by remember { mutableStateOf<EbookLibraryItem?>(null) }
    val ebookCoverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val targetBook = pendingCoverBook
        pendingCoverBook = null
        if (uri != null && targetBook != null) runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            require(mime.startsWith("image/")) { "Bitte eine Bilddatei auswählen." }
            val directory = File(context.filesDir, "ebook_covers").apply { mkdirs() }
            val coverFile = File(directory, "cover_" + UUID.randomUUID().toString() + ".img")
            val tempFile = File(directory, coverFile.name + ".part")
            try {
                val input = context.contentResolver.openInputStream(uri) ?: error("Das Bild konnte nicht geöffnet werden.")
                input.use { from -> tempFile.outputStream().use { to -> from.copyTo(to) } }
                require(tempFile.length() in 1..(12L * 1024L * 1024L)) { "Das Bild ist leer oder größer als 12 MB." }
                val imageBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tempFile.absolutePath, imageBounds)
                require(imageBounds.outWidth > 0 && imageBounds.outHeight > 0) { "Die ausgewählte Datei enthält kein lesbares Bild." }
                check(tempFile.renameTo(coverFile)) { "Das Cover konnte nicht gespeichert werden." }
            } catch (error: Throwable) {
                tempFile.delete()
                coverFile.delete()
                throw error
            }
            val updated = ebookLibrary.map { current ->
                if (current.uri == targetBook.uri) current.copy(coverPath = coverFile.absolutePath) else current
            }
            persistEbookLibrary(context, updated)
            ebookLibrary = updated
            targetBook.coverPath?.let { old ->
                val oldFile = File(old)
                val root = File(context.filesDir, "ebook_covers").canonicalFile
                if (runCatching { oldFile.canonicalFile.parentFile == root }.getOrDefault(false)) oldFile.delete()
            }
            message = "Cover für „${targetBook.title}“ gespeichert."
        }.onFailure { message = it.message ?: "Cover konnte nicht gespeichert werden." }
    }
    val ebookPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if(c.moveToFirst()) c.getString(0) else null }.orEmpty().ifBlank { "Book" }
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val ext = name.substringAfterLast('.', "").lowercase()
            val format = when { ext=="epub" || mime=="application/epub+zip" -> "EPUB"; ext=="pdf" || mime=="application/pdf" -> "PDF"; ext=="txt" || mime.startsWith("text/") -> "TXT"; else -> error(context.getString(R.string.reader_import_invalid)) }
            val localFile = copyEbookToInternalStorage(context, uri, name, format)
            val importedCover = if (format == "EPUB") extractEpubCoverToInternalStorage(localFile, context.filesDir) else null
            val book = EbookLibraryItem(Uri.fromFile(localFile).toString(), name.substringBeforeLast('.', name), format, sourceUri = uri.toString(), embeddedCoverPath = importedCover)
            val updated = ebookLibrary.filterNot { it.sourceUri == book.sourceUri || it.uri == book.uri } + book
            persistEbookLibrary(context, updated)
            ebookLibrary=updated
            message=context.getString(R.string.reader_import_success,book.title)
        }.onFailure { message=it.message ?: context.getString(R.string.reader_import_failed) }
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
                .then(if (commanderLandscape) Modifier else Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars))
        ) {
            if (!divxFullscreenActive && !commanderLandscape) Row(
                Modifier.fillMaxWidth().background(NebulaPanel)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("☰", color = NeonBlue, fontSize = 23.sp,
                    modifier = Modifier.clickable { showMainMenu = true }.padding(end = 11.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name), color = NeonBlue, fontSize = 12.sp,
                        fontWeight = FontWeight.Black, letterSpacing = 0.5.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(
                        selectedSection,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = if (BuildConfig.PERSONAL_EDITION && selectedSection == "Explorer") {
                            Modifier.clickable {
                                vaultHeaderTapCount += 1
                                if (vaultHeaderTapCount >= 6) {
                                    vaultHeaderTapCount = 0
                                    NebulaDiagnosticLogger.writeAsync(context, "VAULT", "Hidden Explorer title entry activated")
                                    runCatching {
                                        context.startActivity(Intent().setClassName(
                                            context,
                                            "de.firetvstick2k2.nebulastream.vault.VaultGateActivity"
                                        ))
                                    }.onFailure {
                                        NebulaDiagnosticLogger.writeAsync(context, "VAULT", "Could not open private area", "ERROR")
                                    }
                                }
                            }
                        } else Modifier
                    )
                }
                NebulaHeaderActionRegistry.actions.forEach { action ->
                    key(action.id) { action.content() }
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
                                    "Rocky Live TV",
                                    color = if (isNebulaLiveTv) NebulaBlack else NeonBlueSoft,
                                    modifier = Modifier.background(
                                        if (isNebulaLiveTv) NeonBlue else NebulaPanel,
                                        RoundedCornerShape(50.dp)
                                    ).clickable {
                                        isNebulaLiveTv = true
                                        liveMediaFilter = "Alle"
                                        selectedGroup = "Alle"
                                        liveMessage = if (liveChannels.isEmpty()) {
                                            context.getString(R.string.tv_live_no_saved_list_prompt)
                                        } else {
                                            context.getString(R.string.tv_live_cached_list_status, liveChannels.size)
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
                            Text(if (isNebulaLiveTv) "ROCKY LIVE TV" else stringResource(R.string.tv_live_section_header), color = NeonBlue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text(if (isNebulaLiveTv) stringResource(R.string.tv_live_count, channels.size) else stringResource(R.string.tv_live_saved_count, channels.size), color = MutedText,
                                style = MaterialTheme.typography.labelMedium)
                        }
                        if (isNebulaLiveTv) {
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Alle", "Fernsehen", "Radio").forEach { filter ->
                                    val selected = liveMediaFilter == filter
                                    val label = when (filter) {
                                        "Alle" -> stringResource(R.string.live_filter_all)
                                        "Fernsehen" -> stringResource(R.string.live_filter_tv)
                                        else -> stringResource(R.string.live_filter_radio)
                                    }
                                    Text(label, color = if (selected) NebulaBlack else NeonBlueSoft,
                                        modifier = Modifier.background(if (selected) NeonBlue else NebulaPanel, RoundedCornerShape(50))
                                            .clickable { liveMediaFilter = filter; selectedGroup = "Alle"; selectedChannel = null }
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (liveUpdatedAt > 0L) stringResource(R.string.tv_live_last_updated, java.text.DateFormat.getDateTimeInstance(
                                                java.text.DateFormat.SHORT,
                                                java.text.DateFormat.SHORT
                                            ).format(java.util.Date(liveUpdatedAt)))
                                        else stringResource(R.string.tv_live_not_saved),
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
                                        liveMessage = context.getString(R.string.tv_live_refresh_started)
                                        onLoadLiveTv { result ->
                                            liveLoading = false
                                            result.onSuccess {
                                                liveChannels = it
                                                liveUpdatedAt = System.currentTimeMillis()
                                                liveMessage = context.getString(R.string.tv_live_refresh_success, it.size)
                                            }.onFailure {
                                                liveMessage = context.getString(R.string.tv_live_refresh_failed_preserved)
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonBlue, contentColor = NebulaBlack
                                    )
                                ) { Text(if (liveLoading) stringResource(R.string.tv_refreshing) else stringResource(R.string.tv_refresh_stations)) }
                            }
                            OutlinedTextField(
                                value = liveSearchQuery,
                                onValueChange = { liveSearchQuery = it },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                singleLine = true,
                                placeholder = { Text(stringResource(R.string.tv_search_hint), color = MutedText) },
                                trailingIcon = {
                                    if (liveSearchQuery.isNotEmpty()) {
                                        TextButton(onClick = { liveSearchQuery = "" }) { Text(stringResource(R.string.tv_clear_search), color = NeonBlue) }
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
                                    if (isNebulaLiveTv && searchTerm.isNotBlank()) stringResource(R.string.tv_live_no_search_results, searchTerm)
                                    else if (isNebulaLiveTv && liveMediaFilter == "Radio") stringResource(R.string.tv_live_empty_radio)
                                    else if (isNebulaLiveTv) stringResource(R.string.tv_live_empty_tv)
                                    else if (playlists.isEmpty()) stringResource(R.string.tv_playlist_empty_state)
                                    else stringResource(R.string.tv_category_empty_state),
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
                                                        stringResource(R.string.tv_live_stream_sources, channel.group, channel.sources.size)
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
                "Reader" -> Box(Modifier.weight(1f).fillMaxSize()) {
                    NebulaEbookReaderScreen(
                        books = ebookLibrary,
                        onBookDownloaded = { title, file ->
                            // Persist the EPUB first. Cover extraction/download is deliberately a separate phase.
                            val imported = EbookLibraryItem(Uri.fromFile(file).toString(), title, "EPUB")
                            val updated = ebookLibrary.filterNot { it.uri == imported.uri } + imported
                            persistEbookLibrary(context, updated)
                            ebookLibrary = updated
                            message = "„$title“ wurde ins Bücherregal übernommen."
                        },
                        onBookCoverDownloaded = { title, file, catalogCoverPath ->
                            val importedCover = extractEpubCoverToInternalStorage(file, context.filesDir)
                            val fileUri = Uri.fromFile(file).toString()
                            val updated = ebookLibrary.map { book ->
                                if (book.uri == fileUri) book.copy(
                                    embeddedCoverPath = importedCover,
                                    catalogCoverPath = catalogCoverPath
                                ) else book
                            }
                            persistEbookLibrary(context, updated)
                            ebookLibrary = updated
                            message = "Cover für „$title“ wurde ergänzt."
                        },
                        onChooseCover = { book ->
                            pendingCoverBook = book
                            ebookCoverPicker.launch("image/*")
                        },
                        onRemoveCustomCover = { book ->
                            val updated = ebookLibrary.map { current ->
                                if (current.uri == book.uri) current.copy(coverPath = null) else current
                            }
                            persistEbookLibrary(context, updated)
                            ebookLibrary = updated
                            book.coverPath?.let { cover ->
                                val coverFile = File(cover)
                                val coverRoot = File(context.filesDir, "ebook_covers").canonicalFile
                                if (runCatching { coverFile.canonicalFile.parentFile == coverRoot }.getOrDefault(false)) coverFile.delete()
                            }
                            message = "Automatisches Cover für „${book.title}“ wieder aktiviert."
                        },
                        onRemoveBook = { book ->
                            val localFile = runCatching { File(Uri.parse(book.uri).path.orEmpty()) }.getOrNull()
                            val ebookRoot = File(context.filesDir, "ebooks").canonicalFile
                            if (localFile != null && runCatching { localFile.canonicalFile.parentFile == ebookRoot }.getOrDefault(false)) localFile.delete()
                            listOfNotNull(book.coverPath, book.catalogCoverPath, book.embeddedCoverPath).forEach { cover ->
                                val coverFile = File(cover)
                                val coverRoot = File(context.filesDir, "ebook_covers").canonicalFile
                                if (runCatching { coverFile.canonicalFile.parentFile == coverRoot }.getOrDefault(false)) coverFile.delete()
                            }
                            val progressKey = "position_" + book.uri.hashCode().toUInt().toString(16)
                            context.getSharedPreferences("nebula_reader_progress", Context.MODE_PRIVATE).edit().remove(progressKey).apply()
                            val updated = ebookLibrary.filterNot { it.uri == book.uri }
                            persistEbookLibrary(context, updated)
                            ebookLibrary = updated
                            message = "„${book.title}“ wurde aus Rocky Media Center entfernt."
                        }
                    )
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

            if (!divxFullscreenActive && !playerFullscreen && !commanderLandscape) {
                Row(
                    Modifier.fillMaxWidth()
                        .height(43.dp)
                        .background(NebulaPanel)
                        .padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val navItemWidth = maxWidth / 8
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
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
                            "Explorer" to "📁",
                            "Reader" to "📚"
                        ).forEach { (label, glyph) ->
                            val selected = selectedSection == label
                            Column(
                                Modifier.width(navItemWidth).fillMaxHeight()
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
                onDeletePlaylist = { playlist -> deletePlaylistId = playlist.id; showDeleteDialog = true },
                onRenamePlaylist = { playlist ->
                    if (!loading && !renameBusy) {
                        renamePlaylistId = playlist.id; renameValue = playlist.name
                        renameError = false; showRenameDialog = true
                    }
                },
                onExportPlaylist = { playlist ->
                    if (!exportBusy && exportId == null) {
                        showMainMenu = false; exportId = playlist.id; confirmExport = true
                    }
                },
                onImportEbooks = { showMainMenu = false; ebookPicker.launch(arrayOf("application/epub+zip", "application/pdf", "text/plain")) }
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
                Text(stringResource(R.string.playlist_channels_found, pendingChannels?.size ?: 0))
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
        onDismissRequest = { if (!renameBusy) { showRenameDialog = false; renamePlaylistId = null } }, containerColor = NebulaPanel,
        title = { Text(stringResource(R.string.playlist_rename_title), color = NeonBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = renameValue, onValueChange = { renameValue = it.take(100); renameError = false },
                    label = { Text(stringResource(R.string.playlist_new_name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), enabled = !renameBusy)
                Text(stringResource(R.string.playlist_rename_hint), color = MutedText)
                if (renameError) Text(stringResource(R.string.playlist_rename_error), color = Color(0xFFFF8A80))
                if (renameBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(
            enabled = !loading && !renameBusy && renamePlaylistId?.let { validPlaylistName(playlists, it, renameValue) } == true,
            onClick = {
                val id = renamePlaylistId ?: return@TextButton
                val snapshot = playlists.toList()
                val updated = renamePlaylistById(snapshot, id, renameValue) ?: return@TextButton
                val selected = activeId
                val requested = renameValue.trim()
                renameBusy = true; renameError = false
                renameScope.launch {
                    try {
                        val saved = withContext(Dispatchers.IO) { onPlaylistNameChanged(snapshot, selected, id, requested) }
                        if (saved && playlists.toList() == snapshot) {
                            val index = playlists.indexOfFirst { it.id == id }
                            if (index >= 0) playlists[index] = updated[index]
                            showRenameDialog = false; renamePlaylistId = null
                        } else renameError = true
                    } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                    catch (_: Exception) { renameError = true }
                    finally { renameBusy = false }
                }
            }) { Text(stringResource(R.string.playlist_save), color = NeonBlue) } },
        dismissButton = { TextButton(enabled = !renameBusy, onClick = { showRenameDialog = false; renamePlaylistId = null }) { Text(stringResource(R.string.playlist_cancel), color = MutedText) } }
    )

    if (showDeleteDialog) AlertDialog(
        onDismissRequest = { showDeleteDialog = false }, containerColor = NebulaPanel,
        title = { Text(stringResource(R.string.playlist_delete_confirm), color = Color(0xFFFF8A80)) },
        text = { Text(stringResource(R.string.playlist_delete_description, playlists.firstOrNull { it.id == deletePlaylistId }?.name ?: "Playlist")) },
        confirmButton = { TextButton(onClick = {
            val targetId = deletePlaylistId
            val remaining = playlists.filterNot { it.id == targetId }
            val nextId = remaining.firstOrNull()?.id
            persist(remaining, nextId); selectedGroup = "Alle"; showDeleteDialog = false; deletePlaylistId = null
            message = context.getString(if (remaining.isEmpty()) R.string.playlist_all_deleted else R.string.playlist_deleted)
        }) { Text(stringResource(R.string.playlist_delete_final), color = Color(0xFFFF8A80)) } },
        dismissButton = { TextButton(onClick = { showDeleteDialog = false; deletePlaylistId = null }) { Text(stringResource(R.string.playlist_cancel), color = MutedText) } }
    )
}

@Composable
private fun NebulaPermissionNotice(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("nebula_permission_assistant", Context.MODE_PRIVATE)
    }
    var showNotice by remember {
        mutableStateOf(
            !preferences.getBoolean("notice_shown", false) &&
                !preferences.getBoolean("completed", false)
        )
    }

    val runtimePermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        preferences.edit().putBoolean("notice_shown", true).apply()
        showNotice = false
    }

    content()

    if (showNotice) {
        AlertDialog(
            onDismissRequest = {
                preferences.edit().putBoolean("notice_shown", true).apply()
                showNotice = false
            },
            title = {
                Text(
                    stringResource(R.string.permissions_title),
                    color = NeonBlue,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(stringResource(R.string.permissions_intro), color = Color.White)
                    PermissionNoticeRow(R.string.permission_microphone_title, R.string.permission_microphone_body)
                    PermissionNoticeRow(R.string.permission_audio_title, R.string.permission_audio_body)
                    PermissionNoticeRow(R.string.permission_video_title, R.string.permission_video_body)
                    PermissionNoticeRow(R.string.permission_notifications_title, R.string.permission_notifications_body)
                    PermissionNoticeRow(R.string.permission_exact_alarm_title, R.string.permission_exact_alarm_body)
                    PermissionNoticeRow(R.string.permission_storage_title, R.string.permission_storage_body)
                    Text(
                        stringResource(R.string.permissions_optional),
                        color = MutedText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val missing = runtimePermissions.filter {
                        context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isNotEmpty()) {
                        permissionLauncher.launch(missing.toTypedArray())
                    } else {
                        preferences.edit().putBoolean("notice_shown", true).apply()
                        showNotice = false
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        }
                    }
                }) {
                    Text(stringResource(R.string.permissions_continue), color = NeonBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    preferences.edit().putBoolean("notice_shown", true).apply()
                    showNotice = false
                }) {
                    Text(stringResource(R.string.permissions_later), color = MutedText)
                }
            },
            containerColor = NebulaPanel,
            titleContentColor = Color.White,
            textContentColor = Color.White
        )
    }
}

@Composable
private fun PermissionNoticeRow(titleId: Int, bodyId: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(titleId),
            color = NeonBlueSoft,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            stringResource(bodyId),
            color = MutedText,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
