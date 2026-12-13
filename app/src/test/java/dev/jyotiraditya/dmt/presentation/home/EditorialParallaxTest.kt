package dev.jyotiraditya.dmt.presentation.home

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorialParallaxTest {
    @Test
    fun `coverVerticalParallaxOffset interpolates across scrollRange and handles edge inputs`() {
        assertEquals(0f, coverVerticalParallaxOffset(0f, scrollRangePx = 400f, maxShiftPx = 24f), 0.0001f)
        assertEquals(0f, coverVerticalParallaxOffset(-40f, scrollRangePx = 400f, maxShiftPx = 24f), 0.0001f)
        assertEquals(0f, coverVerticalParallaxOffset(Float.NaN, scrollRangePx = 400f, maxShiftPx = 24f), 0.0001f)
        assertEquals(0f, coverVerticalParallaxOffset(100f, scrollRangePx = 0f, maxShiftPx = 24f), 0.0001f)
        assertEquals(6f, coverVerticalParallaxOffset(100f, scrollRangePx = 400f, maxShiftPx = 24f), 0.0001f)
        assertEquals(24f, coverVerticalParallaxOffset(900f, scrollRangePx = 400f, maxShiftPx = 24f), 0.0001f)
    }

    @Test
    fun `washFadeFraction attenuates smoothly from 1 to 0 across scrollRange`() {
        assertEquals(1f, washFadeFraction(0f, scrollRangePx = 400f), 0.0001f)
        assertEquals(1f, washFadeFraction(-12f, scrollRangePx = 400f), 0.0001f)
        assertEquals(1f, washFadeFraction(Float.POSITIVE_INFINITY, scrollRangePx = 400f), 0.0001f)
        assertEquals(0.75f, washFadeFraction(100f, scrollRangePx = 400f), 0.0001f)
        assertEquals(0f, washFadeFraction(1000f, scrollRangePx = 400f), 0.0001f)
        assertEquals(0f, washFadeFraction(50f, scrollRangePx = 0f), 0.0001f)
    }

    @Test
    fun `horizontalCoverParallaxOffset is centered at zero and symmetric across edges`() {
        val maxShift = 24f
        assertEquals(
            0f,
            horizontalCoverParallaxOffset(
                itemCenterPx = 500f,
                viewportCenterPx = 500f,
                viewportHalfWidthPx = 400f,
                maxShiftPx = maxShift,
            ),
            0.0001f,
        )
        assertEquals(
            -maxShift,
            horizontalCoverParallaxOffset(
                itemCenterPx = 900f,
                viewportCenterPx = 500f,
                viewportHalfWidthPx = 400f,
                maxShiftPx = maxShift,
            ),
            0.0001f,
        )
        assertEquals(
            maxShift,
            horizontalCoverParallaxOffset(
                itemCenterPx = 100f,
                viewportCenterPx = 500f,
                viewportHalfWidthPx = 400f,
                maxShiftPx = maxShift,
            ),
            0.0001f,
        )
        assertEquals(
            -maxShift,
            horizontalCoverParallaxOffset(
                itemCenterPx = 2000f,
                viewportCenterPx = 500f,
                viewportHalfWidthPx = 400f,
                maxShiftPx = maxShift,
            ),
            0.0001f,
        )
        assertEquals(
            0f,
            horizontalCoverParallaxOffset(
                itemCenterPx = 600f,
                viewportCenterPx = 500f,
                viewportHalfWidthPx = 0f,
                maxShiftPx = maxShift,
            ),
            0.0001f,
        )
    }
}
