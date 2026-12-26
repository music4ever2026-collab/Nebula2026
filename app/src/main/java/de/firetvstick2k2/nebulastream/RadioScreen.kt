package de.firetvstick2k2.nebulastream

import android.app.Activity
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.media.audiofx.Visualizer
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import androidx.compose.ui.text.style.TextAlign
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import android.content.ComponentName
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.util.UUID

private val RadioBlue = Color(0xFF00A8FF)
private val RadioBlueSoft = Color(0xFF69C9FF)
private val RadioPanel = Color(0xFF080B12)
private val RadioMuted = Color(0xFF9AA9B8)

private data class RadioStation(
    val id: String,
    val name: String,
    val url: String,
    val country: String = "",
    val language: String = "",
    val tags: String = "",
    val bitrate: Int = 0,
    val favicon: String = "",
    val source: String = "Radio-Browser"
)

private fun RadioStation.toJson() = JSONObject().apply {
    put("id", id); put("name", name); put("url", url); put("country", country)
    put("language", language); put("tags", tags); put("bitrate", bitrate)
    put("favicon", favicon); put("source", source)
}

private fun stationFromJson(value: JSONObject) = RadioStation(
    id = value.optString("id", UUID.randomUUID().toString()),
    name = value.optString("name", "Unbekannter Sender"),
    url = value.optString("url"),
    country = value.optString("country"),
    language = value.optString("language"),
    tags = value.optString("tags"),
    bitrate = value.optInt("bitrate"),
    favicon = value.optString("favicon"),
    source = value.optString("source", "Eigener Stream")
)

private fun loadRadioFavorites(context: Context): List<RadioStation> = runCatching {
    val raw = context.getSharedPreferences("nebula_radio", Context.MODE_PRIVATE)
        .getString("favorites", "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).map { stationFromJson(array.getJSONObject(it)) }
}.getOrDefault(emptyList())

private fun saveRadioFavorites(context: Context, stations: List<RadioStation>) {
    val array = JSONArray()
    stations.forEach { array.put(it.toJson()) }
    context.getSharedPreferences("nebula_radio", Context.MODE_PRIVATE)
        .edit().putString("favorites", array.toString()).apply()
}

private suspend fun searchRadioStations(term: String): List<RadioStation> = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(term, "UTF-8")
    val path = "/json/stations/search?name=$encoded&limit=60&hidebroken=true&order=clickcount&reverse=true"
    // Discover the current Radio Browser mirrors dynamically. The service explicitly
    // recommends resolving all.api.radio-browser.info and reverse-resolving each IP.
    val discovered = runCatching {
        java.net.InetAddress.getAllByName("all.api.radio-browser.info")
            .map { it.canonicalHostName.lowercase(Locale.ROOT) }
            .filter { it.endsWith(".api.radio-browser.info") }
            .distinct()
            .map { "https://$it" }
            .shuffled()
    }.getOrDefault(emptyList())
    // Keep stable fallbacks in case DNS/reverse-DNS discovery is unavailable.
    val endpoints = (discovered + listOf(
        "https://de1.api.radio-browser.info",
        "https://all.api.radio-browser.info"
    )).distinct()
    val errors = mutableListOf<String>()
    for (base in endpoints) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "NEBULA-Stream/1.0 (Android)")
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                errors += "$base: HTTP $code"
                continue
            }
            val payload = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val array = JSONArray(payload)
            return@withContext (0 until array.length()).mapNotNull { index ->
                val item = array.getJSONObject(index)
                val stream = item.optString("url_resolved").ifBlank { item.optString("url") }
                if (stream.isBlank()) null else RadioStation(
                    id = item.optString("stationuuid", UUID.randomUUID().toString()),
                    name = item.optString("name", "Unbekannter Sender"),
                    url = stream,
                    country = item.optString("country"),
                    language = item.optString("language"),
                    tags = item.optString("tags"),
                    bitrate = item.optInt("bitrate"),
                    favicon = item.optString("favicon")
                )
            }
        } catch (error: Exception) {
            errors += "$base: ${error.javaClass.simpleName}: ${error.message ?: "Unbekannter Netzwerkfehler"}"
        } finally {
            connection?.disconnect()
        }
    }
    throw IllegalStateException(
        "Radio-Browser ist über ${endpoints.size} Server nicht erreichbar. " +
            errors.joinToString(" | ")
    )
}

