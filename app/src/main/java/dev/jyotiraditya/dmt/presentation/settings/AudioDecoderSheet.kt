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
import dev.jyotiraditya.dmt.domain.model.AudioDecoderPreference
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
internal val AudioDecoderPreference.label: Int
    get() =
        when (this) {
            AudioDecoderPreference.SYSTEM_FIRST -> R.string.decoder_system_first
            AudioDecoderPreference.BUNDLED_FIRST -> R.string.decoder_bundled_first
            AudioDecoderPreference.SYSTEM_ONLY -> R.string.decoder_system_only
        }

@get:StringRes
private val AudioDecoderPreference.hint: Int
    get() =
        when (this) {
            AudioDecoderPreference.SYSTEM_FIRST -> R.string.decoder_system_first_hint
            AudioDecoderPreference.BUNDLED_FIRST -> R.string.decoder_bundled_first_hint
            AudioDecoderPreference.SYSTEM_ONLY -> R.string.decoder_system_only_hint
        }

/** Sheet for choosing whether system or bundled FFmpeg decoders take priority. */
@Composable
internal fun AudioDecoderSheet(
    current: AudioDecoderPreference,
    onPick: (AudioDecoderPreference) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_audio_decoder))
        AudioDecoderPreference.entries.forEach { choice ->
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
