package de.firetvstick2k2.nebulastream

import android.content.Context
import android.util.Xml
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

private const val FREE_EPG_URL = "https://free-epg.de/api/epg/de.xml.gz"
private const val MAX_COMPRESSED_BYTES = 100L * 1024L * 1024L
private const val EPG_PREFS = "nebula_tv_guide"
private val EpgBlack = Color(0xFF000000)
private val EpgPanel = Color(0xFF080B12)
private val EpgBlue = Color(0xFF087BFF)
private val EpgBlueSoft = Color(0xFF69C9FF)
private val EpgMuted = Color(0xFF9AA9B8)

data class EpgChannel(val id: String, val displayName: String)
data class EpgProgramme(
    val channelId: String,
    val title: String,
    val description: String,
    val category: String,
    val startMillis: Long,
    val stopMillis: Long,
    val imageUrl: String = "",
    val source: String = "FreeEPG DE"
)

private fun epgCacheFile(context: Context) = File(context.cacheDir, "freeepg-de.xml.gz")

private fun openGuide(file: File): java.io.InputStream {
    val stream = file.inputStream().buffered()
    try {
        stream.mark(2)
        val compressed = stream.read() == 31 && stream.read() == 139
        stream.reset()
        return if (compressed) GZIPInputStream(stream).buffered() else stream
    } catch (error: Exception) {
        stream.close()
        throw error
    }
}

@Synchronized
private fun downloadFreeEpg(context: Context, address: String = FREE_EPG_URL, target: File = epgCacheFile(context)) {
    val connection = URL(address).openConnection() as HttpURLConnection
    connection.connectTimeout = 20000
    connection.readTimeout = 60000
    connection.setRequestProperty("User-Agent", "NEBULA2026-TV-Guide/1.0")
    connection.setRequestProperty("Accept-Encoding", "identity")
    val temporary = File(context.cacheDir, target.name + ".tmp")
    try {
        connection.connect()
        require(connection.responseCode in 200..299) { "FreeEPG antwortet mit HTTP ${connection.responseCode}." }
        val declared = connection.contentLengthLong
        require(declared <= 0L || declared <= MAX_COMPRESSED_BYTES) { "Die FreeEPG-Datei ist zu groß." }
        connection.inputStream.use { input ->
            FileOutputStream(temporary).use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_COMPRESSED_BYTES) { "Die FreeEPG-Datei überschreitet das Größenlimit." }
                    output.write(buffer, 0, count)
                }
            }
        }
        require(temporary.length() > 0L) { "FreeEPG hat eine leere Datei geliefert." }
        check(readChannelCatalogue(context, temporary).isNotEmpty())
        java.nio.file.Files.move(temporary.toPath(), target.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    } finally {
        temporary.delete()
        connection.disconnect()
    }
}

private fun parseXmltvDate(value: String): Long {
    for (pattern in listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")) {
        try {
            val formatter = SimpleDateFormat(pattern, Locale.US)
            formatter.isLenient = false
            if (pattern == "yyyyMMddHHmmss") formatter.timeZone = TimeZone.getTimeZone("UTC")
            return formatter.parse(value.trim())?.time ?: 0L
        } catch (_: Exception) { }
    }
    return 0L
}

private fun formatEpgTime(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

private fun loadSelectedOrder(context: Context): List<String> {
    val prefs = context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
    val rawOrder = prefs.getString("selected_channel_order", null)
    if (!rawOrder.isNullOrBlank()) {
        runCatching {
            val a = JSONArray(rawOrder)
            return (0 until a.length()).map { a.getString(it) }.distinct()
        }
    }
    val raw = prefs.getString("selected_channel_ids", null) ?: return emptyList()
    return runCatching {
        val a = JSONArray(raw)
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())
}

private fun saveSelectedOrder(context: Context, ids: List<String>) {
    val prefs = context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
    val array = JSONArray(ids.distinct())
    prefs.edit().putString("selected_channel_order", array.toString())
        .putString("selected_channel_ids", array.toString()).apply()
}

private fun loadProgrammes(context: Context): List<EpgProgramme> {
    val raw = context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
        .getString("programmes", null) ?: return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            EpgProgramme(item.getString("channel"), item.getString("title"),
                item.optString("description"), item.optString("category"),
                item.getLong("start"), item.getLong("stop"), item.optString("image"), item.optString("source", "FreeEPG DE"))
        }
    }.getOrDefault(emptyList())
}

