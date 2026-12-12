package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.HomeSection
import dev.jyotiraditya.dmt.domain.model.normalizeHomeOrder
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.FilledField
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.Toggle
import dev.jyotiraditya.dmt.ui.components.pressableToggle
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted

@get:StringRes
internal val HomeSection.title: Int
    get() =
        when (this) {
            HomeSection.ON_REPEAT -> R.string.home_section_on_repeat
            HomeSection.MOST_PLAYED -> R.string.home_section_most_played
            HomeSection.ARTISTS -> R.string.home_section_artists
            HomeSection.NOT_HEARD -> R.string.home_section_not_heard
        }

/** Sheet to customize the Listen greeting signature and shelf visibility/order. */
@Composable
internal fun HomeSignatureSheet(
    greetingName: String,
    greetingTagline: String,
    homeOrder: List<HomeSection>,
    hiddenSections: Set<HomeSection>,
    onSave: (String, String, List<HomeSection>, Set<HomeSection>) -> Unit,
    onDismiss: () -> Unit,
) {
    val nameState = rememberTextFieldState(initialText = greetingName)
    val taglineState = rememberTextFieldState(initialText = greetingTagline)
    var order by remember(homeOrder) { mutableStateOf(normalizeHomeOrder(homeOrder)) }
    var hidden by remember(hiddenSections) { mutableStateOf(hiddenSections) }

    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.home_customize_title))
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Margin),
        ) {
            Text(
                text = stringResource(R.string.home_customize_signature),
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            FilledField(
                label = stringResource(R.string.home_customize_name_label),
                state = nameState,
                hint = stringResource(R.string.home_customize_name_hint),
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            )
            Spacer(modifier = Modifier.height(10.dp))
            FilledField(
                label = stringResource(R.string.home_customize_tagline_label),
                state = taglineState,
                hint = stringResource(R.string.home_customize_tagline_hint),
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
                onDone = {
                    onSave(
                        nameState.text.toString().trim(),
                        taglineState.text.toString().trim(),
                        order,
                        hidden,
                    )
                    dismiss()
                },
            )
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.home_customize_sections),
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
            )
            Text(
                text = stringResource(R.string.home_customize_sections_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
            order.forEachIndexed { index, section ->
                val visible = section !in hidden
                SectionControlRow(
                    section = section,
                    visible = visible,
                    canMoveUp = index > 0,
                    canMoveDown = index < order.lastIndex,
                    onMoveUp = { order = order.swapped(index, index - 1) },
                    onMoveDown = { order = order.swapped(index, index + 1) },
                    onToggle = {
                        hidden = if (visible) hidden + section else hidden - section
                    },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
            ) {
                Block(
                    label = stringResource(R.string.source_form_save),
                    onClick = {
                        onSave(
                            nameState.text.toString().trim(),
                            taglineState.text.toString().trim(),
                            order,
                            hidden,
                        )
                        dismiss()
                    },
                )
                TextLink(
                    label = stringResource(R.string.home_customize_reset),
                    onClick = {
                        nameState.clearText()
                        taglineState.clearText()
                        order = HomeSection.DEFAULT_ORDER
                        hidden = emptySet()
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionControlRow(
    section: HomeSection,
    visible: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .pressableToggle(value = visible, onValueChange = { onToggle() }, sink = 0.99f)
                .padding(vertical = 8.dp),
    ) {
        Text(
            text = stringResource(section.title),
            style = MaterialTheme.typography.bodyLarge,
            color = if (visible) Ink else Muted,
            modifier = Modifier.weight(1f),
        )
        IconTap(
            icon = DmtIcons.ChevronDown,
            description = stringResource(R.string.home_customize_move_up),
            onClick = onMoveUp,
            enabled = canMoveUp,
            ink = if (canMoveUp) Ink else Muted,
            size = 36.dp,
            iconSize = 20.dp,
            modifier = Modifier.rotate(180f),
        )
        IconTap(
            icon = DmtIcons.ChevronDown,
            description = stringResource(R.string.home_customize_move_down),
            onClick = onMoveDown,
            enabled = canMoveDown,
            ink = if (canMoveDown) Ink else Muted,
            size = 36.dp,
            iconSize = 20.dp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Toggle(checked = visible)
    }
}

private fun <T> List<T>.swapped(from: Int, to: Int): List<T> =
    toMutableList().apply {
        val moved = this[from]
        this[from] = this[to]
        this[to] = moved
    }
