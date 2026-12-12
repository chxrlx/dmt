package dev.jyotiraditya.dmt.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.SleeveNote
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled

/** Sheet for writing, editing or clearing a personal sleeve note for an album or track. */
@Composable
fun SleeveNoteSheet(
    title: String,
    subtitle: String?,
    initialBody: String,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val textState = rememberTextFieldState(initialBody)
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = title, meta = subtitle?.takeIf { it.isNotBlank() })
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin),
        ) {
            TextField(
                state = textState,
                placeholder = {
                    Text(
                        text = stringResource(R.string.sleeve_note_placeholder),
                        color = Muted,
                    )
                },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4, maxHeightInLines = 10),
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrectEnabled = true,
                    ),
                colors =
                    TextFieldDefaults.colors(
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface,
                        cursorColor = Ink,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedPlaceholderColor = Muted,
                        unfocusedPlaceholderColor = Muted,
                    ),
                modifier = Modifier.fillMaxWidth(),
            )
            Block(
                label = stringResource(R.string.sleeve_note_save),
                icon = DmtIcons.Note,
                onClick = {
                    DmtHaptics.click(view, haptics)
                    onSave(textState.text.toString())
                    dismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (initialBody.isNotBlank() && onDelete != null) {
                TextLink(
                    label = stringResource(R.string.sleeve_note_delete),
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onDelete()
                        dismiss()
                    },
                )
            }
        }
    }
}

/** Compact inner-sleeve card displaying a personal note or a discreet prompt to write one. */
@Composable
fun SleeveNoteCard(
    heading: String,
    note: SleeveNote?,
    emptyPrompt: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current.highlight
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .background(Surface2)
                .then(
                    if (note != null) {
                        Modifier.drawBehind {
                            drawRect(
                                color = accent,
                                topLeft = Offset.Zero,
                                size = Size(3.dp.toPx(), size.height),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .pressable(onClick = onClick, sink = 0.985f, label = heading)
                .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DmtIcon(
                icon = DmtIcons.Note,
                tint = if (note != null) accent else Muted,
                size = 16.dp,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = heading,
                style = MaterialTheme.typography.labelMedium,
                color = if (note != null) accent else Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = note?.body ?: emptyPrompt,
            style = if (note != null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            color = if (note != null) Ink else Muted,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