private fun saveProgrammes(context: Context, programmes: List<EpgProgramme>) {
    val array = JSONArray()
    programmes.forEach { p ->
        array.put(JSONObject().apply {
            put("channel", p.channelId); put("title", p.title)
            put("description", p.description); put("category", p.category)
            put("start", p.startMillis); put("stop", p.stopMillis); put("image", p.imageUrl); put("source", p.source)
        })
    }
    context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE).edit()
        .putString("programmes", array.toString())
        .putLong("updated_at", System.currentTimeMillis()).apply()
}

private fun readChannelCatalogue(context: Context, file: File = epgCacheFile(context)): List<EpgChannel> {
    require(file.exists() && file.length() > 0L) { "Bitte zuerst FreeEPG aktualisieren." }
    val result = linkedMapOf<String, String>()
    openGuide(file).use { input ->
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        var id: String? = null
        var name = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> { id = parser.getAttributeValue(null, "id"); name = "" }
                    "display-name" -> if (!id.isNullOrBlank() && name.isBlank()) name = parser.nextText().trim()
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "channel") {
                if (!id.isNullOrBlank() && name.isNotBlank()) result[id!!] = name
                id = null
            }
            event = parser.next()
        }
    }
    return result.map { EpgChannel(it.key, it.value) }        .sortedBy { it.displayName.lowercase(Locale.getDefault()) }
}

private fun parseSelectedProgrammes(file: File, mapping: Map<String, String>, source: String, now: Long): List<EpgProgramme> {
    val from = now / EPG_HOUR * EPG_HOUR
    val output = mutableListOf<EpgProgramme>()
    openGuide(file).use { input ->
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                val channel = mapping[parser.getAttributeValue(null, "channel").orEmpty()]
                val start = if (channel == null) 0L else parseXmltvDate(parser.getAttributeValue(null, "start").orEmpty())
                val stop = if (channel == null) 0L else parseXmltvDate(parser.getAttributeValue(null, "stop").orEmpty())
                var title = ""; var desc = ""; var category = ""; var image = ""
                var depth = 1
                while (depth > 0) {
                    event = parser.next()
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            depth++
                            if (channel != null && stop > from && start < from + 24 * EPG_HOUR && depth == 2) {
                                when (parser.name) {
                                    "title" -> { title = parser.nextText().trim(); depth-- }
                                    "desc" -> { desc = parser.nextText().trim(); depth-- }
                                    "category" -> { category = parser.nextText().trim(); depth-- }
                                    "icon" -> { image = parser.getAttributeValue(null, "src").orEmpty() }
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> depth--
                        XmlPullParser.END_DOCUMENT -> depth = 0
                    }
                }
                if (channel != null && stop > from && start < from + 24 * EPG_HOUR && title.isNotBlank() && start > 0L && stop > start) {
                    output += EpgProgramme(channel, title, desc, category, start, stop, image, source)
                }
            }
            event = parser.next()
        }
    }
    return output.sortedBy { it.startMillis }
}

