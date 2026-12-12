package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.dmt.core.model.Track
import kotlinx.serialization.Serializable

/** Window during which a second tap confirms skipping or jumping in Album Mode. */
const val SKIP_GUARD_WINDOW_MS = 3_500L

/** Record of how many times the user listened through a complete [albumId] locally. */
@Serializable
data class AlbumCompletion(
    val albumId: String,
    val albumName: String,
    val artistName: String,
    val count: Int = 1,
    val lastCompletedAtMs: Long = 0L,
)

/** Adds or increments an album completion entry without losing previous history. */
fun mergeAlbumCompletion(
    existing: Map<String, AlbumCompletion>,
    albumId: String,
    albumName: String,
    artistName: String,
    completedAtMs: Long,
): Map<String, AlbumCompletion> {
    val previous = existing[albumId]
    val updated =
        AlbumCompletion(
            albumId = albumId,
            albumName = albumName,
            artistName = artistName,
            count = (previous?.count ?: 0) + 1,
            lastCompletedAtMs = completedAtMs,
        )
    return existing + (albumId to updated)
}

/** Vinyl side divider within a disc. */
enum class VinylSide {
    A,
    B,
}

/** Where a track sits within its release (disc number, optional vinyl side, and multi-disc flag). */
data class AlbumSection(
    val disc: Int,
    val side: VinylSide?,
    val multiDisc: Boolean,
)

/** Finds the split index closest to the cumulative duration midpoint, keeping at least [minPerSide] tracks per side. */
fun findSideSplitIndex(tracks: List<Track>, minPerSide: Int): Int {
    val safeMin = minPerSide.coerceAtLeast(1)
    if (tracks.size < safeMin * 2) return tracks.size / 2
    val weights = tracks.map { it.durationMs.coerceAtLeast(1L) }
    val total = weights.sum()
    val half = total / 2.0
    var prefix = 0L
    var bestIndex = safeMin
    var bestDistance = Double.MAX_VALUE
    val maxIndex = tracks.size - safeMin
    for (idx in 0 until tracks.size) {
        prefix += weights[idx]
        val splitAfter = idx + 1
        if (splitAfter in safeMin..maxIndex) {
            val distance = kotlin.math.abs(prefix - half)
            if (distance < bestDistance) {
                bestDistance = distance
                bestIndex = splitAfter
            }
        }
    }
    return bestIndex
}

/** Maps each track id in [albumTracks] to its disc/side [AlbumSection]. */
fun albumSectionsForTracks(albumTracks: List<Track>): Map<Long, AlbumSection> {
    if (albumTracks.isEmpty()) return emptyMap()
    val ordered = albumTracks.sortedWith(compareBy({ it.discNumber }, { it.trackNumber }))
    val grouped = ordered.groupBy { it.discNumber.coerceAtLeast(1) }.toSortedMap()
    val multiDisc = grouped.size > 1
    val result = HashMap<Long, AlbumSection>(ordered.size)
    if (!multiDisc) {
        val discNum = grouped.firstKey()
        val tracks = grouped.getValue(discNum)
        if (tracks.size >= 4) {
            val split = findSideSplitIndex(tracks, minPerSide = 2)
            tracks.forEachIndexed { index, track ->
                val side = if (index < split) VinylSide.A else VinylSide.B
                result[track.id] = AlbumSection(disc = discNum, side = side, multiDisc = false)
            }
        } else {
            tracks.forEach { track ->
                result[track.id] = AlbumSection(disc = discNum, side = VinylSide.A, multiDisc = false)
            }
        }
        return result
    }
    grouped.forEach { (discNum, discTracks) ->
        if (discTracks.size >= 6) {
            val split = findSideSplitIndex(discTracks, minPerSide = 3)
            discTracks.forEachIndexed { index, track ->
                val side = if (index < split) VinylSide.A else VinylSide.B
                result[track.id] = AlbumSection(disc = discNum, side = side, multiDisc = true)
            }
        } else {
            discTracks.forEach { track ->
                result[track.id] = AlbumSection(disc = discNum, side = null, multiDisc = true)
            }
        }
    }
    return result
}

/** Divider row shown in the Album Mode queue whenever disc or side changes. */
data class QueueDividerItem(
    val key: String,
    val section: AlbumSection,
    val transition: Boolean,
)

/** Renderable row in the Album Mode upcoming queue. */
sealed interface AlbumQueueRow {
    data class Divider(val item: QueueDividerItem) : AlbumQueueRow

    data class Entry(val key: String, val entry: QueueEntry, val track: Track?) : AlbumQueueRow
}

