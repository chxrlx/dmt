package dev.jyotiraditya.dmt.presentation.nowplaying

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberNextButtonState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPreviousButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsSource
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.domain.model.effectiveLyricPositionMs
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LiveVocalLine
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LyricColors
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LyricsOffsetBadge
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.SweepText
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.liveLyricsPreviewAt
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.resolveEffectiveLyricsMotion
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.trackEnergyAt
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.IconTap
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.PAGE_MS
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.util.AtmospherePalette
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.Voice
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

internal const val STAGE_HUD_AUTO_HIDE_MS = 3_500L
internal const val STAGE_OLED_SHIFT_INTERVAL_MS = 60_000L
private const val STAGE_GOLDEN_ANGLE_RAD = 2.3999632f
private const val STAGE_LYRIC_LEAD_MS = 80L

/**
 * Deterministic low-amplitude orbital shift bounded within `-[maxShiftDp]..+[maxShiftDp]` so
 * static typography and clock numerals never burn into OLED subpixels during bedside playback.
 */
internal fun oledBurnInOffsetDp(minuteTick: Long, maxShiftDp: Float = 5f): Pair<Float, Float> {
    val safeMax = maxShiftDp.coerceAtLeast(0f)
    if (safeMax == 0f) return 0f to 0f
    val angle = minuteTick.toFloat() * STAGE_GOLDEN_ANGLE_RAD
    val dx = (sin(angle) * safeMax).coerceIn(-safeMax, safeMax)
    val dy = (cos(angle * 0.73f) * safeMax).coerceIn(-safeMax, safeMax)
    return dx to dy
}

/** Formats clamped 24-hour clock components as tabular `HH:mm`. */
internal fun formatStageClock(hour24: Int, minute: Int): String {
    val safeHour = hour24.coerceIn(0, 23)
    val safeMinute = minute.coerceIn(0, 59)
    return "${safeHour.toString().padStart(2, '0')}:${safeMinute.toString().padStart(2, '0')}"
}

