package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jyotiraditya.dmt.core.model.Track
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.AudioQuality
import dev.jyotiraditya.dmt.domain.model.Cover
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.Spec
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.motion.PAGE_MS
import dev.jyotiraditya.dmt.ui.motion.SurfaceSpring
import dev.jyotiraditya.dmt.ui.theme.Dark
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.AtmospherePalette
import dev.jyotiraditya.dmt.util.atmospherePalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val TURNTABLE_PLAYING_DEG_PER_SEC = 180f
private const val TURNTABLE_SPIN_UP_RATE = 5.5f
private const val TURNTABLE_COAST_DOWN_RATE = 2.8f
internal const val VINYL_SLEEVE_RATIO = 0.78f
internal const val VINYL_DISC_RATIO = 0.76f
internal const val VINYL_PULL_TRAVEL_RATIO = 0.23f
private const val VINYL_PAUSED_PULL = 0.55f
private const val VINYL_REVEAL_START = 0.32f
private val EditorialPaper = Color(0xFFF3EFE7)
private val EditorialInk = Color(0xFF18181B)
private val EditorialMuted = Color(0xFF5A5A62)
private val EditorialHairline = Color(0x2618181B)

internal val StormNight = Color(0xFF0A0D14)
internal val NebulaVoid = Color(0xFF07080F)
internal val AuroraNight = Color(0xFF060E14)
internal val WindowGlassNight = Color(0xFF090C13)
internal val RainyNight = Color(0xFF0C1018)
internal val SunlitDusk = Color(0xFF18110B)
internal val EmberCharcoal = Color(0xFF100A08)
internal val WinterNight = Color(0xFF0B111C)

/** Effective canvas fill colour for the playing page given [coverField], [style] and [scene]. */
internal fun effectivePlayerField(
    coverField: Color,
    style: PlayerStyle,
    scene: AmbientScene = AmbientScene.NONE,
    tintWithCover: Boolean = false,
): Color =
    when (scene) {
        AmbientScene.NONE -> if (style == PlayerStyle.ATMOSPHERE) Night else coverField
        AmbientScene.AUTO -> if (tintWithCover) coverField else Night
        AmbientScene.STORM,
        AmbientScene.NEBULA,
        AmbientScene.AURORA,
        AmbientScene.WINDOW_RAIN,
        AmbientScene.RAINY_CHILL,
        AmbientScene.SUNLIT,
        AmbientScene.EMBERS,
        AmbientScene.SNOWFALL ->
            if (tintWithCover) tintedSceneGround(coverField, scene) else classicSceneGround(scene)
    }

/** Smoothly maps [progress] within [start]..[end] using cubic smoothstep. */
internal fun transitionSegment(progress: Float, start: Float, end: Float): Float {
    if (end <= start) return if (progress >= end) 1f else 0f
    val t = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * How far the vinyl disc protrudes from behind the sleeve during the sheet transition, given
 * [sheetProgress] in `0f..1f` and the resting [playPull] target.
 */
internal fun vinylPullFraction(sheetProgress: Float, playPull: Float): Float =
    (transitionSegment(sheetProgress, VINYL_REVEAL_START, 1f) * playPull).coerceIn(0f, 1f)

internal const val MINI_VINYL_PEEK_RATIO = 0.56f

/** Pull fraction bridging the peeking mini-vinyl into the full turntable during sheet flight. */
internal fun miniToFullVinylPull(
    sheetProgress: Float,
    playPull: Float,
    miniPeekRatio: Float = MINI_VINYL_PEEK_RATIO,
): Float {
    val t = transitionSegment(sheetProgress, 0.08f, 0.92f)
    val factor = miniPeekRatio + (1f - miniPeekRatio) * t
    return (factor * playPull).coerceIn(0f, 1f)
}

/** Shared rotational and slide-out state for the turntable disc across mini/full transitions. */
@Stable
internal class TurntableState {
    var angle by mutableFloatStateOf(0f)
    var velocity by mutableFloatStateOf(0f)
    var playPull by mutableFloatStateOf(VINYL_PAUSED_PULL)
}

/** Drives [TurntableState] rotation inertia and play/pause pull while [active] is true. */
@Composable
internal fun rememberTurntableState(playing: Boolean, active: Boolean): TurntableState {
    val state = remember { TurntableState() }
    val animatedPull by
        animateFloatAsState(
            targetValue = if (playing) 1f else VINYL_PAUSED_PULL,
            animationSpec = SurfaceSpring,
            label = "vinylPull",
        )
    state.playPull = animatedPull

    LaunchedEffect(playing, active) {
        if (!active) {
            state.velocity = 0f
            return@LaunchedEffect
        }
        val target = if (playing) TURNTABLE_PLAYING_DEG_PER_SEC else 0f
        var lastNs = 0L
        while (playing || state.velocity > 0.01f) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = (now - lastNs) / 1_000_000_000f
                    state.velocity = stepTurntableVelocity(state.velocity, target, dt)
                    state.angle = (state.angle + state.velocity * dt) % 360f
                }
                lastNs = now
            }
        }
    }
    return state
}

