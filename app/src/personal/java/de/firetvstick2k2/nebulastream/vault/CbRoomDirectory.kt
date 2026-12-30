package de.firetvstick2k2.nebulastream.vault

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import de.firetvstick2k2.nebulastream.VideoScreenWakePolicy
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val CB_ROOM_ENDPOINT = "https://chaturbate.com/api/ts/roomlist/room-list/"
private const val CB_TAG_ENDPOINT = "https://chaturbate.com/api/ts/roomlist/all-tags/?limit=90&offset=0"
private const val CB_TOP_TAG_ENDPOINT = "https://chaturbate.com/api/ts/hashtags/top_tags/?count=1000"
private const val CB_HLS_ENDPOINT = "https://chaturbate.com/get_edge_hls_url_ajax/"
private const val CB_USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36"
private const val CB_STREAM_USER_AGENT = "AppleCoreMedia/1.0.0.21H16 (iPhone; U; CPU OS 17_6 like Mac OS X; en_us)"
private val CbBlue = Color(0xFF00A8FF)
private val CbPanel = Color(0xFF101A27)

private data class CbRoom(val username: String, val viewers: Int, val subject: String, val imageUrl: String)
private data class CbTag(val name: String, val roomCount: Int = 0)

private object CbApi {
    private fun openJson(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", CB_USER_AGENT)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("X-Requested-With", "XMLHttpRequest")
            setRequestProperty("Referer", "https://chaturbate.com/")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            check(code in 200..299) { "Chaturbate antwortet mit HTTP $code." }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun tags(gender: String = ""): List<CbTag> = withContext(Dispatchers.IO) {
        val query = "g=${URLEncoder.encode(gender, "UTF-8")}&page=1&limit=100&sort=ht"
        val root = openJson("https://chaturbate.com/api/ts/hashtags/tag-table-data/?$query")
        val array = root.optJSONArray("hashtags") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optString("hashtag").trim().removePrefix("#")
                if (name.isNotBlank()) add(CbTag(name, item.optInt("room_count", 0)))
            }
        }
    }

    suspend fun rooms(tag: String? = null, gender: String = ""): List<CbRoom> = withContext(Dispatchers.IO) {
        val query = buildString {
            append("enable_recommendations=false&limit=60&offset=0")
            if (gender.isNotBlank()) append("&genders=").append(URLEncoder.encode(gender, "UTF-8"))
            if (!tag.isNullOrBlank()) append("&hashtags=").append(URLEncoder.encode(tag, "UTF-8"))
        }
        val root = openJson("$CB_ROOM_ENDPOINT?$query")
        val array = root.optJSONArray("rooms") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until array.length()) {
                val room = array.optJSONObject(index) ?: continue
                val username = room.optString("username").trim()
                if (username.isBlank()) continue
                add(CbRoom(
                    username,
                    room.optInt("num_users", 0),
                    room.optString("subject").replace(Regex("<[^>]*>"), "").trim(),
                    room.optString("img").replace("/riw/", "/ri/")
                ))
            }
        }
    }

    suspend fun stream(username: String): String = withContext(Dispatchers.IO) {
        val payload = "room_slug=${URLEncoder.encode(username, "UTF-8")}&bandwidth=high"
        val connection = (URL(CB_HLS_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", CB_USER_AGENT)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("X-Requested-With", "XMLHttpRequest")
            setRequestProperty("Referer", "https://chaturbate.com/")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val json = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            require(json.optString("room_status") == "public") { "Dieser Raum ist derzeit nicht öffentlich verfügbar." }
            var url = json.optString("url")
            require(url.startsWith("https://")) { "Für diesen Raum ist aktuell kein Stream verfügbar." }
            if (json.optBoolean("cmaf_edge")) {
                url = url.replace("playlist.m3u8", "playlist_sfm4s.m3u8")
                    .replace(Regex("live-.+amlst"), "live-c-fhls/amlst")
            }
            url
        } finally {
            connection.disconnect()
        }
    }
}

