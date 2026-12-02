package de.firetvstick2k2.nebulastream

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

@Composable
fun NebulaPlayerScreen(channel: TvChannel, onClose: () -> Unit) {
    val context = LocalContext.current
    var playbackError by remember(channel.streamUrl) { mutableStateOf<String?>(null) }
    var isBuffering by remember(channel.streamUrl) { mutableStateOf(true) }
    val player = remember(channel.streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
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
                }
            })
            setMediaItem(MediaItem.fromUri(channel.streamUrl))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize().padding(12.dp)
    ) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(channel.name, color = Color(0xFF00A8FF), style = MaterialTheme.typography.titleLarge)
                    Text(channel.group, color = Color(0xFF9AA9B8), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onClose) { Text("Zurück zur Senderliste") }
                }
                Box(modifier = Modifier.weight(2.4f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        factory = { viewContext ->
                            PlayerView(viewContext).apply {
                                this.player = player
                                useController = true
                                controllerAutoShow = true
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        update = { it.player = player }
                    )
                    if (isBuffering && playbackError == null) {
                        CircularProgressIndicator(color = Color(0xFF00A8FF))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(channel.name, color = Color(0xFF00A8FF), style = MaterialTheme.typography.titleLarge)
                Text(channel.group, color = Color(0xFF9AA9B8), style = MaterialTheme.typography.bodyMedium)
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        factory = { viewContext ->
                            PlayerView(viewContext).apply {
                                this.player = player
                                useController = true
                                controllerAutoShow = true
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        update = { it.player = player }
                    )
                    if (isBuffering && playbackError == null) {
                        CircularProgressIndicator(color = Color(0xFF00A8FF))
                    }
                }
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text("Zurück zur Senderliste")
                }
            }
        }
    }

    playbackError?.let { error ->
        AlertDialog(
            onDismissRequest = { playbackError = null },
            title = { Text("Wiedergabeproblem", color = Color(0xFF00A8FF)) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = {
                    playbackError = null
                    player.prepare()
                    player.play()
                }) { Text("Erneut versuchen") }
            },
            dismissButton = {
                TextButton(onClick = onClose) { Text("Zur Senderliste") }
            }
        )
    }
}
