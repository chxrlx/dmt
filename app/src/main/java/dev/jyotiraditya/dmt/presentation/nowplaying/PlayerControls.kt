package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.PlayPauseButtonState
import androidx.media3.ui.compose.state.rememberNextButtonState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPlaybackSpeedState
import androidx.media3.ui.compose.state.rememberPreviousButtonState
import androidx.media3.ui.compose.state.rememberRepeatButtonState
import androidx.media3.ui.compose.state.rememberSeekBackButtonState
import androidx.media3.ui.compose.state.rememberSeekForwardButtonState
import androidx.media3.ui.compose.state.rememberShuffleButtonState
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AbLoopState
import dev.jyotiraditya.dmt.domain.model.GuardedSkip
import dev.jyotiraditya.dmt.domain.model.TrackMoment
import dev.jyotiraditya.dmt.domain.model.albumSectionsForTracks
import dev.jyotiraditya.dmt.domain.model.ceilMinutes
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.IconChip
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlin.math.abs

private const val PLAY_PRESS_SCALE = 0.92f

private const val NORMAL_SPEED_TOLERANCE = 0.01f

/** Play first with previous and next beside it; shuffle and repeat at the end. */
@OptIn(UnstableApi::class)
@Composable
internal fun Transport(
    player: Player,
    steps: SeekSteps,
    field: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    haptics: Boolean = LocalHapticsEnabled.current,
    albumMode: Boolean = false,
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    onShuffleLocked: () -> Unit = {},
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit = {},
) {
    val view = LocalView.current
    val playPause = rememberPlayPauseButtonState(player)
    val previous = rememberPreviousButtonState(player)
    val next = rememberNextButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val shuffle = rememberShuffleButtonState(player)
    val repeat = rememberRepeatButtonState(player, TRANSPORT_REPEAT_MODES)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(PlayerDimens.PlayButton)
                    .onGloballyPositioned(onPlayButtonPlaced)
                    .pressable(
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            playPause.onClick()
                        },
                        enabled = playPause.isEnabled,
                        sink = PLAY_PRESS_SCALE,
                        label = stringResource(playPause.label),
                    )
                    .background(ink),
        ) {
            DmtIcon(icon = playPause.icon, tint = field, size = PlayerDimens.PlayGlyph)
        }
        Spacer(modifier = Modifier.width(PlayerDimens.PlayToSkip))
        IconTap(
            icon = DmtIcons.Prev,
            description = stringResource(R.string.player_previous),
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.PREVIOUS)
                } else {
                    DmtHaptics.click(view, haptics)
                    previous.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekBack.onClick()
                steps.onStep(-seekBack.seekBackAmountMs)
            },
            enabled = previous.isEnabled,
            ink = ink,
            size = PlayerDimens.SkipButton,
            iconSize = PlayerDimens.SkipGlyph,
        )
        IconTap(
            icon = DmtIcons.Next,
            description = stringResource(R.string.player_next),
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.NEXT)
                } else {
                    DmtHaptics.click(view, haptics)
                    next.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekForward.onClick()
                steps.onStep(seekForward.seekForwardAmountMs)
            },
            enabled = next.isEnabled,
            ink = ink,
            size = PlayerDimens.SkipButton,
            iconSize = PlayerDimens.SkipGlyph,
        )
        Spacer(modifier = Modifier.weight(1f))
        IconTap(
            icon = DmtIcons.Shuffle,
            description = stringResource(R.string.player_shuffle),
            active = !albumMode && shuffle.shuffleOn,
            onClick = {
                if (albumMode) {
                    DmtHaptics.thresholdDeactivate(view, haptics)
                    onShuffleLocked()
                } else {
                    DmtHaptics.tick(view, haptics)
                    shuffle.onClick()
                }
            },
            enabled = shuffle.isEnabled,
            ink = ink,
            field = field,
            modifier = Modifier.graphicsLayer { alpha = if (albumMode) 0.36f else 1f },
        )
        IconTap(
            icon =
                if (repeat.repeatModeState == Player.REPEAT_MODE_ONE) {
                    DmtIcons.RepeatOne
                } else {
                    DmtIcons.Repeat
                },
            description = stringResource(R.string.player_repeat),
            active = repeat.repeatModeState != Player.REPEAT_MODE_OFF,
            onClick = {
                DmtHaptics.tick(view, haptics)
                repeat.onClick()
            },
            enabled = repeat.isEnabled,
            ink = ink,
            field = field,
        )
    }
}