/**
 * Steps a turntable platter's angular velocity toward [targetDegPerSec] over [deltaSec] seconds,
 * accelerating firmly when starting and coasting smoothly down when paused.
 */
internal fun stepTurntableVelocity(
    currentDegPerSec: Float,
    targetDegPerSec: Float,
    deltaSec: Float,
): Float {
    val dt = deltaSec.coerceIn(0f, 0.1f)
    if (dt == 0f) return currentDegPerSec
    val diff = targetDegPerSec - currentDegPerSec
    if (abs(diff) <= 0.4f) return targetDegPerSec
    val rate = if (targetDegPerSec > currentDegPerSec) TURNTABLE_SPIN_UP_RATE else TURNTABLE_COAST_DOWN_RATE
    val next = currentDegPerSec + diff * (1f - exp(-rate * dt))
    return if (abs(targetDegPerSec - next) <= 0.4f) targetDegPerSec else next
}

/** Archival catalog stamp displayed beneath the cover in [PlayerStyle.EDITORIAL]. */
internal data class EditorialCaption(val catalog: String, val specLine: String)

/** Builds the catalog number and concise audio spec line for [PlayerStyle.EDITORIAL]. */
internal fun buildEditorialCaption(
    track: Track?,
    queuePosition: Int,
    tech: List<Spec>,
    quality: AudioQuality?,
): EditorialCaption =
    buildEditorialCaption(
        trackNumber = track?.trackNumber ?: 0,
        discNumber = track?.discNumber ?: 0,
        queuePosition = queuePosition,
        tech = tech,
        quality = quality,
    )

internal fun buildEditorialCaption(
    trackNumber: Int,
    discNumber: Int,
    queuePosition: Int,
    tech: List<Spec>,
    quality: AudioQuality?,
): EditorialCaption {
    val catalog =
        when {
            trackNumber > 0 -> {
                val padded = trackNumber.toString().padStart(2, '0')
                if (discNumber > 1) "D$discNumber · NO. $padded" else "NO. $padded"
            }

            queuePosition >= 0 -> "#${(queuePosition + 1).toString().padStart(2, '0')}"

            else -> ""
        }

    val specValues =
        tech.map { it.value.trim() }.filter { it.isNotEmpty() }.distinct().take(3)
    val specLine =
        if (specValues.isNotEmpty()) {
            specValues.joinToString(" · ")
        } else {
            when (quality) {
                AudioQuality.DOLBY_ATMOS -> "DOLBY ATMOS"
                AudioQuality.DOLBY -> "DOLBY AUDIO"
                AudioQuality.HI_RES_LOSSLESS -> "HI-RES"
                AudioQuality.LOSSLESS -> "LOSSLESS"
                null -> ""
            }
        }
    return EditorialCaption(catalog = catalog, specLine = specLine)
}

