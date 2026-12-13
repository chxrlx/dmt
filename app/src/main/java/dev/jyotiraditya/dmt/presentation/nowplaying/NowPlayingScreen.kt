package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.ArmedSkip
import dev.jyotiraditya.dmt.domain.model.CoverLongPressAction
import dev.jyotiraditya.dmt.domain.model.GuardedSkip
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.SKIP_GUARD_WINDOW_MS
import dev.jyotiraditya.dmt.domain.model.SkipGuardDecision
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.domain.model.evaluateSkipGuard
import dev.jyotiraditya.dmt.presentation.nowplaying.details.DetailsPage
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LyricsPage
import dev.jyotiraditya.dmt.ui.adaptive.SystemBarsOver
import dev.jyotiraditya.dmt.ui.adaptive.windowShape
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.WordTabs
import dev.jyotiraditya.dmt.ui.components.animateFieldAsState
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.PAGE_MS
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.inkOn
import dev.jyotiraditya.dmt.ui.theme.resting
import dev.jyotiraditya.dmt.util.AtmospherePalette
import dev.jyotiraditya.dmt.util.DmtHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class PlayerPage(@param:StringRes val title: Int) {
    PLAYING(R.string.player_tab_playing),
    LYRICS(R.string.player_lyrics),
    QUEUE(R.string.queue_title),
    DETAILS(R.string.player_tab_details),
    ;

    /** The page's background; the playing page takes the colour of the cover. */
    fun ground(cover: Color): Color = when (this) {
        PLAYING -> cover
        LYRICS -> Night
        QUEUE -> Ground
        DETAILS -> Surface
    }
}

