package de.firetvstick2k2.nebulastream

import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.media3.ui.PlayerView
import kotlin.math.max

/**
 * Adds pinch zoom and one-finger panning to Media3 video surfaces.
 * Single-finger taps are left to PlayerView so its controller remains usable.
 */
object NebulaPlayerZoom {
    fun install(playerView: PlayerView, maxScale: Float = 4f) {
        var scale = 1f
        var offsetX = 0f
        var offsetY = 0f
        var lastX = 0f
        var lastY = 0f
        var multiTouchSequence = false

        fun applyTransform() {
            playerView.videoSurfaceView?.apply {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                translationY = offsetY
            }
        }

        val scaleDetector = ScaleGestureDetector(
            playerView.context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val next = (scale * detector.scaleFactor).coerceIn(1f, maxScale)
                    scale = next
                    if (scale <= 1f) {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    } else {
                        val surface = playerView.videoSurfaceView
                        val width = surface?.width?.toFloat() ?: playerView.width.toFloat()
                        val height = surface?.height?.toFloat() ?: playerView.height.toFloat()
                        val limitX = max(0f, width * (scale - 1f) / 2f)
                        val limitY = max(0f, height * (scale - 1f) / 2f)
                        offsetX = offsetX.coerceIn(-limitX, limitX)
                        offsetY = offsetY.coerceIn(-limitY, limitY)
                    }
                    applyTransform()
                    return true
                }
            }
        )

        playerView.setOnTouchListener { view, event ->
            scaleDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                    multiTouchSequence = false
                    false
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    multiTouchSequence = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount > 1 || scaleDetector.isInProgress) {
                        multiTouchSequence = true
                        true
                    } else if (scale > 1f) {
                        val surface = playerView.videoSurfaceView
                        val width = surface?.width?.toFloat() ?: view.width.toFloat()
                        val height = surface?.height?.toFloat() ?: view.height.toFloat()
                        val limitX = max(0f, width * (scale - 1f) / 2f)
                        val limitY = max(0f, height * (scale - 1f) / 2f)
                        offsetX = (offsetX + event.x - lastX).coerceIn(-limitX, limitX)
                        offsetY = (offsetY + event.y - lastY).coerceIn(-limitY, limitY)
                        applyTransform()
                        lastX = event.x
                        lastY = event.y
                        true
                    } else {
                        lastX = event.x
                        lastY = event.y
                        false
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    multiTouchSequence = true
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val consumed = multiTouchSequence || scale > 1f
                    multiTouchSequence = false
                    consumed
                }
                else -> multiTouchSequence
            }
        }
    }
}
