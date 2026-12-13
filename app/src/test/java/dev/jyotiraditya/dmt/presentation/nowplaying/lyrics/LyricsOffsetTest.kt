package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.repository.LyricsOffsetRepository
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsOffsetDao
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsOffsetEntity
import dev.jyotiraditya.dmt.domain.model.LYRICS_OFFSET_MAX_MS
import dev.jyotiraditya.dmt.domain.model.LYRICS_OFFSET_MIN_MS
import dev.jyotiraditya.dmt.domain.model.clampLyricsOffsetMs
import dev.jyotiraditya.dmt.domain.model.effectiveLyricPositionMs
import dev.jyotiraditya.dmt.domain.model.formatLyricsOffsetMs
import dev.jyotiraditya.dmt.domain.model.playbackMsForLyricMs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.Mockito.mock

class LyricsOffsetTest {

    private val mockUri: Uri = mock(Uri::class.java)

    private fun testTrack(id: Long, path: String) = Track(
        id = id,
        uri = mockUri,
        title = "Track $id",
        artist = "Artist",
        albumArtist = "Artist",
        album = "Album",
        path = path,
        durationMs = 200_000L,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = id.toInt(),
        discNumber = 1,
    )

    @Test
    fun `clampLyricsOffsetMs bounds within 15 seconds`() {
        assertEquals(LYRICS_OFFSET_MIN_MS, clampLyricsOffsetMs(-25_000L))
        assertEquals(LYRICS_OFFSET_MAX_MS, clampLyricsOffsetMs(30_000L))
        assertEquals(-400L, clampLyricsOffsetMs(-400L))
        assertEquals(0L, clampLyricsOffsetMs(0L))
    }

    @Test
    fun `effectiveLyricPositionMs delays on positive offset and advances on negative offset`() {
        assertEquals(10_080L, effectiveLyricPositionMs(playbackMs = 10_000L, offsetMs = 0L, leadMs = 80L))
        assertEquals(9_780L, effectiveLyricPositionMs(playbackMs = 10_000L, offsetMs = 300L, leadMs = 80L))
        assertEquals(10_580L, effectiveLyricPositionMs(playbackMs = 10_000L, offsetMs = -500L, leadMs = 80L))
        assertEquals(0L, effectiveLyricPositionMs(playbackMs = 200L, offsetMs = 5_000L, leadMs = 80L))
    }

    @Test
    fun `playbackMsForLyricMs shifts seek targets and clamps within track duration`() {
        assertEquals(12_300L, playbackMsForLyricMs(lyricMs = 12_000L, offsetMs = 300L, durationMs = 180_000L))
        assertEquals(11_500L, playbackMsForLyricMs(lyricMs = 12_000L, offsetMs = -500L, durationMs = 180_000L))
        assertEquals(0L, playbackMsForLyricMs(lyricMs = 200L, offsetMs = -500L, durationMs = 180_000L))
        assertEquals(180_000L, playbackMsForLyricMs(lyricMs = 179_800L, offsetMs = 500L, durationMs = 180_000L))
    }

    @Test
    fun `formatLyricsOffsetMs uses explicit typographic signs`() {
        assertEquals("0 ms", formatLyricsOffsetMs(0L))
        assertEquals("+300 ms", formatLyricsOffsetMs(300L))
        assertEquals("−500 ms", formatLyricsOffsetMs(-500L))
    }

    @Test
    fun `repository stores, nudges, isolates per track, and deletes zero offsets`() = runBlocking {
        val dao = FakeLyricsOffsetDao()
        val repo = LyricsOffsetRepository(dao)
        val trackA = testTrack(1L, "/music/Album/01.flac")
        val trackB = testTrack(2L, "/music/Album/02.flac")

        assertEquals(0L, repo.offsetForTrack(trackA).first())

        val afterFirst = repo.nudgeOffset(trackA, currentOffsetMs = 0L, deltaMs = 300L, nowMs = 100L)
        assertEquals(300L, afterFirst)
        assertEquals(300L, repo.offsetForTrack(trackA).first())
        assertEquals(0L, repo.offsetForTrack(trackB).first())

        val clamped = repo.nudgeOffset(trackA, currentOffsetMs = 14_800L, deltaMs = 500L, nowMs = 200L)
        assertEquals(LYRICS_OFFSET_MAX_MS, clamped)
        assertEquals(LYRICS_OFFSET_MAX_MS, repo.offsetForTrack(trackA).first())

        val zeroed = repo.setOffset(trackA, offsetMs = 0L, nowMs = 300L)
        assertEquals(0L, zeroed)
        assertNull(dao.observeByTrackKey("path:/music/album/01.flac").first())

        repo.setOffset(trackB, offsetMs = -400L, nowMs = 400L)
        assertEquals(-400L, repo.offsetForTrack(trackB).first())
        repo.resetOffset(trackB)
        assertEquals(0L, repo.offsetForTrack(trackB).first())
    }

    private class FakeLyricsOffsetDao : LyricsOffsetDao {
        private val store = MutableStateFlow<Map<String, LyricsOffsetEntity>>(emptyMap())

        override fun observeByTrackKey(trackKey: String): Flow<LyricsOffsetEntity?> =
            store.map { it[trackKey] }

        override suspend fun upsert(entity: LyricsOffsetEntity) {
            store.value = store.value + (entity.trackKey to entity)
        }

        override suspend fun deleteByTrackKey(trackKey: String) {
            store.value = store.value - trackKey
        }
    }
}