/** Extracts and smoothly animates the 3-colour ambient palette of [cover]. */
@Composable
internal fun rememberAtmospherePalette(cover: Cover, fallback: Color): AtmospherePalette {
    var sampled by remember(fallback) {
        mutableStateOf(
            AtmospherePalette(
                primary = fallback,
                secondary = fallback.copy(alpha = 0.7f),
                tertiary = Color(0xFF334155),
            ),
        )
    }
    LaunchedEffect(cover, fallback) {
        sampled =
            when (cover) {
                is Cover.Ready -> cover.bitmap.atmospherePalette(fallback)
                else ->
                    AtmospherePalette(
                        primary = fallback,
                        secondary = fallback.copy(alpha = 0.7f),
                        tertiary = Color(0xFF334155),
                    )
            }
    }
    val p by animateColorAsState(sampled.primary, tween(PAGE_MS), label = "atmoPrimary")
    val s by animateColorAsState(sampled.secondary, tween(PAGE_MS), label = "atmoSecondary")
    val t by animateColorAsState(sampled.tertiary, tween(PAGE_MS), label = "atmoTertiary")
    return AtmospherePalette(primary = p, secondary = s, tertiary = t)
}

/** Soft drifting multi-orb ambient backdrop rendered over [Night] in [PlayerStyle.ATMOSPHERE]. */
internal fun Modifier.atmosphereBackdrop(
    palette: AtmospherePalette,
    enabled: Boolean,
    playing: Boolean,
    visibility: () -> Float,
): Modifier = composed {
    if (!enabled) return@composed this
    val transition = rememberInfiniteTransition(label = "atmosphereDrift")
    val phase by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = if (playing) 18_000 else 32_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "atmoPhase",
        )
    drawBehind {
        val strength = visibility().coerceIn(0f, 1f)
        if (strength <= 0.01f) return@drawBehind
        val w = size.width
        val h = size.height

        val orb1 = Offset(w * (0.28f + 0.14f * cos(phase)), h * (0.26f + 0.10f * sin(phase)))
        drawRect(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            palette.primary.copy(alpha = 0.44f * strength),
                            Color.Transparent,
                        ),
                    center = orb1,
                    radius = maxOf(w, h) * 0.65f,
                ),
        )

        val orb2 =
            Offset(
                w * (0.76f + 0.12f * sin(phase + 1.8f)),
                h * (0.42f + 0.12f * cos(phase + 1.8f)),
            )
        drawRect(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            palette.secondary.copy(alpha = 0.34f * strength),
                            Color.Transparent,
                        ),
                    center = orb2,
                    radius = maxOf(w, h) * 0.58f,
                ),
        )

        val orb3 =
            Offset(
                w * (0.48f + 0.16f * cos(phase + 3.6f)),
                h * (0.78f + 0.08f * sin(phase + 3.6f)),
            )
        drawRect(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            palette.tertiary.copy(alpha = 0.28f * strength),
                            Color.Transparent,
                        ),
                    center = orb3,
                    radius = maxOf(w, h) * 0.55f,
                ),
        )
    }
}

/** Dark collector's vinyl body tint blending deep satin graphite with the cover colour. */
internal fun vinylPressingColor(tint: Color): Color =
    lerp(Color(0xFF16181F), tint, 0.28f)

