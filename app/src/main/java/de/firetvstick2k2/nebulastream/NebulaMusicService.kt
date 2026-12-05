package de.firetvstick2k2.nebulastream

import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import android.media.audiofx.LoudnessEnhancer
import kotlin.math.log10

/**
 * Owns NEBULA's local music playback independently from the UI.
 *
 * MediaSessionService keeps playback alive when the activity is backgrounded
 * and exposes standard Android media controls to the system and Bluetooth devices.
 */
class NebulaMusicService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var boostPercent: Int = 100

    override fun onCreate() {
        super.onCreate()

        val exoPlayer = ExoPlayer.Builder(this).build()
        player = exoPlayer
        mediaSession = MediaSession.Builder(this, exoPlayer).build()
    }

    /**
     * Sets the effective music level. Values above 100% use Android's
     * session-scoped LoudnessEnhancer; 100% and below use player volume.
     * MAX is capped at +12 dB to avoid an unbounded gain request.
     */
    fun setVolumeBoost(percent: Int) {
        val level = percent.coerceIn(0, 200)
        boostPercent = level
        val exoPlayer = player ?: return
        exoPlayer.volume = level.coerceAtMost(100) / 100f

        val sessionId = exoPlayer.audioSessionId
        if (sessionId == 0) return

        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = if (level > 100) {
                LoudnessEnhancer(sessionId).apply {
                    val linearGain = level / 100.0
                    val gainMb = (2000.0 * log10(linearGain)).toInt().coerceIn(0, 1200)
                    setTargetGain(gainMb)
                    enabled = true
                }
            } else {
                null
            }
        }
    }

    fun currentVolumeBoost(): Int = boostPercent

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        loudnessEnhancer?.release()
        loudnessEnhancer = null
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
