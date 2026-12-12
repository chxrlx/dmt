package dev.jyotiraditya.dmt.util

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.abs
import kotlin.math.roundToInt

/** Whether mechanical haptics are enabled across the player UI. */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

enum class SliderHapticCue {
    TICK,
    DETENT,
    EDGE,
}

/** Mechanical haptic feedback cues tuned for linear vibration motors. */
object DmtHaptics {
    fun click(view: View, enabled: Boolean) {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun tick(view: View, enabled: Boolean) {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun heavy(view: View, enabled: Boolean) {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun sliderTick(view: View, enabled: Boolean) {
        if (!enabled) return
        val constant =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        view.performHapticFeedback(constant)
    }

    fun detent(view: View, enabled: Boolean) {
        if (!enabled) return
        val constant =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
        view.performHapticFeedback(constant)
    }

    fun edge(view: View, enabled: Boolean) {
        if (enabled) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    fun thresholdActivate(view: View, enabled: Boolean) {
        if (!enabled) return
        val constant =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
        view.performHapticFeedback(constant)
    }

    fun thresholdDeactivate(view: View, enabled: Boolean) {
        if (!enabled) return
        val constant =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        view.performHapticFeedback(constant)
    }

    fun perform(view: View, enabled: Boolean, cue: SliderHapticCue?) {
        when (cue) {
            SliderHapticCue.TICK -> sliderTick(view, enabled)
            SliderHapticCue.DETENT -> detent(view, enabled)
            SliderHapticCue.EDGE -> edge(view, enabled)
            null -> Unit
        }
    }
}

/**
 * Tracks notch/bucket crossings along a continuous or stepped slider so rapid drags emit crisp,
 * evenly spaced haptic cues with stronger detents on marks and rail stops.
 */
internal class SliderHapticTracker(
    private val steps: Int = 40,
    private val minIntervalMs: Long = 22L,
) {
    private var lastBucket: Int? = null
    private var lastEdge: Int? = null
    private var lastTickMs: Long = 0L

    fun reset() {
        lastBucket = null
        lastEdge = null
        lastTickMs = 0L
    }

    fun onFraction(fraction: Float, nowMs: Long): SliderHapticCue? {
        val f = fraction.coerceIn(0f, 1f)
        val edge =
            when {
                f <= 0.002f -> -1
                f >= 0.998f -> 1
                else -> null
            }
        val bucket = (f * steps).roundToInt().coerceIn(0, steps)
        if (edge != null && edge != lastEdge) {
            lastEdge = edge
            lastBucket = bucket
            lastTickMs = nowMs
            return SliderHapticCue.EDGE
        }
        if (edge == null) {
            lastEdge = null
        }
        val prev = lastBucket
        if (prev == null) {
            lastBucket = bucket
            lastTickMs = nowMs
            return SliderHapticCue.TICK
        }
        if (bucket != prev && (nowMs - lastTickMs) >= minIntervalMs) {
            lastBucket = bucket
            lastTickMs = nowMs
            return SliderHapticCue.TICK
        }
        return null
    }

    fun onSteppedValue(
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        step: Float,
        marks: List<Float>,
        nowMs: Long,
    ): SliderHapticCue? {
        if (step <= 0f) return null
        val notch = ((value - range.start) / step).roundToInt()
        val snapped = (range.start + notch * step).coerceIn(range.start, range.endInclusive)
        val edge =
            when {
                snapped <= range.start + step * 0.25f -> -1
                snapped >= range.endInclusive - step * 0.25f -> 1
                else -> null
            }
        val prev = lastBucket
        if (prev == null) {
            lastBucket = notch
            lastEdge = edge
            lastTickMs = nowMs
            return if (edge != null) SliderHapticCue.EDGE else SliderHapticCue.TICK
        }
        if (notch == prev) return null
        if (edge != null && edge != lastEdge) {
            lastEdge = edge
            lastBucket = notch
            lastTickMs = nowMs
            return SliderHapticCue.EDGE
        }
        if (edge == null) {
            lastEdge = null
        }
        if (marks.any { abs(it - snapped) <= step * 0.25f }) {
            lastBucket = notch
            lastTickMs = nowMs
            return SliderHapticCue.DETENT
        }
        if ((nowMs - lastTickMs) >= minIntervalMs) {
            lastBucket = notch
            lastTickMs = nowMs
            return SliderHapticCue.TICK
        }
        return null
    }
}
