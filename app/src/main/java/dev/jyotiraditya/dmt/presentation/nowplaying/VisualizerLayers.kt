package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact flat-architectural Hi-Fi visualizer strip rendering either 24-band [VisualizerStyle.VU_BARS]
 * with gravity peak caps or [VisualizerStyle.TAPE_SCOPE] analog oscilloscope trace.
 */
@Composable
internal fun HiFiVisualizerStrip(
    style: VisualizerStyle,
    engine: AudioVisualizerEngine,
    accent: Color,
    secondary: Color,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    if (style != VisualizerStyle.VU_BARS && style != VisualizerStyle.TAPE_SCOPE) return
    val scopePath = remember { Path() }

    Canvas(modifier = modifier.fillMaxWidth().height(24.dp)) {
        @Suppress("UNUSED_VARIABLE")
        val tick = engine.frameClock
        when (style) {
            VisualizerStyle.VU_BARS -> drawVuBars(engine, accent, secondary, ink)
            VisualizerStyle.TAPE_SCOPE -> drawTapeScope(engine, scopePath, accent, secondary, ink)
            else -> Unit
        }
    }
}

private fun DrawScope.drawVuBars(
    engine: AudioVisualizerEngine,
    accent: Color,
    secondary: Color,
    ink: Color,
) {
    val count = engine.bands.size
    if (count == 0) return
    val baselineY = size.height - 1.dp.toPx()
    val usableHeight = (size.height - 3.dp.toPx()).coerceAtLeast(4f)
    val gap = 2.5.dp.toPx()
    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.5f)
    val corner = CornerRadius(1.dp.toPx(), 1.dp.toPx())

    drawLine(
        color = ink.copy(alpha = 0.14f),
        start = Offset(0f, baselineY),
        end = Offset(size.width, baselineY),
        strokeWidth = 0.6.dp.toPx(),
    )

    for (i in 0 until count) {
        val level = engine.bands[i].coerceIn(0f, 1f)
        val peak = engine.peaks[i].coerceIn(level, 1f)
        val x = i * (barWidth + gap)
        val t = i.toFloat() / (count - 1).coerceAtLeast(1)
        val bandHue = lerp(accent, secondary, t * 0.45f)
        val barHeight = (usableHeight * level).coerceAtLeast(1.5.dp.toPx())
        val barTop = baselineY - barHeight

        drawRoundRect(
            brush =
                Brush.verticalGradient(
                    0f to lerp(bandHue, Color.White, 0.25f * level).copy(alpha = 0.92f),
                    1f to bandHue.copy(alpha = 0.38f),
                    startY = barTop,
                    endY = baselineY,
                ),
            topLeft = Offset(x, barTop),
            size = Size(barWidth, barHeight),
            cornerRadius = corner,
        )

        if (peak > 0.04f) {
            val capY = (baselineY - usableHeight * peak - 1.5.dp.toPx()).coerceAtLeast(0.5.dp.toPx())
            drawLine(
                color = lerp(bandHue, Color.White, 0.55f).copy(alpha = 0.85f),
                start = Offset(x, capY),
                end = Offset(x + barWidth, capY),
                strokeWidth = 1.25.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawTapeScope(
    engine: AudioVisualizerEngine,
    path: Path,
    accent: Color,
    secondary: Color,
    ink: Color,
) {
    val count = engine.scope.size
    if (count < 2) return
    val midY = size.height * 0.5f
    val ampY = size.height * 0.44f

    drawLine(
        color = ink.copy(alpha = 0.12f),
        start = Offset(0f, midY),
        end = Offset(size.width, midY),
        strokeWidth = 0.6.dp.toPx(),
    )

    path.reset()
    val dx = size.width / (count - 1).coerceAtLeast(1)
    var prevX = 0f
    var prevY = midY - engine.scope[0] * ampY
    path.moveTo(prevX, prevY)
    for (i in 1 until count) {
        val x = i * dx
        val y = midY - engine.scope[i] * ampY
        val midPointX = (prevX + x) * 0.5f
        val midPointY = (prevY + y) * 0.5f
        path.quadraticTo(prevX, prevY, midPointX, midPointY)
        prevX = x
        prevY = y
    }
    path.lineTo(prevX, prevY)

    val traceBrush =
        Brush.horizontalGradient(
            0f to accent.copy(alpha = 0.55f),
            0.35f to lerp(accent, Color.White, 0.25f),
            0.70f to lerp(accent, secondary, 0.45f),
            1f to secondary.copy(alpha = 0.55f),
        )
    drawPath(
        path = path,
        brush = traceBrush,
        alpha = 0.24f + 0.22f * engine.midEnergy,
        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = path,
        brush = traceBrush,
        style = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

/**
 * Breathing harmonic aura + dual sub-bass radial rings rendered behind the artwork/vinyl for
 * [VisualizerStyle.BASS_HALO].
 */
@Composable
internal fun BassHaloBackdrop(
    engine: AudioVisualizerEngine,
    accent: Color,
    secondary: Color,
    visibility: () -> Float,
    modifier: Modifier = Modifier,
) {
    val ringPath = remember { Path() }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = engine.frameClock
        val vis = visibility().coerceIn(0f, 1f)
        if (vis <= 0.01f) return@Canvas

        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseR = size.minDimension * 0.46f
        val bass = engine.bassEnergy.coerceIn(0f, 1f)
        val mid = engine.midEnergy.coerceIn(0f, 1f)

        val auraRadius = baseR * (1.06f + 0.24f * bass)
        drawCircle(
            brush =
                Brush.radialGradient(
                    0f to accent.copy(alpha = (0.14f + 0.24f * bass) * vis),
                    0.58f to secondary.copy(alpha = (0.08f + 0.14f * mid) * vis),
                    1f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = auraRadius,
                ),
            radius = auraRadius,
            center = Offset(cx, cy),
        )

        val segments = engine.bands.size * 2
        if (segments >= 8) {
            ringPath.reset()
            val innerRadius = baseR * (0.98f + 0.08f * bass)
            for (s in 0..segments) {
                val angle = (s.toFloat() / segments) * 2f * PI.toFloat()
                val bandIdx = (s % engine.bands.size)
                val bandEnergy = engine.bands[bandIdx]
                val r = innerRadius + baseR * 0.075f * bandEnergy
                val px = cx + cos(angle) * r
                val py = cy + sin(angle) * r
                if (s == 0) ringPath.moveTo(px, py) else ringPath.lineTo(px, py)
            }
            ringPath.close()
            drawPath(
                path = ringPath,
                color = lerp(accent, secondary, 0.35f).copy(alpha = (0.28f + 0.44f * bass) * vis),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(
                color = accent.copy(alpha = (0.12f + 0.22f * mid) * vis),
                radius = baseR * (1.04f + 0.14f * bass),
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}
