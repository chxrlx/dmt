package dev.jyotiraditya.dmt.domain.model

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.util.computeShareCardQuoteTextSizePx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class TrackMomentTest {
    private val mockUri: Uri = mock(Uri::class.java)

    private fun fakeTrack(
        id: Long = 10L,
        path: String = "/Music/Test/Song.flac",
        source: SourceMode = SourceMode.LOCAL,
        remoteId: String? = null,
    ) = Track(
        id = id,
        uri = mockUri,
        title = "Song",
        artist = "Artist",
        album = "Album",
        path = path,
        durationMs = 200_000L,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = 1,
        source = source,
        remoteId = remoteId,
    )

    @Test
    fun `trackMemoryKey normalizes local paths falls back to id and namespaces remote items`() {
        assertEquals(
            "path:/music/test/song.flac",
            trackMemoryKey(fakeTrack(id = 1L, path = "/Music/Test/Song.flac")),
        )
        assertEquals(
            "id:42",
            trackMemoryKey(fakeTrack(id = 42L, path = "")),
        )
        assertEquals(
            "jellyfin:jf-99",
            trackMemoryKey(fakeTrack(id = 2L, path = "", source = SourceMode.JELLYFIN, remoteId = "jf-99")),
        )
        assertEquals(
            "subsonic:7",
            trackMemoryKey(fakeTrack(id = 7L, path = "", source = SourceMode.SUBSONIC, remoteId = null)),
        )
    }

    @Test
    fun `normalizeAbLoop clamps bounds swaps inverted B-lt-A and enforces min span`() {
        assertEquals(AbLoopState(), normalizeAbLoop(null, 100L, 5_000L, 60_000L))
        assertEquals(AbLoopState(), normalizeAbLoop("10", null, 5_000L, 60_000L))

        val clampedStart = normalizeAbLoop("10", startMs = -500L, endMs = null, durationMs = 60_000L)
        assertEquals(AbLoopState("10", 0L, null), clampedStart)
        assertTrue(clampedStart.hasStart)
        assertFalse(clampedStart.isActive)

        val swapped = normalizeAbLoop("10", startMs = 45_000L, endMs = 12_000L, durationMs = 60_000L)
        assertEquals(AbLoopState("10", 12_000L, 45_000L), swapped)
        assertTrue(swapped.isActive)

        // Points closer than MIN_AB_LOOP_MS get nudged apart cleanly.
        val nudged = normalizeAbLoop("10", startMs = 10_000L, endMs = 10_150L, durationMs = 60_000L)
        assertEquals(AbLoopState("10", 10_000L, 10_000L + MIN_AB_LOOP_MS), nudged)

        // Track shorter than MIN_AB_LOOP_MS falls back cleanly to start-only instead of empty/invalid span.
        val tinyTrack = normalizeAbLoop("10", startMs = 100L, endMs = 200L, durationMs = 300L)
        assertEquals(AbLoopState("10", 100L, null), tinyTrack)
        assertFalse(tinyTrack.isActive)
    }

    @Test
    fun `shouldWrapAbLoop only fires for matching mediaId at or past endMs`() {
        val loop = AbLoopState(mediaId = "10", startMs = 15_000L, endMs = 30_000L)
        assertFalse(shouldWrapAbLoop(loop, currentMediaId = "11", positionMs = 31_000L))
        assertFalse(shouldWrapAbLoop(loop, currentMediaId = "10", positionMs = 29_999L))
        assertTrue(shouldWrapAbLoop(loop, currentMediaId = "10", positionMs = 30_000L))
        assertTrue(shouldWrapAbLoop(loop, currentMediaId = "10", positionMs = 32_500L))
        assertFalse(shouldWrapAbLoop(AbLoopState("10", 15_000L, null), "10", 20_000L))
    }

    @Test
    fun `nextAbLoopTap cycles off-A-AB-clear and resets on track change`() {
        val a = nextAbLoopTap(AbLoopState(), mediaId = "10", positionMs = 12_000L, durationMs = 180_000L)
        assertEquals(AbLoopState("10", 12_000L, null), a)

        val ab = nextAbLoopTap(a, mediaId = "10", positionMs = 28_000L, durationMs = 180_000L)
        assertEquals(AbLoopState("10", 12_000L, 28_000L), ab)

        val switchedTrack = nextAbLoopTap(a, mediaId = "11", positionMs = 5_000L, durationMs = 180_000L)
        assertEquals(AbLoopState("11", 5_000L, null), switchedTrack)

        val cleared = nextAbLoopTap(ab, mediaId = "10", positionMs = 20_000L, durationMs = 180_000L)
        assertEquals(AbLoopState(), cleared)
    }

    @Test
    fun `computeShareCardQuoteTextSizePx scales cleanly across quote lengths`() {
        assertEquals(72f, computeShareCardQuoteTextSizePx(30), 0.01f)
        assertEquals(60f, computeShareCardQuoteTextSizePx(70), 0.01f)
        assertEquals(50f, computeShareCardQuoteTextSizePx(130), 0.01f)
        assertEquals(42f, computeShareCardQuoteTextSizePx(220), 0.01f)
    }
}
