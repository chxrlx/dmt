package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled

@get:StringRes
internal val LyricsMotionStyle.label: Int
    get() =
        when (this) {
            LyricsMotionStyle.KINETIC_BOUNCE -> R.string.lyrics_motion_kinetic_bounce
            LyricsMotionStyle.SHINKAI_GLOW -> R.string.lyrics_motion_shinkai_glow
            LyricsMotionStyle.CUT_IMPACT -> R.string.lyrics_motion_cut_impact
            LyricsMotionStyle.WAVE_DRIFT -> R.string.lyrics_motion_wave_drift
            LyricsMotionStyle.SCENE_SYNC -> R.string.lyrics_motion_scene_sync
            LyricsMotionStyle.CLASSIC -> R.string.lyrics_motion_classic
        }

@get:StringRes
private val LyricsMotionStyle.hint: Int
    get() =
        when (this) {
            LyricsMotionStyle.KINETIC_BOUNCE -> R.string.lyrics_motion_kinetic_bounce_hint
            LyricsMotionStyle.SHINKAI_GLOW -> R.string.lyrics_motion_shinkai_glow_hint
            LyricsMotionStyle.CUT_IMPACT -> R.string.lyrics_motion_cut_impact_hint
            LyricsMotionStyle.WAVE_DRIFT -> R.string.lyrics_motion_wave_drift_hint
            LyricsMotionStyle.SCENE_SYNC -> R.string.lyrics_motion_scene_sync_hint
            LyricsMotionStyle.CLASSIC -> R.string.lyrics_motion_classic_hint
        }

/** Sheet for selecting the anime-opening-inspired kinetic lyrics animation style. */
@Composable
internal fun LyricsMotionSheet(
    current: LyricsMotionStyle,
    onPick: (LyricsMotionStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val options =
        listOf(
            LyricsMotionStyle.KINETIC_BOUNCE,
            LyricsMotionStyle.SHINKAI_GLOW,
            LyricsMotionStyle.CUT_IMPACT,
            LyricsMotionStyle.WAVE_DRIFT,
            LyricsMotionStyle.SCENE_SYNC,
            LyricsMotionStyle.CLASSIC,
        )
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_lyrics_motion))
        options.forEach { choice ->
            val labelText = stringResource(choice.label)
            val hintText = stringResource(choice.hint)
            val chosen = choice == current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .pressable(
                            onClick = {
                                DmtHaptics.detent(view, haptics)
                                onPick(choice)
                                dismiss()
                            },
                            sink = 0.985f,
                            label = labelText,
                        )
                        .padding(horizontal = Margin, vertical = 12.dp),
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                    )
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Box(modifier = Modifier.size(22.dp)) {
                    if (chosen) DmtIcon(icon = DmtIcons.Check, tint = Ink, size = 22.dp)
                }
            }
        }
    }
}
