package dev.jyotiraditya.dmt.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformProcessorTest {
    @Test
    fun `waveformCacheKey is stable and invalidates on path, modified time, duration or cue range`() {
        val base = waveformCacheKey(10L, "/music/a.flac", 240_000L, 1_700_000L, null, null)
        assertEquals(base, waveformCacheKey(10L, "/music/a.flac", 240_000L, 1_700_000L, null, null))
        assertNotEquals(base, waveformCacheKey(10L, "/music/b.flac", 240_000L, 1_700_000L, null, null))
        assertNotEquals(base, waveformCacheKey(10L, "/music/a.flac", 245_000L, 1_700_000L, null, null))
        assertNotEquals(base, waveformCacheKey(10L, "/music/a.flac", 240_000L, 1_700_999L, null, null))
        assertNotEquals(base, waveformCacheKey(10L, "/music/a.flac", 240_000L, 1_700_000L, 10_000L, 90_000L))
    }

    @Test
    fun `normalizeWaveformPeaks rejects empty or silent input and preserves contrast`() {
        assertNull(normalizeWaveformPeaks(FloatArray(0)))
        assertNull(normalizeWaveformPeaks(FloatArray(40) { 0f }))

        val dynamic = FloatArray(144) { i ->
            when {
                i in 60..70 -> 1.0f
                i < 20 -> 0.12f
                else -> 0.45f
            }
        }
        val bars = normalizeWaveformPeaks(dynamic, targetBins = WAVEFORM_BINS)
        assertNotNull(bars)
        assertEquals(WAVEFORM_BINS, bars!!.size)
        assertTrue(bars.all { it in WAVEFORM_MIN_BAR..1f })
        // Peak bridge in the middle must stand clearly taller than the quiet intro.
        assertTrue(bars[32] > bars[4] + 0.35f)
    }

    @Test
    fun `encodeWaveform and decodeWaveform round-trip cleanly and reject corrupted sizes`() {
        val original = List(WAVEFORM_BINS) { i -> WAVEFORM_MIN_BAR + (1f - WAVEFORM_MIN_BAR) * (i / 71f) }
        val bytes = encodeWaveform(original)
        assertEquals(WAVEFORM_BINS, bytes.size)

        val decoded = decodeWaveform(bytes)
        assertNotNull(decoded)
        assertEquals(WAVEFORM_BINS, decoded!!.size)
        for (i in original.indices) {
            assertEquals(original[i], decoded[i], 0.01f)
        }

        assertNull(decodeWaveform(ByteArray(12)))
    }
}
