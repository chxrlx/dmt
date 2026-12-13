package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.dmt.domain.model.LyricsSource
import dev.jyotiraditya.dmt.domain.model.effectiveLyricPositionMs
import dev.jyotiraditya.dmt.presentation.nowplaying.NowPlayingUiState
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.Lyrics
import dev.jyotiraditya.lyrics.Voice

private const val STRIP_LEAD_MS = 80L
private const val BREAK_LINGER_MS = 600L
private const val FALLBACK_LINE_MS = 10_000L
private const val INLINE_BG_PRE_ROLL_MS = 150L
private const val INLINE_BG_POST_ROLL_MS = 350L
private const val DARK_FIELD_LUMINANCE_MAX = 0.35f

/** One singable vocal stream (lead, duet voice, or backing vocal) with rebased word timings. */
internal data class LiveVocalLine(
    val text: String,
    val words: List<LyricWord>,
    val singer: Int,
    val voice: Voice,
    val isBacking: Boolean,
    val startMs: Long,
    val endMs: Long,
    val translation: String? = null,
)

/** Snapshot of active primary vocal, simultaneous duet/backing companion, and upcoming line. */
internal data class LiveLyricsPreview(
    val primary: LiveVocalLine?,
    val companion: LiveVocalLine?,
    val next: String?,
    val isSynced: Boolean,
    val isWordSynced: Boolean,
)

private sealed interface SecondarySlot {
    data class Companion(val vocal: LiveVocalLine) : SecondarySlot

    data class Translation(val text: String) : SecondarySlot

    data class Next(val text: String) : SecondarySlot
}

private data class VocalSlotTarget(
    val source: LyricsSource,
    val vocal: LiveVocalLine?,
    val synced: Boolean,
)

private data class SecondarySlotTarget(
    val source: LyricsSource,
    val slot: SecondarySlot?,
    val synced: Boolean,
)

/** Picks the primary singable run of [line] with word offsets rebased onto the trimmed text. */
internal fun resolveStripRun(
    line: LyricLine,
    romanized: Boolean,
    readingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
): LyricRun {
    val display = resolveLyricDisplay(line = line, mode = readingMode, romanizedFallback = romanized)
    return display.mainRuns.firstOrNull { !it.background } ?: display.mainRuns.first()
}

private fun LyricLine.isBackingOnly(): Boolean =
    words.isNotEmpty() && words.all { it.background }

private fun effectiveLineEndMs(lines: List<LyricLine>, index: Int): Long {
    val line = lines[index]
    if (line.endMs > line.startMs) return line.endMs
    val nextStart = lines.drop(index + 1).firstOrNull { it.startMs > line.startMs }?.startMs
    return nextStart ?: (line.startMs + FALLBACK_LINE_MS)
}

private fun displayTextFor(
    line: LyricLine,
    romanized: Boolean,
    readingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
): String = resolveStripRun(line, romanized, readingMode).text

private fun translationForMode(
    line: LyricLine,
    readingMode: LyricsReadingMode,
): String? = when (readingMode) {
    LyricsReadingMode.BILINGUAL,
    LyricsReadingMode.ROMANIZED_TRANSLATION,
    -> preferredTranslationText(line)

    LyricsReadingMode.ORIGINAL,
    LyricsReadingMode.TRANSLATION_ONLY,
    -> null
}

private fun toLiveVocal(
    line: LyricLine,
    endMs: Long,
    run: LyricRun,
    isBacking: Boolean,
    readingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
): LiveVocalLine =
    LiveVocalLine(
        text = run.text,
        words = run.words,
        singer = line.singer,
        voice = line.voice,
        isBacking = isBacking,
        startMs = line.startMs,
        endMs = endMs,
        translation = if (isBacking) null else translationForMode(line, readingMode),
    )

/**
 * Resolves the active primary vocal, any simultaneous duet/backing-vocal companion singing at
 * [positionMs], and the upcoming singable line.
 */
