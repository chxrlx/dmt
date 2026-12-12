package dev.jyotiraditya.dmt.domain.model

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class SleeveNoteTest {
    private val mockUri: Uri = mock(Uri::class.java)

    private fun fakeTrack(
        id: Long,
        path: String = "/Music/Test/$id.flac",
        source: SourceMode = SourceMode.LOCAL,
    ) = Track(
        id = id,
        uri = mockUri,
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        path = path,
        durationMs = 180_000L,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = id.toInt(),
        source = source,
    )

    @Test
    fun `albumNoteKey and trackNoteKey remain stable and strictly separated by namespace`() {
        val t1 = fakeTrack(1L, "/Music/A/01.flac")
        val t1Upper = fakeTrack(99L, "/music/a/01.flac")
        assertEquals(trackNoteKey(t1), trackNoteKey(t1Upper))
        assertTrue(trackNoteKey(t1).startsWith("track:"))

        val albumKey = albumNoteKey("a1")
        assertTrue(albumKey.startsWith("album:"))
        assertNotEquals(albumKey, trackNoteKey(t1))
    }

    @Test
    fun `normalizeSleeveNoteBody trims surrounding whitespace and blanks`() {
        assertEquals("Listened on late train", normalizeSleeveNoteBody("  Listened on late train \n "))
        assertEquals("", normalizeSleeveNoteBody("   \n\t  "))
    }

    @Test
    fun `albumHasAnyNote and filterAnnotatedAlbums detect both album and track notes`() {
        val t1 = fakeTrack(1L, "/Music/Alpha/01.flac")
        val t2 = fakeTrack(2L, "/Music/Beta/01.flac")
        val t3 = fakeTrack(3L, "/Music/Gamma/01.flac")

        val alpha = Album(id = "alpha", name = "Alpha", artist = "A", tracks = listOf(t1))
        val beta = Album(id = "beta", name = "Beta", artist = "B", tracks = listOf(t2))
        val gamma = Album(id = "gamma", name = "Gamma", artist = "G", tracks = listOf(t3))

        val keys = setOf(albumNoteKey("alpha"), trackNoteKey(t2))
        assertTrue(albumHasAnyNote(alpha, keys))
        assertTrue(albumHasAnyNote(beta, keys))
        assertFalse(albumHasAnyNote(gamma, keys))

        val filtered = filterAnnotatedAlbums(listOf(alpha, beta, gamma), keys)
        assertEquals(listOf(alpha, beta), filtered)
    }
}
