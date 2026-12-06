package de.firetvstick2k2.nebulastream

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Owns Internet Radio playback independently from the Compose screen.
 * The MediaSession is the single playback authority for UI, notification and widgets.
 */
@UnstableApi
class NebulaRadioService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val exoPlayer = ExoPlayer.Builder(this).build().apply {
            playWhenReady = false
        }
        player = exoPlayer
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                NebulaRadioWidgetProvider.refreshAll(
                    this@NebulaRadioService,
                    exoPlayer.mediaMetadata.title?.toString(),
                    exoPlayer.mediaMetadata.artist?.toString(),
                    isPlaying
                )
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                NebulaRadioWidgetProvider.refreshAll(
                    this@NebulaRadioService,
                    mediaMetadata.title?.toString(),
                    mediaMetadata.artist?.toString(),
                    exoPlayer.isPlaying
                )
            }
        })
        getSharedPreferences("nebula_radio_runtime", MODE_PRIVATE).edit()
            .putInt("audio_session_id", exoPlayer.audioSessionId).apply()
        mediaSession = MediaSession.Builder(this, exoPlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_PLAY_STATION) {
            val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
            if (streamUrl.startsWith("http://") || streamUrl.startsWith("https://")) {
                val metadata = MediaMetadata.Builder()
                    .setTitle(intent.getStringExtra(EXTRA_STATION_NAME).orEmpty().ifBlank { "NEBULA RADIO" })
                    .setArtist(intent.getStringExtra(EXTRA_SUBTITLE).orEmpty())
                    .setArtworkUri(intent.getStringExtra(EXTRA_FAVICON)?.takeIf { it.isNotBlank() }?.let(Uri::parse))
                    .build()
                player?.apply {
                    setMediaItem(
                        MediaItem.Builder()
                            .setUri(streamUrl)
                            .setMediaMetadata(metadata)
                            .build()
                    )
                    prepare()
                    play()
                }
            }
        }
        return result
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY_STATION = "de.firetvstick2k2.nebulastream.radio.PLAY_STATION"
        const val EXTRA_STREAM_URL = "radio_stream_url"
        const val EXTRA_STATION_NAME = "radio_station_name"
        const val EXTRA_SUBTITLE = "radio_station_subtitle"
        const val EXTRA_FAVICON = "radio_station_favicon"

        fun play(context: Context, url: String, name: String, subtitle: String = "", favicon: String = "") {
            val intent = Intent(context, NebulaRadioService::class.java)
                .setAction(ACTION_PLAY_STATION)
                .putExtra(EXTRA_STREAM_URL, url)
                .putExtra(EXTRA_STATION_NAME, name)
                .putExtra(EXTRA_SUBTITLE, subtitle)
                .putExtra(EXTRA_FAVICON, favicon)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun sessionComponent(context: Context) = ComponentName(context, NebulaRadioService::class.java)
    }
}
