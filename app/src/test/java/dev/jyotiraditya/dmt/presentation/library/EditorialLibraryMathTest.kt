package dev.jyotiraditya.dmt.presentation.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EditorialLibraryMathTest {
    private val bounds =
        mapOf(
            0 to (0f to 100f),
            1 to (120f to 220f),
            2 to (240f to 380f),
        )

    @Test
    fun `pagerIndicatorBounds returns base bounds at zero or non-finite offset`() {
        assertNull(pagerIndicatorBounds(bounds, currentPage = 5, offsetFraction = 0f))
        assertEquals(0f to 100f, pagerIndicatorBounds(bounds, currentPage = 0, offsetFraction = 0f))
        assertEquals(120f to 220f, pagerIndicatorBounds(bounds, currentPage = 1, offsetFraction = Float.NaN))
    }

    @Test
    fun `pagerIndicatorBounds interpolates forward and backward smoothly`() {
        val midForward = pagerIndicatorBounds(bounds, currentPage = 0, offsetFraction = 0.5f)
        assertNotNull(midForward)
        assertEquals(60f, midForward!!.first, 0.001f)
        assertEquals(160f, midForward.second, 0.001f)

        val quarterBackward = pagerIndicatorBounds(bounds, currentPage = 2, offsetFraction = -0.5f)
        assertNotNull(quarterBackward)
        assertEquals(180f, quarterBackward!!.first, 0.001f)
        assertEquals(300f, quarterBackward.second, 0.001f)
    }

    @Test
    fun `pagerIndicatorBounds clamps past edges when target tab is absent`() {
        assertEquals(0f to 100f, pagerIndicatorBounds(bounds, currentPage = 0, offsetFraction = -0.6f))
        assertEquals(240f to 380f, pagerIndicatorBounds(bounds, currentPage = 2, offsetFraction = 0.6f))
    }
}
