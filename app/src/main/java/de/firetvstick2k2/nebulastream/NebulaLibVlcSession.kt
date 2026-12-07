package de.firetvstick2k2.nebulastream

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Small independent LibVLC playback session.
 *
 * The existing Media3 player remains the default. This controller is intended
 * for an explicit fallback path after the LibVLC engine has been validated.
 * The caller owns the VLCVideoLayout and must call release() when finished.
 */
class NebulaLibVlcSession(
    context: Context,
    private val videoLayout: VLCVideoLayout,
    mediaUri: Uri,
    initialPositionMs: Long = 0L,
    onPlaying: () -> Unit = {},
    onError: (String) -> Unit = {},
    options: List<String> = emptyList()
) {
    private val libVlc = LibVLC(context.applicationContext, ArrayList(options))
    private val mediaPlayer = MediaPlayer(libVlc)
    private var released = false

    init {
        // The layout must already be attached to the window before attachViews().
        mediaPlayer.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> Handler(Looper.getMainLooper()).post { onPlaying() }
                MediaPlayer.Event.EncounteredError -> Handler(Looper.getMainLooper()).post {
                    onError("LibVLC Event.EncounteredError (eventType=${event.type})")
                }
            }
        }
        mediaPlayer.attachViews(videoLayout, null, false, false)
        val media = Media(libVlc, mediaUri)
        try {
            mediaPlayer.media = media
        } finally {
            media.release()
        }
        if (initialPositionMs > 0L) mediaPlayer.time = initialPositionMs
        mediaPlayer.play()
    }

    fun play() {
        if (!released) mediaPlayer.play()
    }

    fun pause() {
        if (!released) mediaPlayer.pause()
    }

    fun seekTo(positionMs: Long) {
        if (!released && mediaPlayer.isSeekable) {
            mediaPlayer.time = positionMs.coerceAtLeast(0L)
        }
    }

    fun currentPositionMs(): Long =
        if (released) 0L else mediaPlayer.time.coerceAtLeast(0L)

    fun durationMs(): Long =
        if (released) 0L else mediaPlayer.length.coerceAtLeast(0L)

    fun isPlaying(): Boolean = !released && mediaPlayer.isPlaying

    fun release() {
        if (released) return
        released = true
        mediaPlayer.stop()
        mediaPlayer.detachViews()
        mediaPlayer.release()
        libVlc.release()
    }
}
