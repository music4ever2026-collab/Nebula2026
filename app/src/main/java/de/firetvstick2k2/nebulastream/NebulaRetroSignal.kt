package de.firetvstick2k2.nebulastream

import java.util.concurrent.atomic.AtomicReference
import kotlin.math.*

enum class RetroMode(val label: String) {
    RETRO_LCD("RMC FLOW"), ANALOG_RMS("ANALOG RMS"), CRT_SCOPE("CRT SCOPE")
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
// Flow only. A 4096-sample Hann-window FFT with 24 fixed logarithmic bands.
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


// Same original geometry as Windows RMC Flow: bounded, deterministic from
// measured PCM only. No time animation, no additional capture or audio path.
internal data class FlowPoint(val x: Double, val y: Double)
internal object RmcFlowGeometry {
    const val RIBBONS = 4
    const val POINTS = 97
    private val tau = 2 * PI
    private fun sample(values: FloatArray, index: Int, signed: Boolean = false): Double =
        values.getOrNull(index)?.takeIf { it.isFinite() }?.coerceIn(if(signed) -1f else 0f,1f)?.toDouble() ?: 0.0

    fun energy(bands: FloatArray, wave: FloatArray, actual: Boolean): Double {
        if(!actual) return 0.0
        var sum=0.0; var peak=0.0; var peakWave=0.0
        for(i in 0 until 24) { val v=sample(bands,i); sum+=v; peak=max(peak,v) }
        for(i in 0 until minOf(wave.size,128)) peakWave=max(peakWave,abs(sample(wave,i,true)))
        val value=max(peak*.78+sum/24*.22,peakWave*.65)
        return if(value<.012) 0.0 else value.coerceIn(0.0,1.0)
    }

    fun phase(bands: FloatArray, wave: FloatArray, energy: Double): Double {
        if(!energy.isFinite() || energy<=0) return 0.0
        var total=0.0; var moment=0.0; var signature=0.0
        for(i in 0 until 24) { val v=sample(bands,i); total+=v; moment+=i*v }
        val count=minOf(wave.size,128)
        for(i in 0 until count) signature+=sample(wave,i,true)*cos(i*tau/max(1,count))
        val centroid=if(total>0) moment/(23*total) else .5
        return tau*(centroid*.9+energy.coerceIn(0.0,1.0)*.52+signature/max(1,count)*.35)
    }

    fun position(bands: FloatArray, wave: FloatArray, ribbon: Int, index: Int, phase: Double, energy: Double): FlowPoint {
        var result=FlowPoint(0.0,0.0)
        coordinates(bands,wave,ribbon,index,phase,energy) { x,y -> result=FlowPoint(x,y) }
        return result
    }

    // Renderer reuses two scalars, so each path point requires no new object.
    fun writePosition(bands: FloatArray, wave: FloatArray, ribbon: Int, index: Int, phase: Double, energy: Double, out: DoubleArray) {
        coordinates(bands,wave,ribbon,index,phase,energy) { x,y -> out[0]=x; out[1]=y }
    }

    private inline fun coordinates(bands: FloatArray, wave: FloatArray, ribbon: Int, index: Int, phase: Double, energy: Double, write: (Double,Double)->Unit) {
        val t=index.coerceIn(0,POINTS-1).toDouble()/(POINTS-1)
        val lane=ribbon.coerceIn(0,RIBBONS-1); val n=minOf(wave.size,128)
        val b=(t*23+lane*5)%24; val k=b.toInt()
        val a=sample(bands,k); val level=a+(sample(bands,(k+1)%24)-a)*(b-k)
        val v=if(n==0) 0.0 else sample(wave,(t*(n-1)+lane*11).toInt()%n,true)
        val en=if(energy.isFinite()) energy.coerceIn(0.0,1.0) else 0.0
        val ph=if(phase.isFinite()) phase else 0.0
        val angle=tau*(t*1.55+lane.toDouble()/RIBBONS)+ph+level*.80+v*.25
        val radius=((.065+.310*t)*(.80+.30*level)+.030*en*sin(angle*3+ph)+.025*v).coerceIn(.025,.455)
        write(.5+cos(angle)*radius,.5+sin(angle)*radius)
    }
}
