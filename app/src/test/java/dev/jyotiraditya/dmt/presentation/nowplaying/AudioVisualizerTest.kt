package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.media3.common.C
import dev.jyotiraditya.dmt.domain.model.PlayerLayout
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.playback.LiveAudioSnapshot
import dev.jyotiraditya.dmt.playback.VISUALIZER_BAND_COUNT
import dev.jyotiraditya.dmt.playback.VISUALIZER_FFT_SIZE
import dev.jyotiraditya.dmt.playback.VISUALIZER_SCOPE_COUNT
import dev.jyotiraditya.dmt.playback.computeSpectrumAndScope
import dev.jyotiraditya.dmt.playback.decodePcmToMono
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class AudioVisualizerTest {
    @Test
    fun `resolveVisualizerStyle adapts AUTO to each layout and preserves explicit styles`() {
        assertEquals(
            VisualizerStyle.VU_BARS,
            resolveVisualizerStyle(VisualizerStyle.AUTO, PlayerLayout.MODULAR),
        )
        assertEquals(
            VisualizerStyle.TAPE_SCOPE,
            resolveVisualizerStyle(VisualizerStyle.AUTO, PlayerLayout.MORPHING),
        )
        assertEquals(
            VisualizerStyle.BASS_HALO,
            resolveVisualizerStyle(VisualizerStyle.AUTO, PlayerLayout.LIVE_LYRICS),
        )
        assertEquals(
            VisualizerStyle.BASS_HALO,
            resolveVisualizerStyle(VisualizerStyle.AUTO, PlayerLayout.TABS),
        )

        assertEquals(
            VisualizerStyle.VU_BARS,
            resolveVisualizerStyle(VisualizerStyle.VU_BARS, PlayerLayout.MORPHING),
        )
        assertEquals(
            VisualizerStyle.TAPE_SCOPE,
            resolveVisualizerStyle(VisualizerStyle.TAPE_SCOPE, PlayerLayout.MODULAR),
        )
        assertEquals(
            VisualizerStyle.BASS_HALO,
            resolveVisualizerStyle(VisualizerStyle.BASS_HALO, PlayerLayout.MODULAR),
        )
        assertEquals(
            VisualizerStyle.OFF,
            resolveVisualizerStyle(VisualizerStyle.OFF, PlayerLayout.MODULAR),
        )
    }

    @Test
    fun `computeSpectrumAndScope isolates low-frequency sine energy and handles silence cleanly`() {
        val sampleRate = 48_000
        val sine =
            FloatArray(VISUALIZER_FFT_SIZE) { i ->
                (0.75 * sin(2.0 * PI * 180.0 * i / sampleRate)).toFloat()
            }
        val snapshot = computeSpectrumAndScope(sine, sampleRate, timestampMs = 123L)
        assertEquals(VISUALIZER_BAND_COUNT, snapshot.bands.size)
        assertEquals(VISUALIZER_SCOPE_COUNT, snapshot.scope.size)
        assertEquals(123L, snapshot.timestampMs)
        assertTrue(snapshot.bands.all { it.isFinite() && it in 0f..1f })
        assertTrue(snapshot.scope.all { it.isFinite() && it in -1f..1f })
        assertTrue(
            "Expected stronger bass than treble for 180 Hz sine (bass=${snapshot.bass}, treble=${snapshot.treble})",
            snapshot.bass > snapshot.treble + 0.35f,
        )

        val silence = FloatArray(VISUALIZER_FFT_SIZE)
        val quietSnap = computeSpectrumAndScope(silence, sampleRate)
        assertEquals(0f, quietSnap.bass, 0.0001f)
        assertEquals(0f, quietSnap.mid, 0.0001f)
        assertEquals(0f, quietSnap.treble, 0.0001f)
        assertTrue(quietSnap.bands.all { it == 0f })
        assertTrue(quietSnap.scope.all { it == 0f })
    }

    @Test
    fun `decodePcmToMono handles 16-bit and float PCM without mutating source buffer position`() {
        val pcm16 = ByteBuffer.allocate(8 * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 8) {
            pcm16.putShort(16384) // +0.5
            pcm16.putShort(-16384) // -0.5 -> stereo mix = 0.0
        }
        pcm16.flip()
        val out = FloatArray(16)
        val count16 = decodePcmToMono(pcm16, C.ENCODING_PCM_16BIT, channelCount = 2, outMono = out)
        assertEquals(8, count16)
        assertEquals(0, pcm16.position())
        for (i in 0 until 8) {
            assertEquals(0f, out[i], 0.001f)
        }

        val pcmFloat = ByteBuffer.allocate(4 * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(4) {
            pcmFloat.putFloat(0.6f)
            pcmFloat.putFloat(0.2f) // avg = 0.4
        }
        pcmFloat.flip()
        val countFloat = decodePcmToMono(pcmFloat, C.ENCODING_PCM_FLOAT, channelCount = 2, outMono = out)
        assertEquals(4, countFloat)
        assertEquals(0, pcmFloat.position())
        for (i in 0 until 4) {
            assertEquals(0.4f, out[i], 0.001f)
        }
    }

    @Test
    fun `AudioVisualizerEngine switches seamlessly between live PCM and waveform fallback and decays on pause`() {
        val engine = AudioVisualizerEngine()
        val waveform = WaveformState.Ready(listOf(0.2f, 0.8f, 0.9f, 0.5f))
        val live =
            LiveAudioSnapshot(
                bands = FloatArray(VISUALIZER_BAND_COUNT) { if (it < 4) 0.9f else 0.3f },
                scope = FloatArray(VISUALIZER_SCOPE_COUNT) { 0.4f },
                bass = 0.9f,
                mid = 0.3f,
                treble = 0.3f,
                timestampMs = 1000L,
            )

        // Fresh live PCM path.
        repeat(10) {
            engine.step(
                dtSec = 0.016f,
                playing = true,
                liveFrame = live,
                liveAgeMs = 16L,
                waveform = waveform,
                positionMs = 4000L,
                durationMs = 10_000L,
            )
        }
        assertTrue(engine.usingLivePcm)
        assertTrue(engine.bassEnergy > 0.5f)
        assertTrue(engine.bands[0] > 0.5f)
        assertTrue(engine.peaks[0] >= engine.bands[0])

        // Stale PCM (e.g. hardware Dolby Atmos offload) falls back smoothly to waveform synthesis.
        engine.step(
            dtSec = 0.016f,
            playing = true,
            liveFrame = live,
            liveAgeMs = 800L,
            waveform = waveform,
            positionMs = 5000L,
            durationMs = 10_000L,
        )
        assertFalse(engine.usingLivePcm)
        assertTrue(engine.bands.any { it > 0.1f })

        // Paused state decays bands and peaks cleanly toward zero.
        repeat(60) {
            engine.step(
                dtSec = 0.03f,
                playing = false,
                liveFrame = null,
                liveAgeMs = Long.MAX_VALUE,
                waveform = waveform,
                positionMs = 5000L,
                durationMs = 10_000L,
            )
        }
        assertTrue(engine.bassEnergy < 0.05f)
        assertTrue(engine.bands.all { it < 0.05f })
        assertTrue(engine.peaks.all { it < 0.1f })
    }
}
