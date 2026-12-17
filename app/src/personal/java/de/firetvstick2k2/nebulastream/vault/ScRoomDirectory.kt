package de.firetvstick2k2.nebulastream.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val ScBlue = Color(0xFFFF8A65)
private val ScPanel = Color(0xFF101A27)

private data class ScRoom(
    val id: String,
    val username: String,
    val status: String,
    val viewers: Int,
    val imageUrl: String,
    val previewUrl: String
)

private object ScApi {
    private const val MODELS = "https://stripchat.com/api/front/models"

    suspend fun rooms(category: String, offset: Int = 0): List<ScRoom> = withContext(Dispatchers.IO) {
        val query = "limit=50&offset=$offset&primaryTag=${URLEncoder.encode(category, "UTF-8")}&sortBy=trending"
        val connection = (URL("$MODELS?$query").openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 18_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("Referer", "https://stripchat.com/")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(code in 200..299) {
                if (code == 403) "Stripchat hat die öffentliche API-Anfrage abgelehnt (HTTP 403). Bitte später erneut versuchen oder die offizielle Website öffnen."
                else "Stripchat antwortet mit HTTP $code."
            }
            val root = JSONObject(body)
            val array = root.optJSONArray("models") ?: return@withContext emptyList()
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val username = item.optString("username").trim()
                    if (username.isBlank()) continue
                    val id = item.optString("id")
                    val status = item.optString("status", "unknown")
                    val image = item.optString("previewUrlThumbSmall").ifBlank { item.optString("avatarUrl") }
                    val timestamp = item.optLong("snapshotTimestamp", 0L)
                    val snapshot = if (id.isNotBlank() && timestamp > 0L) {
                        "https://img.doppiocdn.net/thumbs/$timestamp/${id}_webp"
                    } else image
                    add(ScRoom(
                        id = id,
                        username = username,
                        status = status,
                        viewers = item.optInt("viewers", item.optInt("numUsers", item.optInt("usersCount", 0))),
                        imageUrl = snapshot,
                        previewUrl = image
                    ))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}

@Composable
internal fun ScRoomDirectoryDialog(context: Context, onDismiss: () -> Unit) {
    var adultConfirmed by remember { mutableStateOf(false) }
    var rooms by remember { mutableStateOf<List<ScRoom>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf("girls") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun loadRooms(category: String = selectedCategory) {
        loading = true
        error = null
        try {
            rooms = ScApi.rooms(category)
            if (rooms.isEmpty()) error = "Die öffentliche Raumliste enthält aktuell keine Einträge."
        } catch (exception: Exception) {
            error = exception.message ?: "Die SC-Raumliste konnte nicht geladen werden."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(adultConfirmed, selectedCategory) {
        if (adultConfirmed) loadRooms(selectedCategory)
    }

    BackHandler(enabled = true, onBack = onDismiss)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 12.dp),
            color = Color(0xFF05080D),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NEBULA · SC", color = ScBlue, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("LIVE-RÄUME", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    TextButton(onClick = onDismiss) { Text("Schließen", color = ScBlue) }
                }
                if (!adultConfirmed) {
                    Spacer(Modifier.weight(1f))
                    Text("Nur für Erwachsene (18+)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Dieser Bereich kann Inhalte für Erwachsene enthalten. Mit Fortfahren bestätigst du, dass du mindestens 18 Jahre alt bist und die Inhalte an deinem Standort nutzen darfst.",
                        color = Color(0xFFB8C3CF)
                    )
                    Button(onClick = { adultConfirmed = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Ich bin mindestens 18 Jahre alt")
                    }
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Abbrechen") }
                    Spacer(Modifier.weight(1f))
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(listOf("girls" to "Frauen", "couples" to "Paare", "men" to "Männer", "trans" to "Trans")) { (key, label) ->
                            FilterChip(
                                selected = selectedCategory == key,
                                onClick = { selectedCategory = key },
                                label = { Text(label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ScBlue.copy(alpha = 0.22f),
                                    selectedLabelColor = ScBlue
                                )
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Öffentliche Räume", color = Color(0xFFB8C3CF), modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { loadRooms() } }, enabled = !loading) { Text("Aktualisieren", color = ScBlue) }
                    }
                    when {
                        loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ScBlue)
                        }
                        error != null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(error!!, color = Color(0xFFB8C3CF))
                                Button(onClick = { scope.launch { loadRooms() } }) { Text("Erneut versuchen") }
                                OutlinedButton(onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://stripchat.com/"))) }
                                }) { Text("Offizielle SC-Website öffnen") }
                            }
                        }
                        else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            items(rooms, key = { it.id.ifBlank { it.username } }) { room ->
                                Surface(
                                    color = ScPanel,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://stripchat.com/${room.username}")))
                                        }
                                    }
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = room.imageUrl.ifBlank { room.previewUrl },
                                            contentDescription = "Vorschaubild von ${room.username}",
                                            modifier = Modifier.size(76.dp),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(room.username, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(room.status, color = ScBlue, fontSize = 12.sp)
                                            if (room.viewers > 0) Text("${room.viewers} Zuschauer", color = Color(0xFFB8C3CF), fontSize = 11.sp)
                                        }
                                        Text("↗", color = ScBlue, fontSize = 20.sp)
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