@Synchronized
private fun refreshProgrammes(context: Context, ids: Set<String>, force: Boolean): List<EpgProgramme> {
    val now = System.currentTimeMillis()
    val primary = epgCacheFile(context)
    if (force || !primary.exists() || now - primary.lastModified() >= EPG_HOUR)
        runCatching { downloadFreeEpg(context) }
    var rows = runCatching {
        parseSelectedProgrammes(primary, ids.associateWith { it }, "FreeEPG DE", now)
    }.getOrDefault(emptyList())
    for (austria in listOf(true, false)) {
        val mapping = epgAlternateIds(epgGaps(ids, rows, now), austria)
        if (mapping.isEmpty()) continue
        val address = if (austria) "https://free-epg.de/api/epg/at.xml.gz" else "https://broadcastatlas.com/guide.xml.gz"
        val file = File(context.cacheDir, if (austria) "freeepg-at.xml.gz" else "broadcastatlas.xml.gz")
        if (!file.exists() || now - file.lastModified() >= EPG_HOUR)
            runCatching { downloadFreeEpg(context, address, file) }
        val fallback = runCatching {
            parseSelectedProgrammes(file, mapping, if (austria) "FreeEPG AT" else "Broadcast Atlas", now)
        }.getOrDefault(emptyList())
        rows = supplementEpg(rows, fallback)
    }
    val previous = loadProgrammes(context).filter { it.channelId in ids && it.stopMillis > now }
    rows = supplementEpg(rows, previous)
    check(rows.isNotEmpty())
    saveProgrammes(context, rows)
    return rows
}

