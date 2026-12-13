package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AbLoopState
import dev.jyotiraditya.dmt.domain.model.PRACTICE_SPEED_PRESETS
import dev.jyotiraditya.dmt.domain.model.formatLyricsOffsetMs
import dev.jyotiraditya.dmt.domain.model.steppedSpeed
import dev.jyotiraditya.dmt.presentation.nowplaying.PlayPauseTap
import dev.jyotiraditya.dmt.presentation.nowplaying.rememberSeekHold
import dev.jyotiraditya.dmt.presentation.nowplaying.speedLabel
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.SeekBar
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asTime
import dev.jyotiraditya.dmt.util.lingering
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration.Companion.milliseconds

/** How long the controls stay after the last touch while music plays. */
private const val CONTROLS_HOLD_MS = 3000L

/** Opacity of the ink tint that raises the controls off the lyrics background. */
private const val FIELD_TINT = 0.1f

private val CONTROLS_MAX_WIDTH = 560.dp

/** Touches on the lyrics page. */
internal class LyricsControlsState {
    private val touches =
        MutableSharedFlow<Unit>(
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /** Whether the page was touched within the last [CONTROLS_HOLD_MS]. */
    val touched: Flow<Boolean> = touches.lingering(CONTROLS_HOLD_MS.milliseconds).map { it != null }

    fun onTouch() {
        touches.tryEmit(Unit)
    }
}

@Composable
internal fun rememberLyricsControlsState(): LyricsControlsState = remember { LyricsControlsState() }

/** Reports every touch inside this element to [controls], without consuming it. */
internal fun Modifier.revealsControls(controls: LyricsControlsState): Modifier =
    pointerInput(controls) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial)
                controls.onTouch()
            }
        }
    }

/** Play/pause, seek bar and time left floating over the lyrics, shown while paused or touched. */
@OptIn(UnstableApi::class)
@Composable
internal fun LyricsControls(
    durationMs: Long,
    player: Player,
    controls: LyricsControlsState,
    modifier: Modifier = Modifier,
) {
    var width by remember { mutableIntStateOf(0) }
    val hold = rememberSeekHold(player, width)
    val clock = rememberProgressStateWithTickInterval(player, tickIntervalMs = 1000L)
    val shown = hold.shownMs(clock.currentPositionMs)
    val paused = rememberPlayPauseButtonState(player).showPlay
    val touched by controls.touched.collectAsStateWithLifecycle(false)
    val visible = paused || touched || hold.scrubbing
    val field = remember { NightInk.copy(alpha = FIELD_TINT).compositeOver(Night) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier.widthIn(max = CONTROLS_MAX_WIDTH)
                    .fillMaxWidth()
                    .background(field)
                    .padding(start = 4.dp, end = 16.dp),
        ) {
            PlayPauseTap(player = player, ink = NightInk)
            SeekBar(
                fraction = { hold.fraction },
                scrubbing = hold.scrubbing,
                ink = NightInk,
                onScrub = hold::onScrub,
                onSeek = hold::onSeek,
                modifier = Modifier.weight(1f).onSizeChanged { width = it.width },
            )
            Text(
                text = "−" + (durationMs - shown).coerceAtLeast(0).asTime(),
                style = Numerals,
                color = NightInk.secondary(Night),
            )
        }
    }
}

private val SYNC_NUDGE_STEPS_MS = listOf(-500L, -100L, 100L, 500L)

/**
 * Compact fine-tuning toolbar allowing −500 ms, −100 ms, +100 ms, +500 ms nudges and 0 ms reset
 * stored per track.
 */
@Composable
internal fun LyricsOffsetBar(
    offsetMs: Long,
    accent: Color,
    ink: Color,
    field: Color,
    onNudge: (Long) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val dim = ink.secondary(field)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .background(ink.copy(alpha = 0.06f))
                .border(1.dp, ink.copy(alpha = 0.14f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.lyrics_sync_title),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = ink,
                )
                Text(
                    text = stringResource(R.string.lyrics_sync_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = dim,
                )
            }
            Text(
                text = formatLyricsOffsetMs(offsetMs),
                style = MaterialTheme.typography.labelMedium.merge(Numerals).copy(fontWeight = FontWeight.SemiBold),
                color = if (offsetMs != 0L) accent else ink,
            )
            if (offsetMs != 0L) {
                val resetLabel = stringResource(R.string.lyrics_sync_reset)
                Text(
                    text = resetLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    modifier =
                        Modifier
                            .border(1.dp, ink.copy(alpha = 0.24f))
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onReset()
                                },
                                label = resetLabel,
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            SYNC_NUDGE_STEPS_MS.forEach { step ->
                val label = formatLyricsOffsetMs(step)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.merge(Numerals),
                    color = ink,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .weight(1f)
                            .background(ink.copy(alpha = 0.06f))
                            .border(1.dp, ink.copy(alpha = 0.16f))
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onNudge(step)
                                },
                                label = label,
                            )
                            .padding(vertical = 7.dp),
                )
            }
        }
    }
}

