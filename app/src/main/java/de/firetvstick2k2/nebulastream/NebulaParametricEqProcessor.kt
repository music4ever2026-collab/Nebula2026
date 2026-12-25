package de.firetvstick2k2.nebulastream

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Six-band RBJ peaking EQ for decoded PCM16 audio.
 *
 * Settings are replaced atomically so the audio thread never waits for the UI.
 * Encoded passthrough is intentionally not processed by this PCM processor.
 */
@androidx.media3.common.util.UnstableApi
class NebulaParametricEqProcessor : BaseAudioProcessor() {

    data class Band(
        val frequencyHz: Float,
        val gainDb: Float,
        val q: Float,
        val enabled: Boolean = true
    )

    data class Settings(
        val enabled: Boolean = true,
        val bands: List<Band> = DEFAULT_BANDS,
        val bassEnabled: Boolean = true,
        val bassBands: List<Band> = DEFAULT_BASS_BANDS,
        val preampMode: String = "auto",
        val manualPreampDb: Float = 0f,
        val limiterMode: String = "auto"
    )

    private data class Coefficients(
        val b0: Double, val b1: Double, val b2: Double,
        val a1: Double, val a2: Double
    )

    private data class State(var z1: Double = 0.0, var z2: Double = 0.0)

    private val settings = AtomicReference(Settings())
    private val outputGainPercent = AtomicInteger(100)

    /** Master gain applied after EQ; values above 100 intentionally allow PCM clipping. */
    fun updateOutputGain(percent: Int) { outputGainPercent.set(percent.coerceIn(0, 200)) }
    private var eqFilters: List<Coefficients> = emptyList()
    private var bassFilters: List<Coefficients> = emptyList()
    private var eqStates: Array<Array<State>> = emptyArray()
    private var bassStates: Array<Array<State>> = emptyArray()
    private var preampLinear: Double = 1.0
    private var limiterGain: Double = 1.0
    private var channelCount = 0
    private var sampleRate = 0
    private var lastBuiltSettings: Settings? = null
    private var bassLowPassStates = DoubleArray(0)
    private var retroOwner: Any? = null
    private var retroCollector: RetroPcmCollector? = null

    fun updateSettings(value: Settings) {
        settings.set(value.copy(bands = value.bands.take(6), bassBands = value.bassBands.take(3)))
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        MusicRetroCapture.clear(retroOwner)
        retroOwner = null; retroCollector = null
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        bassLowPassStates = DoubleArray(channelCount.coerceAtLeast(1))
        lastBuiltSettings = null
        rebuildFilters()
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        resetStates()
        limiterGain = 1.0
        MusicRetroCapture.clear(retroOwner)
        retroOwner = null; retroCollector = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes <= 0) return

