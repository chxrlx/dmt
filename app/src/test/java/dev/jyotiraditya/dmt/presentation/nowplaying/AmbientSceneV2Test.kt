package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.ui.graphics.Color
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AmbientSceneV2Test {
    @Test
    fun `averageTrackEnergy computes mean of ready bars or 0_5 fallback`() {
        assertEquals(0.5f, averageTrackEnergy(WaveformState.Unavailable), 0.0001f)
        assertEquals(0.5f, averageTrackEnergy(WaveformState.Loading), 0.0001f)
        assertEquals(0.5f, averageTrackEnergy(WaveformState.Ready(emptyList())), 0.0001f)

        val bars = WaveformState.Ready(listOf(0.2f, 0.4f, 0.8f, 1.4f))
        // Clamped bars average: (0.2 + 0.4 + 0.8 + 1.0) / 4 = 0.6
        assertEquals(0.6f, averageTrackEnergy(bars), 0.0001f)
    }

    @Test
    fun `resolveChameleonScene adapts across cover hue, time of day and track energy`() {
        val warmAmber = Color(0xFFE67828)
        val emeraldTeal = Color(0xFF1BD49A)
        val deepBlue = Color(0xFF1E4C9A)
        val electricViolet = Color(0xFF8C3BF0)
        val paleSilver = Color(0xFFDCE4EC)

        // Daytime warm artwork -> Sunlit golden hour.
        val daytimeWarm = resolveChameleonScene(warmAmber, Color(0xFF6B3C12), hourOfDay = 13, trackEnergy = 0.42f)
        assertEquals(AmbientScene.SUNLIT, daytimeWarm.scene)

        // Golden hour window (18h) -> Sunlit.
        val goldenHour = resolveChameleonScene(warmAmber, Color(0xFF553322), hourOfDay = 18, trackEnergy = 0.35f)
        assertEquals(AmbientScene.SUNLIT, goldenHour.scene)

        // High-energy warm track -> Night embers.
        val fieryDrop = resolveChameleonScene(warmAmber, Color(0xFFD93829), hourOfDay = 22, trackEnergy = 0.82f)
        assertEquals(AmbientScene.EMBERS, fieryDrop.scene)
        assertTrue(fieryDrop.intensity >= 0.90f)

        // High-energy cool blue track -> Thunderstorm.
        val stormyDrop = resolveChameleonScene(deepBlue, Color(0xFF112244), hourOfDay = 23, trackEnergy = 0.80f)
        assertEquals(AmbientScene.STORM, stormyDrop.scene)

        // Emerald/teal track -> Aurora borealis.
        val auroraPick = resolveChameleonScene(emeraldTeal, Color(0xFF117888), hourOfDay = 1, trackEnergy = 0.55f)
        assertEquals(AmbientScene.AURORA, auroraPick.scene)

        // Violet/magenta cosmic cover -> Nebula.
        val nebulaPick = resolveChameleonScene(electricViolet, Color(0xFF3E1868), hourOfDay = 22, trackEnergy = 0.50f)
        assertEquals(AmbientScene.NEBULA, nebulaPick.scene)

        // Late-night calm cool track -> Night window rain.
        val nightGlass = resolveChameleonScene(deepBlue, Color(0xFF182A46), hourOfDay = 23, trackEnergy = 0.32f)
        assertEquals(AmbientScene.WINDOW_RAIN, nightGlass.scene)

        // Bright frosty neutral cover at night -> Snowfall.
        val brightSnow = resolveChameleonScene(paleSilver, Color(0xFFC2CFD8), hourOfDay = 2, trackEnergy = 0.30f)
        assertEquals(AmbientScene.SNOWFALL, brightSnow.scene)
    }

    @Test
    fun `resolveChameleonScene never returns AUTO or NONE and keeps intensity in safe range`() {
        val sampleColors =
            listOf(
                Color.Black,
                Color.White,
                Color.Red,
                Color.Green,
                Color.Blue,
                Color.Magenta,
                Color.Yellow,
                Color.Cyan,
            )
        for (primary in sampleColors) {
            for (hour in listOf(0, 6, 12, 18, 22)) {
                for (energy in listOf(0f, 0.45f, 0.72f, 1f)) {
                    val res = resolveChameleonScene(primary, primary, hour, energy)
                    assertNotEquals(AmbientScene.AUTO, res.scene)
                    assertNotEquals(AmbientScene.NONE, res.scene)
                    assertTrue(res.intensity in 0.74f..1.0f)
                }
            }
        }
    }

    @Test
    fun `AuroraSimulation and WindowRainSimulation advance cleanly within finite bounds`() {
        val aurora = AuroraSimulation(Random(42))
        repeat(180) {
            aurora.step(dtSec = 0.016f, playing = true, energy = 0.85f)
        }
        assertTrue(aurora.timeSec > 2.5f)
        assertTrue(aurora.energySmoothed in 0f..1f)
        for (m in aurora.motes) {
            assertTrue(m.xFrac.isFinite() && m.xFrac in -0.06f..1.06f)
            assertTrue(m.yFrac.isFinite() && m.yFrac in -0.07f..1.05f)
        }

        val glass = WindowRainSimulation(Random(99))
        repeat(240) {
            glass.step(dtSec = 0.016f, playing = true)
        }
        assertTrue(glass.timeSec > 3.5f)
        for (r in glass.runners) {
            assertTrue(r.xFrac.isFinite() && r.xFrac in 0f..1f)
            assertTrue(r.yFrac.isFinite() && r.yFrac in -0.2f..1.3f)
        }
    }
}
