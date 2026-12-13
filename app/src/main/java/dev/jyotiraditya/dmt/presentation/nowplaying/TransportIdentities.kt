package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberNextButtonState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPreviousButtonState
import androidx.media3.ui.compose.state.rememberRepeatButtonState
import androidx.media3.ui.compose.state.rememberSeekBackButtonState
import androidx.media3.ui.compose.state.rememberSeekForwardButtonState
import androidx.media3.ui.compose.state.rememberShuffleButtonState
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.GuardedSkip
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.PressSpring
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private const val HOLD_REPEAT_MS = 200L

private val PLAY_LEFT = listOf(0.22f to 0.14f, 0.548f to 0.32f, 0.548f to 0.68f, 0.22f to 0.86f)
private val PLAY_RIGHT = listOf(0.54f to 0.32f, 0.86f to 0.50f, 0.86f to 0.50f, 0.54f to 0.68f)
private val PAUSE_LEFT = listOf(0.20f to 0.16f, 0.42f to 0.16f, 0.42f to 0.84f, 0.20f to 0.84f)
private val PAUSE_RIGHT = listOf(0.58f to 0.16f, 0.80f to 0.16f, 0.80f to 0.84f, 0.58f to 0.84f)

/**
 * Returns the two 4-vertex normalized `[0..1, 0..1]` polygons forming either the Play triangle
 * (`progress = 0f`) or parallel Pause bars (`progress = 1f`).
 */
internal fun playPauseMorphPolygons(
    progress: Float,
): Pair<List<Pair<Float, Float>>, List<Pair<Float, Float>>> {
    val p = progress.coerceIn(0f, 1f)
    val left = PLAY_LEFT.zip(PAUSE_LEFT) { a, b -> lerpVertex(a, b, p) }
    val right = PLAY_RIGHT.zip(PAUSE_RIGHT) { a, b -> lerpVertex(a, b, p) }
    return left to right
}

private fun lerpVertex(
    a: Pair<Float, Float>,
    b: Pair<Float, Float>,
    t: Float,
): Pair<Float, Float> = (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)

/** Adaptive pill width for [MorphingTransport]'s central Play/Pause button. */
internal fun morphingPlayWidthDp(playing: Boolean, compact: Boolean): Float =
    if (compact) {
        if (playing) 64f else 46f
    } else {
        if (playing) 92f else 64f
    }

/** Adaptive corner radius for [MorphingTransport]'s central Play/Pause button. */
internal fun morphingPlayCornerDp(playing: Boolean, compact: Boolean): Float =
    if (compact) {
        if (playing) 22f else 12f
    } else {
        if (playing) 30f else 18f
    }

/** Visual dialect for [KineticSkipGlyph]. */
private enum class SkipGlyphStyle {
    BAR_TRIANGLE,
    DOUBLE_CHEVRON,
    MECHANICAL_STEP,
}