/** Collector-tinted vinyl disc with rim light, rotating satin groove sheen and groove glints. */
@Composable
internal fun VinylDisc(
    cover: Cover,
    angle: Float,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val accentLabel = LocalAccent.current.highlight
    val pressing = vinylPressingColor(tint)
    val rimLight = lerp(Color.White, tint, 0.24f)
    val sheenTint = lerp(Color.White, tint, 0.32f)
    val labelRing = lerp(tint, accentLabel, 0.35f)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier.drawBehind {
                val radius = size.minDimension * 0.62f
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors =
                                listOf(
                                    tint.copy(alpha = 0.28f),
                                    tint.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                        ),
                    radius = radius,
                )
            },
    ) {
        // Rotating platter with deep grooves, rotating satin sheen, groove glints and centre art.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize().graphicsLayer { rotationZ = angle },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors =
                                listOf(
                                    lerp(pressing, Color.Black, 0.20f),
                                    pressing,
                                    lerp(pressing, Color.Black, 0.14f),
                                ),
                        ),
                    radius = radius,
                )
                // Anisotropic satin groove sheen rotates with the pressing so angular velocity reads clearly.
                drawCircle(
                    brush =
                        Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.08f to sheenTint.copy(alpha = 0.22f),
                            0.18f to Color.Transparent,
                            0.50f to Color.Transparent,
                            0.58f to sheenTint.copy(alpha = 0.24f),
                            0.68f to Color.Transparent,
                            1.00f to Color.Transparent,
                        ),
                    radius = radius * 0.67f,
                    style = Stroke(width = radius * 0.60f),
                )
                val grooveFactors = listOf(0.93f, 0.86f, 0.79f, 0.72f, 0.65f, 0.58f, 0.50f, 0.43f)
                grooveFactors.forEachIndexed { idx, factor ->
                    val grooveColor =
                        if (idx % 2 == 0) {
                            NightInk.copy(alpha = 0.16f)
                        } else {
                            Color.Black.copy(alpha = 0.28f)
                        }
                    drawCircle(
                        color = grooveColor,
                        radius = radius * factor,
                        style = Stroke(width = 0.9.dp.toPx()),
                    )
                }
                // Delicate curved groove-glint highlight arcs across asymmetric angles for rotation & inertia clarity.
                val glintArcs =
                    listOf(
                        Triple(0.91f, 18f, 22f),
                        Triple(0.83f, 148f, 26f),
                        Triple(0.74f, 296f, 20f),
                        Triple(0.66f, 82f, 32f),
                        Triple(0.58f, 214f, 16f),
                        Triple(0.50f, 344f, 24f),
                    )
                val glintStroke = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round)
                glintArcs.forEach { (factor, startAngle, sweepAngle) ->
                    val arcRadius = radius * factor
                    drawArc(
                        color = sheenTint.copy(alpha = 0.28f),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = glintStroke,
                    )
                }
                // Subtle specular index arc near the run-out groove ring.
                val runOutRadius = radius * 0.40f
                drawArc(
                    color = rimLight.copy(alpha = 0.42f),
                    startAngle = 32f,
                    sweepAngle = 22f,
                    useCenter = false,
                    topLeft = Offset(center.x - runOutRadius, center.y - runOutRadius),
                    size = Size(runOutRadius * 2f, runOutRadius * 2f),
                    style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round),
                )
                drawCircle(color = labelRing, radius = radius * 0.35f)
            }
            if (cover is Cover.Ready) {
                val bitmap = remember(cover.bitmap) { cover.bitmap.asImageBitmap() }
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(0.32f).clip(CircleShape),
                )
            }
            Canvas(modifier = Modifier.fillMaxSize(0.10f)) {
                drawCircle(color = Dark, radius = size.minDimension / 2f)
                drawCircle(
                    color = NightInk.copy(alpha = 0.32f),
                    radius = size.minDimension / 2f,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // Stationary beveled specular rim light separating the dark vinyl edge from OLED black.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val rimStroke = 1.4.dp.toPx()
            drawCircle(
                brush =
                    Brush.sweepGradient(
                        0.00f to tint.copy(alpha = 0.24f),
                        0.14f to rimLight.copy(alpha = 0.44f),
                        0.28f to tint.copy(alpha = 0.22f),
                        0.50f to tint.copy(alpha = 0.20f),
                        0.66f to rimLight.copy(alpha = 0.48f),
                        0.84f to tint.copy(alpha = 0.26f),
                        1.00f to tint.copy(alpha = 0.24f),
                    ),
                radius = (radius - rimStroke / 2f).coerceAtLeast(1f),
                style = Stroke(width = rimStroke),
            )
        }
    }
}