@Composable
fun EpgSettingsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var catalogue by remember { mutableStateOf(emptyList<EpgChannel>()) }
    var selected by remember { mutableStateOf(loadSelectedOrder(context)) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val filtered = remember(catalogue, query) {
        catalogue.filter { it.displayName.contains(query, true) || it.id.contains(query, true) }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { readChannelCatalogue(context) } }
            .onSuccess { catalogue = it }
    }

    Column(Modifier.fillMaxSize().background(EpgBlack).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.epg_manage_header), color = EpgBlue, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text(stringResource(R.string.epg_manage_title), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onClose, contentPadding = PaddingValues(6.dp)) {
                Text(stringResource(R.string.action_close), color = EpgBlueSoft)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(enabled = !loading, onClick = {
                loading = true; status = context.getString(R.string.epg_refreshing)
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { downloadFreeEpg(context); readChannelCatalogue(context) }
                    }
                    loading = false
                    result.onSuccess { catalogue = it; status = context.getString(R.string.epg_channels_loaded, it.size) }
                        .onFailure { status = context.getString(R.string.epg_update_failed) }
                }
            }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                Text(stringResource(R.string.playlist_update), fontSize = 12.sp)
            }
            OutlinedButton(onClick = { selected = catalogue.map { it.id } },
                enabled = catalogue.isNotEmpty(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                Text(stringResource(R.string.music_tab_all), color = EpgBlueSoft, fontSize = 12.sp)
            }
            OutlinedButton(onClick = { selected = emptyList() },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)) {
                Text(stringResource(R.string.epg_none), color = EpgBlueSoft, fontSize = 12.sp)
            }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text(stringResource(R.string.epg_search_station)) })
        Text(stringResource(R.string.epg_favorites_count, selected.size, catalogue.size),
            color = EpgBlueSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            items(filtered, key = { it.id }) { channel ->
                val checked = channel.id in selected
                Row(Modifier.fillMaxWidth().clickable {
                    selected = if (checked) selected - channel.id else selected + channel.id
                }.padding(horizontal = 3.dp, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = checked, onCheckedChange = { value ->
                        selected = if (value) selected + channel.id else selected - channel.id
                    }, modifier = Modifier.size(36.dp))
                    Text(channel.displayName, color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        if (selected.isNotEmpty()) {
            Text(stringResource(R.string.epg_favorites_order), color = EpgBlueSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.heightIn(max = 145.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                items(selected, key = { it }) { id ->
                    Row(Modifier.fillMaxWidth().background(EpgPanel, RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(catalogue.firstOrNull { it.id == id }?.displayName ?: id,
                            color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = {
                            val i = selected.indexOf(id)
                            if (i > 0) selected = selected.toMutableList().apply { add(i - 1, removeAt(i)) }
                        }, contentPadding = PaddingValues(1.dp)) { Text("↑", color = EpgBlueSoft) }
                        TextButton(onClick = {
                            val i = selected.indexOf(id)
                            if (i < selected.lastIndex) selected = selected.toMutableList().apply { add(i + 1, removeAt(i)) }
                        }, contentPadding = PaddingValues(1.dp)) { Text("↓", color = EpgBlueSoft) }
                        TextButton(onClick = { selected = selected - id }, contentPadding = PaddingValues(1.dp)) {
                            Text("✕", color = Color(0xFFFF8A80))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !loading && selected.isNotEmpty(), onClick = {
                loading = true; status = context.getString(R.string.epg_searching)
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            refreshProgrammes(context, selected.toSet(), true)
                        }
                    }
                    loading = false
                    result.onSuccess { status = context.getString(R.string.epg_programmes_saved, it.size) }
                        .onFailure { status = context.getString(R.string.epg_search_failed) }
                }
            }, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                Text(stringResource(R.string.epg_search_program), fontSize = 12.sp)
            }
            Button(enabled = !loading, onClick = {
                saveSelectedOrder(context, selected)
                status = context.getString(R.string.epg_favorites_saved, selected.size)
            }, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                Text(stringResource(R.string.action_save), fontSize = 12.sp)
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = EpgBlue)
        status?.let { Text(it, color = EpgBlueSoft, fontSize = 11.sp) }
    }
}

@Composable
fun EpgScreen(onClose: () -> Unit, onChooseLogo: (TvChannel) -> Unit = {}) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { NebulaDiagnosticLogger.writeAsync(context, "EPG", "EPG screen opened") }
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    val channels = remember { loadSelectedOrder(context) }
    val programmes = remember { mutableStateOf(emptyList<EpgProgramme>()) }
    val names = remember { mutableStateOf(emptyMap<String, EpgChannel>()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val hour = 60L * 60L * 1000L
    val windowStart = (now / hour) * hour
    val windowEnd = windowStart + 6L * hour
    val timelineScroll = rememberScrollState()
    var selectedProgramme by remember { mutableStateOf<EpgProgramme?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(60000)
        }
    }
    LaunchedEffect(channels) {
        if (channels.isEmpty()) return@LaunchedEffect
        programmes.value = withContext(Dispatchers.IO) { loadProgrammes(context) }
        while (true) {
            loading = true
            withContext(Dispatchers.IO) {
                runCatching { refreshProgrammes(context, channels.toSet(), false) }
            }.onSuccess { programmes.value = it }
            names.value = withContext(Dispatchers.IO) {
                runCatching { readChannelCatalogue(context).associateBy { it.id } }.getOrDefault(emptyMap())
            }
            loading = false
            kotlinx.coroutines.delay(EPG_HOUR)
        }
    }
    val grouped = remember(programmes.value) { programmes.value.groupBy { it.channelId } }

    Column(Modifier.fillMaxSize().background(EpgBlack).padding(
        horizontal = if (landscape) 8.dp else 10.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = EpgBlue)
        if (channels.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.epg_empty),
                    color = EpgMuted, fontSize = 13.sp)
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.epg_station_label), color = EpgBlueSoft, fontSize = 9.sp, modifier = Modifier.width(68.dp))
                Row(Modifier.weight(1f).horizontalScroll(timelineScroll)) {
                    Box(Modifier.width(1080.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            (0..6).forEach { offset ->
                                Text(formatEpgTime(windowStart + offset * hour), color = EpgBlueSoft, fontSize = 10.sp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(1.dp).background(EpgBlue.copy(alpha = 0.6f)))
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                items(channels, key = { it }) { id ->
                    val channel = names.value[id]
                    val list = grouped[id].orEmpty().filter { it.stopMillis > windowStart && it.startMillis < windowEnd }
                        .sortedBy { it.startMillis }
                    Row(Modifier.fillMaxWidth().height(if (landscape) 58.dp else 68.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(68.dp).padding(end = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            if (channel != null) {
                                TvChannelLogo(
                                    channel = TvChannel(name = channel.displayName, streamUrl = "", tvgId = channel.id),
                                    size = if (landscape) 40.dp else 46.dp,
                                    onClick = { onChooseLogo(TvChannel(name = channel.displayName, streamUrl = "", tvgId = channel.id)) }
                                )
                            } else {
                                Text(id.take(9), color = EpgBlueSoft,
                                    fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                            }
                        }
                        Row(Modifier.weight(1f).horizontalScroll(timelineScroll)) {
                            Box(Modifier.width(1080.dp).height(if (landscape) 42.dp else 48.dp)) {
                                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                    if (list.isEmpty()) Text("—", color = EpgMuted)
                                    var cursor = windowStart
                                    list.forEach { p ->
                                        val from = maxOf(p.startMillis, windowStart, cursor)
                                        val to = minOf(p.stopMillis, windowEnd)
                                        if (from >= to) return@forEach
                                        val gap = ((from - cursor).coerceAtLeast(0L) / 60000f * 3f).dp
                                        if (gap > 0.dp) Spacer(Modifier.width(gap))
                                        val width = ((to - from) / 60000f * 3f).dp
                                        Card(Modifier.width(width).fillMaxHeight().padding(end = 2.dp)
                                            .clickable { selectedProgramme = p },
                                            colors = CardDefaults.cardColors(containerColor =
                                                if (now in p.startMillis until p.stopMillis) Color(0xFF07304A) else EpgPanel),
                                            border = BorderStroke(1.dp, EpgBlue.copy(alpha = 0.3f)),
                                            shape = RoundedCornerShape(5.dp)) {
                                            Box(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 2.dp),
                                                contentAlignment = Alignment.CenterStart) {
                                                Text(p.title, color = Color.White, fontSize = if (landscape) 12.sp else 14.sp,
                                                    maxLines = 2, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                        cursor = to
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = EpgBlue.copy(alpha = 0.14f), thickness = 1.dp)
                }
            }
        }
    }

    selectedProgramme?.let { p ->
        Dialog(onDismissRequest = { selectedProgramme = null }) {
            Card(colors = CardDefaults.cardColors(containerColor = EpgPanel),
                border = BorderStroke(1.dp, EpgBlue.copy(alpha = 0.6f)), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(names.value[p.channelId]?.displayName ?: p.channelId,
                                color = EpgBlueSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(p.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { selectedProgramme = null }, contentPadding = PaddingValues(2.dp)) {
                            Text("✕", color = EpgBlueSoft, fontSize = 20.sp)
                        }
                    }
                    Text("${formatEpgTime(p.startMillis)} – ${formatEpgTime(p.stopMillis)}",
                        color = EpgBlue, fontWeight = FontWeight.SemiBold)
                    Text(p.source, color = EpgBlueSoft, fontSize = 11.sp)
                    if (p.source == "Broadcast Atlas") {
                        val uri = androidx.compose.ui.platform.LocalUriHandler.current
                        Text("Broadcast Atlas · Wanwei EPG", color = EpgBlueSoft, fontSize = 11.sp,
                            modifier = Modifier.clickable { uri.openUri("https://broadcastatlas.com/about#sources") })
                        Text("© TVmaze · CC BY-SA 4.0", color = EpgBlueSoft, fontSize = 11.sp,
                            modifier = Modifier.clickable { uri.openUri("https://www.tvmaze.com/api#licensing") })
                    }
                    if (p.imageUrl.isNotBlank()) {
                        AsyncImage(model = p.imageUrl, contentDescription = p.title,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp), contentScale = ContentScale.Crop)
                    }
                    if (p.category.isNotBlank()) Text(p.category, color = EpgBlueSoft, fontSize = 12.sp)
                    Text(p.description.ifBlank { stringResource(R.string.epg_description_missing) },
                        color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}
