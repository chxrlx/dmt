package dev.jyotiraditya.dmt.presentation.nowplaying

import dev.jyotiraditya.dmt.domain.model.AmbientScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageModeTest {

    @Test
    fun `oledBurnInOffsetDp stays bounded and drifts across consecutive minutes`() {
        val points = (0L..120L).map { tick -> oledBurnInOffsetDp(tick, maxShiftDp = 5f) }

        points.forEach { (dx, dy) ->
            assertTrue("dx $dx must be finite", dx.isFinite())
            assertTrue("dy $dy must be finite", dy.isFinite())
            assertTrue("dx $dx out of bounds", dx in -5f..5f)
            assertTrue("dy $dy out of bounds", dy in -5f..5f)
        }

        assertNotEquals(points[0], points[1])
        assertNotEquals(points[1], points[2])
        assertEquals(0f to 0f, oledBurnInOffsetDp(42L, maxShiftDp = 0f))
        assertEquals(0f to 0f, oledBurnInOffsetDp(42L, maxShiftDp = -2f))
    }

    @Test
    fun `formatStageClock zero-pads hours and minutes and clamps invalid ranges`() {
        assertEquals("00:05", formatStageClock(0, 5))
        assertEquals("09:07", formatStageClock(9, 7))
        assertEquals("23:59", formatStageClock(23, 59))
        assertEquals("00:59", formatStageClock(-3, 75))
        assertEquals("23:00", formatStageClock(28, -4))
    }

    @Test
    fun `stageScrimAlpha returns bounded contrast scrim for every ambient scene`() {
        val noneAlpha = stageScrimAlpha(AmbientScene.NONE)
        val sunlitAlpha = stageScrimAlpha(AmbientScene.SUNLIT)

        AmbientScene.entries.forEach { scene ->
            val alpha = stageScrimAlpha(scene)
            assertTrue("scrim alpha for $scene must be in (0, 1)", alpha in 0.01f..0.99f)
        }
        assertTrue(sunlitAlpha > noneAlpha)
    }
}
