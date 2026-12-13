package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.presentation.nowplaying.WaveformState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMotionTest {

    @Test
    fun `resolveEffectiveLyricsMotion leaves direct styles untouched and harmonizes SCENE_SYNC`() {
        assertEquals(
            LyricsMotionStyle.KINETIC_BOUNCE,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.KINETIC_BOUNCE, AmbientScene.STORM),
        )
        assertEquals(
            LyricsMotionStyle.CLASSIC,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.CLASSIC, AmbientScene.NEBULA),
        )

        assertEquals(
            LyricsMotionStyle.PRISM_GLITCH,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.STORM),
        )
        assertEquals(
            LyricsMotionStyle.SHINKAI_GLOW,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.NEBULA),
        )
        assertEquals(
            LyricsMotionStyle.GRAVITY_DROP,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.EMBERS),
        )
        assertEquals(
            LyricsMotionStyle.WAVE_DRIFT,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.RAINY_CHILL),
        )
        assertEquals(
            LyricsMotionStyle.WAVE_DRIFT,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.SNOWFALL),
        )
        assertEquals(
            LyricsMotionStyle.CINEMA_FOCUS,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.SUNLIT),
        )
        assertEquals(
            LyricsMotionStyle.ECHO_TRAIL,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.AURORA),
        )
        assertEquals(
            LyricsMotionStyle.NEON_SURGE,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.WINDOW_RAIN),
        )
        assertEquals(
            LyricsMotionStyle.SHINKAI_GLOW,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.AUTO),
        )
        assertEquals(
            LyricsMotionStyle.SHINKAI_GLOW,
            resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, AmbientScene.NONE),
        )
    }

    @Test
    fun `trackEnergyAt falls back to neutral 0_5 and interpolates waveform bars accurately`() {
        assertEquals(0.5f, trackEnergyAt(WaveformState.Unavailable, 1000L, 10_000L), 0.0001f)
        assertEquals(0.5f, trackEnergyAt(WaveformState.Loading, 1000L, 10_000L), 0.0001f)
        assertEquals(0.5f, trackEnergyAt(WaveformState.Ready(emptyList()), 1000L, 10_000L), 0.0001f)
        assertEquals(0.5f, trackEnergyAt(WaveformState.Ready(listOf(0.9f)), 1000L, 0L), 0.0001f)

        val ready = WaveformState.Ready(listOf(0.1f, 0.5f, 0.9f))
        // fraction 0.0 -> index 0 (0.1), next 1 (0.5) => 0.7 * 0.1 + 0.3 * 0.5 = 0.22
        assertEquals(0.22f, trackEnergyAt(ready, positionMs = 0L, durationMs = 10_000L), 0.0001f)
        // fraction 1.0 -> clamped to lastIndex 2 (0.9) => 0.9
        assertEquals(0.9f, trackEnergyAt(ready, positionMs = 12_000L, durationMs = 10_000L), 0.0001f)
    }

    @Test
    fun `wordKineticPose computes deterministic motion poses across all anime styles`() {
        val classic =
            wordKineticPose(
                motion = LyricsMotionStyle.CLASSIC,
                positionMs = 1500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 0,
                energy = 0.9f,
            )
        assertEquals(0.5f, classic.fillFraction, 0.0001f)
        assertEquals(0f, classic.dyDp, 0.0001f)
        assertEquals(1f, classic.scale, 0.0001f)
        assertEquals(0f, classic.glowAlpha, 0.0001f)

        val quietBounce =
            wordKineticPose(
                motion = LyricsMotionStyle.KINETIC_BOUNCE,
                positionMs = 1500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 1,
                energy = 0.1f,
            )
        val chorusBounce =
            wordKineticPose(
                motion = LyricsMotionStyle.KINETIC_BOUNCE,
                positionMs = 1500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 1,
                energy = 0.95f,
            )
        val halfStripBounce =
            wordKineticPose(
                motion = LyricsMotionStyle.KINETIC_BOUNCE,
                positionMs = 1500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 1,
                energy = 0.95f,
                intensity = 0.5f,
            )
        assertTrue(quietBounce.dyDp < 0f)
        assertTrue(chorusBounce.dyDp < quietBounce.dyDp)
        assertTrue(chorusBounce.scale > quietBounce.scale)
        assertEquals(chorusBounce.dyDp * 0.5f, halfStripBounce.dyDp, 0.0001f)

        val glow =
            wordKineticPose(
                motion = LyricsMotionStyle.SHINKAI_GLOW,
                positionMs = 1500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 0,
                energy = 0.7f,
            )
        assertTrue(glow.glowAlpha > 0.4f)

        val cutBefore =
            wordKineticPose(
                motion = LyricsMotionStyle.CUT_IMPACT,
                positionMs = 900L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 0,
                energy = 0.8f,
            )
        val cutActive =
            wordKineticPose(
                motion = LyricsMotionStyle.CUT_IMPACT,
                positionMs = 1400L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 0,
                energy = 0.8f,
            )
        val cutLongAfter =
            wordKineticPose(
                motion = LyricsMotionStyle.CUT_IMPACT,
                positionMs = 2500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 0,
                energy = 0.8f,
            )
        assertEquals(0f, cutBefore.underlineFraction, 0.0001f)
        assertTrue(cutActive.underlineFraction > 0.3f)
        assertEquals(0f, cutLongAfter.underlineFraction, 0.0001f)

        val wave =
            wordKineticPose(
                motion = LyricsMotionStyle.WAVE_DRIFT,
                positionMs = 1500L,
                wordStartMs = 1000L,
                wordEndMs = 2000L,
                wordIndex = 2,
                energy = 0.6f,
            )
        assertTrue(kotlin.math.abs(wave.dyDp) <= 5f)
    }

    @Test
    fun `wordKineticPose computes deterministic poses across all 8 new styles`() {
        val cinemaUnsung = wordKineticPose(LyricsMotionStyle.CINEMA_FOCUS, 800L, 1000L, 2000L, 0, 0.7f)
        val cinemaActive = wordKineticPose(LyricsMotionStyle.CINEMA_FOCUS, 1500L, 1000L, 2000L, 0, 0.7f)
        assertTrue(cinemaUnsung.unsungAlphaMul < 0.7f)
        assertTrue(cinemaActive.scale > 1.01f)

        val prismAttack = wordKineticPose(LyricsMotionStyle.PRISM_GLITCH, 1100L, 1000L, 2000L, 0, 0.9f)
        val prismLate = wordKineticPose(LyricsMotionStyle.PRISM_GLITCH, 1800L, 1000L, 2000L, 0, 0.9f)
        assertTrue(prismAttack.prismSplitDp > 1f)
        assertEquals(0f, prismLate.prismSplitDp, 0.0001f)

        val neonUnsung = wordKineticPose(LyricsMotionStyle.NEON_SURGE, 900L, 1000L, 2000L, 0, 0.8f)
        val neonActive = wordKineticPose(LyricsMotionStyle.NEON_SURGE, 1500L, 1000L, 2000L, 0, 0.8f)
        val neonAfter = wordKineticPose(LyricsMotionStyle.NEON_SURGE, 2600L, 1000L, 2000L, 0, 0.8f)
        assertTrue(neonUnsung.unsungAlphaMul < 0.6f)
        assertEquals(0f, neonUnsung.neonDoubleGlow, 0.0001f)
        assertTrue(neonActive.neonDoubleGlow > 0.5f)
        assertTrue(neonAfter.neonDoubleGlow >= 0.35f)

        val echoMid = wordKineticPose(LyricsMotionStyle.ECHO_TRAIL, 1500L, 1000L, 2000L, 1, 0.6f)
        val echoGone = wordKineticPose(LyricsMotionStyle.ECHO_TRAIL, 3200L, 1000L, 2000L, 1, 0.6f)
        assertTrue(echoMid.echoProgress > 0.1f)
        assertEquals(0f, echoGone.echoProgress, 0.0001f)

        val ink = wordKineticPose(LyricsMotionStyle.INK_BRUSH, 1500L, 1000L, 2000L, 0, 0.7f)
        assertTrue(ink.slantedReveal)
        assertTrue(ink.inkBrushAlpha > 0.5f)

        val flipBefore = wordKineticPose(LyricsMotionStyle.STAGE_FLIP, 800L, 1000L, 2000L, 0, 0.6f)
        val flipDuring = wordKineticPose(LyricsMotionStyle.STAGE_FLIP, 1500L, 1000L, 2000L, 0, 0.6f)
        assertTrue(flipBefore.scaleY < 0.8f)
        assertTrue(flipDuring.scaleY > 1f)

        val typeActive = wordKineticPose(LyricsMotionStyle.TYPE_PULSE, 1400L, 1000L, 2000L, 0, 0.5f)
        val typeOld = wordKineticPose(LyricsMotionStyle.TYPE_PULSE, 2600L, 1000L, 2000L, 0, 0.5f)
        assertTrue(typeActive.hardReveal)
        assertEquals(1f, typeActive.typeCursorAlpha, 0.0001f)
        assertEquals(0f, typeOld.typeCursorAlpha, 0.0001f)

        val gravBefore = wordKineticPose(LyricsMotionStyle.GRAVITY_DROP, 900L, 1000L, 2000L, 0, 0.8f)
        val gravSettled = wordKineticPose(LyricsMotionStyle.GRAVITY_DROP, 1850L, 1000L, 2000L, 0, 0.8f)
        assertTrue(gravBefore.dyDp < -4f)
        assertTrue(kotlin.math.abs(gravSettled.dyDp) < 0.5f)
    }
}