/** Subtle dark contrast scrim tuned per ambient scene so large kinetic lyrics stay readable. */
internal fun stageScrimAlpha(scene: AmbientScene): Float = when (scene) {
    AmbientScene.NONE -> 0.24f
    AmbientScene.SUNLIT -> 0.38f
    AmbientScene.AURORA, AmbientScene.WINDOW_RAIN -> 0.34f
    else -> 0.30f
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun currentClockPair(): Pair<Int, Int> {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
}

/**
 * Fullscreen ambient desk / nightstand showcase ("StandBy musical") adaptive to portrait and
 * landscape, pairing live ambient scenes, reactive visualizers, anime-OP synced lyrics, optional
 * clock, OLED burn-in drift, wake-lock control, and auto-hiding ghost transport controls.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun StageModeScreen(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    actions: NowPlayingActions,
    turntable: TurntableState,
    vinylTint: Color,
    onExit: () -> Unit,
) {
    val view = LocalView.current
    val haptics = state.settings.hapticsEnabled
    val playing = rememberIsPlaying(player)

    // Immersive edge-to-edge fullscreen while Stage Mode is open.
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevStatusLight = controller?.isAppearanceLightStatusBars
        val prevNavLight = controller?.isAppearanceLightNavigationBars
        val prevBehavior = controller?.systemBarsBehavior
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                if (prevStatusLight != null) controller.isAppearanceLightStatusBars = prevStatusLight
                if (prevNavLight != null) controller.isAppearanceLightNavigationBars = prevNavLight
                if (prevBehavior != null) controller.systemBarsBehavior = prevBehavior
            }
        }
    }

    // Keep screen awake on desk / nightstand when enabled.
    DisposableEffect(view, state.settings.stageKeepScreenOn) {
        val window = view.context.findActivity()?.window
        val keepFlag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val alreadySet = window != null && (window.attributes.flags and keepFlag) != 0
        if (window != null && state.settings.stageKeepScreenOn) {
            window.addFlags(keepFlag)
        }
        onDispose {
            if (window != null && state.settings.stageKeepScreenOn && !alreadySet) {
                window.clearFlags(keepFlag)
            }
        }
    }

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
        label = "stageSceneIntensity",
    )
    val sceneTintStrength by animateFloatAsState(
        targetValue = if (state.settings.ambientSceneTint) 1f else 0f,
        animationSpec = tween(450),
        label = "stageSceneTint",
    )
    val baseColor by animateColorAsState(
        targetValue = effectivePlayerField(Night, PlayerStyle.ATMOSPHERE, scene),
        animationSpec = tween(PAGE_MS),
        label = "stageBaseColor",
    )

    val colliders = remember { SceneColliders() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val sceneActive by remember(scene, sceneCrossfade.previous) {
        derivedStateOf { scene != AmbientScene.NONE || sceneCrossfade.previous != null }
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
    val sceneController =
        rememberAmbientSceneController(
            scene = scene,
            playing = playing,
            active = sceneActive,
            colliders = colliders,
            viewportSize = { viewportSize },
            onBoltStrike = { DmtHaptics.tick(view, haptics) },
            secondaryScene = sceneCrossfade.previous,
            energy = auroraEnergy,
        )
    val sceneVisibility = { sceneIntensity }

    val resolvedVisualizer =
        resolveVisualizerStyle(state.settings.visualizerStyle, state.settings.playerLayout)
    val visualizerEngine =
        rememberAudioVisualizerEngine(
            style = resolvedVisualizer,
            player = player,
            waveform = state.waveform,
            durationMs = state.durationMs,
            playing = playing,
            active = resolvedVisualizer != VisualizerStyle.OFF,
        )

    // Clock & OLED burn-in drift state.
    var clockPair by remember { mutableStateOf(currentClockPair()) }
    var minuteTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var lastShiftElapsedMs = 0L
        while (true) {
            delay(1_000L)
            lastShiftElapsedMs += 1_000L
            val nextPair = currentClockPair()
            if (nextPair != clockPair || lastShiftElapsedMs >= STAGE_OLED_SHIFT_INTERVAL_MS) {
                clockPair = nextPair
                minuteTick++
                lastShiftElapsedMs = 0L
            }
        }
    }
    val clockText = remember(clockPair) { formatStageClock(clockPair.first, clockPair.second) }
    val (targetShiftX, targetShiftY) = remember(minuteTick) { oledBurnInOffsetDp(minuteTick) }
    val animShiftX by animateDpAsState(targetShiftX.dp, tween(1_400), label = "oledShiftX")
    val animShiftY by animateDpAsState(targetShiftY.dp, tween(1_400), label = "oledShiftY")

    // Ghost controls HUD state with automatic fade-out.
    var controlsVisible by remember { mutableStateOf(false) }
    var interactionSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(controlsVisible, interactionSeq) {
        if (controlsVisible) {
            delay(STAGE_HUD_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }

    val progress = rememberProgressStateWithTickInterval(player)
    val lyricsOffsetMs = state.lyrics.offsetMs
    val lyricPosition =
        remember(progress, lyricsOffsetMs) {
            derivedStateOf {
                effectiveLyricPositionMs(
                    playbackMs = progress.currentPositionMs,
                    offsetMs = lyricsOffsetMs,
                    leadMs = STAGE_LYRIC_LEAD_MS,
                )
            }
        }
    val effectiveMotion =
        resolveEffectiveLyricsMotion(state.settings.lyricsMotion, scene)
    val lyricEnergy =
        remember(state.waveform, state.durationMs, lyricPosition) {
            { trackEnergyAt(state.waveform, lyricPosition.value, state.durationMs) }
        }

    val coverPalette = LocalCoverPalette.current
    val accentColor =
        if (coverPalette.active) coverPalette.highlight else LocalAccent.current.highlight
    val secondaryAccent = atmospherePalette.secondary
    val scrimAlpha by animateFloatAsState(
        targetValue = stageScrimAlpha(scene),
        animationSpec = tween(PAGE_MS),
        label = "stageScrim",
    )
    val trackFraction =
        remember(progress, state.durationMs) {
            {
                if (state.durationMs > 0L) {
                    (progress.currentPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }
        }
    val editorialCaption =
        remember(state.track, state.queuePosition, state.tech, state.quality) {
            buildEditorialCaption(state.track, state.queuePosition, state.tech, state.quality)
        }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .onGloballyPositioned {
                    colliders.root = it
                    viewportSize = it.size
                }
                .drawBehind { drawRect(baseColor) }
                .ambientSceneBackLayer(
                    scene = scene,
                    controller = sceneController,
                    palette = atmospherePalette,
                    visibility = sceneVisibility,
                    crossfade = sceneCrossfade,
                    tintStrength = { sceneTintStrength },
                )
                .atmosphereBackdrop(
                    palette = atmospherePalette,
                    enabled = scene == AmbientScene.NONE,
                    playing = playing,
                    visibility = { 0.88f },
                )
                .drawBehind { drawRect(Color.Black.copy(alpha = scrimAlpha)) }
                .pointerInput(Unit) {
                    detectTapGestures {
                        controlsVisible = !controlsVisible
                        interactionSeq++
                    }
                },
    ) {
        BoxWithConstraints(
            modifier =
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .graphicsLayer {
                        translationX = animShiftX.toPx()
                        translationY = animShiftY.toPx()
                    },
        ) {
            val landscape = maxWidth > maxHeight
            if (landscape) {
                val heroSize = min(maxHeight * 0.66f, maxWidth * 0.34f).coerceAtLeast(120.dp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(0.42f).fillMaxHeight(),
                    ) {
                        StageArtworkHero(
                            state = state,
                            playing = playing,
                            turntable = turntable,
                            vinylTint = vinylTint,
                            palette = atmospherePalette,
                            accent = accentColor,
                            visualizerStyle = resolvedVisualizer,
                            visualizerEngine = visualizerEngine,
                            onCoverPlaced = colliders::recordCover,
                            size = heroSize,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = NightInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (state.artist.isNotBlank()) {
                            Text(
                                text = state.artist.asCredit(),
                                style = MaterialTheme.typography.bodySmall,
                                color = NightInk.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.weight(0.58f).fillMaxHeight(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = editorialCaption.specLine.ifBlank { state.album },
                                style = MaterialTheme.typography.labelSmall.merge(Numerals),
                                color = NightInk.copy(alpha = 0.46f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.lyrics.lyrics?.synced == true) {
                                LyricsOffsetBadge(
                                    offsetMs = state.lyrics.offsetMs,
                                    accent = accentColor,
                                )
                            }
                            if (state.settings.stageShowClock) {
                                Text(
                                    text = clockText,
                                    style =
                                        MaterialTheme.typography.headlineMedium.merge(Numerals).copy(
                                            fontSize = 36.sp,
                                            fontWeight = FontWeight.Light,
                                            letterSpacing = 1.sp,
                                        ),
                                    color = NightInk.copy(alpha = 0.90f),
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                        ) {
                            StageLyricsHero(
                                state = state,
                                position = lyricPosition,
                                motion = effectiveMotion,
                                accent = accentColor,
                                energy = lyricEnergy,
                                caption = editorialCaption,
                                centered = false,
                                landscape = true,
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (resolvedVisualizer == VisualizerStyle.VU_BARS ||
                                resolvedVisualizer == VisualizerStyle.TAPE_SCOPE
                            ) {
                                HiFiVisualizerStrip(
                                    style = resolvedVisualizer,
                                    engine = visualizerEngine,
                                    accent = accentColor,
                                    secondary = secondaryAccent,
                                    ink = NightInk,
                                )
                            }
                            StageProgressHairline(
                                fraction = trackFraction,
                                accent = accentColor,
                            )
                        }
                    }
                }
            } else {
                val heroSize = min(maxWidth * 0.64f, maxHeight * 0.34f).coerceAtLeast(120.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 28.dp),
                ) {
                    if (state.settings.stageShowClock) {
                        Text(
                            text = clockText,
                            style =
                                MaterialTheme.typography.displaySmall.merge(Numerals).copy(
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Light,
                                    letterSpacing = 1.5.sp,
                                ),
                            color = NightInk.copy(alpha = 0.92f),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    StageArtworkHero(
                        state = state,
                        playing = playing,
                        turntable = turntable,
                        vinylTint = vinylTint,
                        palette = atmospherePalette,
                        accent = accentColor,
                        visualizerStyle = resolvedVisualizer,
                        visualizerEngine = visualizerEngine,
                        onCoverPlaced = colliders::recordCover,
                        size = heroSize,
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = NightInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    val subtitle =
                        listOf(state.artist.asCredit(), state.album)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = NightInk.copy(alpha = 0.66f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    if (state.lyrics.lyrics?.synced == true && state.lyrics.offsetMs != 0L) {
                        LyricsOffsetBadge(
                            offsetMs = state.lyrics.offsetMs,
                            accent = accentColor,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                    ) {
                        StageLyricsHero(
                            state = state,
                            position = lyricPosition,
                            motion = effectiveMotion,
                            accent = accentColor,
                            energy = lyricEnergy,
                            caption = editorialCaption,
                            centered = true,
                            landscape = false,
                        )
                    }

                    if (resolvedVisualizer == VisualizerStyle.VU_BARS ||
                        resolvedVisualizer == VisualizerStyle.TAPE_SCOPE
                    ) {
                        HiFiVisualizerStrip(
                            style = resolvedVisualizer,
                            engine = visualizerEngine,
                            accent = accentColor,
                            secondary = secondaryAccent,
                            ink = NightInk,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    StageProgressHairline(
                        fraction = trackFraction,
                        accent = accentColor,
                    )
                }
            }
        }

        // Foreground ambient scene particles (raindrops, snow settling, bokeh, sparks).
        Box(
            modifier =
                Modifier.fillMaxSize().ambientSceneFrontLayer(
                    scene = scene,
                    controller = sceneController,
                    palette = atmospherePalette,
                    visibility = sceneVisibility,
                    crossfade = sceneCrossfade,
                    tintStrength = { sceneTintStrength },
                ),
        )

        // Ghost overlay controls: tap anywhere to summon, auto-hides after 3.5s.
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(420)),
            modifier = Modifier.fillMaxSize(),
        ) {
            StageGhostHud(
                player = player,
                showClock = state.settings.stageShowClock,
                keepScreenOn = state.settings.stageKeepScreenOn,
                accent = accentColor,
                haptics = haptics,
                onInteract = { interactionSeq++ },
                onToggleClock = {
                    actions.updateSettings { it.copy(stageShowClock = !it.stageShowClock) }
                    interactionSeq++
                },
                onToggleKeepScreenOn = {
                    actions.updateSettings { it.copy(stageKeepScreenOn = !it.stageKeepScreenOn) }
                    interactionSeq++
                },
                onExit = onExit,
            )
        }
    }
}

@Composable
private fun StageArtworkHero(
    state: NowPlayingUiState,
    playing: Boolean,
    turntable: TurntableState,
    vinylTint: Color,
    palette: AtmospherePalette,
    accent: Color,
    visualizerStyle: VisualizerStyle,
    visualizerEngine: AudioVisualizerEngine,
    onCoverPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    size: Dp,
) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size + 28.dp)) {
        if (visualizerStyle == VisualizerStyle.BASS_HALO) {
            BassHaloBackdrop(
                engine = visualizerEngine,
                accent = accent,
                secondary = palette.secondary,
                visibility = { 1f },
                modifier = Modifier.fillMaxSize().aspectRatio(1f),
            )
        }
        Box(
            modifier = Modifier.size(size).aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            if (state.settings.playerStyle == PlayerStyle.VINYL) {
                VinylCoverFrame(
                    cover = state.cover,
                    animatedArtUrl = if (state.settings.animatedArt) state.animatedArtUrl else null,
                    playing = playing,
                    turntable = turntable,
                    vinylTint = vinylTint,
                    onPlaced = onCoverPlaced,
                ) {}
            } else {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .shadow(elevation = 18.dp, clip = false)
                            .border(1.dp, accent.copy(alpha = 0.24f))
                            .onGloballyPositioned(onCoverPlaced),
                ) {
                    Artwork(cover = state.cover, modifier = Modifier.fillMaxSize())
                    if (state.settings.animatedArt) {
                        state.animatedArtUrl?.let { url ->
                            AnimatedCover(
                                url = url,
                                playing = playing,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageLyricsHero(
    state: NowPlayingUiState,
    position: State<Long>,
    motion: LyricsMotionStyle,
    accent: Color,
    energy: () -> Float,
    caption: EditorialCaption,
    centered: Boolean,
    landscape: Boolean,
) {
    val lyrics = state.lyrics.lyrics
    val activeSource = state.lyrics.showingFrom ?: state.lyrics.source
    val preview by
        remember(
            lyrics,
            position,
            state.settings.romanizedLyrics,
            state.settings.lyricsReadingMode,
        ) {
            derivedStateOf {
                liveLyricsPreviewAt(
                    lyrics = lyrics,
                    positionMs = position.value,
                    romanized = state.settings.romanizedLyrics,
                    readingMode = state.settings.lyricsReadingMode,
                )
            }
        }
    if (lyrics == null || (preview.primary == null && preview.next == null)) {
        Column(
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (caption.catalog.isNotBlank()) {
                Text(
                    text = caption.catalog,
                    style = MaterialTheme.typography.labelSmall.merge(Numerals),
                    color = accent.copy(alpha = 0.85f),
                )
            }
            Text(
                text = state.album.ifBlank { state.artist.asCredit() },
                style = MaterialTheme.typography.headlineSmall,
                color = NightInk.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            )
            if (caption.specLine.isNotBlank()) {
                Text(
                    text = caption.specLine,
                    style = MaterialTheme.typography.labelMedium.merge(Numerals),
                    color = NightInk.copy(alpha = 0.48f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    val bySinger = state.settings.singerColors
    val lyricColors = remember(bySinger) { LyricColors.on(ink = NightInk, background = Night, bySinger) }
    val primaryFontSize = if (landscape) 27.sp else 22.sp
    val primaryLineHeight = if (landscape) 34.sp else 28.sp
    val secondaryFontSize = if (landscape) 16.sp else 14.sp
    val secondaryLineHeight = if (landscape) 22.sp else 20.sp
    val primaryStyle =
        MaterialTheme.typography.headlineSmall.copy(
            fontSize = primaryFontSize,
            lineHeight = primaryLineHeight,
            fontWeight = FontWeight.SemiBold,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        ) {
            AnimatedContent(
                targetState = StageVocalKey(activeSource, preview.primary, preview.isSynced),
                transitionSpec = {
                    when (motion) {
                        LyricsMotionStyle.CUT_IMPACT, LyricsMotionStyle.PRISM_GLITCH ->
                            (fadeIn(tween(110)) + slideInVertically(tween(130)) { it / 2 }) togetherWith
                                (fadeOut(tween(80)) + slideOutVertically(tween(110)) { -it / 2 })

                        LyricsMotionStyle.GRAVITY_DROP ->
                            (fadeIn(tween(170)) + slideInVertically(tween(200)) { -it / 2 }) togetherWith
                                (fadeOut(tween(120)) + slideOutVertically(tween(160)) { it / 3 })

                        LyricsMotionStyle.SHINKAI_GLOW,
                        LyricsMotionStyle.CINEMA_FOCUS,
                        LyricsMotionStyle.NEON_SURGE,
                        LyricsMotionStyle.ECHO_TRAIL ->
                            fadeIn(tween(250)) togetherWith fadeOut(tween(190))

                        else ->
                            (fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
                                (fadeOut(tween(130)) + slideOutVertically(tween(170)) { -it / 3 })
                    }
                },
                label = "stagePrimaryLyric",
            ) { target ->
                val vocal = target.vocal
                if (vocal == null) {
                    Text(
                        text = stringResource(R.string.lyrics_preview_interlude),
                        style = primaryStyle,
                        color = NightInk.copy(alpha = 0.44f),
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    val sungColor = resolveStageVocalInk(vocal, lyricColors, bySinger)
                    val align =
                        when {
                            centered -> TextAlign.Center
                            vocal.voice == Voice.SECONDARY -> TextAlign.End
                            else -> TextAlign.Start
                        }
                    val alignedStyle = primaryStyle.copy(textAlign = align)
                    if (target.synced && vocal.words.isNotEmpty()) {
                        key(target.source, vocal.text, vocal.words) {
                            SweepText(
                                text = vocal.text,
                                words = vocal.words,
                                position = position,
                                style = alignedStyle,
                                sung = sungColor,
                                unsung = NightInk.copy(alpha = 0.36f),
                                motion = motion,
                                accent = accent,
                                energy = energy,
                                intensity = 0.72f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Text(
                            text = vocal.text,
                            style = alignedStyle,
                            color = sungColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        val translationText = preview.primary?.translation
        if (translationText != null) {
            Text(
                text = translationText,
                style =
                    MaterialTheme.typography.titleMedium.copy(
                        fontSize = if (landscape) 18.sp else 15.sp,
                        lineHeight = if (landscape) 24.sp else 20.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                    ),
                color = lerp(NightInk, accent, 0.28f).copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val companion = preview.companion
        val next = preview.next
        val secondarySlot: StageSecondarySlot? =
            when {
                companion != null -> StageSecondarySlot.Companion(companion)
                next != null -> StageSecondarySlot.Next(next)
                else -> null
            }

        AnimatedContent(
            targetState = StageSecondaryKey(activeSource, secondarySlot, preview.isSynced),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "stageSecondaryLyric",
            modifier = Modifier.fillMaxWidth(),
        ) { target ->
            when (val slot = target.slot) {
                is StageSecondarySlot.Companion -> {
                    val comp = slot.vocal
                    val compColor = resolveStageVocalInk(comp, lyricColors, bySinger)
                    val align =
                        when {
                            centered -> TextAlign.Center
                            comp.voice == Voice.SECONDARY -> TextAlign.End
                            else -> TextAlign.Start
                        }
                    val compStyle =
                        MaterialTheme.typography.bodyLarge.copy(
                            fontSize = secondaryFontSize,
                            lineHeight = secondaryLineHeight,
                            fontStyle = if (comp.isBacking) FontStyle.Italic else FontStyle.Normal,
                            fontWeight = if (comp.isBacking) FontWeight.Normal else FontWeight.Medium,
                            textAlign = align,
                        )
                    if (target.synced && comp.words.isNotEmpty()) {
                        key(target.source, comp.text, comp.words) {
                            SweepText(
                                text = comp.text,
                                words = comp.words,
                                position = position,
                                style = compStyle,
                                sung = compColor,
                                unsung = NightInk.copy(alpha = 0.32f),
                                motion = motion,
                                accent = accent,
                                energy = energy,
                                intensity = 0.42f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Text(
                            text = comp.text,
                            style = compStyle,
                            color = compColor.copy(alpha = 0.78f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                is StageSecondarySlot.Next ->
                    Text(
                        text = slot.text,
                        style =
                            MaterialTheme.typography.bodyLarge.copy(
                                fontSize = secondaryFontSize,
                                lineHeight = secondaryLineHeight,
                                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                            ),
                        color = NightInk.copy(alpha = 0.44f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )

                null -> Spacer(modifier = Modifier.height(1.dp))
            }
        }
    }
}

@Composable
private fun StageProgressHairline(fraction: () -> Float, accent: Color) {
    Canvas(modifier = Modifier.fillMaxWidth().height(2.dp)) {
        drawRect(color = NightInk.copy(alpha = 0.14f), size = size)
        val fillWidth = size.width * fraction().coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            drawRect(
                color = accent.copy(alpha = 0.90f),
                topLeft = Offset.Zero,
                size = Size(fillWidth, size.height),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StageGhostHud(
    player: Player,
    showClock: Boolean,
    keepScreenOn: Boolean,
    accent: Color,
    haptics: Boolean,
    onInteract: () -> Unit,
    onToggleClock: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onExit: () -> Unit,
) {
    val view = LocalView.current
    val prevState = rememberPreviousButtonState(player)
    val playPauseState = rememberPlayPauseButtonState(player)
    val nextState = rememberNextButtonState(player)

    Box(modifier = Modifier.fillMaxSize()) {
        // Top scrim + exit & display preference chips.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            1f to Color.Transparent,
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            IconTap(
                icon = DmtIcons.Close,
                description = stringResource(R.string.stage_mode_exit),
                ink = NightInk,
                size = 42.dp,
                iconSize = 22.dp,
                onClick = {
                    DmtHaptics.tick(view, haptics)
                    onExit()
                },
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StageHudChip(
                    label = stringResource(R.string.stage_mode_clock),
                    active = showClock,
                    accent = accent,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onToggleClock()
                    },
                )
                StageHudChip(
                    label = stringResource(R.string.stage_mode_keep_screen),
                    active = keepScreenOn,
                    accent = accent,
                    onClick = {
                        DmtHaptics.tick(view, haptics)
                        onToggleKeepScreenOn()
                    },
                )
            }
        }

        // Bottom scrim + ghost playback transport.
        Row(
            horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.78f),
                        ),
                    )
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 24.dp, vertical = 22.dp),
        ) {
            IconTap(
                icon = DmtIcons.Prev,
                description = stringResource(R.string.player_previous),
                enabled = prevState.isEnabled,
                ink = NightInk,
                size = 48.dp,
                iconSize = 28.dp,
                onClick = {
                    DmtHaptics.click(view, haptics)
                    prevState.onClick()
                    onInteract()
                },
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(58.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.22f))
                        .border(1.dp, accent.copy(alpha = 0.65f), CircleShape),
            ) {
                IconTap(
                    icon = if (playPauseState.showPlay) DmtIcons.Play else DmtIcons.Pause,
                    description =
                        stringResource(
                            if (playPauseState.showPlay) R.string.player_play else R.string.player_pause,
                        ),
                    enabled = playPauseState.isEnabled,
                    ink = NightInk,
                    size = 58.dp,
                    iconSize = 28.dp,
                    onClick = {
                        DmtHaptics.click(view, haptics)
                        playPauseState.onClick()
                        onInteract()
                    },
                )
            }
            IconTap(
                icon = DmtIcons.Next,
                description = stringResource(R.string.player_next),
                enabled = nextState.isEnabled,
                ink = NightInk,
                size = 48.dp,
                iconSize = 28.dp,
                onClick = {
                    DmtHaptics.click(view, haptics)
                    nextState.onClick()
                    onInteract()
                },
            )
        }
    }
}

@Composable
private fun StageHudChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val bg = if (active) accent.copy(alpha = 0.22f) else NightInk.copy(alpha = 0.08f)
    val border = if (active) accent.copy(alpha = 0.65f) else NightInk.copy(alpha = 0.22f)
    val ink = if (active) NightInk else NightInk.copy(alpha = 0.68f)
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = ink,
        maxLines = 1,
        modifier =
            Modifier.background(bg)
                .border(1.dp, border)
                .pressable(onClick = onClick, label = label)
                .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

private fun resolveStageVocalInk(
    vocal: LiveVocalLine,
    colors: LyricColors,
    bySinger: Boolean,
): Color {
    if (!bySinger) {
        return if (vocal.isBacking) NightInk.copy(alpha = 0.78f).compositeOver(Night) else NightInk
    }
    val probe =
        LyricLine(
            startMs = vocal.startMs,
            endMs = vocal.endMs,
            text = vocal.text,
            singer = vocal.singer,
            voice = vocal.voice,
        )
    return if (vocal.isBacking) colors.backing else colors.singer(probe)
}

private data class StageVocalKey(
    val source: LyricsSource,
    val vocal: LiveVocalLine?,
    val synced: Boolean,
)

private sealed interface StageSecondarySlot {
    data class Companion(val vocal: LiveVocalLine) : StageSecondarySlot

    data class Next(val text: String) : StageSecondarySlot
}

private data class StageSecondaryKey(
    val source: LyricsSource,
    val slot: StageSecondarySlot?,
    val synced: Boolean,
)