@Composable
fun NebulaRadioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val favorites = remember { mutableStateListOf<RadioStation>().apply { addAll(loadRadioFavorites(context)) } }
    var current by remember { mutableStateOf<RadioStation?>(null) }
    var playing by remember { mutableStateOf(false) }
    var searchTerm by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var showResults by remember { mutableStateOf(false) }
    var showSearchPanel by remember { mutableStateOf(false) }
    var showLandscapeCockpit by remember { mutableStateOf(false) }
    val hostActivity = context as? Activity
    var previousRadioOrientation by remember {
        mutableStateOf(hostActivity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
    }
    var showOwnStream by remember { mutableStateOf(false) }
    var ownName by remember { mutableStateOf("") }
    var ownUrl by remember { mutableStateOf("") }
    var probeReady by remember { mutableStateOf(false) }
    var probeMessage by remember { mutableStateOf<String?>(null) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val auditionedUrls = remember { mutableStateListOf<String>() }
    var player by remember { mutableStateOf<MediaController?>(null) }
    var radioAudioSessionId by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, NebulaRadioService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            runCatching { future.get() }.onSuccess { controller ->
                player = controller
                radioAudioSessionId = context.getSharedPreferences("nebula_radio_runtime", Context.MODE_PRIVATE)
                    .getInt("audio_session_id", 0)
            }
        }, context.mainExecutor)
        onDispose {
            player = null
            MediaController.releaseFuture(future)
        }
    }

    DisposableEffect(context) {
        val sleepReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: android.content.Intent?) {
                if (intent?.action == ACTION_SLEEP_STOP_PLAYBACK) {
                    player?.stop()
                    playing = false
                    probeReady = false
                }
            }
        }
        ContextCompat.registerReceiver(
            context, sleepReceiver, IntentFilter(ACTION_SLEEP_STOP_PLAYBACK),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(sleepReceiver) }
    }

    DisposableEffect(player) {
        val activePlayer = player
        if (activePlayer == null) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && current != null) {
                    playing = activePlayer.isPlaying
                    current?.url?.let { url -> if (url !in auditionedUrls) auditionedUrls.add(url) }
                    if (showOwnStream) {
                        probeReady = true
                        probeMessage = "Stream bereit – bitte kurz reinhören. Mit dem Herz speicherst du ihn."
                    }
                }
                if (state == Player.STATE_ENDED) playing = false
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playing = false
                probeReady = false
                playbackError = "Stream konnte nicht abgespielt werden. Bitte URL prüfen oder anderen Stream versuchen."
                probeMessage = playbackError
            }
        }
        activePlayer.addListener(listener)
        onDispose { activePlayer.removeListener(listener) }
    }

    fun persistFavorites() {
        saveRadioFavorites(context, favorites.toList())
        NebulaRadioWidgetProvider.refreshAll(context)
    }
    fun playStation(station: RadioStation, isProbe: Boolean = false) {
        playbackError = null
        current = station
        probeReady = false
        if (isProbe) {
            probeMessage = "Verbinde mit dem Stream …"
        }
        val activePlayer = player
        if (activePlayer == null) {
            playbackError = "Radio-Dienst wird noch gestartet. Bitte kurz erneut versuchen."
            return
        }
        activePlayer.setMediaItem(
            MediaItem.Builder()
                .setUri(station.url)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(station.name)
                        .setArtist(listOf(station.tags, station.country).filter(String::isNotBlank).joinToString(" · "))
                        .setArtworkUri(station.favicon.takeIf { it.isNotBlank() }?.let(android.net.Uri::parse))
                        .build()
                ).build()
        )
        activePlayer.prepare()
        activePlayer.play()
        playing = true
    }
    fun toggleFavorite(station: RadioStation) {
        val existing = favorites.indexOfFirst { it.id == station.id || it.url == station.url }
        if (existing >= 0) favorites.removeAt(existing) else favorites.add(0, station)
        persistFavorites()
    }

    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Compact persistent-in-screen player
        Surface(
            color = RadioPanel, shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF123D59))
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.radio_now_playing).uppercase(), color = RadioBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text(current?.name ?: stringResource(R.string.radio_choose_station), color = Color.White,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                    current?.takeIf { it.bitrate > 0 }?.let { station ->
                        Text("${station.bitrate} kbit/s", color = RadioBlueSoft, fontSize = 10.sp, maxLines = 1)
                    }
                    Text(if (playing) stringResource(R.string.radio_playback_active) else if (current != null) stringResource(R.string.radio_playback_paused) else stringResource(R.string.radio_choose_station),
                        color = RadioMuted, fontSize = 11.sp, maxLines = 1)
                }
                IconButton(onClick = {
                    if (current != null) {
                        if (player?.isPlaying == true) player?.pause() else player?.play()
                    }
                }, enabled = current != null) {
                    Text(if (playing) "Ⅱ" else "▶", color = RadioBlue, fontSize = 25.sp)
                }
                IconButton(onClick = { player?.stop(); playing = false; probeReady = false }) {
                    Text("■", color = RadioMuted, fontSize = 20.sp)
                }
                IconButton(
                    onClick = {
                        if (current != null) {
                            previousRadioOrientation = hostActivity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            hostActivity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            showLandscapeCockpit = true
                        }
                    },
                    enabled = current != null
                ) {
                    Text("⛶", color = if (current != null) RadioBlue else RadioMuted, fontSize = 25.sp)
                }
            }
        }

        // Sendersuche direkt unter dem Player; Favoriten folgen darunter.
        Surface(
            color = RadioPanel,
            shape = RoundedCornerShape(12.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF123D59)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().clickable { showSearchPanel = !showSearchPanel }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⌕", color = RadioBlue, fontSize = 21.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.radio_search_stations).uppercase(), color = RadioBlue, fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                    Text(if (showSearchPanel) "⌃" else "⌄", color = RadioBlue, fontSize = 20.sp)
                }
                if (showSearchPanel) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        OutlinedTextField(
                            value = searchTerm, onValueChange = { searchTerm = it },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            placeholder = { Text(stringResource(R.string.radio_search_hint)) },
                            leadingIcon = { Text("⌕", color = RadioBlue, fontSize = 22.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RadioBlue, unfocusedBorderColor = Color(0xFF173B52),
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                cursorColor = RadioBlue
                            )
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    searching = true; searchError = null
                                    scope.launch {
                                        runCatching { searchRadioStations(searchTerm.trim()) }
                                            .onSuccess { results = it; showResults = true }
                                            .onFailure { searchError = it.message ?: "Suche fehlgeschlagen." }
                                        searching = false
                                    }
                                },
                                enabled = searchTerm.isNotBlank() && !searching,
                                colors = ButtonDefaults.buttonColors(containerColor = RadioBlue)
                            ) {
                                if (searching) CircularProgressIndicator(Modifier.size(17.dp), color = Color.White, strokeWidth = 2.dp)
                                else Text("⌕", fontSize = 18.sp)
                                Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_search))
                            }
                            OutlinedButton(
                                onClick = { showOwnStream = true; ownName = ""; ownUrl = ""; probeReady = false; probeMessage = null },
                                border = androidx.compose.foundation.BorderStroke(1.dp, RadioBlue),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RadioBlue)
                            ) {
                                Text("＋", fontSize = 18.sp)
                                Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.radio_custom_stream))
                            }
                        }
                        searchError?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.radio_favorites).uppercase(), color = RadioBlue, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.radio_favorites_count, favorites.size), color = RadioMuted, fontSize = 12.sp)
        }
        if (favorites.isEmpty()) {
            Surface(color = RadioPanel, shape = RoundedCornerShape(14.dp)) {
                Text(stringResource(R.string.radio_no_favorites),
                    Modifier.padding(16.dp), color = RadioMuted)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                favorites.forEach { station ->
                    RadioStationRow(
                        station = station, isFavorite = true,
                        onPlay = { playStation(station) },
                        onFavorite = { toggleFavorite(station) },
                        favoriteEnabled = true
                    )
                }
            }
        }
    }

    LaunchedEffect(playing) {
        if (playing) {
            val runtimePrefs = context.getSharedPreferences("nebula_radio_runtime", Context.MODE_PRIVATE)
            while (true) {
                val latestSessionId = runtimePrefs.getInt("audio_session_id", 0)
                if (latestSessionId != radioAudioSessionId) {
                    radioAudioSessionId = latestSessionId
                }
                kotlinx.coroutines.delay(300)
            }
        }
    }

    BackHandler(enabled = showLandscapeCockpit) {
        showLandscapeCockpit = false
        hostActivity?.requestedOrientation = previousRadioOrientation
    }

    if (showLandscapeCockpit) Dialog(
        onDismissRequest = {
            showLandscapeCockpit = false
            hostActivity?.requestedOrientation = previousRadioOrientation
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        NebulaRadioLandscapeCockpit(
            stationName = current?.name.orEmpty(),
            subtitle = current?.let { listOf(it.tags, it.country).filter(String::isNotBlank).joinToString(" · ") }.orEmpty(),
            bitrate = current?.bitrate ?: 0,
            playing = playing,
            favicon = current?.favicon.orEmpty(),
            audioSessionId = radioAudioSessionId,
            onPlayPause = {
                if (current != null) {
                    if (player?.isPlaying == true) player?.pause() else player?.play()
                }
            },
            onStop = { player?.stop(); playing = false },
            onClose = {
                showLandscapeCockpit = false
                hostActivity?.requestedOrientation = previousRadioOrientation
            }
        )
    }

    if (showResults) Dialog(onDismissRequest = { showResults = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), color = Color(0xFF050A14), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.radio_search_results).uppercase(), color = RadioBlue, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text(stringResource(R.string.radio_results_count, results.size), color = RadioMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { showResults = false }) { Text(stringResource(R.string.action_close), color = RadioBlue) }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results, key = { it.id }) { station ->
                        RadioStationRow(
                            station = station,
                            isFavorite = favorites.any { it.id == station.id || it.url == station.url },
                            onPlay = { playStation(station, isProbe = true) },
                            onFavorite = { if (station.url in auditionedUrls) toggleFavorite(station) },
                            favoriteEnabled = station.url in auditionedUrls
                        )
                    }
                }
            }
        }
    }

    if (showOwnStream) AlertDialog(
        onDismissRequest = { showOwnStream = false; player?.stop(); playing = false },
        containerColor = RadioPanel,
        title = { Text(stringResource(R.string.radio_add_custom_stream), color = RadioBlue) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = ownName, onValueChange = { ownName = it },
                    label = { Text(stringResource(R.string.radio_station_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ownUrl, onValueChange = { ownUrl = it },
                    label = { Text("https://… oder http://…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                probeMessage?.let { Text(it, color = if (probeReady) RadioBlueSoft else Color(0xFFFFB4AB), fontSize = 12.sp) }
                Button(
                    onClick = {
                        val uri = android.net.Uri.parse(ownUrl.trim())
                        if ((uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank()) {
                            playStation(RadioStation(UUID.randomUUID().toString(),
                                ownName.trim().ifBlank { uri.host ?: "Eigener Sender" }, ownUrl.trim(), source = "Eigener Stream"), true)
                        } else probeMessage = "Bitte eine gültige HTTP- oder HTTPS-Stream-URL eingeben."
                    },
                    enabled = ownUrl.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = RadioBlue)
                ) { Text(stringResource(R.string.radio_preview)) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = probeReady && current?.url == ownUrl.trim(),
                onClick = {
                    current?.let { station ->
                        val saved = station.copy(name = ownName.trim().ifBlank { station.name }, source = "Eigener Stream")
                        val existing = favorites.indexOfFirst { it.url == saved.url }
                        if (existing >= 0) favorites[existing] = saved else favorites.add(0, saved)
                        persistFavorites()
                    }
                    showOwnStream = false
                }
            ) { Text("♡ " + stringResource(R.string.radio_add_favorite), color = RadioBlue) }
        },
        dismissButton = { TextButton(onClick = { showOwnStream = false; player?.stop(); playing = false }) { Text(stringResource(R.string.action_cancel), color = RadioMuted) } }
    )

    playbackError?.let { error ->
        AlertDialog(onDismissRequest = { playbackError = null }, title = { Text(stringResource(R.string.radio_stream)) },
            text = { Text(stringResource(R.string.radio_playback_failed)) }, confirmButton = { TextButton(onClick = { playbackError = null }) { Text(stringResource(R.string.action_close)) } })
    }
}


private enum class RadioCockpitPage(val label: String) {
    DAB_SPACE("DAB SPACE"),
    NEON_BARS("NEON BARS"),
    NEBULA_MUSIC("ROCKY MUSIC"),
    DJANE("DJANE"),
    NEBULA_VIKING("VIKING"),
    NEBULA_PULSE("ROCKY PULSE"),
    NEBULA_SKULL_BASS("SKULL BASS"),
    RETRO_LCD("RMC FLOW"),
    ANALOG_RMS("ANALOG RMS"),
    CRT_SCOPE("CRT SCOPE"),
    TIMER("TIMER"),
    ALARM("WECKER")
}

@Composable
private fun NebulaRadioLandscapeCockpit(
    stationName: String,
    subtitle: String,
    bitrate: Int,
    playing: Boolean,
    favicon: String,
    audioSessionId: Int,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current
    var spectrum by remember { mutableStateOf(FloatArray(24)) }
    DisposableEffect(view) {
        view.keepScreenOn = true
        val window = (view.parent as? DialogWindowProvider)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        if (window != null && controller != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val preferences = remember(context) {
        context.getSharedPreferences("nebula_radio", Context.MODE_PRIVATE)
    }
    var selectedPage by remember {
        mutableStateOf(
            runCatching {
                RadioCockpitPage.valueOf(preferences.getString("cockpit_page", "DAB_SPACE") ?: "DAB_SPACE")
            }.getOrDefault(RadioCockpitPage.DAB_SPACE).let { saved ->
                if (!BuildConfig.PERSONAL_EDITION && saved in setOf(RadioCockpitPage.DJANE, RadioCockpitPage.NEBULA_VIKING)) {
                    RadioCockpitPage.DAB_SPACE
                } else saved
            }
        )
    }
    val retroActive = selectedPage in setOf(RadioCockpitPage.RETRO_LCD, RadioCockpitPage.ANALOG_RMS, RadioCockpitPage.CRT_SCOPE)
    val wantsWave = selectedPage in setOf(RadioCockpitPage.RETRO_LCD, RadioCockpitPage.ANALOG_RMS, RadioCockpitPage.CRT_SCOPE)
    var spectrumAvailable by remember { mutableStateOf(false) }
    val lastRetroFft = remember { java.util.concurrent.atomic.AtomicLong(0) }
    val lastRetroWave = remember { java.util.concurrent.atomic.AtomicLong(0) }
    var retroWave by remember { mutableStateOf<RetroFrame?>(null) }
    val retroForeground = rememberRetroForeground()
    val capturePlaying = playing && (!retroActive || retroForeground)
    DisposableEffect(audioSessionId, capturePlaying, retroActive, wantsWave) {
        var visualizer: Visualizer? = null
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        spectrum = FloatArray(24); spectrumAvailable = false; retroWave = null
        lastRetroFft.set(0); lastRetroWave.set(0)
        if (capturePlaying && audioSessionId > 0) {
            runCatching {
                val capture = Visualizer(audioSessionId)
                visualizer = capture
                capture.apply {
                    if (retroActive) check(setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED) == Visualizer.SUCCESS)
                    captureSize = Visualizer.getCaptureSizeRange()[1]
                    check(setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int
                        ) {
                            if (alive.get() && wantsWave && waveform != null && waveform.isNotEmpty()) {
                                retroWave = RetroWaveMath.visualizerWave(waveform, (samplingRate / 1000).coerceAtLeast(8000))
                                lastRetroWave.set(System.nanoTime())
                            }
                        }

                        override fun onFftDataCapture(
                            visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int
                        ) {
                            if (!alive.get() || fft == null || fft.size < 8) return
                            val bins = FloatArray(24)
                            val usable = (fft.size / 2).coerceAtLeast(1)
                            // Android Visualizer reports the capture rate in milli-Hz.
                            // Build logarithmic frequency buckets so the Pulse renderer can
                            // distinguish the region around/above the user's ~80 Hz bass threshold.
                            val sampleRateHz = (samplingRate / 1000f).coerceAtLeast(8_000f)
                            val binWidthHz = sampleRateHz / fft.size.toFloat()
                            val minFrequency = 30f
                            val maxFrequency = minOf(12_000f, sampleRateHz * 0.48f)
                            for (i in bins.indices) {
                                val lowHz = minFrequency * Math.pow(
                                    (maxFrequency / minFrequency).toDouble(),
                                    i / bins.size.toDouble()
                                ).toFloat()
                                val highHz = minFrequency * Math.pow(
                                    (maxFrequency / minFrequency).toDouble(),
                                    (i + 1) / bins.size.toDouble()
                                ).toFloat()
                                val startBin = (lowHz / binWidthHz).toInt().coerceIn(1, usable - 1)
                                val endBin = (highHz / binWidthHz).toInt().coerceAtLeast(startBin + 1)
                                    .coerceAtMost(usable)
                                var peak = 0.0
                                for (bin in startBin until endBin) {
                                    val real = fft[2 * bin].toInt()
                                    val imaginary = fft[2 * bin + 1].toInt()
                                    val magnitude = kotlin.math.sqrt((real * real + imaginary * imaginary).toDouble())
                                    if (magnitude > peak) peak = magnitude
                                }
                                bins[i] = (kotlin.math.log10(1.0 + peak) * 92.0).toFloat().coerceIn(0f, 255f)
                            }
                            spectrum = bins
                            spectrumAvailable = samplingRate > 0
                            lastRetroFft.set(System.nanoTime())
                            NebulaBassMeter.publishSpectrum(bins)
                        }
                    }, Visualizer.getMaxCaptureRate() / 2, wantsWave, true) == Visualizer.SUCCESS)
                    enabled = true
                }
            }.onFailure {
                alive.set(false)
                runCatching { visualizer?.release() }; visualizer = null
                spectrum = FloatArray(24); spectrumAvailable = false; retroWave = null
            }
        } else {
            spectrum = FloatArray(24)
            NebulaBassMeter.reset()
        }
        onDispose {
            alive.set(false)
            runCatching { visualizer?.enabled = false }
            runCatching { visualizer?.release() }
        }
    }
    val retroFrame = remember(spectrum, spectrumAvailable, retroWave, capturePlaying, retroActive) {
        if (!capturePlaying || !retroActive) null
        else if (spectrumAvailable || retroWave != null) (retroWave ?: RetroFrame()).copy(
            bands = FloatArray(24) { (spectrum.getOrElse(it) { 0f } / 255f).coerceIn(0f,1f) },
            hasSpectrum = spectrumAvailable
        ) else null
    }
    var clockText by remember { mutableStateOf("") }
    var showSkinMenu by remember { mutableStateOf(false) }
    var leftPanelOpen by remember { mutableStateOf(false) }
    var panelActivity by remember { mutableIntStateOf(0) }
    val panelOffset by animateDpAsState(targetValue = if (leftPanelOpen) 0.dp else (-78).dp, label = "viking-left-panel")

    LaunchedEffect(leftPanelOpen, panelActivity, showSkinMenu) {
        if (leftPanelOpen && !showSkinMenu) {
            kotlinx.coroutines.delay(3000)
            if (!showSkinMenu) leftPanelOpen = false
        }
    }

    LaunchedEffect(selectedPage) {
        preferences.edit().putString("cockpit_page", selectedPage.name).apply()
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            clockText = SimpleDateFormat("HH:mm", Locale.GERMANY).format(now)
            val nanos = System.nanoTime()
            if (nanos - lastRetroFft.get() > 1_000_000_000L) spectrumAvailable = false
            if (nanos - lastRetroWave.get() > 1_000_000_000L) retroWave = null
            kotlinx.coroutines.delay(1000)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val cockpitWidth = maxWidth
        val cockpitHeight = maxHeight
        if (selectedPage == RadioCockpitPage.DAB_SPACE) {
            Image(
                painter = painterResource(id = R.drawable.nebula_radio_landscape_background),
                contentDescription = stringResource(R.string.radio_dab_background),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(Modifier.fillMaxSize().background(Color(0xFF020711)))
        }

        val artworkFullscreen = selectedPage in setOf(RadioCockpitPage.NEBULA_SKULL_BASS, RadioCockpitPage.NEBULA_VIKING)
        Column(
            Modifier.fillMaxSize().then(
                if (artworkFullscreen) Modifier else Modifier.padding(
                    horizontal = cockpitWidth * 0.025f,
                    vertical = cockpitHeight * 0.025f
                )
            ),
            verticalArrangement = Arrangement.spacedBy(if (artworkFullscreen) 0.dp else cockpitHeight * 0.018f)
        ) {
            if (!artworkFullscreen) Row(
                Modifier.fillMaxWidth().weight(0.11f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedPage != RadioCockpitPage.DAB_SPACE) {
                    Text(
                        selectedPage.label,
                        color = RadioBlue,
                        fontSize = (cockpitHeight.value * 0.035f).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .offset(x = -cockpitWidth * 0.085f)
                        .widthIn(min = cockpitWidth * 0.13f)
                        .heightIn(min = cockpitHeight * 0.12f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        clockText,
                        color = Color.White,
                        fontSize = (cockpitHeight.value * 0.067f).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.width(cockpitWidth * 0.018f))
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Text("×", color = RadioBlueSoft.copy(alpha = 0.42f), fontSize = (cockpitHeight.value * 0.027f).sp)
                }
            }

            when (selectedPage) {
                RadioCockpitPage.DAB_SPACE -> {
                    Box(Modifier.fillMaxWidth().weight(0.70f)) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(cockpitWidth * 0.025f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.fillMaxHeight().weight(0.27f).aspectRatio(1f).offset(x = -cockpitWidth * 0.012f, y = -cockpitHeight * 0.077f)
                                .border(2.dp, RadioBlue, RoundedCornerShape(18.dp))
                                .background(Color(0xB5080B12), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            var logoLoadFailed by remember(favicon) { mutableStateOf(favicon.isBlank()) }
                            if (!logoLoadFailed) {
                                AsyncImage(
                                    model = favicon,
                                    contentDescription = stringResource(R.string.radio_station_logo_description, stationName),
                                    modifier = Modifier.fillMaxSize().padding(10.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit,
                                    onError = { logoLoadFailed = true }
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.nebula_radio_placeholder),
                                    contentDescription = stringResource(R.string.radio_placeholder_logo),
                                    modifier = Modifier.fillMaxSize().padding(4.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                        Column(
                            Modifier.weight(0.73f).offset(y = -cockpitHeight * 0.054f),
                            verticalArrangement = Arrangement.spacedBy(cockpitHeight * 0.012f)
                        ) {
                            Text(if (playing) "● JETZT LÄUFT" else stringResource(R.string.radio_title),
                                color = Color(0xFF8FE5FF), fontSize = (cockpitHeight.value * 0.032f).sp,
                                fontWeight = FontWeight.Bold)
                            Text(stationName.ifBlank { stringResource(R.string.radio_choose_station) },
                                color = Color.White, fontSize = (cockpitHeight.value * 0.065f).sp,
                                fontWeight = FontWeight.Black, maxLines = 1)
                            if (subtitle.isNotBlank()) Text(subtitle, color = Color(0xFFEAF7FF),
                                fontSize = (cockpitHeight.value * 0.038f).sp, maxLines = 1)
                            if (bitrate > 0) Text("$bitrate kbit/s", color = Color.White,
                                fontSize = (cockpitHeight.value * 0.034f).sp)
                        }
                    }
                    }
                }
                RadioCockpitPage.NEON_BARS,
                RadioCockpitPage.NEBULA_MUSIC,
                RadioCockpitPage.DJANE,
                RadioCockpitPage.NEBULA_VIKING,
                RadioCockpitPage.NEBULA_PULSE,
                RadioCockpitPage.NEBULA_SKULL_BASS,
                RadioCockpitPage.RETRO_LCD,
                RadioCockpitPage.ANALOG_RMS,
                RadioCockpitPage.CRT_SCOPE -> {
                    val visualizerSkin = when (selectedPage) {
                        RadioCockpitPage.NEON_BARS -> RadioVisualizerSkin.NEON_BARS
                        RadioCockpitPage.NEBULA_MUSIC -> RadioVisualizerSkin.NEBULA_MUSIC
                        RadioCockpitPage.DJANE -> RadioVisualizerSkin.DJANE
                        RadioCockpitPage.NEBULA_VIKING -> RadioVisualizerSkin.NEBULA_VIKING
                        RadioCockpitPage.NEBULA_SKULL_BASS -> RadioVisualizerSkin.SKULL_BASS
                        RadioCockpitPage.RETRO_LCD -> RadioVisualizerSkin.RETRO_LCD
                        RadioCockpitPage.ANALOG_RMS -> RadioVisualizerSkin.ANALOG_RMS
                        RadioCockpitPage.CRT_SCOPE -> RadioVisualizerSkin.CRT_SCOPE
                        else -> RadioVisualizerSkin.NEBULA_PULSE
                    }
                    Box(
                        Modifier.fillMaxWidth()
                            .weight(if (artworkFullscreen) 1f else 0.70f)
                            .clipToBounds()
                    ) {
                        NebulaRadioVisualization(
                            channelName = stationName.ifBlank { stringResource(R.string.radio_title) },
                            spectrum = spectrum,
                            skin = visualizerSkin,
                            landscape = true,
                            resizeMode = if (selectedPage == RadioCockpitPage.NEBULA_VIKING) androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                            modifier = Modifier.fillMaxSize(),
                            retroFrame = retroFrame
                        )
                    }
                }
                RadioCockpitPage.TIMER -> {
                    Box(
                        Modifier.fillMaxWidth().weight(0.70f)
                            .border(1.dp, RadioBlue.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                            .background(Color(0xB5080B12), RoundedCornerShape(18.dp))
                    ) {
                        NebulaSleepTimerPanel(Modifier.fillMaxWidth(), onClose = { selectedPage = RadioCockpitPage.DAB_SPACE })
                    }
                }
                RadioCockpitPage.ALARM -> {
                    Box(Modifier.fillMaxWidth().weight(0.70f)
                        .background(Color(0xFF020711))) {
                        NebulaAlarmSettingsPanel(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (selectedPage !in setOf(RadioCockpitPage.NEBULA_VIKING, RadioCockpitPage.TIMER, RadioCockpitPage.ALARM)) {
                Row(
                    Modifier.fillMaxWidth().weight(0.09f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    IconButton(onClick = onPlayPause, modifier = Modifier.size(38.dp)) {
                        Text(if (playing) "Ⅱ" else "▶", color = RadioBlue, fontSize = 25.sp)
                    }
                    IconButton(onClick = onStop, modifier = Modifier.size(38.dp)) {
                        Text("■", color = RadioBlueSoft, fontSize = 19.sp)
                    }
                    Box {
                        OutlinedButton(
                            onClick = { showSkinMenu = true },
                            modifier = Modifier.height(36.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, RadioBlue),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RadioBlueSoft)
                        ) { Text(stringResource(R.string.radio_skins).uppercase() + "  ▾", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        DropdownMenu(
                            expanded = showSkinMenu,
                            onDismissRequest = { showSkinMenu = false },
                            modifier = Modifier.background(Color(0xFF07111E))
                        ) {
                            listOf(
                                RadioCockpitPage.DAB_SPACE,
                                RadioCockpitPage.NEON_BARS,
                                RadioCockpitPage.NEBULA_MUSIC,
                                RadioCockpitPage.DJANE,
                                RadioCockpitPage.NEBULA_VIKING,
                                RadioCockpitPage.NEBULA_PULSE,
                                RadioCockpitPage.NEBULA_SKULL_BASS,
                                RadioCockpitPage.RETRO_LCD,
                                RadioCockpitPage.ANALOG_RMS,
                                RadioCockpitPage.CRT_SCOPE
                            ).filter { BuildConfig.PERSONAL_EDITION || it !in setOf(RadioCockpitPage.DJANE, RadioCockpitPage.NEBULA_VIKING) }
                                .forEach { page ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            (if (selectedPage == page) "✓  " else "") + page.label,
                                            color = if (selectedPage == page) Color.White else RadioBlueSoft,
                                            fontWeight = if (selectedPage == page) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    onClick = { selectedPage = page; showSkinMenu = false }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = { selectedPage = RadioCockpitPage.TIMER },
                        modifier = Modifier.height(36.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (selectedPage == RadioCockpitPage.TIMER) RadioBlue else Color(0xFF174968)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (selectedPage == RadioCockpitPage.TIMER) Color.White else RadioBlueSoft)
                    ) { Text(stringResource(R.string.action_timer), fontSize = 12.sp) }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = { selectedPage = RadioCockpitPage.ALARM },
                        modifier = Modifier.height(36.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (selectedPage == RadioCockpitPage.ALARM) RadioBlue else Color(0xFF174968)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (selectedPage == RadioCockpitPage.ALARM) Color.White else RadioBlueSoft)
                    ) { Text(stringResource(R.string.action_alarm), fontSize = 12.sp) }
                }
            } else {
                Spacer(Modifier.weight(0.09f))
            }
        }

        // Foreground scope overlay: peaks can cross the bottom control strip,
        // while the transparent canvas leaves every control visible and clickable.
        if (selectedPage == RadioCockpitPage.DAB_SPACE) {
            NebulaPulseSkin(
                spectrum = spectrum,
                landscape = true,
                modifier = Modifier.fillMaxSize(),
                showTitle = false,
                transparentBackground = true,
                baselineFraction = 0.76f,
                amplitudeFraction = 0.22f
            )
        }

        if (BuildConfig.PERSONAL_EDITION && selectedPage in setOf(RadioCockpitPage.NEBULA_VIKING, RadioCockpitPage.TIMER, RadioCockpitPage.ALARM)) {
        // Viking control panel: independent overlay; it never replaces or recreates the player.
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = panelOffset)
                .padding(start = 0.dp)
                .width(96.dp)
                .fillMaxHeight(0.78f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(78.dp)
                    .fillMaxHeight()
                    .border(1.dp, Color(0xFFC49A55), RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                    .background(Color(0xFF24170F), RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("ᚾ  VIKING  ᚾ", color = Color(0xFFE0BD78), fontSize = 9.sp, fontWeight = FontWeight.Black)
                @Composable
                fun VikingControl(glyph: String, caption: String, tint: Color = RadioBlueSoft, action: () -> Unit) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .border(1.dp, Color(0xFF9A7544), RoundedCornerShape(8.dp))
                            .background(Color(0xFF38271A), RoundedCornerShape(8.dp))
                            .clickable {
                                panelActivity++
                                action()
                            }
                            .padding(3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(glyph, color = tint, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text(caption, color = Color(0xFFE8D6B6), fontSize = 9.sp, maxLines = 1)
                    }
                }
                VikingControl(if (playing) "Ⅱ" else "▶", "PLAY", RadioBlue) { onPlayPause() }
                VikingControl("■", "STOP", RadioBlueSoft) { onStop() }
                Box {
                    VikingControl("✧", "SKINS", Color(0xFFE4C17C)) { showSkinMenu = true }
                    DropdownMenu(
                        expanded = showSkinMenu,
                        onDismissRequest = { showSkinMenu = false; panelActivity++ },
                        modifier = Modifier.background(Color(0xFF17120E))
                    ) {
                        listOf(
                            RadioCockpitPage.DAB_SPACE,
                            RadioCockpitPage.NEON_BARS,
                            RadioCockpitPage.NEBULA_MUSIC,
                            RadioCockpitPage.DJANE,
                            RadioCockpitPage.NEBULA_VIKING,
                            RadioCockpitPage.NEBULA_PULSE,
                            RadioCockpitPage.NEBULA_SKULL_BASS,
                            RadioCockpitPage.RETRO_LCD,
                            RadioCockpitPage.ANALOG_RMS,
                            RadioCockpitPage.CRT_SCOPE
                        ).filter { BuildConfig.PERSONAL_EDITION || it !in setOf(RadioCockpitPage.DJANE, RadioCockpitPage.NEBULA_VIKING) }
                            .forEach { page ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        (if (selectedPage == page) "✓  " else "") + page.label,
                                        color = if (selectedPage == page) Color.White else RadioBlueSoft
                                    )
                                },
                                onClick = {
                                    selectedPage = page
                                    showSkinMenu = false
                                    panelActivity++
                                }
                            )
                        }
                    }
                }
                VikingControl("◷", "TIMER", Color(0xFFE4C17C)) { selectedPage = RadioCockpitPage.TIMER }
                VikingControl("⏰", "WECKER", Color(0xFFE4C17C)) { selectedPage = RadioCockpitPage.ALARM }
            }
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(76.dp)
                    .border(1.dp, Color(0xFF087BFF), RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                    .background(Color(0xFF07182A), RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                    .clickable {
                        leftPanelOpen = !leftPanelOpen
                        panelActivity++
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (leftPanelOpen) "‹" else "ᚱ", color = RadioBlue, fontSize = 17.sp, fontWeight = FontWeight.Black)
            }
        }
        }
    }
}

@Composable
private fun RadioStationRow(
    station: RadioStation,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    favoriteEnabled: Boolean = true
) {
    Surface(
        color = RadioPanel, shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF123D59))
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(station.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 2)
                val details = listOf(station.country, station.language, station.tags.take(70),
                    if (station.bitrate > 0) "${station.bitrate} kbit/s" else "").filter { it.isNotBlank() }
                Text(details.joinToString(" · ").ifBlank { station.source }, color = RadioBlueSoft,
                    fontSize = 11.sp, maxLines = 2)
            }
            IconButton(onClick = onPlay) {
                Text("▶", color = RadioBlue, fontSize = 25.sp)
            }
            IconButton(onClick = onFavorite, enabled = favoriteEnabled) {
                Text(if (isFavorite) "♥" else "♡",
                    color = if (!favoriteEnabled) RadioMuted else if (isFavorite) Color(0xFFFF5C8A) else Color.White,
                    fontSize = 27.sp)
            }
        }
    }
}
