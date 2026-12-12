package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.core.model.Track
import java.util.Locale

/** Minimum span enforced between point A and point B in an A-B loop. */
const val MIN_AB_LOOP_MS = 500L

/** A user-bookmarked timestamp, A-B fragment or lyric verse stored locally. */
data class TrackMoment(
    val id: Long = 0L,
    val trackKey: String,
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val positionMs: Long,
    val endMs: Long? = null,
    val label: String,
    val quote: String = "",
    val isVerse: Boolean = false,
    val createdAtMs: Long = 0L,
)

/**
 * Stable per-track key across library rescans and sources so saved moments stay attached to
 * local file paths or remote server item ids.
 */
fun trackMemoryKey(track: Track): String = when (track.source) {
    SourceMode.LOCAL ->
        track.path
            .takeIf { it.isNotBlank() }
            ?.let { "path:${it.lowercase(Locale.ROOT)}" }
            ?: "id:${track.id}"

    SourceMode.JELLYFIN,
    SourceMode.SUBSONIC,
    -> "${track.source.name.lowercase(Locale.ROOT)}:${track.remoteId ?: track.id}"
}

/** Active or pending A -> B repeat boundaries for the playing [mediaId]. */
data class AbLoopState(
    val mediaId: String? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
) {
    val hasStart: Boolean
        get() = startMs != null

    val isActive: Boolean
        get() = startMs != null && endMs != null && endMs > startMs
}

/**
 * Clamps [startMs] and [endMs] within [durationMs], swaps inverted bounds and ensures at least
 * [MIN_AB_LOOP_MS] separation whenever both points are present.
 */
fun normalizeAbLoop(
    mediaId: String?,
    startMs: Long?,
    endMs: Long?,
    durationMs: Long,
): AbLoopState {
    if (mediaId.isNullOrBlank() || startMs == null) return AbLoopState()
    val safeDuration = durationMs.coerceAtLeast(0L)
    val clampedStart = startMs.coerceIn(0L, safeDuration)
    if (endMs == null) return AbLoopState(mediaId = mediaId, startMs = clampedStart, endMs = null)

    val clampedEnd = endMs.coerceIn(0L, safeDuration)
    val low = minOf(clampedStart, clampedEnd)
    var high = maxOf(clampedStart, clampedEnd)
    if (high - low < MIN_AB_LOOP_MS) {
        val nudged = (low + MIN_AB_LOOP_MS).coerceAtMost(safeDuration)
        if (nudged - low >= MIN_AB_LOOP_MS) {
            high = nudged
        } else {
            return AbLoopState(mediaId = mediaId, startMs = low, endMs = null)
        }
    }
    return AbLoopState(mediaId = mediaId, startMs = low, endMs = high)
}

/** True when playback of [currentMediaId] has reached or passed the active B boundary. */
fun shouldWrapAbLoop(loop: AbLoopState, currentMediaId: String?, positionMs: Long): Boolean =
    loop.isActive && loop.mediaId == currentMediaId && positionMs >= checkNotNull(loop.endMs)

/** Cycles A-B state on quick repeated taps: off -> A -> A-B -> clear (restarting A on track switch). */
fun nextAbLoopTap(
    current: AbLoopState,
    mediaId: String?,
    positionMs: Long,
    durationMs: Long,
): AbLoopState {
    if (mediaId.isNullOrBlank()) return AbLoopState()
    if (current.mediaId != mediaId || current.startMs == null) {
        return normalizeAbLoop(mediaId, positionMs, endMs = null, durationMs = durationMs)
    }
    if (current.endMs == null) {
        return normalizeAbLoop(mediaId, current.startMs, endMs = positionMs, durationMs = durationMs)
    }
    return AbLoopState()
}