/** Interleaves disc/side [AlbumQueueRow.Divider] markers with [upcoming] tracks using [library] metadata. */
fun buildAlbumQueueRows(
    currentTrack: Track?,
    upcoming: List<QueueEntry>,
    library: LibrarySnapshot,
): List<AlbumQueueRow> {
    if (upcoming.isEmpty()) return emptyList()
    val sectionCache = HashMap<String, Map<Long, AlbumSection>>()
    fun sectionOf(track: Track?): AlbumSection? {
        if (track == null) return null
        val key = track.albumKey
        val map =
            sectionCache.getOrPut(key) {
                val albumTracks = library.albumOf(track)?.tracks ?: listOf(track)
                albumSectionsForTracks(albumTracks)
            }
        return map[track.id]
    }

    val currentSection = sectionOf(currentTrack)
    var previousSection: AlbumSection? = currentSection
    val copies = HashMap<String, Int>()
    val rows = ArrayList<AlbumQueueRow>(upcoming.size + 4)

    upcoming.forEachIndexed { idx, entry ->
        val track = library.track(entry.mediaId)
        val section = sectionOf(track)
        if (section != null) {
            if (idx == 0) {
                rows.add(
                    AlbumQueueRow.Divider(
                        QueueDividerItem(
                            key = "div:head:${section.disc}:${section.side?.name.orEmpty()}:${entry.mediaId}",
                            section = section,
                            transition = currentSection != null && section != currentSection,
                        ),
                    ),
                )
            } else if (section != previousSection) {
                rows.add(
                    AlbumQueueRow.Divider(
                        QueueDividerItem(
                            key = "div:$idx:${section.disc}:${section.side?.name.orEmpty()}:${entry.mediaId}",
                            section = section,
                            transition = true,
                        ),
                    ),
                )
            }
            previousSection = section
        }
        val copy = copies.getOrDefault(entry.mediaId, 0)
        copies[entry.mediaId] = copy + 1
        rows.add(AlbumQueueRow.Entry(key = "${entry.mediaId}#$copy", entry = entry, track = track))
    }
    return rows
}

/** Skip direction protected by the soft skip guard in Album Mode. */
enum class GuardedSkip {
    NEXT,
    PREVIOUS,
}

/** Pending skip confirmation waiting for a second tap within [SKIP_GUARD_WINDOW_MS]. */
data class ArmedSkip(val action: GuardedSkip, val armedAtMs: Long)

/** Result of evaluating a skip request against the Album Mode skip guard. */
sealed interface SkipGuardDecision {
    data object Allow : SkipGuardDecision

    data class Arm(val armed: ArmedSkip) : SkipGuardDecision
}

/** Requires a quick confirmation tap before skipping when [albumMode] is active. */
fun evaluateSkipGuard(
    albumMode: Boolean,
    armed: ArmedSkip?,
    requested: GuardedSkip,
    nowMs: Long,
): SkipGuardDecision {
    if (!albumMode) return SkipGuardDecision.Allow
    val confirmed =
        armed != null &&
            armed.action == requested &&
            (nowMs - armed.armedAtMs) in 0L..SKIP_GUARD_WINDOW_MS
    return if (confirmed) {
        SkipGuardDecision.Allow
    } else {
        SkipGuardDecision.Arm(ArmedSkip(action = requested, armedAtMs = nowMs))
    }
}

/** Returns true when jumping directly to [requestedIndex] is allowed immediately or confirmed by a second tap. */
fun evaluateQueueJumpGuard(
    albumMode: Boolean,
    armedIndex: Int?,
    armedAtMs: Long,
    requestedIndex: Int,
    nowMs: Long,
): Boolean {
    if (!albumMode) return true
    return armedIndex == requestedIndex && (nowMs - armedAtMs) in 0L..SKIP_GUARD_WINDOW_MS
}

/** Emitted when every distinct track in an album has finished naturally during one continuous run. */
data class CompletedAlbumEvent(
    val albumId: String,
    val albumName: String,
    val artistName: String,
)

/**
 * Tracks sequential natural completion of every track in a single album without counting skipped tracks.
 */
class AlbumRunTracker {
    private var albumId: String? = null
    private var albumName: String = ""
    private var artistName: String = ""
    private var expectedTrackIds: Set<Long> = emptySet()
    private val heardTrackIds = HashSet<Long>()

    fun onTrackStarted(album: Album?, reset: Boolean) {
        if (album == null || album.tracks.isEmpty()) {
            reset()
            return
        }
        if (reset || albumId != album.id) {
            albumId = album.id
            albumName = album.name
            artistName = album.artist
            expectedTrackIds = album.tracks.mapTo(HashSet()) { it.id }
            heardTrackIds.clear()
        }
    }

    fun onTrackFinishedNaturally(
        finishedTrackId: Long,
        finishedAlbum: Album?,
        nextAlbum: Album?,
    ): CompletedAlbumEvent? {
        if (finishedAlbum == null || finishedAlbum.tracks.isEmpty()) {
            reset()
            return null
        }
        if (albumId != finishedAlbum.id) {
            onTrackStarted(finishedAlbum, reset = true)
        }
        if (finishedTrackId in expectedTrackIds) {
            heardTrackIds.add(finishedTrackId)
        }
        if (expectedTrackIds.isNotEmpty() && heardTrackIds.containsAll(expectedTrackIds)) {
            val event =
                CompletedAlbumEvent(
                    albumId = finishedAlbum.id,
                    albumName = finishedAlbum.name,
                    artistName = finishedAlbum.artist,
                )
            heardTrackIds.clear()
            if (nextAlbum?.id != finishedAlbum.id) {
                if (nextAlbum != null) {
                    onTrackStarted(nextAlbum, reset = true)
                } else {
                    reset()
                }
            }
            return event
        }
        if (nextAlbum != null && nextAlbum.id != finishedAlbum.id) {
            onTrackStarted(nextAlbum, reset = true)
        }
        return null
    }

    fun reset() {
        albumId = null
        albumName = ""
        artistName = ""
        expectedTrackIds = emptySet()
        heardTrackIds.clear()
    }
}
