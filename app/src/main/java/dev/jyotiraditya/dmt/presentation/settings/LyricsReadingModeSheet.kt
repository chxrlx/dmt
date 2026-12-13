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
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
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
internal val LyricsReadingMode.label: Int
    get() =
        when (this) {
            LyricsReadingMode.ORIGINAL -> R.string.lyrics_reading_original
            LyricsReadingMode.BILINGUAL -> R.string.lyrics_reading_bilingual
            LyricsReadingMode.TRANSLATION_ONLY -> R.string.lyrics_reading_translation_only
            LyricsReadingMode.ROMANIZED_TRANSLATION -> R.string.lyrics_reading_romanized_translation
        }

@get:StringRes
private val LyricsReadingMode.hint: Int
    get() =
        when (this) {
            LyricsReadingMode.ORIGINAL -> R.string.lyrics_reading_original_hint
            LyricsReadingMode.BILINGUAL -> R.string.lyrics_reading_bilingual_hint
            LyricsReadingMode.TRANSLATION_ONLY -> R.string.lyrics_reading_translation_only_hint
            LyricsReadingMode.ROMANIZED_TRANSLATION -> R.string.lyrics_reading_romanized_translation_hint
        }

/** Sheet for picking how original, translated, and romanized lyric lines are displayed. */
@Composable
internal fun LyricsReadingModeSheet(
    current: LyricsReadingMode,
    onPick: (LyricsReadingMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(
            title = stringResource(R.string.lyrics_reading_title),
            meta = stringResource(R.string.lyrics_reading_hint),
        )
        LyricsReadingMode.entries.forEach { choice ->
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
                        .padding(horizontal = Margin, vertical = 14.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(start = 12.dp).size(24.dp),
                ) {
                    if (chosen) DmtIcon(icon = DmtIcons.Check, size = 20.dp)
                }
            }
        }
    }
}
