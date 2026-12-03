package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.view.ViewGroup
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder
import kotlinx.coroutines.delay

private val PlayerBlue = Color(0xFF00A8FF)
private val PlayerPanel = Color(0xE6080B12)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun NebulaPlayerScreen(
    channel: TvChannel,
    playlistChannels: List<TvChannel>,
    onChannelSelected: (TvChannel) -> Unit,
    onClose: () -> Unit,
    embedded: Boolean = false,
    onFullscreen: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val hostView = LocalView.current
    var immersive by remember { mutableStateOf(!embedded) }
    var landscapeMode by remember { mutableStateOf(false) }

    // Do not force landscape on entry: audio-only streams follow the device
    // orientation so portrait keeps the regular player layout and landscape
    // can use the full-screen visualizer.
    DisposableEffect(activity, embedded) {
        val previousOrientation = activity?.requestedOrientation
        onDispose {
            if (!embedded && previousOrientation != null) {
                activity?.requestedOrientation = previousOrientation
            }
        }
    }
    val dialogWindow = (hostView.parent as? DialogWindowProvider)?.window
    DisposableEffect(dialogWindow, embedded) {
        if (!embedded) dialogWindow?.let { window ->
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        onDispose {
            if (!embedded) dialogWindow?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                WindowCompat.setDecorFitsSystemWindows(window, true)
            }
        }
    }
    LaunchedEffect(dialogWindow, immersive, embedded) {
        if (!embedded) dialogWindow?.let { window ->
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (immersive) controller.hide(WindowInsetsCompat.Type.systemBars())
            else controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    val streamSources = remember(channel) {
        channel.sources.ifEmpty { listOf(TvStreamSource(channel.streamUrl, "Standard")) }
    }
    var activeSourceIndex by remember(channel.name, channel.streamUrl) { mutableIntStateOf(0) }
    val activeSource = streamSources.getOrNull(activeSourceIndex) ?: streamSources.first()
    var sourceMenuExpanded by remember { mutableStateOf(false) }
    var playbackError by remember(channel.streamUrl) { mutableStateOf<String?>(null) }
    // Buffering is intentionally shown as a black video surface without a spinner.
    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var hasAudioTrack by remember(channel.streamUrl) { mutableStateOf(false) }
    var hasVideoTrack by remember(channel.streamUrl) { mutableStateOf(false) }
    val showRadioVisualization = hasAudioTrack && !hasVideoTrack
    var muted by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var frameRatio by remember { mutableFloatStateOf(16f / 9f) }
    var formatMenuExpanded by remember { mutableStateOf(false) }
    var audioSelectionAvailable by remember(channel.streamUrl) { mutableStateOf(false) }
    var subtitlesAvailable by remember(channel.streamUrl) { mutableStateOf(false) }
    var spectrumBars by remember { mutableStateOf(FloatArray(24)) }
    var visualizerSkin by remember { mutableStateOf(RadioVisualizerSkin.NEON_BARS) }
    var hasRecordAudioPermission by remember {
        mutableStateOf(
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasRecordAudioPermission = granted }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }
    val currentIndex = playlistChannels.indexOfFirst { it.streamUrl == channel.streamUrl }
    val hasPrevious = playlistChannels.size > 1 && currentIndex >= 0
    val hasNext = hasPrevious

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                hasAudioTrack = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                hasVideoTrack = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }
                audioSelectionAvailable = tracks.groups.any { group ->
                    group.type == C.TRACK_TYPE_AUDIO && group.isSupported && group.length > 1
                }
                subtitlesAvailable = tracks.groups.any { group ->
                    group.type == C.TRACK_TYPE_TEXT && group.isSupported && group.length > 0
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (activeSourceIndex < streamSources.lastIndex &&
                    error.errorCode != PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED &&
                    error.errorCode != PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                ) {
                    activeSourceIndex += 1
                    return
                }
                playbackError = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                        "Keine Verbindung zum Sender. Bitte Internetverbindung prüfen."
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
                        "Der Stream hat ein ungültiges oder nicht unterstütztes Format."
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                        "Das Videoformat wird von diesem Gerät nicht unterstützt."
                    else -> "Der Sender konnte nicht abgespielt werden. Bitte später erneut versuchen."
                }
             }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isPlaying = player.isPlaying
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

     LaunchedEffect(showRadioVisualization, hasRecordAudioPermission) {
        if (showRadioVisualization && !hasRecordAudioPermission) {
            recordAudioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    // Android Visualizer analyses the active player audio session (not the microphone).
    // Capture is active only for audio-only playback and is released on source/screen changes.
    DisposableEffect(player, showRadioVisualization, hasRecordAudioPermission, isPlaying) {
        var visualizer: Visualizer? = null
        if (showRadioVisualization && hasRecordAudioPermission && isPlaying) {
            runCatching {
                val effect = Visualizer(player.audioSessionId)
                val captureSize = Visualizer.getCaptureSizeRange()[1]
                effect.captureSize = captureSize
                effect.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED)
                effect.setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?, fft: ByteArray, samplingRate: Int
                        ) {
                            val next = FloatArray(24)
                            val nyquistBin = (fft.size / 2).coerceAtLeast(2)
                            for (bar in next.indices) {
                                val low = (2.0 * Math.pow(nyquistBin / 2.0, bar / 24.0))
                                    .toInt().coerceIn(1, nyquistBin - 1)
                                val high = (2.0 * Math.pow(nyquistBin / 2.0, (bar + 1) / 24.0))
                                    .toInt().coerceIn(low + 1, nyquistBin)
                                var magnitude = 0.0
                                for (bin in low until high) {
                                    val real = fft[2 * bin].toInt()
                                    val imaginary = fft[2 * bin + 1].toInt()
                                    val value = kotlin.math.sqrt(
                                        (real * real + imaginary * imaginary).toDouble()
                                    )
                                    if (value > magnitude) magnitude = value
                                }
                                next[bar] = (kotlin.math.ln(1.0 + magnitude) / kotlin.math.ln(29.0) * 255.0)
                                    .toFloat().coerceIn(0f, 255f)
                            }
                            spectrumBars = next
                        }
                    },
                    (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(8_000),
                    false,
                    true
                )
                effect.enabled = true
                visualizer = effect
            }
        }
        onDispose {
            runCatching { visualizer?.enabled = false }
            runCatching { visualizer?.release() }
        }
    }

    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            delay(3_000)
            controlsVisible = false
        }
    }

    LaunchedEffect(activeSource.url) {
        playbackError = null
        // Reset detection for every source change, including switching back to a
        // previously visited channel/source.
        hasAudioTrack = false
        hasVideoTrack = false
        audioSelectionAvailable = false
        subtitlesAvailable = false
        player.setMediaItem(MediaItem.fromUri(activeSource.url))
        player.prepare()
        player.play()
        controlsVisible = true

        // Track discovery can arrive late for some IPTV streams. Retry only while
        // the stream is still unclassified; do not poll continuously.
        for (retryDelay in listOf(2_000L, 3_000L)) {
            if (hasAudioTrack || hasVideoTrack) break
            delay(retryDelay)
            val groups = player.currentTracks.groups
            val audioFound = groups.any {
                it.type == C.TRACK_TYPE_AUDIO && it.isSupported
            }
            val videoFound = groups.any {
                it.type == C.TRACK_TYPE_VIDEO && it.isSupported
            }
            if (audioFound || videoFound) {
                hasAudioTrack = audioFound
                hasVideoTrack = videoFound
                audioSelectionAvailable = groups.any {
                    it.type == C.TRACK_TYPE_AUDIO && it.isSupported && it.length > 1
                }
                subtitlesAvailable = groups.any {
                    it.type == C.TRACK_TYPE_TEXT && it.isSupported && it.length > 0
                }
                break
            }
        }
    }

    BoxWithConstraints((if (embedded) Modifier.fillMaxWidth().aspectRatio(frameRatio) else Modifier.fillMaxSize()).background(Color.Black)) {
        val landscape = maxWidth > maxHeight
        LaunchedEffect(landscape, showRadioVisualization) {
            if (showRadioVisualization) {
                // In landscape, let the equalizer occupy the whole screen.
                // Portrait restores the familiar player controls.
                controlsVisible = !landscape
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize().clickable { controlsVisible = !controlsVisible },
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = false
                    resizeMode = resizeMode
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = {
                it.player = player
                it.resizeMode = resizeMode
            }
        )
        if (showRadioVisualization) {
            NebulaRadioVisualization(
                channelName = channel.name,
                spectrum = spectrumBars,
                skin = visualizerSkin,
                landscape = landscape,
                onSkinSelected = { visualizerSkin = it },
                modifier = Modifier.fillMaxSize()
            )
        }
         if (controlsVisible) {
            Column(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    .background(PlayerPanel)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Compact header: channel, mode, display, stop and track selectors.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Text(channel.name, color = PlayerBlue, style = MaterialTheme.typography.titleSmall,
                            maxLines = 1)
                        Text(
                            if (streamSources.size > 1) "${channel.group} · ${activeSource.provider}" else channel.group,
                            color = Color.LightGray,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    if (streamSources.size > 1) {
                        Box {
                            TextButton(
                                onClick = { sourceMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) { Text("Quelle ${activeSourceIndex + 1}/${streamSources.size}", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                            DropdownMenu(expanded = sourceMenuExpanded, onDismissRequest = { sourceMenuExpanded = false }) {
                                streamSources.forEachIndexed { index, source ->
                                    DropdownMenuItem(
                                        text = { Text("${source.provider} · Stream ${index + 1}") },
                                        onClick = {
                                            activeSourceIndex = index
                                            sourceMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    TextButton(
                        enabled = audioSelectionAvailable,
                        onClick = {
                            if (audioSelectionAvailable) {
                                runCatching {
                                    TrackSelectionDialogBuilder(context, "Tonspur", player, C.TRACK_TYPE_AUDIO).build().show()
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("TS", color = if (audioSelectionAvailable) PlayerBlue else Color.Gray,
                            style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        enabled = subtitlesAvailable,
                        onClick = {
                            if (subtitlesAvailable) {
                                runCatching {
                                    TrackSelectionDialogBuilder(context, "Untertitel", player, C.TRACK_TYPE_TEXT).build().show()
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("UT", color = if (subtitlesAvailable) PlayerBlue else Color.Gray,
                            style = MaterialTheme.typography.labelMedium)
                    }
                    if (embedded) {
                        TextButton(onClick = onFullscreen,
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text("⛶ Vollbild", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                    } else {
                        TextButton(
                            onClick = {
                                landscapeMode = !landscape
                                activity?.requestedOrientation = if (!landscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                                immersive = true
                            },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text(if (landscape) "Fenster" else "⛶", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                    }
                    TextButton(onClick = onClose,
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) { Text("Stop", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                }

                // Transport controls stay centered and use arrows instead of long labels.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = hasPrevious,
                        onClick = {
                            if (hasPrevious) onChannelSelected(playlistChannels[(currentIndex - 1 + playlistChannels.size) % playlistChannels.size])
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("◀", color = if (hasPrevious) Color.White else Color.Gray) }
                    Button(
                        onClick = { if (isPlaying) player.pause() else player.play() },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PlayerBlue, contentColor = Color.Black)
                    ) { Text(if (isPlaying) "Ⅱ" else "▶", style = MaterialTheme.typography.labelLarge) }
                    TextButton(
                        enabled = hasNext,
                        onClick = {
                            if (hasNext) onChannelSelected(playlistChannels[(currentIndex + 1) % playlistChannels.size])
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("▶", color = if (hasNext) Color.White else Color.Gray) }
                }

                // Volume, mute and aspect ratio share one slim row.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            muted = !muted
                            player.volume = if (muted) 0f else volume
                        },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) { Text(if (muted) "Stumm" else "Ton", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                    Slider(
                        value = volume,
                        onValueChange = {
                            volume = it
                            muted = false
                            player.volume = it
                        },
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Box {
                        TextButton(
                            onClick = { formatMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(
                                when {
                                    frameRatio == 4f / 3f -> "4:3"
                                    frameRatio == 16f / 9f -> if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FILL) "Fill" else if (resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) "Zoom" else "16:9"
                                    else -> "Auto"
                                },
                                color = PlayerBlue,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        DropdownMenu(expanded = formatMenuExpanded, onDismissRequest = { formatMenuExpanded = false }) {
                            DropdownMenuItem(text = { Text("Original / Auto") }, onClick = {
                                frameRatio = 16f / 9f
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                formatMenuExpanded = false
                            })
                            DropdownMenuItem(text = { Text("4:3") }, onClick = {
                                frameRatio = 4f / 3f
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                formatMenuExpanded = false
                            })
                            DropdownMenuItem(text = { Text("16:9") }, onClick = {
                                frameRatio = 16f / 9f
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                formatMenuExpanded = false
                            })
                            DropdownMenuItem(text = { Text("Fit") }, onClick = {
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                formatMenuExpanded = false
                            })
                            DropdownMenuItem(text = { Text("Fill") }, onClick = {
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                                formatMenuExpanded = false
                            })
                        }
                    }
                }
            }
        }
    }


    playbackError?.let { error ->
        AlertDialog(
            onDismissRequest = { playbackError = null },
            title = { Text("Wiedergabeproblem", color = PlayerBlue) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = {
                    playbackError = null
                    player.prepare()
                    player.play()
                }) { Text("Erneut versuchen") }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Zur Senderliste") } }
        )
    }
}


@Composable
private fun NebulaRadioVisualization(
    channelName: String,
    spectrum: FloatArray,
    modifier: Modifier = Modifier
) {
    var skinMenuExpanded by remember { mutableStateOf(false) }
    val levels = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }
    val peaks = remember { mutableStateListOf<Float>().apply { repeat(24) { add(0f) } } }
    LaunchedEffect(spectrum) {
        for (index in 0 until 24) {
            val target = spectrum.getOrElse(index) { 0f }
            val current = levels[index]
            val coefficient = if (target > current) 0.72f else 0.24f
            val next = current + (target - current) * coefficient
            levels[index] = next
            if (next > peaks[index]) peaks[index] = next
            else peaks[index] = (peaks[index] - 5.5f).coerceAtLeast(0f)
        }
    }
    val transition = rememberInfiniteTransition(label = "nebula-radio")
    val outerPulse by transition.animateFloat(
        initialValue = 0.94f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1900), repeatMode = RepeatMode.Reverse),
        label = "outer-pulse"
    )
    val middlePulse by transition.animateFloat(
        initialValue = 1.04f, targetValue = 0.94f,
        animationSpec = infiniteRepeatable(tween(1500), repeatMode = RepeatMode.Reverse),
        label = "middle-pulse"
    )
    val innerPulse by transition.animateFloat(
        initialValue = 0.97f, targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(1100), repeatMode = RepeatMode.Reverse),
        label = "inner-pulse"
    )
    BoxWithConstraints(
        modifier = modifier.background(
            androidx.compose.ui.graphics.Brush.radialGradient(
                colors = listOf(Color(0xFF071D35), Color(0xFF020711), Color.Black)
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        val availableHeight = maxHeight
        val diameter = minOf(maxWidth, availableHeight) * 0.72f
        val ringSize = diameter * 0.92f
        // Keep the visualizer artwork clear in the center; sender text is anchored
        // in a compact footer instead of crossing the rings and music symbol.
        Box(
            Modifier.size(ringSize).graphicsLayer { scaleX = outerPulse; scaleY = outerPulse }
                .border(1.dp, PlayerBlue.copy(alpha = 0.28f), CircleShape)
        )
        Box(
            Modifier.size(ringSize * 0.78f).graphicsLayer { scaleX = middlePulse; scaleY = middlePulse }
                .border(2.dp, PlayerBlue.copy(alpha = 0.46f), CircleShape)
        )
        Box(
            Modifier.size(ringSize * 0.58f).graphicsLayer { scaleX = innerPulse; scaleY = innerPulse }
                .border(2.dp, PlayerBlue.copy(alpha = 0.70f), CircleShape)
                .background(Color(0xFF06172A).copy(alpha = 0.68f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("♫", color = PlayerBlue, style = MaterialTheme.typography.displayLarge)
        }

        Column(
            modifier = Modifier.align(Alignment.TopCenter)
                .padding(top = availableHeight * 0.12f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "NEBULA MUSIC",
                color = PlayerBlue,
                style = MaterialTheme.typography.titleLarge,
                letterSpacing = 4.sp
            )
            Canvas(
                Modifier.fillMaxWidth(0.90f).height(availableHeight * 0.24f)
            ) {
                val barCount = 24
                val barWidth = size.width / (barCount * 1.65f)
                val gap = barWidth * 0.65f
                val blockHeight = (size.height / 15f).coerceAtLeast(3.dp.toPx())
                val blockGap = 2.dp.toPx()
                val step = blockHeight + blockGap
                val maxBlocks = (size.height / step).toInt().coerceAtLeast(1)
                for (index in 0 until barCount) {
                    val x = index * (barWidth + gap)
                    val blockCount = ((levels[index] / 255f) * maxBlocks).toInt()
                    for (block in 0 until blockCount) {
                        val y = size.height - (block + 1) * step
                        drawRect(
                            color = PlayerBlue,
                            topLeft = androidx.compose.ui.geometry.Offset(x, y),
                            size = androidx.compose.ui.geometry.Size(barWidth, blockHeight)
                        )
                    }
                    val peakY = size.height - (peaks[index] / 255f) * maxBlocks * step
                    if (peaks[index] > 8f) {
                        drawRect(
                            color = if (peaks[index] > 150f) Color(0xFFFF3B30) else Color(0xFFFFA52E),
                            topLeft = androidx.compose.ui.geometry.Offset(x, peakY.coerceIn(0f, size.height - 3.dp.toPx())),
                            size = androidx.compose.ui.geometry.Size(barWidth, 3.dp.toPx())
                        )
                    }
                }
            }
            Box {
                TextButton(onClick = { skinMenuExpanded = true }) {
                    Text("SKIN · NEON BARS ▾", color = PlayerBlue, style = MaterialTheme.typography.labelSmall)
                }
                DropdownMenu(expanded = skinMenuExpanded, onDismissRequest = { skinMenuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("NEON BARS · Aktiv") },
                        onClick = { skinMenuExpanded = false }
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth(0.88f)
                .padding(bottom = maxHeight * 0.10f),
            color = Color(0xB0080B12),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, PlayerBlue.copy(alpha = 0.35f))
        ) {
            Text(
                channelName,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}
