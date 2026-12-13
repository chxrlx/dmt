package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.lyrics.LyricWord
import kotlin.math.abs

/** Width of the soft edge at the sweep front, as a fraction of the font size. */
private const val FEATHER_EM = 0.55f

private data class WordVisualSlice(
    val startMs: Long,
    val endMs: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isRtl: Boolean,
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Text that fills with [sung] as [position] moves through its [words] and applies [motion]
 * per-word anime effects when active.
 */
@Composable
internal fun SweepText(
    text: String,
    words: List<LyricWord>,
    position: State<Long>,
    style: TextStyle,
    sung: Color,
    unsung: Color,
    modifier: Modifier = Modifier,
    motion: LyricsMotionStyle = LyricsMotionStyle.CLASSIC,
    accent: Color = sung,
    energy: () -> Float = { 0.5f },
    intensity: Float = 1f,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    var layout by remember(text, words) { mutableStateOf<TextLayoutResult?>(null) }
    val kinetic = motion != LyricsMotionStyle.CLASSIC && words.isNotEmpty()

    BasicText(
        text = text,
        style = style.copy(color = if (kinetic) Color.Transparent else unsung),
        onTextLayout = {
            layout = it
            onTextLayout(it)
        },
        modifier =
            modifier.drawWithCache {
                val currentLayout = layout
                val path =
                    if (!kinetic) {
                        currentLayout?.let { SweepPath.of(text, words, LayoutGeometry(it)) }
                    } else {
                        null
                    }
                val slices =
                    if (kinetic && currentLayout != null) {
                        buildWordVisualSlices(text, words, currentLayout)
                    } else {
                        emptyList()
                    }
                val feather = style.fontSize.toPx() * FEATHER_EM
                val fadeOut =
                    Brush.horizontalGradient(
                        listOf(Color.Black, Color.Transparent),
                        0f,
                        feather,
                        TileMode.Clamp,
                    )
                val fadeIn =
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Black),
                        0f,
                        feather,
                        TileMode.Clamp,
                    )
                val layerPaint = Paint()
                val glowColor = lerp(sung, accent, 0.55f)
                onDrawWithContent {
                    drawContent()
                    val readyLayout = currentLayout ?: return@onDrawWithContent
                    if (!kinetic) {
                        val readyPath = path ?: return@onDrawWithContent
                        val front = readyPath.frontAt(position.value) ?: return@onDrawWithContent
                        val rtl =
                            readyLayout.getParagraphDirection(readyLayout.getLineStart(front.line)) ==
                                ResolvedTextDirection.Rtl
                        drawSung(
                            readyLayout,
                            front,
                            sung,
                            if (rtl) fadeIn else fadeOut,
                            feather,
                            layerPaint,
                        )
                        return@onDrawWithContent
                    }

                    val posMs = position.value
                    val currentEnergy = energy()
                    slices.forEachIndexed { index, slice ->
                        val pose =
                            wordKineticPose(
                                motion = motion,
                                positionMs = posMs,
                                wordStartMs = slice.startMs,
                                wordEndMs = slice.endMs,
                                wordIndex = index,
                                energy = currentEnergy,
                                intensity = intensity,
                            )
                        val dx = pose.dxDp.dp.toPx()
                        val dy = pose.dyDp.dp.toPx()
                        val wordClipLeft = slice.left - 1.5f
                        val wordClipTop = slice.top - 2f
                        val wordClipRight = slice.right + 1.5f
                        val wordClipBottom = slice.bottom + 2f

                        withTransform(
                            transformBlock = {
                                translate(left = dx, top = dy)
                                if (pose.scale != 1f) {
                                    scale(
                                        scaleX = pose.scale,
                                        scaleY = pose.scale,
                                        pivot = Offset(slice.centerX, slice.centerY),
                                    )
                                }
                            },
                        ) {
                            if (pose.glowAlpha > 0.02f) {
                                val rx = maxOf(slice.width * 0.72f, 18.dp.toPx())
                                val ry = slice.height * 0.78f
                                val radius = maxOf(rx, ry)
                                drawOval(
                                    brush =
                                        Brush.radialGradient(
                                            colors =
                                                listOf(
                                                    glowColor.copy(alpha = pose.glowAlpha * 0.42f),
                                                    Color.Transparent,
                                                ),
                                            center = Offset(slice.centerX, slice.centerY),
                                            radius = radius,
                                        ),
                                    topLeft = Offset(slice.centerX - rx, slice.centerY - ry),
                                    size = Size(rx * 2f, ry * 2f),
                                )
                            }

                            val wordSung =
                                if (pose.accentTint > 0.01f) {
                                    lerp(sung, accent, pose.accentTint)
                                } else {
                                    sung
                                }

                            when {
                                pose.fillFraction <= 0.001f ->
                                    clipRect(wordClipLeft, wordClipTop, wordClipRight, wordClipBottom) {
                                        drawText(readyLayout, color = unsung)
                                    }

                                pose.fillFraction >= 0.999f ->
                                    clipRect(wordClipLeft, wordClipTop, wordClipRight, wordClipBottom) {
                                        drawText(readyLayout, color = wordSung)
                                    }

                                else -> {
                                    clipRect(wordClipLeft, wordClipTop, wordClipRight, wordClipBottom) {
                                        drawText(readyLayout, color = unsung)
                                    }
                                    val frontX =
                                        if (slice.isRtl) {
                                            slice.right - slice.width * pose.fillFraction
                                        } else {
                                            slice.left + slice.width * pose.fillFraction
                                        }
                                    val band =
                                        Rect(
                                            wordClipLeft,
                                            wordClipTop,
                                            wordClipRight,
                                            wordClipBottom,
                                        )
                                    drawIntoCanvas { canvas ->
                                        canvas.saveLayer(band, layerPaint)
                                        clipRect(
                                            band.left,
                                            band.top,
                                            band.right,
                                            band.bottom,
                                        ) {
                                            drawText(readyLayout, color = wordSung)
                                        }
                                        val mask = if (slice.isRtl) fadeIn else fadeOut
                                        translate(left = frontX - feather / 2f) {
                                            drawRect(
                                                brush = mask,
                                                topLeft =
                                                    Offset(band.left - frontX - feather, band.top),
                                                size =
                                                    Size(
                                                        band.width + 2 * feather + size.width,
                                                        band.height,
                                                    ),
                                                blendMode = BlendMode.DstIn,
                                            )
                                        }
                                        canvas.restore()
                                    }
                                }
                            }

                            if (pose.underlineFraction > 0.02f) {
                                val lineWidth = slice.width * pose.underlineFraction
                                val lineHeight = 2.dp.toPx()
                                drawRect(
                                    color =
                                        accent.copy(
                                            alpha =
                                                (0.45f + 0.55f * pose.underlineFraction)
                                                    .coerceIn(0f, 1f),
                                        ),
                                    topLeft =
                                        Offset(
                                            slice.centerX - lineWidth / 2f,
                                            slice.bottom - lineHeight,
                                        ),
                                    size = Size(lineWidth, lineHeight),
                                )
                            }
                        }
                    }
                }
            },
    )
}

