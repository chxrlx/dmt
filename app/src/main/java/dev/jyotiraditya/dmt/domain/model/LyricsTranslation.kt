package dev.jyotiraditya.dmt.domain.model

import dev.jyotiraditya.lyrics.Lyrics
import dev.jyotiraditya.lyrics.TimedText
import kotlin.math.abs

private const val TRANSLATION_MATCH_WINDOW_MS = 1_200L

/** Secondary `.lrc` translation linked by the user to a specific track. */
data class LinkedLyricsTranslation(
    val trackKey: String,
    val fileName: String,
    val rawContent: String,
    val updatedAtMs: Long,
)

/**
 * Merges a secondary [translation] lyric track onto [primary]. When both are synced, lines match
 * by closest timestamp within [TRANSLATION_MATCH_WINDOW_MS]; otherwise singable lines pair in
 * order.
 */
fun mergeTranslationLyrics(
    primary: Lyrics,
    translation: Lyrics,
    lang: String? = null,
): Lyrics {
    if (primary.lines.isEmpty() || translation.lines.isEmpty()) return primary
    val singableTranslations = translation.lines.filter { !it.interlude && it.text.isNotBlank() }
    if (singableTranslations.isEmpty()) return primary

    if (primary.synced && translation.synced) {
        val merged =
            primary.lines.map { line ->
                if (line.interlude || line.text.isBlank()) {
                    line
                } else {
                    val match =
                        singableTranslations
                            .asSequence()
                            .filter { abs(it.startMs - line.startMs) <= TRANSLATION_MATCH_WINDOW_MS }
                            .minByOrNull { abs(it.startMs - line.startMs) }
                    if (match != null && !match.text.equals(line.text, ignoreCase = true)) {
                        line.copy(
                            translation =
                                listOf(TimedText(text = match.text, words = match.words, lang = lang)),
                        )
                    } else {
                        line
                    }
                }
            }
        return primary.copy(lines = merged)
    }

    var cursor = 0
    val merged =
        primary.lines.map { line ->
            if (line.interlude || line.text.isBlank()) {
                line
            } else {
                val match = singableTranslations.getOrNull(cursor++)
                if (match != null && !match.text.equals(line.text, ignoreCase = true)) {
                    line.copy(
                        translation =
                            listOf(TimedText(text = match.text, words = match.words, lang = lang)),
                    )
                } else {
                    line
                }
            }
        }
    return primary.copy(lines = merged)
}

/** True when at least one line holds translations or a romanized transliteration. */
fun Lyrics.hasTranslationOrTransliteration(): Boolean =
    lines.any { it.translation.isNotEmpty() || it.transliteration != null }
