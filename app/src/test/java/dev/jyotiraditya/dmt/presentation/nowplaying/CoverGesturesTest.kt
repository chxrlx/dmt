package dev.jyotiraditya.dmt.presentation.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverGesturesTest {

    @Test
    fun `seekOffsetTarget clamps within zero and known duration`() {
        assertEquals(0L, seekOffsetTarget(positionMs = 4_000L, durationMs = 120_000L, deltaMs = -10_000L))
        assertEquals(120_000L, seekOffsetTarget(positionMs = 115_000L, durationMs = 120_000L, deltaMs = 10_000L))
        assertEquals(45_000L, seekOffsetTarget(positionMs = 35_000L, durationMs = 120_000L, deltaMs = 10_000L))
    }

    @Test
    fun `seekOffsetTarget clamps only at zero when duration is unknown`() {
        assertEquals(0L, seekOffsetTarget(positionMs = 2_000L, durationMs = 0L, deltaMs = -10_000L))
        assertEquals(20_000L, seekOffsetTarget(positionMs = 10_000L, durationMs = -1L, deltaMs = 10_000L))
    }

    @Test
    fun `resolveSwipeDirection enforces threshold boundaries`() {
        assertNull(resolveSwipeDirection(totalDragPx = 0f, thresholdPx = 100f))
        assertNull(resolveSwipeDirection(totalDragPx = -99f, thresholdPx = 100f))
        assertNull(resolveSwipeDirection(totalDragPx = 99f, thresholdPx = 100f))
        assertEquals(SwipeDirection.NEXT, resolveSwipeDirection(totalDragPx = -100f, thresholdPx = 100f))
        assertEquals(SwipeDirection.PREVIOUS, resolveSwipeDirection(totalDragPx = 100f, thresholdPx = 100f))
    }
}
