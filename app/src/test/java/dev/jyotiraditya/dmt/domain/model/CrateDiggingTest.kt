package dev.jyotiraditya.dmt.domain.model

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import kotlin.random.Random

class CrateDiggingTest {
    private fun fakeTrack(
        id: Long,
        disc: Int = 1,
        number: Int = id.toInt(),
        title: String = "Track $id",
    ) = Track(
        id = id,
        uri = mock(Uri::class.java),
        title = title,
        artist = "Artist",
        album = "Album",
        path = "/music/$id.flac",
        durationMs = 180_000L,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = number,
        discNumber = disc,
    )

    private fun fakeAlbum(id: String, tracks: List<Track>) =
        Album(id = id, name = "Album $id", artist = "Artist $id", tracks = tracks)

    @Test
    fun `pickCrateAlbums avoids excluded ids first and tops up only when necessary`() {
        assertTrue(pickCrateAlbums(emptyList(), emptyMap()).isEmpty())

        val albums = (1..7).map { i -> fakeAlbum("a$i", listOf(fakeTrack(i.toLong()))) }
        val excluded = setOf("a1", "a2", "a3")
        val picked = pickCrateAlbums(albums, emptyMap(), count = 4, excludeIds = excluded, random = Random(12))
        assertEquals(4, picked.size)
        assertEquals(4, picked.map { it.id }.toSet().size)
        assertTrue(picked.none { it.id in excluded })

        // When fewer than count fresh albums exist, top up from excluded without duplicates.
        val small = (1..4).map { i -> fakeAlbum("s$i", listOf(fakeTrack(i.toLong()))) }
        val toppedUp = pickCrateAlbums(small, emptyMap(), count = 4, excludeIds = setOf("s1", "s2"), random = Random(3))
        assertEquals(4, toppedUp.size)
        assertEquals(setOf("s1", "s2", "s3", "s4"), toppedUp.map { it.id }.toSet())
    }

    @Test
    fun `pickCrateAlbums strongly favours unheard albums over heavily played ones`() {
        val unheard = fakeAlbum("unheard", listOf(fakeTrack(1L)))
        val overplayed = fakeAlbum("overplayed", listOf(fakeTrack(2L)))
        val counts = mapOf(2L to 60)

        var unheardFirst = 0
        val rng = Random(42)
        repeat(100) {
            val batch = pickCrateAlbums(listOf(unheard, overplayed), counts, count = 1, random = rng)
            if (batch.single().id == "unheard") unheardFirst++
        }
        assertTrue("Expected unheard album picked majority of times ($unheardFirst/100)", unheardFirst >= 85)
    }

    @Test
    fun `albumTracksInOrder sorts multi-disc tracks cleanly from disc 1 track 1`() {
        val t1 = fakeTrack(10L, disc = 2, number = 1, title = "D2 T1")
        val t2 = fakeTrack(11L, disc = 1, number = 3, title = "D1 T3")
        val t3 = fakeTrack(12L, disc = 1, number = 1, title = "D1 T1")
        val album = fakeAlbum("box", listOf(t1, t2, t3))

        assertEquals(listOf(12L, 11L, 10L), albumTracksInOrder(album).map { it.id })
        assertEquals(8, albumPlayCount(album, mapOf(10L to 5, 12L to 3)))
    }
}
