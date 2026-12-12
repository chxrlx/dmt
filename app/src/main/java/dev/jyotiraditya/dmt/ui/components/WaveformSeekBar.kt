package dev.jyotiraditya.dmt.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.ui.motion.FADE_MS
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.SliderHapticTracker

private val WaveformTouchTarget = 44.dp
private val WaveformTrackHeight = 32.dp
private val PlayheadWidth = 2.5.dp
private val PlayheadRestHeight = 22.dp
private val PlayheadHeldHeight = 32.dp
private const val UNPLAYED_WAVE_ALPHA = 0.22f

/**
 * Interactive acoustic waveform seek bar matching [SeekBar]'s scrub/seek contract and linear
 * motor haptics. When [bars] is null (extracting), shows a clean loading centerline until ready.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaveformSeekBar(
    bars: List<Float>?,
    fraction: () -> Float,
    onScrub: (Float?) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    scrubbing: Boolean = false,
    ink: Color = Ink,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val tracker = remember { SliderHapticTracker(steps = 40, minIntervalMs = 22L) }
    val playheadHeight by
        animateDpAsState(
            targetValue = if (scrubbing) PlayheadHeldHeight else PlayheadRestHeight,
            label = "wavePlayhead",
        )
    val bloom by
        animateFloatAsState(
            targetValue = if (bars != null) 1f else 0f,
            animationSpec = tween(FADE_MS),
            label = "waveBloom",
        )
    val scrub by rememberUpdatedState(onScrub)
    val seek by rememberUpdatedState(onSeek)
    val slider = rememberSliderState()
    LaunchedEffect(slider) {
        snapshotFlow { fraction().coerceIn(0f, 1f) }.collect { slider.value = it }
    }

    Slider(
        state = slider,
        onValueChange = { target ->
            slider.value = target
            DmtHaptics.perform(view, haptics, tracker.onFraction(target, SystemClock.uptimeMillis()))
            scrub(target)
        },
        onValueChangeFinished = {
            tracker.reset()
            DmtHaptics.detent(view, haptics)
            seek(slider.value)
        },
        modifier = modifier.fillMaxWidth().height(WaveformTouchTarget),
        thumb = {
            Canvas(modifier = Modifier.size(width = PlayheadWidth, height = PlayheadHeldHeight)) {
                val h = playheadHeight.toPx()
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(0f, (size.height - h) / 2f),
                    size = Size(size.width, h),
                    cornerRadius = CornerRadius(size.width / 2f),
                )
            }
        },
        track = {
            Canvas(modifier = Modifier.fillMaxWidth().height(WaveformTrackHeight)) {
                val currentFraction = slider.coercedValueAsFraction.coerceIn(0f, 1f)
                val playedX = size.width * currentFraction
                val centerY = size.height / 2f

                if (bars.isNullOrEmpty()) {
                    val lineH = 3.dp.toPx()
                    drawRect(
                        color = ink.copy(alpha = UNPLAYED_WAVE_ALPHA),
                        topLeft = Offset(0f, centerY - lineH / 2f),
                        size = Size(size.width, lineH),
                    )
                    drawRect(
                        color = ink,
                        topLeft = Offset(0f, centerY - lineH / 2f),
                        size = Size(playedX, lineH),
                    )
                    return@Canvas
                }

                val count = bars.size
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.60f).coerceAtLeast(1.6.dp.toPx())
                val radius = CornerRadius(barWidth / 2f)
                val minHeight = 3.dp.toPx()
                val maxHeight = size.height * 0.92f
                val unplayedColor = ink.copy(alpha = UNPLAYED_WAVE_ALPHA)

                for (i in 0 until count) {
                    val xCenter = (i + 0.5f) * slotWidth
                    val amplitude = bars[i].coerceIn(0f, 1f) * bloom
                    val barHeight = (minHeight + (maxHeight - minHeight) * amplitude).coerceAtMost(maxHeight)
                    val top = centerY - barHeight / 2f
                    val color = if (xCenter <= playedX) ink else unplayedColor
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(xCenter - barWidth / 2f, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius,
                    )
                }
            }
        },
    )
}