/** The expanded player; in a wide window the cover stays on the left beside the pages. */
@Composable
internal fun NowPlayingScreen(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    actions: NowPlayingActions,
    pager: PagerState,
    ownsSystemBars: Boolean,
    coverHidden: Boolean,
    turntable: TurntableState,
    sheetProgress: () -> Float = { 1f },
    onCoverPlaced: (LayoutCoordinates) -> Unit,
    onCollapse: () -> Unit,
    onOpenArtist: () -> Unit,
    stageModeActive: Boolean = false,
    onOpenStageMode: () -> Unit = {},
) {
    // The background follows the swipe; the ink follows the target page.
    val style = state.settings.playerStyle
    val atmospherePalette = rememberAtmospherePalette(state.cover, fallback = field)
    val chameleon =
        rememberEffectiveAmbientScene(
            configured = state.settings.ambientScene,
            palette = atmospherePalette,
            waveform = state.waveform,
        )
    val scene = chameleon.scene
    val sceneCrossfade = rememberAmbientSceneCrossfade(scene)
    val sceneIntensity by animateFloatAsState(
        targetValue = chameleon.intensity,
        animationSpec = tween(600),
        label = "classicSceneIntensity",
    )
    val sceneTintStrength by animateFloatAsState(
        targetValue = if (state.settings.ambientSceneTint) 1f else 0f,
        animationSpec = tween(450),
        label = "classicSceneTint",
    )
    val activeField = effectivePlayerField(field, style, scene, tintWithCover = state.settings.ambientSceneTint)
    val animatedCoverField by animateFieldAsState(field)
    val targetGround = PlayerPage.entries[pager.targetPage].ground(activeField)
    val ink by animateColorAsState(targetGround.inkOn(), tween(PAGE_MS), label = "playerInk")
    val restingInk by
        animateColorAsState(
            targetValue = targetGround.inkOn().resting(targetGround),
            animationSpec = tween(PAGE_MS),
            label = "playerRestingInk",
        )
    if (ownsSystemBars) SystemBarsOver(targetGround)

    val wide = windowShape().wide
    val steps = rememberSeekSteps()
    val paint by animateFieldAsState(activeField)
    val playing = rememberIsPlaying(player)
    val view = LocalView.current
    val colliders = remember { SceneColliders() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val sceneActive by remember(scene, sceneCrossfade.previous, stageModeActive) {
        derivedStateOf {
            !stageModeActive &&
                (scene != AmbientScene.NONE || sceneCrossfade.previous != null) &&
                sheetProgress() > 0.02f &&
                pager.currentPage == PlayerPage.PLAYING.ordinal
        }
    }
    LaunchedEffect(scene) { if (scene == AmbientScene.NONE) colliders.reset() }
    val auroraEnergy =
        rememberSceneEnergyProvider(
            player = player,
            waveform = state.waveform,
            durationMs = state.durationMs,
            active =
                sceneActive &&
                    playing &&
                    (scene == AmbientScene.AURORA || sceneCrossfade.previous == AmbientScene.AURORA),
        )
    val resolvedVisualizer =
        resolveVisualizerStyle(state.settings.visualizerStyle, state.settings.playerLayout)
    val visualizerActive by remember(resolvedVisualizer, pager, stageModeActive) {
        derivedStateOf {
            !stageModeActive &&
                resolvedVisualizer != VisualizerStyle.OFF &&
                sheetProgress() > 0.05f &&
                (wide || pager.currentPage == PlayerPage.PLAYING.ordinal)
        }
    }
    val visualizerEngine =
        rememberAudioVisualizerEngine(
            style = resolvedVisualizer,
            player = player,
            waveform = state.waveform,
            durationMs = state.durationMs,
            playing = playing,
            active = visualizerActive,
        )
    val sceneController =
        rememberAmbientSceneController(
            scene = scene,
            playing = playing,
            active = sceneActive,
            colliders = colliders,
            viewportSize = { viewportSize },
            onBoltStrike = { DmtHaptics.tick(view, state.settings.hapticsEnabled) },
            secondaryScene = sceneCrossfade.previous,
            energy = auroraEnergy,
        )
    val sceneVisibility = {
        val pos = pager.currentPage + pager.currentPageOffsetFraction
        (1f - pos.coerceIn(0f, 1f)) * transitionSegment(sheetProgress(), 0.25f, 0.90f) * sceneIntensity
    }
    val recordCoverPlaced: (LayoutCoordinates) -> Unit = { coords ->
        onCoverPlaced(coords)
        colliders.recordCover(coords)
    }
    val scope = rememberCoroutineScope()
    var armedSkip by remember { mutableStateOf<ArmedSkip?>(null) }
    LaunchedEffect(armedSkip) {
        if (armedSkip != null) {
            delay(SKIP_GUARD_WINDOW_MS)
            armedSkip = null
        }
    }
    LaunchedEffect(state.nowPlayingId, state.settings.albumMode) { armedSkip = null }
    val executeSkip: (GuardedSkip) -> Unit = { requested ->
        when (requested) {
            GuardedSkip.NEXT ->
                if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) {
                    player.seekToNext()
                    DmtHaptics.click(view, state.settings.hapticsEnabled)
                }

            GuardedSkip.PREVIOUS ->
                if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) {
                    player.seekToPrevious()
                    DmtHaptics.click(view, state.settings.hapticsEnabled)
                }
        }
    }
    val requestSkip: (GuardedSkip) -> Unit = { requested ->
        val canSkip =
            when (requested) {
                GuardedSkip.NEXT -> player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)
                GuardedSkip.PREVIOUS -> player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)
            }
        if (canSkip) {
            when (
                val decision =
                    evaluateSkipGuard(
                        albumMode = state.settings.albumMode,
                        armed = armedSkip,
                        requested = requested,
                        nowMs = System.currentTimeMillis(),
                    )
            ) {
                SkipGuardDecision.Allow -> {
                    armedSkip = null
                    executeSkip(requested)
                }

                is SkipGuardDecision.Arm -> {
                    armedSkip = decision.armed
                    DmtHaptics.tick(view, state.settings.hapticsEnabled)
                }
            }
        }
    }
    val confirmArmedSkip: () -> Unit = {
        armedSkip?.action?.let(executeSkip)
        armedSkip = null
    }
    val onCoverLongPress: () -> Unit = {
        val target =
            when (state.settings.coverLongPress) {
                CoverLongPressAction.LYRICS -> PlayerPage.LYRICS
                CoverLongPressAction.DETAILS -> PlayerPage.DETAILS
                CoverLongPressAction.QUEUE -> PlayerPage.QUEUE
                CoverLongPressAction.OFF -> null
            }
        if (target != null) {
            scope.launch { pager.animateScrollToPage(target.ordinal) }
        }
    }
    val headerChoreography =
        Modifier.graphicsLayer {
            val r = transitionSegment(sheetProgress(), 0.42f, 0.88f)
            alpha = r
            translationY = -16.dp.toPx() * (1f - r)
        }
    Box(
        modifier =
            Modifier.fillMaxSize()
                .onGloballyPositioned {
                    colliders.root = it
                    viewportSize = it.size
                }
                .drawBehind {
                    drawRect(
                        lerp(
                            Surface,
                            pager.groundAt(paint),
                            transitionSegment(sheetProgress(), 0.02f, 0.72f),
                        ),
                    )
                }
                .ambientSceneBackLayer(
                    scene = scene,
                    controller = sceneController,
                    palette = atmospherePalette,
                    visibility = sceneVisibility,
                    crossfade = sceneCrossfade,
                    tintStrength = { sceneTintStrength },
                    coverField = animatedCoverField,
                )
                .atmosphereBackdrop(
                    palette = atmospherePalette,
                    enabled = style == PlayerStyle.ATMOSPHERE && scene == AmbientScene.NONE,
                    playing = playing,
                    visibility = sceneVisibility,
                ),
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (wide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.weight(0.46f).fillMaxHeight()) {
                        Box(modifier = headerChoreography) { CollapseButton(ink, onClick = onCollapse) }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier.weight(1f)
                                    .fillMaxWidth()
                                    .padding(start = Margin, end = 8.dp, bottom = Margin),
                        ) {
                            PlayerCover(
                                state = state,
                                player = player,
                                steps = steps,
                                hidden = coverHidden,
                                turntable = turntable,
                                sheetProgress = sheetProgress,
                                onPlaced = recordCoverPlaced,
                                atmospherePalette = atmospherePalette,
                                onLongPress = onCoverLongPress,
                                onRequestSkip = requestSkip,
                                visualizerEngine = visualizerEngine,
                                visualizerStyle = resolvedVisualizer,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(0.54f).fillMaxHeight()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = headerChoreography.padding(top = 4.dp),
                        ) {
                            PageTabs(
                                pager,
                                ink,
                                restingInk,
                                modifier = Modifier.weight(1f),
                            )
                            StageModeButton(
                                ink = ink,
                                haptics = state.settings.hapticsEnabled,
                                onClick = onOpenStageMode,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                        }
                        Pages(
                            state,
                            player,
                            steps,
                            activeField,
                            atmospherePalette,
                            turntable,
                            sheetProgress,
                            actions,
                            pager,
                            wide = true,
                            coverHidden,
                            armedSkip,
                            requestSkip,
                            confirmArmedSkip,
                            recordCoverPlaced,
                            colliders::recordSeekBar,
                            colliders::recordPlayButton,
                            onOpenArtist,
                            onCoverLongPress,
                            visualizerEngine,
                            resolvedVisualizer,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = headerChoreography.padding(top = 4.dp),
                    ) {
                        CollapseButton(ink, onClick = onCollapse)
                        PageTabs(pager, ink, restingInk, modifier = Modifier.weight(1f), inset = 6.dp)
                        StageModeButton(
                            ink = ink,
                            haptics = state.settings.hapticsEnabled,
                            onClick = onOpenStageMode,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                    Pages(
                        state,
                        player,
                        steps,
                        activeField,
                        atmospherePalette,
                        turntable,
                        sheetProgress,
                        actions,
                        pager,
                        wide = false,
                        coverHidden,
                        armedSkip,
                        requestSkip,
                        confirmArmedSkip,
                        recordCoverPlaced,
                        colliders::recordSeekBar,
                        colliders::recordPlayButton,
                        onOpenArtist,
                        onCoverLongPress,
                        visualizerEngine,
                        resolvedVisualizer,
                    )
                }
            }
        }
        Box(
            modifier =
                Modifier.fillMaxSize().ambientSceneFrontLayer(
                    scene = scene,
                    controller = sceneController,
                    palette = atmospherePalette,
                    visibility = sceneVisibility,
                    crossfade = sceneCrossfade,
                    tintStrength = { sceneTintStrength },
                    coverField = animatedCoverField,
                ),
        )
    }
}

