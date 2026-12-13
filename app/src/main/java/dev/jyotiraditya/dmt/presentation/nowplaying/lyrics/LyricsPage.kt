package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPlaybackSpeedState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.dmt.domain.model.LyricsSource
import dev.jyotiraditya.dmt.domain.model.StanzaRange
import dev.jyotiraditya.dmt.domain.model.TrackMoment
import dev.jyotiraditya.dmt.domain.model.countLoopedVerses
import dev.jyotiraditya.dmt.domain.model.effectiveLyricPositionMs
import dev.jyotiraditya.dmt.domain.model.extendStanzaRange
import dev.jyotiraditya.dmt.domain.model.formatLyricsOffsetMs
import dev.jyotiraditya.dmt.domain.model.hasTranslationOrTransliteration
import dev.jyotiraditya.dmt.domain.model.stanzaLoopForRange
import dev.jyotiraditya.dmt.domain.model.steppedSpeed
import dev.jyotiraditya.dmt.domain.model.trackMemoryKey
import dev.jyotiraditya.dmt.presentation.nowplaying.LyricsSourceSheet
import dev.jyotiraditya.dmt.presentation.nowplaying.NowPlayingActions
import dev.jyotiraditya.dmt.presentation.nowplaying.NowPlayingUiState
import dev.jyotiraditya.dmt.presentation.nowplaying.ShareCardSheet
import dev.jyotiraditya.dmt.presentation.settings.LyricsMotionSheet
import dev.jyotiraditya.dmt.presentation.settings.LyricsReadingModeSheet
import dev.jyotiraditya.dmt.presentation.settings.label
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.EmptyState
import dev.jyotiraditya.dmt.ui.components.SheetAction
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.WordToggle
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asTime
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.Lyrics

/** How far ahead of the reported position words are lit, to cover display latency. */
private const val LEAD_MS = 80L

/** True when [lyrics] carries word-by-word karaoke timing on at least one line. */
internal fun hasWordSyncedLyrics(lyrics: Lyrics?): Boolean =
    lyrics?.lines?.any { it.words.isNotEmpty() } == true

/** Shared stanza A→B loop + pitch-locked practice speed state used by both lyrics panes. */
@Stable
private class StanzaLoopController(
    val active: Boolean,
    val verseCount: Int,
    val extending: Boolean,
    val currentSpeed: Float,
    val onStart: (Int) -> Unit,
    val onExtend: (Int) -> Unit,
    val onJumpToStart: () -> Unit,
    val onPickSpeed: (Float) -> Unit,
    val onClear: () -> Unit,
)