/** Partitions [text] completely across timed visual slices, handling multi-line word wraps. */
private fun buildWordVisualSlices(
    text: String,
    words: List<LyricWord>,
    layout: TextLayoutResult,
): List<WordVisualSlice> {
    if (text.isEmpty() || words.isEmpty()) return emptyList()
    val sorted = words.sortedWith(compareBy<LyricWord> { it.start }.thenBy { it.startMs })
    val result = mutableListOf<WordVisualSlice>()
    var previousEndMs = Long.MIN_VALUE
    var cursorFloor = 0

    for (index in sorted.indices) {
        val word = sorted[index]
        val rawStart =
            if (index == 0) 0 else word.start.coerceIn(cursorFloor, text.length)
        val rawEnd =
            if (index == sorted.lastIndex) {
                text.length
            } else {
                sorted[index + 1].start.coerceIn(rawStart, text.length)
            }
        cursorFloor = rawEnd
        if (rawStart >= rawEnd) continue

        var visStart = rawStart
        var visEnd = rawEnd - 1
        while (visStart <= visEnd && text[visStart].isWhitespace()) visStart++
        while (visEnd >= visStart && text[visEnd].isWhitespace()) visEnd--
        if (visStart > visEnd) continue

        val startMs = maxOf(word.startMs, previousEndMs)
        val endMs = maxOf(word.endMs, startMs + 1L)
        previousEndMs = endMs

        val lineBoxes = mutableListOf<WordVisualSlice>()
        var offset = visStart
        while (offset <= visEnd) {
            val line = layout.getLineForOffset(offset)
            val lineEnd = layout.getLineEnd(line, visibleEnd = true).coerceAtMost(visEnd + 1)
            if (lineEnd > offset) {
                var boxLeft = Float.POSITIVE_INFINITY
                var boxRight = Float.NEGATIVE_INFINITY
                for (ch in offset until lineEnd) {
                    val box = layout.getBoundingBox(ch)
                    boxLeft = minOf(boxLeft, box.left)
                    boxRight = maxOf(boxRight, box.right)
                }
                if (boxRight > boxLeft) {
                    val rtl = layout.getParagraphDirection(offset) == ResolvedTextDirection.Rtl
                    lineBoxes +=
                        WordVisualSlice(
                            startMs = startMs,
                            endMs = endMs,
                            left = boxLeft,
                            top = layout.getLineTop(line),
                            right = boxRight,
                            bottom = layout.getLineBottom(line),
                            isRtl = rtl,
                        )
                }
            }
            val nextLine = line + 1
            if (nextLine >= layout.lineCount) break
            offset = maxOf(offset + 1, layout.getLineStart(nextLine))
        }

        if (lineBoxes.size == 1) {
            result += lineBoxes.first()
        } else if (lineBoxes.size > 1) {
            val totalW = lineBoxes.sumOf { abs(it.width).toDouble() }.toFloat().coerceAtLeast(1f)
            var elapsed = 0f
            val span = (endMs - startMs).toFloat()
            lineBoxes.forEach { box ->
                val segStart = startMs + (span * (elapsed / totalW)).toLong()
                elapsed += abs(box.width)
                val segEnd = maxOf(segStart + 1L, startMs + (span * (elapsed / totalW)).toLong())
                result += box.copy(startMs = segStart, endMs = segEnd)
            }
        }
    }
    return result
}

