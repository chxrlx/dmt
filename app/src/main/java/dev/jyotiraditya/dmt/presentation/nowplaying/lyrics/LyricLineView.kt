package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.LyricType
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.TimedText
import dev.jyotiraditya.lyrics.Voice

private val SECTION_GAP = 28.dp
private val LINE_GAP = 8.dp
private const val ARABIC_SCALE = 1.18f
private const val RESTING_SCALE = 0.96f

/** One line of lyrics: its main text, then any backing vocals, reading or translation beneath. */
@Composable
internal fun LyricLineView(
    line: LyricLine,
    position: State<Long>,
    synced: Boolean,
    romanized: Boolean,
    colors: LyricColors,
    saved: Boolean = false,
    inLoop: Boolean = false,
    onSeek: (() -> Unit)?,
    onSelectVerse: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    readingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
    motion: LyricsMotionStyle = LyricsMotionStyle.CLASSIC,
    accent: Color = LocalCoverPalette.current.highlight,
    energy: () -> Float = { 0.5f },
) {
    val state by
        remember(line, synced) {
            derivedStateOf { line.stateAt(position.value, synced) }
        }
    val shown = remember(line, romanized) { if (romanized) line.romanized() else line }
    val active = state == LineState.ACTIVE
    val passed = state == LineState.PASSED
    val activeScaleTarget =
        when {
            !active || !synced ->
                when {
                    !synced -> 1f
                    motion == LyricsMotionStyle.CINEMA_FOCUS -> 0.94f
                    else -> RESTING_SCALE
                }
            motion == LyricsMotionStyle.CINEMA_FOCUS -> 1.032f
            motion == LyricsMotionStyle.KINETIC_BOUNCE || motion == LyricsMotionStyle.GRAVITY_DROP -> 1.025f
            motion == LyricsMotionStyle.WAVE_DRIFT -> 1.012f
            else -> 1f
        }
    val scale by
        animateFloatAsState(
            targetValue = activeScaleTarget,
            animationSpec =
                spring(
                    dampingRatio =
                        if (motion == LyricsMotionStyle.KINETIC_BOUNCE || motion == LyricsMotionStyle.GRAVITY_DROP) 0.72f
                        else Spring.DampingRatioNoBouncy,
                    stiffness =
                        if (motion == LyricsMotionStyle.KINETIC_BOUNCE || motion == LyricsMotionStyle.GRAVITY_DROP) Spring.StiffnessMediumLow
                        else Spring.StiffnessLow,
                ),
            label = "lineScale",
        )
    val align = shown.voice.align()
    val rightToLeft = remember(shown.text) { shown.text.isRightToLeft() }
    val savedAccent = LocalAccent.current.highlight

    val lineDriftY by animateDpAsState(
        targetValue =
            when {
                motion == LyricsMotionStyle.KINETIC_BOUNCE && synced && !active && !passed && shown.sectionStart -> 12.dp
                motion == LyricsMotionStyle.GRAVITY_DROP && synced && !active && !passed -> (-8).dp
                (motion == LyricsMotionStyle.SHINKAI_GLOW || motion == LyricsMotionStyle.ECHO_TRAIL) && passed -> (-6).dp
                else -> 0.dp
            },
        animationSpec =
            spring(
                dampingRatio = if (motion == LyricsMotionStyle.GRAVITY_DROP) 0.62f else 0.86f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        label = "lineDriftY",
    )
    val entrySlideX = remember { Animatable(0f) }
    LaunchedEffect(active, motion, shown.voice) {
        if ((motion == LyricsMotionStyle.CUT_IMPACT || motion == LyricsMotionStyle.PRISM_GLITCH) && synced && active) {
            // Slide inward from inside the padding bounds so inactive or active lines never overflow the margin.
            val inwardDp = if (shown.voice == Voice.SECONDARY) -12f else 12f
            entrySlideX.snapTo(inwardDp)
            entrySlideX.animateTo(
                targetValue = 0f,
                animationSpec = tween(if (motion == LyricsMotionStyle.PRISM_GLITCH) 120 else 190),
            )
        } else {
            entrySlideX.snapTo(0f)
        }
    }
    val lineSlideX by animateDpAsState(
        targetValue =
            if (motion == LyricsMotionStyle.WAVE_DRIFT && synced && !active && shown.voice == Voice.SECONDARY) {
                (-6).dp
            } else {
                0.dp
            },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "lineSlideX",
    )
    val lineRotationX by animateFloatAsState(
        targetValue =
            when {
                motion != LyricsMotionStyle.STAGE_FLIP || !synced || active -> 0f
                passed -> -12f
                else -> 20f
            },
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
        label = "lineRotationX",
    )
    val hasEntryAccentBar =
        motion == LyricsMotionStyle.CUT_IMPACT || motion == LyricsMotionStyle.INK_BRUSH
    val cutBarProgress = remember { Animatable(0f) }
    LaunchedEffect(active, motion, shown.sectionStart) {
        if (hasEntryAccentBar && active) {
            cutBarProgress.snapTo(0f)
            cutBarProgress.animateTo(1f, tween(110))
            cutBarProgress.animateTo(
                if (shown.sectionStart) 0.82f else 0.36f,
                tween(280),
            )
        } else {
            cutBarProgress.snapTo(0f)
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .let {
                    if (!shown.interlude && (onSeek != null || onSelectVerse != null)) {
                        it.pressable(
                            onClick = onSeek ?: {},
                            onLongClick = onSelectVerse,
                            sink = 0.98f,
                        )
                    } else {
                        it
                    }
                }
                .then(
                    if (inLoop) {
                        Modifier.drawBehind {
                            drawRect(color = accent.copy(alpha = 0.11f))
                            drawRect(
                                color = accent.copy(alpha = 0.90f),
                                topLeft = Offset.Zero,
                                size = Size(3.dp.toPx(), size.height),
                            )
                        }.padding(start = 10.dp, end = 8.dp)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (saved) {
                        Modifier.drawBehind {
                            if (!inLoop) {
                                drawRect(
                                    color = savedAccent,
                                    topLeft = Offset(0f, 6.dp.toPx()),
                                    size = Size(3.dp.toPx(), (size.height - 12.dp.toPx()).coerceAtLeast(4f)),
                                )
                            }
                        }.let { mod -> if (!inLoop) mod.padding(start = 10.dp) else mod }
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (hasEntryAccentBar) {
                        Modifier.drawBehind {
                            val p = cutBarProgress.value
                            if (p > 0.01f) {
                                val barH = (size.height - 10.dp.toPx()).coerceAtLeast(4f) * p
                                val barW = (if (motion == LyricsMotionStyle.INK_BRUSH) 2.5.dp else 3.dp).toPx()
                                val barX =
                                    if (shown.voice == Voice.SECONDARY) size.width - barW else 0f
                                val barY = (size.height - barH) / 2f
                                drawRect(
                                    color = accent.copy(alpha = (0.35f + 0.65f * p).coerceIn(0f, 1f)),
                                    topLeft = Offset(barX, barY),
                                    size = Size(barW, barH),
                                )
                            }
                        }.padding(
                            start = if (shown.voice != Voice.SECONDARY) 9.dp else 0.dp,
                            end = if (shown.voice == Voice.SECONDARY) 9.dp else 0.dp,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(top = if (shown.sectionStart) SECTION_GAP else LINE_GAP, bottom = LINE_GAP)
                .then(
                    if (motion == LyricsMotionStyle.CINEMA_FOCUS && synced && !active) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(2.dp, BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier.alpha(0.62f)
                        }
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = (lineSlideX + entrySlideX.value.dp).toPx()
                    translationY = lineDriftY.toPx()
                    rotationX = lineRotationX
                    cameraDistance = 12f * density
                    transformOrigin = align.origin(rightToLeft)
                },
    ) {
        if (shown.interlude) {
            Interlude(shown, position, active, colors, motion = motion, accent = accent)
            return@Column
        }
        val display =
            remember(line, readingMode, romanized) {
                resolveLyricDisplay(line = line, mode = readingMode, romanizedFallback = romanized)
            }
        val singer = colors.singer(shown)
        display.mainRuns.forEach { run ->
            RunText(
                run = run,
                lineActive = active,
                position = position,
                singer = singer,
                colors = colors,
                align = align,
                motion = motion,
                accent = accent,
                energy = energy,
            )
        }
        display.readingRun?.let { reading ->
            RunText(
                run = reading,
                lineActive = active,
                position = position,
                singer = singer,
                colors = colors,
                align = align,
                motion = motion,
                accent = accent,
                energy = energy,
            )
        }
        display.translationTexts.forEach { translation ->
            TranslationSubtitle(
                text = translation,
                lineActive = active,
                align = align,
                motion = motion,
                accent = accent,
                colors = colors,
            )
        }
    }
}

@Composable
private fun RunText(
    run: LyricRun,
    lineActive: Boolean,
    position: State<Long>,
    singer: Color,
    colors: LyricColors,
    align: TextAlign,
    motion: LyricsMotionStyle,
    accent: Color,
    energy: () -> Float,
) {
    val style = remember(run.text, run.background, align) { styleFor(run, align) }
    val sweeps = lineActive && run.words.isNotEmpty()
    if (sweeps) {
        SweepText(
            text = run.text,
            words = run.words,
            position = position,
            style = style,
            sung = if (run.background) colors.backing else singer,
            unsung = colors.unsung,
            motion = motion,
            accent = accent,
            energy = energy,
            intensity = if (run.background) 0.72f else 1f,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        val color =
            when {
                lineActive && run.background -> colors.backing
                lineActive -> singer
                else -> colors.unsung
            }
        val shadow =
            when {
                lineActive && motion == LyricsMotionStyle.SHINKAI_GLOW ->
                    Shadow(
                        color = lerp(color, accent, 0.45f).copy(alpha = 0.55f),
                        offset = Offset.Zero,
                        blurRadius = 18f,
                    )
                lineActive && motion == LyricsMotionStyle.NEON_SURGE ->
                    Shadow(
                        color = lerp(color, accent, 0.65f).copy(alpha = 0.72f),
                        offset = Offset.Zero,
                        blurRadius = 24f,
                    )
                else -> null
            }
        BasicText(
            text = run.text,
            style = style.copy(color = color, shadow = shadow),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TranslationSubtitle(
    text: String,
    lineActive: Boolean,
    align: TextAlign,
    motion: LyricsMotionStyle,
    accent: Color,
    colors: LyricColors,
) {
    val activeTint = lerp(colors.lead, accent, 0.28f).copy(alpha = 0.88f)
    val idleTint = colors.unsung.copy(alpha = 0.72f)
    val inkColor by
        animateColorAsStateCompat(target = if (lineActive) activeTint else idleTint)
    val shadow =
        when {
            lineActive && motion == LyricsMotionStyle.SHINKAI_GLOW ->
                Shadow(
                    color = accent.copy(alpha = 0.35f),
                    offset = Offset.Zero,
                    blurRadius = 12f,
                )
            lineActive && motion == LyricsMotionStyle.NEON_SURGE ->
                Shadow(
                    color = accent.copy(alpha = 0.48f),
                    offset = Offset.Zero,
                    blurRadius = 16f,
                )
            else -> null
        }
    val style =
        remember(align, inkColor, shadow) {
            LyricType.copy(
                fontSize = LyricType.fontSize * 0.56f,
                lineHeight = LyricType.lineHeight * 0.62f,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
                textAlign = align,
                textDirection = TextDirection.Content,
                color = inkColor,
                shadow = shadow,
            )
        }
    BasicText(
        text = text,
        style = style,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

@Composable
private fun animateColorAsStateCompat(target: Color) =
    androidx.compose.animation.animateColorAsState(
        targetValue = target,
        animationSpec = tween(220),
        label = "translationInk",
    )

/** An instrumental break, shown as dots that fill over its length. */
@Composable
private fun Interlude(
    line: LyricLine,
    position: State<Long>,
    active: Boolean,
    colors: LyricColors,
    motion: LyricsMotionStyle,
    accent: Color,
) {
    val words =
        remember(line) {
            listOf(
                LyricWord(
                    line.startMs,
                    line.endMs,
                    0,
                    line.text.length,
                    background = false,
                ),
            )
        }
    val style = LyricType.copy(textAlign = TextAlign.Center)
    if (active) {
        SweepText(
            text = line.text,
            words = words,
            position = position,
            style = style,
            sung = colors.lead,
            unsung = colors.unsung,
            motion = motion,
            accent = accent,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        BasicText(
            text = line.text,
            style = style.copy(color = colors.unsung),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun styleFor(run: LyricRun, align: TextAlign): TextStyle {
    val base =
        if (run.background) {
            LyricType.copy(
                fontSize = LyricType.fontSize * 0.66f,
                lineHeight = LyricType.lineHeight * 0.7f,
                fontWeight = FontWeight.SemiBold,
                fontStyle = FontStyle.Italic,
            )
        } else {
            LyricType
        }
    val arabic =
        run.text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
    return base.copy(
        fontSize = if (arabic) (base.fontSize.value * ARABIC_SCALE).sp else base.fontSize,
        textAlign = align,
        textDirection = TextDirection.Content,
    )
}

private fun Voice.align(): TextAlign = when (this) {
    Voice.SECONDARY -> TextAlign.End
    Voice.GROUP -> TextAlign.Center
    else -> TextAlign.Start
}

/** The edge a line scales around: the one it is aligned to, mirrored for right-to-left text. */
private fun TextAlign.origin(rightToLeft: Boolean): TransformOrigin = when (this) {
    TextAlign.Center -> TransformOrigin.Center
    TextAlign.End -> if (rightToLeft) LEFT_EDGE else RIGHT_EDGE
    else -> if (rightToLeft) RIGHT_EDGE else LEFT_EDGE
}

private val LEFT_EDGE = TransformOrigin(0f, 0.5f)
private val RIGHT_EDGE = TransformOrigin(1f, 0.5f)

/** Whether the first strongly directional character of this text reads right to left. */
private fun String.isRightToLeft(): Boolean {
    for (char in this) {
        when (Character.getDirectionality(char)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            -> return true

            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
        }
    }
    return false
}

/** The line with its romanized reading as the main text and the original beneath. */
internal fun LyricLine.romanized(): LyricLine {
    val reading = transliteration ?: return this
    return copy(
        text = reading.text,
        words = reading.words,
        transliteration = TimedText(text = text, words = words),
    )
}
