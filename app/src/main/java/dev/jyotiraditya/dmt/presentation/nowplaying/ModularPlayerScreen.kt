package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.domain.model.evaluateSkipGuard
import dev.jyotiraditya.dmt.presentation.nowplaying.details.DetailsPage
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.EmbeddedLyricsStage
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.ModularLyricDisplay
import dev.jyotiraditya.dmt.ui.adaptive.SystemBarsOver
import dev.jyotiraditya.dmt.ui.adaptive.windowShape
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.Notice
import dev.jyotiraditya.dmt.ui.components.animateFieldAsState
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.EaseOut
import dev.jyotiraditya.dmt.ui.motion.PAGE_MS
import dev.jyotiraditya.dmt.ui.theme.Ground
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.inkOn
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Returns +1 when moving forward across modular stages, -1 when moving backward. */
internal fun modularSlideDirection(from: PlayerStage, to: PlayerStage): Int =
    if (to.ordinal >= from.ordinal) 1 else -1

/** Scrim opacity drawn over ambient backgrounds so lyrics, queue and details stay readable. */
internal fun modularScrimAlpha(stage: PlayerStage, hasAmbientVisuals: Boolean): Float =
    when (stage) {
        PlayerStage.COVER -> 0f
        PlayerStage.LYRICS -> if (hasAmbientVisuals) 0.56f else 0f
        PlayerStage.QUEUE, PlayerStage.DETAILS -> if (hasAmbientVisuals) 0.88f else 0f
    }

/** Keeps live ambient scenes running behind both the artwork cover and lyrics stages. */
internal fun modularSceneActive(
    scene: AmbientScene,
    sheetProgress: Float,
    stage: PlayerStage,
): Boolean =
    scene != AmbientScene.NONE &&
        sheetProgress > 0.02f &&
        (stage == PlayerStage.COVER || stage == PlayerStage.LYRICS)

/**
 * Proposal 3 ("Consola Modular Plana"): flat Swiss Hi-Fi deck with a minimal header, a horizontally
 * swappable upper stage (Cover / Lyrics / Queue / Details), and an immutable fixed bottom console
 * pairing the full waveform seek bar, full transport, and an ephemeral cover-tinted dock selector.
 */
