package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.media.AudioManager
import android.provider.MediaStore
import android.content.ContentUris
import org.json.JSONArray
import coil.compose.AsyncImage
import androidx.media3.common.Player
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val PlayerBlue = Color(0xFF087BFF)
private val PlayerCyan = Color(0xFF65E6FF)
private val PlayerMuted = Color(0xFF929EAF)
private val PlayerPanel = Color(0xFF0A1428)
private enum class MusicArtworkMode(val label: String, val retro: RetroMode? = null) {
    COVER("COVER"), SKULL("NEBULA SKULL BASS"),
    RETRO_LCD("RETRO LCD", RetroMode.RETRO_LCD), ANALOG_RMS("ANALOG RMS", RetroMode.ANALOG_RMS), CRT_SCOPE("CRT SCOPE", RetroMode.CRT_SCOPE)
}
private data class PlayerPlaylistEntry(val name: String, val ids: List<Long>)

@Composable
fun NebulaMusicPlayerScreen(
    onOpenEqualizer: () -> Unit,
    onOpenLibrary: () -> Unit = {}
) {
    var showBoost by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showPlaylist by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var playerPlaylists by remember { mutableStateOf<List<PlayerPlaylistEntry>>(emptyList()) }
    val context = LocalContext.current
    val controlPreferences = remember(context) {
        context.getSharedPreferences("nebula_music_player_controls", android.content.Context.MODE_PRIVATE)
    }
    var artworkMode by remember {
        mutableStateOf(runCatching {
            MusicArtworkMode.valueOf(controlPreferences.getString("artwork_mode", null)
                ?: if(controlPreferences.getBoolean("skull_bass_enabled", false)) "SKULL" else "COVER")
        }.getOrDefault(MusicArtworkMode.COVER))
    }
    LaunchedEffect(artworkMode) {
        controlPreferences.edit().putString("artwork_mode", artworkMode.name)
            .putBoolean("skull_bass_enabled", artworkMode == MusicArtworkMode.SKULL).apply()
    }
    var retroToken by remember { mutableStateOf<Any?>(null) }
    var retroFrame by remember { mutableStateOf<RetroFrame?>(null) }
    var boost by remember { mutableIntStateOf(controlPreferences.getInt("boost_percent", 100).coerceIn(100, 200)) }
    val audioManager = remember(context) {
        context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
    }
    var systemVolume by remember { mutableFloatStateOf(0f) }
    val systemVolumeMax = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    fun openVolumePanel() {
        systemVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / systemVolumeMax
        boost = controlPreferences.getInt("boost_percent", 100).coerceIn(100, 200)
        showBoost = true
    }
    fun applyBoost(value: Int) {
        val level = value.coerceIn(100, 200)
        boost = level
        controlPreferences.edit().putInt("boost_percent", level).apply()
    }
    fun applySystemVolume(value: Float) {
        val percent = value.coerceIn(0f, 100f)
        systemVolume = percent
        val streamLevel = (percent / 100f * systemVolumeMax).toInt().coerceIn(0, systemVolumeMax)
        if (streamLevel != audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                streamLevel,
                AudioManager.FLAG_SHOW_UI
            )
        }
    }
    var sleepMinutes by remember { mutableIntStateOf(30) }
    var sleepActive by remember { mutableStateOf(controlPreferences.getLong("sleep_deadline_ms", 0L) > System.currentTimeMillis()) }
    val musicController = rememberNebulaMusicController()
    fun refreshPlayerPlaylists() {
        val raw = context.getSharedPreferences("nebula_music_library", 0)
            .getString("playlists", "[]") ?: "[]"
        playerPlaylists = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val ids = item.getJSONArray("ids")
                PlayerPlaylistEntry(item.getString("name"),
                    (0 until ids.length()).map { ids.getLong(it) })
            }
        }.getOrDefault(emptyList())
    }
    LaunchedEffect(Unit) { refreshPlayerPlaylists() }

    DisposableEffect(controlPreferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                "boost_percent" -> boost = prefs.getInt("boost_percent", 100)
                "sleep_deadline_ms" -> sleepActive = prefs.getLong("sleep_deadline_ms", 0L) > System.currentTimeMillis()
            }
        }
        controlPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { controlPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val noTitleText = stringResource(R.string.mp3_no_title)
    val chooseMusicText = stringResource(R.string.mp3_choose_music)
    var currentTitle by remember { mutableStateOf(noTitleText) }
    var currentArtist by remember { mutableStateOf(chooseMusicText) }
    var currentArtworkUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var currentMediaId by remember { mutableStateOf<String?>(null) }
    val favoritesPreferences = remember(context) {
        context.getSharedPreferences("nebula_music_favorites", android.content.Context.MODE_PRIVATE)
    }
    var favoriteIds by remember { mutableStateOf(favoritesPreferences.getStringSet("ids", emptySet())?.toSet() ?: emptySet()) }
    val isFavorite = currentMediaId != null && currentMediaId in favoriteIds
    DisposableEffect(favoritesPreferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "ids") favoriteIds = prefs.getStringSet("ids", emptySet())?.toSet() ?: emptySet()
        }
        favoritesPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { favoritesPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    val retroMode = artworkMode.retro
    val retroForeground = rememberRetroForeground()
    DisposableEffect(retroMode != null, isPlaying, retroForeground) {
        val token = if (retroMode != null && isPlaying && retroForeground) MusicRetroCapture.start() else null
        retroToken = token; retroFrame = null
        onDispose { if (token != null) MusicRetroCapture.stop(token) }
    }
    LaunchedEffect(retroToken, retroMode) {
        val token = retroToken ?: return@LaunchedEffect
        val mode = retroMode ?: return@LaunchedEffect
        val fft = if (mode == RetroMode.RETRO_LCD) RetroSpectrumMath() else null
        var last: RetroPcmBlock? = null
        retroFrame = null
        while (true) {
            val block = MusicRetroCapture.latest(token)
            if (block == null) { retroFrame = null; last = null }
            else if (block !== last) {
                val frame = withContext(Dispatchers.Default) {
                    RetroFrame(bands = fft?.bands(block.samples, block.sampleRate) ?: FloatArray(24),
                        waveform = RetroWaveMath.foldSamples(block.samples, block.sampleRate),
                        firstRms = block.firstRms, secondRms = block.secondRms,
                        channels = block.channels, hasSpectrum = fft != null)
                }
                if (retroToken === token) retroFrame = frame
                last = block
            }
            delay(80)
        }
    }
    var duration by remember { mutableLongStateOf(0L) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var modeFeedback by remember { mutableStateOf<String?>(null) }
    val shuffleOnText = stringResource(R.string.player_shuffle_on)
    val shuffleOffText = stringResource(R.string.player_shuffle_off)
    val pauseText = stringResource(R.string.player_pause)
    val playText = stringResource(R.string.player_play)
    val repeatAllText = stringResource(R.string.player_repeat_all)
    val repeatOneText = stringResource(R.string.player_repeat_one)
    val repeatOffText = stringResource(R.string.player_repeat_off)
    val removeFavoriteText = stringResource(R.string.player_remove_favorite)
    val addFavoriteText = stringResource(R.string.player_add_favorite)
    LaunchedEffect(modeFeedback) {
        if (modeFeedback != null) {
            delay(1800)
            modeFeedback = null
        }
    }
    var currentQueueIndex by remember { mutableIntStateOf(-1) }
    fun syncPlayerState(controller: Player) {
        currentTitle = controller.currentMediaItem?.mediaMetadata?.title?.toString() ?: noTitleText
        currentArtist = controller.currentMediaItem?.mediaMetadata?.artist?.toString() ?: chooseMusicText
        currentArtworkUri = controller.currentMediaItem?.mediaMetadata?.artworkUri
        currentMediaId = controller.currentMediaItem?.mediaId
        currentQueueIndex = controller.currentMediaItemIndex
        isPlaying = controller.isPlaying
        duration = controller.duration.takeIf { it > 0 } ?: 0L
        shuffleEnabled = controller.shuffleModeEnabled
        repeatMode = controller.repeatMode
    }
    DisposableEffect(musicController) {
        val controller = musicController
        if (controller == null) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = syncPlayerState(controller)
            override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) = syncPlayerState(controller)
            override fun onEvents(player: Player, events: Player.Events) = syncPlayerState(controller)
            override fun onIsPlayingChanged(playing: Boolean) = syncPlayerState(controller)
            override fun onPlaybackStateChanged(playbackState: Int) = syncPlayerState(controller)
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = syncPlayerState(controller)
            override fun onRepeatModeChanged(repeatModeValue: Int) = syncPlayerState(controller)
        }
        controller.addListener(listener)
        syncPlayerState(controller)
        onDispose { controller.removeListener(listener) }
    }
    // Only the seek position needs a lightweight ticker; all other state is event-driven.
    LaunchedEffect(musicController) {
        while (true) {
            musicController?.let { position = it.currentPosition.coerceAtLeast(0L) }
            delay(250)
        }
    }
    fun timeLabel(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(total / 60, total % 60)
    }

    PublishNebulaHeaderActions(
        owner = "MP3",
        actions = listOf(
            NebulaHeaderAction("mp3-cover-toggle") {
                var expanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { expanded = true }) {
                        Icon(Icons.Default.Image, contentDescription = stringResource(R.string.radio_skins), tint = PlayerCyan)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        MusicArtworkMode.entries.forEach { mode ->
                            DropdownMenuItem(text = {
                                Text((if(artworkMode == mode) "✓  " else "") +
                                    if(mode == MusicArtworkMode.COVER) stringResource(R.string.retro_cover) else mode.label)
                            }, onClick = { artworkMode = mode; expanded = false })
                        }
                    }
                }
            },
            NebulaHeaderAction("mp3-library") {
                IconButton(onClick = onOpenLibrary) {
                    Icon(Icons.Default.FolderOpen, contentDescription = stringResource(R.string.player_open_library),
                        tint = PlayerCyan)
                }
            }
        )
    )

    Column(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF02050B), Color(0xFF08142B), Color(0xFF080F20)))
        ).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF102B52), Color(0xFF050A16))))
                .border(1.dp, PlayerBlue.copy(alpha = .55f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (artworkMode == MusicArtworkMode.SKULL) {
                NebulaSkullBassSkin(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)))
            } else if (retroMode != null) {
                NebulaRetroVisualizer(retroMode, if(isPlaying && retroForeground) retroFrame else null, Modifier.fillMaxSize())
            } else if (currentArtworkUri != null) {
                AsyncImage(
                    model = currentArtworkUri,
                    contentDescription = stringResource(R.string.widget_mp3_album_cover),
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Album, contentDescription = null,
                        tint = PlayerBlue.copy(alpha = .8f), modifier = Modifier.size(88.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("NEBULA AUDIO", color = PlayerCyan, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(40.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF102B68), Color(0xFF063E79), Color(0xFF102B68))))
                .border(2.dp, PlayerCyan, RoundedCornerShape(40.dp))
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                musicController?.let {
                    it.shuffleModeEnabled = !it.shuffleModeEnabled
                    modeFeedback = if (it.shuffleModeEnabled) shuffleOnText else shuffleOffText
                }
            }) { Icon(Icons.Default.Shuffle, contentDescription = stringResource(R.string.player_shuffle), tint = if (shuffleEnabled) PlayerCyan else PlayerMuted) }
            IconButton(onClick = { musicController?.seekToPreviousMediaItem() }) { Icon(Icons.Default.SkipPrevious, null, tint = PlayerCyan, modifier = Modifier.size(29.dp)) }
            Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFFE6007E))
                .border(2.dp, Color.White, CircleShape).clickable {
                    musicController?.let { if (it.isPlaying) it.pause() else it.play() }
                }, contentAlignment = Alignment.Center) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) pauseText else playText,
                    tint = Color.White, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = { musicController?.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, null, tint = PlayerCyan, modifier = Modifier.size(29.dp)) }
            IconButton(onClick = {
                musicController?.let {
                    it.repeatMode = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    modeFeedback = when (it.repeatMode) {
                        Player.REPEAT_MODE_ALL -> repeatAllText
                        Player.REPEAT_MODE_ONE -> repeatOneText
                        else -> repeatOffText
                    }
                }
            }) { Icon(Icons.Default.Repeat, contentDescription = stringResource(R.string.player_repeat), tint = if (repeatMode == Player.REPEAT_MODE_OFF) PlayerMuted else PlayerCyan) }
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                currentMediaId?.let { mediaId ->
                    val updated = if (mediaId in favoriteIds) favoriteIds - mediaId else favoriteIds + mediaId
                    favoriteIds = updated
                    favoritesPreferences.edit().putStringSet("ids", updated).apply()
                }
            }, enabled = currentMediaId != null) {
                Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) removeFavoriteText else addFavoriteText,
                    tint = if (isFavorite) Color(0xFFFF5C91) else Color.White,
                    modifier = Modifier.size(27.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(currentTitle, modifier = Modifier.fillMaxWidth().basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 1000,
                    repeatDelayMillis = 1400
                ), color = Color.White, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                    softWrap = false, overflow = TextOverflow.Clip)
                Text(currentArtist, modifier = Modifier.fillMaxWidth().basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 1200,
                    repeatDelayMillis = 1400
                ), color = PlayerMuted, fontSize = 13.sp, textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
            }
            IconButton(onClick = { refreshPlayerPlaylists(); showPlaylistPicker = true }) {
                Icon(Icons.Default.PlaylistPlay, contentDescription = stringResource(R.string.player_choose_playlist),
                    tint = PlayerCyan, modifier = Modifier.size(27.dp))
            }
        }

        Spacer(Modifier.height(18.dp))
        Slider(value = if (duration > 0) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f,
            onValueChange = { position = it.toLong() },
            onValueChangeFinished = { musicController?.seekTo(position) },
            valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()),
            enabled = duration > 0,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White,
                inactiveTrackColor = PlayerMuted.copy(alpha = .35f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(timeLabel(position), color = PlayerMuted, fontSize = 12.sp)
            Text(if (duration > 0) timeLabel(duration) else "--:--", color = PlayerMuted, fontSize = 12.sp)
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            ToolIcon(Icons.Default.Equalizer, stringResource(R.string.mp3_tool_eq), onOpenEqualizer)
            ToolIcon(Icons.Default.VolumeUp, stringResource(R.string.mp3_tool_volume), { openVolumePanel() })
            ToolIcon(Icons.Default.Timer, stringResource(R.string.mp3_tool_sleep), { showSleep = true })
            ToolIcon(Icons.Default.QueueMusic, stringResource(R.string.mp3_tool_tracks), { showPlaylist = true })
        }
        Spacer(Modifier.height(10.dp))
    }

    modeFeedback?.let { message ->
        Box(Modifier.fillMaxSize().padding(bottom = 76.dp), contentAlignment = Alignment.BottomCenter) {
            Surface(
                color = PlayerPanel,
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, PlayerCyan.copy(alpha = 0.75f)),
                shadowElevation = 8.dp
            ) {
                Text(message, color = Color.White, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp))
            }
        }
    }

    if (showBoost) {
        AlertDialog(
            onDismissRequest = { showBoost = false },
            containerColor = PlayerPanel,
            title = { Text(stringResource(R.string.player_volume), color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.player_android_volume), color = PlayerCyan, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("${systemVolume.toInt()} %", color = Color.White, fontSize = 24.sp,
                        fontWeight = FontWeight.Bold)
                    Slider(
                        value = systemVolume,
                        onValueChange = { applySystemVolume(it) },
                        valueRange = 0f..100f,
                        steps = (systemVolumeMax - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(thumbColor = PlayerCyan, activeTrackColor = PlayerCyan)
                    )
                    Text(stringResource(R.string.player_android_volume_help),
                        color = PlayerMuted, fontSize = 11.sp)
                    HorizontalDivider(color = Color.White.copy(alpha = .12f))
                    Text(stringResource(R.string.player_volume_booster), color = PlayerCyan, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("${boost} %", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = boost.toFloat(),
                        onValueChange = { applyBoost(it.toInt()) },
                        valueRange = 100f..200f,
                        steps = 99,
                        colors = SliderDefaults.colors(thumbColor = PlayerBlue, activeTrackColor = PlayerBlue)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(100, 110, 125, 150, 175, 200).forEach { value ->
                            TextButton(onClick = { applyBoost(value) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Text("$value", color = if (boost == value) PlayerCyan else PlayerMuted, fontSize = 10.sp)
                            }
                        }
                    }
                    Text(stringResource(R.string.player_volume_boost_help),
                        color = PlayerMuted, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showBoost = false }) { Text(stringResource(R.string.player_done), color = PlayerCyan) } }
        )
    }

    if (showPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            containerColor = PlayerPanel,
            title = { Text(stringResource(R.string.player_choose_playlist), color = Color.White) },
            text = {
                if (playerPlaylists.isEmpty()) {
                    Text(stringResource(R.string.player_no_playlists), color = PlayerMuted)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        itemsIndexed(playerPlaylists) { _, playlist ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    val permission = if (android.os.Build.VERSION.SDK_INT >= 33)
                                        android.Manifest.permission.READ_MEDIA_AUDIO
                                    else android.Manifest.permission.READ_EXTERNAL_STORAGE
                                    val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
                                        context, permission
                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (hasPermission && playlist.ids.isNotEmpty()) {
                                        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                                        val placeholders = playlist.ids.joinToString(",") { "?" }
                                        val resultById = mutableMapOf<Long, androidx.media3.common.MediaItem>()
                                        context.contentResolver.query(
                                            collection,
                                            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                                                MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                                                MediaStore.Audio.Media.ALBUM_ID),
                                            "${MediaStore.Audio.Media._ID} IN ($placeholders)",
                                            playlist.ids.map { it.toString() }.toTypedArray(),
                                            null
                                        )?.use { cursor ->
                                            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                                            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                                            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                                            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                                            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                                            while (cursor.moveToNext()) {
                                                val id = cursor.getLong(idCol)
                                                val albumId = cursor.getLong(albumIdCol)
                                                resultById[id] = androidx.media3.common.MediaItem.Builder()
                                                    .setMediaId(id.toString())
                                                    .setUri(ContentUris.withAppendedId(collection, id))
                                                    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                                                        .setTitle(cursor.getString(titleCol) ?: context.getString(R.string.mp3_unknown_title))
                                                        .setArtist(cursor.getString(artistCol) ?: "")
                                                        .setAlbumTitle(cursor.getString(albumCol) ?: "")
                                                        .setArtworkUri(android.net.Uri.parse(
                                                            "content://media/external/audio/albumart/$albumId"
                                                        )).build()).build()
                                            }
                                        }
                                        val queue = playlist.ids.mapNotNull { resultById[it] }
                                        if (queue.isNotEmpty()) {
                                            musicController?.let { controller ->
                                                controller.setMediaItems(queue, 0, 0L)
                                                controller.prepare()
                                                controller.play()
                                            }
                                        }
                                    }
                                    showPlaylistPicker = false
                                }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PlaylistPlay, null, tint = PlayerCyan)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(playlist.name, color = Color.White, maxLines = 1)
                                    Text(stringResource(R.string.music_track_count, playlist.ids.size), color = PlayerMuted, fontSize = 11.sp)
                                }
                                Icon(Icons.Default.PlayArrow, null, tint = PlayerCyan)
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = .07f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) {
                    Text(stringResource(R.string.mp3_close), color = PlayerCyan)
                }
            }
        )
    }

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false }, containerColor = PlayerPanel,
            title = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.player_sleep_timer), color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showSleep = false }) {
                        Text("X", color = PlayerCyan, fontWeight = FontWeight.Bold)
                    }
                }
            },
            text = {
                Column {
                    Text(stringResource(R.string.mp3_minutes, sleepMinutes), color = PlayerCyan, fontSize = 24.sp)
                    Slider(value = sleepMinutes.toFloat(), onValueChange = { sleepMinutes = it.toInt() },
                        valueRange = 5f..180f, steps = 34)
                    Text(stringResource(if (sleepActive) R.string.mp3_sleep_active else R.string.mp3_sleep_finished), color = PlayerMuted, fontSize = 11.sp)
                }
            },
            confirmButton = {
                Row {
                    if (sleepActive) TextButton(onClick = {
                        controlPreferences.edit().remove("sleep_deadline_ms").apply()
                    }) { Text(stringResource(R.string.mp3_timer_off), color = Color(0xFFFF8A8A)) }
                    TextButton(onClick = {
                        val deadline = System.currentTimeMillis() + sleepMinutes * 60_000L
                        controlPreferences.edit().putLong("sleep_deadline_ms", deadline).apply()
                        showSleep = false
                    }) { Text(stringResource(R.string.player_start), color = PlayerCyan) }
                    TextButton(onClick = { showSleep = false }) { Text(stringResource(R.string.mp3_close), color = PlayerMuted) }
                }
            }
        )
    }

    if (showPlaylist) {
        AlertDialog(
            onDismissRequest = { showPlaylist = false }, containerColor = PlayerPanel,
            title = { Text(stringResource(R.string.player_current_queue), color = Color.White) },
            text = {
                val controller = musicController
                val count = controller?.mediaItemCount ?: 0
                if (controller == null || count == 0) {
                    Text(stringResource(R.string.player_no_queue), color = PlayerMuted)
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        itemsIndexed((0 until count).toList()) { index, _ ->
                            val item = controller.getMediaItemAt(index)
                            val active = index == currentQueueIndex
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { controller.seekToDefaultPosition(index); controller.play() }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (active) Icons.Default.GraphicEq else Icons.Default.MusicNote, null,
                                    tint = if (active) PlayerCyan else PlayerMuted)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(item.mediaMetadata.title?.toString() ?: stringResource(R.string.mp3_unknown_title),
                                        color = if (active) PlayerCyan else Color.White, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                                    Text(item.mediaMetadata.artist?.toString().orEmpty(), color = PlayerMuted,
                                        fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (active) Text(stringResource(R.string.player_now), color = PlayerCyan, fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = .07f))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlaylist = false }) { Text(stringResource(R.string.mp3_close), color = PlayerCyan) } }
        )
    }
}

@Composable
private fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Icon(icon, contentDescription = label, tint = PlayerMuted, modifier = Modifier.size(27.dp))
        Text(label, color = PlayerMuted, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}
