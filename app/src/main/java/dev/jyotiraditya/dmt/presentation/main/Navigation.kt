package dev.jyotiraditya.dmt.presentation.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.presentation.navigation.Place
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.background
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal val BackRowHeight = 52.dp

/** The wordmark at the top level or a back link inside a page, with the destinations at the end. */
@Composable
internal fun TopBar(
    place: Place,
    backLabel: String?,
    onBack: () -> Unit,
    onPlace: (Place) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(Ground)
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(60.dp)
                .padding(horizontal = Margin),
    ) {
        AnimatedContent(
            targetState = backLabel,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "barLead",
            modifier = Modifier.weight(1f),
        ) { label ->
            if (label == null) {
                Box(contentAlignment = Alignment.CenterStart) {
                    Wordmark(
                        modifier =
                            Modifier.pressable(
                                onClick = { onPlace(Place.LISTEN) },
                                label = "dmt",
                            ),
                    )
                }
            } else {
                BackLinkLabel(label = label, onBack = onBack)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Place.entries.forEach { p ->
                val color by animateColorAsState(if (p == place) Ink else Muted, label = "navWord")
                Text(
                    text = stringResource(p.label),
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                    modifier =
                        Modifier.pressable(
                            onClick = { onPlace(p) },
                            role = Role.Tab,
                            label = stringResource(p.label),
                        )
                            .padding(vertical = 14.dp),
                )
            }
        }
    }
}

/**
 * Editorial flat top bar: cover-harmonized hairline, live playback square, and a kinetic tab
 * indicator that stretches and glides on tab switch before collapsing cleanly so the bar stays
 * flat at rest.
 */
@Composable
internal fun EditorialTopBar(
    place: Place,
    backLabel: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlace: (Place) -> Unit,
    modifier: Modifier = Modifier,
) {
    val coverPalette = LocalCoverPalette.current
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val density = LocalDensity.current
    val slideOffsetPx = remember(density) { with(density) { 14.dp.toPx().roundToInt() } }

    val tabBounds = remember { mutableStateMapOf<Place, Pair<Float, Float>>() }
    val previousPlace = remember { mutableStateOf(place) }
    val barLeft = remember { Animatable(0f) }
    val barRight = remember { Animatable(0f) }
    val barAlpha = remember { Animatable(0f) }
    val barScale = remember { Animatable(0f) }

    LaunchedEffect(place) {
        if (place == previousPlace.value) return@LaunchedEffect
        val from = tabBounds[previousPlace.value]
        val to = tabBounds[place]
        previousPlace.value = place
        if (to == null) return@LaunchedEffect

        if (barAlpha.value < 0.05f) {
            val start = from ?: to
            barLeft.snapTo(start.first)
            barRight.snapTo(start.second)
            barScale.snapTo(0.45f)
            barAlpha.snapTo(0f)
        }

        val movingRight = to.first >= barLeft.value
        val leadingSpec = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
        val trailingSpec = spring<Float>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)

        coroutineScope {
            launch { barAlpha.animateTo(1f, tween(80)) }
            launch { barScale.animateTo(1f, tween(110, easing = FastOutSlowInEasing)) }
            if (movingRight) {
                launch { barRight.animateTo(to.second, leadingSpec) }
                launch {
                    delay(45L)
                    barLeft.animateTo(to.first, trailingSpec)
                }
            } else {
                launch { barLeft.animateTo(to.first, leadingSpec) }
                launch {
                    delay(45L)
                    barRight.animateTo(to.second, trailingSpec)
                }
            }
        }

        delay(230L)
        coroutineScope {
            launch { barScale.animateTo(0f, tween(340, easing = FastOutSlowInEasing)) }
            launch { barAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Ground)
                .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = Margin),
        ) {
            AnimatedContent(
                targetState = backLabel,
                transitionSpec = {
                    val forward = targetState != null
                    val inOffset = if (forward) slideOffsetPx else -slideOffsetPx
                    val outOffset = if (forward) -slideOffsetPx else slideOffsetPx
                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { inOffset } +
                        fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { outOffset } +
                            fadeOut(tween(140)))
                },
                label = "editorialBarLead",
                modifier = Modifier.weight(1f),
            ) { label ->
                if (label == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Wordmark(
                            modifier =
                                Modifier.pressable(
                                    onClick = { onPlace(Place.LISTEN) },
                                    label = "dmt",
                                ),
                        )
                        if (coverPalette.active) {
                            PlaybackPulseSquare(
                                color = coverPalette.highlight,
                                isPlaying = isPlaying,
                            )
                        }
                    }
                } else {
                    BackLinkLabel(
                        label = label,
                        onBack = onBack,
                        iconTint = coverPalette.highlight,
                    )
                }
            }

            Box {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Place.entries.forEach { p ->
                        val selected = p == place
                        val color by
                            animateColorAsState(
                                targetValue = if (selected) Ink else Muted,
                                animationSpec = tween(200),
                                label = "editorialNavWord",
                            )
                        Text(
                            text = stringResource(p.label),
                            style = MaterialTheme.typography.labelLarge,
                            color = color,
                            modifier =
                                Modifier
                                    .onGloballyPositioned { coords ->
                                        val x = coords.positionInParent().x
                                        tabBounds[p] = x to (x + coords.size.width)
                                    }
                                    .pressable(
                                        onClick = {
                                            DmtHaptics.tick(view, haptics)
                                            onPlace(p)
                                        },
                                        role = Role.Tab,
                                        label = stringResource(p.label),
                                    )
                                    .padding(vertical = 14.dp),
                        )
                    }
                }
                Canvas(modifier = Modifier.matchParentSize()) {
                    val alpha = barAlpha.value
                    val scale = barScale.value
                    if (alpha > 0.01f && scale > 0.01f) {
                        val left = barLeft.value
                        val right = barRight.value
                        val center = (left + right) / 2f
                        val halfWidth = ((right - left) / 2f) * scale
                        if (halfWidth > 0.5f) {
                            val strokeHeight = 2.dp.toPx()
                            val bottomMargin = 6.dp.toPx()
                            drawRect(
                                color = coverPalette.highlight.copy(alpha = alpha),
                                topLeft = Offset(center - halfWidth, size.height - bottomMargin - strokeHeight),
                                size = Size(halfWidth * 2f, strokeHeight),
                            )
                        }
                    }
                }
            }
        }
        Spacer(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(coverPalette.hairline.copy(alpha = 0.65f)),
        )
    }
}

