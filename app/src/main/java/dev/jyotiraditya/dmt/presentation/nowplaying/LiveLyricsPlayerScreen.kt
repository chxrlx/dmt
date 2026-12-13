package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LiveLyricsStrip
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
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.inkOn
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import kotlinx.coroutines.delay

/** Three-level fluid lyrics progression alongside queue and track details. */
internal enum class LiveLyricsLevel {
    PREVIEW,
    DUO,
    FOCUS,
    QUEUE,
    DETAILS,
}

/** Toggles [target] open or returns to [LiveLyricsLevel.PREVIEW] when already active. */
internal fun toggleLiveLyricsLevel(
    current: LiveLyricsLevel,
    target: LiveLyricsLevel,
): LiveLyricsLevel = if (current == target) LiveLyricsLevel.PREVIEW else target

/** Toggles between [LiveLyricsLevel.DUO] and full-screen [LiveLyricsLevel.FOCUS]. */
internal fun toggleLiveLyricsFocus(current: LiveLyricsLevel): LiveLyricsLevel =
    if (current == LiveLyricsLevel.FOCUS) LiveLyricsLevel.DUO else LiveLyricsLevel.FOCUS

/** Scrim opacity drawn over ambient backgrounds across levels so lyrics and lists stay legible. */
internal fun liveLyricsScrimAlpha(
    level: LiveLyricsLevel,
    hasAmbientVisuals: Boolean,
): Float =
    when (level) {
        LiveLyricsLevel.PREVIEW -> 0f
        LiveLyricsLevel.DUO -> if (hasAmbientVisuals) 0.56f else 0f
        LiveLyricsLevel.FOCUS -> if (hasAmbientVisuals) 0.44f else 0f
        LiveLyricsLevel.QUEUE, LiveLyricsLevel.DETAILS -> if (hasAmbientVisuals) 0.88f else 0f
    }

/** Keeps live ambient scenes running behind artwork preview, Duo lyrics, and Focus lyrics. */
internal fun liveLyricsSceneActive(
    scene: AmbientScene,
    sheetProgress: Float,
    level: LiveLyricsLevel,
): Boolean =
    scene != AmbientScene.NONE &&
        sheetProgress > 0.02f &&
        (level == LiveLyricsLevel.PREVIEW ||
            level == LiveLyricsLevel.DUO ||
            level == LiveLyricsLevel.FOCUS)

/**
 * Proposal 2 ("Doble Plano · Letras Vivas"): three-level fluid lyrics experience.
 * Level 1 shows artwork + a live 2-line word-synced preview strip; Level 2 (Duo) pairs a compact
 * artwork/vinyl header with full synced lyrics; Level 3 (Focus) gives maximum vertical space over
 * the live ambient scene with ultra-minimal playback controls.
 */