/** Single compact transport row used when lyrics, queue or details occupy the main stage. */
@OptIn(UnstableApi::class)
@Composable
internal fun CompactTransport(
    player: Player,
    steps: SeekSteps,
    field: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    haptics: Boolean = LocalHapticsEnabled.current,
    albumMode: Boolean = false,
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    onShuffleLocked: () -> Unit = {},
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit = {},
) {
    val view = LocalView.current
    val playPause = rememberPlayPauseButtonState(player)
    val previous = rememberPreviousButtonState(player)
    val next = rememberNextButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val shuffle = rememberShuffleButtonState(player)
    val repeat = rememberRepeatButtonState(player, TRANSPORT_REPEAT_MODES)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(44.dp)
                    .onGloballyPositioned(onPlayButtonPlaced)
                    .pressable(
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            playPause.onClick()
                        },
                        enabled = playPause.isEnabled,
                        sink = PLAY_PRESS_SCALE,
                        label = stringResource(playPause.label),
                    )
                    .background(ink),
        ) {
            DmtIcon(icon = playPause.icon, tint = field, size = 24.dp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        IconTap(
            icon = DmtIcons.Prev,
            description = stringResource(R.string.player_previous),
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.PREVIOUS)
                } else {
                    DmtHaptics.click(view, haptics)
                    previous.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekBack.onClick()
                steps.onStep(-seekBack.seekBackAmountMs)
            },
            enabled = previous.isEnabled,
            ink = ink,
            size = 40.dp,
            iconSize = 24.dp,
        )
        IconTap(
            icon = DmtIcons.Next,
            description = stringResource(R.string.player_next),
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.NEXT)
                } else {
                    DmtHaptics.click(view, haptics)
                    next.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekForward.onClick()
                steps.onStep(seekForward.seekForwardAmountMs)
            },
            enabled = next.isEnabled,
            ink = ink,
            size = 40.dp,
            iconSize = 24.dp,
        )
        Spacer(modifier = Modifier.weight(1f))
        IconTap(
            icon = DmtIcons.Shuffle,
            description = stringResource(R.string.player_shuffle),
            active = !albumMode && shuffle.shuffleOn,
            onClick = {
                if (albumMode) {
                    DmtHaptics.thresholdDeactivate(view, haptics)
                    onShuffleLocked()
                } else {
                    DmtHaptics.tick(view, haptics)
                    shuffle.onClick()
                }
            },
            enabled = shuffle.isEnabled,
            ink = ink,
            field = field,
            size = 40.dp,
            iconSize = 20.dp,
            modifier = Modifier.graphicsLayer { alpha = if (albumMode) 0.36f else 1f },
        )
        IconTap(
            icon =
                if (repeat.repeatModeState == Player.REPEAT_MODE_ONE) {
                    DmtIcons.RepeatOne
                } else {
                    DmtIcons.Repeat
                },
            description = stringResource(R.string.player_repeat),
            active = repeat.repeatModeState != Player.REPEAT_MODE_OFF,
            onClick = {
                DmtHaptics.tick(view, haptics)
                repeat.onClick()
            },
            enabled = repeat.isEnabled,
            ink = ink,
            field = field,
            size = 40.dp,
            iconSize = 20.dp,
        )
    }
}

/** The repeat modes a tap steps through, in order. */
internal val TRANSPORT_REPEAT_MODES =
    listOf(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE)

/** The icon for what a tap does: play, or pause. */
@get:OptIn(UnstableApi::class)
internal val PlayPauseButtonState.icon: Int
    get() = if (showPlay) DmtIcons.Play else DmtIcons.Pause

/** The name of what a tap does. */
@get:OptIn(UnstableApi::class)
internal val PlayPauseButtonState.label: Int
    get() = if (showPlay) R.string.player_play else R.string.player_pause

/** A play or pause button for [player], in [ink]. */
@OptIn(UnstableApi::class)
@Composable
internal fun PlayPauseTap(
    player: Player,
    ink: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val playPause = rememberPlayPauseButtonState(player)
    IconTap(
        icon = playPause.icon,
        description = stringResource(playPause.label),
        onClick = {
            DmtHaptics.click(view, haptics)
            playPause.onClick()
        },
        enabled = playPause.isEnabled,
        ink = ink,
        size = size,
        iconSize = iconSize,
        modifier = modifier,
    )
}

