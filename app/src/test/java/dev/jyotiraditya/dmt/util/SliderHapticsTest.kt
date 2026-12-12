package dev.jyotiraditya.dmt.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SliderHapticsTest {

    @Test
    fun `continuous slider emits tick per bucket with throttling and edge stops`() {
        val tracker = SliderHapticTracker(steps = 10, minIntervalMs = 20L)

        // Initial touch emits a crisp grab tick
        assertEquals(SliderHapticCue.TICK, tracker.onFraction(0.30f, nowMs = 100L))
        // Staying in the same bucket does not re-fire
        assertNull(tracker.onFraction(0.32f, nowMs = 130L))
        // Moving to a new bucket within minIntervalMs of last tick (100ms) is throttled
        assertNull(tracker.onFraction(0.41f, nowMs = 115L))
        // Moving to a new bucket after minIntervalMs fires TICK
        assertEquals(SliderHapticCue.TICK, tracker.onFraction(0.50f, nowMs = 160L))

        // Reaching end rail emits EDGE once, not repeatedly while pinned
        assertEquals(SliderHapticCue.EDGE, tracker.onFraction(1.0f, nowMs = 200L))
        assertNull(tracker.onFraction(1.0f, nowMs = 240L))

        // Leaving edge re-arms edge detection and hitting start emits EDGE
        assertEquals(SliderHapticCue.TICK, tracker.onFraction(0.50f, nowMs = 280L))
        assertEquals(SliderHapticCue.EDGE, tracker.onFraction(0.0f, nowMs = 320L))
        assertNull(tracker.onFraction(0.0f, nowMs = 360L))
    }

    @Test
    fun `stepped speed slider emits detent on marks and edge at bounds`() {
        val tracker = SliderHapticTracker(steps = 40, minIntervalMs = 20L)
        val range = 0.5f..2.0f
        val step = 0.05f
        val marks = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

        assertEquals(
            SliderHapticCue.TICK,
            tracker.onSteppedValue(0.85f, range, step, marks, nowMs = 100L),
        )
        assertNull(tracker.onSteppedValue(0.85f, range, step, marks, nowMs = 130L))
        assertEquals(
            SliderHapticCue.TICK,
            tracker.onSteppedValue(0.95f, range, step, marks, nowMs = 160L),
        )
        assertEquals(
            SliderHapticCue.DETENT,
            tracker.onSteppedValue(1.00f, range, step, marks, nowMs = 165L),
        )
        assertEquals(
            SliderHapticCue.DETENT,
            tracker.onSteppedValue(1.25f, range, step, marks, nowMs = 200L),
        )
        assertEquals(
            SliderHapticCue.EDGE,
            tracker.onSteppedValue(2.00f, range, step, marks, nowMs = 240L),
        )
        assertEquals(
            SliderHapticCue.EDGE,
            tracker.onSteppedValue(0.50f, range, step, marks, nowMs = 280L),
        )
    }
}