@OptIn(UnstableApi::class)
@Composable
private fun rememberStanzaLoopController(
    state: NowPlayingUiState,
    player: Player,
    actions: NowPlayingActions,
    playPauseShowPlay: Boolean,
    onResumePlayback: () -> Unit,
    currentPositionMs: () -> Long,
): StanzaLoopController {
    val lyrics = state.lyrics.lyrics
    val offsetMs = state.lyrics.offsetMs
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val speedState = rememberPlaybackSpeedState(player)
    var stanzaRange by remember(state.nowPlayingId) { mutableStateOf<StanzaRange?>(null) }
    var practiceSpeedTouched by remember(state.nowPlayingId) { mutableStateOf(false) }

    val loopMatchesTrack = state.abLoop.isActive && state.abLoop.mediaId == state.nowPlayingId
    LaunchedEffect(loopMatchesTrack) {
        if (!loopMatchesTrack) stanzaRange = null
    }

    val verseCount =
        remember(lyrics, state.abLoop, state.nowPlayingId, offsetMs, state.durationMs) {
            if (lyrics != null && loopMatchesTrack) {
                countLoopedVerses(
                    lines = lyrics.lines,
                    abLoop = state.abLoop,
                    mediaId = state.nowPlayingId,
                    offsetMs = offsetMs,
                    durationMs = state.durationMs,
                )
            } else {
                0
            }
        }

    val startLoop: (Int) -> Unit = { index ->
        if (lyrics != null && lyrics.synced) {
            val loop =
                stanzaLoopForRange(
                    lines = lyrics.lines,
                    startIndex = index,
                    endIndex = index,
                    mediaId = state.nowPlayingId,
                    offsetMs = offsetMs,
                    durationMs = state.durationMs,
                )
            if (loop != null) {
                stanzaRange = StanzaRange(anchorIndex = index, startIndex = index, endIndex = index)
                DmtHaptics.heavy(view, haptics)
                actions.setAbLoop(loop)
                actions.seekToMs(checkNotNull(loop.startMs))
                if (playPauseShowPlay) onResumePlayback()
            }
        }
    }

    val jumpToStart: () -> Unit = {
        val start = state.abLoop.startMs
        if (start != null && loopMatchesTrack) {
            actions.seekToMs(start)
            if (playPauseShowPlay) onResumePlayback()
        }
    }

    val extendLoop: (Int) -> Unit = { index ->
        if (lyrics != null && lyrics.synced) {
            val current = stanzaRange
            if (current != null && current.startIndex == index && current.endIndex == index) {
                DmtHaptics.tick(view, haptics)
                jumpToStart()
            } else {
                val nextRange =
                    extendStanzaRange(
                        lines = lyrics.lines,
                        current = current ?: StanzaRange(anchorIndex = index, startIndex = index, endIndex = index),
                        tappedIndex = index,
                    )
                val loop =
                    stanzaLoopForRange(
                        lines = lyrics.lines,
                        startIndex = nextRange.startIndex,
                        endIndex = nextRange.endIndex,
                        mediaId = state.nowPlayingId,
                        offsetMs = offsetMs,
                        durationMs = state.durationMs,
                    )
                if (loop != null) {
                    stanzaRange = nextRange
                    DmtHaptics.tick(view, haptics)
                    actions.setAbLoop(loop)
                    val loopStart = checkNotNull(loop.startMs)
                    val loopEnd = checkNotNull(loop.endMs)
                    if (currentPositionMs() !in loopStart until loopEnd) {
                        actions.seekToMs(loopStart)
                    }
                }
            }
        }
    }

    val pickSpeed: (Float) -> Unit = { preset ->
        practiceSpeedTouched = preset != 1.0f
        actions.setPracticeSpeed(preset)
    }

    val clearLoop: () -> Unit = {
        stanzaRange = null
        actions.clearAbLoop()
        if (practiceSpeedTouched || steppedSpeed(speedState.playbackSpeed) != 1.0f) {
            actions.setPracticeSpeed(1.0f)
            practiceSpeedTouched = false
        }
    }

    val singleAnchor = stanzaRange != null && stanzaRange?.startIndex == stanzaRange?.endIndex
    return StanzaLoopController(
        active = loopMatchesTrack && lyrics != null,
        verseCount = verseCount,
        extending = singleAnchor,
        currentSpeed = speedState.playbackSpeed,
        onStart = startLoop,
        onExtend = extendLoop,
        onJumpToStart = jumpToStart,
        onPickSpeed = pickSpeed,
        onClear = clearLoop,
    )
}

