package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.lyrics.LyricLine

const val MAX_STANZA_LOOP_VERSES = 8
val PRACTICE_SPEED_PRESETS = listOf(0.75f, 0.85f, 1.0f)

private const val LOOP_BOUNDARY_TOLERANCE_MS = 60L
private const val FALLBACK_LAST_LINE_MS = 4_000L

/** Selected synced lyric line span anchored at [anchorIndex] (`startIndex..endIndex`). */
data class StanzaRange(
    val anchorIndex: Int,
    val startIndex: Int,
    val endIndex: Int,
)

private fun LyricLine.isSingable(): Boolean =
    !interlude && text.isNotBlank() && startMs >= 0L

/**
 * Resolves the effective end timestamp of [lines] at [index], falling back to word timings,
 * the next lyric line's start (for standard `.lrc` files), or track [durationMs].
 */
fun effectiveLyricLineEndMs(
    lines: List<LyricLine>,
    index: Int,
    durationMs: Long,
): Long {
    if (index !in lines.indices) return 0L
    val line = lines[index]
    val wordEnd = line.words.maxOfOrNull { it.endMs } ?: 0L
    val explicitEnd = maxOf(line.endMs, wordEnd)
    if (explicitEnd > line.startMs) return explicitEnd

    val nextStart =
        lines
            .drop(index + 1)
            .firstOrNull { it.startMs > line.startMs }
            ?.startMs
    if (nextStart != null) return nextStart

    return durationMs.takeIf { it > line.startMs } ?: (line.startMs + FALLBACK_LAST_LINE_MS)
}

/**
 * Extends or contracts [current] toward [tappedIndex] around `current.anchorIndex` while capping
 * the selection to at most [maxVerses] singable lyric lines.
 */
fun extendStanzaRange(
    lines: List<LyricLine>,
    current: StanzaRange,
    tappedIndex: Int,
    maxVerses: Int = MAX_STANZA_LOOP_VERSES,
): StanzaRange {
    if (lines.isEmpty()) return current
    val anchor = current.anchorIndex.coerceIn(0, lines.lastIndex)
    val target = tappedIndex.coerceIn(0, lines.lastIndex)
    val step = if (target >= anchor) 1 else -1

    var singableCount = 0
    var clampedTarget = anchor
    var i = anchor
    while (true) {
        if (lines[i].isSingable()) {
            singableCount++
            clampedTarget = i
            if (singableCount >= maxVerses) break
        }
        if (i == target) break
        i += step
    }

    return StanzaRange(
        anchorIndex = anchor,
        startIndex = minOf(anchor, clampedTarget),
        endIndex = maxOf(anchor, clampedTarget),
    )
}

/**
 * Builds an [AbLoopState] covering singable lines inside `[startIndex..endIndex]`, shifted into
 * playback coordinates via [offsetMs] and bounded by [durationMs].
 */
fun stanzaLoopForRange(
    lines: List<LyricLine>,
    startIndex: Int,
    endIndex: Int,
    mediaId: String?,
    offsetMs: Long,
    durationMs: Long,
): AbLoopState? {
    if (lines.isEmpty() || mediaId.isNullOrBlank() || durationMs <= 0L) return null
    val lo = minOf(startIndex, endIndex).coerceIn(0, lines.lastIndex)
    val hi = maxOf(startIndex, endIndex).coerceIn(0, lines.lastIndex)
    val singableIndices = (lo..hi).filter { lines[it].isSingable() }
    if (singableIndices.isEmpty()) return null

    val firstIdx = singableIndices.first()
    val lastIdx = singableIndices.last()
    val rawStart = lines[firstIdx].startMs
    val rawEnd = effectiveLyricLineEndMs(lines, lastIdx, durationMs)
    val shiftedStart = playbackMsForLyricMs(rawStart, offsetMs, durationMs)
    val shiftedEnd = playbackMsForLyricMs(rawEnd, offsetMs, durationMs)
    return normalizeAbLoop(
        mediaId = mediaId,
        startMs = shiftedStart,
        endMs = shiftedEnd,
        durationMs = durationMs,
    ).takeIf { it.isActive }
}

/** True when [lines] at [index] lies within the active `[A, B]` range for [mediaId]. */
fun isLyricLineInAbLoop(
    lines: List<LyricLine>,
    index: Int,
    abLoop: AbLoopState,
    mediaId: String?,
    offsetMs: Long,
    durationMs: Long,
): Boolean {
    if (!abLoop.isActive || abLoop.mediaId != mediaId || index !in lines.indices || durationMs <= 0L) {
        return false
    }
    val line = lines[index]
    if (!line.isSingable()) return false

    val lineStart = playbackMsForLyricMs(line.startMs, offsetMs, durationMs)
    val lineEnd = playbackMsForLyricMs(effectiveLyricLineEndMs(lines, index, durationMs), offsetMs, durationMs)
    val loopStart = checkNotNull(abLoop.startMs)
    val loopEnd = checkNotNull(abLoop.endMs)
    return lineStart >= loopStart - LOOP_BOUNDARY_TOLERANCE_MS &&
        lineStart < loopEnd - LOOP_BOUNDARY_TOLERANCE_MS &&
        lineEnd > loopStart + LOOP_BOUNDARY_TOLERANCE_MS
}

/** Counts how many singable lines in [lines] fall inside the active [abLoop]. */
fun countLoopedVerses(
    lines: List<LyricLine>,
    abLoop: AbLoopState,
    mediaId: String?,
    offsetMs: Long,
    durationMs: Long,
): Int = lines.indices.count { index ->
    isLyricLineInAbLoop(
        lines = lines,
        index = index,
        abLoop = abLoop,
        mediaId = mediaId,
        offsetMs = offsetMs,
        durationMs = durationMs,
    )
}