@Composable
internal fun LiveLyricsPlayerScreen(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    actions: NowPlayingActions,
    level: LiveLyricsLevel,
    onLevelChange: (LiveLyricsLevel) -> Unit,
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
        label = "liveSceneIntensity",
    )
    val sceneTintStrength by animateFloatAsState(
        targetValue = if (state.settings.ambientSceneTint) 1f else 0f,
        animationSpec = tween(450),
        label = "liveSceneTint",
    )
    val activeField = effectivePlayerField(field, style, scene, tintWithCover = state.settings.ambientSceneTint)
    val hasAmbientVisuals = scene != AmbientScene.NONE || style == PlayerStyle.ATMOSPHERE
    val targetGround =
        when (level) {
            LiveLyricsLevel.PREVIEW -> activeField
            LiveLyricsLevel.DUO, LiveLyricsLevel.FOCUS -> Night
            LiveLyricsLevel.QUEUE -> Ground
            LiveLyricsLevel.DETAILS -> Surface
        }
    val paint by animateFieldAsState(activeField)
    val animatedGround by animateColorAsState(targetGround, tween(PAGE_MS), label = "liveGround")
    val ink by animateColorAsState(targetGround.inkOn(), tween(PAGE_MS), label = "liveInk")
    val dim by animateColorAsState(
        targetValue = targetGround.inkOn().secondary(targetGround),
        animationSpec = tween(PAGE_MS),
        label = "liveDim",
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = liveLyricsScrimAlpha(level, hasAmbientVisuals),
        animationSpec = tween(PAGE_MS),
        label = "liveScrim",
    )
    val vinylTint by animateFieldAsState(field)
    if (ownsSystemBars) SystemBarsOver(targetGround)

    val wide = windowShape().wide
    val steps = rememberSeekSteps()
    val playing = rememberIsPlaying(player)
    val view = LocalView.current
    val colliders = remember { SceneColliders() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val sceneActive by remember(scene, level, sceneCrossfade.previous, stageModeActive) {
        derivedStateOf {
            !stageModeActive &&
                (liveLyricsSceneActive(scene, sheetProgress(), level) ||
                    (sceneCrossfade.previous != null && liveLyricsSceneActive(checkNotNull(sceneCrossfade.previous), sheetProgress(), level)))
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
    val visualizerActive by remember(resolvedVisualizer, level, stageModeActive) {
        derivedStateOf {
            !stageModeActive &&
                resolvedVisualizer != VisualizerStyle.OFF &&
                sheetProgress() > 0.05f &&
                (wide || level == LiveLyricsLevel.PREVIEW)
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
        val factor =
            when (level) {
                LiveLyricsLevel.PREVIEW, LiveLyricsLevel.DUO, LiveLyricsLevel.FOCUS -> 1f
                LiveLyricsLevel.QUEUE, LiveLyricsLevel.DETAILS -> 0f
            }
        factor * transitionSegment(sheetProgress(), 0.25f, 0.90f) * sceneIntensity
    }
    val frontVisibility = {
        val factor =
            when (level) {
                LiveLyricsLevel.PREVIEW -> 1f
                LiveLyricsLevel.DUO -> 0.32f
                LiveLyricsLevel.FOCUS -> 0.48f
                LiveLyricsLevel.QUEUE, LiveLyricsLevel.DETAILS -> 0f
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
                CoverLongPressAction.LYRICS -> LiveLyricsLevel.DUO
                CoverLongPressAction.DETAILS -> LiveLyricsLevel.DETAILS
                CoverLongPressAction.QUEUE -> LiveLyricsLevel.QUEUE
                CoverLongPressAction.OFF -> null
            }
        if (target != null) {
            onLevelChange(target)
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
                    val coverOrStage = if (level == LiveLyricsLevel.PREVIEW) paint else animatedGround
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
                    coverField = vinylTint,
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
                            when (level) {
                                LiveLyricsLevel.PREVIEW,
                                LiveLyricsLevel.DUO,
                                LiveLyricsLevel.FOCUS -> Night
                                LiveLyricsLevel.QUEUE -> Ground
                                LiveLyricsLevel.DETAILS -> Surface
                            }
                        drawRect(scrimColor.copy(alpha = scrimAlpha))
                    }
                },
    ) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (wide && level != LiveLyricsLevel.FOCUS) {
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
                        LiveLyricsTopBar(
                            state = state,
                            level = level,
                            wide = true,
                            ink = ink,
                            dim = dim,
                            field = targetGround,
                            onCollapse = onCollapse,
                            onToggleFocus = { onLevelChange(toggleLiveLyricsFocus(level)) },
                            onToggleDetails = {
                                onLevelChange(toggleLiveLyricsLevel(level, LiveLyricsLevel.DETAILS))
                            },
                            onOpenStageMode = onOpenStageMode,
                            modifier = headerChoreography.padding(top = 4.dp),
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (level) {
                                LiveLyricsLevel.PREVIEW,
                                LiveLyricsLevel.DUO,
                                LiveLyricsLevel.FOCUS ->
                                    EmbeddedLyricsStage(
                                        state = state,
                                        player = player,
                                        actions = actions,
                                        ink = ink,
                                        field = targetGround,
                                    )

                                LiveLyricsLevel.QUEUE ->
                                    QueuePage(state = state, player = player, actions = actions)

                                LiveLyricsLevel.DETAILS ->
                                    DetailsPage(state = state, player = player, actions = actions)
                            }
                        }
                        LiveLyricsBottomDeck(
                            state = state,
                            player = player,
                            steps = steps,
                            actions = actions,
                            level = level,
                            wide = true,
                            field = targetGround,
                            ink = ink,
                            dim = dim,
                            armedSkip = armedSkip,
                            sheetProgress = sheetProgress,
                            onLevelChange = onLevelChange,
                            onConfirmArmedSkip = confirmArmedSkip,
                            onRequestSkip = requestSkip,
                            onSeekBarPlaced = colliders::recordSeekBar,
                            onPlayButtonPlaced = colliders::recordPlayButton,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    LiveLyricsTopBar(
                        state = state,
                        level = level,
                        wide = false,
                        ink = ink,
                        dim = dim,
                        field = targetGround,
                        onCollapse = onCollapse,
                        onToggleFocus = { onLevelChange(toggleLiveLyricsFocus(level)) },
                        onToggleDetails = {
                            onLevelChange(toggleLiveLyricsLevel(level, LiveLyricsLevel.DETAILS))
                        },
                        onOpenStageMode = onOpenStageMode,
                        modifier = headerChoreography.padding(top = 4.dp),
                    )
                    AnimatedVisibility(
                        visible =
                            level == LiveLyricsLevel.DUO ||
                                level == LiveLyricsLevel.QUEUE ||
                                level == LiveLyricsLevel.DETAILS,
                        enter =
                            expandVertically(
                                spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
                            ) + fadeIn(tween(220)),
                        exit =
                            shrinkVertically(
                                spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
                            ) + fadeOut(tween(160)),
                    ) {
                        DuoTrackHeader(
                            state = state,
                            style = style,
                            level = level,
                            vinylAngle = turntable.angle,
                            vinylTint = vinylTint,
                            ink = ink,
                            dim = dim,
                            onReturnToPreview = { onLevelChange(LiveLyricsLevel.PREVIEW) },
                            onEnterFocus = { onLevelChange(LiveLyricsLevel.FOCUS) },
                            onOpenArtist = onOpenArtist,
                        )
                    }
                    AnimatedContent(
                        targetState = level,
                        transitionSpec = {
                            (
                                fadeIn(tween(220)) +
                                    slideInVertically(tween<IntOffset>(PAGE_MS, easing = EaseOut)) {
                                        it / 16
                                    }
                                ) togetherWith fadeOut(tween(140))
                        },
                        label = "liveLyricsLevel",
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) { activeLevel ->
                        when (activeLevel) {
                            LiveLyricsLevel.PREVIEW ->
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
                                                .padding(vertical = 6.dp),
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
                                                .padding(bottom = 10.dp),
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
                                        LiveLyricsStrip(
                                            state = state,
                                            player = player,
                                            field = targetGround,
                                            ink = ink,
                                            dim = dim,
                                            onExpand = { onLevelChange(LiveLyricsLevel.DUO) },
                                        )
                                    }
                                }

                            LiveLyricsLevel.DUO, LiveLyricsLevel.FOCUS ->
                                EmbeddedLyricsStage(
                                    state = state,
                                    player = player,
                                    actions = actions,
                                    ink = ink,
                                    field = targetGround,
                                    modifier = Modifier.fillMaxSize(),
                                )

                            LiveLyricsLevel.QUEUE ->
                                QueuePage(state = state, player = player, actions = actions)

                            LiveLyricsLevel.DETAILS ->
                                DetailsPage(state = state, player = player, actions = actions)
                        }
                    }
                    LiveLyricsBottomDeck(
                        state = state,
                        player = player,
                        steps = steps,
                        actions = actions,
                        level = level,
                        wide = wide,
                        field = targetGround,
                        ink = ink,
                        dim = dim,
                        armedSkip = armedSkip,
                        sheetProgress = sheetProgress,
                        onLevelChange = onLevelChange,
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
                    coverField = vinylTint,
                ),
        )
    }
}

