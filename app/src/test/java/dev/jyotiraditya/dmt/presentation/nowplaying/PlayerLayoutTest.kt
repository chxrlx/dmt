package dev.jyotiraditya.dmt.presentation.nowplaying

import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.hasWordSyncedLyrics
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.liveLyricsPreviewAt
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.resolveStripRun
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.Lyrics
import dev.jyotiraditya.lyrics.TimedText
import dev.jyotiraditya.lyrics.Voice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLayoutTest {

    @Test
    fun `togglePlayerStage opens target from cover, switches directly and toggles active back to cover`() {
        assertEquals(PlayerStage.LYRICS, togglePlayerStage(PlayerStage.COVER, PlayerStage.LYRICS))
        assertEquals(PlayerStage.QUEUE, togglePlayerStage(PlayerStage.COVER, PlayerStage.QUEUE))
        assertEquals(PlayerStage.DETAILS, togglePlayerStage(PlayerStage.COVER, PlayerStage.DETAILS))

        assertEquals(PlayerStage.QUEUE, togglePlayerStage(PlayerStage.LYRICS, PlayerStage.QUEUE))
        assertEquals(PlayerStage.DETAILS, togglePlayerStage(PlayerStage.QUEUE, PlayerStage.DETAILS))

        assertEquals(PlayerStage.COVER, togglePlayerStage(PlayerStage.LYRICS, PlayerStage.LYRICS))
        assertEquals(PlayerStage.COVER, togglePlayerStage(PlayerStage.QUEUE, PlayerStage.QUEUE))
        assertEquals(PlayerStage.COVER, togglePlayerStage(PlayerStage.DETAILS, PlayerStage.DETAILS))
    }

    @Test
    fun `morphingScrimAlpha shields readability only when ambient visuals are active`() {
        assertEquals(0f, morphingScrimAlpha(PlayerStage.COVER, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0f, morphingScrimAlpha(PlayerStage.COVER, hasAmbientVisuals = false), 0.0001f)

        assertEquals(0.56f, morphingScrimAlpha(PlayerStage.LYRICS, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0f, morphingScrimAlpha(PlayerStage.LYRICS, hasAmbientVisuals = false), 0.0001f)

        assertEquals(0.88f, morphingScrimAlpha(PlayerStage.QUEUE, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0.88f, morphingScrimAlpha(PlayerStage.DETAILS, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0f, morphingScrimAlpha(PlayerStage.QUEUE, hasAmbientVisuals = false), 0.0001f)
        assertEquals(0f, morphingScrimAlpha(PlayerStage.DETAILS, hasAmbientVisuals = false), 0.0001f)
    }

    @Test
    fun `morphingSceneActive runs behind cover and lyrics while sheet is visible`() {
        assertFalse(morphingSceneActive(AmbientScene.NONE, sheetProgress = 1f, stage = PlayerStage.COVER))
        assertFalse(morphingSceneActive(AmbientScene.NEBULA, sheetProgress = 0.02f, stage = PlayerStage.COVER))

        assertTrue(morphingSceneActive(AmbientScene.NEBULA, sheetProgress = 1f, stage = PlayerStage.COVER))
        assertTrue(morphingSceneActive(AmbientScene.STORM, sheetProgress = 0.5f, stage = PlayerStage.LYRICS))

        assertFalse(morphingSceneActive(AmbientScene.NEBULA, sheetProgress = 1f, stage = PlayerStage.QUEUE))
        assertFalse(morphingSceneActive(AmbientScene.NEBULA, sheetProgress = 1f, stage = PlayerStage.DETAILS))
    }

    @Test
    fun `hasWordSyncedLyrics detects word timing only when words list is populated`() {
        assertFalse(hasWordSyncedLyrics(null))
        assertFalse(hasWordSyncedLyrics(Lyrics(lines = emptyList(), synced = false)))
        assertFalse(
            hasWordSyncedLyrics(
                Lyrics(
                    lines = listOf(LyricLine(startMs = 0L, endMs = 2000L, text = "Plain line")),
                    synced = true,
                ),
            ),
        )
        assertTrue(
            hasWordSyncedLyrics(
                Lyrics(
                    lines =
                        listOf(
                            LyricLine(
                                startMs = 0L,
                                endMs = 2000L,
                                text = "Word line",
                                words = listOf(LyricWord(startMs = 0L, endMs = 900L, start = 0, end = 4, background = false)),
                            ),
                        ),
                    synced = true,
                ),
            ),
        )
    }

    @Test
    fun `toggleLiveLyricsLevel and toggleLiveLyricsFocus transition cleanly across 3 levels`() {
        assertEquals(
            LiveLyricsLevel.DUO,
            toggleLiveLyricsLevel(LiveLyricsLevel.PREVIEW, LiveLyricsLevel.DUO),
        )
        assertEquals(
            LiveLyricsLevel.PREVIEW,
            toggleLiveLyricsLevel(LiveLyricsLevel.DUO, LiveLyricsLevel.DUO),
        )
        assertEquals(
            LiveLyricsLevel.QUEUE,
            toggleLiveLyricsLevel(LiveLyricsLevel.DUO, LiveLyricsLevel.QUEUE),
        )
        assertEquals(LiveLyricsLevel.FOCUS, toggleLiveLyricsFocus(LiveLyricsLevel.DUO))
        assertEquals(LiveLyricsLevel.DUO, toggleLiveLyricsFocus(LiveLyricsLevel.FOCUS))
    }

    @Test
    fun `liveLyricsScrimAlpha and liveLyricsSceneActive preserve ambient scenes across all 3 levels`() {
        assertEquals(0f, liveLyricsScrimAlpha(LiveLyricsLevel.PREVIEW, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0.56f, liveLyricsScrimAlpha(LiveLyricsLevel.DUO, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0.44f, liveLyricsScrimAlpha(LiveLyricsLevel.FOCUS, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0.88f, liveLyricsScrimAlpha(LiveLyricsLevel.QUEUE, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0f, liveLyricsScrimAlpha(LiveLyricsLevel.FOCUS, hasAmbientVisuals = false), 0.0001f)

        assertTrue(liveLyricsSceneActive(AmbientScene.NEBULA, 1f, LiveLyricsLevel.PREVIEW))
        assertTrue(liveLyricsSceneActive(AmbientScene.NEBULA, 1f, LiveLyricsLevel.DUO))
        assertTrue(liveLyricsSceneActive(AmbientScene.STORM, 1f, LiveLyricsLevel.FOCUS))
        assertFalse(liveLyricsSceneActive(AmbientScene.STORM, 1f, LiveLyricsLevel.QUEUE))
        assertFalse(liveLyricsSceneActive(AmbientScene.STORM, 1f, LiveLyricsLevel.DETAILS))
    }

    @Test
    fun `liveLyricsPreviewAt resolves synced, word-synced, interlude, post-song and unsynced lines`() {
        val empty = liveLyricsPreviewAt(null, 1000L)
        assertNull(empty.primary)
        assertNull(empty.companion)
        assertNull(empty.next)

        val unsynced =
            liveLyricsPreviewAt(
                Lyrics(
                    lines =
                        listOf(
                            LyricLine(LyricLine.UNTIMED, LyricLine.UNTIMED, "First verse"),
                            LyricLine(LyricLine.UNTIMED, LyricLine.UNTIMED, "Second verse"),
                        ),
                    synced = false,
                ),
                positionMs = 0L,
            )
        assertEquals("First verse", unsynced.primary?.text)
        assertEquals("Second verse", unsynced.next)
        assertFalse(unsynced.isSynced)

        val word = LyricWord(startMs = 2000L, endMs = 2800L, start = 0, end = 5, background = false)
        val synced =
            Lyrics(
                lines =
                    listOf(
                        LyricLine(startMs = 2000L, endMs = 4000L, text = "Hello world", words = listOf(word)),
                        LyricLine(startMs = 4100L, endMs = 5000L, text = "", interlude = true),
                        LyricLine(startMs = 8000L, endMs = 10000L, text = "Closing line"),
                    ),
                synced = true,
            )

        val intro = liveLyricsPreviewAt(synced, positionMs = 500L)
        assertNull(intro.primary)
        assertEquals("Hello world", intro.next)
        assertTrue(intro.isWordSynced)

        val active = liveLyricsPreviewAt(synced, positionMs = 2500L)
        assertEquals("Hello world", active.primary?.text)
        assertNull(active.companion)
        assertEquals("Closing line", active.next)

        val gapBreak = liveLyricsPreviewAt(synced, positionMs = 4800L)
        assertNull(gapBreak.primary)
        assertEquals("Closing line", gapBreak.next)

        val outro = liveLyricsPreviewAt(synced, positionMs = 12000L)
        assertEquals("Closing line", outro.primary?.text)
        assertNull(outro.next)
    }

    @Test
    fun `liveLyricsPreviewAt keeps primary steady while overlapping backing vocals or duets sing simultaneously`() {
        val bgWord = LyricWord(startMs = 2000L, endMs = 2800L, start = 0, end = 6, background = true)
        val leadWord = LyricWord(startMs = 1000L, endMs = 2000L, start = 0, end = 10, background = false)
        val multiVoiceLyrics =
            Lyrics(
                lines =
                    listOf(
                        LyricLine(
                            startMs = 1000L,
                            endMs = 4500L,
                            text = "Main chorus stays steady",
                            words = listOf(leadWord),
                            singer = 0,
                            voice = Voice.PRIMARY,
                        ),
                        LyricLine(
                            startMs = 2000L,
                            endMs = 3000L,
                            text = "(yeah!)",
                            words = listOf(bgWord),
                            singer = 0,
                            voice = Voice.PRIMARY,
                        ),
                        LyricLine(
                            startMs = 5000L,
                            endMs = 8000L,
                            text = "Singer one opens",
                            singer = 0,
                            voice = Voice.PRIMARY,
                        ),
                        LyricLine(
                            startMs = 6000L,
                            endMs = 9500L,
                            text = "Singer two answers",
                            singer = 1,
                            voice = Voice.SECONDARY,
                        ),
                    ),
                synced = true,
            )

        // Before [bg:] enters, next points past backing line to Singer one opens.
        val soloBeforeBg = liveLyricsPreviewAt(multiVoiceLyrics, positionMs = 1500L)
        assertEquals("Main chorus stays steady", soloBeforeBg.primary?.text)
        assertNull(soloBeforeBg.companion)
        assertEquals("Singer one opens", soloBeforeBg.next)

        // During overlap, Main chorus remains primary while (yeah!) appears simultaneously as backing.
        val duringBgOverlap = liveLyricsPreviewAt(multiVoiceLyrics, positionMs = 2400L)
        assertEquals("Main chorus stays steady", duringBgOverlap.primary?.text)
        assertEquals("(yeah!)", duringBgOverlap.companion?.text)
        assertTrue(duringBgOverlap.companion?.isBacking == true)

        // After [bg:] ends, Main chorus finishes cleanly on primary without flicker.
        val afterBgOverlap = liveLyricsPreviewAt(multiVoiceLyrics, positionMs = 3500L)
        assertEquals("Main chorus stays steady", afterBgOverlap.primary?.text)
        assertNull(afterBgOverlap.companion)

        // Simultaneous duet: Singer 0 on top, Singer 1 simultaneously below, then Singer 1 promotes.
        val duetOverlap = liveLyricsPreviewAt(multiVoiceLyrics, positionMs = 6500L)
        assertEquals("Singer one opens", duetOverlap.primary?.text)
        assertEquals("Singer two answers", duetOverlap.companion?.text)
        assertEquals(Voice.SECONDARY, duetOverlap.companion?.voice)
        assertFalse(duetOverlap.companion?.isBacking == true)

        val duetSoloEnd = liveLyricsPreviewAt(multiVoiceLyrics, positionMs = 8500L)
        assertEquals("Singer two answers", duetSoloEnd.primary?.text)
        assertNull(duetSoloEnd.companion)
    }

    @Test
    fun `liveLyricsPreviewAt extracts inline TTML backing run as companion during its window`() {
        val inlineLyrics =
            Lyrics(
                lines =
                    listOf(
                        LyricLine(
                            startMs = 1000L,
                            endMs = 5000L,
                            text = "Hold on (right now)",
                            words =
                                listOf(
                                    LyricWord(1000L, 1800L, start = 0, end = 4, background = false),
                                    LyricWord(1800L, 2500L, start = 5, end = 7, background = false),
                                    LyricWord(3000L, 4200L, start = 8, end = 19, background = true),
                                ),
                        ),
                    ),
                synced = true,
            )

        val leadOnly = liveLyricsPreviewAt(inlineLyrics, positionMs = 1400L)
        assertEquals("Hold on", leadOnly.primary?.text)
        assertNull(leadOnly.companion)

        val withInlineBg = liveLyricsPreviewAt(inlineLyrics, positionMs = 3400L)
        assertEquals("Hold on", withInlineBg.primary?.text)
        assertEquals("(right now)", withInlineBg.companion?.text)
        assertTrue(withInlineBg.companion?.isBacking == true)
    }

    @Test
    fun `modular helpers compute directional horizontal slide, scrim alpha and active ambient scenes`() {
        assertEquals(1, modularSlideDirection(PlayerStage.COVER, PlayerStage.LYRICS))
        assertEquals(1, modularSlideDirection(PlayerStage.LYRICS, PlayerStage.QUEUE))
        assertEquals(-1, modularSlideDirection(PlayerStage.QUEUE, PlayerStage.COVER))
        assertEquals(-1, modularSlideDirection(PlayerStage.DETAILS, PlayerStage.LYRICS))

        assertEquals(0f, modularScrimAlpha(PlayerStage.COVER, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0.56f, modularScrimAlpha(PlayerStage.LYRICS, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0.88f, modularScrimAlpha(PlayerStage.QUEUE, hasAmbientVisuals = true), 0.0001f)
        assertEquals(0f, modularScrimAlpha(PlayerStage.DETAILS, hasAmbientVisuals = false), 0.0001f)

        assertTrue(modularSceneActive(AmbientScene.NEBULA, 1f, PlayerStage.COVER))
        assertTrue(modularSceneActive(AmbientScene.STORM, 0.5f, PlayerStage.LYRICS))
        assertFalse(modularSceneActive(AmbientScene.STORM, 1f, PlayerStage.QUEUE))
        assertFalse(modularSceneActive(AmbientScene.STORM, 1f, PlayerStage.DETAILS))
    }

    @Test
    fun `resolveStripRun separates backing vocals and preserves word timing under romanization`() {
        val mixedLine =
            LyricLine(
                startMs = 1000L,
                endMs = 3000L,
                text = "Lead line (ooh)",
                words =
                    listOf(
                        LyricWord(startMs = 1000L, endMs = 1500L, start = 0, end = 4, background = false),
                        LyricWord(startMs = 1500L, endMs = 2000L, start = 5, end = 9, background = false),
                        LyricWord(startMs = 2100L, endMs = 2900L, start = 10, end = 15, background = true),
                    ),
            )

        val leadRun = resolveStripRun(mixedLine, romanized = true)
        assertEquals("Lead line", leadRun.text)
        assertFalse(leadRun.background)
        assertEquals(2, leadRun.words.size)

        val romanizedLine =
            LyricLine(
                startMs = 4000L,
                endMs = 6000L,
                text = "안녕",
                words = listOf(LyricWord(startMs = 4000L, endMs = 5800L, start = 0, end = 2, background = false)),
                transliteration =
                    TimedText(
                        text = "Annyeong",
                        words = listOf(LyricWord(startMs = 4000L, endMs = 5800L, start = 0, end = 8, background = false)),
                    ),
            )
        val romRun = resolveStripRun(romanizedLine, romanized = true)
        assertEquals("Annyeong", romRun.text)
        assertEquals(1, romRun.words.size)
        assertEquals(0, romRun.words.first().start)
        assertEquals(8, romRun.words.first().end)
    }

    @Test
    fun `playPauseMorphPolygons and morphingPlay dimensions match play, mid-morph and pause states`() {
        val (playLeft, playRight) = playPauseMorphPolygons(-0.5f)
        assertEquals(0.22f, playLeft[0].first, 0.0001f)
        assertEquals(0.14f, playLeft[0].second, 0.0001f)
        assertEquals(0.86f, playRight[1].first, 0.0001f)
        assertEquals(0.50f, playRight[1].second, 0.0001f)

        val (pauseLeft, pauseRight) = playPauseMorphPolygons(1.5f)
        assertEquals(0.20f, pauseLeft[0].first, 0.0001f)
        assertEquals(0.42f, pauseLeft[1].first, 0.0001f)
        assertEquals(0.58f, pauseRight[0].first, 0.0001f)
        assertEquals(0.80f, pauseRight[1].first, 0.0001f)
        assertEquals(0.16f, pauseRight[0].second, 0.0001f)
        assertEquals(0.84f, pauseRight[2].second, 0.0001f)

        val (midLeft, midRight) = playPauseMorphPolygons(0.5f)
        assertEquals(0.21f, midLeft[0].first, 0.0001f)
        assertEquals(0.56f, midRight[0].first, 0.0001f)

        assertEquals(92f, morphingPlayWidthDp(playing = true, compact = false), 0.0001f)
        assertEquals(64f, morphingPlayWidthDp(playing = false, compact = false), 0.0001f)
        assertEquals(64f, morphingPlayWidthDp(playing = true, compact = true), 0.0001f)
        assertEquals(46f, morphingPlayWidthDp(playing = false, compact = true), 0.0001f)

        assertEquals(30f, morphingPlayCornerDp(playing = true, compact = false), 0.0001f)
        assertEquals(18f, morphingPlayCornerDp(playing = false, compact = false), 0.0001f)
        assertEquals(22f, morphingPlayCornerDp(playing = true, compact = true), 0.0001f)
        assertEquals(12f, morphingPlayCornerDp(playing = false, compact = true), 0.0001f)
    }
}