@Composable
internal fun CbRoomDirectoryDialog(context: Context, activityVisible: Boolean, onDismiss: () -> Unit) {
    var adultConfirmed by remember { mutableStateOf(true) }
    var rooms by remember { mutableStateOf<List<CbRoom>>(emptyList()) }
    var tags by remember { mutableStateOf<List<CbTag>>(emptyList()) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var selectedGender by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var loadingTags by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedRoom by remember { mutableStateOf<CbRoom?>(null) }
    var streamUrl by remember { mutableStateOf<String?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var zoomed by remember(streamUrl) { mutableStateOf(false) }
    // Keep the list state in the dialog, not inside the conditional list branch.
    // The player replaces that branch; the scroll position must survive the swap.
    // A genuinely different filter starts from the top. No history is persisted.
    val roomsListState = remember(selectedGender, selectedTag) { LazyListState() }
    val genderListState = remember { LazyListState() }
    val tagsListState = remember(selectedGender) { LazyListState() }
    val scope = rememberCoroutineScope()
    val activity = context as? Activity
    val originalOrientation = remember(activity) { activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }

    suspend fun loadTags() {
        loadingTags = true
        try {
            tags = CbApi.tags(selectedGender)
        } catch (_: Exception) {
            tags = emptyList()
        } finally {
            loadingTags = false
        }
    }

    suspend fun loadRooms(tag: String? = selectedTag, gender: String = selectedGender) {
        loading = true
        error = null
        selectedRoom = null
        try {
            rooms = CbApi.rooms(tag, gender)
            if (rooms.isEmpty()) error = if (tag == null) {
                "Aktuell wurden keine öffentlichen Live-Räume geliefert."
            } else {
                "In dieser Kategorie sind momentan keine öffentlichen Live-Räume verfügbar."
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Die CB-Raumliste konnte nicht geladen werden."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(adultConfirmed) {
        if (adultConfirmed) {
            loadTags()
            loadRooms(null, selectedGender)
        }
    }

    // Keep the player's orientation sensor-driven: opening a stream must not force landscape.
    LaunchedEffect(streamUrl) {
        activity?.requestedOrientation = if (streamUrl != null) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            originalOrientation
        }
    }

    DisposableEffect(activity) {
        onDispose { activity?.requestedOrientation = originalOrientation }
    }

    val exoPlayer = remember(streamUrl) {
        streamUrl?.let { uri ->
            val factory = DefaultHttpDataSource.Factory()
                .setUserAgent(CB_STREAM_USER_AGENT)
                .setDefaultRequestProperties(mapOf("Referer" to "https://chaturbate.com/"))
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(uri))
                    prepare()
                    playWhenReady = true
                }
        }
    }
    var activeVideoPlayback by remember(exoPlayer) { mutableStateOf(false) }
    DisposableEffect(exoPlayer) {
        val trackedPlayer = exoPlayer
        fun updateScreenWake(player: Player) {
            activeVideoPlayback = VideoScreenWakePolicy.playback(
                isPlaying = player.isPlaying,
                playWhenReady = player.playWhenReady,
                buffering = player.playbackState == Player.STATE_BUFFERING,
                failed = player.playerError != null,
                suppressed = player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
            )
        }
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                updateScreenWake(player)
            }
            override fun onPlayerError(error: PlaybackException) {
                activeVideoPlayback = false
            }
        }
        if (trackedPlayer != null) {
            trackedPlayer.addListener(listener)
            updateScreenWake(trackedPlayer)
        }
        onDispose {
            trackedPlayer?.removeListener(listener)
            trackedPlayer?.release()
        }
    }

    BackHandler(enabled = streamUrl != null) {
        streamUrl = null
        selectedRoom = null
        playerError = null
    }

    Dialog(
        onDismissRequest = {
            // Back/outside dismissal while watching a stream closes only the player.
            if (streamUrl != null) {
                streamUrl = null
                selectedRoom = null
                playerError = null
            } else {
                activity?.requestedOrientation = originalOrientation
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val inPlayer = streamUrl != null && exoPlayer != null
        // Keep only this visible video dialog awake, never the directory.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        val keepVideoScreenOn = VideoScreenWakePolicy.visibleVideo(
            isVideo = inPlayer,
            activityVisible = activityVisible,
            activePlayback = activeVideoPlayback
        )
        DisposableEffect(dialogWindow, keepVideoScreenOn) {
            val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            val ownsFlag = dialogWindow != null && keepVideoScreenOn &&
                (dialogWindow.attributes.flags and flag) == 0
            if (ownsFlag) dialogWindow?.addFlags(flag)
            onDispose { if (ownsFlag) dialogWindow?.clearFlags(flag) }
        }
        Surface(
            modifier = if (inPlayer) Modifier.fillMaxSize() else Modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 12.dp),
            color = Color(0xFF05080D),
            shape = if (inPlayer) RoundedCornerShape(0.dp) else RoundedCornerShape(20.dp)
        ) {
            if (inPlayer) {
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewContext ->
                            PlayerView(viewContext).apply {
                                player = exoPlayer
                                useController = true
                                de.firetvstick2k2.nebulastream.NebulaPlayerZoom.install(this)
                                resizeMode = if (zoomed) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            }
                        },
                        update = {
                            it.player = exoPlayer
                            it.keepScreenOn = dialogWindow == null && keepVideoScreenOn
                            it.resizeMode = if (zoomed) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                else AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    )
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(onClick = { zoomed = !zoomed }) {
                            Text(if (zoomed) "Einpassen" else "Zoom", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { streamUrl = null; selectedRoom = null; playerError = null },
                        ) { Text("Zurück", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Rocky Media Center · CB", color = CbBlue, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("LIVE-RÄUME", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        TextButton(onClick = onDismiss) { Text("Schließen", color = CbBlue) }
                    }

                    if (!adultConfirmed) {
                        Spacer(Modifier.weight(1f))
                        Text("Nur für Erwachsene (18+)", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("Dieser Bereich kann Inhalte für Erwachsene enthalten. Mit Fortfahren bestätigst du, dass du mindestens 18 Jahre alt bist und die Inhalte an deinem Standort nutzen darfst.", color = Color(0xFFB8C3CF))
                        Button(onClick = { adultConfirmed = true }, modifier = Modifier.fillMaxWidth()) { Text("Ich bin mindestens 18 Jahre alt") }
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Abbrechen") }
                        Spacer(Modifier.weight(1f))
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Öffentliche Räume", color = Color(0xFFB8C3CF), modifier = Modifier.weight(1f))
                            TextButton(onClick = { scope.launch { loadRooms() } }, enabled = !loading) { Text("Aktualisieren", color = CbBlue) }
                        }

                        LazyRow(
                            state = genderListState,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val genders = listOf("Alle" to "", "Frauen" to "f", "Männer" to "m", "Paare" to "c", "Trans" to "t")
                            items(genders, key = { it.second }) { (label, code) ->
                                FilterChip(
                                    selected = selectedGender == code,
                                    onClick = {
                                        selectedGender = code
                                        selectedTag = null
                                        scope.launch {
                                            loadTags()
                                            loadRooms(null, code)
                                        }
                                    },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CbBlue.copy(alpha = 0.22f),
                                        selectedLabelColor = CbBlue
                                    )
                                )
                            }
                        }

                        if (tags.isNotEmpty()) {
                            LazyRow(
                                state = tagsListState,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                item(key = "all") {
                                    FilterChip(
                                        selected = selectedTag == null,
                                        onClick = {
                                            selectedTag = null
                                            scope.launch { loadRooms(null, selectedGender) }
                                        },
                                        label = { Text("Alle") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CbBlue.copy(alpha = 0.22f),
                                            selectedLabelColor = CbBlue
                                        )
                                    )
                                }
                                items(tags, key = { it.name }) { tag ->
                                    FilterChip(
                                        selected = selectedTag == tag.name,
                                        onClick = {
                                            selectedTag = tag.name
                                            scope.launch { loadRooms(tag.name, selectedGender) }
                                        },
                                        label = {
                                            Text(if (tag.roomCount > 0) "${tag.name} · ${tag.roomCount}" else tag.name, maxLines = 1)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CbBlue.copy(alpha = 0.22f),
                                            selectedLabelColor = CbBlue
                                        )
                                    )
                                }
                            }
                        } else if (loadingTags) {
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = CbBlue)
                        }

                        if (loading) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CbBlue)
                            }
                        } else if (error != null) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(error!!, color = Color(0xFFB8C3CF))
                                    Button(onClick = { scope.launch { loadRooms() } }) { Text("Erneut versuchen") }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f), state = roomsListState, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                items(rooms, key = { it.username }) { room ->
                                    Surface(color = CbPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable {
                                        selectedRoom = room
                                        playerError = "Stream wird angefordert …"
                                        scope.launch {
                                            try {
                                                streamUrl = CbApi.stream(room.username)
                                                playerError = null
                                            } catch (exception: Exception) {
                                                playerError = exception.message ?: "Der Stream konnte nicht gestartet werden."
                                            }
                                        }
                                    }) {
                                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            AsyncImage(model = room.imageUrl, contentDescription = "Vorschaubild von ${room.username}", modifier = Modifier.size(76.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(room.username, color = Color.White, fontWeight = FontWeight.Bold)
                                                Text("${room.viewers} Zuschauer", color = CbBlue, fontSize = 12.sp)
                                                if (room.subject.isNotBlank()) Text(room.subject, color = Color(0xFFB8C3CF), fontSize = 11.sp, maxLines = 2)
                                            }
                                            Text("▶", color = CbBlue, fontSize = 20.sp)
                                        }
                                    }
                                }
                            }
                        }

                        playerError?.let { Text(it, color = Color(0xFFB8C3CF), fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}
