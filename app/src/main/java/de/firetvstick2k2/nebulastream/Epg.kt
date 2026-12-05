package de.firetvstick2k2.nebulastream

import android.content.Context
import android.util.Xml
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileInputStream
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
    val stopMillis: Long
)

private fun epgCacheFile(context: Context) = File(context.cacheDir, "freeepg-de.xml.gz")

private fun downloadFreeEpg(context: Context) {
    val connection = URL(FREE_EPG_URL).openConnection() as HttpURLConnection
    connection.connectTimeout = 20000
    connection.readTimeout = 60000
    connection.setRequestProperty("User-Agent", "NEBULA2026-TV-Guide/1.0")
    connection.setRequestProperty("Accept-Encoding", "identity")
    val temporary = File(context.cacheDir, "freeepg-de.xml.gz.tmp")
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
        val target = epgCacheFile(context)
        if (target.exists()) target.delete()
        check(temporary.renameTo(target)) { "Der FreeEPG-Cache konnte nicht gespeichert werden." }
    } finally {
        temporary.delete()
        connection.disconnect()
    }
}

private fun openXmltv(context: Context) =
    Xml.newPullParser().apply {
        setInput(GZIPInputStream(FileInputStream(epgCacheFile(context))), "UTF-8")
    }

private fun readChannelCatalogue(context: Context): List<EpgChannel> {
    val file = epgCacheFile(context)
    require(file.exists() && file.length() > 0L) { "Bitte zuerst FreeEPG aktualisieren." }
    val parser = openXmltv(context)
    val channels = linkedMapOf<String, String>()
    try {
        var event = parser.eventType
        var currentId: String? = null
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> currentId = parser.getAttributeValue(null, "id")
                    "display-name" -> if (!currentId.isNullOrBlank()) {
                        val name = parser.nextText().trim()
                        if (name.isNotBlank() && !channels.containsKey(currentId)) channels[currentId!!] = name
                    }
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "channel") {
                currentId = null
            }
            event = parser.next()
        }
    } finally {
        runCatching { parser.setInput(null as java.io.InputStream?, null) }
    }
    return channels.map { EpgChannel(it.key, it.value) }.sortedBy { it.displayName.lowercase(Locale.getDefault()) }
}

private fun parseSelectedProgrammes(context: Context, selectedIds: Set<String>): List<EpgProgramme> {
    require(selectedIds.isNotEmpty()) { "Bitte wähle mindestens einen Sender aus und speichere die Auswahl." }
    val parser = openXmltv(context)
    val programmes = mutableListOf<EpgProgramme>()
    try {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                val channel = parser.getAttributeValue(null, "channel").orEmpty()
                val start = parseXmltvDate(parser.getAttributeValue(null, "start").orEmpty())
                val stop = parseXmltvDate(parser.getAttributeValue(null, "stop").orEmpty())
                var title = ""
                var description = ""
                var category = ""
                var depth = 1
                while (depth > 0) {
                    event = parser.next()
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            depth++
                            if (channel in selectedIds && depth == 2) {
                                when (parser.name) {
                                    "title" -> title = parser.nextText().trim().also { depth-- }
                                    "desc" -> description = parser.nextText().trim().also { depth-- }
                                    "category" -> category = parser.nextText().trim().also { depth-- }
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> depth--
                        XmlPullParser.END_DOCUMENT -> depth = 0
                    }
                }
                if (channel in selectedIds && title.isNotBlank() && start > 0L && stop > start) {
                    programmes += EpgProgramme(channel, title, description, category, start, stop)
                }
            }
            event = parser.next()
        }
    } finally {
        runCatching { parser.setInput(null as java.io.InputStream?, null) }
    }
    return programmes.sortedBy { it.startMillis }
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

private fun loadSelectedIds(context: Context): Set<String> {
    val raw = context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
        .getString("selected_channel_ids", null) ?: return emptySet()
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { array.getString(it) }.toSet()
    } catch (_: Exception) { emptySet() }
}

private fun saveSelectedIds(context: Context, ids: Set<String>) {
    val array = JSONArray()
    ids.sorted().forEach { array.put(it) }
    context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
        .edit().putString("selected_channel_ids", array.toString()).apply()
}

private fun loadProgrammes(context: Context): List<EpgProgramme> {
    val raw = context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
        .getString("programmes", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            EpgProgramme(item.getString("channel"), item.getString("title"),
                item.optString("description"), item.optString("category"),
                item.getLong("start"), item.getLong("stop"))
        }
    } catch (_: Exception) { emptyList() }
}

private fun saveProgrammes(context: Context, programmes: List<EpgProgramme>) {
    val array = JSONArray()
    programmes.forEach { p ->
        array.put(JSONObject().apply {
            put("channel", p.channelId); put("title", p.title)
            put("description", p.description); put("category", p.category)
            put("start", p.startMillis); put("stop", p.stopMillis)
        })
    }
    context.getSharedPreferences(EPG_PREFS, Context.MODE_PRIVATE)
        .edit().putString("programmes", array.toString())
        .putLong("updated_at", System.currentTimeMillis()).apply()
}

