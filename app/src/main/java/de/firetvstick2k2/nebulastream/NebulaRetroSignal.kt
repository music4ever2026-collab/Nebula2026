package de.firetvstick2k2.nebulastream

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.*

enum class RetroMode(val label: String) {
    RETRO_LCD("RETRO LCD"), ANALOG_RMS("ANALOG RMS"), CRT_SCOPE("CRT SCOPE")
}

data class RetroFrame(
    val bands: FloatArray = FloatArray(24),
    val waveform: FloatArray = FloatArray(0),
    val firstRms: Float = 0f,
    val secondRms: Float = 0f,
    val channels: Int = 0,
    val mixed: Boolean = false,
    val hasSpectrum: Boolean = false
)

internal data class RetroPcmBlock(
    val samples: FloatArray, val sampleRate: Int, val channels: Int,
    val firstRms: Float, val secondRms: Float
)

// Audio-thread-owned collector. No FFT, timer, locking on a UI object or
// alteration of audio output. Publish a bounded actual PCM block at most 15/s.
internal class RetroPcmCollector(private val rate: Int, private val channels: Int,
                                 private val publish: (RetroPcmBlock) -> Unit) {
    companion object { const val BLOCK = 4096 }
    private val samples = FloatArray(BLOCK)
    private var used = 0
    private var mixedSum = 0.0
    private var firstSquares = 0.0
    private var secondSquares = 0.0
    private var lastPublish = 0L

    fun sample(raw: Double, channel: Int) {
        val v = if (raw.isFinite()) raw.coerceIn(-1.0, 1.0) else 0.0
        if (channel == 0) firstSquares += v * v
        if (channel == 1) secondSquares += v * v
        mixedSum += v
        if (channel == channels - 1) {
            samples[used++] = (mixedSum / channels).toFloat()
            mixedSum = 0.0
            if (used == BLOCK) {
                val now = System.nanoTime()
                if (lastPublish == 0L || now - lastPublish >= 65_000_000L) {
                    lastPublish = now
                    publish(RetroPcmBlock(samples.copyOf(), rate, channels,
                        sqrt(firstSquares / BLOCK).toFloat(), sqrt(secondSquares / BLOCK).toFloat()))
                }
                used = 0; firstSquares = 0.0; secondSquares = 0.0
            }
        }
    }
}

// Music processor receives a token only while an actual visualizer is visible.
// UI owns selection, processor owns collector, immutable packets carry token
// and age, so stale old-player callbacks cannot feed a new visualizer.
internal object MusicRetroCapture {
    private data class Packet(val token: Any, val block: RetroPcmBlock, val at: Long)
    private val owner = AtomicReference<Any?>(null)
    private val packet = AtomicReference<Packet?>(null)

    fun start(): Any = Any().also { owner.set(it); packet.set(null) }
    fun stop(token: Any) { if(owner.compareAndSet(token, null)) packet.set(null) }
    fun currentOwner(): Any? = owner.get()
    fun clear(token: Any?) { if(token != null && owner.get() === token) packet.set(null) }
    fun publish(token: Any, block: RetroPcmBlock) {
        if (owner.get() === token) packet.set(Packet(token, block, System.nanoTime()))
    }
    fun latest(token: Any): RetroPcmBlock? {
        val p = packet.get() ?: return null
        return p.block.takeIf { owner.get() === token && p.token === token && System.nanoTime() - p.at <= 1_000_000_000L }
    }
}

internal object RetroWaveMath {
    const val POINTS = 128
    fun foldSamples(samples: FloatArray, sampleRate: Int): FloatArray {
        if (samples.isEmpty()) return FloatArray(0)
        val step = minOf((sampleRate / 16000).coerceAtLeast(1), (samples.size / POINTS).coerceAtLeast(1))
        val count = minOf(POINTS, (samples.size + step - 1) / step)
        return FloatArray(count) { i -> samples[(i*step).coerceAtMost(samples.lastIndex)].takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f }
    }

    // Android Visualizer's unsigned 8-bit waveform is a measured mixed
    // waveform. Never claim stereo or replicate it into two independent bars.
    fun visualizerWave(bytes: ByteArray, rateHz: Int): RetroFrame {
        if (bytes.isEmpty()) return RetroFrame()
        var square = 0.0
        val samples = FloatArray(bytes.size) { i ->
            (((bytes[i].toInt() and 255) - 128) / 128f).also { square += it.toDouble() * it }
        }
        return RetroFrame(waveform = foldSamples(samples, rateHz), firstRms = sqrt(square / samples.size).toFloat(), channels = 1, mixed = true)
    }
}

// Reused FFT work buffers, called on Dispatchers.Default by the visible MP3
// LCD only. A 4096-sample Hann-window FFT with 24 fixed logarithmic bands.
internal class RetroSpectrumMath {
    private val n = RetroPcmCollector.BLOCK
    private val window = DoubleArray(n) { i -> .5 - .5 * cos(2 * PI * i / (n - 1)) }
    private val windowSum = window.sum()
    private val reverse = IntArray(n) { Integer.reverse(it) ushr (32-12) }
    private val twiddleR = DoubleArray(n / 2) { cos(-2 * PI * it / n) }
    private val twiddleI = DoubleArray(n / 2) { sin(-2 * PI * it / n) }
    private val real = DoubleArray(n)
    private val imag = DoubleArray(n)

    fun bands(samples: FloatArray, rate: Int): FloatArray {
        if (samples.size != n || rate !in 8000..192000) return FloatArray(24)
        for (i in 0 until n) {
            val value = samples[i].takeIf { it.isFinite() }?.coerceIn(-1f,1f) ?: 0f
            real[reverse[i]] = value * window[i]; imag[reverse[i]] = 0.0
        }
        var length = 2
        while(length <= n) {
            val half = length / 2; val stride = n / length
            for(first in 0 until n step length) for(k in 0 until half) {
                val left = first+k; val right = left+half; val w = k*stride
                val tr = real[right]*twiddleR[w] - imag[right]*twiddleI[w]
                val ti = real[right]*twiddleI[w] + imag[right]*twiddleR[w]
                real[right] = real[left]-tr; imag[right] = imag[left]-ti
                real[left] += tr; imag[left] += ti
            }
            length *= 2
        }
        val high = minOf(12000.0, rate*.48)
        val hzPerBin = rate.toDouble()/n
        return FloatArray(24) { band ->
            val start = (30*(high/30).pow(band/24.0)/hzPerBin).toInt().coerceIn(1,n/2-1)
            val end = (30*(high/30).pow((band+1)/24.0)/hzPerBin).toInt().coerceIn(start+1,n/2)
            var peak = 0.0
            for(k in start until end) peak = maxOf(peak, real[k]*real[k]+imag[k]*imag[k])
            (log10(1+sqrt(peak)*2/windowSum*127)*92/255).toFloat().coerceIn(0f,1f)
        }
    }
}
