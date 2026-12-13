package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import dev.jyotiraditya.dmt.domain.model.PlayerLayout
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LocalResolvedAmbientScene
import dev.jyotiraditya.dmt.ui.adaptive.windowShape
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.animateFieldAsState
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.theme.Surface
import kotlin.math.roundToInt

/**
 * The bottom sheet's content: the mini player while [sheet] rests at its [peek] and the full player
 * once it is expanded, with the cover carried across between them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSurface(
    state: NowPlayingUiState,
    player: Player,
    actions: NowPlayingActions,
    sheet: SheetState,
    peek: Dp,
    field: Color,
    onExpand: (Boolean) -> Unit,
    onOpenArtist: () -> Unit,
    stageMode: Boolean = false,
    onStageModeChange: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val layout = state.settings.playerLayout
    val pager = rememberPagerState(pageCount = { PlayerPage.entries.size })
    var stage by remember { mutableStateOf(PlayerStage.COVER) }
    var liveLevel by remember { mutableStateOf(LiveLyricsLevel.PREVIEW) }
    val wide = windowShape().wide
    val peekPx = with(density) { peek.toPx() }
    var height by remember { mutableIntStateOf(0) }
    // How far the sheet has risen from its peek, from 0 to 1, once it has been laid out.
    val progress = {
        val travel = height - peekPx
        if (travel <= 0f) 0f else (1f - sheet.requireOffset() / travel).coerceIn(0f, 1f)
    }

    // Returns to the playing page / cover stage once collapsed.
    LaunchedEffect(pager) {
        snapshotFlow { progress() == 0f }
            .collect { collapsed ->
                if (collapsed) {
                    pager.scrollToPage(PlayerPage.PLAYING.ordinal)
                    stage = PlayerStage.COVER
                    liveLevel = LiveLyricsLevel.PREVIEW
                }
            }
    }
    // Shows online lyrics as soon as they arrive.
    LaunchedEffect(state.lyrics.lyrics, state.lyrics.fetching, layout) {
        val expanded = sheet.currentValue == SheetValue.Expanded
        val lyrics = state.lyrics
        if (lyrics.lyrics != null && lyrics.showingFrom?.online == true && expanded) {
            when (layout) {
                PlayerLayout.TABS -> pager.animateScrollToPage(PlayerPage.LYRICS.ordinal)
                PlayerLayout.MORPHING, PlayerLayout.MODULAR -> stage = PlayerStage.LYRICS
                PlayerLayout.LIVE_LYRICS ->
                    if (liveLevel == LiveLyricsLevel.PREVIEW) liveLevel = LiveLyricsLevel.DUO
            }
        }
    }

    val atmospherePalette = rememberAtmospherePalette(state.cover, fallback = field)
    val effectiveScene =
        rememberEffectiveAmbientScene(
            configured = state.settings.ambientScene,
            palette = atmospherePalette,
            waveform = state.waveform,
        )
    val paint by
        animateFieldAsState(
            effectivePlayerField(
                coverField = field,
                style = state.settings.playerStyle,
                scene = effectiveScene.scene,
                tintWithCover = state.settings.ambientSceneTint,
            ),
        )
    var content by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var coverInContent by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(state.settings.playerStyle, layout) { coverInContent = null }
    val showFull by remember { derivedStateOf { progress() > 0.001f } }
    val showMini by remember { derivedStateOf { progress() < 0.38f } }
    val ownsSystemBars by remember { derivedStateOf { progress() > 0.5f } }
    val moving by remember { derivedStateOf { progress() > 0.001f && progress() < 0.999f } }
    val coverShown =
        wide ||
            (layout == PlayerLayout.TABS && pager.currentPage == PlayerPage.PLAYING.ordinal) ||
            ((layout == PlayerLayout.MORPHING || layout == PlayerLayout.MODULAR) && stage == PlayerStage.COVER) ||
            (layout == PlayerLayout.LIVE_LYRICS && liveLevel == LiveLyricsLevel.PREVIEW)
    val flightTarget = coverInContent?.takeIf { moving && coverShown }
    val isVinyl = state.settings.playerStyle == PlayerStyle.VINYL
    val playing = rememberIsPlaying(player)
    val turntable =
        rememberTurntableState(
            playing = playing,
            active = isVinyl && (showFull || showMini || stageMode),
        )
    val vinylTint by animateFieldAsState(field)

    CompositionLocalProvider(LocalResolvedAmbientScene provides effectiveScene.scene) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .onSizeChanged { height = it.height }
                    .onPlaced { content = it }
                    .drawBehind {
                        drawRect(lerp(Surface, paint, transitionSegment(progress(), 0.02f, 0.72f)))
                    },
        ) {
            if (showFull) {
                when (layout) {
                    PlayerLayout.TABS ->
                        NowPlayingScreen(
                            state = state,
                            player = player,
                            field = field,
                            actions = actions,
                            pager = pager,
                            ownsSystemBars = ownsSystemBars && !stageMode,
                            coverHidden = flightTarget != null,
                            turntable = turntable,
                            sheetProgress = progress,
                            onCoverPlaced = { cover ->
                                content
                                    ?.takeIf { it.isAttached }
                                    ?.let {
                                        coverInContent = it.localBoundingBoxOf(cover, clipBounds = false)
                                    }
                            },
                            onCollapse = { onExpand(false) },
                            onOpenArtist = onOpenArtist,
                            stageModeActive = stageMode,
                            onOpenStageMode = { onStageModeChange(true) },
                        )

                    PlayerLayout.MORPHING ->
                        MorphingPlayerScreen(
                            state = state,
                            player = player,
                            field = field,
                            actions = actions,
                            stage = stage,
                            onStageChange = { stage = it },
                            ownsSystemBars = ownsSystemBars && !stageMode,
                            coverHidden = flightTarget != null,
                            turntable = turntable,
                            sheetProgress = progress,
                            onCoverPlaced = { cover ->
                                content
                                    ?.takeIf { it.isAttached }
                                    ?.let {
                                        coverInContent = it.localBoundingBoxOf(cover, clipBounds = false)
                                    }
                            },
                            onCollapse = { onExpand(false) },
                            onOpenArtist = onOpenArtist,
                            stageModeActive = stageMode,
                            onOpenStageMode = { onStageModeChange(true) },
                        )

                    PlayerLayout.LIVE_LYRICS ->
                        LiveLyricsPlayerScreen(
                            state = state,
                            player = player,
                            field = field,
                            actions = actions,
                            level = liveLevel,
                            onLevelChange = { liveLevel = it },
                            ownsSystemBars = ownsSystemBars && !stageMode,
                            coverHidden = flightTarget != null,
                            turntable = turntable,
                            sheetProgress = progress,
                            onCoverPlaced = { cover ->
                                content
                                    ?.takeIf { it.isAttached }
                                    ?.let {
                                        coverInContent = it.localBoundingBoxOf(cover, clipBounds = false)
                                    }
                            },
                            onCollapse = { onExpand(false) },
                            onOpenArtist = onOpenArtist,
                            stageModeActive = stageMode,
                            onOpenStageMode = { onStageModeChange(true) },
                        )

                    PlayerLayout.MODULAR ->
                        ModularPlayerScreen(
                            state = state,
                            player = player,
                            field = field,
                            actions = actions,
                            stage = stage,
                            onStageChange = { stage = it },
                            ownsSystemBars = ownsSystemBars && !stageMode,
                            coverHidden = flightTarget != null,
                            turntable = turntable,
                            sheetProgress = progress,
                            onCoverPlaced = { cover ->
                                content
                                    ?.takeIf { it.isAttached }
                                    ?.let {
                                        coverInContent = it.localBoundingBoxOf(cover, clipBounds = false)
                                    }
                            },
                            onCollapse = { onExpand(false) },
                            onOpenArtist = onOpenArtist,
                            stageModeActive = stageMode,
                            onOpenStageMode = { onStageModeChange(true) },
                        )
                }
            }
            if (showMini) {
                MiniPlayer(
                    state = state,
                    player = player,
                    field = field,
                    coverHidden = flightTarget != null,
                    collapseProgress = progress,
                    turntable = turntable,
                    vinylTint = vinylTint,
                    modifier =
                        Modifier.pressable(
                            onClick = { onExpand(true) },
                            sink = 0.995f,
                            label = state.title,
                        ),
                )
            }
            if (flightTarget != null) {
                val from = MiniPlayerCover.bounds(density)
                if (isVinyl) {
                    // Vinyl disc sliding behind the flying cover between minimized and expanded states.
                    VinylDisc(
                        cover = state.cover,
                        angle = turntable.angle,
                        tint = vinylTint,
                        modifier =
                            Modifier.layout { measurable, _ ->
                                val p = progress()
                                val box = lerp(from, flightTarget, p)
                                val sleeveSide = box.width.coerceAtLeast(1f)
                                val pull = miniToFullVinylPull(p, turntable.playPull)
                                val discSide =
                                    (sleeveSide * (VINYL_DISC_RATIO / VINYL_SLEEVE_RATIO))
                                        .roundToInt()
                                        .coerceAtLeast(1)
                                val offsetX =
                                    sleeveSide *
                                        (VINYL_PULL_TRAVEL_RATIO / VINYL_SLEEVE_RATIO) *
                                        pull
                                val discLeft =
                                    (box.left + (sleeveSide - discSide) / 2f + offsetX).roundToInt()
                                val discTop =
                                    (box.top + (sleeveSide - discSide) / 2f).roundToInt()
                                val placeable =
                                    measurable.measure(Constraints.fixed(discSide, discSide))
                                layout(discSide, discSide) {
                                    placeable.place(discLeft, discTop)
                                }
                            },
                    )
                }
                // The cover in flight between the mini player and the full player.
                Artwork(
                    cover = state.cover,
                    modifier =
                        Modifier.layout { measurable, _ ->
                            val box = lerp(from, flightTarget, progress())
                            val side = box.width.roundToInt().coerceAtLeast(1)
                            val placeable = measurable.measure(Constraints.fixed(side, side))
                            layout(side, side) {
                                placeable.place(box.left.roundToInt(), box.top.roundToInt())
                            }
                        }.let { base ->
                            if (isVinyl) {
                                base.graphicsLayer {
                                    shadowElevation =
                                        14.dp.toPx() * transitionSegment(progress(), 0.32f, 0.85f)
                                }
                            } else {
                                base
                            }
                        },
                )
            }
            AnimatedVisibility(
                visible = stageMode && showFull,
                enter = fadeIn(tween(320)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize(),
            ) {
                StageModeScreen(
                    state = state,
                    player = player,
                    field = field,
                    actions = actions,
                    turntable = turntable,
                    vinylTint = vinylTint,
                    onExit = { onStageModeChange(false) },
                )
            }
        }
    }
}
