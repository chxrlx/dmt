package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.TimedText
import java.util.Locale as JavaLocale

/** A stretch of a line sung by the lead or the backing vocals, with its words' timing. */
internal data class LyricRun(val background: Boolean, val text: String, val words: List<LyricWord>)

/** Resolved primary runs, optional reading line, and stylized translation subtitles for [LyricLine]. */
internal data class ResolvedLyricDisplay(
    val mainRuns: List<LyricRun>,
    val readingRun: LyricRun?,
    val translationTexts: List<String>,
)

/** The line split into lead and backing runs, each word's offsets made relative to its run. */
internal fun buildRuns(line: LyricLine): List<LyricRun> {
    if (line.words.isEmpty()) {
        return listOf(
            LyricRun(
                background = false,
                text = line.text,
                words = emptyList(),
            ),
        )
    }

    val groups = mutableListOf<MutableList<LyricWord>>()
    line.words
        .sortedBy { it.start }
        .forEach { word ->
            val current = groups.lastOrNull()
            if (current != null && current.last().background == word.background) {
                current += word
            } else {
                groups += mutableListOf(word)
            }
        }

    val runs = mutableListOf<LyricRun>()
    var boundary = 0
    groups.forEachIndexed { index, group ->
        val runStart = boundary
        val runEnd =
            if (index == groups.lastIndex) {
                line.text.length
            } else {
                groups[index + 1].first().start
            }
        val raw = line.text.substring(runStart, runEnd)
        val leading = raw.takeWhile(Char::isWhitespace).length
        val trimmed = raw.trim()
        val shift = runStart + leading
        val words = group.map { word ->
            word.copy(
                start = (word.start - shift).coerceIn(0, trimmed.length),
                end = (word.end - shift).coerceIn(0, trimmed.length),
            )
        }
        runs +=
            LyricRun(
                background = group.first().background,
                text = trimmed,
                words = words,
            )
        boundary = runEnd
    }

    return runs
}

/** Resolves main runs, optional secondary reading, and translation subtitles under [mode]. */
internal fun resolveLyricDisplay(
    line: LyricLine,
    mode: LyricsReadingMode,
    romanizedFallback: Boolean,
    deviceLang: String? = null,
): ResolvedLyricDisplay {
    val preferredTranslations = preferredTranslationTexts(line, deviceLang)
    val preferredFirst = line.translation.preferredTranslation(deviceLang).firstOrNull()
    val originalRuns = buildRuns(line)

    return when (mode) {
        LyricsReadingMode.ORIGINAL -> {
            if (romanizedFallback && line.transliteration != null) {
                val romLine = line.romanized()
                ResolvedLyricDisplay(
                    mainRuns = buildRuns(romLine),
                    readingRun =
                        romLine.transliteration?.let {
                            LyricRun(background = true, text = it.text, words = it.words)
                        },
                    translationTexts = emptyList(),
                )
            } else {
                ResolvedLyricDisplay(
                    mainRuns = originalRuns,
                    readingRun =
                        line.transliteration?.let {
                            LyricRun(background = true, text = it.text, words = it.words)
                        },
                    translationTexts = emptyList(),
                )
            }
        }

        LyricsReadingMode.BILINGUAL -> {
            if (romanizedFallback && line.transliteration != null) {
                val romLine = line.romanized()
                ResolvedLyricDisplay(
                    mainRuns = buildRuns(romLine),
                    readingRun =
                        romLine.transliteration?.let {
                            LyricRun(background = true, text = it.text, words = it.words)
                        },
                    translationTexts = preferredTranslations,
                )
            } else {
                ResolvedLyricDisplay(
                    mainRuns = originalRuns,
                    readingRun =
                        line.transliteration?.let {
                            LyricRun(background = true, text = it.text, words = it.words)
                        },
                    translationTexts = preferredTranslations,
                )
            }
        }

        LyricsReadingMode.TRANSLATION_ONLY -> {
            val main =
                when {
                    preferredFirst != null && preferredFirst.text.isNotBlank() ->
                        listOf(
                            LyricRun(
                                background = false,
                                text = preferredFirst.text,
                                words = preferredFirst.words,
                            ),
                        )

                    romanizedFallback && line.transliteration != null -> buildRuns(line.romanized())

                    else -> originalRuns
                }
            ResolvedLyricDisplay(
                mainRuns = main,
                readingRun = null,
                translationTexts = emptyList(),
            )
        }

        LyricsReadingMode.ROMANIZED_TRANSLATION -> {
            val translit = line.transliteration
            val main =
                when {
                    translit != null && translit.text.isNotBlank() ->
                        listOf(
                            LyricRun(
                                background = false,
                                text = translit.text,
                                words = translit.words,
                            ),
                        )

                    else -> originalRuns
                }
            ResolvedLyricDisplay(
                mainRuns = main,
                readingRun = null,
                translationTexts = preferredTranslations,
            )
        }
    }
}

/** Single joined translation string for compact inline lyric previews, or null when absent. */
internal fun preferredTranslationText(
    line: LyricLine,
    deviceLang: String? = null,
): String? =
    preferredTranslationTexts(line, deviceLang)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" ")

private fun preferredTranslationTexts(
    line: LyricLine,
    deviceLang: String? = null,
): List<String> {
    val translations = line.translation.preferredTranslation(deviceLang)
    if (translations.isEmpty()) return emptyList()
    val runs = buildRuns(line)
    val originals = if (runs.size == translations.size) runs.map { it.text } else null
    return translations.mapIndexedNotNull { i, segment ->
        val original = originals?.get(i) ?: line.text
        segment.text.trim().takeIf { it.isNotEmpty() && !it.equals(original, ignoreCase = true) }
    }
}

/** One translation in the device's language, else English, when several languages are given. */
private fun List<TimedText>.preferredTranslation(deviceLang: String? = null): List<TimedText> {
    val distinctLangs = mapNotNull { it.lang }.distinct()
    if (distinctLangs.size <= 1) return this

    val lang = deviceLang ?: JavaLocale.getDefault().language
    val match = firstOrNull { it.lang == lang } ?: firstOrNull { it.lang == "en" } ?: first()

    return listOf(match)
}
