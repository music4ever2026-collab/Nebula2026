package de.firetvstick2k2.nebulastream

import android.content.Intent
import androidx.compose.ui.res.stringResource
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

private val DiscoveryBlue = Color(0xFF00A8FF)
private val DiscoveryPanel = Color(0xFF080B12)
private val DiscoveryMuted = Color(0xFF9AA9B8)

internal data class DocumentaryItem(
    val title: String,
    val topic: String,
    val description: String,
    val channel: String,
    val streamUrl: String,
    val websiteUrl: String,
    val durationSeconds: Int,
    val imageUrl: String = "",
    val source: String = "MediathekView",
    val language: String = "Deutsch"
)

internal enum class StreamCheckStatus {
    INVALID_PROTOCOL, HTTP_ERROR, INVALID_HLS, HLS_OK, VIDEO_OK, CONNECTION_ERROR
}

internal data class StreamCheckResult(
    val reachable: Boolean,
    val status: StreamCheckStatus,
    val httpCode: Int? = null
)

/**
 * First Discovery provider: MediathekViewWeb's public search API.
 * Searches title/topic/description/channel and prefers longer entries so
 * documentary-length content appears before short clips.
 */
internal object DocumentaryDiscoveryRepository {
    private val doksiteCache = linkedMapOf<String, List<DocumentaryItem>>()
    private var lastDoksiteRequestAt = 0L

    suspend fun searchAll(query: String): List<DocumentaryItem> {
        val mediathekView = search(query)
        val doksite = runCatching { searchDoksite(query) }.getOrDefault(emptyList())
        return mediathekView + doksite
    }

