package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StanzaLoopTest {

    private fun line(
        startMs: Long,
        endMs: Long = 0L,
        text: String = "Line $startMs",
        interlude: Boolean = false,
        words: List<LyricWord> = emptyList(),
    ) = LyricLine(
        startMs = startMs,
        endMs = endMs,
        text = text,
        interlude = interlude,
        words = words,
    )

    @Test
    fun `effectiveLyricLineEndMs handles explicit, word, lrc fallback and track duration`() {
        val lines =
            listOf(
                line(1_000L, endMs = 3_500L, text = "Explicit"),
                line(
                    4_000L,
                    endMs = 0L,
                    text = "Words",
                    words = listOf(LyricWord(startMs = 4_000L, endMs = 6_800L, start = 0, end = 5, background = false)),
                ),
                line(7_000L, endMs = 0L, text = "Standard LRC"),
                line(11_000L, endMs = 0L, text = "Last line"),
            )

        assertEquals(3_500L, effectiveLyricLineEndMs(lines, 0, durationMs = 20_000L))
        assertEquals(6_800L, effectiveLyricLineEndMs(lines, 1, durationMs = 20_000L))
        assertEquals(11_000L, effectiveLyricLineEndMs(lines, 2, durationMs = 20_000L))
        assertEquals(20_000L, effectiveLyricLineEndMs(lines, 3, durationMs = 20_000L))
    }

    @Test
    fun `extendStanzaRange extends forward, backward, and caps at maxVerses while skipping interludes`() {
        val lines =
            listOf(
                line(1_000L, 2_000L),
                line(2_000L, 3_000L),
                line(3_000L, 4_000L, interlude = true, text = ""),
                line(4_000L, 5_000L),
                line(5_000L, 6_000L),
                line(6_000L, 7_000L),
                line(7_000L, 8_000L),
                line(8_000L, 9_000L),
                line(9_000L, 10_000L),
                line(10_000L, 11_000L),
                line(11_000L, 12_000L),
            )

        val anchor = StanzaRange(anchorIndex = 4, startIndex = 4, endIndex = 4)
        val forwardChorus = extendStanzaRange(lines, anchor, tappedIndex = 7, maxVerses = 8)
        assertEquals(StanzaRange(4, 4, 7), forwardChorus)

        val backward = extendStanzaRange(lines, anchor, tappedIndex = 0, maxVerses = 8)
        assertEquals(StanzaRange(4, 0, 4), backward)

        val capped =
            extendStanzaRange(
                lines = lines,
                current = StanzaRange(anchorIndex = 0, startIndex = 0, endIndex = 0),
                tappedIndex = 10,
                maxVerses = MAX_STANZA_LOOP_VERSES,
            )
        // Line at index 2 is an interlude, so 8 singable lines reach index 8.
        assertEquals(StanzaRange(0, 0, 8), capped)
    }

    @Test
    fun `stanzaLoopForRange shifts boundaries by offsetMs and highlights matching verses`() {
        val lines =
            listOf(
                line(5_000L, 8_000L, text = "Verse 1"),
                line(8_000L, 11_000L, text = "Verse 2"),
                line(11_000L, 14_000L, text = "Verse 3"),
                line(14_000L, 17_000L, text = "Verse 4"),
            )

        val loop =
            stanzaLoopForRange(
                lines = lines,
                startIndex = 1,
                endIndex = 2,
                mediaId = "track-1",
                offsetMs = 400L,
                durationMs = 60_000L,
            )
        assertNotNull(loop)
        assertEquals(8_400L, loop?.startMs)
        assertEquals(14_400L, loop?.endMs)

        assertFalse(isLyricLineInAbLoop(lines, 0, checkNotNull(loop), "track-1", 400L, 60_000L))
        assertTrue(isLyricLineInAbLoop(lines, 1, loop, "track-1", 400L, 60_000L))
        assertTrue(isLyricLineInAbLoop(lines, 2, loop, "track-1", 400L, 60_000L))
        assertFalse(isLyricLineInAbLoop(lines, 3, loop, "track-1", 400L, 60_000L))
        assertEquals(2, countLoopedVerses(lines, loop, "track-1", 400L, 60_000L))
        assertEquals(0, countLoopedVerses(lines, loop, "track-2", 400L, 60_000L))

        assertNull(stanzaLoopForRange(emptyList(), 0, 0, "track-1", 0L, 60_000L))
    }
}
