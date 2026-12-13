package dev.jyotiraditya.dmt.presentation.library

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class EditorialCollectionDetailTest {
    private val mockUri: Uri = mock(Uri::class.java)

    private fun fakeTrack(
        id: Long,
        disc: Int = 1,
        album: String = "Album A",
        artist: String = "Artist A",
    ) = Track(
        id = id,
        uri = mockUri,
        title = "Track $id",
        artist = artist,
        albumArtist = artist,
        album = album,
        path = "/music/$album/$id.flac",
        durationMs = 180_000L,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = id.toInt(),
        discNumber = disc,
    )

    @Test
    fun `distinctCoverSeeds deduplicates by album and artist up to limit`() {
        val tracks =
            listOf(
                fakeTrack(1L, album = "First", artist = "A"),
                fakeTrack(2L, album = "First", artist = "a"),
                fakeTrack(3L, album = "Second", artist = "A"),
                fakeTrack(4L, album = "Third", artist = "B"),
                fakeTrack(5L, album = "Fourth", artist = "C"),
                fakeTrack(6L, album = "Fifth", artist = "D"),
            )
        val seeds = distinctCoverSeeds(tracks, limit = 4)
        assertEquals(listOf(1L, 3L, 4L, 5L), seeds.map { it.id })
        assertTrue(distinctCoverSeeds(emptyList()).isEmpty())
    }

    @Test
    fun `hasMultipleDiscs detects single-disc vs multi-disc albums`() {
        val singleDisc = listOf(fakeTrack(1L, disc = 1), fakeTrack(2L, disc = 0))
        assertFalse(hasMultipleDiscs(singleDisc))

        val multiDisc = listOf(fakeTrack(1L, disc = 1), fakeTrack(2L, disc = 2))
        assertTrue(hasMultipleDiscs(multiDisc))
    }
}
