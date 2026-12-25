package de.firetvstick2k2.nebulastream

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/** Independent LibVLC session; holds the Android content descriptor open. */
class NebulaLibVlcSession(
    context: Context,
    private val videoLayout: VLCVideoLayout,
    mediaUri: Uri,
    initialPositionMs: Long = 0L,
    onPlaying: () -> Unit = {},
    onError: (String) -> Unit = {},
    options: List<String> = emptyList(),
    onEnded: (Long) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val diagnosticLog = NebulaVlcDiagnosticLog(appContext, mediaUri)
    private val libVlc = LibVLC(appContext, ArrayList(options + listOf("--verbose=2")))
    private val mediaPlayer = MediaPlayer(libVlc)
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var released = false

    init {
        diagnosticLog.write("SESSION_CREATE", "uri=$mediaUri; scheme=${mediaUri.scheme}; authority=${mediaUri.authority}; positionMs=$initialPositionMs")
        diagnosticLog.write("DEVICE", "manufacturer=${android.os.Build.MANUFACTURER}; model=${android.os.Build.MODEL}; android=${android.os.Build.VERSION.RELEASE}; sdk=${android.os.Build.VERSION.SDK_INT}")
        try {
            val mime = appContext.contentResolver.getType(mediaUri)
            diagnosticLog.write("CONTENT_TYPE", "mime=$mime")
            val metadata = appContext.contentResolver.query(
                mediaUri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    "name=${if (nameIndex >= 0) cursor.getString(nameIndex) else "?"}; size=${if (sizeIndex >= 0) cursor.getLong(sizeIndex) else -1L}"
                } else "query returned no row"
            } ?: "query returned null cursor"
            diagnosticLog.write("CONTENT_METADATA", metadata)

            fileDescriptor = appContext.contentResolver.openFileDescriptor(mediaUri, "r")
                ?: throw IllegalStateException("ContentResolver.openFileDescriptor returned null")
            diagnosticLog.write("FD_OPEN", "fd=${fileDescriptor!!.fd}; statSize=${fileDescriptor!!.statSize}")
            val descriptor = fileDescriptor!!.fileDescriptor

            mediaPlayer.setEventListener { event ->
                val eventName = when (event.type) {
                    MediaPlayer.Event.Opening -> "Opening"
                    MediaPlayer.Event.Buffering -> "Buffering"
                    MediaPlayer.Event.Playing -> "Playing"
                    MediaPlayer.Event.Paused -> "Paused"
                    MediaPlayer.Event.Stopped -> "Stopped"
                    MediaPlayer.Event.EndReached -> "EndReached"
                    MediaPlayer.Event.EncounteredError -> "EncounteredError"
                    MediaPlayer.Event.TimeChanged -> "TimeChanged"
                    MediaPlayer.Event.PositionChanged -> "PositionChanged"
                    MediaPlayer.Event.Vout -> "Vout"
                    else -> "Unknown"
                }
                diagnosticLog.write("VLC_EVENT", "$eventName; type=${event.type}; time=${mediaPlayer.time}; length=${mediaPlayer.length}; vout=${if (event.type == MediaPlayer.Event.Vout) event.voutCount else "n/a"}")
                when (event.type) {
                    MediaPlayer.Event.Playing -> Handler(Looper.getMainLooper()).post { onPlaying() }
                    MediaPlayer.Event.EndReached -> {
                        val duration = mediaPlayer.length.coerceAtLeast(0L)
                        Handler(Looper.getMainLooper()).post { if (!released) onEnded(duration) }
                    }
                    MediaPlayer.Event.EncounteredError -> Handler(Looper.getMainLooper()).post {
                        onError("LibVLC Event.EncounteredError (eventType=${event.type}); Log=${diagnosticLog.displayName}")
                    }
                }
            }

            mediaPlayer.attachViews(videoLayout, null, false, false)
            diagnosticLog.write("VIEWS_ATTACHED", "VLCVideoLayout attached")
            val media = Media(libVlc, descriptor)
            try {
                media.addOption(":verbose=2")
                mediaPlayer.media = media
                diagnosticLog.write("MEDIA_ASSIGNED", "Media created from Android ParcelFileDescriptor")
            } finally {
                media.release()
            }
            if (initialPositionMs > 0L) {
                mediaPlayer.time = initialPositionMs
                diagnosticLog.write("SEEK_INITIAL", "positionMs=$initialPositionMs")
            }
            diagnosticLog.write("PLAY_REQUEST", "Calling MediaPlayer.play()")
            mediaPlayer.play()
        } catch (failure: Throwable) {
            diagnosticLog.write("INIT_EXCEPTION", "${failure.javaClass.name}: ${failure.message}\n${failure.stackTraceToString()}")
            throw failure
        }
    }

    fun play() {
        if (!released) {
            diagnosticLog.write("PLAY", "play requested")
            mediaPlayer.play()
        }
    }

    fun pause() {
        if (!released) {
            diagnosticLog.write("PAUSE", "pause requested")
            mediaPlayer.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        if (!released && mediaPlayer.isSeekable) {
            diagnosticLog.write("SEEK", "positionMs=$positionMs")
            mediaPlayer.time = positionMs.coerceAtLeast(0L)
        }
    }

    fun currentPositionMs(): Long = if (released) 0L else mediaPlayer.time.coerceAtLeast(0L)
    fun durationMs(): Long = if (released) 0L else mediaPlayer.length.coerceAtLeast(0L)
    fun isPlaying(): Boolean = !released && mediaPlayer.isPlaying

    fun release() {
        if (released) return
        diagnosticLog.write("SESSION_RELEASE", "time=${mediaPlayer.time}; length=${mediaPlayer.length}; playing=${mediaPlayer.isPlaying}")
        released = true
        runCatching { mediaPlayer.stop() }.onFailure { diagnosticLog.write("STOP_EXCEPTION", it.toString()) }
        runCatching { mediaPlayer.detachViews() }.onFailure { diagnosticLog.write("DETACH_EXCEPTION", it.toString()) }
        runCatching { mediaPlayer.release() }.onFailure { diagnosticLog.write("PLAYER_RELEASE_EXCEPTION", it.toString()) }
        runCatching { libVlc.release() }.onFailure { diagnosticLog.write("LIBVLC_RELEASE_EXCEPTION", it.toString()) }
        runCatching { fileDescriptor?.close() }.onFailure { diagnosticLog.write("FD_CLOSE_EXCEPTION", it.toString()) }
        fileDescriptor = null
        diagnosticLog.close()
    }
}