        val output = replaceOutputBuffer(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val input = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val snapshot = settings.get()
        rebuildFilters(snapshot)

        val outputGain = outputGainPercent.get() / 100.0
        val channels = channelCount.coerceAtLeast(1)
        val sampleCount = input.remaining() / 2
        val requestedRetro = MusicRetroCapture.currentOwner()
        if (requestedRetro !== retroOwner || sampleCount % channels != 0) {
            retroOwner = requestedRetro
            retroCollector = if (requestedRetro != null && sampleRate in 8000..192000 && channels in 1..8 && sampleCount % channels == 0)
                RetroPcmCollector(sampleRate, channels) { block -> MusicRetroCapture.publish(requestedRetro, block) }
            else null
        } else if (requestedRetro != null && retroCollector == null && sampleRate in 8000..192000 && channels in 1..8 && sampleCount % channels == 0) {
            retroCollector = RetroPcmCollector(sampleRate, channels) { block -> MusicRetroCapture.publish(requestedRetro, block) }
        }
        val retro = retroCollector
        val frameCount = (sampleCount + channels - 1) / channels
        val processed = DoubleArray(sampleCount)
        val bassAlpha = 1.0 - exp(-2.0 * PI * 150.0 / sampleRate.coerceAtLeast(1))
        var bassSquareSum = 0.0
        var bassSampleCount = 0

        // Measure the source's low-frequency envelope before EQ/boost/limiting.
        // This is analysis only and never changes the PCM sent to the player.
        // PREAMP -> BASS LAB -> EQ -> BOOSTER. Limit after all channels are processed.
        for (sampleIndex in 0 until sampleCount) {
            val channel = sampleIndex % channels
            val rawSample = input.short.toDouble() / 32768.0
            retro?.sample(rawSample, channel)
            val lowPass = bassLowPassStates[channel] +
                bassAlpha * (rawSample - bassLowPassStates[channel])
            bassLowPassStates[channel] = lowPass
            bassSquareSum += lowPass * lowPass
            bassSampleCount++
            var sample = rawSample
            sample *= preampLinear
            if (snapshot.bassEnabled) sample = processFilters(sample, bassFilters, bassStates, channel)
            if (snapshot.enabled) sample = processFilters(sample, eqFilters, eqStates, channel)
            processed[sampleIndex] = sample * outputGain
        }
        if (bassSampleCount > 0) {
            NebulaBassMeter.publishPcmRms((bassSquareSum / bassSampleCount).toFloat())
        }

        val limiterMode = snapshot.limiterMode.lowercase()
        val limiterEnabled = limiterMode != "off"
        val ceiling = when (limiterMode) {
            "on" -> 10.0.pow(-0.5 / 20.0)
            else -> 10.0.pow(-1.0 / 20.0)
        }
        val releaseSeconds = if (limiterMode == "on") 0.075 else 0.18
        val releaseCoefficient = exp(-1.0 / (sampleRate.coerceAtLeast(1) * releaseSeconds))

        for (frame in 0 until frameCount) {
            val start = frame * channels
            val end = minOf(start + channels, sampleCount)
            var linkedPeak = 0.0
            for (index in start until end) linkedPeak = maxOf(linkedPeak, abs(processed[index]))

            val targetGain = if (limiterEnabled && linkedPeak > ceiling) ceiling / linkedPeak else 1.0
            if (!limiterEnabled) {
                limiterGain = 1.0
            } else if (targetGain < limiterGain) {
                limiterGain = targetGain
            } else {
                limiterGain = targetGain + (limiterGain - targetGain) * releaseCoefficient
            }

            for (index in start until end) {
                val limited = processed[index] * limiterGain
                val pcm = (limited.coerceIn(-1.0, 0.999969482421875) * 32768.0).toInt()
                output.putShort(pcm.toShort())
            }
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    private fun rebuildFilters(snapshot: Settings = settings.get()) {
        if (sampleRate <= 0 || channelCount <= 0 || snapshot == lastBuiltSettings) return
        lastBuiltSettings = snapshot
        val nyquistLimit = sampleRate * 0.49
        fun build(source: List<Band>): List<Coefficients> = source.mapNotNull { band ->
            if (!band.enabled || band.gainDb == 0f) return@mapNotNull null
            val frequency = band.frequencyHz.coerceIn(10f, nyquistLimit.toFloat()).toDouble()
            val q = band.q.coerceIn(0.3f, 10f).toDouble()
            peaking(frequency, band.gainDb.toDouble(), q, sampleRate.toDouble())
        }
        eqFilters = build(snapshot.bands.take(6))
        bassFilters = build(snapshot.bassBands.take(3))
        eqStates = Array(eqFilters.size) { Array(channelCount) { State() } }
        bassStates = Array(bassFilters.size) { Array(channelCount) { State() } }
        // Estimate the peak of the complete cascaded Bass Lab + EQ response.
        // AUTO therefore follows the actual combined filter curve, not a blunt sum
        // of every positive slider value.
        val activeFilters = (if (snapshot.bassEnabled) bassFilters else emptyList()) +
            (if (snapshot.enabled) eqFilters else emptyList())
        var peakResponseDb = 0.0
        if (activeFilters.isNotEmpty()) {
            val minFrequency = 10.0
            val maxFrequency = nyquistLimit.coerceAtLeast(minFrequency + 1.0)
            for (step in 0..512) {
                val fraction = step / 512.0
                val frequency = minFrequency * (maxFrequency / minFrequency).pow(fraction)
                val responseDb = activeFilters.sumOf { filterMagnitudeDb(it, frequency, sampleRate.toDouble()) }
                if (responseDb > peakResponseDb) peakResponseDb = responseDb
            }
        }
        val headroomDb = peakResponseDb.coerceAtLeast(0.0)
        val preampDb = when (snapshot.preampMode.lowercase()) {
            "manual" -> snapshot.manualPreampDb.coerceIn(-12f, 12f).toDouble()
            "off" -> 0.0
            else -> -(headroomDb + 1.0)
        }
        preampLinear = 10.0.pow(preampDb / 20.0)
    }

    private fun filterMagnitudeDb(c: Coefficients, frequency: Double, rate: Double): Double {
        val angle = 2.0 * PI * frequency / rate
        val cos1 = cos(angle)
        val sin1 = -sin(angle)
        val cos2 = cos(2.0 * angle)
        val sin2 = -sin(2.0 * angle)
        val numeratorReal = c.b0 + c.b1 * cos1 + c.b2 * cos2
        val numeratorImag = c.b1 * sin1 + c.b2 * sin2
        val denominatorReal = 1.0 + c.a1 * cos1 + c.a2 * cos2
        val denominatorImag = c.a1 * sin1 + c.a2 * sin2
        val numerator = sqrt(numeratorReal * numeratorReal + numeratorImag * numeratorImag)
        val denominator = sqrt(denominatorReal * denominatorReal + denominatorImag * denominatorImag)
        return 20.0 * kotlin.math.log10((numerator / denominator.coerceAtLeast(1e-12)).coerceAtLeast(1e-12))
    }

    private fun processFilters(
        input: Double,
        coefficients: List<Coefficients>,
        filterStates: Array<Array<State>>,
        channel: Int
    ): Double {
        var sample = input
        for (index in coefficients.indices) {
            val c = coefficients[index]
            val state = filterStates[index][channel.coerceIn(0, filterStates[index].lastIndex)]
            val result = c.b0 * sample + state.z1
            state.z1 = c.b1 * sample - c.a1 * result + state.z2
            state.z2 = c.b2 * sample - c.a2 * result
            sample = result
        }
        return sample
    }

    private fun resetStates() {
        (eqStates.asList() + bassStates.asList()).forEach { channelStates ->
            channelStates.forEach { it.z1 = 0.0; it.z2 = 0.0 }
        }
    }

    private fun peaking(frequency: Double, gainDb: Double, q: Double, rate: Double): Coefficients {
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * frequency / rate
        val alpha = sin(omega) / (2.0 * q)
        val cosOmega = cos(omega)
        val a0 = 1.0 + alpha / a
        return Coefficients(
            b0 = (1.0 + alpha * a) / a0,
            b1 = (-2.0 * cosOmega) / a0,
            b2 = (1.0 - alpha * a) / a0,
            a1 = (-2.0 * cosOmega) / a0,
            a2 = (1.0 - alpha / a) / a0
        )
    }

    companion object {
        val DEFAULT_BANDS = listOf(
            Band(25f, 0f, 1f), Band(80f, 0f, 1f), Band(250f, 0f, 1f),
            Band(1_000f, 0f, 1f), Band(4_000f, 0f, 1f), Band(10_000f, 0f, 1f)
        )
        val DEFAULT_BASS_BANDS = listOf(
            Band(32f, 0f, 0.85f),   // Sub-bass foundation
            Band(72f, 0f, 0.95f),   // Mid-bass body
            Band(115f, 0f, 1.10f)   // Kick punch
        )
    }
}
