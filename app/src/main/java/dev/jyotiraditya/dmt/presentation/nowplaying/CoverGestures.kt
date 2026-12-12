package dev.jyotiraditya.dmt.presentation.nowplaying

internal const val COVER_SEEK_STEP_MS = 10_000L

internal enum class SwipeDirection {
    PREVIOUS,
    NEXT,
}

internal fun seekOffsetTarget(positionMs: Long, durationMs: Long, deltaMs: Long): Long {
    val target = positionMs + deltaMs
    return if (durationMs > 0L) target.coerceIn(0L, durationMs) else target.coerceAtLeast(0L)
}

internal fun resolveSwipeDirection(totalDragPx: Float, thresholdPx: Float): SwipeDirection? = when {
    totalDragPx <= -thresholdPx -> SwipeDirection.NEXT
    totalDragPx >= thresholdPx -> SwipeDirection.PREVIOUS
    else -> null
}