/** Cover paired with a sliding collector-tinted vinyl record that spins up and coasts smoothly. */
@Composable
internal fun VinylCoverFrame(
    cover: Cover,
    animatedArtUrl: String?,
    playing: Boolean,
    turntable: TurntableState,
    vinylTint: Color,
    onPlaced: (LayoutCoordinates) -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Rotating vinyl record peeking behind the right edge of the sleeve.
        VinylDisc(
            cover = cover,
            angle = turntable.angle,
            tint = vinylTint,
            modifier =
                Modifier.align(Alignment.CenterEnd)
                    .fillMaxSize(VINYL_DISC_RATIO)
                    .graphicsLayer {
                        translationX =
                            -size.width *
                                (VINYL_PULL_TRAVEL_RATIO / VINYL_DISC_RATIO) *
                                (1f - turntable.playPull)
                    },
        )

        // Front square sleeve anchored slightly left.
        Box(
            modifier =
                Modifier.align(Alignment.CenterStart)
                    .fillMaxSize(VINYL_SLEEVE_RATIO)
                    .shadow(elevation = 14.dp, clip = false)
                    .border(1.dp, NightInk.copy(alpha = 0.14f))
                    .onGloballyPositioned(onPlaced),
        ) {
            Artwork(cover = cover, modifier = Modifier.fillMaxSize())
            animatedArtUrl?.let { url ->
                AnimatedCover(url = url, playing = playing, modifier = Modifier.fillMaxSize())
            }
            overlay()
        }
    }
}

/** Framed archival collector's sleeve with catalog index and technical spec stamp. */
@Composable
internal fun EditorialCoverFrame(
    cover: Cover,
    animatedArtUrl: String?,
    playing: Boolean,
    caption: EditorialCaption,
    onPlaced: (LayoutCoordinates) -> Unit,
    artworkHidden: Boolean = false,
    reveal: () -> Float = { 1f },
    overlay: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Mat paper backdrop fades smoothly behind the flying cover without shifting bounds.
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        val r = reveal()
                        alpha = r
                        shadowElevation = 10.dp.toPx() * r
                    }
                    .background(EditorialPaper)
                    .border(1.dp, EditorialHairline),
        )
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxHeight()
                            .aspectRatio(1f)
                            .border(0.75.dp, EditorialHairline)
                            .graphicsLayer { alpha = if (artworkHidden) 0f else 1f }
                            .onGloballyPositioned(onPlaced),
                ) {
                    Artwork(cover = cover, modifier = Modifier.fillMaxSize())
                    animatedArtUrl?.let { url ->
                        AnimatedCover(url = url, playing = playing, modifier = Modifier.fillMaxSize())
                    }
                    overlay()
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(top = 8.dp)
                        .graphicsLayer {
                            val r = reveal()
                            alpha = r
                            translationY = 10.dp.toPx() * (1f - r)
                        },
            ) {
                Text(
                    text = caption.catalog,
                    style =
                        Numerals.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.1.sp,
                        ),
                    color = EditorialInk,
                    maxLines = 1,
                )
                if (caption.specLine.isNotEmpty()) {
                    Text(
                        text = caption.specLine,
                        style =
                            Numerals.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.6.sp,
                            ),
                        color = EditorialMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
    }
}

/** Luminous cover presentation nested inside an ambient radial aura. */
@Composable
internal fun AtmosphereCoverFrame(
    cover: Cover,
    animatedArtUrl: String?,
    playing: Boolean,
    palette: AtmospherePalette,
    onPlaced: (LayoutCoordinates) -> Unit,
    artworkHidden: Boolean = false,
    reveal: () -> Float = { 1f },
    overlay: @Composable BoxScope.() -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.fillMaxSize()
                .drawBehind {
                    val r = reveal().coerceIn(0f, 1f)
                    if (r <= 0.01f) return@drawBehind
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        palette.primary.copy(alpha = 0.50f * r),
                                        palette.secondary.copy(alpha = 0.22f * r),
                                        Color.Transparent,
                                    ),
                            ),
                        radius = size.minDimension * 0.66f,
                    )
                },
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize(0.95f)
                    .graphicsLayer { alpha = if (artworkHidden) 0f else 1f }
                    .shadow(elevation = 18.dp, clip = false)
                    .border(1.dp, NightInk.copy(alpha = 0.16f))
                    .onGloballyPositioned(onPlaced),
        ) {
            Artwork(cover = cover, modifier = Modifier.fillMaxSize())
            animatedArtUrl?.let { url ->
                AnimatedCover(url = url, playing = playing, modifier = Modifier.fillMaxSize())
            }
            overlay()
        }
    }
}
