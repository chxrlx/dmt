package dev.jyotiraditya.dmt.domain.model

import android.net.Uri
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.data.repository.LyricsTranslationRepository
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsTranslationDao
import dev.jyotiraditya.dmt.data.source.local.memory.LyricsTranslationEntity
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.liveLyricsPreviewAt
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.resolveLyricDisplay
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.Lyrics
import dev.jyotiraditya.lyrics.TimedText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class LyricsTranslationTest {

    private val mockUri: Uri = mock(Uri::class.java)

    private fun testTrack(id: Long, path: String) = Track(
        id = id,
        uri = mockUri,
        title = "Track $id",
        artist = "Artist",
        albumArtist = "Artist",
        album = "Album",
        path = path,
        durationMs = 210_000L,
        mime = "audio/flac",
        bitrate = 0,
        size = 0L,
        trackNumber = id.toInt(),
        discNumber = 1,
    )

    @Test
    fun `mergeTranslationLyrics pairs synced lines within window and ignores identical or distant lines`() {
        val primary =
            Lyrics(
                synced = true,
                lines =
                    listOf(
                        LyricLine(startMs = 2_000L, endMs = 5_000L, text = "夢を見る"),
                        LyricLine(startMs = 6_000L, endMs = 9_000L, text = "光の中"),
                        LyricLine(startMs = 10_000L, endMs = 12_000L, text = "", interlude = true),
                        LyricLine(startMs = 15_000L, endMs = 18_000L, text = "遠くまで"),
                    ),
            )
        val secondary =
            Lyrics(
                synced = true,
                lines =
                    listOf(
                        LyricLine(startMs = 2_350L, endMs = 5_000L, text = "Soñando despierto"),
                        LyricLine(startMs = 6_000L, endMs = 9_000L, text = "光の中"),
                        LyricLine(startMs = 22_000L, endMs = 25_000L, text = "Muy lejano"),
                    ),
            )

        val merged = mergeTranslationLyrics(primary, secondary)

        assertEquals(listOf("Soñando despierto"), merged.lines[0].translation.map { it.text })
        assertTrue(merged.lines[1].translation.isEmpty())
        assertTrue(merged.lines[2].translation.isEmpty())
        assertTrue(merged.lines[3].translation.isEmpty())
        assertTrue(merged.hasTranslationOrTransliteration())
    }

    @Test
    fun `mergeTranslationLyrics pairs unsynced lines sequentially`() {
        val primary =
            Lyrics(
                synced = false,
                lines =
                    listOf(
                        LyricLine(-1L, -1L, text = "Line A"),
                        LyricLine(-1L, -1L, text = "Line B"),
                    ),
            )
        val secondary =
            Lyrics(
                synced = false,
                lines =
                    listOf(
                        LyricLine(-1L, -1L, text = "Línea A"),
                        LyricLine(-1L, -1L, text = "Línea B"),
                    ),
            )

        val merged = mergeTranslationLyrics(primary, secondary)

        assertEquals("Línea A", merged.lines[0].translation.first().text)
        assertEquals("Línea B", merged.lines[1].translation.first().text)
    }

    @Test
    fun `resolveLyricDisplay handles all four reading modes and preserves word timings`() {
        val origWords = listOf(LyricWord(1_000L, 2_000L, 0, 2, background = false))
        val romWords = listOf(LyricWord(1_000L, 2_000L, 0, 4, background = false))
        val trWords = listOf(LyricWord(1_000L, 2_000L, 0, 5, background = false))
        val line =
            LyricLine(
                startMs = 1_000L,
                endMs = 3_000L,
                text = "光る",
                words = origWords,
                transliteration = TimedText("hikaru", words = romWords),
                translation =
                    listOf(
                        TimedText("shining", words = trWords, lang = "en"),
                        TimedText("brillando", words = trWords, lang = "es"),
                    ),
            )

        val original = resolveLyricDisplay(line, LyricsReadingMode.ORIGINAL, romanizedFallback = false, deviceLang = "es")
        assertEquals("光る", original.mainRuns.single().text)
        assertEquals(origWords, original.mainRuns.single().words)
        assertTrue(original.translationTexts.isEmpty())

        val bilingual = resolveLyricDisplay(line, LyricsReadingMode.BILINGUAL, romanizedFallback = false, deviceLang = "es")
        assertEquals("光る", bilingual.mainRuns.single().text)
        assertEquals("hikaru", bilingual.readingRun?.text)
        assertEquals(listOf("brillando"), bilingual.translationTexts)

        val transOnly = resolveLyricDisplay(line, LyricsReadingMode.TRANSLATION_ONLY, romanizedFallback = false, deviceLang = "es")
        assertEquals("brillando", transOnly.mainRuns.single().text)
        assertEquals(trWords, transOnly.mainRuns.single().words)
        assertNull(transOnly.readingRun)
        assertTrue(transOnly.translationTexts.isEmpty())

        val romTrans = resolveLyricDisplay(line, LyricsReadingMode.ROMANIZED_TRANSLATION, romanizedFallback = false, deviceLang = "es")
        assertEquals("hikaru", romTrans.mainRuns.single().text)
        assertEquals(romWords, romTrans.mainRuns.single().words)
        assertEquals(listOf("brillando"), romTrans.translationTexts)
    }

    @Test
    fun `liveLyricsPreviewAt reflects reading mode for inline strips and Stage Mode`() {
        val lyrics =
            Lyrics(
                synced = true,
                lines =
                    listOf(
                        LyricLine(
                            startMs = 1_000L,
                            endMs = 4_000L,
                            text = "君の名は",
                            transliteration = TimedText("kimi no na wa"),
                            translation = listOf(TimedText("your name")),
                        ),
                    ),
            )

        val bilingual = liveLyricsPreviewAt(lyrics, positionMs = 2_000L, readingMode = LyricsReadingMode.BILINGUAL)
        assertEquals("君の名は", bilingual.primary?.text)
        assertEquals("your name", bilingual.primary?.translation)

        val original = liveLyricsPreviewAt(lyrics, positionMs = 2_000L, readingMode = LyricsReadingMode.ORIGINAL)
        assertEquals("君の名は", original.primary?.text)
        assertNull(original.primary?.translation)

        val trOnly = liveLyricsPreviewAt(lyrics, positionMs = 2_000L, readingMode = LyricsReadingMode.TRANSLATION_ONLY)
        assertEquals("your name", trOnly.primary?.text)
        assertNull(trOnly.primary?.translation)

        val romTr = liveLyricsPreviewAt(lyrics, positionMs = 2_000L, readingMode = LyricsReadingMode.ROMANIZED_TRANSLATION)
        assertEquals("kimi no na wa", romTr.primary?.text)
        assertEquals("your name", romTr.primary?.translation)
    }

    @Test
    fun `repository links valid lrc, rejects empty files, and unlinks per track`() = runBlocking {
        val dao = FakeLyricsTranslationDao()
        val repo = LyricsTranslationRepository(dao)
        val track = testTrack(10L, "/music/Track10.flac")

        assertFalse(repo.linkTranslation(track, "empty.lrc", ""))
        assertNull(repo.translationForTrack(track).first())

        val validLrc = "[00:01.00]Hola mundo\n[00:05.00]Adiós"
        assertTrue(repo.linkTranslation(track, "Track10.es.lrc", validLrc, nowMs = 999L))
        val linked = repo.translationForTrack(track).first()
        assertEquals("Track10.es.lrc", linked?.fileName)
        assertEquals(validLrc, linked?.rawContent)

        repo.unlinkTranslation(track)
        assertNull(repo.translationForTrack(track).first())
    }

    private class FakeLyricsTranslationDao : LyricsTranslationDao {
        private val store = MutableStateFlow<Map<String, LyricsTranslationEntity>>(emptyMap())

        override fun observeByTrackKey(trackKey: String): Flow<LyricsTranslationEntity?> =
            store.map { it[trackKey] }

        override suspend fun upsert(entity: LyricsTranslationEntity) {
            store.value = store.value + (entity.trackKey to entity)
        }

        override suspend fun deleteByTrackKey(trackKey: String) {
            store.value = store.value - trackKey
        }
    }
}
