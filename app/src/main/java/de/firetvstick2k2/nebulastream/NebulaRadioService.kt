package de.firetvstick2k2.nebulastream

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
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
        NebulaWidgetLog.write(this, "RADIO_SERVICE", "onCreate")
        val exoPlayer = ExoPlayer.Builder(this).build().apply {
            playWhenReady = false
        }
        player = exoPlayer
        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                getSharedPreferences("nebula_radio_runtime", MODE_PRIVATE).edit()
                    .putInt("audio_session_id", audioSessionId).apply()
                NebulaWidgetLog.write(this@NebulaRadioService, "RADIO_SERVICE",
                    "audioSessionIdChanged=$audioSessionId")
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                NebulaWidgetLog.write(this@NebulaRadioService, "RADIO_SERVICE",
                    "isPlayingChanged=$isPlaying; state=${exoPlayer.playbackState}; title=${exoPlayer.mediaMetadata.title}")
                NebulaRadioWidgetProvider.refreshAll(
                    this@NebulaRadioService,
                    exoPlayer.mediaMetadata.title?.toString(),
                    exoPlayer.mediaMetadata.artist?.toString(),
                    isPlaying,
                    exoPlayer.mediaMetadata.artworkUri?.toString()
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                NebulaWidgetLog.write(this@NebulaRadioService, "RADIO_SERVICE",
                    "playbackStateChanged=$playbackState; playWhenReady=${exoPlayer.playWhenReady}; isPlaying=${exoPlayer.isPlaying}")
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                NebulaWidgetLog.write(this@NebulaRadioService, "RADIO_SERVICE",
                    "metadataChanged title=${mediaMetadata.title}; artist=${mediaMetadata.artist}")
                NebulaRadioWidgetProvider.refreshAll(
                    this@NebulaRadioService,
                    mediaMetadata.title?.toString(),
                    mediaMetadata.artist?.toString(),
                    exoPlayer.isPlaying,
                    mediaMetadata.artworkUri?.toString()
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                NebulaWidgetLog.write(this@NebulaRadioService, "RADIO_SERVICE",
                    "PLAYER ERROR code=${error.errorCode}; name=${error.errorCodeName}; message=${error.message}\n${android.util.Log.getStackTraceString(error)}")
            }
        })
        getSharedPreferences("nebula_radio_runtime", MODE_PRIVATE).edit()
            .putInt("audio_session_id", exoPlayer.audioSessionId).apply()
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setId("nebula_internet_radio_session")
            .build()
        NebulaWidgetLog.write(this, "RADIO_SERVICE", "MediaSession created; audioSessionId=${exoPlayer.audioSessionId}")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        NebulaWidgetLog.write(this, "RADIO_SERVICE",
            "onGetSession package=${controllerInfo.packageName}; sessionAvailable=${mediaSession != null}")
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NebulaWidgetLog.write(this, "RADIO_SERVICE",
            "onStartCommand action=${intent?.action}; startId=$startId")
        val result = super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_PLAY_STATION) {
            val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()
            val stationName = intent.getStringExtra(EXTRA_STATION_NAME).orEmpty()
            NebulaWidgetLog.write(this, "RADIO_SERVICE",
                "play station requested name=$stationName; validUrl=${streamUrl.startsWith("http://") || streamUrl.startsWith("https://")}; url=$streamUrl")
            if (streamUrl.startsWith("http://") || streamUrl.startsWith("https://")) {
                val metadata = MediaMetadata.Builder()
                    .setTitle(stationName.ifBlank { "NEBULA RADIO" })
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
                } ?: NebulaWidgetLog.write(this, "RADIO_SERVICE", "play request ignored: player is null")
            } else {
                NebulaWidgetLog.write(this, "RADIO_SERVICE", "play request rejected: invalid stream URL")
            }
        }
        return result
    }

    override fun onDestroy() {
        NebulaWidgetLog.write(this, "RADIO_SERVICE", "onDestroy; releasing MediaSession and ExoPlayer")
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
            NebulaWidgetLog.write(context, "RADIO_SERVICE",
                "startForegroundService requested name=$name; url=$url")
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
