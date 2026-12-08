package de.firetvstick2k2.nebulastream

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Owns NEBULA's local music playback independently from the UI.
 * MediaSessionService exposes Android, lock-screen and Bluetooth controls.
 */
@UnstableApi
class NebulaMusicService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var boostPercent: Int = 100
    private lateinit var controlPreferences: SharedPreferences
    private val timerHandler = Handler(Looper.getMainLooper())
    private var sleepTimerRunnable: Runnable? = null
    private val widgetUpdateRunnable = object : Runnable {
        override fun run() {
            player?.let { activePlayer ->
                NebulaMp3WidgetProvider.refreshAll(this@NebulaMusicService, activePlayer)
                if (activePlayer.isPlaying) timerHandler.postDelayed(this, 1000L)
            }
        }
    }
    private val widgetPlayerListener = object : Player.Listener {
        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            player?.let { NebulaMp3WidgetProvider.refreshAll(this@NebulaMusicService, it) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) NebulaBassMeter.reset()
            NebulaWidgetLog.write(this@NebulaMusicService, "MP3_PLAYER",
                "isPlayingChanged=$isPlaying; playbackState=${player?.playbackState}; currentIndex=${player?.currentMediaItemIndex}; positionMs=${player?.currentPosition}")
            timerHandler.removeCallbacks(widgetUpdateRunnable)
            player?.let { NebulaMp3WidgetProvider.refreshAll(this@NebulaMusicService, it) }
            if (isPlaying) timerHandler.post(widgetUpdateRunnable)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            NebulaWidgetLog.write(this@NebulaMusicService, "MP3_PLAYER",
                "playbackStateChanged=$playbackState; isPlaying=${player?.isPlaying}; currentIndex=${player?.currentMediaItemIndex}")
            player?.let { NebulaMp3WidgetProvider.refreshAll(this@NebulaMusicService, it) }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            NebulaWidgetLog.write(this@NebulaMusicService, "MP3_PLAYER",
                "PLAYER ERROR code=${error.errorCode}; name=${error.errorCodeName}; message=${error.message}\n${android.util.Log.getStackTraceString(error)}")
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            player?.let { NebulaMp3WidgetProvider.refreshAll(this@NebulaMusicService, it) }
        }
    }
    private lateinit var eqProcessor: NebulaParametricEqProcessor
    private lateinit var eqPreferences: SharedPreferences
    private lateinit var bassPreferences: SharedPreferences
    private val bassPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> loadEqSettings() }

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
        bassPreferences = getSharedPreferences("nebula_music_bass", MODE_PRIVATE)
        eqProcessor = NebulaParametricEqProcessor()
        loadEqSettings()
        eqPreferences.registerOnSharedPreferenceChangeListener(eqPreferenceListener)
        bassPreferences.registerOnSharedPreferenceChangeListener(bassPreferenceListener)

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
        NebulaWidgetLog.write(this, "MP3_PLAYER", "NebulaMusicService created; session/player initializing")
        exoPlayer.addListener(widgetPlayerListener)
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setId("nebula_music_player_session")
            .build()
        NebulaWidgetLog.write(this, "MP3_PLAYER", "MediaSession ready; audioSessionId=${exoPlayer.audioSessionId}")
        NebulaMp3WidgetProvider.refreshAll(this, exoPlayer)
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
                bands = bands,
                bassEnabled = bassPreferences.getBoolean("enabled", true),
                bassBands = listOf(
                    NebulaParametricEqProcessor.Band(32f, bassPreferences.getFloat("sub_gain", 0f), 0.85f),
                    NebulaParametricEqProcessor.Band(72f, bassPreferences.getFloat("body_gain", 0f), 0.95f),
                    NebulaParametricEqProcessor.Band(115f, bassPreferences.getFloat("punch_gain", 0f), 1.10f)
                ),
                preampMode = eqPreferences.getString("preamp_mode", "auto") ?: "auto",
                manualPreampDb = eqPreferences.getFloat("manual_preamp_db", 0f),
                limiterMode = eqPreferences.getString("limiter_mode", "auto") ?: "auto"
            )
        )
    }

    /**
     * Master gain is applied to decoded PCM inside NEBULA's audio processor.
     * Above 100% the PCM16 signal is intentionally allowed to clip, as requested.
     */
    fun setVolumeBoost(percent: Int) {
        val level = percent.coerceIn(100, 200)
        boostPercent = level
        eqProcessor.updateOutputGain(level)
        // Keep ExoPlayer at unity so its own volume does not cancel in-pipeline gain.
        player?.volume = 1f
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
        NebulaWidgetLog.write(this, "MP3_PLAYER", "NebulaMusicService onDestroy")
        if (::eqPreferences.isInitialized) {
            eqPreferences.unregisterOnSharedPreferenceChangeListener(eqPreferenceListener)
        }
        if (::bassPreferences.isInitialized) {
            bassPreferences.unregisterOnSharedPreferenceChangeListener(bassPreferenceListener)
        }
        if (::controlPreferences.isInitialized) {
            controlPreferences.unregisterOnSharedPreferenceChangeListener(controlPreferenceListener)
        }
        sleepTimerRunnable?.let(timerHandler::removeCallbacks)
        sleepTimerRunnable = null
        timerHandler.removeCallbacks(widgetUpdateRunnable)
        player?.removeListener(widgetPlayerListener)
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