/** Discreet indicator badge rendered when a track has an active non-zero sync offset. */
@Composable
internal fun LyricsOffsetBadge(
    offsetMs: Long,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    if (offsetMs == 0L) return
    Text(
        text = formatLyricsOffsetMs(offsetMs),
        style = MaterialTheme.typography.labelSmall.merge(Numerals),
        color = accent,
        maxLines = 1,
        modifier =
            modifier
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.38f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * Contextual practice toolbar shown while an A→B stanza loop is active over lyrics: lets the
 * user jump back to the start of the stanza, switch pitch-locked speed (0.75× / 0.85× / 1.0×),
 * or clear the loop.
 */
@Composable
internal fun LyricsPracticeBar(
    abLoop: AbLoopState,
    verseCount: Int,
    extending: Boolean,
    currentSpeed: Float,
    accent: Color,
    ink: Color,
    field: Color,
    onJumpToStart: () -> Unit,
    onPickSpeed: (Float) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val startMs = abLoop.startMs ?: return
    val endMs = abLoop.endMs ?: return
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val dim = ink.secondary(field)
    val snappedSpeed = steppedSpeed(currentSpeed)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.08f))
                .border(1.dp, accent.copy(alpha = 0.36f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DmtIcon(
                icon = DmtIcons.Repeat,
                tint = accent,
                size = 16.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                val heading =
                    if (verseCount > 0) {
                        "${stringResource(R.string.ab_loop_chip_active)} · " +
                            pluralStringResource(R.plurals.lyrics_practice_verses, verseCount, verseCount)
                    } else {
                        "${stringResource(R.string.ab_loop_chip_active)} · ${stringResource(R.string.lyrics_practice_title)}"
                    }
                Text(
                    text = heading,
                    style = MaterialTheme.typography.labelMedium.merge(Numerals).copy(fontWeight = FontWeight.SemiBold),
                    color = ink,
                    maxLines = 1,
                )
                val sub =
                    if (extending) {
                        stringResource(R.string.lyrics_practice_extend_hint)
                    } else {
                        "${startMs.asTime()} → ${endMs.asTime()}"
                    }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.merge(Numerals),
                    color = dim,
                    maxLines = 1,
                )
            }
            val restartLabel = stringResource(R.string.lyrics_practice_restart)
            DmtIcon(
                icon = DmtIcons.Prev,
                tint = ink,
                size = 18.dp,
                description = restartLabel,
                modifier =
                    Modifier
                        .border(1.dp, ink.copy(alpha = 0.22f))
                        .pressable(
                            onClick = {
                                DmtHaptics.tick(view, haptics)
                                onJumpToStart()
                            },
                            label = restartLabel,
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
            )
            val clearLabel = stringResource(R.string.lyrics_practice_clear)
            Text(
                text = clearLabel,
                style = MaterialTheme.typography.labelSmall,
                color = ink,
                modifier =
                    Modifier
                        .border(1.dp, ink.copy(alpha = 0.22f))
                        .pressable(
                            onClick = {
                                DmtHaptics.tick(view, haptics)
                                onClear()
                            },
                            label = clearLabel,
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.lyrics_practice_speed),
                style = MaterialTheme.typography.labelSmall,
                color = dim,
            )
            PRACTICE_SPEED_PRESETS.forEach { preset ->
                val active = snappedSpeed == preset
                val label = stringResource(R.string.speed_value, preset.speedLabel())
                Text(
                    text = label,
                    style =
                        MaterialTheme.typography.labelSmall.merge(Numerals).copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    color = if (active) accent else ink,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .weight(1f)
                            .background(
                                if (active) accent.copy(alpha = 0.16f) else ink.copy(alpha = 0.05f),
                            )
                            .border(
                                1.dp,
                                if (active) accent.copy(alpha = 0.55f) else ink.copy(alpha = 0.16f),
                            )
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onPickSpeed(preset)
                                },
                                label = label,
                            )
                            .padding(vertical = 6.dp),
                )
            }
        }
    }
}