    /**
     * DOKsite is a metadata catalogue, not a stream provider.
     * Results are cached and requests are limited to one per minute as required
     * by DOKsite. Only records with an actual DOKsite page URL are displayed.
     */
    private suspend fun searchDoksite(query: String): List<DocumentaryItem> =
        withContext(Dispatchers.IO) {
            val term = query.trim()
            require(term.isNotBlank())
            synchronized(doksiteCache) {
                doksiteCache[term]?.let { return@withContext it }
                if (System.currentTimeMillis() - lastDoksiteRequestAt < 60_000L) {
                    return@withContext emptyList()
                }
                lastDoksiteRequestAt = System.currentTimeMillis()
            }
            val address = "https://doksite.de/api/appmediathekenumschau/search.json?q=" +
                URLEncoder.encode(term, "UTF-8") + "&sort=lastminute&si=0"
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.connectTimeout = 12_000
            connection.readTimeout = 18_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "NEBULA-Discovery/1.0 (Android)")
            try {
                val code = connection.responseCode
                require(code in 200..299) { "DOKsite antwortet mit HTTP $code." }
                val root = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                val error = root.optJSONObject("error")
                require(error == null || error.optInt("id", 0) == 0) {
                    "DOKsite meldet einen API-Fehler."
                }
                val payload = root.opt("result")
                val rows = when (payload) {
                    is org.json.JSONArray -> payload
                    is JSONObject -> sequenceOf("results", "entries", "items", "data", "list")
                        .mapNotNull { payload.optJSONArray(it) }.firstOrNull()
                    else -> null
                } ?: sequenceOf("results", "entries", "items", "data")
                    .mapNotNull { root.optJSONArray(it) }.firstOrNull()
                    ?: org.json.JSONArray()

                val parsed = (0 until rows.length()).mapNotNull { index ->
                    val row = rows.optJSONObject(index) ?: return@mapNotNull null
                    fun field(vararg names: String): String = names.asSequence()
                        .map { row.optString(it).trim() }
                        .firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
                    val title = field("title", "name", "titel")
                    var page = field("url", "link", "website", "url_website", "permalink", "detail_url", "href")
                    if (page.startsWith("/")) page = "https://doksite.de$page"
                    if (title.isBlank() || !page.startsWith("https://doksite.de/")) return@mapNotNull null
                    DocumentaryItem(
                        title = title,
                        topic = field("topic", "genre", "category"),
                        description = field("description", "teaser", "summary", "text"),
                        channel = field("provider", "sender", "channel"),
                        streamUrl = "",
                        websiteUrl = page,
                        durationSeconds = row.optInt("duration_seconds", row.optInt("duration", 0)),
                        source = "DOKsite",
                        language = field("language", "sprache")
                    )
                }
                synchronized(doksiteCache) { doksiteCache[term] = parsed }
                parsed
            } finally {
                connection.disconnect()
            }
        }
    suspend fun search(query: String, offset: Int = 0): List<DocumentaryItem> =
        withContext(Dispatchers.IO) {
            require(query.isNotBlank()) { "Bitte einen Suchbegriff eingeben." }
            val connection = (URL("https://mediathekviewweb.de/api/query").openConnection() as HttpURLConnection)
            connection.requestMethod = "POST"
            connection.connectTimeout = 12_000
            connection.readTimeout = 20_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "NebulaDiscovery/0.1 (Android)")
            val body = JSONObject().apply {
                put("queries", org.json.JSONArray().put(JSONObject().apply {
                    put("fields", org.json.JSONArray(listOf("title", "topic", "description", "channel")))
                    put("query", query)
                }))
                put("sortBy", "timestamp")
                put("sortOrder", "desc")
                put("future", false)
                put("offset", offset)
                put("size", 40)
                put("duration_min", 1200)
            }.toString()
            try {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                require(code in 200..299) { "MediathekView antwortet mit HTTP $code." }
                val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(json)
                val result = root.optJSONObject("result") ?: root
                val rows = result.optJSONArray("results") ?: org.json.JSONArray()
                (0 until rows.length()).mapNotNull { index ->
                    val row = rows.optJSONObject(index) ?: return@mapNotNull null
                    val stream = sequenceOf("url_video_hd", "url_video", "url_video_low")
                        .map { row.optString(it) }.firstOrNull { it.startsWith("http") }.orEmpty()
                    if (stream.isBlank()) return@mapNotNull null
                    val title = row.optString("title").ifBlank { "" }
                    DocumentaryItem(
                        title = title,
                        topic = row.optString("topic"),
                        description = row.optString("description"),
                        channel = row.optString("channel"),
                        streamUrl = stream,
                        websiteUrl = row.optString("url_website"),
                        durationSeconds = row.optInt("duration"),
                        source = "MediathekView"
                    )
                }
            } finally {
                connection.disconnect()
            }
        }

    suspend fun checkStream(item: DocumentaryItem): StreamCheckResult =
        withContext(Dispatchers.IO) {
            try {
                val url = URL(item.streamUrl)
                if (url.protocol != "https" && url.protocol != "http") {
                    return@withContext StreamCheckResult(false, StreamCheckStatus.INVALID_PROTOCOL)
                }
                val connection = (url.openConnection() as HttpURLConnection)
                connection.requestMethod = "GET"
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("Range", "bytes=0-8191")
                connection.setRequestProperty("User-Agent", "NebulaDiscovery/0.1 (Android)")
                try {
                    val code = connection.responseCode
                    if (code !in 200..299 && code != 206) {
                        return@withContext StreamCheckResult(false, StreamCheckStatus.HTTP_ERROR, code)
                    }
                    val contentType = connection.contentType.orEmpty()
                    val prefix = (if (code >= 400) connection.errorStream else connection.inputStream)
                        ?.use { input ->
                            val bytes = ByteArray(16 * 1024)
                            val count = input.read(bytes)
                            if (count > 0) String(bytes, 0, count, Charsets.UTF_8) else ""
                        }.orEmpty()
                    val looksLikeHls = contentType.contains("mpegurl", true) ||
                        item.streamUrl.contains(".m3u8", true) || prefix.trimStart().startsWith("#EXTM3U")
                    if (looksLikeHls && !prefix.contains("#EXTM3U")) {
                        StreamCheckResult(false, StreamCheckStatus.INVALID_HLS, code)
                    } else {
                        StreamCheckResult(true, if (looksLikeHls) StreamCheckStatus.HLS_OK else StreamCheckStatus.VIDEO_OK, code)
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (error: Exception) {
                StreamCheckResult(false, StreamCheckStatus.CONNECTION_ERROR)
            }
        }
}

@Composable
internal fun NebulaDiscoveryScreen(
    onClose: () -> Unit,
    onPlay: (TvChannel) -> Unit,
    onSave: (TvChannel) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("media") }
    var results by remember { mutableStateOf<List<DocumentaryItem>>(emptyList()) }
    var checks by remember { mutableStateOf<Map<String, StreamCheckResult>>(emptyMap()) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf(context.getString(R.string.discovery_initial_status)) }

    val categories = listOf(
        Triple("media", stringResource(R.string.menu_media), stringResource(R.string.discovery_search_hint)),
        Triple("science", stringResource(R.string.discovery_category_science), "Wissenschaft Forschung"),
        Triple("space", stringResource(R.string.discovery_category_space), "Weltraum Universum Astronomie"),
        Triple("ufo", stringResource(R.string.discovery_category_ufo), "UFO UAP Aliens außerirdisches Leben"),
        Triple("mystery", stringResource(R.string.discovery_category_mystery), "Mystery Geister paranormal unerklärlich"),
        Triple("secret_places", stringResource(R.string.discovery_category_secret_places), "Area 51 Geheimprojekte Militärbasis"),
        Triple("history", stringResource(R.string.discovery_category_history), "Geschichte Archäologie alte Zivilisationen"),
        Triple("nature_oceans", stringResource(R.string.discovery_category_nature_oceans), "Natur Tierwelt Tiefsee Ozeane"),
        Triple("technology", stringResource(R.string.discovery_category_technology), "Technik Forschung Zukunft"),
        Triple("reports", stringResource(R.string.discovery_category_reports), "Reportage Hintergrund"),
        Triple("true_crime", stringResource(R.string.discovery_category_true_crime), "True Crime Kriminalfall")
    )

    fun runSearch(term: String) {
        if (term.isBlank() || searching) return
        searching = true
        message = context.getString(R.string.discovery_searching)
        scope.launch {
            runCatching { DocumentaryDiscoveryRepository.searchAll(term) }
                .onSuccess {
                    results = it
                    checks = emptyMap()
                    message = if (it.isEmpty()) context.getString(R.string.discovery_no_results) else context.getString(R.string.discovery_results_count, it.size)
                }
                .onFailure { message = context.getString(R.string.discovery_search_failed) }
            searching = false
        }
    }

    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.discovery_title), color = DiscoveryBlue, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text(stringResource(R.string.discovery_subtitle), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.action_close), color = DiscoveryBlue) }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.discovery_search_hint)) },
                placeholder = { Text(stringResource(R.string.discovery_example)) },
                keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DiscoveryBlue,
                    focusedLabelColor = DiscoveryBlue,
                    cursorColor = DiscoveryBlue
                )
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { runSearch(query) },
                    enabled = !searching && query.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = DiscoveryBlue, contentColor = Color.Black)
                ) { Text(if (searching) stringResource(R.string.discovery_searching) else stringResource(R.string.action_search)) }
                TextButton(onClick = { query = ""; selectedCategory = "media"; runSearch("") }) {
                    Text(stringResource(R.string.discovery_reset), color = DiscoveryBlue)
                }
            }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(categories) { (categoryId, label, term) ->
                    FilterChip(
                        selected = selectedCategory == categoryId,
                        onClick = { selectedCategory = categoryId; query = term; runSearch(term) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DiscoveryBlue,
                            selectedLabelColor = Color.Black
                        )
                    )
                }
            }
            Text(message, color = DiscoveryMuted, style = MaterialTheme.typography.bodySmall)
            if (results.isEmpty() && !searching) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.discovery_empty),
                        color = DiscoveryMuted)
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(results, key = { it.source + "|" + (it.streamUrl.ifBlank { it.websiteUrl }) }) { item ->
                        val check = checks[item.streamUrl]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DiscoveryPanel),
                            border = BorderStroke(0.7.dp, DiscoveryBlue.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(13.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.title.ifBlank { stringResource(R.string.discovery_unknown_title) }, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(listOf(item.channel, item.topic, if (item.durationSeconds > 0) stringResource(R.string.discovery_duration_minutes, item.durationSeconds / 60) else "")
                                    .filter { it.isNotBlank() }.joinToString("  •  "),
                                    color = DiscoveryBlue, style = MaterialTheme.typography.labelSmall)
                                if (item.description.isNotBlank()) {
                                    Text(item.description, color = DiscoveryMuted, maxLines = 3,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                Text(stringResource(R.string.discovery_source_label, item.source), color = DiscoveryBlue, style = MaterialTheme.typography.labelSmall)
                                if (item.streamUrl.isNotBlank()) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Button(
                                            onClick = { onPlay(TvChannel(item.title, item.streamUrl, "Dokumentationen", item.imageUrl)) },
                                            colors = ButtonDefaults.buttonColors(containerColor = DiscoveryBlue, contentColor = Color.Black)
                                        ) { Text(stringResource(R.string.discovery_play)) }
                                        OutlinedButton(onClick = { onSave(TvChannel(item.title, item.streamUrl, "Dokumentationen", item.imageUrl)) }) {
                                            Text(stringResource(R.string.discovery_save))
                                        }
                                        TextButton(onClick = {
                                            scope.launch {
                                                val tested = DocumentaryDiscoveryRepository.checkStream(item)
                                                checks = checks + (item.streamUrl to tested)
                                            }
                                        }) { Text(stringResource(R.string.discovery_quick_test), color = DiscoveryBlue) }
                                    }
                                    check?.let {
                                    Text(
                                        (if (it.reachable) "✓ " else "✕ ") + when (it.status) {
                                            StreamCheckStatus.INVALID_PROTOCOL -> stringResource(R.string.discovery_stream_invalid_protocol)
                                            StreamCheckStatus.HTTP_ERROR -> stringResource(R.string.discovery_stream_http_error, it.httpCode ?: 0)
                                            StreamCheckStatus.INVALID_HLS -> stringResource(R.string.discovery_stream_invalid_hls)
                                            StreamCheckStatus.HLS_OK -> stringResource(R.string.discovery_stream_hls_ok)
                                            StreamCheckStatus.VIDEO_OK -> stringResource(R.string.discovery_stream_video_ok)
                                            StreamCheckStatus.CONNECTION_ERROR -> stringResource(R.string.discovery_stream_connection_error)
                                        },
                                        color = if (it.reachable) Color(0xFF59D98E) else Color(0xFFFF8A80),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                } else {
                                    Text(stringResource(R.string.discovery_no_stream), color = DiscoveryMuted,
                                        style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.websiteUrl)))
                                        }
                                    }) { Text(stringResource(R.string.discovery_open_source), color = DiscoveryBlue) }
                                }
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.discovery_sources_note),
                color = DiscoveryMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}