/** Spring-driven morphing Play <-> Pause vector icon. */
@Composable
private fun MorphingPlayPauseGlyph(
    playing: Boolean,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val morph by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "playPauseMorph",
    )
    Canvas(modifier = modifier.size(size)) {
        val (leftVerts, rightVerts) = playPauseMorphPolygons(morph)
        val punch = 1f + 0.06f * sin(morph.coerceIn(0f, 1f) * PI).toFloat()
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val leftPath =
            Path().apply {
                leftVerts.forEachIndexed { index, (ux, uy) ->
                    val x = cx + (ux * w - cx) * punch
                    val y = cy + (uy * h - cy) * punch
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        val rightPath =
            Path().apply {
                rightVerts.forEachIndexed { index, (ux, uy) ->
                    val x = cx + (ux * w - cx) * punch
                    val y = cy + (uy * h - cy) * punch
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        drawPath(leftPath, color = tint)
        drawPath(rightPath, color = tint)
    }
}

/** Custom-drawn skip icon with directional recoil impulse [kick] in `[0..1]`. */
@Composable
private fun KineticSkipGlyph(
    direction: Int,
    kick: Float,
    tint: Color,
    size: Dp,
    style: SkipGlyphStyle,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        fun mapX(u: Float): Float = if (direction >= 0) u * w else (1f - u) * w
        when (style) {
            SkipGlyphStyle.BAR_TRIANGLE -> {
                val triShift = direction * 4.5.dp.toPx() * kick
                val barShift = -direction * 1.2.dp.toPx() * kick
                val tri =
                    Path().apply {
                        moveTo(mapX(0.18f) + triShift, h * 0.22f)
                        lineTo(mapX(0.64f) + triShift, h * 0.50f)
                        lineTo(mapX(0.18f) + triShift, h * 0.78f)
                        close()
                    }
                drawPath(tri, color = tint)
                val x1 = mapX(0.70f) + barShift
                val x2 = mapX(0.82f) + barShift
                drawRect(
                    color = tint,
                    topLeft = Offset(minOf(x1, x2), h * 0.22f),
                    size = Size(kotlin.math.abs(x2 - x1), h * 0.56f),
                )
            }

            SkipGlyphStyle.DOUBLE_CHEVRON -> {
                val leadShift = direction * 5.5.dp.toPx() * kick
                val trailShift = direction * 3.0.dp.toPx() * kick
                val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Miter)
                val first =
                    Path().apply {
                        moveTo(mapX(0.18f) + trailShift, h * 0.24f)
                        lineTo(mapX(0.46f) + trailShift, h * 0.50f)
                        lineTo(mapX(0.18f) + trailShift, h * 0.76f)
                    }
                val second =
                    Path().apply {
                        moveTo(mapX(0.50f) + leadShift, h * 0.24f)
                        lineTo(mapX(0.78f) + leadShift, h * 0.50f)
                        lineTo(mapX(0.50f) + leadShift, h * 0.76f)
                    }
                drawPath(first, color = tint, style = stroke)
                drawPath(second, color = tint, style = stroke)
            }

            SkipGlyphStyle.MECHANICAL_STEP -> {
                val shift = direction * 3.5.dp.toPx() * kick
                val wedge =
                    Path().apply {
                        moveTo(mapX(0.14f) + shift, h * 0.20f)
                        lineTo(mapX(0.62f) + shift, h * 0.50f)
                        lineTo(mapX(0.14f) + shift, h * 0.80f)
                        close()
                    }
                drawPath(wedge, color = tint)
                val x1 = mapX(0.68f) + shift * 0.45f
                val x2 = mapX(0.84f) + shift * 0.45f
                drawRect(
                    color = tint,
                    topLeft = Offset(minOf(x1, x2), h * 0.20f),
                    size = Size(kotlin.math.abs(x2 - x1), h * 0.60f),
                )
            }
        }
    }
}

@Composable
private fun rememberSkipKick(): Pair<Float, () -> Unit> {
    val scope = rememberCoroutineScope()
    val anim = remember { Animatable(0f) }
    val fire = remember(scope, anim) {
        {
            scope.launch {
                anim.animateTo(1f, tween(70))
                anim.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = 520f))
            }
            Unit
        }
    }
    return anim.value to fire
}

@Composable
private fun KineticSkipTouchBox(
    direction: Int,
    description: String,
    glyphStyle: SkipGlyphStyle,
    glyphSize: Dp,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
    pressedScale: Float = 0.90f,
    depressOnPress: Boolean = false,
) {
    val (kick, fireKick) = rememberSkipKick()
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val currentPressed by rememberUpdatedState(pressed)
    val currentHold by rememberUpdatedState(onHold)
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = PressSpring,
        label = "skipScale",
    )
    val pressOffset by animateDpAsState(
        targetValue = if (pressed && depressOnPress) 1.5.dp else 0.dp,
        animationSpec = spring(stiffness = 700f),
        label = "skipDepress",
    )
    val startRepeat = remember(scope) {
        {
            scope.launch {
                while (currentPressed) {
                    fireKick()
                    currentHold()
                    delay(HOLD_REPEAT_MS)
                }
            }
            Unit
        }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = pressOffset.toPx()
                    alpha = if (enabled) 1f else 0.35f
                }
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = description,
                    onLongClick = startRepeat,
                    onClick = {
                        fireKick()
                        onClick()
                    },
                ),
    ) {
        KineticSkipGlyph(
            direction = direction,
            kick = kick,
            tint = tint,
            size = glyphSize,
            style = glyphStyle,
        )
    }
}

