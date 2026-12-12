package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.LyricsSource
import dev.jyotiraditya.dmt.domain.model.TrackMoment
import dev.jyotiraditya.dmt.domain.model.normalizeAbLoop
import dev.jyotiraditya.dmt.domain.model.trackMemoryKey
import dev.jyotiraditya.dmt.presentation.nowplaying.LyricsSourceSheet
import dev.jyotiraditya.dmt.presentation.nowplaying.NowPlayingActions
import dev.jyotiraditya.dmt.presentation.nowplaying.NowPlayingUiState
import dev.jyotiraditya.dmt.presentation.nowplaying.ShareCardSheet
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.EmptyState
import dev.jyotiraditya.dmt.ui.components.SheetAction
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.WordToggle
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asTime
import dev.jyotiraditya.lyrics.LyricLine

/** How far ahead of the reported position words are lit, to cover display latency. */
private const val LEAD_MS = 80L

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

    var pickingSource by rememberSaveable { mutableStateOf(false) }
    var captureMode by rememberSaveable { mutableStateOf(false) }
    var pickedLine by remember { mutableStateOf<LyricLine?>(null) }
    var sharingMoment by remember { mutableStateOf<TrackMoment?>(null) }

    val savedVerses =
        remember(state.moments) {
            state.moments.filter { it.isVerse }.mapTo(HashSet()) { it.quote.trim().lowercase() }
        }
    val verseDefaultLabel = stringResource(R.string.verse_default_label)

    if (pickingSource) {
        LyricsSourceSheet(
            trackTitle = state.title,
            current = shown.showingFrom ?: shown.source,
            sources = shown.sources,
            onPick = actions::pickLyricsSource,
            onDismiss = { pickingSource = false },
        )
    }

    pickedLine?.let { line ->
        val loopable =
            lyrics?.synced == true &&
                line.startMs >= 0L &&
                line.endMs > line.startMs &&
                state.nowPlayingId != null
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
                sharingMoment =
                    TrackMoment(
                        trackKey = track?.let(::trackMemoryKey).orEmpty(),
                        trackTitle = state.title,
                        artistName = state.artist,
                        albumName = state.album,
                        positionMs = line.startMs.coerceAtLeast(0L),
                        label = verseDefaultLabel,
                        quote = line.text,
                        isVerse = true,
                    )
            },
            onLoop =
                if (loopable) {
                    {
                        DmtHaptics.click(view, haptics)
                        actions.setAbLoop(
                            normalizeAbLoop(
                                mediaId = state.nowPlayingId,
                                startMs = line.startMs,
                                endMs = line.endMs,
                                durationMs = state.durationMs,
                            ),
                        )
                        actions.seekToMs(line.startMs)
                    }
                } else {
                    null
                },
            onDismiss = { pickedLine = null },
        )
    }

    sharingMoment?.let { moment ->
        ShareCardSheet(
            moment = moment,
            state = state,
            actions = actions,
            onDismiss = { sharingMoment = null },
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = Margin)) {
        Box(modifier = Modifier.weight(1f).revealsControls(controls)) {
            if (lyrics != null) {
                LyricsView(
                    lyrics = lyrics,
                    trackId = state.nowPlayingId,
                    position =
                        remember(progress) {
                            derivedStateOf { progress.currentPositionMs + LEAD_MS }
                        },
                    durationMs = state.durationMs,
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
            if (lyrics?.lines?.any { it.transliteration != null } == true) {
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
