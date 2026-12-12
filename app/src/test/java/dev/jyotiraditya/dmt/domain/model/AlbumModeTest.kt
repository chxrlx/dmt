package dev.jyotiraditya.dmt.domain.model

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class AlbumModeTest {
    private val mockUri: Uri = mock(Uri::class.java)

    private fun fakeTrack(
        id: Long,
        disc: Int = 1,
        number: Int = id.toInt(),
        durationMs: Long = 180_000L,
        album: String = "Kind of Blue",
        artist: String = "Miles Davis",
    ) = Track(
        id = id,
        uri = mockUri,
        title = "Track $id",
        artist = artist,
        albumArtist = artist,
        album = album,
        path = "/music/$album/$id.flac",
        durationMs = durationMs,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = number,
        discNumber = disc,
    )

    private fun fakeAlbum(id: String, tracks: List<Track>, name: String = "Album $id") =
        Album(id = id, name = name, artist = "Miles Davis", tracks = tracks)

    @Test
    fun `albumSectionsForTracks handles single disc short and Side A-B split by duration`() {
        val shortTracks = (1L..3L).map { fakeTrack(it, disc = 1, number = it.toInt()) }
        val shortSections = albumSectionsForTracks(shortTracks)
        assertEquals(3, shortSections.size)
        shortTracks.forEach { t ->
            assertEquals(AlbumSection(disc = 1, side = VinylSide.A, multiDisc = false), shortSections[t.id])
        }

        // First two tracks are long (50% of duration); next two form Side B.
        val splitTracks =
            listOf(
                fakeTrack(1, number = 1, durationMs = 300_000L),
                fakeTrack(2, number = 2, durationMs = 300_000L),
                fakeTrack(3, number = 3, durationMs = 200_000L),
                fakeTrack(4, number = 4, durationMs = 200_000L),
                fakeTrack(5, number = 5, durationMs = 200_000L),
            )
        val splitSections = albumSectionsForTracks(splitTracks)
        assertEquals(VinylSide.A, splitSections[1]?.side)
        assertEquals(VinylSide.A, splitSections[2]?.side)
        assertEquals(VinylSide.B, splitSections[3]?.side)
        assertEquals(VinylSide.B, splitSections[4]?.side)
        assertEquals(VinylSide.B, splitSections[5]?.side)
        assertFalse(splitSections.values.first().multiDisc)
    }

    @Test
    fun `albumSectionsForTracks handles multi-disc short and Side A-B split with zero duration`() {
        val disc1Short = (1L..4L).map { fakeTrack(it, disc = 1, number = it.toInt(), durationMs = 0L) }
        val disc2Long = (5L..10L).map { fakeTrack(it, disc = 2, number = (it - 4).toInt(), durationMs = 0L) }
        val sections = albumSectionsForTracks(disc1Short + disc2Long)

        disc1Short.forEach { t ->
            assertEquals(AlbumSection(disc = 1, side = null, multiDisc = true), sections[t.id])
        }
        // Disc 2 has 6 zero-duration tracks -> midpoint split at index 3 (minPerSide = 3).
        assertEquals(AlbumSection(disc = 2, side = VinylSide.A, multiDisc = true), sections[5L])
        assertEquals(AlbumSection(disc = 2, side = VinylSide.A, multiDisc = true), sections[7L])
        assertEquals(AlbumSection(disc = 2, side = VinylSide.B, multiDisc = true), sections[8L])
        assertEquals(AlbumSection(disc = 2, side = VinylSide.B, multiDisc = true), sections[10L])
    }

    @Test
    fun `buildAlbumQueueRows emits transitions cleanly and keeps duplicate mediaId keys unique`() {
        val tracks = (1L..4L).map { fakeTrack(it, number = it.toInt(), durationMs = 180_000L) }
        val snapshot = tracks.toLibraryUnsafeForTest(albumName = "Kind of Blue")
        val album = snapshot.albums.single()
        assertEquals(4, album.tracks.size)

        // Playing track 2 (Side A), upcoming has track 3 (Side B), track 4 (Side B), and duplicate track 4.
        val upcoming =
            listOf(
                QueueEntry(index = 2, mediaId = "3", title = "T3", artist = "A"),
                QueueEntry(index = 3, mediaId = "4", title = "T4", artist = "A"),
                QueueEntry(index = 4, mediaId = "4", title = "T4", artist = "A"),
            )
        val rows = buildAlbumQueueRows(currentTrack = tracks[1], upcoming = upcoming, library = snapshot)
        assertTrue(rows.first() is AlbumQueueRow.Divider)
        val headDivider = (rows.first() as AlbumQueueRow.Divider).item
        assertEquals(VinylSide.B, headDivider.section.side)
        assertTrue(headDivider.transition)

        val entries = rows.filterIsInstance<AlbumQueueRow.Entry>()
        assertEquals(3, entries.size)
        assertEquals(listOf("3#0", "4#0", "4#1"), entries.map { it.key })

        // Playing track 1 (Side A), track 2 (Side A) first upcoming -> non-transition head divider, then Side B transition.
        val rowsFromOne =
            buildAlbumQueueRows(
                currentTrack = tracks[0],
                upcoming =
                    listOf(
                        QueueEntry(index = 1, mediaId = "2", title = "T2", artist = "A"),
                        QueueEntry(index = 2, mediaId = "3", title = "T3", artist = "A"),
                    ),
                library = snapshot,
            )
        val dividers = rowsFromOne.filterIsInstance<AlbumQueueRow.Divider>().map { it.item }
        assertEquals(2, dividers.size)
        assertEquals(VinylSide.A, dividers[0].section.side)
        assertFalse(dividers[0].transition)
        assertEquals(VinylSide.B, dividers[1].section.side)
        assertTrue(dividers[1].transition)
    }

    @Test
    fun `skip and queue jump guards arm on first tap confirm within window and reset across expiry or direction`() {
        assertEquals(
            SkipGuardDecision.Allow,
            evaluateSkipGuard(albumMode = false, armed = null, requested = GuardedSkip.NEXT, nowMs = 1_000L),
        )

        val first =
            evaluateSkipGuard(albumMode = true, armed = null, requested = GuardedSkip.NEXT, nowMs = 1_000L)
        assertTrue(first is SkipGuardDecision.Arm)
        val armed = (first as SkipGuardDecision.Arm).armed

        // Same direction within window -> Allow.
        assertEquals(
            SkipGuardDecision.Allow,
            evaluateSkipGuard(
                albumMode = true,
                armed = armed,
                requested = GuardedSkip.NEXT,
                nowMs = 1_000L + SKIP_GUARD_WINDOW_MS,
            ),
        )

        // Expired window -> re-arms.
        val expired =
            evaluateSkipGuard(
                albumMode = true,
                armed = armed,
                requested = GuardedSkip.NEXT,
                nowMs = 1_000L + SKIP_GUARD_WINDOW_MS + 1L,
            )
        assertTrue(expired is SkipGuardDecision.Arm)

        // Opposite direction -> re-arms PREVIOUS.
        val opposite =
            evaluateSkipGuard(
                albumMode = true,
                armed = armed,
                requested = GuardedSkip.PREVIOUS,
                nowMs = 1_500L,
            )
        assertTrue(opposite is SkipGuardDecision.Arm)
        assertEquals(GuardedSkip.PREVIOUS, (opposite as SkipGuardDecision.Arm).armed.action)

        // Queue jump guard checks.
        assertTrue(evaluateQueueJumpGuard(albumMode = false, armedIndex = null, armedAtMs = 0L, requestedIndex = 3, nowMs = 100L))
        assertFalse(evaluateQueueJumpGuard(albumMode = true, armedIndex = null, armedAtMs = 0L, requestedIndex = 3, nowMs = 100L))
        assertTrue(evaluateQueueJumpGuard(albumMode = true, armedIndex = 3, armedAtMs = 100L, requestedIndex = 3, nowMs = 2_000L))
        assertFalse(evaluateQueueJumpGuard(albumMode = true, armedIndex = 3, armedAtMs = 100L, requestedIndex = 4, nowMs = 2_000L))
        assertFalse(evaluateQueueJumpGuard(albumMode = true, armedIndex = 3, armedAtMs = 100L, requestedIndex = 3, nowMs = 100L + SKIP_GUARD_WINDOW_MS + 1L))
    }

    @Test
    fun `AlbumRunTracker counts full sequential completion and rejects skipped or mid-album runs`() {
        val tracks = (1L..3L).map { fakeTrack(it, number = it.toInt()) }
        val album = fakeAlbum("a1", tracks, name = "A Love Supreme")
        val otherAlbum = fakeAlbum("a2", listOf(fakeTrack(99L, number = 1, album = "Blue Train")), name = "Blue Train")

        val tracker = AlbumRunTracker()
        // Normal full run: 1 -> 2 -> 3 -> end
        tracker.onTrackStarted(album, reset = true)
        assertNull(tracker.onTrackFinishedNaturally(1L, album, album))
        assertNull(tracker.onTrackFinishedNaturally(2L, album, album))
        val completed = tracker.onTrackFinishedNaturally(3L, album, nextAlbum = null)
        assertNotNull(completed)
        assertEquals("a1", completed?.albumId)

        // Skipping track 2 mid-run must prevent completion at track 3.
        tracker.onTrackStarted(album, reset = true)
        assertNull(tracker.onTrackFinishedNaturally(1L, album, album))
        tracker.onTrackStarted(album, reset = false) // user skipped to track 3 without finishing 2
        assertNull(tracker.onTrackFinishedNaturally(3L, album, nextAlbum = null))

        // Mid-album start at track 2 then finishing 3 fails completion.
        tracker.onTrackStarted(album, reset = true)
        assertNull(tracker.onTrackFinishedNaturally(2L, album, album))
        assertNull(tracker.onTrackFinishedNaturally(3L, album, nextAlbum = null))

        // Single-track album finishes cleanly.
        tracker.onTrackStarted(otherAlbum, reset = true)
        val singleCompleted = tracker.onTrackFinishedNaturally(99L, otherAlbum, nextAlbum = album)
        assertEquals("a2", singleCompleted?.albumId)

        // Repeat-All second pass of the 3-track album counts a second completion.
        assertNull(tracker.onTrackFinishedNaturally(1L, album, album))
        assertNull(tracker.onTrackFinishedNaturally(2L, album, album))
        assertEquals("a1", tracker.onTrackFinishedNaturally(3L, album, album)?.albumId)
        // Third pass requires hearing all 3 again before completing.
        assertNull(tracker.onTrackFinishedNaturally(1L, album, otherAlbum))
    }

    @Test
    fun `mergeAlbumCompletion records first completion and increments subsequent counts`() {
        val first =
            mergeAlbumCompletion(
                existing = emptyMap(),
                albumId = "a1",
                albumName = "Kind of Blue",
                artistName = "Miles Davis",
                completedAtMs = 1_000L,
            )
        assertEquals(1, first["a1"]?.count)
        assertEquals(1_000L, first["a1"]?.lastCompletedAtMs)

        val second =
            mergeAlbumCompletion(
                existing = first,
                albumId = "a1",
                albumName = "Kind of Blue",
                artistName = "Miles Davis",
                completedAtMs = 5_000L,
            )
        assertEquals(2, second["a1"]?.count)
        assertEquals(5_000L, second["a1"]?.lastCompletedAtMs)
    }

    private fun List<Track>.toLibraryUnsafeForTest(albumName: String): LibrarySnapshot {
        val album = Album(id = first().albumKey, name = albumName, artist = first().artist, tracks = this)
        return LibrarySnapshot(tracks = this, albums = listOf(album))
    }
}