/** The sleep timer and speed chips, and the queue with how many tracks are left. */
@OptIn(UnstableApi::class)
@Composable
internal fun Extras(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    ink: Color,
    actions: NowPlayingActions,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(PlayerDimens.ToggleGap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        PlayerUtilityChips(
            state = state,
            player = player,
            field = field,
            ink = ink,
            actions = actions,
        )
        Spacer(modifier = Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(PlayerDimens.ToggleGap, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.widthIn(min = PlayerDimens.QueueTarget)
                    .pressable(onClick = onOpenQueue, label = stringResource(R.string.queue_title))
                    .padding(vertical = PlayerDimens.ToggleGap),
        ) {
            val left = (state.queue.size - state.queuePosition - 1).coerceAtLeast(0)
            if (left > 0) Text(text = "$left", style = Numerals, color = ink.secondary(field))
            DmtIcon(icon = DmtIcons.Queue, tint = ink, size = PlayerDimens.QueueGlyph)
        }
    }
}

/** Sleep timer, speed, album mode and moments/A-B chips with their shared modal sheets. */
@OptIn(UnstableApi::class)
@Composable
internal fun PlayerUtilityChips(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    ink: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    spacing: Dp = PlayerDimens.ToggleGap,
) {
    var sheet by rememberSaveable { mutableStateOf<ExtraSheet?>(null) }
    var sharingMoment by remember { mutableStateOf<TrackMoment?>(null) }
    val speed = rememberPlaybackSpeedState(player).playbackSpeed
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val albumMode = state.settings.albumMode
    val abLoop =
        if (state.abLoop.mediaId == state.nowPlayingId) state.abLoop else AbLoopState()
    val currentSection =
        state.track?.let { track ->
            val album = state.library.albumOf(track) ?: return@let null
            albumSectionsForTracks(album.tracks)[track.id]
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        IconChip(
            icon = DmtIcons.Sleep,
            description = stringResource(R.string.sleep_title),
            value =
                sleepLeft(state.sleep)?.let { left ->
                    if (left > 0L) {
                        stringResource(R.string.sleep_minutes, left.ceilMinutes())
                    } else {
                        stringResource(R.string.sleep_song_end)
                    }
                },
            on = state.sleep.on,
            onClick = { sheet = ExtraSheet.SLEEP },
            ink = ink,
            field = field,
        )
        val speedChanged = abs(speed - 1f) > NORMAL_SPEED_TOLERANCE
        val speedLabel = stringResource(R.string.speed_value, speed.speedLabel())
        IconChip(
            icon = DmtIcons.Speed,
            description = stringResource(R.string.speed_title),
            value = speedLabel.takeIf { speedChanged },
            on = speedChanged,
            onClick = { sheet = ExtraSheet.SPEED },
            ink = ink,
            field = field,
        )
        IconChip(
            icon = DmtIcons.Disc,
            description = stringResource(R.string.album_mode_title),
            value =
                if (albumMode) {
                    currentSection?.let { albumSectionShortLabel(it) }
                        ?: stringResource(R.string.album_mode_short)
                } else {
                    null
                },
            on = albumMode,
            onClick = {
                DmtHaptics.tick(view, haptics)
                sheet = ExtraSheet.ALBUM_MODE
            },
            ink = ink,
            field = field,
        )
        IconChip(
            icon = DmtIcons.Bookmark,
            description = stringResource(R.string.moments_title),
            value =
                when {
                    abLoop.isActive -> stringResource(R.string.ab_loop_chip_active)
                    abLoop.hasStart -> stringResource(R.string.ab_loop_chip_armed)
                    state.moments.isNotEmpty() -> "${state.moments.size}"
                    else -> null
                },
            on = abLoop.isActive || abLoop.hasStart,
            onClick = {
                DmtHaptics.tick(view, haptics)
                sheet = ExtraSheet.MOMENTS
            },
            ink = ink,
            field = field,
        )
    }
    when (sheet) {
        ExtraSheet.SLEEP -> SleepSheet(state, actions, onDismiss = { sheet = null })
        ExtraSheet.SPEED -> SpeedSheet(state, speed, actions, onDismiss = { sheet = null })
        ExtraSheet.ALBUM_MODE -> AlbumModeSheet(state, actions, onDismiss = { sheet = null })
        ExtraSheet.MOMENTS ->
            MomentsSheet(
                state = state,
                player = player,
                actions = actions,
                onShareMoment = { moment ->
                    sheet = null
                    sharingMoment = moment
                },
                onDismiss = { sheet = null },
            )
        null -> Unit
    }
    sharingMoment?.let { moment ->
        ShareCardSheet(
            moment = moment,
            state = state,
            actions = actions,
            onDismiss = { sharingMoment = null },
        )
    }
}

private enum class ExtraSheet {
    SLEEP,
    SPEED,
    ALBUM_MODE,
    MOMENTS,
}
