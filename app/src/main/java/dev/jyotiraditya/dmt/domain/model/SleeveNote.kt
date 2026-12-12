package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.dmt.core.model.Track

/** Whether a personal sleeve note is attached to a whole album or a single track. */
enum class SleeveNoteTarget {
    ALBUM,
    TRACK,
}

/** A personal note scribbled on an album's inner sleeve or a track's entry. */
data class SleeveNote(
    val targetKey: String,
    val targetType: SleeveNoteTarget,
    val title: String,
    val subtitle: String,
    val body: String,
    val updatedAtMs: Long = 0L,
)

/** Key under which an album's sleeve note is stored. */
fun albumNoteKey(albumId: String): String = "album:$albumId"

/** Key under which a track's sleeve note is stored, surviving rescans via [trackMemoryKey]. */
fun trackNoteKey(track: Track): String = "track:${trackMemoryKey(track)}"

/** Trims surrounding whitespace so blank notes clear the stored entry cleanly. */
fun normalizeSleeveNoteBody(raw: String): String = raw.trim()

/** True if either [album] itself or any track inside it holds a saved sleeve note. */
fun albumHasAnyNote(album: Album, noteKeys: Set<String>): Boolean =
    albumNoteKey(album.id) in noteKeys || album.tracks.any { trackNoteKey(it) in noteKeys }

/** Filters [albums] down to releases that carry an album note or at least one track note. */
fun filterAnnotatedAlbums(albums: List<Album>, noteKeys: Set<String>): List<Album> =
    albums.filter { albumHasAnyNote(it, noteKeys) }
