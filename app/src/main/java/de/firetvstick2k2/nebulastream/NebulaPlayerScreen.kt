package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.view.ViewGroup
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.TrackSelectionDialogBuilder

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
    var landscapeMode by remember { mutableStateOf(!embedded) }

    DisposableEffect(activity, embedded) {
        val previousOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (!embedded) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        onDispose {
            if (!embedded) activity?.requestedOrientation = previousOrientation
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
    var playbackError by remember(channel.streamUrl) { mutableStateOf<String?>(null) }
    var isBuffering by remember(channel.streamUrl) { mutableStateOf(true) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var menu by remember { mutableStateOf<String?>(null) }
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
            override fun onPlayerError(error: PlaybackException) {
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
                isBuffering = false
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                isPlaying = player.isPlaying
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    LaunchedEffect(channel.streamUrl) {
        playbackError = null
        isBuffering = true
        player.setMediaItem(MediaItem.fromUri(channel.streamUrl))
        player.prepare()
        player.play()
        controlsVisible = true
    }

    BoxWithConstraints((if (embedded) Modifier.fillMaxWidth().aspectRatio(16f / 9f) else Modifier.fillMaxSize()).background(Color.Black)) {
        val landscape = maxWidth > maxHeight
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
        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = PlayerBlue)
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
                        Text(channel.group, color = Color.LightGray, style = MaterialTheme.typography.labelSmall,
                            maxLines = 1)
                    }
                    TextButton(
                        onClick = { TrackSelectionDialogBuilder(context, "Tonspur", player, C.TRACK_TYPE_AUDIO).build().show() },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) { Text("TS", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                    TextButton(
                        onClick = { TrackSelectionDialogBuilder(context, "Untertitel", player, C.TRACK_TYPE_TEXT).build().show() },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) { Text("UT", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                    if (embedded) {
                        TextButton(onClick = onFullscreen,
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text("⛶ Vollbild", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
                    } else {
                        TextButton(
                            onClick = {
                                landscapeMode = !landscapeMode
                                activity?.requestedOrientation = if (landscapeMode) {
                                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                                immersive = true
                            },
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text(if (landscapeMode) "Fenster" else "⛶", color = PlayerBlue, style = MaterialTheme.typography.labelMedium) }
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
                    TextButton(
                        onClick = {
                            resizeMode = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                            else -> "Fit"
                        }, color = PlayerBlue, style = MaterialTheme.typography.labelMedium)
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
