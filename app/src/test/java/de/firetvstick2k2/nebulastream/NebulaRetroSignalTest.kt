package de.firetvstick2k2.nebulastream

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class NebulaRetroSignalTest {
    @Test fun trueStereoCollectorMeasuresSeparateChannelsAndMixedWave() {
        var block: RetroPcmBlock? = null
        val collector = RetroPcmCollector(48000, 2) { block = it }
        repeat(RetroPcmCollector.BLOCK) { collector.sample(.5, 0); collector.sample(-.25, 1) }
        assertEquals(2, block!!.channels)
        assertEquals(.5f, block!!.firstRms, .00001f)
        assertEquals(.25f, block!!.secondRms, .00001f)
        assertTrue(block!!.samples.all { abs(it-.125f) < .00001f })
    }

    @Test fun monoHasNoInventedSecondChannel() {
        var block: RetroPcmBlock? = null
        val collector = RetroPcmCollector(48000, 1) { block = it }
        repeat(RetroPcmCollector.BLOCK) { collector.sample(-.5, 0) }
        assertEquals(1, block!!.channels)
        assertEquals(.5f, block!!.firstRms, .00001f)
        assertEquals(0f, block!!.secondRms, .00001f)
    }

    @Test fun visualizerWaveIsCenteredMeasuredMix() {
        val silent = RetroWaveMath.visualizerWave(ByteArray(1024) { 128.toByte() }, 48000)
        assertTrue(silent.mixed); assertEquals(1, silent.channels)
        assertEquals(0f, silent.firstRms, .00001f)
        assertTrue(silent.waveform.all { it == 0f })
        val data = ByteArray(1024) { i -> if(i%2==0) 192.toByte() else 64.toByte() }
        val measured = RetroWaveMath.visualizerWave(data, 48000)
        assertEquals(.5f, measured.firstRms, .00001f)
        assertEquals(0f, measured.secondRms, .00001f)
        assertTrue(measured.waveform.all { abs(it)==.5f })
    }

    @Test fun scopeSamplesFollowSourceRatherThanInventedWave() {
        val source = FloatArray(4096) { sin(2*PI*1000*it/48000.0).toFloat() }
        val wave = RetroWaveMath.foldSamples(source, 48000)
        assertEquals(128, wave.size)
        assertTrue(wave.indices.all { abs(wave[it]-source[it*3]) < .00001f })
    }

    @Test fun fftFixedFrequencyBinsAndSilence() {
        val fft = RetroSpectrumMath()
        val n = RetroPcmCollector.BLOCK
        assertTrue(fft.bands(FloatArray(n),48000).all { it==0f })
        val sound = FloatArray(n) { (.6*sin(2*PI*1000*it/48000.0)).toFloat() }
        val bands = fft.bands(sound,48000)
        assertEquals(24,bands.size)
        assertTrue(bands.indices.maxByOrNull { bands[it] }!! in 12..15)
        assertTrue(bands.maxOrNull()!! > .5f)
        val bass = fft.bands(FloatArray(n) { (.6*sin(2*PI*80*it/48000.0)).toFloat() },48000)
        assertTrue(bass.indices.maxByOrNull { bass[it] }!! < 8)
    }

    @Test fun flowRetainsLegacyKeyAndUsesOnlyMeasuredFrames() {
        assertEquals("RETRO_LCD",RetroMode.RETRO_LCD.name)
        assertEquals("RMC FLOW",RetroMode.RETRO_LCD.label)
        val bands=FloatArray(24); val wave=FloatArray(128)
        assertEquals(0.0,RmcFlowGeometry.energy(bands,wave,true),0.0)
        assertEquals(0.0,RmcFlowGeometry.energy(floatArrayOf(1f),floatArrayOf(1f),false),0.0)
        assertEquals(0.0,RmcFlowGeometry.energy(floatArrayOf(Float.NaN),floatArrayOf(Float.POSITIVE_INFINITY),true),0.0)
        bands[3]=.8f; wave[4]=.7f
        val energy=RmcFlowGeometry.energy(bands,wave,true); val phase=RmcFlowGeometry.phase(bands,wave,energy)
        assertTrue(energy>0)
        val points=(0 until RmcFlowGeometry.RIBBONS).flatMap { lane ->
            (0 until RmcFlowGeometry.POINTS).map { point -> RmcFlowGeometry.position(bands,wave,lane,point,phase,energy) }
        }
        assertEquals(388,points.size)
        assertTrue(points.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 } && points.distinct().size>300)
        assertEquals(points[104],RmcFlowGeometry.position(bands,wave,1,7,RmcFlowGeometry.phase(bands,wave,energy),energy))
        val coordinates=DoubleArray(2)
        RmcFlowGeometry.writePosition(bands,wave,1,7,phase,energy,coordinates)
        assertEquals(points[104].x,coordinates[0],0.0); assertEquals(points[104].y,coordinates[1],0.0)
        bands[3]=0f; bands[19]=.8f
        assertTrue(abs(phase-RmcFlowGeometry.phase(bands,wave,energy))>.000001)
    }

    @Test fun staleOwnerCannotPublishIntoNewSelection() {
        val old = MusicRetroCapture.start()
        val newer = MusicRetroCapture.start()
        val block = RetroPcmBlock(FloatArray(4096),48000,1,0f,0f)
        try {
            MusicRetroCapture.publish(old, block); assertNull(MusicRetroCapture.latest(newer))
            MusicRetroCapture.publish(newer, block); assertSame(block, MusicRetroCapture.latest(newer))
            MusicRetroCapture.stop(old); assertSame(block, MusicRetroCapture.latest(newer))
            MusicRetroCapture.stop(newer); assertNull(MusicRetroCapture.latest(newer))
        } finally { MusicRetroCapture.stop(newer) }
    }
}