/**
 * Bespoke transport for Proposal 1 ("Escenario Morphing"):
 * Rounded-pill central Play/Pause that morphs width, corner radius, and glyph between paused and
 * playing states, flanked by translucent rounded-square skip keys and outer Shuffle/Repeat.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun MorphingTransport(
    player: Player,
    steps: SeekSteps,
    field: Color,
    ink: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    haptics: Boolean = LocalHapticsEnabled.current,
    albumMode: Boolean = false,
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    onShuffleLocked: () -> Unit = {},
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit = {},
) {
    val view = LocalView.current
    val coverPalette = LocalCoverPalette.current
    val playPause = rememberPlayPauseButtonState(player)
    val previous = rememberPreviousButtonState(player)
    val next = rememberNextButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val shuffle = rememberShuffleButtonState(player)
    val repeat = rememberRepeatButtonState(player, TRANSPORT_REPEAT_MODES)
    val playing = !playPause.showPlay

    val playWidth by animateDpAsState(
        targetValue = morphingPlayWidthDp(playing, compact).dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "morphPlayWidth",
    )
    val playHeight by animateDpAsState(
        targetValue = if (compact) 44.dp else 60.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "morphPlayHeight",
    )
    val playCorner by animateDpAsState(
        targetValue = morphingPlayCornerDp(playing, compact).dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "morphPlayCorner",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (playing) 0.72f else 0f,
        animationSpec = tween(260),
        label = "morphHaloAlpha",
    )
    val skipSide = if (compact) 40.dp else 52.dp
    val skipCorner = if (compact) 12.dp else 16.dp
    val skipGlyph = if (compact) 20.dp else 24.dp
    val playGlyph = if (compact) 22.dp else 28.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth(),
    ) {
        MorphingOuterToggle(
            icon = DmtIcons.Shuffle,
            description = stringResource(R.string.player_shuffle),
            active = !albumMode && shuffle.shuffleOn,
            dimColor = ink.secondary(field),
            ink = ink,
            accent = coverPalette.highlight,
            enabled = shuffle.isEnabled,
            onClick = {
                if (albumMode) {
                    DmtHaptics.thresholdDeactivate(view, haptics)
                    onShuffleLocked()
                } else {
                    DmtHaptics.tick(view, haptics)
                    shuffle.onClick()
                }
            },
            modifier = Modifier.graphicsLayer { alpha = if (albumMode) 0.36f else 1f },
        )

        KineticSkipTouchBox(
            direction = -1,
            description = stringResource(R.string.player_previous),
            glyphStyle = SkipGlyphStyle.BAR_TRIANGLE,
            glyphSize = skipGlyph,
            tint = ink,
            enabled = previous.isEnabled,
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.PREVIOUS)
                } else {
                    DmtHaptics.click(view, haptics)
                    previous.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekBack.onClick()
                steps.onStep(-seekBack.seekBackAmountMs)
            },
            modifier =
                Modifier.size(skipSide)
                    .clip(RoundedCornerShape(skipCorner))
                    .background(ink.copy(alpha = 0.08f)),
        )

        val playShape = RoundedCornerShape(playCorner)
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.width(playWidth)
                    .height(playHeight)
                    .onGloballyPositioned(onPlayButtonPlaced)
                    .border(
                        width = 1.5.dp,
                        color = coverPalette.highlight.copy(alpha = haloAlpha),
                        shape = playShape,
                    )
                    .padding(3.dp)
                    .clip(playShape)
                    .pressable(
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            playPause.onClick()
                        },
                        enabled = playPause.isEnabled,
                        sink = 0.93f,
                        label = stringResource(playPause.label),
                    )
                    .background(ink),
        ) {
            MorphingPlayPauseGlyph(playing = playing, tint = field, size = playGlyph)
        }

        KineticSkipTouchBox(
            direction = 1,
            description = stringResource(R.string.player_next),
            glyphStyle = SkipGlyphStyle.BAR_TRIANGLE,
            glyphSize = skipGlyph,
            tint = ink,
            enabled = next.isEnabled,
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.NEXT)
                } else {
                    DmtHaptics.click(view, haptics)
                    next.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekForward.onClick()
                steps.onStep(seekForward.seekForwardAmountMs)
            },
            modifier =
                Modifier.size(skipSide)
                    .clip(RoundedCornerShape(skipCorner))
                    .background(ink.copy(alpha = 0.08f)),
        )

        MorphingOuterToggle(
            icon =
                if (repeat.repeatModeState == Player.REPEAT_MODE_ONE) {
                    DmtIcons.RepeatOne
                } else {
                    DmtIcons.Repeat
                },
            description = stringResource(R.string.player_repeat),
            active = repeat.repeatModeState != Player.REPEAT_MODE_OFF,
            dimColor = ink.secondary(field),
            ink = ink,
            accent = coverPalette.highlight,
            enabled = repeat.isEnabled,
            onClick = {
                DmtHaptics.tick(view, haptics)
                repeat.onClick()
            },
        )
    }
}

@Composable
private fun MorphingOuterToggle(
    icon: Int,
    description: String,
    active: Boolean,
    dimColor: Color,
    ink: Color,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(if (active) ink else dimColor, label = "morphToggleTint")
    val dotScale by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "morphDot",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            modifier.size(40.dp)
                .pressable(onClick = onClick, enabled = enabled, label = description),
    ) {
        DmtIcon(icon = icon, tint = tint, size = 20.dp, description = description)
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier =
                Modifier.size(4.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .background(accent),
        )
    }
}

/**
 * Bespoke transport for Proposal 2 ("Doble Plano · Letras Vivas"):
 * Circular Play/Pause that transitions from a crisp outlined ring (paused) into a solid inverted
 * circle surrounded by an expanding concentric cover-accent halo (playing), flanked by minimalist
 * double-chevron kinetic skip controls.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun EditorialRingTransport(
    player: Player,
    steps: SeekSteps,
    field: Color,
    ink: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    haptics: Boolean = LocalHapticsEnabled.current,
    albumMode: Boolean = false,
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    onShuffleLocked: () -> Unit = {},
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit = {},
) {
    val view = LocalView.current
    val coverPalette = LocalCoverPalette.current
    val playPause = rememberPlayPauseButtonState(player)
    val previous = rememberPreviousButtonState(player)
    val next = rememberNextButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val shuffle = rememberShuffleButtonState(player)
    val repeat = rememberRepeatButtonState(player, TRANSPORT_REPEAT_MODES)
    val playing = !playPause.showPlay

    val circleSize by animateDpAsState(
        targetValue = if (compact) 48.dp else 66.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "ringSize",
    )
    val circleFill by animateColorAsState(
        targetValue = if (playing) ink else ink.copy(alpha = 0.08f),
        animationSpec = tween(220),
        label = "ringFill",
    )
    val circleInk by animateColorAsState(
        targetValue = if (playing) field else ink,
        animationSpec = tween(220),
        label = "ringInk",
    )
    val haloScale by animateFloatAsState(
        targetValue = if (playing) 1.13f else 0.94f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 320f),
        label = "ringHaloScale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (playing) 0.72f else 0f,
        animationSpec = tween(240),
        label = "ringHaloAlpha",
    )
    val skipSide = if (compact) 42.dp else 52.dp
    val skipGlyph = if (compact) 22.dp else 26.dp
    val playGlyph = if (compact) 22.dp else 28.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth(),
    ) {
        RingOuterToggle(
            icon = DmtIcons.Shuffle,
            description = stringResource(R.string.player_shuffle),
            active = !albumMode && shuffle.shuffleOn,
            dimColor = ink.secondary(field),
            ink = ink,
            accent = coverPalette.highlight,
            enabled = shuffle.isEnabled,
            onClick = {
                if (albumMode) {
                    DmtHaptics.thresholdDeactivate(view, haptics)
                    onShuffleLocked()
                } else {
                    DmtHaptics.tick(view, haptics)
                    shuffle.onClick()
                }
            },
            modifier = Modifier.graphicsLayer { alpha = if (albumMode) 0.36f else 1f },
        )

        KineticSkipTouchBox(
            direction = -1,
            description = stringResource(R.string.player_previous),
            glyphStyle = SkipGlyphStyle.DOUBLE_CHEVRON,
            glyphSize = skipGlyph,
            tint = ink,
            enabled = previous.isEnabled,
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.PREVIOUS)
                } else {
                    DmtHaptics.click(view, haptics)
                    previous.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekBack.onClick()
                steps.onStep(-seekBack.seekBackAmountMs)
            },
            modifier = Modifier.size(skipSide),
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(circleSize + 10.dp)
                    .drawBehind {
                        if (haloAlpha > 0.01f) {
                            val radius = (circleSize.toPx() / 2f) * haloScale
                            drawCircle(
                                color = coverPalette.highlight.copy(alpha = haloAlpha),
                                radius = radius,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(circleSize)
                        .onGloballyPositioned(onPlayButtonPlaced)
                        .clip(CircleShape)
                        .border(2.dp, ink, CircleShape)
                        .pressable(
                            onClick = {
                                DmtHaptics.click(view, haptics)
                                playPause.onClick()
                            },
                            enabled = playPause.isEnabled,
                            sink = 0.92f,
                            label = stringResource(playPause.label),
                        )
                        .background(circleFill),
            ) {
                MorphingPlayPauseGlyph(playing = playing, tint = circleInk, size = playGlyph)
            }
        }

        KineticSkipTouchBox(
            direction = 1,
            description = stringResource(R.string.player_next),
            glyphStyle = SkipGlyphStyle.DOUBLE_CHEVRON,
            glyphSize = skipGlyph,
            tint = ink,
            enabled = next.isEnabled,
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.NEXT)
                } else {
                    DmtHaptics.click(view, haptics)
                    next.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekForward.onClick()
                steps.onStep(seekForward.seekForwardAmountMs)
            },
            modifier = Modifier.size(skipSide),
        )

        RingOuterToggle(
            icon =
                if (repeat.repeatModeState == Player.REPEAT_MODE_ONE) {
                    DmtIcons.RepeatOne
                } else {
                    DmtIcons.Repeat
                },
            description = stringResource(R.string.player_repeat),
            active = repeat.repeatModeState != Player.REPEAT_MODE_OFF,
            dimColor = ink.secondary(field),
            ink = ink,
            accent = coverPalette.highlight,
            enabled = repeat.isEnabled,
            onClick = {
                DmtHaptics.tick(view, haptics)
                repeat.onClick()
            },
        )
    }
}

@Composable
private fun RingOuterToggle(
    icon: Int,
    description: String,
    active: Boolean,
    dimColor: Color,
    ink: Color,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(if (active) ink else dimColor, label = "ringToggleTint")
    val barWidthFraction by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "ringTick",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            modifier.size(40.dp)
                .pressable(onClick = onClick, enabled = enabled, label = description),
    ) {
        DmtIcon(icon = icon, tint = tint, size = 20.dp, description = description)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier =
                Modifier.width(18.dp)
                    .height(2.dp)
                    .graphicsLayer { scaleX = barWidthFraction }
                    .background(accent),
        )
    }
}

/**
 * Bespoke transport for Proposal 3 ("Consola Modular Plana"):
 * Full-width mechanical Swiss Hi-Fi key rack with sharp 1.dp hairline dividers, tactile
 * hardware depression on press, wide central Play/Pause key with expanding cover-accent LED
 * power bar, and corner LED squares on Shuffle and Repeat.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun ModularRackTransport(
    player: Player,
    steps: SeekSteps,
    field: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    haptics: Boolean = LocalHapticsEnabled.current,
    albumMode: Boolean = false,
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    onShuffleLocked: () -> Unit = {},
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit = {},
) {
    val view = LocalView.current
    val coverPalette = LocalCoverPalette.current
    val playPause = rememberPlayPauseButtonState(player)
    val previous = rememberPreviousButtonState(player)
    val next = rememberNextButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val shuffle = rememberShuffleButtonState(player)
    val repeat = rememberRepeatButtonState(player, TRANSPORT_REPEAT_MODES)
    val playing = !playPause.showPlay
    val ledProgress by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "rackLed",
    )
    val dividerColor = ink.copy(alpha = 0.16f)
    val dim = ink.secondary(field)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .height(60.dp)
                .border(1.dp, ink.copy(alpha = 0.24f)),
    ) {
        RackLedToggleKey(
            icon = DmtIcons.Shuffle,
            description = stringResource(R.string.player_shuffle),
            active = !albumMode && shuffle.shuffleOn,
            ink = ink,
            dim = dim,
            accent = coverPalette.highlight,
            enabled = shuffle.isEnabled,
            onClick = {
                if (albumMode) {
                    DmtHaptics.thresholdDeactivate(view, haptics)
                    onShuffleLocked()
                } else {
                    DmtHaptics.tick(view, haptics)
                    shuffle.onClick()
                }
            },
            modifier =
                Modifier.width(46.dp)
                    .fillMaxHeight()
                    .graphicsLayer { alpha = if (albumMode) 0.36f else 1f },
        )

        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(dividerColor))

        KineticSkipTouchBox(
            direction = -1,
            description = stringResource(R.string.player_previous),
            glyphStyle = SkipGlyphStyle.MECHANICAL_STEP,
            glyphSize = 24.dp,
            tint = ink,
            enabled = previous.isEnabled,
            pressedScale = 0.94f,
            depressOnPress = true,
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.PREVIOUS)
                } else {
                    DmtHaptics.click(view, haptics)
                    previous.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekBack.onClick()
                steps.onStep(-seekBack.seekBackAmountMs)
            },
            modifier = Modifier.width(56.dp).fillMaxHeight().background(ink.copy(alpha = 0.04f)),
        )

        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(dividerColor))

        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.weight(1f)
                    .fillMaxHeight()
                    .onGloballyPositioned(onPlayButtonPlaced)
                    .pressable(
                        onClick = {
                            DmtHaptics.click(view, haptics)
                            playPause.onClick()
                        },
                        enabled = playPause.isEnabled,
                        sink = 0.96f,
                        label = stringResource(playPause.label),
                    )
                    .background(ink),
        ) {
            MorphingPlayPauseGlyph(playing = playing, tint = field, size = 28.dp)
            Box(
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .graphicsLayer { scaleX = ledProgress }
                        .background(coverPalette.highlight),
            )
        }

        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(dividerColor))

        KineticSkipTouchBox(
            direction = 1,
            description = stringResource(R.string.player_next),
            glyphStyle = SkipGlyphStyle.MECHANICAL_STEP,
            glyphSize = 24.dp,
            tint = ink,
            enabled = next.isEnabled,
            pressedScale = 0.94f,
            depressOnPress = true,
            onClick = {
                if (onRequestSkip != null) {
                    onRequestSkip(GuardedSkip.NEXT)
                } else {
                    DmtHaptics.click(view, haptics)
                    next.onClick()
                }
            },
            onHold = {
                DmtHaptics.tick(view, haptics)
                seekForward.onClick()
                steps.onStep(seekForward.seekForwardAmountMs)
            },
            modifier = Modifier.width(56.dp).fillMaxHeight().background(ink.copy(alpha = 0.04f)),
        )

        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(dividerColor))

        RackLedToggleKey(
            icon =
                if (repeat.repeatModeState == Player.REPEAT_MODE_ONE) {
                    DmtIcons.RepeatOne
                } else {
                    DmtIcons.Repeat
                },
            description = stringResource(R.string.player_repeat),
            active = repeat.repeatModeState != Player.REPEAT_MODE_OFF,
            ink = ink,
            dim = dim,
            accent = coverPalette.highlight,
            enabled = repeat.isEnabled,
            onClick = {
                DmtHaptics.tick(view, haptics)
                repeat.onClick()
            },
            modifier = Modifier.width(46.dp).fillMaxHeight(),
        )
    }
}

@Composable
private fun RackLedToggleKey(
    icon: Int,
    description: String,
    active: Boolean,
    ink: Color,
    dim: Color,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(if (active) ink else dim, label = "rackToggleTint")
    val keyFill by animateColorAsState(
        if (active) ink.copy(alpha = 0.08f) else Color.Transparent,
        label = "rackToggleFill",
    )
    val ledScale by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "rackLedSquare",
    )
    Box(
        modifier =
            modifier
                .background(keyFill)
                .pressable(onClick = onClick, enabled = enabled, sink = 0.94f, label = description),
    ) {
        Box(
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(5.dp)
                    .graphicsLayer {
                        scaleX = ledScale
                        scaleY = ledScale
                    }
                    .background(accent),
        )
        DmtIcon(
            icon = icon,
            tint = tint,
            size = 20.dp,
            description = description,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