/** Shared source picker, verse action, and PNG share card sheets for lyrics stages. */
@Composable
private fun LyricsModals(
    state: NowPlayingUiState,
    actions: NowPlayingActions,
    pickingSource: Boolean,
    onDismissSource: () -> Unit,
    pickedLine: LyricLine?,
    onDismissPickedLine: () -> Unit,
    sharingMoment: TrackMoment?,
    onShareMoment: (TrackMoment?) -> Unit,
    onLoopLine: (Int) -> Unit = {},
) {
    val shown = state.lyrics
    val lyrics = shown.lyrics
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val verseDefaultLabel = stringResource(R.string.verse_default_label)

    if (pickingSource) {
        LyricsSourceSheet(
            trackTitle = state.title,
            current = shown.showingFrom ?: shown.source,
            sources = shown.sources,
            onPick = actions::pickLyricsSource,
            onDismiss = onDismissSource,
            canLinkTranslation = state.track != null,
            linkedTranslationName = shown.linkedTranslationName,
            onLinkTranslation = actions::linkLyricsTranslation,
            onUnlinkTranslation = actions::unlinkLyricsTranslation,
        )
    }

    pickedLine?.let { line ->
        val lineIndex = lyrics?.lines?.indexOf(line)?.takeIf { it >= 0 }
        val loopCandidate =
            if (lyrics?.synced == true && lineIndex != null) {
                stanzaLoopForRange(
                    lines = lyrics.lines,
                    startIndex = lineIndex,
                    endIndex = lineIndex,
                    mediaId = state.nowPlayingId,
                    offsetMs = shown.offsetMs,
                    durationMs = state.durationMs,
                )
            } else {
                null
            }
        VerseActionSheet(
            line = line,
            synced = lyrics?.synced == true,
            canSave = state.track != null,
            onSave = {
                DmtHaptics.click(view, haptics)
                actions.saveMoment(
                    positionMs = line.startMs.coerceAtLeast(0L),
                    label = verseDefaultLabel,
                    quote = line.text,
                    isVerse = true,
                )
            },
            onShare = {
                DmtHaptics.tick(view, haptics)
                val track = state.track
                onShareMoment(
                    TrackMoment(
                        trackKey = track?.let(::trackMemoryKey).orEmpty(),
                        trackTitle = state.title,
                        artistName = state.artist,
                        albumName = state.album,
                        positionMs = line.startMs.coerceAtLeast(0L),
                        label = verseDefaultLabel,
                        quote = line.text,
                        isVerse = true,
                    ),
                )
            },
            onLoop =
                if (loopCandidate != null && lineIndex != null) {
                    { onLoopLine(lineIndex) }
                } else {
                    null
                },
            onDismiss = onDismissPickedLine,
        )
    }

    sharingMoment?.let { moment ->
        ShareCardSheet(
            moment = moment,
            state = state,
            actions = actions,
            onDismiss = { onShareMoment(null) },
        )
    }
}

