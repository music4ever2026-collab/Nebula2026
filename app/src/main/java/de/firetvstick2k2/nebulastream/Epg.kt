package de.firetvstick2k2.nebulastream

import android.net.Uri
import android.util.Xml
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val EpgBlack = Color(0xFF000000)
private val EpgPanel = Color(0xFF080B12)
private val EpgBlue = Color(0xFF00A8FF)
private val EpgBlueSoft = Color(0xFF69C9FF)
private val EpgMuted = Color(0xFF9AA9B8)

data class EpgProgramme(
    val channelId: String,
    val title: String,
    val description: String,
    val category: String,
    val startMillis: Long,
    val stopMillis: Long
)

private fun parseXmltv(xml: String): List<EpgProgramme> {
    val parser = Xml.newPullParser()
    parser.setInput(xml.reader())
    val programmes = mutableListOf<EpgProgramme>()
    var event = parser.eventType
    var channel = ""
    var title = ""
    var description = ""
    var category = ""
    var start = 0L
    var stop = 0L
    var currentTag = ""
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                currentTag = parser.name
                if (currentTag == "programme") {
                    channel = parser.getAttributeValue(null, "channel").orEmpty()
                    start = parseXmltvDate(parser.getAttributeValue(null, "start").orEmpty())
                    stop = parseXmltvDate(parser.getAttributeValue(null, "stop").orEmpty())
                    title = ""; description = ""; category = ""
                }
            }
            XmlPullParser.TEXT -> {
                val value = parser.text?.trim().orEmpty()
                when (currentTag) {
                    "title" -> if (value.isNotBlank()) title = value
                    "desc" -> if (value.isNotBlank()) description = value
                    "category" -> if (value.isNotBlank()) category = value
                }
            }
            XmlPullParser.END_TAG -> {
                if (parser.name == "programme" && channel.isNotBlank() && title.isNotBlank() &&
                    start > 0L && stop > start) {
                    programmes += EpgProgramme(channel, title, description, category, start, stop)
                }
                currentTag = ""
            }
        }
        event = parser.next()
    }
    require(programmes.isNotEmpty()) { "Die XMLTV-Datei enthält keine gültigen Sendungen." }
    return programmes.sortedBy { it.startMillis }
}

private fun parseXmltvDate(value: String): Long {
    val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
    for (pattern in formats) {
        try {
            val formatter = SimpleDateFormat(pattern, Locale.US)
            if (pattern.endsWith("ss")) formatter.timeZone = TimeZone.getTimeZone("UTC")
            return formatter.parse(value.trim())?.time ?: 0L
        } catch (_: Exception) { }
    }
    return 0L
}

