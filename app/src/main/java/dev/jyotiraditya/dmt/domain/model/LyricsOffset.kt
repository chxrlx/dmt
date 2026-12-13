package dev.jyotiraditya.dmt.domain.model

const val LYRICS_OFFSET_MIN_MS = -15_000L
const val LYRICS_OFFSET_MAX_MS = 15_000L

/** Clamps a per-track lyrics timing adjustment to [-15s, +15s]. */
fun clampLyricsOffsetMs(offsetMs: Long): Long =
    offsetMs.coerceIn(LYRICS_OFFSET_MIN_MS, LYRICS_OFFSET_MAX_MS)

/**
 * Computes the effective lyric timeline position from playback time, display [leadMs] and user
 * [offsetMs]. Positive [offsetMs] delays lyrics (to fix lyrics arriving early); negative
 * [offsetMs] advances them (to fix lyrics arriving late).
 */
fun effectiveLyricPositionMs(
    playbackMs: Long,
    offsetMs: Long,
    leadMs: Long = 80L,
): Long = (playbackMs + leadMs - offsetMs).coerceAtLeast(0L)

/** Converts a synced lyric timestamp into the playback position to seek to under [offsetMs]. */
fun playbackMsForLyricMs(
    lyricMs: Long,
    offsetMs: Long,
    durationMs: Long,
): Long = (lyricMs + offsetMs).coerceIn(0L, durationMs.coerceAtLeast(0L))

/** Formats [offsetMs] with an explicit typographic sign (`+300 ms`, `−500 ms`, `0 ms`). */
fun formatLyricsOffsetMs(offsetMs: Long): String = when {
    offsetMs == 0L -> "0 ms"
    offsetMs > 0L -> "+${offsetMs} ms"
    else -> "−${-offsetMs} ms"
}