/**
 * In-stage lyrics view used by unified player layouts: compact top toolbar (source picker, word
 * sync indicator, capture verse and romanization) above the scrolling lyrics without duplicate
 * floating playback controls.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun EmbeddedLyricsStage(
    state: NowPlayingUiState,
    player: Player,
    actions: NowPlayingActions,
    ink: Color,
    field: Color,
    modifier: Modifier = Modifier,
) {
    val shown = state.lyrics
    val lyrics = shown.lyrics
    val settings = state.settings
    val bySinger = settings.singerColors
    val colors = remember(bySinger) { LyricColors.on(ink = NightInk, background = Night, bySinger) }
    val playPause = rememberPlayPauseButtonState(player)
    val progress = rememberProgressStateWithTickInterval(player)
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current

    var pickingSource by rememberSaveable { mutableStateOf(false) }
    var pickingMotion by rememberSaveable { mutableStateOf(false) }
    var pickingReadingMode by rememberSaveable { mutableStateOf(false) }
    var tuningOffset by rememberSaveable(state.nowPlayingId) { mutableStateOf(false) }
    var captureMode by rememberSaveable { mutableStateOf(false) }
    var pickedLine by remember { mutableStateOf<LyricLine?>(null) }
    var sharingMoment by remember { mutableStateOf<TrackMoment?>(null) }

    val savedVerses =
        remember(state.moments) {
            state.moments.filter { it.isVerse }.mapTo(HashSet()) { it.quote.trim().lowercase() }
        }
    val stanzaController =
        rememberStanzaLoopController(
            state = state,
            player = player,
            actions = actions,
            playPauseShowPlay = playPause.showPlay,
            onResumePlayback = { playPause.onClick() },
            currentPositionMs = { progress.currentPositionMs },
        )

    LyricsModals(
        state = state,
        actions = actions,
        pickingSource = pickingSource,
        onDismissSource = { pickingSource = false },
        pickedLine = pickedLine,
        onDismissPickedLine = { pickedLine = null },
        sharingMoment = sharingMoment,
        onShareMoment = { sharingMoment = it },
        onLoopLine = stanzaController.onStart,
    )

    if (pickingMotion) {
        LyricsMotionSheet(
            current = settings.lyricsMotion,
            onPick = { motion -> actions.updateSettings { it.copy(lyricsMotion = motion) } },
            onDismiss = { pickingMotion = false },
        )
    }

    if (pickingReadingMode) {
        LyricsReadingModeSheet(
            current = settings.lyricsReadingMode,
            onPick = { mode -> actions.updateSettings { it.copy(lyricsReadingMode = mode) } },
            onDismiss = { pickingReadingMode = false },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        val activeSource = shown.showingFrom ?: shown.source
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Margin, vertical = 6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                    Modifier
                        .border(1.dp, ink.copy(alpha = 0.16f))
                        .pressable(
                            onClick = {
                                DmtHaptics.tick(view, haptics)
                                actions.refreshLyricsSources()
                                pickingSource = true
                            },
                            label = stringResource(activeSource.label),
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(activeSource.label),
                    style = MaterialTheme.typography.labelMedium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                DmtIcon(
                    icon = DmtIcons.ChevronDown,
                    tint = ink.secondary(field),
                    size = 14.dp,
                )
            }
            if (lyrics != null) {
                val motionOn = settings.lyricsMotion != LyricsMotionStyle.CLASSIC
                val motionFill =
                    if (motionOn) coverPalette.highlight.copy(alpha = 0.14f) else Color.Transparent
                val motionBorder =
                    if (motionOn) coverPalette.highlight.copy(alpha = 0.36f) else ink.copy(alpha = 0.16f)
                val motionInk = if (motionOn) coverPalette.highlight else ink.secondary(field)
                DmtIcon(
                    icon = DmtIcons.SyncWave,
                    tint = motionInk,
                    size = 16.dp,
                    description = stringResource(R.string.settings_lyrics_motion),
                    modifier =
                        Modifier
                            .background(motionFill)
                            .border(1.dp, motionBorder)
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    pickingMotion = true
                                },
                                label = stringResource(R.string.settings_lyrics_motion),
                            )
                            .padding(6.dp),
                )
            }
            if (lyrics?.synced == true && state.track != null) {
                val syncActive = tuningOffset || shown.offsetMs != 0L
                val syncLabel =
                    if (shown.offsetMs != 0L) {
                        formatLyricsOffsetMs(shown.offsetMs)
                    } else {
                        stringResource(R.string.lyrics_sync_chip)
                    }
                WordToggle(
                    label = syncLabel,
                    on = syncActive,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        tuningOffset = !tuningOffset
                    },
                    ink = if (syncActive) coverPalette.highlight else ink,
                    field = field,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (lyrics?.hasTranslationOrTransliteration() == true || shown.linkedTranslationName != null) {
                WordToggle(
                    label = stringResource(settings.lyricsReadingMode.label),
                    on = settings.lyricsReadingMode != LyricsReadingMode.ORIGINAL,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        pickingReadingMode = true
                    },
                    ink = ink,
                    field = field,
                )
            }
            if (lyrics?.lines?.any { it.transliteration != null } == true &&
                settings.lyricsReadingMode != LyricsReadingMode.ROMANIZED_TRANSLATION
            ) {
                WordToggle(
                    label = stringResource(R.string.lyrics_romanized),
                    on = settings.romanizedLyrics,
                    onClick = {
                        actions.updateSettings { it.copy(romanizedLyrics = !it.romanizedLyrics) }
                    },
                    ink = ink,
                    field = field,
                )
            }
            if (lyrics != null) {
                val activeFill =
                    if (captureMode) coverPalette.highlight else ink.copy(alpha = 0.08f)
                val activeInk = if (captureMode) Night else ink
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier =
                        Modifier
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    captureMode = !captureMode
                                },
                                label = stringResource(R.string.lyrics_capture_verse),
                            )
                            .background(activeFill)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    DmtIcon(icon = DmtIcons.Bookmark, tint = activeInk, size = 16.dp)
                    Text(
                        text = stringResource(R.string.lyrics_capture_verse),
                        style = MaterialTheme.typography.labelSmall,
                        color = activeInk,
                        maxLines = 1,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = tuningOffset && lyrics?.synced == true && state.track != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            LyricsOffsetBar(
                offsetMs = shown.offsetMs,
                accent = coverPalette.highlight,
                ink = ink,
                field = field,
                onNudge = actions::nudgeLyricsOffset,
                onReset = actions::resetLyricsOffset,
                modifier = Modifier.padding(horizontal = Margin, vertical = 6.dp),
            )
        }
        AnimatedVisibility(
            visible = stanzaController.active,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            LyricsPracticeBar(
                abLoop = state.abLoop,
                verseCount = stanzaController.verseCount,
                extending = stanzaController.extending,
                currentSpeed = stanzaController.currentSpeed,
                accent = coverPalette.highlight,
                ink = ink,
                field = field,
                onJumpToStart = stanzaController.onJumpToStart,
                onPickSpeed = stanzaController.onPickSpeed,
                onClear = stanzaController.onClear,
                modifier = Modifier.padding(horizontal = Margin, vertical = 6.dp),
            )
        }
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(1.dp)
                    .padding(horizontal = Margin)
                    .background(ink.copy(alpha = 0.10f)),
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = Margin)) {
            if (lyrics != null) {
                val effectiveMotion =
                    resolveEffectiveLyricsMotion(
                        settings.lyricsMotion,
                        LocalResolvedAmbientScene.current ?: settings.ambientScene,
                    )
                val energy =
                    remember(state.waveform, state.durationMs, progress) {
                        { trackEnergyAt(state.waveform, progress.currentPositionMs, state.durationMs) }
                    }
                val effectivePosition =
                    remember(progress, shown.offsetMs) {
                        derivedStateOf {
                            effectiveLyricPositionMs(
                                playbackMs = progress.currentPositionMs,
                                offsetMs = shown.offsetMs,
                                leadMs = LEAD_MS,
                            )
                        }
                    }
                LyricsView(
                    lyrics = lyrics,
                    trackId = state.nowPlayingId,
                    position = effectivePosition,
                    durationMs = state.durationMs,
                    offsetMs = shown.offsetMs,
                    abLoop = state.abLoop,
                    mediaId = state.nowPlayingId,
                    stanzaLoopActive = stanzaController.active,
                    onStartStanzaLoop = stanzaController.onStart,
                    onExtendStanzaLoop = stanzaController.onExtend,
                    readingMode = settings.lyricsReadingMode,
                    romanized = settings.romanizedLyrics,
                    colors = colors,
                    captureMode = captureMode,
                    savedVerses = savedVerses,
                    onSeek = {
                        actions.seek(it)
                        if (playPause.showPlay) playPause.onClick()
                    },
                    onSelectVerse = { line ->
                        DmtHaptics.heavy(view, haptics)
                        pickedLine = line
                    },
                    motion = effectiveMotion,
                    accent = coverPalette.highlight,
                    energy = energy,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val title =
                    if (shown.fetching) R.string.lyrics_fetching else R.string.lyrics_none_title
                EmptyState(
                    title = stringResource(title),
                    body = stringResource(R.string.lyrics_none_body),
                    ink = NightInk,
                )
            }
        }
    }
}

/** The lyrics with floating playback controls, verse saving and source/romanization toggles. */
@OptIn(UnstableApi::class)
@Composable
internal fun LyricsPage(state: NowPlayingUiState, player: Player, actions: NowPlayingActions) {
    val shown = state.lyrics
    val lyrics = shown.lyrics
    val settings = state.settings
    val bySinger = settings.singerColors
    val colors = remember(bySinger) { LyricColors.on(ink = NightInk, background = Night, bySinger) }
    val controls = rememberLyricsControlsState()
    val playPause = rememberPlayPauseButtonState(player)
    val progress = rememberProgressStateWithTickInterval(player)
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current

    var pickingSource by rememberSaveable { mutableStateOf(false) }
    var pickingMotion by rememberSaveable { mutableStateOf(false) }
    var pickingReadingMode by rememberSaveable { mutableStateOf(false) }
    var tuningOffset by rememberSaveable(state.nowPlayingId) { mutableStateOf(false) }
    var captureMode by rememberSaveable { mutableStateOf(false) }
    var pickedLine by remember { mutableStateOf<LyricLine?>(null) }
    var sharingMoment by remember { mutableStateOf<TrackMoment?>(null) }

    val savedVerses =
        remember(state.moments) {
            state.moments.filter { it.isVerse }.mapTo(HashSet()) { it.quote.trim().lowercase() }
        }
    val stanzaController =
        rememberStanzaLoopController(
            state = state,
            player = player,
            actions = actions,
            playPauseShowPlay = playPause.showPlay,
            onResumePlayback = { playPause.onClick() },
            currentPositionMs = { progress.currentPositionMs },
        )

    LyricsModals(
        state = state,
        actions = actions,
        pickingSource = pickingSource,
        onDismissSource = { pickingSource = false },
        pickedLine = pickedLine,
        onDismissPickedLine = { pickedLine = null },
        sharingMoment = sharingMoment,
        onShareMoment = { sharingMoment = it },
        onLoopLine = stanzaController.onStart,
    )

    if (pickingMotion) {
        LyricsMotionSheet(
            current = settings.lyricsMotion,
            onPick = { motion -> actions.updateSettings { it.copy(lyricsMotion = motion) } },
            onDismiss = { pickingMotion = false },
        )
    }

    if (pickingReadingMode) {
        LyricsReadingModeSheet(
            current = settings.lyricsReadingMode,
            onPick = { mode -> actions.updateSettings { it.copy(lyricsReadingMode = mode) } },
            onDismiss = { pickingReadingMode = false },
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = Margin)) {
        Box(modifier = Modifier.weight(1f).revealsControls(controls)) {
            if (lyrics != null) {
                val effectiveMotion =
                    resolveEffectiveLyricsMotion(
                        settings.lyricsMotion,
                        LocalResolvedAmbientScene.current ?: settings.ambientScene,
                    )
                val energy =
                    remember(state.waveform, state.durationMs, progress) {
                        { trackEnergyAt(state.waveform, progress.currentPositionMs, state.durationMs) }
                    }
                val effectivePosition =
                    remember(progress, shown.offsetMs) {
                        derivedStateOf {
                            effectiveLyricPositionMs(
                                playbackMs = progress.currentPositionMs,
                                offsetMs = shown.offsetMs,
                                leadMs = LEAD_MS,
                            )
                        }
                    }
                LyricsView(
                    lyrics = lyrics,
                    trackId = state.nowPlayingId,
                    position = effectivePosition,
                    durationMs = state.durationMs,
                    offsetMs = shown.offsetMs,
                    abLoop = state.abLoop,
                    mediaId = state.nowPlayingId,
                    stanzaLoopActive = stanzaController.active,
                    onStartStanzaLoop = stanzaController.onStart,
                    onExtendStanzaLoop = stanzaController.onExtend,
                    readingMode = settings.lyricsReadingMode,
                    romanized = settings.romanizedLyrics,
                    colors = colors,
                    captureMode = captureMode,
                    savedVerses = savedVerses,
                    onSeek = {
                        actions.seek(it)
                        if (playPause.showPlay) playPause.onClick()
                    },
                    onSelectVerse = { line ->
                        DmtHaptics.heavy(view, haptics)
                        pickedLine = line
                    },
                    motion = effectiveMotion,
                    accent = coverPalette.highlight,
                    energy = energy,
                    modifier = Modifier.fillMaxSize(),
                )
        LyricsControls(
            durationMs = state.durationMs,
            player = player,
            controls = controls,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
        )
    } else {
        val title =
            if (shown.fetching) R.string.lyrics_fetching else R.string.lyrics_none_title
        EmptyState(
            title = stringResource(title),
            body = stringResource(R.string.lyrics_none_body),
            ink = NightInk,
        )
    }
}
AnimatedVisibility(
    visible = stanzaController.active,
    enter = expandVertically() + fadeIn(),
    exit = shrinkVertically() + fadeOut(),
) {
    LyricsPracticeBar(
        abLoop = state.abLoop,
        verseCount = stanzaController.verseCount,
        extending = stanzaController.extending,
        currentSpeed = stanzaController.currentSpeed,
        accent = coverPalette.highlight,
        ink = NightInk,
        field = Night,
        onJumpToStart = stanzaController.onJumpToStart,
        onPickSpeed = stanzaController.onPickSpeed,
        onClear = stanzaController.onClear,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}
AnimatedVisibility(
    visible = tuningOffset && lyrics?.synced == true && state.track != null,
    enter = expandVertically() + fadeIn(),
    exit = shrinkVertically() + fadeOut(),
) {
    LyricsOffsetBar(
        offsetMs = shown.offsetMs,
        accent = coverPalette.highlight,
        ink = NightInk,
        field = Night,
        onNudge = actions::nudgeLyricsOffset,
        onReset = actions::resetLyricsOffset,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 4.dp),
        ) {
            val source = shown.showingFrom ?: shown.source
            TextLink(
                label = stringResource(R.string.lyrics_from, stringResource(source.label)),
                color = NightInk,
                onClick = {
                    actions.refreshLyricsSources()
                    pickingSource = true
                },
            )
            if (lyrics != null) {
                WordToggle(
                    label = stringResource(settings.lyricsMotion.label),
                    on = settings.lyricsMotion != LyricsMotionStyle.CLASSIC,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        pickingMotion = true
                    },
                    ink = NightInk,
                    field = Night,
                )
            }
            if (lyrics != null) {
                WordToggle(
                    label = stringResource(R.string.lyrics_capture_verse),
                    on = captureMode,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        captureMode = !captureMode
                    },
                    ink = NightInk,
                    field = Night,
                )
            }
            if (lyrics?.synced == true && state.track != null) {
                val syncLabel =
                    if (shown.offsetMs != 0L) {
                        formatLyricsOffsetMs(shown.offsetMs)
                    } else {
                        stringResource(R.string.lyrics_sync_chip)
                    }
                WordToggle(
                    label = syncLabel,
                    on = tuningOffset || shown.offsetMs != 0L,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        tuningOffset = !tuningOffset
                    },
                    ink = NightInk,
                    field = Night,
                )
            }
            if (lyrics?.hasTranslationOrTransliteration() == true || shown.linkedTranslationName != null) {
                WordToggle(
                    label = stringResource(settings.lyricsReadingMode.label),
                    on = settings.lyricsReadingMode != LyricsReadingMode.ORIGINAL,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        pickingReadingMode = true
                    },
                    ink = NightInk,
                    field = Night,
                )
            }
            if (lyrics?.lines?.any { it.transliteration != null } == true &&
                settings.lyricsReadingMode != LyricsReadingMode.ROMANIZED_TRANSLATION
            ) {
                WordToggle(
                    label = stringResource(R.string.lyrics_romanized),
                    on = settings.romanizedLyrics,
                    onClick = {
                        actions.updateSettings { it.copy(romanizedLyrics = !it.romanizedLyrics) }
                    },
                    ink = NightInk,
                    field = Night,
                )
            }
        }
    }
}

@Composable
private fun VerseActionSheet(
    line: LyricLine,
    synced: Boolean,
    canSave: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onLoop: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = line.text,
            meta = if (synced && line.startMs >= 0L) line.startMs.asTime() else null,
        )
        if (canSave) {
            SheetAction(
                DmtIcons.Bookmark,
                stringResource(R.string.verse_action_save),
                onClick = {
                    onSave()
                    dismiss()
                },
            )
        }
        SheetAction(
            DmtIcons.Share,
            stringResource(R.string.verse_action_share),
            onClick = {
                onShare()
                dismiss()
            },
        )
        if (onLoop != null) {
            SheetAction(
                DmtIcons.Repeat,
                stringResource(R.string.verse_action_loop),
                onClick = {
                    onLoop()
                    dismiss()
                },
            )
        }
    }
}

@get:StringRes
internal val LyricsSource.label: Int
    get() =
        when (this) {
            LyricsSource.EMBEDDED -> R.string.lyrics_source_embedded
            LyricsSource.LOCAL -> R.string.lyrics_source_local
            LyricsSource.LRCLIB -> R.string.lyrics_source_lrclib
            LyricsSource.LRC_RED -> R.string.lyrics_source_lrc_red
        }