@Composable
private fun CollapseButton(ink: Color, onClick: () -> Unit) {
    IconTap(
        icon = DmtIcons.ChevronDown,
        description = stringResource(R.string.player_close),
        onClick = onClick,
        ink = ink,
        modifier = Modifier.padding(start = 6.dp),
    )
}

@Composable
private fun StageModeButton(
    ink: Color,
    haptics: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    IconTap(
        icon = DmtIcons.Stage,
        description = stringResource(R.string.stage_mode_open),
        ink = ink,
        size = 42.dp,
        iconSize = 20.dp,
        onClick = {
            DmtHaptics.tick(view, haptics)
            onClick()
        },
        modifier = modifier,
    )
}

@Composable
private fun PageTabs(
    pager: PagerState,
    ink: Color,
    rest: Color,
    modifier: Modifier = Modifier,
    inset: Dp = Margin,
) {
    val scope = rememberCoroutineScope()
    WordTabs(
        labels = PlayerPage.entries.map { stringResource(it.title) },
        selected = pager.currentPage,
        onSelect = { scope.launch { pager.animateScrollToPage(it) } },
        ink = ink,
        rest = rest,
        inset = inset,
        modifier = modifier,
    )
}

@Composable
private fun ColumnScope.Pages(
    state: NowPlayingUiState,
    player: Player,
    steps: SeekSteps,
    field: Color,
    atmospherePalette: AtmospherePalette,
    turntable: TurntableState,
    sheetProgress: () -> Float,
    actions: NowPlayingActions,
    pager: PagerState,
    wide: Boolean,
    coverHidden: Boolean,
    armedSkip: ArmedSkip?,
    onRequestSkip: (GuardedSkip) -> Unit,
    onConfirmArmedSkip: () -> Unit,
    onCoverPlaced: (LayoutCoordinates) -> Unit,
    onSeekBarPlaced: (LayoutCoordinates) -> Unit,
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit,
    onOpenArtist: () -> Unit,
    onCoverLongPress: () -> Unit,
    visualizerEngine: AudioVisualizerEngine,
    visualizerStyle: VisualizerStyle,
) {
    val scope = rememberCoroutineScope()
    val secondaryPageModifier =
        Modifier.fillMaxSize().graphicsLayer {
            alpha = transitionSegment(sheetProgress(), 0.30f, 0.82f)
        }
    HorizontalPager(
        state = pager,
        beyondViewportPageCount = 1,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        overscrollEffect = null,
    ) { index ->
        when (PlayerPage.entries[index]) {
            PlayerPage.PLAYING ->
                PlayingPage(
                    state = state,
                    player = player,
                    steps = steps,
                    field = field,
                    actions = actions,
                    showCover = !wide,
                    coverHidden = coverHidden,
                    onCoverPlaced = onCoverPlaced,
                    onOpenArtist = onOpenArtist,
                    onOpenQueue = {
                        scope.launch { pager.animateScrollToPage(PlayerPage.QUEUE.ordinal) }
                    },
                    atmospherePalette = atmospherePalette,
                    turntable = turntable,
                    sheetProgress = sheetProgress,
                    onSeekBarPlaced = onSeekBarPlaced,
                    onPlayButtonPlaced = onPlayButtonPlaced,
                    onCoverLongPress = onCoverLongPress,
                    armedSkip = armedSkip,
                    onRequestSkip = onRequestSkip,
                    onConfirmArmedSkip = onConfirmArmedSkip,
                    visualizerEngine = visualizerEngine,
                    visualizerStyle = visualizerStyle,
                )

            PlayerPage.LYRICS ->
                Box(modifier = secondaryPageModifier) { LyricsPage(state, player, actions) }

            PlayerPage.QUEUE ->
                Box(modifier = secondaryPageModifier) { QueuePage(state, player, actions) }

            PlayerPage.DETAILS ->
                Box(modifier = secondaryPageModifier) { DetailsPage(state, player, actions) }
        }
    }
}

/** The background at the pager's scroll position, blended between neighbouring pages. */
private fun PagerState.groundAt(cover: Color): Color {
    val position = currentPage + currentPageOffsetFraction
    val from = PlayerPage.entries[position.toInt().coerceIn(0, PlayerPage.entries.lastIndex)]
    val to = PlayerPage.entries[(from.ordinal + 1).coerceAtMost(PlayerPage.entries.lastIndex)]
    return lerp(from.ground(cover), to.ground(cover), (position - from.ordinal).coerceIn(0f, 1f))
}