internal fun liveLyricsPreviewAt(
    lyrics: Lyrics?,
    positionMs: Long,
    romanized: Boolean = false,
    readingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
): LiveLyricsPreview {
    if (lyrics == null || lyrics.lines.isEmpty()) {
        return LiveLyricsPreview(
            primary = null,
            companion = null,
            next = null,
            isSynced = false,
            isWordSynced = false,
        )
    }
    if (!lyrics.synced) {
        val visible = lyrics.lines.filter { !it.interlude && it.text.isNotBlank() }
        val first = visible.getOrNull(0)
        val firstVocal =
            first?.let {
                val run = resolveStripRun(it, romanized, readingMode)
                toLiveVocal(it, it.endMs, run, isBacking = false, readingMode = readingMode)
            }
        val secondText = visible.getOrNull(1)?.let { displayTextFor(it, romanized, readingMode) }
        return LiveLyricsPreview(
            primary = firstVocal,
            companion = null,
            next = secondText,
            isSynced = false,
            isWordSynced = false,
        )
    }

    val lines = lyrics.lines
    val wordSynced = hasWordSyncedLyrics(lyrics)
    val activeIndices =
        lines.indices.filter { index ->
            val line = lines[index]
            !line.interlude &&
                line.text.isNotBlank() &&
                positionMs >= line.startMs &&
                positionMs < effectiveLineEndMs(lines, index)
        }

    if (activeIndices.isNotEmpty()) {
        val (backingIndices, leadIndices) =
            activeIndices.partition { lines[it].isBackingOnly() }
        val primaryIdx: Int
        val companionIdx: Int?
        when {
            leadIndices.size >= 2 -> {
                primaryIdx = leadIndices.first()
                companionIdx = leadIndices.last()
            }

            leadIndices.size == 1 -> {
                primaryIdx = leadIndices.first()
                companionIdx = backingIndices.lastOrNull()
            }

            else -> {
                primaryIdx = backingIndices.last()
                companionIdx = null
            }
        }

        val primaryLine = lines[primaryIdx]
        val display = resolveLyricDisplay(primaryLine, readingMode, romanized)
        val primaryRun =
            display.mainRuns.firstOrNull { !it.background } ?: display.mainRuns.first()
        val primaryVocal =
            toLiveVocal(
                line = primaryLine,
                endMs = effectiveLineEndMs(lines, primaryIdx),
                run = primaryRun,
                isBacking = primaryLine.isBackingOnly() || primaryRun.background,
                readingMode = readingMode,
            )

        val companionVocal: LiveVocalLine? =
            if (companionIdx != null) {
                val compLine = lines[companionIdx]
                val compDisplay = resolveLyricDisplay(compLine, readingMode, romanized)
                val compRun =
                    compDisplay.mainRuns.firstOrNull { it.text.isNotBlank() } ?: compDisplay.mainRuns.first()
                toLiveVocal(
                    line = compLine,
                    endMs = effectiveLineEndMs(lines, companionIdx),
                    run = compRun,
                    isBacking = compLine.isBackingOnly() || compRun.background,
                    readingMode = LyricsReadingMode.ORIGINAL,
                )
            } else {
                val primaryRuns = display.mainRuns
                val inlineBgRuns =
                    primaryRuns.filter { it.background && it.text.isNotBlank() }
                val activeInlineBg =
                    inlineBgRuns.lastOrNull { run ->
                        if (run.words.isEmpty()) {
                            true
                        } else {
                            val bgStart = run.words.minOf { it.startMs } - INLINE_BG_PRE_ROLL_MS
                            val bgEnd = run.words.maxOf { it.endMs } + INLINE_BG_POST_ROLL_MS
                            positionMs in bgStart..bgEnd
                        }
                    }
                activeInlineBg?.let { bgRun ->
                    toLiveVocal(
                        line = primaryLine,
                        endMs = effectiveLineEndMs(lines, primaryIdx),
                        run = bgRun,
                        isBacking = true,
                        readingMode = LyricsReadingMode.ORIGINAL,
                    )
                }
            }

        val tailIdx = maxOf(primaryIdx, companionIdx ?: primaryIdx)
        val nextLine =
            lines.drop(tailIdx + 1).firstOrNull {
                !it.interlude && it.text.isNotBlank() && !it.isBackingOnly()
            }
                ?: lines.drop(tailIdx + 1).firstOrNull { !it.interlude && it.text.isNotBlank() }
        return LiveLyricsPreview(
            primary = primaryVocal,
            companion = companionVocal,
            next = nextLine?.let { displayTextFor(it, romanized, readingMode) },
            isSynced = true,
            isWordSynced = wordSynced,
        )
    }

    val index = lines.indexAt(positionMs)
    if (index < 0) {
        val firstLine =
            lines.firstOrNull { !it.interlude && it.text.isNotBlank() && !it.isBackingOnly() }
                ?: lines.firstOrNull { !it.interlude && it.text.isNotBlank() }
        return LiveLyricsPreview(
            primary = null,
            companion = null,
            next = firstLine?.let { displayTextFor(it, romanized, readingMode) },
            isSynced = true,
            isWordSynced = wordSynced,
        )
    }

    val lastIdx =
        (index downTo 0).firstOrNull { i ->
            val l = lines[i]
            !l.interlude && l.text.isNotBlank()
        }
    val upcomingLine =
        lines.drop(index + 1).firstOrNull {
            !it.interlude && it.text.isNotBlank() && !it.isBackingOnly()
        }
            ?: lines.drop(index + 1).firstOrNull { !it.interlude && it.text.isNotBlank() }

    val lingerPrimary =
        if (lastIdx != null) {
            val line = lines[lastIdx]
            val lineEnd = effectiveLineEndMs(lines, lastIdx)
            val shouldLinger = upcomingLine == null || positionMs <= lineEnd + BREAK_LINGER_MS
            if (shouldLinger) {
                val run = resolveStripRun(line, romanized, readingMode)
                toLiveVocal(
                    line = line,
                    endMs = lineEnd,
                    run = run,
                    isBacking = line.isBackingOnly() || run.background,
                    readingMode = readingMode,
                )
            } else {
                null
            }
        } else {
            null
        }

    return LiveLyricsPreview(
        primary = lingerPrimary,
        companion = null,
        next = upcomingLine?.let { displayTextFor(it, romanized, readingMode) },
        isSynced = true,
        isWordSynced = wordSynced,
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberLivePreviewState(
    state: NowPlayingUiState,
    player: Player,
): Pair<State<Long>, LiveLyricsPreview> {
    val lyrics = state.lyrics.lyrics
    val romanized = state.settings.romanizedLyrics
    val readingMode = state.settings.lyricsReadingMode
    val offsetMs = state.lyrics.offsetMs
    val progress = rememberProgressStateWithTickInterval(player)
    val position =
        remember(progress, offsetMs) {
            derivedStateOf {
                effectiveLyricPositionMs(
                    playbackMs = progress.currentPositionMs,
                    offsetMs = offsetMs,
                    leadMs = STRIP_LEAD_MS,
                )
            }
        }
    val preview by remember(lyrics, position, romanized, readingMode) {
        derivedStateOf {
            liveLyricsPreviewAt(
                lyrics = lyrics,
                positionMs = position.value,
                romanized = romanized,
                readingMode = readingMode,
            )
        }
    }
    return position to preview
}

private fun resolveVocalInk(
    vocal: LiveVocalLine,
    colors: LyricColors,
    ink: Color,
    field: Color,
    bySinger: Boolean,
): Color {
    if (!bySinger) {
        return if (vocal.isBacking) ink.copy(alpha = 0.78f).compositeOver(field) else ink
    }
    val singerProbe =
        LyricLine(
            startMs = vocal.startMs,
            endMs = vocal.endMs,
            text = vocal.text,
            singer = vocal.singer,
            voice = vocal.voice,
        )
    return if (vocal.isBacking) {
        colors.backing
    } else {
        colors.singer(singerProbe)
    }
}

@Composable
private fun LivePreviewColumns(
    preview: LiveLyricsPreview,
    source: LyricsSource,
    position: State<Long>,
    singerColorsEnabled: Boolean,
    motion: LyricsMotionStyle,
    accent: Color,
    energy: () -> Float,
    field: Color,
    ink: Color,
    dim: Color,
    centered: Boolean,
    primaryFontSize: TextUnit,
    primaryLineHeight: TextUnit,
    primaryMaxHeight: Dp,
    secondaryFontSize: TextUnit,
    secondaryLineHeight: TextUnit,
    rowSpacing: Dp,
    modifier: Modifier = Modifier,
) {
    val bySinger = singerColorsEnabled && field.luminance() < DARK_FIELD_LUMINANCE_MAX
    val lyricColors = remember(ink, field, bySinger) { LyricColors.on(ink = ink, background = field, bySinger) }
    val primaryStyle =
        MaterialTheme.typography.titleSmall.copy(
            fontSize = primaryFontSize,
            lineHeight = primaryLineHeight,
            fontWeight = FontWeight.SemiBold,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )
    val companionStyle =
        MaterialTheme.typography.bodySmall.copy(
            fontSize = secondaryFontSize,
            lineHeight = secondaryLineHeight,
        )

    Column(
        verticalArrangement = Arrangement.spacedBy(rowSpacing, Alignment.CenterVertically),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        modifier = modifier,
    ) {
        Box(
            contentAlignment = if (centered) Alignment.TopCenter else Alignment.TopStart,
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(max = primaryMaxHeight)
                    .clipToBounds()
                    .padding(top = 2.dp),
        ) {
            AnimatedContent(
                targetState =
                    VocalSlotTarget(
                        source = source,
                        vocal = preview.primary,
                        synced = preview.isSynced,
                    ),
                transitionSpec = {
                    when (motion) {
                        LyricsMotionStyle.CUT_IMPACT ->
                            (fadeIn(tween(110)) + slideInVertically(tween(130)) { it / 2 }) togetherWith
                                (fadeOut(tween(80)) + slideOutVertically(tween(110)) { -it / 2 })

                        LyricsMotionStyle.PRISM_GLITCH ->
                            (fadeIn(tween(80)) + slideInHorizontally(tween(100)) { it / 8 }) togetherWith
                                (fadeOut(tween(70)) + slideOutHorizontally(tween(90)) { -it / 8 })

                        LyricsMotionStyle.GRAVITY_DROP ->
                            (fadeIn(tween(160)) + slideInVertically(tween(190)) { -it / 2 }) togetherWith
                                (fadeOut(tween(110)) + slideOutVertically(tween(140)) { it / 3 })

                        LyricsMotionStyle.SHINKAI_GLOW,
                        LyricsMotionStyle.CINEMA_FOCUS,
                        LyricsMotionStyle.NEON_SURGE,
                        LyricsMotionStyle.ECHO_TRAIL ->
                            fadeIn(tween(240)) togetherWith fadeOut(tween(180))

                        else ->
                            (fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 }) togetherWith
                                (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 3 })
                    }
                },
                label = "previewPrimary",
            ) { target ->
                val vocal = target.vocal
                if (vocal == null) {
                    Text(
                        text = stringResource(R.string.lyrics_preview_interlude),
                        style = primaryStyle,
                        color = dim,
                        maxLines = 1,
                    )
                } else {
                    val sungColor = resolveVocalInk(vocal, lyricColors, ink, field, bySinger)
                    val align =
                        when {
                            centered -> TextAlign.Center
                            vocal.voice == Voice.SECONDARY -> TextAlign.End
                            else -> TextAlign.Start
                        }
                    val alignedStyle = primaryStyle.copy(textAlign = align)
                    if (target.synced && vocal.words.isNotEmpty()) {
                        key(target.source, vocal.text, vocal.words) {
                            SweepText(
                                text = vocal.text,
                                words = vocal.words,
                                position = position,
                                style = alignedStyle,
                                sung = sungColor,
                                unsung = ink.copy(alpha = 0.42f),
                                motion = motion,
                                accent = accent,
                                energy = energy,
                                intensity = 0.50f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Text(
                            text = vocal.text,
                            style = alignedStyle,
                            color = sungColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        val secondarySlot: SecondarySlot? =
            when {
                preview.companion != null -> SecondarySlot.Companion(preview.companion)
                preview.primary?.translation != null -> SecondarySlot.Translation(preview.primary.translation)
                preview.next != null -> SecondarySlot.Next(preview.next)
                else -> null
            }

        Box(
            contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
            modifier = Modifier.fillMaxWidth().heightIn(max = 20.dp).clipToBounds(),
        ) {
            AnimatedContent(
                targetState =
                    SecondarySlotTarget(
                        source = source,
                        slot = secondarySlot,
                        synced = preview.isSynced,
                    ),
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "previewSecondary",
            ) { target ->
                when (val slot = target.slot) {
                    is SecondarySlot.Companion -> {
                        val comp = slot.vocal
                        val compColor = resolveVocalInk(comp, lyricColors, ink, field, bySinger)
                        val compAlign =
                            when {
                                centered -> TextAlign.Center
                                comp.voice == Voice.SECONDARY -> TextAlign.End
                                else -> TextAlign.Start
                            }
                        val style =
                            companionStyle.copy(
                                fontStyle =
                                    if (comp.isBacking) FontStyle.Italic else FontStyle.Normal,
                                fontWeight =
                                    if (comp.isBacking) FontWeight.Normal else FontWeight.Medium,
                                textAlign = compAlign,
                            )
                        if (target.synced && comp.words.isNotEmpty()) {
                            key(target.source, comp.text, comp.words) {
                                SweepText(
                                    text = comp.text,
                                    words = comp.words,
                                    position = position,
                                    style = style,
                                    sung = compColor,
                                    unsung = ink.copy(alpha = 0.36f),
                                    motion = motion,
                                    accent = accent,
                                    energy = energy,
                                    intensity = 0.45f,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            Text(
                                text = comp.text,
                                style = style,
                                color = compColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    is SecondarySlot.Translation ->
                        Text(
                            text = slot.text,
                            style =
                                companionStyle.copy(
                                    fontWeight = FontWeight.Medium,
                                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                                ),
                            color = lerp(ink, accent, 0.28f).copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )

                    is SecondarySlot.Next ->
                        Text(
                            text = slot.text,
                            style =
                                companionStyle.copy(
                                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                                ),
                            color = dim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )

                    null -> Spacer(modifier = Modifier.fillMaxWidth().height(16.dp))
                }
            }
        }
    }
}

/**
 * Proposal 2 ("Doble Plano · Letras Vivas") signature inline showcase:
 * Architectural flat card with cover-accent left stripe, live 2-line duet & backing-vocal preview,
 * sync wave glyph, and expand chevron.
 */
@Composable
internal fun LiveLyricsStrip(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    ink: Color,
    dim: Color,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = state.lyrics
    val lyrics = shown.lyrics
    val activeSource = shown.showingFrom ?: shown.source
    val (position, preview) = rememberLivePreviewState(state, player)
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current
    val stripeColor = if (lyrics != null) coverPalette.highlight else ink.copy(alpha = 0.24f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .height(78.dp)
                .background(ink.copy(alpha = 0.06f))
                .border(1.dp, ink.copy(alpha = 0.12f))
                .drawBehind {
                    drawRect(
                        color = stripeColor,
                        topLeft = Offset.Zero,
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
                .pressable(
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onExpand()
                    },
                    sink = 0.99f,
                    label = stringResource(R.string.lyrics_preview_expand),
                )
                .padding(start = 13.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
    ) {
        when {
            shown.fetching && lyrics == null -> {
                Text(
                    text = stringResource(R.string.lyrics_fetching),
                    style = MaterialTheme.typography.bodyMedium,
                    color = dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            lyrics == null -> {
                Text(
                    text = stringResource(R.string.lyrics_preview_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            else -> {
                val effectiveMotion =
                    resolveEffectiveLyricsMotion(
                        state.settings.lyricsMotion,
                        LocalResolvedAmbientScene.current ?: state.settings.ambientScene,
                    )
                val energy =
                    remember(state.waveform, state.durationMs, position) {
                        { trackEnergyAt(state.waveform, position.value, state.durationMs) }
                    }
                LivePreviewColumns(
                    preview = preview,
                    source = activeSource,
                    position = position,
                    singerColorsEnabled = state.settings.singerColors,
                    motion = effectiveMotion,
                    accent = coverPalette.highlight,
                    energy = energy,
                    field = field,
                    ink = ink,
                    dim = dim,
                    centered = false,
                    primaryFontSize = 14.sp,
                    primaryLineHeight = 18.sp,
                    primaryMaxHeight = 40.dp,
                    secondaryFontSize = 12.sp,
                    secondaryLineHeight = 16.sp,
                    rowSpacing = 4.dp,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (preview.isSynced) {
                LyricsOffsetBadge(
                    offsetMs = shown.offsetMs,
                    accent = coverPalette.highlight,
                )
            }
            if (preview.isWordSynced) {
                DmtIcon(
                    icon = DmtIcons.SyncWave,
                    tint = coverPalette.highlight,
                    size = 16.dp,
                    description = stringResource(R.string.lyrics_word_synced_badge),
                )
            }
            DmtIcon(icon = DmtIcons.ChevronRight, tint = dim, size = 18.dp)
        }
    }
}

/**
 * Proposal 1 ("Escenario Morphing") inline showcase:
 * Borderless centered floating lyrics directly over the ambient field/cover canvas, showing live
 * lead + simultaneous duet/backing vocal karaoke sweep; tapping morphs to full lyrics.
 */
@Composable
internal fun MorphingLyricRibbon(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    ink: Color,
    dim: Color,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = state.lyrics
    val lyrics = shown.lyrics
    val activeSource = shown.showingFrom ?: shown.source
    val (position, preview) = rememberLivePreviewState(state, player)
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .fillMaxWidth()
                .height(62.dp)
                .pressable(
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onExpand()
                    },
                    sink = 0.985f,
                    label = stringResource(R.string.lyrics_preview_expand),
                )
                .padding(horizontal = 4.dp),
    ) {
        when {
            shown.fetching && lyrics == null -> {
                Text(
                    text = stringResource(R.string.lyrics_fetching),
                    style = MaterialTheme.typography.bodySmall,
                    color = dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            lyrics == null -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DmtIcon(icon = DmtIcons.Lyrics, tint = dim, size = 14.dp)
                    Text(
                        text = stringResource(R.string.lyrics_preview_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            else -> {
                val coverPalette = LocalCoverPalette.current
                val effectiveMotion =
                    resolveEffectiveLyricsMotion(
                        state.settings.lyricsMotion,
                        LocalResolvedAmbientScene.current ?: state.settings.ambientScene,
                    )
                val energy =
                    remember(state.waveform, state.durationMs, position) {
                        { trackEnergyAt(state.waveform, position.value, state.durationMs) }
                    }
                LivePreviewColumns(
                    preview = preview,
                    source = activeSource,
                    position = position,
                    singerColorsEnabled = state.settings.singerColors,
                    motion = effectiveMotion,
                    accent = coverPalette.highlight,
                    energy = energy,
                    field = field,
                    ink = ink,
                    dim = dim.copy(alpha = 0.72f),
                    centered = true,
                    primaryFontSize = 14.sp,
                    primaryLineHeight = 18.sp,
                    primaryMaxHeight = 38.dp,
                    secondaryFontSize = 12.sp,
                    secondaryLineHeight = 16.sp,
                    rowSpacing = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Proposal 3 ("Consola Modular Plana") inline showcase:
 * Recessed Swiss Hi-Fi hardware readout strip bounded by crisp 1.dp hairlines, cover-accent LED
 * square, left-aligned live multi-voice sweep, and right mini module indicator.
 */
@Composable
internal fun ModularLyricDisplay(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    ink: Color,
    dim: Color,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = state.lyrics
    val lyrics = shown.lyrics
    val activeSource = shown.showingFrom ?: shown.source
    val (position, preview) = rememberLivePreviewState(state, player)
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current
    val hairline = ink.copy(alpha = 0.16f)
    val ledColor = if (lyrics != null && preview.isSynced) coverPalette.highlight else ink.copy(alpha = 0.28f)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(ink.copy(alpha = 0.05f))
                .pressable(
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onExpand()
                    },
                    sink = 0.99f,
                    label = stringResource(R.string.lyrics_preview_expand),
                ),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Box(
                modifier =
                    Modifier.size(4.dp)
                        .background(ledColor),
            )
            Spacer(modifier = Modifier.width(10.dp))
            when {
                shown.fetching && lyrics == null -> {
                    Text(
                        text = stringResource(R.string.lyrics_fetching),
                        style = MaterialTheme.typography.bodySmall,
                        color = dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                lyrics == null -> {
                    Text(
                        text = stringResource(R.string.lyrics_preview_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                else -> {
                    val effectiveMotion =
                        resolveEffectiveLyricsMotion(
                            state.settings.lyricsMotion,
                            LocalResolvedAmbientScene.current ?: state.settings.ambientScene,
                        )
                    val energy =
                        remember(state.waveform, state.durationMs, position) {
                            { trackEnergyAt(state.waveform, position.value, state.durationMs) }
                        }
                    LivePreviewColumns(
                        preview = preview,
                        source = activeSource,
                        position = position,
                        singerColorsEnabled = state.settings.singerColors,
                        motion = effectiveMotion,
                        accent = coverPalette.highlight,
                        energy = energy,
                        field = field,
                        ink = ink,
                        dim = dim,
                        centered = false,
                        primaryFontSize = 13.5.sp,
                        primaryLineHeight = 17.sp,
                        primaryMaxHeight = 38.dp,
                        secondaryFontSize = 11.5.sp,
                        secondaryLineHeight = 15.sp,
                        rowSpacing = 3.dp,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (preview.isSynced) {
                    LyricsOffsetBadge(
                        offsetMs = shown.offsetMs,
                        accent = coverPalette.highlight,
                    )
                }
                if (preview.isWordSynced) {
                    DmtIcon(
                        icon = DmtIcons.SyncWave,
                        tint = coverPalette.highlight,
                        size = 14.dp,
                        description = stringResource(R.string.lyrics_word_synced_badge),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier.size(24.dp)
                            .border(1.dp, ink.copy(alpha = 0.22f)),
                ) {
                    DmtIcon(icon = DmtIcons.Lyrics, tint = dim, size = 14.dp)
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(hairline))
    }
}