private fun formatEpgTime(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

@Composable
fun EpgScreen(channels: List<TvChannel>, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var programmes by remember { mutableStateOf(loadEpg(context)) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showUrl by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<EpgProgramme?>(null) }
    val now = System.currentTimeMillis()
    val channelById = remember(channels) { channels.associateBy { it.tvgId } }
    val programmesByChannel = remember(programmes) { programmes.groupBy { it.channelId } }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loading = true
            owner.lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            parseXmltv(it.readText())
                        } ?: error("Die XMLTV-Datei konnte nicht geöffnet werden.")
                    }
                }
                loading = false
                result.onSuccess {
                    programmes = it
                    saveEpg(context, it)
                    message = "${it.size} Sendungen importiert."
                }.onFailure { message = it.message ?: "EPG-Import fehlgeschlagen." }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("NEBULA  /  EPG", color = EpgBlue, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Programmübersicht", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onClose) { Text("Schließen", color = EpgBlueSoft) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { filePicker.launch(arrayOf("application/xml", "text/xml", "text/*", "*/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = EpgBlue, contentColor = EpgBlack)) {
                Text("XMLTV-Datei")
            }
            OutlinedButton(onClick = { showUrl = true },
                border = BorderStroke(1.dp, EpgBlue)) { Text("EPG-URL", color = EpgBlueSoft) }
        }
        if (loading) Text("EPG wird geladen …", color = EpgBlueSoft)
        message?.let { Text(it, color = EpgBlueSoft) }
        Text("MITTWOCH  •  ${SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())}  •  JETZT ${formatEpgTime(now)}",
            color = EpgMuted, fontSize = 12.sp)
        if (programmes.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Noch keine EPG-Daten vorhanden.\nImportiere eine XMLTV-Datei oder EPG-URL.",
                    color = EpgMuted)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(channels) { channel ->
                    val channelProgrammes = programmesByChannel[channel.tvgId].orEmpty()
                        .filter { it.stopMillis > now - 60 * 60 * 1000L }
                    Card(colors = CardDefaults.cardColors(containerColor = EpgPanel),
                        border = BorderStroke(1.dp, EpgBlue.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(channel.name, color = EpgBlueSoft, fontWeight = FontWeight.Bold)
                            if (channel.tvgId.isBlank()) {
                                Text("Keine tvg-id in der Playlist hinterlegt", color = EpgMuted, fontSize = 12.sp)
                            } else if (channelProgrammes.isEmpty()) {
                                Text("Keine Sendungen für diese Sender-ID gefunden: ${channel.tvgId}",
                                    color = EpgMuted, fontSize = 12.sp)
                            } else {
                                Row(Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    channelProgrammes.take(8).forEach { programme ->
                                        val isCurrent = now in programme.startMillis until programme.stopMillis
                                        Card(
                                            modifier = Modifier.width(190.dp).clickable { selected = programme },
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (isCurrent) Color(0xFF07304A) else Color(0xFF111820)),
                                            border = BorderStroke(1.dp,
                                                if (isCurrent) EpgBlue else EpgBlue.copy(alpha = 0.25f))
                                        ) {
                                            Column(Modifier.padding(9.dp)) {
                                                Text("${formatEpgTime(programme.startMillis)} – ${formatEpgTime(programme.stopMillis)}",
                                                    color = EpgBlueSoft, fontSize = 11.sp)
                                                Text(programme.title, color = Color.White, fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2)
                                                if (isCurrent) Text("JETZT", color = EpgBlue, fontSize = 10.sp,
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

    if (showUrl) {
        AlertDialog(
            onDismissRequest = { showUrl = false },
            containerColor = EpgPanel,
            title = { Text("XMLTV-EPG importieren", color = EpgBlue) },
            text = {
                OutlinedTextField(value = url, onValueChange = { url = it },
                    label = { Text("https://…/epg.xml") }, singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = url.isNotBlank() && !loading, onClick = {
                    showUrl = false
                    loading = true
                    owner.lifecycleScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val uri = Uri.parse(url.trim())
                                require(uri.scheme == "https" || uri.scheme == "http") {
                                    "Bitte eine gültige HTTP- oder HTTPS-Adresse eingeben."
                                }
                                val connection = URL(url.trim()).openConnection() as HttpURLConnection
                                connection.connectTimeout = 15000
                                connection.readTimeout = 30000
                                try {
                                    require(connection.responseCode in 200..299) {
                                        "Serverantwort: HTTP ${connection.responseCode}"
                                    }
                                    parseXmltv(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                                } finally { connection.disconnect() }
                            }
                        }
                        loading = false
                        result.onSuccess {
                            programmes = it
                            saveEpg(context, it)
                            message = "${it.size} Sendungen importiert."
                        }.onFailure { message = it.message ?: "EPG-Import fehlgeschlagen." }
                    }
                }) { Text("Importieren", color = EpgBlue) }
            },
            dismissButton = { TextButton(onClick = { showUrl = false }) { Text("Abbrechen", color = EpgMuted) } }
        )
    }

    selected?.let { programme ->
        AlertDialog(
            onDismissRequest = { selected = null },
            containerColor = EpgPanel,
            title = { Text(programme.title, color = EpgBlue) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${formatEpgTime(programme.startMillis)} – ${formatEpgTime(programme.stopMillis)}",
                        color = EpgBlueSoft)
                    if (programme.category.isNotBlank()) Text("Genre: ${programme.category}", color = EpgMuted)
                    Text(programme.description.ifBlank { "Keine Sendungsbeschreibung verfügbar." },
                        color = Color.White)
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Schließen", color = EpgBlue) } }
        )
    }
}

private fun loadEpg(context: android.content.Context): List<EpgProgramme> {
    val raw = context.getSharedPreferences("nebula_library", android.content.Context.MODE_PRIVATE)
        .getString("epg", null) ?: return emptyList()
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

private fun saveEpg(context: android.content.Context, programmes: List<EpgProgramme>) {
    val array = JSONArray()
    programmes.forEach { p ->
        array.put(JSONObject().apply {
            put("channel", p.channelId); put("title", p.title)
            put("description", p.description); put("category", p.category)
            put("start", p.startMillis); put("stop", p.stopMillis)
        })
    }
    context.getSharedPreferences("nebula_library", android.content.Context.MODE_PRIVATE)
        .edit().putString("epg", array.toString()).apply()
}