@Composable
internal fun ModularPlayerScreen(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    actions: NowPlayingActions,
    stage: PlayerStage,
    onStageChange: (PlayerStage) -> Unit,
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
        label = "modSceneIntensity",
    )
    val sceneTintStrength by animateFloatAsState(
        targetValue = if (state.settings.ambientSceneTint) 1f else 0f,
        animationSpec = tween(450),
        label = "modSceneTint",
    )
    val activeField = effectivePlayerField(field, style, scene, tintWithCover = state.settings.ambientSceneTint)
    val animatedCoverField by animateFieldAsState(field)
    val hasAmbientVisuals = scene != AmbientScene.NONE || style == PlayerStyle.ATMOSPHERE
    val targetGround =
        when (stage) {
            PlayerStage.COVER -> activeField
            PlayerStage.LYRICS -> Night
            PlayerStage.QUEUE -> Ground
            PlayerStage.DETAILS -> Surface
        }
    val paint by animateFieldAsState(activeField)
    val animatedGround by animateColorAsState(targetGround, tween(PAGE_MS), label = "modGround")
    val ink by animateColorAsState(targetGround.inkOn(), tween(PAGE_MS), label = "modInk")
    val dim by animateColorAsState(
        targetValue = targetGround.inkOn().secondary(targetGround),
        animationSpec = tween(PAGE_MS),
        label = "modDim",
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = modularScrimAlpha(stage, hasAmbientVisuals),
        animationSpec = tween(PAGE_MS),
        label = "modScrim",
    )
    if (ownsSystemBars) SystemBarsOver(targetGround)

    val wide = windowShape().wide
    val steps = rememberSeekSteps()
    val playing = rememberIsPlaying(player)
    val view = LocalView.current
    val colliders = remember { SceneColliders() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val sceneActive by remember(scene, stage, sceneCrossfade.previous, stageModeActive) {
        derivedStateOf {
            !stageModeActive &&
                (modularSceneActive(scene, sheetProgress(), stage) ||
                    (sceneCrossfade.previous != null && modularSceneActive(checkNotNull(sceneCrossfade.previous), sheetProgress(), stage)))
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
    val visualizerActive by remember(resolvedVisualizer, stage, stageModeActive) {
        derivedStateOf {
            !stageModeActive &&
                resolvedVisualizer != VisualizerStyle.OFF &&
                sheetProgress() > 0.05f &&
                (wide || stage == PlayerStage.COVER)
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
    val backVisibility = {
        val factor = if (stage == PlayerStage.COVER || stage == PlayerStage.LYRICS) 1f else 0f
        factor * transitionSegment(sheetProgress(), 0.25f, 0.90f) * sceneIntensity
    }
    val frontVisibility = {
        val factor =
            when (stage) {
                PlayerStage.COVER -> 1f
                PlayerStage.LYRICS -> 0.35f
                PlayerStage.QUEUE, PlayerStage.DETAILS -> 0f
            }
        factor * transitionSegment(sheetProgress(), 0.25f, 0.90f) * sceneIntensity
    }
    val recordCoverPlaced: (LayoutCoordinates) -> Unit = { coords ->
        onCoverPlaced(coords)
        colliders.recordCover(coords)
    }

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
                CoverLongPressAction.LYRICS -> PlayerStage.LYRICS
                CoverLongPressAction.DETAILS -> PlayerStage.DETAILS
                CoverLongPressAction.QUEUE -> PlayerStage.QUEUE
                CoverLongPressAction.OFF -> null
            }
        if (target != null) {
            onStageChange(target)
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
                    val coverOrStage = if (stage == PlayerStage.COVER) paint else animatedGround
                    drawRect(
                        lerp(
                            Surface,
                            coverOrStage,
                            transitionSegment(sheetProgress(), 0.02f, 0.72f),
                        ),
                    )
                }
                .ambientSceneBackLayer(
                    scene = scene,
                    controller = sceneController,
                    palette = atmospherePalette,
                    visibility = backVisibility,
                    crossfade = sceneCrossfade,
                    tintStrength = { sceneTintStrength },
                    coverField = animatedCoverField,
                )
                .atmosphereBackdrop(
                    palette = atmospherePalette,
                    enabled = style == PlayerStyle.ATMOSPHERE && scene == AmbientScene.NONE,
                    playing = playing,
                    visibility = backVisibility,
                )
                .drawBehind {
                    if (scrimAlpha > 0.001f) {
                        val scrimColor =
                            when (stage) {
                                PlayerStage.COVER, PlayerStage.LYRICS -> Night
                                PlayerStage.QUEUE -> Ground
                                PlayerStage.DETAILS -> Surface
                            }
                        drawRect(scrimColor.copy(alpha = scrimAlpha))
                    }
                },
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (wide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.weight(0.46f).fillMaxHeight()) {
                        Box(modifier = headerChoreography) {
                            IconTap(
                                icon = DmtIcons.ChevronDown,
                                description = stringResource(R.string.player_close),
                                onClick = onCollapse,
                                ink = ink,
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier.weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = Margin),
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
                        Column(modifier = Modifier.padding(horizontal = Margin, vertical = 14.dp)) {
                            TrackTitle(state = state, ink = ink, dim = dim, onOpenArtist = onOpenArtist)
                            if (resolvedVisualizer == VisualizerStyle.VU_BARS || resolvedVisualizer == VisualizerStyle.TAPE_SCOPE) {
                                HiFiVisualizerStrip(
                                    style = resolvedVisualizer,
                                    engine = visualizerEngine,
                                    accent = atmospherePalette.primary,
                                    secondary = atmospherePalette.secondary,
                                    ink = ink,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(0.54f).fillMaxHeight()) {
                        ModularTopBar(
                            state = state,
                            stage = stage,
                            wide = true,
                            ink = ink,
                            dim = dim,
                            field = targetGround,
                            onCollapse = onCollapse,
                            onReturnToCover = { onStageChange(PlayerStage.COVER) },
                            onToggleDetails = {
                                onStageChange(togglePlayerStage(stage, PlayerStage.DETAILS))
                            },
                            onOpenStageMode = onOpenStageMode,
                            modifier = headerChoreography.padding(top = 4.dp),
                        )
                        AnimatedContent(
                            targetState = stage,
                            transitionSpec = {
                                val dir = modularSlideDirection(initialState, targetState)
                                val shift = tween<IntOffset>(PAGE_MS, easing = EaseOut)
                                (fadeIn(tween(200)) + slideInHorizontally(shift) { dir * it / 8 }) togetherWith
                                    (fadeOut(tween(130)) + slideOutHorizontally(shift) { -dir * it / 12 })
                            },
                            label = "modularWideStage",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { activeStage ->
                            when (activeStage) {
                                PlayerStage.COVER, PlayerStage.LYRICS ->
                                    EmbeddedLyricsStage(
                                        state = state,
                                        player = player,
                                        actions = actions,
                                        ink = ink,
                                        field = targetGround,
                                    )

                                PlayerStage.QUEUE ->
                                    QueuePage(state = state, player = player, actions = actions)

                                PlayerStage.DETAILS ->
                                    DetailsPage(state = state, player = player, actions = actions)
                            }
                        }
                        ModularConsoleDeck(
                            state = state,
                            player = player,
                            steps = steps,
                            actions = actions,
                            stage = stage,
                            field = targetGround,
                            ink = ink,
                            dim = dim,
                            armedSkip = armedSkip,
                            sheetProgress = sheetProgress,
                            onStageChange = onStageChange,
                            onConfirmArmedSkip = confirmArmedSkip,
                            onRequestSkip = requestSkip,
                            onSeekBarPlaced = colliders::recordSeekBar,
                            onPlayButtonPlaced = colliders::recordPlayButton,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    ModularTopBar(
                        state = state,
                        stage = stage,
                        wide = false,
                        ink = ink,
                        dim = dim,
                        field = targetGround,
                        onCollapse = onCollapse,
                        onReturnToCover = { onStageChange(PlayerStage.COVER) },
                        onToggleDetails = {
                            onStageChange(togglePlayerStage(stage, PlayerStage.DETAILS))
                        },
                        onOpenStageMode = onOpenStageMode,
                        modifier = headerChoreography.padding(top = 4.dp),
                    )
                    AnimatedContent(
                        targetState = stage,
                        transitionSpec = {
                            val dir = modularSlideDirection(initialState, targetState)
                            val shift = tween<IntOffset>(PAGE_MS, easing = EaseOut)
                            (fadeIn(tween(200)) + slideInHorizontally(shift) { dir * it / 8 }) togetherWith
                                (fadeOut(tween(130)) + slideOutHorizontally(shift) { -dir * it / 12 })
                        },
                        label = "modularStage",
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) { activeStage ->
                        when (activeStage) {
                            PlayerStage.COVER ->
                                Column(
                                    modifier =
                                        Modifier.fillMaxSize()
                                            .padding(horizontal = Margin),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier =
                                            Modifier.weight(1f)
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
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
                                    Box(
                                        modifier =
                                            Modifier.revealStep(sheetProgress, 0.34f, 0.78f, riseDp = 20f)
                                                .padding(bottom = 8.dp),
                                    ) {
                                        TrackTitle(
                                            state = state,
                                            ink = ink,
                                            dim = dim,
                                            onOpenArtist = onOpenArtist,
                                        )
                                    }
                                    if (resolvedVisualizer == VisualizerStyle.VU_BARS || resolvedVisualizer == VisualizerStyle.TAPE_SCOPE) {
                                        Box(
                                            modifier =
                                                Modifier.revealStep(sheetProgress, 0.37f, 0.80f, riseDp = 22f)
                                                    .padding(bottom = 8.dp),
                                        ) {
                                            HiFiVisualizerStrip(
                                                style = resolvedVisualizer,
                                                engine = visualizerEngine,
                                                accent = atmospherePalette.primary,
                                                secondary = atmospherePalette.secondary,
                                                ink = ink,
                                            )
                                        }
                                    }
                                    Box(
                                        modifier =
                                            Modifier.revealStep(sheetProgress, 0.39f, 0.82f, riseDp = 24f)
                                                .padding(bottom = 10.dp),
                                    ) {
                                        ModularLyricDisplay(
                                            state = state,
                                            player = player,
                                            field = targetGround,
                                            ink = ink,
                                            dim = dim,
                                            onExpand = { onStageChange(PlayerStage.LYRICS) },
                                        )
                                    }
                                }

                            PlayerStage.LYRICS ->
                                EmbeddedLyricsStage(
                                    state = state,
                                    player = player,
                                    actions = actions,
                                    ink = ink,
                                    field = targetGround,
                                    modifier = Modifier.fillMaxSize(),
                                )

                            PlayerStage.QUEUE ->
                                QueuePage(state = state, player = player, actions = actions)

                            PlayerStage.DETAILS ->
                                DetailsPage(state = state, player = player, actions = actions)
                        }
                    }
                    ModularConsoleDeck(
                        state = state,
                        player = player,
                        steps = steps,
                        actions = actions,
                        stage = stage,
                        field = targetGround,
                        ink = ink,
                        dim = dim,
                        armedSkip = armedSkip,
                        sheetProgress = sheetProgress,
                        onStageChange = onStageChange,
                        onConfirmArmedSkip = confirmArmedSkip,
                        onRequestSkip = requestSkip,
                        onSeekBarPlaced = colliders::recordSeekBar,
                        onPlayButtonPlaced = colliders::recordPlayButton,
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
                    visibility = frontVisibility,
                    crossfade = sceneCrossfade,
                    tintStrength = { sceneTintStrength },
                    coverField = animatedCoverField,
                ),
        )
    }
}

@Composable
private fun ModularTopBar(
    state: NowPlayingUiState,
    stage: PlayerStage,
    wide: Boolean,
    ink: Color,
    dim: Color,
    field: Color,
    onCollapse: () -> Unit,
    onReturnToCover: () -> Unit,
    onToggleDetails: () -> Unit,
    onOpenStageMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) {
        if (!wide) {
            IconTap(
                icon = DmtIcons.ChevronDown,
                description = stringResource(R.string.player_close),
                onClick = onCollapse,
                ink = ink,
                modifier = Modifier.padding(start = 6.dp),
            )
        } else {
            Spacer(modifier = Modifier.width(Margin))
        }
        AnimatedContent(
            targetState = stage == PlayerStage.COVER || wide,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "modularHeaderCenter",
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        ) { showContextLabel ->
            if (showContextLabel) {
                val contextText =
                    when (stage) {
                        PlayerStage.COVER -> state.album.ifBlank { state.artist }
                        PlayerStage.LYRICS -> stringResource(R.string.player_lyrics)
                        PlayerStage.QUEUE -> stringResource(R.string.queue_title)
                        PlayerStage.DETAILS -> stringResource(R.string.player_tab_details)
                    }
                Text(
                    text = contextText,
                    style = MaterialTheme.typography.labelMedium,
                    color = dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier =
                        Modifier.fillMaxWidth()
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onReturnToCover()
                                },
                                sink = 0.99f,
                                label = stringResource(R.string.player_back_to_cover),
                            )
                            .padding(vertical = 6.dp),
                ) {
                    Artwork(
                        cover = state.cover,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text =
                            listOf(state.title, state.artist.asCredit())
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        IconTap(
            icon = DmtIcons.Stage,
            description = stringResource(R.string.stage_mode_open),
            ink = ink,
            size = 42.dp,
            iconSize = 20.dp,
            onClick = {
                DmtHaptics.tick(view, haptics)
                onOpenStageMode()
            },
        )
        IconTap(
            icon = DmtIcons.Info,
            description = stringResource(R.string.player_tab_details),
            active = stage == PlayerStage.DETAILS,
            ink = ink,
            field = field,
            size = 42.dp,
            iconSize = 20.dp,
            onClick = {
                DmtHaptics.tick(view, haptics)
                onToggleDetails()
            },
            modifier = Modifier.padding(end = 10.dp),
        )
    }
}

/**
 * Fixed, immutable Hi-Fi bottom console shared across every upper stage: its geometry never shifts
 * when moving between cover, lyrics, queue, or details.
 */
@Composable
private fun ModularConsoleDeck(
    state: NowPlayingUiState,
    player: Player,
    steps: SeekSteps,
    actions: NowPlayingActions,
    stage: PlayerStage,
    field: Color,
    ink: Color,
    dim: Color,
    armedSkip: ArmedSkip?,
    sheetProgress: () -> Float,
    onStageChange: (PlayerStage) -> Unit,
    onConfirmArmedSkip: () -> Unit,
    onRequestSkip: (GuardedSkip) -> Unit,
    onSeekBarPlaced: (LayoutCoordinates) -> Unit,
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit,
) {
    val haptics = LocalHapticsEnabled.current
    val upNext = (state.queue.size - state.queuePosition - 1).coerceAtLeast(0)
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(1.dp)
                    .background(ink.copy(alpha = 0.14f)),
        )
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Margin)
                    .padding(top = 10.dp, bottom = 8.dp),
        ) {
            SkipGuardBar(
                armed = armedSkip,
                onConfirm = onConfirmArmedSkip,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Box(modifier = Modifier.revealStep(sheetProgress, 0.44f, 0.86f, riseDp = 28f)) {
                SeekRow(state, player, field, ink, dim, onSeekBarPlaced = onSeekBarPlaced)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier =
                    Modifier.revealStep(
                        sheetProgress,
                        0.52f,
                        0.92f,
                        riseDp = 34f,
                        startScale = 0.92f,
                    ),
            ) {
                ModularRackTransport(
                    player = player,
                    steps = steps,
                    field = field,
                    ink = ink,
                    haptics = haptics,
                    albumMode = state.settings.albumMode,
                    onRequestSkip = onRequestSkip,
                    onShuffleLocked = actions::notifyShuffleLocked,
                    onPlayButtonPlaced = onPlayButtonPlaced,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(modifier = Modifier.revealStep(sheetProgress, 0.60f, 0.98f, riseDp = 40f)) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(1.dp)
                            .background(ink.copy(alpha = 0.10f)),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    ModularViewSelector(
                        stage = stage,
                        upNext = upNext,
                        ink = ink,
                        dim = dim,
                        onSelect = { target ->
                            onStageChange(
                                if (target == PlayerStage.COVER) {
                                    PlayerStage.COVER
                                } else {
                                    togglePlayerStage(stage, target)
                                },
                            )
                        },
                    )
                    Box(
                        modifier =
                            Modifier.padding(horizontal = 8.dp)
                                .width(1.dp)
                                .height(20.dp)
                                .background(ink.copy(alpha = 0.14f)),
                    )
                    Box(
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier.weight(1f),
                    ) {
                        PlayerUtilityChips(
                            state = state,
                            player = player,
                            field = field,
                            ink = ink,
                            actions = actions,
                            spacing = 2.dp,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                    }
                }
                Notice(error = state.error, notice = state.notice)
            }
        }
    }
}

/**
 * Three-key view console (Cover / Lyrics / Queue) featuring an ephemeral cover-tinted elastic glide
 * indicator that stretches on switch and dissolves so the console stays flat at rest.
 */
@Composable
private fun ModularViewSelector(
    stage: PlayerStage,
    upNext: Int,
    ink: Color,
    dim: Color,
    onSelect: (PlayerStage) -> Unit,
) {
    val coverPalette = LocalCoverPalette.current
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current

    val keyBounds = remember { mutableStateMapOf<PlayerStage, Pair<Float, Float>>() }
    val consoleKeys = remember { listOf(PlayerStage.COVER, PlayerStage.LYRICS, PlayerStage.QUEUE) }
    val previousKey = remember { mutableStateOf(stage.takeIf { it in consoleKeys }) }
    val barLeft = remember { Animatable(0f) }
    val barRight = remember { Animatable(0f) }
    val barAlpha = remember { Animatable(0f) }
    val barScale = remember { Animatable(0f) }

    LaunchedEffect(stage) {
        val current = stage.takeIf { it in consoleKeys }
        val prev = previousKey.value
        previousKey.value = current
        if (current == null || current == prev) return@LaunchedEffect
        val from = prev?.let { keyBounds[it] }
        val to = keyBounds[current] ?: return@LaunchedEffect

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

    Box {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModularConsoleKey(
                icon = DmtIcons.Artwork,
                description = stringResource(R.string.player_dock_cover),
                badge = null,
                active = stage == PlayerStage.COVER,
                ink = ink,
                dim = dim,
                onClick = {
                    DmtHaptics.tick(view, haptics)
                    onSelect(PlayerStage.COVER)
                },
                modifier =
                    Modifier.onGloballyPositioned { coords ->
                        val x = coords.positionInParent().x
                        keyBounds[PlayerStage.COVER] = x to (x + coords.size.width)
                    },
            )
            ModularConsoleKey(
                icon = DmtIcons.Lyrics,
                description = stringResource(R.string.player_lyrics),
                badge = null,
                active = stage == PlayerStage.LYRICS,
                ink = ink,
                dim = dim,
                onClick = {
                    DmtHaptics.tick(view, haptics)
                    onSelect(PlayerStage.LYRICS)
                },
                modifier =
                    Modifier.onGloballyPositioned { coords ->
                        val x = coords.positionInParent().x
                        keyBounds[PlayerStage.LYRICS] = x to (x + coords.size.width)
                    },
            )
            ModularConsoleKey(
                icon = DmtIcons.Queue,
                description = stringResource(R.string.player_dock_queue),
                badge = upNext.takeIf { it > 0 }?.toString(),
                active = stage == PlayerStage.QUEUE,
                ink = ink,
                dim = dim,
                onClick = {
                    DmtHaptics.tick(view, haptics)
                    onSelect(PlayerStage.QUEUE)
                },
                modifier =
                    Modifier.onGloballyPositioned { coords ->
                        val x = coords.positionInParent().x
                        keyBounds[PlayerStage.QUEUE] = x to (x + coords.size.width)
                    },
            )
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
                    drawRect(
                        color = coverPalette.highlight.copy(alpha = alpha),
                        topLeft = Offset(center - halfWidth, size.height - strokeHeight),
                        size = Size(halfWidth * 2f, strokeHeight),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModularConsoleKey(
    @DrawableRes icon: Int,
    description: String,
    badge: String?,
    active: Boolean,
    ink: Color,
    dim: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(if (active) ink else dim, label = "modKeyTint")
    val borderColor by animateColorAsState(
        if (active) ink.copy(alpha = 0.24f) else Color.Transparent,
        label = "modKeyBorder",
    )
    val fill by animateColorAsState(
        if (active) ink.copy(alpha = 0.08f) else Color.Transparent,
        label = "modKeyFill",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        modifier =
            modifier
                .heightIn(min = 40.dp)
                .background(fill)
                .border(1.dp, borderColor)
                .pressable(onClick = onClick, role = Role.Tab, label = description)
                .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        DmtIcon(icon = icon, tint = tint, size = 20.dp, description = description)
        if (badge != null) {
            Text(
                text = badge,
                style = Numerals,
                color = tint,
                maxLines = 1,
            )
        }
    }
}
