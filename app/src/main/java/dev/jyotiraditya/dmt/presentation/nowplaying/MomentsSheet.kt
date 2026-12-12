package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AbLoopState
import dev.jyotiraditya.dmt.domain.model.TrackMoment
import dev.jyotiraditya.dmt.domain.model.normalizeAbLoop
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.FilledField
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.WordToggle
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asTime

/** Manages A-B fragment looping, bookmarked timestamps and saved lyric verses for the current song. */
@OptIn(UnstableApi::class)
@Composable
internal fun MomentsSheet(
    state: NowPlayingUiState,
    player: Player,
    actions: NowPlayingActions,
    onShareMoment: (TrackMoment) -> Unit,
    onDismiss: () -> Unit,
) {
    val progress = rememberProgressStateWithTickInterval(player, tickIntervalMs = 250L)
    val currentPosMs = progress.currentPositionMs.coerceAtLeast(0L)
    val durationMs = state.durationMs.coerceAtLeast(currentPosMs)
    val mediaId = state.nowPlayingId
    val abLoop =
        if (state.abLoop.mediaId == mediaId) state.abLoop else AbLoopState()

    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    val presets =
        listOf(
            stringResource(R.string.moment_preset_bridge),
            stringResource(R.string.moment_preset_solo),
            stringResource(R.string.moment_preset_chorus),
            stringResource(R.string.moment_preset_drop),
            stringResource(R.string.moment_preset_outro),
        )
    val labelState = rememberTextFieldState()
    var selectedPreset by remember { mutableStateOf<String?>(null) }
    val defaultMomentLabel = stringResource(R.string.moment_default_label)
    val defaultLoopLabel = stringResource(R.string.moment_loop_default_label)

    DmtSheet(onDismiss = onDismiss) {
        val statusMeta =
            when {
                abLoop.isActive ->
                    stringResource(
                        R.string.ab_loop_active_meta,
                        checkNotNull(abLoop.startMs).asTime(),
                        checkNotNull(abLoop.endMs).asTime(),
                    )

                abLoop.hasStart ->
                    stringResource(R.string.ab_loop_armed_meta, checkNotNull(abLoop.startMs).asTime())

                state.moments.isNotEmpty() ->
                    state.moments.size.toString() + " · " + currentPosMs.asTime()

                else -> currentPosMs.asTime()
            }
        SheetHeader(
            title = stringResource(R.string.moments_title),
            meta = statusMeta,
        )

        // A -> B loop controller card.
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Margin, vertical = 6.dp)
                    .background(Surface2)
                    .padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.ab_loop_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = Muted,
                    modifier = Modifier.weight(1f),
                )
                if (abLoop.hasStart) {
                    Text(
                        text =
                            if (abLoop.isActive) {
                                "${checkNotNull(abLoop.startMs).asTime()} → ${checkNotNull(abLoop.endMs).asTime()}"
                            } else {
                                "A ${checkNotNull(abLoop.startMs).asTime()}"
                            },
                        style = Numerals,
                        color = LocalAccent.current.highlight,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                WordToggle(
                    label =
                        if (abLoop.startMs != null) {
                            stringResource(R.string.ab_loop_point_a_value, abLoop.startMs.asTime())
                        } else {
                            stringResource(R.string.ab_loop_set_a)
                        },
                    on = abLoop.hasStart,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        actions.setAbLoop(
                            normalizeAbLoop(
                                mediaId = mediaId,
                                startMs = currentPosMs,
                                endMs = abLoop.endMs,
                                durationMs = durationMs,
                            ),
                        )
                    },
                    field = Ground,
                )
                WordToggle(
                    label =
                        if (abLoop.endMs != null) {
                            stringResource(R.string.ab_loop_point_b_value, abLoop.endMs.asTime())
                        } else {
                            stringResource(R.string.ab_loop_set_b)
                        },
                    on = abLoop.isActive,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        val start = abLoop.startMs ?: 0L
                        actions.setAbLoop(
                            normalizeAbLoop(
                                mediaId = mediaId,
                                startMs = start,
                                endMs = currentPosMs,
                                durationMs = durationMs,
                            ),
                        )
                    },
                    field = Ground,
                )
                if (abLoop.hasStart || abLoop.isActive) {
                    TextLink(
                        label = stringResource(R.string.ab_loop_clear),
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            actions.clearAbLoop()
                        },
                    )
                }
            }
            if (abLoop.isActive && state.track != null) {
                TextLink(
                    label = stringResource(R.string.ab_loop_save_moment),
                    onClick = {
                        DmtHaptics.click(view, haptics)
                        val start = checkNotNull(abLoop.startMs)
                        val end = checkNotNull(abLoop.endMs)
                        val chosenLabel =
                            labelState.text.toString().trim().ifBlank {
                                selectedPreset ?: defaultLoopLabel
                            }
                        actions.saveMoment(
                            positionMs = start,
                            endMs = end,
                            label = chosenLabel,
                        )
                    },
                )
            }
        }

        // Save moment timestamp form.
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin, vertical = 8.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { preset ->
                    val on = selectedPreset == preset
                    WordToggle(
                        label = preset,
                        on = on,
                        onClick = {
                            if (on) {
                                selectedPreset = null
                                labelState.edit { replace(0, length, "") }
                            } else {
                                selectedPreset = preset
                                labelState.edit { replace(0, length, preset) }
                            }
                        },
                        field = Ground,
                    )
                }
            }
            FilledField(
                label = stringResource(R.string.moment_label_field),
                state = labelState,
                hint = stringResource(R.string.moment_label_hint),
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
                onDone = {
                    if (state.track != null) {
                        val chosen =
                            labelState.text.toString().trim().ifBlank {
                                selectedPreset ?: defaultMomentLabel
                            }
                        actions.saveMoment(positionMs = currentPosMs, label = chosen)
                        labelState.edit { replace(0, length, "") }
                        selectedPreset = null
                    }
                },
            )
            Block(
                label = stringResource(R.string.moment_save_at, currentPosMs.asTime()),
                icon = DmtIcons.Bookmark,
                enabled = state.track != null,
                onClick = {
                    DmtHaptics.click(view, haptics)
                    val chosen =
                        labelState.text.toString().trim().ifBlank {
                            selectedPreset ?: defaultMomentLabel
                        }
                    actions.saveMoment(positionMs = currentPosMs, label = chosen)
                    labelState.edit { replace(0, length, "") }
                    selectedPreset = null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Saved moments & verses for this track.
        Text(
            text = stringResource(R.string.moments_saved_section),
            style = MaterialTheme.typography.labelMedium,
            color = Muted,
            modifier = Modifier.padding(horizontal = Margin, vertical = 6.dp),
        )
        if (state.moments.isEmpty()) {
            Text(
                text = stringResource(R.string.moments_empty),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(horizontal = Margin, vertical = 4.dp),
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                items(state.moments, key = { it.id }) { moment ->
                    SavedMomentRow(
                        moment = moment,
                        onJump = {
                            DmtHaptics.click(view, haptics)
                            if (moment.endMs != null && mediaId != null) {
                                actions.setAbLoop(
                                    normalizeAbLoop(
                                        mediaId = mediaId,
                                        startMs = moment.positionMs,
                                        endMs = moment.endMs,
                                        durationMs = durationMs,
                                    ),
                                )
                            }
                            actions.seekToMs(moment.positionMs)
                            dismiss()
                        },
                        onShare = { onShareMoment(moment) },
                        onDelete = {
                            DmtHaptics.tick(view, haptics)
                            actions.deleteMoment(moment.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedMomentRow(
    moment: TrackMoment,
    onJump: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val timeText =
        if (moment.endMs != null && moment.endMs > moment.positionMs) {
            "${moment.positionMs.asTime()}–${moment.endMs.asTime()}"
        } else {
            moment.positionMs.asTime()
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier.fillMaxWidth()
                .pressable(onClick = onJump, sink = 0.985f, label = moment.label)
                .padding(start = Margin, end = 6.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Text(
            text = timeText,
            style = Numerals,
            color = LocalAccent.current.highlight,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
            Text(
                text = moment.quote.ifBlank { moment.label },
                style = MaterialTheme.typography.bodyLarge,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (moment.quote.isNotBlank() && moment.label.isNotBlank()) {
                Text(
                    text = moment.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconTap(
            icon = DmtIcons.Share,
            description = stringResource(R.string.share_card_share),
            onClick = onShare,
            ink = Muted,
            size = 40.dp,
            iconSize = 18.dp,
        )
        IconTap(
            icon = DmtIcons.Trash,
            description = stringResource(R.string.moment_delete),
            onClick = onDelete,
            ink = Muted,
            size = 40.dp,
            iconSize = 18.dp,
        )
    }
}
