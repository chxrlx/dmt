package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.ui.graphics.Color
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.AudioQuality
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.Spec
import dev.jyotiraditya.dmt.ui.theme.Night
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerStylesTest {
    @Test
    fun `effectivePlayerField uses Night for atmosphere and keeps cover field otherwise`() {
        val coverColor = Color(0xFF4F7A65)
        assertEquals(coverColor, effectivePlayerField(coverColor, PlayerStyle.CLASSIC))
        assertEquals(coverColor, effectivePlayerField(coverColor, PlayerStyle.VINYL))
        assertEquals(coverColor, effectivePlayerField(coverColor, PlayerStyle.EDITORIAL))
        assertEquals(Night, effectivePlayerField(coverColor, PlayerStyle.ATMOSPHERE))
        assertEquals(AuroraNight, effectivePlayerField(coverColor, PlayerStyle.CLASSIC, AmbientScene.AURORA))
        assertEquals(WindowGlassNight, effectivePlayerField(coverColor, PlayerStyle.CLASSIC, AmbientScene.WINDOW_RAIN))
        assertEquals(Night, effectivePlayerField(coverColor, PlayerStyle.CLASSIC, AmbientScene.AUTO))
    }

    @Test
    fun `stepTurntableVelocity accelerates cleanly and coasts down to zero without underflow`() {
        var velocity = 0f
        repeat(90) {
            val next = stepTurntableVelocity(velocity, targetDegPerSec = 180f, deltaSec = 0.016f)
            assertTrue(next >= velocity)
            assertTrue(next <= 180f)
            velocity = next
        }
        assertEquals(180f, velocity, 0.5f)

        repeat(150) {
            val next = stepTurntableVelocity(velocity, targetDegPerSec = 0f, deltaSec = 0.016f)
            assertTrue(next <= velocity)
            assertTrue(next >= 0f)
            velocity = next
        }
        assertEquals(0f, velocity, 0.01f)
    }

    @Test
    fun `buildEditorialCaption formats disc track fallback and concise specs`() {
        val singleDisc =
            buildEditorialCaption(
                trackNumber = 3,
                discNumber = 1,
                queuePosition = 0,
                tech = listOf(Spec("Codec", "FLAC"), Spec("Depth", "24 bit"), Spec("Rate", "96 kHz")),
                quality = AudioQuality.HI_RES_LOSSLESS,
            )
        assertEquals("NO. 03", singleDisc.catalog)
        assertEquals("FLAC · 24 bit · 96 kHz", singleDisc.specLine)

        val multiDisc =
            buildEditorialCaption(
                trackNumber = 12,
                discNumber = 2,
                queuePosition = 4,
                tech = emptyList(),
                quality = AudioQuality.DOLBY_ATMOS,
            )
        assertEquals("D2 · NO. 12", multiDisc.catalog)
        assertEquals("DOLBY ATMOS", multiDisc.specLine)

        val queueFallback =
            buildEditorialCaption(
                trackNumber = 0,
                discNumber = 0,
                queuePosition = 6,
                tech = emptyList(),
                quality = null,
            )
        assertEquals("#07", queueFallback.catalog)
        assertEquals("", queueFallback.specLine)
    }

    @Test
    fun `transitionSegment clamps bounds, hits midpoint, and advances monotonically`() {
        assertEquals(0f, transitionSegment(-0.1f, start = 0.3f, end = 0.8f), 0.0001f)
        assertEquals(0f, transitionSegment(0.3f, start = 0.3f, end = 0.8f), 0.0001f)
        assertEquals(0.5f, transitionSegment(0.55f, start = 0.3f, end = 0.8f), 0.0001f)
        assertEquals(1f, transitionSegment(0.8f, start = 0.3f, end = 0.8f), 0.0001f)
        assertEquals(1f, transitionSegment(1.5f, start = 0.3f, end = 0.8f), 0.0001f)

        var previous = 0f
        for (step in 30..80) {
            val current = transitionSegment(step / 100f, start = 0.3f, end = 0.8f)
            assertTrue(current >= previous)
            previous = current
        }

        assertEquals(0f, transitionSegment(0.2f, start = 0.5f, end = 0.5f), 0.0001f)
        assertEquals(1f, transitionSegment(0.5f, start = 0.5f, end = 0.5f), 0.0001f)
    }

    @Test
    fun `vinylPullFraction hides disc early, climbs smoothly, and meets resting playPull`() {
        assertEquals(0f, vinylPullFraction(sheetProgress = -0.2f, playPull = 1f), 0.0001f)
        assertEquals(0f, vinylPullFraction(sheetProgress = 0f, playPull = 1f), 0.0001f)
        assertEquals(0f, vinylPullFraction(sheetProgress = 0.32f, playPull = 1f), 0.0001f)

        var previous = 0f
        for (step in 33..100) {
            val current = vinylPullFraction(sheetProgress = step / 100f, playPull = 1f)
            assertTrue(current >= previous)
            previous = current
        }

        assertEquals(1f, vinylPullFraction(sheetProgress = 1f, playPull = 1f), 0.0001f)
        assertEquals(0.55f, vinylPullFraction(sheetProgress = 1f, playPull = 0.55f), 0.0001f)
        assertEquals(0.55f, vinylPullFraction(sheetProgress = 1.4f, playPull = 0.55f), 0.0001f)
    }

    @Test
    fun `vinylPressingColor keeps dark disc contrast while tinting toward cover colour`() {
        val warmCover = Color(0xFFD96B3B)
        val pressed = vinylPressingColor(warmCover)
        assertTrue(pressed.red > pressed.blue)
        assertTrue(pressed.red > 0.18f && pressed.red < 0.60f)
    }

    @Test
    fun `miniToFullVinylPull bridges peeking mini disc into full turntable monotonically`() {
        val expectedStart = MINI_VINYL_PEEK_RATIO
        assertEquals(expectedStart, miniToFullVinylPull(sheetProgress = 0f, playPull = 1f), 0.0001f)
        assertEquals(
            expectedStart * 0.55f,
            miniToFullVinylPull(sheetProgress = 0f, playPull = 0.55f),
            0.0001f,
        )

        var previous = expectedStart
        for (step in 1..100) {
            val current = miniToFullVinylPull(sheetProgress = step / 100f, playPull = 1f)
            assertTrue(current >= previous)
            previous = current
        }

        assertEquals(1f, miniToFullVinylPull(sheetProgress = 1f, playPull = 1f), 0.0001f)
        assertEquals(0.55f, miniToFullVinylPull(sheetProgress = 1f, playPull = 0.55f), 0.0001f)
    }
}
