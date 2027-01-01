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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import android.widget.Toast
import kotlinx.coroutines.CancellationException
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

    suspend fun tags(gender: String = "", page: Int = 1): List<CbTag> = withContext(Dispatchers.IO) {
        require(page in 1..CbTagCatalog.MAX_PAGES)
        val query = "g=${URLEncoder.encode(gender, "UTF-8")}&page=$page&limit=${CbTagCatalog.PAGE_SIZE}&sort=ht"
        val root = openJson("https://chaturbate.com/api/ts/hashtags/tag-table-data/?$query")
        val array = root.optJSONArray("hashtags") ?: error("Rubriken konnten nicht gelesen werden.")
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
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var selectedGender by remember { mutableStateOf("") }
    var tagCatalog by remember(selectedGender) { mutableStateOf(CbTagCatalog()) }
    var loadingTags by remember(selectedGender) { mutableStateOf(false) }
    var tagError by remember(selectedGender) { mutableStateOf<String?>(null) }
    var tagLoadRequest by remember(selectedGender) { mutableIntStateOf(0) }
    var tagTarget by remember(selectedGender) { mutableStateOf<String?>(null) }
    var forceTagPages by remember(selectedGender) { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var roomReload by remember { mutableIntStateOf(0) }
    var showFavorites by remember { mutableStateOf(false) }
    var requestingRoom by remember { mutableStateOf(false) }
    val favoriteStore = remember(context) { CbFavoriteStore(context) }
    var favorites by remember { mutableStateOf<List<String>>(emptyList()) }
    var favoritesReady by remember { mutableStateOf(false) }
    var favoriteBusy by remember { mutableStateOf(false) }
    var favoriteError by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedRoom by remember { mutableStateOf<CbRoom?>(null) }
    var streamUrl by remember { mutableStateOf<String?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var zoomed by remember(streamUrl) { mutableStateOf(false) }
    // Keep the list state in the dialog, not inside the conditional list branch.
    // The player replaces that branch; the scroll position must survive the swap.
    // A genuinely different filter starts from the top. No history is persisted.
    val roomsListState = remember(selectedGender, selectedTag) { LazyListState() }
    val favoriteListState = remember { LazyListState() }
    val scope = rememberCoroutineScope()
    val activity = context as? Activity
    val originalOrientation = remember(activity) { activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }

    fun requestTags(letter: String?, force: Boolean = false) {
        if (!tagCatalog.hasMore && letter != null) return
        if (letter == null) loadingTags = false
        tagTarget = letter
        forceTagPages = force
        tagLoadRequest++
    }

    // One first page; a selected letter or explicit "more" requests a bounded batch.
    // Stop on empty/repeated pages and discard late results from previous filters.
    LaunchedEffect(adultConfirmed, selectedGender, tagLoadRequest) {
        if (!adultConfirmed || !tagCatalog.hasMore) return@LaunchedEffect
        val gender = selectedGender
        val request = tagLoadRequest
        val target = tagTarget
        val force = forceTagPages
        if (request != 0 && target == null) return@LaunchedEffect
        val batchSize = if (request == 0) 1 else CbTagCatalog.BATCH_PAGES
        loadingTags = true
        tagError = null
        try {
            for (i in 0 until batchSize) {
                if (!tagCatalog.hasMore || selectedGender != gender || tagLoadRequest != request) break
                if (!force && target != null && target.isNotEmpty() && tagCatalog.pastLetter(target)) break
                val page = CbApi.tags(gender, tagCatalog.nextPage)
                if (selectedGender != gender || tagLoadRequest != request) break
                tagCatalog = tagCatalog.append(page)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (selectedGender == gender && tagLoadRequest == request) tagError = "Rubriken konnten nicht weiter geladen werden."
        } finally {
            if (selectedGender == gender && tagLoadRequest == request) loadingTags = false
        }
    }

    LaunchedEffect(adultConfirmed, selectedGender, selectedTag, roomReload, showFavorites) {
        if (!adultConfirmed || showFavorites) { loading = false; return@LaunchedEffect }
        val gender = selectedGender
        val tag = selectedTag
        val request = roomReload
        loading = true
        error = null
        fun current() = selectedGender == gender && selectedTag == tag && roomReload == request && !showFavorites
        try {
            val result = CbApi.rooms(tag, gender)
            if (current()) {
                rooms = result
                if (result.isEmpty()) error = if (tag == null)
                    "Aktuell wurden keine öffentlichen Live-Räume geliefert."
                else "In dieser Kategorie sind momentan keine öffentlichen Live-Räume verfügbar."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (current()) error = "Die CB-Raumliste konnte nicht geladen werden."
        } finally {
            if (current()) loading = false
        }
    }

    LaunchedEffect(favoriteStore) {
        try {
            favorites = withContext(Dispatchers.IO) { favoriteStore.read() }
            favoritesReady = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            favoriteError = "Private Favoriten konnten nicht gelesen werden. Gespeicherte Daten bleiben unangetastet."
        }
    }

    fun toggleFavorite(username: String) {
        if (!favoritesReady || favoriteBusy || !CbFavoriteIds.valid(username)) return
        favoriteBusy = true
        scope.launch {
            try {
                favorites = withContext(Dispatchers.IO) { favoriteStore.toggle(username) }
                favoriteError = null
                Toast.makeText(context, if (CbFavoriteIds.contains(favorites, username)) "Privater Favorit gespeichert" else "Privater Favorit entfernt", Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                favoriteError = "Favorit konnte nicht gespeichert werden."
                Toast.makeText(context, "Favorit konnte nicht gespeichert werden.", Toast.LENGTH_SHORT).show()
            } finally { favoriteBusy = false }
        }
    }

    fun openRoom(room: CbRoom) {
        if (requestingRoom || streamUrl != null) return
        selectedRoom = room
        requestingRoom = true
        playerError = "Stream wird angefordert …"
        scope.launch {
            try {
                // Resolve the current public stream only after an explicit selection.
                streamUrl = CbApi.stream(room.username)
                playerError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                playerError = "Der Raum ist momentan nicht öffentlich verfügbar oder der Stream konnte nicht gestartet werden."
                selectedRoom = null
            } finally { requestingRoom = false }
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
                        selectedRoom?.let { room ->
                            val saved = CbFavoriteIds.contains(favorites, room.username)
                            TextButton(
                                onClick = { toggleFavorite(room.username) },
                                enabled = favoritesReady && !favoriteBusy && CbFavoriteIds.valid(room.username)
                            ) {
                                Text(if (saved) "★ Gemerkt" else "☆ Merken", color = if (saved) CbBlue else Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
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
                            Text(if (showFavorites) "PRIVATE FAVORITEN" else "LIVE-RÄUME", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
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
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            TextButton(
                                onClick = { showFavorites = !showFavorites; playerError = null },
                                enabled = !requestingRoom
                            ) { Text(if (showFavorites) "‹ Live-Räume" else "★ Favoriten (${favorites.size})", color = CbBlue, fontWeight = FontWeight.Bold) }
                            Spacer(Modifier.weight(1f))
                            if (!showFavorites) {
                                TextButton(onClick = { roomReload++ }, enabled = !loading && !requestingRoom) {
                                    Text("Aktualisieren", color = CbBlue)
                                }
                            }
                        }

                        if (showFavorites) {
                            Text("Nur lokal gespeichert. Beim Öffnen wird der aktuelle öffentliche Stream angefragt.",
                                color = Color(0xFFB8C3CF), fontSize = 12.sp)
                            favoriteError?.let { Text(it, color = Color(0xFFB8C3CF), fontSize = 12.sp) }
                            if (!favoritesReady && favoriteError == null) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = CbBlue)
                                }
                            } else if (favorites.isEmpty()) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text("Noch keine privaten Favoriten. Im Player auf ☆ Merken tippen.", color = Color(0xFFB8C3CF))
                                }
                            } else {
                                LazyColumn(Modifier.weight(1f), state = favoriteListState, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    items(favorites, key = { it.lowercase(java.util.Locale.ROOT) }) { username ->
                                        Surface(color = CbPanel, shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth().clickable(enabled = !requestingRoom) { openRoom(CbRoom(username, 0, "", "")) }) {
                                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(username, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                TextButton(onClick = { toggleFavorite(username) }, enabled = favoritesReady && !favoriteBusy && !requestingRoom) {
                                                    Text("Entfernen", color = CbBlue)
                                                }
                                                Text("▶", color = CbBlue, fontSize = 20.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            CbFilterMenus(
                                gender = selectedGender, selectedTag = selectedTag, catalog = tagCatalog,
                                loadingTags = loadingTags, tagError = tagError, enabled = !requestingRoom,
                                onGender = { code ->
                                    if (selectedGender != code) { selectedGender = code; selectedTag = null; playerError = null }
                                },
                                onTag = { tag ->
                                    if (selectedTag != tag) { selectedTag = tag; playerError = null }
                                },
                                onLetter = { letter -> requestTags(letter) },
                                onMore = { letter -> requestTags(letter, true) }
                            )
                            if (loading) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = CbBlue)
                                }
                            } else if (error != null) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(error!!, color = Color(0xFFB8C3CF))
                                        Button(onClick = { roomReload++ }, enabled = !requestingRoom) { Text("Erneut versuchen") }
                                    }
                                }
                            } else {
                                LazyColumn(Modifier.weight(1f), state = roomsListState, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    items(rooms, key = { it.username }) { room ->
                                        Surface(color = CbPanel, shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth().clickable(enabled = !requestingRoom) { openRoom(room) }) {
                                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                AsyncImage(model = room.imageUrl, contentDescription = "Vorschaubild von ${room.username}", modifier = Modifier.size(76.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                                Spacer(Modifier.width(12.dp))
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(room.username, color = Color.White, fontWeight = FontWeight.Bold)
                                                    Text("${room.viewers} Zuschauer", color = CbBlue, fontSize = 12.sp)
                                                    if (room.subject.isNotBlank()) Text(room.subject, color = Color(0xFFB8C3CF), fontSize = 11.sp, maxLines = 2)
                                                }
                                                Text(if (CbFavoriteIds.contains(favorites, room.username)) "★" else "▶", color = CbBlue, fontSize = 20.sp)
                                            }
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


@Composable
private fun CbFilterMenus(
    gender: String,
    selectedTag: String?,
    catalog: CbTagCatalog,
    loadingTags: Boolean,
    tagError: String?,
    enabled: Boolean,
    onGender: (String) -> Unit,
    onTag: (String?) -> Unit,
    onLetter: (String?) -> Unit,
    onMore: (String) -> Unit
) {
    val genders = listOf("Alle" to "", "Frauen" to "f", "Männer" to "m", "Paare" to "c", "Trans" to "t")
    var genderOpen by remember { mutableStateOf(false) }
    var tagOpen by remember(gender) { mutableStateOf(false) }
    // null = alphabet index, "" = all loaded, "#" = other initial characters.
    var group by remember(gender) { mutableStateOf<String?>(null) }
    var query by remember(gender) { mutableStateOf("") }
    var segment by remember(gender) { mutableIntStateOf(0) }
    val pageSize = 60
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text("Personen", color = Color(0xFFB8C3CF), fontSize = 12.sp)
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { tagOpen = false; genderOpen = true },
                    enabled = enabled, modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(genders.firstOrNull { it.second == gender }?.first ?: "Alle",
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("▾", color = CbBlue)
                }
                DropdownMenu(expanded = genderOpen, onDismissRequest = { genderOpen = false }) {
                    genders.forEach { (label, code) ->
                        DropdownMenuItem(text = { Text(if (gender == code) "✓ $label" else label) }, onClick = {
                            genderOpen = false
                            onGender(code)
                        })
                    }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text("Rubrik", color = Color(0xFFB8C3CF), fontSize = 12.sp)
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { genderOpen = false; group = null; query = ""; segment = 0; tagOpen = true },
                    enabled = enabled, modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(selectedTag ?: "Alle Rubriken", color = Color.White,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("▾", color = CbBlue)
                }
                // Reset the popup's scroll position when entering a letter or another result page.
                key(group, segment) {
                    DropdownMenu(expanded = tagOpen, onDismissRequest = { tagOpen = false; if (group != null) onLetter(null) },
                        modifier = Modifier.widthIn(min = 220.dp, max = 288.dp).heightIn(max = 440.dp)) {
                        if (group == null) {
                            DropdownMenuItem(
                                text = { Text(if (selectedTag == null) "✓ Alle Rubriken" else "Alle Rubriken") },
                                onClick = { tagOpen = false; onTag(null) }
                            )
                            DropdownMenuItem(text = { Text("🔎  Alle / Suche") }, onClick = {
                                group = ""; query = ""; segment = 0; onLetter("")
                            })
                            Text("A–Z · ${catalog.entries.size} geladen", color = CbBlue,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontWeight = FontWeight.Bold)
                            ('A'..'Z').map { it.toString() }.chunked(4).forEach { letters ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                                    letters.forEach { letter ->
                                        TextButton(onClick = { group = letter; query = ""; segment = 0; onLetter(letter) },
                                            modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
                                            Text(letter, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    repeat(4 - letters.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            DropdownMenuItem(text = { Text("0–9 / Sonstige") }, onClick = {
                                group = "#"; query = ""; segment = 0; onLetter("#")
                            })
                            if (loadingTags) LinearProgressIndicator(Modifier.fillMaxWidth(), color = CbBlue)
                            tagError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
                                DropdownMenuItem(text = { Text("Erneut versuchen") }, onClick = { onMore("") }, enabled = !loadingTags && catalog.hasMore)
                            }
                        } else {
                            val letter = group.orEmpty()
                            val matches = remember(catalog, letter, query) { catalog.matching(query, letter) }
                            DropdownMenuItem(text = { Text("‹  A–Z", color = CbBlue, fontWeight = FontWeight.Bold) },
                                onClick = { group = null; query = ""; segment = 0; onLetter(null) })
                            val section = when (letter) { "" -> "Alle Rubriken"; "#" -> "Sonstige"; else -> "Rubrik $letter" }
                            Text("$section · ${matches.size} geladen", fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                            OutlinedTextField(
                                value = query, onValueChange = { query = it.take(100); segment = 0 },
                                singleLine = true, label = { Text("Suchen") },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            if (loadingTags) LinearProgressIndicator(Modifier.fillMaxWidth(), color = CbBlue)
                            tagError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(10.dp)) }
                            if (catalog.hasMore) {
                                DropdownMenuItem(text = { Text(if (loadingTags) "Rubriken werden geladen …" else "Weitere Rubriken laden", color = CbBlue) },
                                    onClick = { onMore(letter) }, enabled = !loadingTags)
                            } else if (catalog.capped) {
                                Text("Abrufgrenze erreicht.", color = Color.Gray, modifier = Modifier.padding(10.dp))
                            }
                            if (segment > 0) DropdownMenuItem(text = { Text("‹ Vorherige $pageSize") }, onClick = { segment-- })
                            if (matches.isEmpty() && !loadingTags) {
                                Text(if (catalog.hasMore) "Noch kein Treffer in geladenen Seiten." else "Keine passende Rubrik geliefert.",
                                    modifier = Modifier.padding(12.dp), color = Color.Gray)
                            }
                            matches.drop(segment * pageSize).take(pageSize).forEach { tag ->
                                val label = if (tag.roomCount > 0) "${tag.name} · ${tag.roomCount}" else tag.name
                                DropdownMenuItem(
                                    text = { Text(if (tag.name == selectedTag) "✓ $label" else label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = { tagOpen = false; onLetter(null); onTag(tag.name) }
                                )
                            }
                            if ((segment + 1) * pageSize < matches.size) {
                                DropdownMenuItem(text = { Text("Nächste $pageSize ›") }, onClick = { segment++ })
                            }
                        }
                    }
                }
            }
        }
    }
}
