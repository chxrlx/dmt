package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Dark
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled

@get:StringRes
internal val PlayerStyle.title: Int
    get() =
        when (this) {
            PlayerStyle.CLASSIC -> R.string.player_style_classic
            PlayerStyle.VINYL -> R.string.player_style_vinyl
            PlayerStyle.EDITORIAL -> R.string.player_style_editorial
            PlayerStyle.ATMOSPHERE -> R.string.player_style_atmosphere
        }

@get:StringRes
private val PlayerStyle.hint: Int
    get() =
        when (this) {
            PlayerStyle.CLASSIC -> R.string.player_style_classic_hint
            PlayerStyle.VINYL -> R.string.player_style_vinyl_hint
            PlayerStyle.EDITORIAL -> R.string.player_style_editorial_hint
            PlayerStyle.ATMOSPHERE -> R.string.player_style_atmosphere_hint
        }

/** Sheet with visual previews for choosing the expanded player's presentation style. */
@Composable
internal fun PlayerStyleSheet(
    current: PlayerStyle,
    onPick: (PlayerStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_player_style))
        PlayerStyle.entries.forEach { style ->
            PlayerStyleRow(
                style = style,
                chosen = style == current,
                onClick = {
                    DmtHaptics.detent(view, haptics)
                    onPick(style)
                },
            )
        }
    }
}

@Composable
private fun PlayerStyleRow(
    style: PlayerStyle,
    chosen: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(style.title)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .pressable(onClick = onClick, sink = 0.99f, label = label)
                .padding(horizontal = Margin, vertical = 12.dp),
    ) {
        StylePreviewSwatch(style = style, modifier = Modifier.size(width = 52.dp, height = 38.dp))
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium, color = Ink)
            Text(
                text = stringResource(style.hint),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        if (chosen) {
            DmtIcon(icon = DmtIcons.Check, tint = Ink, size = 22.dp)
        }
    }
}

@Composable
private fun StylePreviewSwatch(style: PlayerStyle, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current.highlight
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (style) {
            PlayerStyle.CLASSIC -> {
                drawRect(color = accent.copy(alpha = 0.86f))
                val artSide = h * 0.62f
                drawRect(
                    color = Dark,
                    topLeft = Offset((w - artSide) / 2f, (h - artSide) / 2f),
                    size = Size(artSide, artSide),
                )
            }

            PlayerStyle.VINYL -> {
                drawRect(color = Surface2)
                val discRadius = h * 0.36f
                val discCenter = Offset(w * 0.64f, h * 0.5f)
                drawCircle(color = Dark, radius = discRadius, center = discCenter)
                drawCircle(color = accent, radius = discRadius * 0.36f, center = discCenter)
                drawCircle(color = Dark, radius = discRadius * 0.10f, center = discCenter)
                val sleeve = h * 0.68f
                drawRect(
                    color = Color(0xFF3E444D),
                    topLeft = Offset(w * 0.16f, (h - sleeve) / 2f),
                    size = Size(sleeve, sleeve),
                )
            }

            PlayerStyle.EDITORIAL -> {
                drawRect(color = Surface2)
                val cardW = w * 0.66f
                val cardH = h * 0.84f
                val cardLeft = (w - cardW) / 2f
                val cardTop = (h - cardH) / 2f
                drawRect(
                    color = Color(0xFFF3EFE7),
                    topLeft = Offset(cardLeft, cardTop),
                    size = Size(cardW, cardH),
                )
                val artSide = cardW * 0.68f
                drawRect(
                    color = Dark,
                    topLeft = Offset((w - artSide) / 2f, cardTop + 3.dp.toPx()),
                    size = Size(artSide, artSide),
                )
                drawRect(
                    color = Color(0xFF4A4A4F),
                    topLeft = Offset(cardLeft + 5.dp.toPx(), cardTop + cardH - 5.dp.toPx()),
                    size = Size(cardW * 0.35f, 1.5.dp.toPx()),
                )
            }

            PlayerStyle.ATMOSPHERE -> {
                drawRect(color = Night)
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.7f), Color.Transparent),
                            center = Offset(w * 0.28f, h * 0.35f),
                            radius = w * 0.55f,
                        ),
                )
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF6366F1).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(w * 0.78f, h * 0.70f),
                            radius = w * 0.5f,
                        ),
                )
                val artSide = h * 0.56f
                drawRect(
                    color = Surface2,
                    topLeft = Offset((w - artSide) / 2f, (h - artSide) / 2f),
                    size = Size(artSide, artSide),
                )
                drawRect(
                    color = NightInk.copy(alpha = 0.3f),
                    topLeft = Offset((w - artSide) / 2f, (h - artSide) / 2f),
                    size = Size(artSide, artSide),
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            }
        }
    }
}
