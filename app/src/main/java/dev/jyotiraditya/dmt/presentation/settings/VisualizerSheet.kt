package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlin.math.PI
import kotlin.math.sin

@get:StringRes
internal val VisualizerStyle.title: Int
    get() =
        when (this) {
            VisualizerStyle.AUTO -> R.string.visualizer_auto
            VisualizerStyle.VU_BARS -> R.string.visualizer_vu_bars
            VisualizerStyle.TAPE_SCOPE -> R.string.visualizer_tape_scope
            VisualizerStyle.BASS_HALO -> R.string.visualizer_bass_halo
            VisualizerStyle.OFF -> R.string.visualizer_off
        }

@get:StringRes
private val VisualizerStyle.hint: Int
    get() =
        when (this) {
            VisualizerStyle.AUTO -> R.string.visualizer_auto_hint
            VisualizerStyle.VU_BARS -> R.string.visualizer_vu_bars_hint
            VisualizerStyle.TAPE_SCOPE -> R.string.visualizer_tape_scope_hint
            VisualizerStyle.BASS_HALO -> R.string.visualizer_bass_halo_hint
            VisualizerStyle.OFF -> R.string.visualizer_off_hint
        }

/** Sheet for choosing the Hi-Fi reactive audio visualizer style. */
@Composable
internal fun VisualizerSheet(
    current: VisualizerStyle,
    onPick: (VisualizerStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_visualizer))
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            VisualizerStyle.entries.forEach { style ->
                VisualizerRow(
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
}

@Composable
private fun VisualizerRow(
    style: VisualizerStyle,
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
        VisualizerSwatch(style = style, modifier = Modifier.size(width = 52.dp, height = 38.dp))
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
private fun VisualizerSwatch(style: VisualizerStyle, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current.highlight
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(color = Surface2)
        when (style) {
            VisualizerStyle.AUTO -> {
                val bars = floatArrayOf(0.45f, 0.78f, 0.62f, 0.88f, 0.50f)
                val gap = 2.dp.toPx()
                val bw = (w * 0.42f - gap * (bars.size - 1)) / bars.size
                val startX = w * 0.10f
                bars.forEachIndexed { idx, amp ->
                    val bh = h * 0.56f * amp
                    val x = startX + idx * (bw + gap)
                    drawRect(
                        color = accent.copy(alpha = 0.88f),
                        topLeft = Offset(x, h * 0.78f - bh),
                        size = Size(bw, bh),
                    )
                }
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = h * 0.22f,
                    center = Offset(w * 0.74f, h * 0.46f),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = h * 0.32f,
                    center = Offset(w * 0.74f, h * 0.46f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }

            VisualizerStyle.VU_BARS -> {
                val levels = floatArrayOf(0.42f, 0.72f, 0.92f, 0.65f, 0.84f, 0.52f, 0.70f, 0.38f)
                val gap = 2.dp.toPx()
                val padX = w * 0.14f
                val bw = (w - padX * 2f - gap * (levels.size - 1)) / levels.size
                val baseY = h * 0.80f
                levels.forEachIndexed { i, v ->
                    val bh = h * 0.54f * v
                    val x = padX + i * (bw + gap)
                    drawRect(
                        color = accent,
                        topLeft = Offset(x, baseY - bh),
                        size = Size(bw, bh),
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.85f),
                        start = Offset(x, baseY - bh - 2.5.dp.toPx()),
                        end = Offset(x + bw, baseY - bh - 2.5.dp.toPx()),
                        strokeWidth = 1.1.dp.toPx(),
                    )
                }
            }

            VisualizerStyle.TAPE_SCOPE -> {
                val path = Path()
                val steps = 28
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = w * 0.10f + w * 0.80f * t
                    val wave = sin(t * 3.0 * PI) * sin(t * PI)
                    val y = h * 0.5f - (wave.toFloat() * h * 0.28f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawLine(
                    color = Muted.copy(alpha = 0.25f),
                    start = Offset(w * 0.10f, h * 0.5f),
                    end = Offset(w * 0.90f, h * 0.5f),
                    strokeWidth = 0.8.dp.toPx(),
                )
                drawPath(
                    path = path,
                    color = accent.copy(alpha = 0.35f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = path,
                    color = accent,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            VisualizerStyle.BASS_HALO -> {
                val c = Offset(w * 0.5f, h * 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), center = c, radius = h * 0.46f),
                    radius = h * 0.46f,
                    center = c,
                )
                drawCircle(
                    color = accent.copy(alpha = 0.88f),
                    radius = h * 0.24f,
                    center = c,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.42f),
                    radius = h * 0.35f,
                    center = c,
                    style = Stroke(width = 1.1.dp.toPx()),
                )
            }

            VisualizerStyle.OFF -> {
                drawLine(
                    color = Muted.copy(alpha = 0.45f),
                    start = Offset(w * 0.28f, h * 0.68f),
                    end = Offset(w * 0.72f, h * 0.32f),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