@Composable
private fun LiveLyricsTopBar(
    state: NowPlayingUiState,
    level: LiveLyricsLevel,
    wide: Boolean,
    ink: Color,
    dim: Color,
    field: Color,
    onCollapse: () -> Unit,
    onToggleFocus: () -> Unit,
    onToggleDetails: () -> Unit,
    onOpenStageMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current
    AnimatedContent(
        targetState = level == LiveLyricsLevel.FOCUS,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
        label = "liveTopBar",
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) { isFocus ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (!wide || isFocus) {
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
            if (isFocus) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                ) {
                    Artwork(
                        cover = state.cover,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text =
                            listOf(state.title, state.artist.asCredit())
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(
                    text = stringResource(R.string.lyrics_focus_exit),
                    style = MaterialTheme.typography.labelMedium,
                    color = ink,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .padding(end = Margin)
                            .border(1.dp, ink.copy(alpha = 0.24f))
                            .pressable(
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onToggleFocus()
                                },
                                label = stringResource(R.string.lyrics_focus_exit),
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            } else {
                AnimatedContent(
                    targetState = level,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "liveTopContext",
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                ) { active ->
                    val contextText =
                        when (active) {
                            LiveLyricsLevel.PREVIEW -> state.album.ifBlank { state.artist }
                            LiveLyricsLevel.DUO, LiveLyricsLevel.FOCUS ->
                                stringResource(R.string.player_lyrics)
                            LiveLyricsLevel.QUEUE -> stringResource(R.string.queue_title)
                            LiveLyricsLevel.DETAILS -> stringResource(R.string.player_tab_details)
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
                }
                if (wide && (level == LiveLyricsLevel.PREVIEW || level == LiveLyricsLevel.DUO)) {
                    Text(
                        text = stringResource(R.string.lyrics_focus_enter),
                        style = MaterialTheme.typography.labelMedium,
                        color = coverPalette.highlight,
                        maxLines = 1,
                        modifier =
                            Modifier
                                .padding(end = 6.dp)
                                .background(coverPalette.highlight.copy(alpha = 0.14f))
                                .border(1.dp, coverPalette.highlight.copy(alpha = 0.42f))
                                .pressable(
                                    onClick = {
                                        DmtHaptics.click(view, haptics)
                                        onToggleFocus()
                                    },
                                    label = stringResource(R.string.lyrics_focus_enter),
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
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
                    active = level == LiveLyricsLevel.DETAILS,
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
    }
}

@Composable
private fun DuoTrackHeader(
    state: NowPlayingUiState,
    style: PlayerStyle,
    level: LiveLyricsLevel,
    vinylAngle: Float,
    vinylTint: Color,
    ink: Color,
    dim: Color,
    onReturnToPreview: () -> Unit,
    onEnterFocus: () -> Unit,
    onOpenArtist: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Margin, vertical = 10.dp),
        ) {
            CompactTrackIdentity(
                state = state,
                style = style,
                vinylAngle = vinylAngle,
                vinylTint = vinylTint,
                ink = ink,
                dim = dim,
                onOpenArtist = onOpenArtist,
                artSize = 50.dp,
                modifier =
                    Modifier.weight(1f)
                        .pressable(
                            onClick = {
                                DmtHaptics.tick(view, haptics)
                                onReturnToPreview()
                            },
                            sink = 0.99f,
                            label = stringResource(R.string.player_back_to_cover),
                        ),
            )
            if (level == LiveLyricsLevel.DUO) {
                Text(
                    text = stringResource(R.string.lyrics_focus_enter),
                    style = MaterialTheme.typography.labelMedium,
                    color = coverPalette.highlight,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .background(coverPalette.highlight.copy(alpha = 0.14f))
                            .border(1.dp, coverPalette.highlight.copy(alpha = 0.42f))
                            .pressable(
                                onClick = {
                                    DmtHaptics.click(view, haptics)
                                    onEnterFocus()
                                },
                                label = stringResource(R.string.lyrics_focus_enter),
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier =
                        Modifier.pressable(
                            onClick = {
                                DmtHaptics.tick(view, haptics)
                                onReturnToPreview()
                            },
                            label = stringResource(R.string.player_back_to_cover),
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.player_back_to_cover),
                        style = MaterialTheme.typography.labelSmall,
                        color = coverPalette.highlight,
                        maxLines = 1,
                    )
                    DmtIcon(
                        icon = DmtIcons.ChevronDown,
                        tint = coverPalette.highlight,
                        size = 16.dp,
                        modifier = Modifier.graphicsLayer { rotationZ = 180f },
                    )
                }
            }
        }
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(1.dp)
                    .padding(horizontal = Margin)
                    .background(ink.copy(alpha = 0.10f)),
        )
    }
}

@Composable
private fun LiveLyricsBottomDeck(
    state: NowPlayingUiState,
    player: Player,
    steps: SeekSteps,
    actions: NowPlayingActions,
    level: LiveLyricsLevel,
    wide: Boolean,
    field: Color,
    ink: Color,
    dim: Color,
    armedSkip: ArmedSkip?,
    sheetProgress: () -> Float,
    onLevelChange: (LiveLyricsLevel) -> Unit,
    onConfirmArmedSkip: () -> Unit,
    onRequestSkip: (GuardedSkip) -> Unit,
    onSeekBarPlaced: (LayoutCoordinates) -> Unit,
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val coverPalette = LocalCoverPalette.current
    val upNext = (state.queue.size - state.queuePosition - 1).coerceAtLeast(0)
    AnimatedContent(
        targetState = level == LiveLyricsLevel.FOCUS,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "liveDeck",
    ) { isFocus ->
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = Margin)
                    .padding(bottom = if (isFocus) 6.dp else 8.dp),
        ) {
            SkipGuardBar(
                armed = armedSkip,
                onConfirm = onConfirmArmedSkip,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Box(modifier = Modifier.revealStep(sheetProgress, 0.44f, 0.86f, riseDp = 28f)) {
                SeekRow(state, player, field, ink, dim, onSeekBarPlaced = onSeekBarPlaced)
            }
            Spacer(modifier = Modifier.height(if (isFocus) 6.dp else 8.dp))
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
                EditorialRingTransport(
                    player = player,
                    steps = steps,
                    field = field,
                    ink = ink,
                    compact = isFocus || !(level == LiveLyricsLevel.PREVIEW || wide),
                    haptics = haptics,
                    albumMode = state.settings.albumMode,
                    onRequestSkip = onRequestSkip,
                    onShuffleLocked = actions::notifyShuffleLocked,
                    onPlayButtonPlaced = onPlayButtonPlaced,
                )
            }
            if (!isFocus) {
                Spacer(modifier = Modifier.height(8.dp))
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
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DockStageButton(
                                icon = DmtIcons.Lyrics,
                                label = stringResource(R.string.player_lyrics),
                                badge = null,
                                active = level == LiveLyricsLevel.DUO,
                                accent = coverPalette.highlight,
                                ink = ink,
                                dim = dim,
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onLevelChange(toggleLiveLyricsLevel(level, LiveLyricsLevel.DUO))
                                },
                            )
                            DockStageButton(
                                icon = DmtIcons.Queue,
                                label = stringResource(R.string.player_dock_queue),
                                badge = upNext.takeIf { it > 0 }?.toString(),
                                active = level == LiveLyricsLevel.QUEUE,
                                accent = coverPalette.highlight,
                                ink = ink,
                                dim = dim,
                                onClick = {
                                    DmtHaptics.tick(view, haptics)
                                    onLevelChange(toggleLiveLyricsLevel(level, LiveLyricsLevel.QUEUE))
                                },
                            )
                        }
                        Box(
                            modifier =
                                Modifier.padding(horizontal = 6.dp)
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
                }
            }
            Notice(error = state.error, notice = state.notice)
        }
    }
}
