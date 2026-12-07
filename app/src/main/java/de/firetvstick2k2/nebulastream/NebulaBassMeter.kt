package de.firetvstick2k2.nebulastream

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt

/**
 * Lightweight, lock-free bass envelope shared by the local music processor,
 * Internet-radio Visualizer capture and Compose skins.
 *
 * Values are normalized to 0..1. Audio callbacks only publish a number;
 * the UI samples it on its own frame cadence.
 */
object NebulaBassMeter {
    private val level = AtomicInteger(0)

    fun publishPcmRms(rms: Float) {
        val normalized = (sqrt(rms.coerceAtLeast(0f)) * 2.35f).coerceIn(0f, 1f)
        publish(normalized)
    }

    fun publishSpectrum(spectrum: FloatArray) {
        if (spectrum.isEmpty()) {
            publish(0f)
            return
        }
        val bassBins = spectrum.take(6)
        val normalized = (bassBins.average().toFloat() / 255f).coerceIn(0f, 1f)
        publish(normalized)
    }

    fun current(): Float = level.get() / 1000f

    fun reset() {
        level.set(0)
    }

    private fun publish(target: Float) {
        val next = (target * 1000f).toInt().coerceIn(0, 1000)
        val previous = level.get()
        // Fast attack, smooth release: the visual pulse follows transients without jitter.
        val smoothed = if (next >= previous) {
            (previous + (next - previous) * 0.82f).toInt()
        } else {
            (previous + (next - previous) * 0.28f).toInt()
        }
        level.set(smoothed.coerceIn(0, 1000))
    }
}
