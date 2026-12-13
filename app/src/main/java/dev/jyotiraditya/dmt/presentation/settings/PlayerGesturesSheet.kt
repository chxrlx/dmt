package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.CoverLongPressAction
import dev.jyotiraditya.dmt.domain.model.DmtSettings
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted

@get:StringRes
private val CoverLongPressAction.title: Int
    get() =
        when (this) {
            CoverLongPressAction.LYRICS -> R.string.cover_long_press_lyrics
            CoverLongPressAction.DETAILS -> R.string.cover_long_press_details
            CoverLongPressAction.QUEUE -> R.string.cover_long_press_queue
            CoverLongPressAction.OFF -> R.string.cover_long_press_off
        }

/** Sheet to configure cover gestures and mechanical haptics in the player. */
@Composable
internal fun PlayerGesturesSheet(
    settings: DmtSettings,
    onUpdate: ((DmtSettings) -> DmtSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_gestures_haptics))
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ToggleRow(
                label = stringResource(R.string.settings_haptics),
                hint = stringResource(R.string.settings_haptics_hint),
                checked = settings.hapticsEnabled,
                onToggle = { onUpdate { it.copy(hapticsEnabled = !it.hapticsEnabled) } },
            )
            ToggleRow(
                label = stringResource(R.string.settings_cover_swipe),
                hint = stringResource(R.string.settings_cover_swipe_hint),
                checked = settings.coverSwipeSkip,
                onToggle = { onUpdate { it.copy(coverSwipeSkip = !it.coverSwipeSkip) } },
            )
            ToggleRow(
                label = stringResource(R.string.settings_mini_swipe),
                hint = stringResource(R.string.settings_mini_swipe_hint),
                checked = settings.miniSwipeSkip,
                onToggle = { onUpdate { it.copy(miniSwipeSkip = !it.miniSwipeSkip) } },
            )
            ToggleRow(
                label = stringResource(R.string.settings_cover_double_tap),
                hint = stringResource(R.string.settings_cover_double_tap_hint),
                checked = settings.coverDoubleTapSeek,
                onToggle = { onUpdate { it.copy(coverDoubleTapSeek = !it.coverDoubleTapSeek) } },
            )
            Text(
                text = stringResource(R.string.settings_cover_long_press),
                style = MaterialTheme.typography.titleMedium,
                color = Muted,
                modifier = Modifier.padding(horizontal = Margin).padding(top = 18.dp, bottom = 6.dp),
            )
            CoverLongPressAction.entries.forEach { action ->
                LongPressOptionRow(
                    action = action,
                    chosen = action == settings.coverLongPress,
                    onClick = { onUpdate { it.copy(coverLongPress = action) } },
                )
            }
        }
    }
}

@Composable
private fun LongPressOptionRow(
    action: CoverLongPressAction,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(action.title)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .pressable(onClick = onClick, sink = 0.985f, label = label)
                .padding(horizontal = Margin, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = Ink,
            modifier = Modifier.weight(1f),
        )
        Box(modifier = Modifier.size(22.dp)) {
            if (chosen) DmtIcon(icon = DmtIcons.Check, tint = Ink, size = 22.dp)
        }
    }
}