/** Draws every line above the front whole, and the front line masked up to it. */
private fun DrawScope.drawSung(
    layout: TextLayoutResult,
    front: SweepFront,
    color: Color,
    mask: Brush,
    feather: Float,
    layerPaint: Paint,
) {
    if (front.line > 0) {
        clipRect(bottom = layout.getLineBottom(front.line - 1)) { drawText(layout, color = color) }
    }
    val band = Rect(0f, layout.getLineTop(front.line), size.width, layout.getLineBottom(front.line))
    drawIntoCanvas { canvas ->
        canvas.saveLayer(band, layerPaint)
        clipRect(band.left, band.top, band.right, band.bottom) { drawText(layout, color = color) }
        translate(left = front.x - feather / 2) {
            drawRect(
                brush = mask,
                topLeft = Offset(band.left - front.x - feather, band.top),
                size = Size(band.width + 2 * feather + size.width, band.height),
                blendMode = BlendMode.DstIn,
            )
        }
        canvas.restore()
    }
}

private class LayoutGeometry(private val layout: TextLayoutResult) : TextGeometry {
    override val lineCount: Int
        get() = layout.lineCount

    override fun lineOf(offset: Int): Int = layout.getLineForOffset(offset)

    override fun lineStart(line: Int): Int = layout.getLineStart(line)

    override fun lineVisibleEnd(line: Int): Int = layout.getLineEnd(line, visibleEnd = true)

    override fun extent(start: Int, end: Int): Extent {
        var left = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        for (offset in start until end) {
            val box = layout.getBoundingBox(offset)
            left = minOf(left, box.left)
            right = maxOf(right, box.right)
        }
        val rtl = layout.getParagraphDirection(start) == ResolvedTextDirection.Rtl
        return if (rtl) Extent(right, left) else Extent(left, right)
    }
}
