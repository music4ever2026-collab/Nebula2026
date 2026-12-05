package de.firetvstick2k2.nebulastream

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlin.math.log10

/**
 * Owns NEBULA's local music playback independently from the UI.
 * MediaSessionService exposes Android, lock-screen and Bluetooth controls.
 */
@UnstableApi
class NebulaMusicService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var boostPercent: Int = 100
    private lateinit var controlPreferences: SharedPreferences
    private val timerHandler = Handler(Looper.getMainLooper())
    private var sleepTimerRunnable: Runnable? = null
    private lateinit var eqProcessor: NebulaParametricEqProcessor
    private lateinit var eqPreferences: SharedPreferences

    private val eqPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> loadEqSettings() }

    private val controlPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                "boost_percent" -> setVolumeBoost(prefs.getInt("boost_percent", 100))
                "sleep_deadline_ms" -> scheduleSleepTimer(prefs.getLong("sleep_deadline_ms", 0L))
            }
        }

    override fun onCreate() {
        super.onCreate()

        eqPreferences = getSharedPreferences("nebula_music_eq", MODE_PRIVATE)
        eqProcessor = NebulaParametricEqProcessor()
        loadEqSettings()
        eqPreferences.registerOnSharedPreferenceChangeListener(eqPreferenceListener)

        controlPreferences = getSharedPreferences("nebula_music_player_controls", MODE_PRIVATE)
        boostPercent = controlPreferences.getInt("boost_percent", 100).coerceIn(0, 200)
        controlPreferences.registerOnSharedPreferenceChangeListener(controlPreferenceListener)

        // Keep float output disabled: Media3's PCM processor chain needs integer PCM.
        // This custom sink intentionally processes decoded PCM instead of passthrough.
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(eqProcessor))
                    .build()
            }
        }

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory).build()
        player = exoPlayer
        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                setVolumeBoost(boostPercent)
            }
        })
        mediaSession = MediaSession.Builder(this, exoPlayer).build()
        setVolumeBoost(boostPercent)
        scheduleSleepTimer(controlPreferences.getLong("sleep_deadline_ms", 0L))
    }

    private fun loadEqSettings() {
        if (!::eqProcessor.isInitialized || !::eqPreferences.isInitialized) return
        val defaults = NebulaParametricEqProcessor.DEFAULT_BANDS
        val bands = defaults.mapIndexed { index, default ->
            NebulaParametricEqProcessor.Band(
                frequencyHz = eqPreferences.getFloat("f$index", default.frequencyHz),
                gainDb = eqPreferences.getFloat("g$index", 0f),
                q = eqPreferences.getFloat("q$index", 1f),
                enabled = eqPreferences.getBoolean("e$index", true)
            )
        }
        eqProcessor.updateSettings(
            NebulaParametricEqProcessor.Settings(
                enabled = eqPreferences.getBoolean("enabled", true),
                bands = bands
            )
        )
    }

    /**
     * Values above 100% use Android's session-scoped LoudnessEnhancer.
     * The requested gain is capped at +12 dB; device behavior may vary.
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
            } else null
        }
    }

    fun currentVolumeBoost(): Int = boostPercent

    private fun scheduleSleepTimer(deadlineMs: Long) {
        sleepTimerRunnable?.let(timerHandler::removeCallbacks)
        sleepTimerRunnable = null
        if (deadlineMs <= 0L) return

        val remainingMs = deadlineMs - System.currentTimeMillis()
        if (remainingMs <= 0L) {
            player?.pause()
            controlPreferences.edit().remove("sleep_deadline_ms").apply()
            return
        }

        val task = Runnable {
            player?.pause()
            controlPreferences.edit().remove("sleep_deadline_ms").apply()
            sleepTimerRunnable = null
        }
        sleepTimerRunnable = task
        timerHandler.postDelayed(task, remainingMs)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        if (::eqPreferences.isInitialized) {
            eqPreferences.unregisterOnSharedPreferenceChangeListener(eqPreferenceListener)
        }
        if (::controlPreferences.isInitialized) {
            controlPreferences.unregisterOnSharedPreferenceChangeListener(controlPreferenceListener)
        }
        sleepTimerRunnable?.let(timerHandler::removeCallbacks)
        sleepTimerRunnable = null
        loudnessEnhancer?.release()
        loudnessEnhancer = null
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