@Composable
private fun PlaybackPulseSquare(
    color: Color,
    isPlaying: Boolean,
) {
    val alpha =
        if (isPlaying) {
            val transition = rememberInfiniteTransition(label = "topBarPulse")
            transition.animateFloat(
                initialValue = 0.55f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(900, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "topBarPulseAlpha",
            ).value
        } else {
            0.75f
        }
    Spacer(
        modifier =
            Modifier
                .size(5.dp)
                .background(color.copy(alpha = alpha)),
    )
}

/** The back link above a page in a wide window, where there is no top bar. */
@Composable
internal fun BackRow(label: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier.fillMaxWidth().height(BackRowHeight).padding(horizontal = Margin),
    ) {
        BackLinkLabel(label = label, onBack = onBack)
    }
}

@Composable
private fun BackLinkLabel(
    label: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = Ink,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .offset(x = (-6).dp)
                .pressable(onClick = onBack, label = stringResource(R.string.nav_back))
                .padding(vertical = 12.dp),
    ) {
        DmtIcon(icon = DmtIcons.ChevronLeft, tint = iconTint, size = 24.dp)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The navigation rail for wide windows: the wordmark, then the destinations. */
@Composable
internal fun SideRail(place: Place, onPlace: (Place) -> Unit, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            modifier
                .width(184.dp)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 12.dp, top = 8.dp),
    ) {
        Wordmark(
            modifier =
                Modifier.padding(start = 12.dp, bottom = 16.dp)
                    .pressable(
                        onClick = { onPlace(Place.LISTEN) },
                        label = stringResource(R.string.app_name),
                    ),
        )
        Place.entries.forEach { p ->
            val on = p == place
            val fill by
                animateColorAsState(
                    if (on) Surface else Color.Transparent,
                    label = "railFill",
                )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.fillMaxWidth()
                        .pressable(
                            onClick = { onPlace(p) },
                            role = Role.Tab,
                            label = stringResource(p.label),
                        )
                        .background { fill }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                DmtIcon(icon = p.icon, tint = if (on) Ink else Muted, size = 22.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = stringResource(p.label),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (on) Ink else Muted,
                )
            }
        }
    }
}

/** The lowercase wordmark, scaled by [size]. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, color: Color = Ink, size: Float = 1f) {
    Text(
        text = stringResource(R.string.app_name),
        style =
            MaterialTheme.typography.headlineMedium.copy(
                fontSize = MaterialTheme.typography.headlineMedium.fontSize * size,
                letterSpacing = (-0.06).em,
            ),
        color = color,
        modifier = modifier,
    )
}
