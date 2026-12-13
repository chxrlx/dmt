package dev.jyotiraditya.dmt.presentation.nowplaying

import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LiveLyricsPreview
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LiveVocalLine
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.Voice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MiniPlayerLogicTest {
    @Test
    fun `dampedMiniDragPx is zero at rest, symmetric, bounded and stiffer when cannot commit`() {
        val maxVisual = 120f
        assertEquals(0f, dampedMiniDragPx(0f, maxVisual, canCommit = true), 0.0001f)
        assertEquals(0f, dampedMiniDragPx(50f, 0f, canCommit = true), 0.0001f)

        val right = dampedMiniDragPx(90f, maxVisual, canCommit = true)
        val left = dampedMiniDragPx(-90f, maxVisual, canCommit = true)
        assertEquals(right, -left, 0.0001f)
        assertTrue(right > 0f && right < maxVisual)

        val extreme = dampedMiniDragPx(10_000f, maxVisual, canCommit = true)
        assertTrue(extreme <= maxVisual)

        val blocked = abs(dampedMiniDragPx(160f, maxVisual, canCommit = false))
        val allowed = abs(dampedMiniDragPx(160f, maxVisual, canCommit = true))
        assertTrue(blocked < allowed)
    }

    @Test
    fun `resolveMiniSubtitle prioritizes fault, then synced lyric with voice flag and timings, then artist`() {
        val sampleWords = listOf(LyricWord(1000L, 2000L, 0, 8, background = false))
        val syncedPrimary =
            LiveLyricsPreview(
                primary =
                    LiveVocalLine(
                        text = "  Midnight rain on glass  ",
                        words = sampleWords,
                        singer = 0,
                        voice = Voice.PRIMARY,
                        isBacking = false,
                        startMs = 1000L,
                        endMs = 4000L,
                    ),
                companion = null,
                next = null,
                isSynced = true,
                isWordSynced = true,
            )

        assertEquals(
            MiniSubtitle.Fault("Decoder error"),
            resolveMiniSubtitle("Decoder error", "Artist", syncedPrimary, liveLyricsEnabled = true),
        )

        val primarySub =
            resolveMiniSubtitle(null, "Artist", syncedPrimary, liveLyricsEnabled = true)
        assertTrue(primarySub is MiniSubtitle.LiveLyric)
        primarySub as MiniSubtitle.LiveLyric
        assertEquals("Midnight rain on glass", primarySub.text)
        assertFalse(primarySub.secondaryVoice)
        assertEquals(sampleWords, primarySub.words)
        assertEquals(1000L, primarySub.startMs)
        assertEquals(4000L, primarySub.endMs)

        val secondaryPreview =
            syncedPrimary.copy(
                primary = syncedPrimary.primary!!.copy(voice = Voice.SECONDARY),
            )
        val secondarySub =
            resolveMiniSubtitle(null, "Artist", secondaryPreview, liveLyricsEnabled = true)
        assertTrue((secondarySub as MiniSubtitle.LiveLyric).secondaryVoice)

        val backingPreview =
            syncedPrimary.copy(
                primary = syncedPrimary.primary.copy(voice = Voice.PRIMARY, isBacking = true),
            )
        val backingSub =
            resolveMiniSubtitle(null, "Artist", backingPreview, liveLyricsEnabled = true)
        assertTrue((backingSub as MiniSubtitle.LiveLyric).secondaryVoice)
    }

    @Test
    fun `resolveMiniSubtitle falls back to artist when disabled, unsynced, null or blank`() {
        val synced =
            LiveLyricsPreview(
                primary =
                    LiveVocalLine(
                        text = "Hello",
                        words = emptyList(),
                        singer = 0,
                        voice = Voice.PRIMARY,
                        isBacking = false,
                        startMs = 0L,
                        endMs = 2000L,
                    ),
                companion = null,
                next = null,
                isSynced = true,
                isWordSynced = false,
            )

        assertEquals(
            MiniSubtitle.Artist("My Artist"),
            resolveMiniSubtitle(null, "My Artist", synced, liveLyricsEnabled = false),
        )
        assertEquals(
            MiniSubtitle.Artist("My Artist"),
            resolveMiniSubtitle(null, "My Artist", synced.copy(isSynced = false), liveLyricsEnabled = true),
        )
        assertEquals(
            MiniSubtitle.Artist("My Artist"),
            resolveMiniSubtitle(null, "My Artist", null, liveLyricsEnabled = true),
        )
        assertEquals(
            MiniSubtitle.Artist("My Artist"),
            resolveMiniSubtitle(
                null,
                "My Artist",
                synced.copy(primary = synced.primary!!.copy(text = "   ")),
                liveLyricsEnabled = true,
            ),
        )
    }

    @Test
    fun `miniPlayCornerDp morphs between circular playing badge and soft rounded paused square`() {
        assertEquals(22f, miniPlayCornerDp(playing = true), 0.0001f)
        assertEquals(13f, miniPlayCornerDp(playing = false), 0.0001f)
        assertTrue(miniPlayCornerDp(playing = true) > miniPlayCornerDp(playing = false))
    }

    @Test
    fun `miniLyricScrollOffsetPx returns zero when verse fits viewport and tracks active word on long verses`() {
        // Fits inside 2-line viewport -> no scroll needed.
        assertEquals(
            0f,
            miniLyricScrollOffsetPx(
                totalTextHeightPx = 64f,
                viewportHeightPx = 64f,
                lineTopPx = 32f,
                lineBottomPx = 64f,
                verseProgress = 0.8f,
            ),
            0.0001f,
        )

        // 4-line rap verse (128px height) inside 2-line viewport (64px) -> maxScroll = 64px.
        // Line 1 (0..32px) stays clamped at top 0px.
        assertEquals(
            0f,
            miniLyricScrollOffsetPx(
                totalTextHeightPx = 128f,
                viewportHeightPx = 64f,
                lineTopPx = 0f,
                lineBottomPx = 32f,
                verseProgress = 0f,
            ),
            0.0001f,
        )
        // Line 2 (32..64px, center 48px) centers inside 64px viewport -> 48 - 32 = 16px.
        assertEquals(
            16f,
            miniLyricScrollOffsetPx(
                totalTextHeightPx = 128f,
                viewportHeightPx = 64f,
                lineTopPx = 32f,
                lineBottomPx = 64f,
                verseProgress = 0.4f,
            ),
            0.0001f,
        )
        // Line 4 (96..128px) clamps cleanly to maxScroll = 64px.
        assertEquals(
            64f,
            miniLyricScrollOffsetPx(
                totalTextHeightPx = 128f,
                viewportHeightPx = 64f,
                lineTopPx = 96f,
                lineBottomPx = 128f,
                verseProgress = 0.9f,
            ),
            0.0001f,
        )

        // Line-synced fallback pans progressively from 0 to maxScroll across verseProgress.
        assertEquals(
            0f,
            miniLyricScrollOffsetPx(
                totalTextHeightPx = 128f,
                viewportHeightPx = 64f,
                lineTopPx = null,
                lineBottomPx = null,
                verseProgress = 0.10f,
            ),
            0.0001f,
        )
        assertEquals(
            64f,
            miniLyricScrollOffsetPx(
                totalTextHeightPx = 128f,
                viewportHeightPx = 64f,
                lineTopPx = null,
                lineBottomPx = null,
                verseProgress = 0.95f,
            ),
            0.0001f,
        )
    }
}
