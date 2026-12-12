package dev.jyotiraditya.dmt.presentation.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.Album
import dev.jyotiraditya.dmt.domain.model.albumPlayCount
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.presentation.nowplaying.vinylPressingColor
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.Block
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.Tag
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.animateFieldAsState
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.components.rememberFieldColor
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.FADE_MS
import dev.jyotiraditya.dmt.ui.motion.SurfaceSpring
import dev.jyotiraditya.dmt.ui.theme.Dark
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.dmt.util.asHoursMinutes
import kotlin.math.abs

private val SLEEVE_SIZE = 216.dp
private const val CRATE_DRAG_DAMPING = 0.55f

/** Interactive sheet for flipping through a random stack of record sleeves and playing one whole. */
@Composable
internal fun CrateDiggingSheet(
    initialAlbums: List<Album>,
    playCounts: Map<Long, Int>,
    onReshuffle: (excludeIds: Set<String>) -> List<Album>,
    onPlayAlbum: (Album) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (initialAlbums.isEmpty()) return

    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val density = LocalDensity.current
    var stack by remember(initialAlbums) { mutableStateOf(initialAlbums) }
    var index by remember(initialAlbums) { mutableIntStateOf(0) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    val animatedDragX by
        animateFloatAsState(
            targetValue = dragPx,
            animationSpec = SurfaceSpring,
            label = "crateDragX",
        )

    val current = stack[index.coerceIn(0, stack.lastIndex)]
    val plays = remember(current.id, playCounts) { albumPlayCount(current, playCounts) }
    val totalMs = remember(current.id) { current.tracks.sumOf { it.durationMs } }
    val coverColor = rememberFieldColor(current.tracks.firstOrNull())
    val vinylTint by animateFieldAsState(coverColor)
    val swipeThresholdPx = with(density) { 72.dp.toPx() }
    val maxDragPx = with(density) { 140.dp.toPx() }

    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.crate_title))
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Margin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Layered sleeve deck supporting horizontal swipe flips.
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier.size(width = SLEEVE_SIZE + 28.dp, height = SLEEVE_SIZE + 34.dp),
            ) {
                // Up to 2 stacked back sleeves peeking slightly upward.
                for (depth in minOf(2, stack.size - 1) downTo 1) {
                    val backAlbum = stack[(index + depth) % stack.size]
                    val scale = 1f - depth * 0.065f
                    val offsetY = (-depth * 11).dp
                    Box(
                        modifier =
                            Modifier.size(SLEEVE_SIZE)
                                .offset(y = offsetY)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = 1f - depth * 0.25f
                                }
                                .shadow(elevation = 6.dp, clip = false)
                                .border(1.dp, NightInk.copy(alpha = 0.14f)),
                    ) {
                        Artwork(track = backAlbum.tracks.firstOrNull(), modifier = Modifier.fillMaxSize())
                        Box(
                            modifier =
                                Modifier.fillMaxSize()
                                    .background(Dark.copy(alpha = depth * 0.22f)),
                        )
                    }
                }

                // Collector-tinted vinyl edge peeking cleanly above the front sleeve.
                VinylEdgePeek(
                    tint = vinylTint,
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                            .graphicsLayer {
                                translationX = animatedDragX * 0.85f
                                rotationZ = animatedDragX * 0.025f
                            },
                )

                // Front interactive sleeve.
                Box(
                    modifier =
                        Modifier.size(SLEEVE_SIZE)
                            .graphicsLayer {
                                translationX = animatedDragX
                                rotationZ = animatedDragX * 0.032f
                            }
                            .pointerInput(stack, index, haptics) {
                                var rawDrag = 0f
                                var armed = false
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        rawDrag = 0f
                                        armed = false
                                    },
                                    onHorizontalDrag = { _, delta ->
                                        rawDrag += delta
                                        val nowArmed = abs(rawDrag) >= swipeThresholdPx
                                        if (nowArmed && !armed) {
                                            DmtHaptics.thresholdActivate(view, haptics)
                                        } else if (!nowArmed && armed) {
                                            DmtHaptics.thresholdDeactivate(view, haptics)
                                        }
                                        armed = nowArmed
                                        dragPx = (rawDrag * CRATE_DRAG_DAMPING).coerceIn(-maxDragPx, maxDragPx)
                                    },
                                    onDragEnd = {
                                        if (abs(rawDrag) >= swipeThresholdPx && stack.size > 1) {
                                            DmtHaptics.click(view, haptics)
                                            index =
                                                if (rawDrag < 0f) {
                                                    (index + 1) % stack.size
                                                } else {
                                                    (index - 1 + stack.size) % stack.size
                                                }
                                        }
                                        armed = false
                                        dragPx = 0f
                                    },
                                    onDragCancel = {
                                        armed = false
                                        dragPx = 0f
                                    },
                                )
                            }
                            .shadow(elevation = 16.dp, clip = false)
                            .border(1.dp, NightInk.copy(alpha = 0.20f)),
                ) {
                    Artwork(
                        track = current.tracks.firstOrNull(),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Stack pager controls & index readout.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                IconTap(
                    icon = DmtIcons.ChevronLeft,
                    description = stringResource(R.string.crate_prev),
                    onClick = {
                        DmtHaptics.detent(view, haptics)
                        index = (index - 1 + stack.size) % stack.size
                    },
                    enabled = stack.size > 1,
                    ink = Ink,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
                Text(
                    text = stringResource(R.string.crate_counter, index + 1, stack.size),
                    style = Numerals,
                    color = Muted,
                )
                IconTap(
                    icon = DmtIcons.ChevronRight,
                    description = stringResource(R.string.crate_next),
                    onClick = {
                        DmtHaptics.detent(view, haptics)
                        index = (index + 1) % stack.size
                    },
                    enabled = stack.size > 1,
                    ink = Ink,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            }

            // Current album details.
            AnimatedContent(
                targetState = current,
                transitionSpec = { fadeIn(tween(FADE_MS)) togetherWith fadeOut(tween(FADE_MS / 2)) },
                label = "crateAlbum",
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) { album ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Tag(
                        text =
                            stringResource(
                                if (plays == 0) R.string.crate_badge_unheard else R.string.crate_badge_rediscover,
                            ),
                        color = LocalAccent.current.highlight,
                        field = Surface2,
                    )
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = album.artist.asCredit(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    val trackLabel =
                        pluralStringResource(R.plurals.count_tracks, album.tracks.size, album.tracks.size)
                    Text(
                        text = stringResource(R.string.crate_meta, trackLabel, totalMs.asHoursMinutes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Block(
                label = stringResource(R.string.crate_play_album),
                icon = DmtIcons.Play,
                onClick = {
                    DmtHaptics.click(view, haptics)
                    onPlayAlbum(current)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier.pressable(
                            onClick = {
                                DmtHaptics.detent(view, haptics)
                                val nextBatch = onReshuffle(stack.mapTo(mutableSetOf()) { it.id })
                                if (nextBatch.isNotEmpty()) {
                                    stack = nextBatch
                                    index = 0
                                }
                            },
                            label = stringResource(R.string.crate_reshuffle),
                        )
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                ) {
                    DmtIcon(icon = DmtIcons.Refresh, tint = Ink, size = 18.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.crate_reshuffle),
                        style =
                            MaterialTheme.typography.labelLarge.copy(
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium,
                            ),
                        color = Ink,
                    )
                }
                TextLink(
                    label = stringResource(R.string.crate_open_album),
                    onClick = {
                        DmtHaptics.click(view, haptics)
                        onOpenAlbum(current.id)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun VinylEdgePeek(tint: Color, modifier: Modifier = Modifier) {
    val accent = LocalAccent.current.highlight
    val pressing = vinylPressingColor(tint)
    val rimLight = lerp(Color.White, tint, 0.24f)
    val sheenTint = lerp(Color.White, tint, 0.32f)
    Canvas(modifier = modifier.size(width = SLEEVE_SIZE - 16.dp, height = 34.dp).clipToBounds()) {
        val radius = size.width * 0.45f
        val center = Offset(size.width / 2f, radius + 6.dp.toPx())

        // Subtle backlight glow separating the vinyl silhouette from dark surfaces.
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            tint.copy(alpha = 0.30f),
                            tint.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                    center = center,
                    radius = radius * 1.12f,
                ),
            radius = radius * 1.12f,
            center = center,
        )

        drawCircle(color = pressing, radius = radius, center = center)

        for (factor in listOf(0.93f, 0.86f, 0.79f, 0.72f)) {
            drawCircle(
                color = NightInk.copy(alpha = 0.16f),
                radius = radius * factor,
                center = center,
                style = Stroke(width = 0.9.dp.toPx()),
            )
        }

        // Anisotropic satin groove reflection + beveled specular rim along top arc.
        drawCircle(
            brush =
                Brush.sweepGradient(
                    0.50f to Color.Transparent,
                    0.64f to sheenTint.copy(alpha = 0.26f),
                    0.76f to sheenTint.copy(alpha = 0.10f),
                    0.88f to sheenTint.copy(alpha = 0.24f),
                    1.00f to Color.Transparent,
                    center = center,
                ),
            radius = radius * 0.76f,
            center = center,
            style = Stroke(width = radius * 0.44f),
        )
        val rimStroke = 1.4.dp.toPx()
        drawCircle(
            brush =
                Brush.sweepGradient(
                    0.50f to tint.copy(alpha = 0.28f),
                    0.66f to rimLight.copy(alpha = 0.50f),
                    0.76f to rimLight.copy(alpha = 0.36f),
                    0.88f to rimLight.copy(alpha = 0.46f),
                    1.00f to tint.copy(alpha = 0.28f),
                    center = center,
                ),
            radius = (radius - rimStroke / 2f).coerceAtLeast(1f),
            center = center,
            style = Stroke(width = rimStroke),
        )
        drawCircle(color = lerp(tint, accent, 0.45f), radius = radius * 0.34f, center = center)
    }
}