@Composable
fun EpgScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var catalogue by remember { mutableStateOf(emptyList<EpgChannel>()) }
    var selectedIds by remember { mutableStateOf(loadSelectedIds(context)) }
    var savedIds by remember { mutableStateOf(loadSelectedIds(context)) }
    var programmes by remember { mutableStateOf(loadProgrammes(context)) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var searchText by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val channelNames = remember(catalogue) { catalogue.associate { it.id to it.displayName } }
    val programmesByChannel = remember(programmes) { programmes.groupBy { it.channelId } }
    val visibleCatalogue = remember(catalogue, searchText) {
        catalogue.filter { it.displayName.contains(searchText, ignoreCase = true) ||
            it.id.contains(searchText, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("NEBULA  /  TV ZEITUNG", color = EpgBlue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Dein persönliches Fernsehprogramm", color = Color.White,
                    fontSize = 23.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onClose) { Text("Schließen", color = EpgBlueSoft) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !loading, onClick = {
                loading = true
                message = "FreeEPG-Senderliste wird geladen …"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            downloadFreeEpg(context)
                            readChannelCatalogue(context)
                        }
                    }
                    loading = false
                    result.onSuccess { list ->
                        catalogue = list
                        selectedIds = savedIds.intersect(list.map { it.id }.toSet())
                        saved = false
                        message = "${list.size} Sender aus FreeEPG geladen. Wähle deine Sender aus."
                    }.onFailure { message = (it.message ?: "FreeEPG konnte nicht geladen werden.") +
                        " Bereits gespeicherte Programmdaten bleiben erhalten." }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                Text("Aktualisieren")
            }
            OutlinedButton(enabled = !loading && catalogue.isNotEmpty(), onClick = {
                selectedIds = catalogue.map { it.id }.toSet()
                saved = false
            }) { Text("Alle", color = EpgBlueSoft) }
            OutlinedButton(enabled = !loading && catalogue.isNotEmpty(), onClick = {
                selectedIds = emptySet()
                saved = false
            }) { Text("Keine", color = EpgBlueSoft) }
        }
        if (catalogue.isNotEmpty()) {
            OutlinedTextField(value = searchText, onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Sender suchen …", color = EpgMuted) })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${selectedIds.size} Sender ausgewählt · ${catalogue.size} verfügbar",
                    color = EpgBlueSoft, fontWeight = FontWeight.SemiBold)
                Button(enabled = !loading, onClick = {
                    savedIds = selectedIds
                    saveSelectedIds(context, selectedIds)
                    saved = true
                    message = "${selectedIds.size} Sender gespeichert. Jetzt kannst du das Programm suchen."
                }, colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                    Text("Speichern")
                }
            }
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(visibleCatalogue, key = { it.id }) { channel ->
                    val checked = channel.id in selectedIds
                    Row(Modifier.fillMaxWidth().clickable {
                        selectedIds = if (checked) selectedIds - channel.id else selectedIds + channel.id
                        saved = false
                    }.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = checked, onCheckedChange = { value ->
                            selectedIds = if (value) selectedIds + channel.id else selectedIds - channel.id
                            saved = false
                        })
                        Column(Modifier.weight(1f)) {
                            Text(channel.displayName, color = Color.White, fontWeight = FontWeight.Medium)
                            Text(channel.id, color = EpgMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
            Button(enabled = !loading && saved && savedIds.isNotEmpty(), onClick = {
                loading = true
                message = "Programmdaten für deine Sender werden gesucht …"
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            if (!epgCacheFile(context).exists()) downloadFreeEpg(context)
                            parseSelectedProgrammes(context, savedIds)
                        }
                    }
                    loading = false
                    result.onSuccess {
                        programmes = it
                        saveProgrammes(context, it)
                        message = "${it.size} Sendungen für ${savedIds.size} ausgewählte Sender gefunden."
                    }.onFailure { message = (it.message ?: "EPG-Suche fehlgeschlagen.") +
                        " Die letzte erfolgreiche Programmliste bleibt erhalten." }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                Text("Suchen")
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Lade zuerst die FreeEPG-Senderliste über „Aktualisieren“.\nDanach kannst du deine Sender auswählen.",
                    color = EpgMuted)
            }
        }
        if (loading) Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(color = EpgBlue, modifier = Modifier.width(20.dp))
            Text("Bitte warten …", color = EpgBlueSoft)
        }
        message?.let { Text(it, color = EpgBlueSoft, fontSize = 12.sp) }
        if (programmes.isNotEmpty()) {
            Text("PROGRAMM  ·  ${SimpleDateFormat("EEEE, dd.MM.yyyy", Locale.getDefault()).format(Date())}",
                color = EpgBlue, fontWeight = FontWeight.Bold)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(savedIds.toList().sortedBy { channelNames[it] ?: it }) { id ->
                    val channelProgrammes = programmesByChannel[id].orEmpty()
                        .filter { it.stopMillis > now - 60 * 60 * 1000L }.take(12)
                    Card(colors = CardDefaults.cardColors(containerColor = EpgPanel),
                        border = BorderStroke(1.dp, EpgBlue.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(channelNames[id] ?: id, color = EpgBlueSoft, fontWeight = FontWeight.Bold)
                            if (channelProgrammes.isEmpty()) {
                                Text("Für diesen Sender sind derzeit keine Programmdaten vorhanden.",
                                    color = EpgMuted, fontSize = 12.sp)
                            } else {
                                Row(Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    channelProgrammes.forEach { p ->
                                        val current = now in p.startMillis until p.stopMillis
                                        Card(Modifier.width(190.dp).clickable { message =
                                            "${p.title} · ${formatEpgTime(p.startMillis)}–${formatEpgTime(p.stopMillis)}" +
                                                if (p.description.isBlank()) "" else "\n${p.description}" },
                                            colors = CardDefaults.cardColors(containerColor =
                                                if (current) Color(0xFF07304A) else Color(0xFF111820)),
                                            border = BorderStroke(1.dp, if (current) EpgBlue else EpgBlue.copy(alpha = 0.25f))) {
                                            Column(Modifier.padding(9.dp)) {
                                                Text("${formatEpgTime(p.startMillis)} – ${formatEpgTime(p.stopMillis)}",
                                                    color = EpgBlueSoft, fontSize = 11.sp)
                                                Text(p.title, color = Color.White, fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2)
                                                if (current) Text("JETZT", color = EpgBlue, fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
