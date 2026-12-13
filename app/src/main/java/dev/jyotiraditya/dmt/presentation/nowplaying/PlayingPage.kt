package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.asString
import dev.jyotiraditya.dmt.domain.model.ArmedSkip
import dev.jyotiraditya.dmt.domain.model.AudioQuality
import dev.jyotiraditya.dmt.domain.model.CoverLongPressAction
import dev.jyotiraditya.dmt.domain.model.GuardedSkip
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.Notice
import dev.jyotiraditya.dmt.ui.components.QualityBadge
import dev.jyotiraditya.dmt.ui.components.SeekBar
import dev.jyotiraditya.dmt.ui.components.Tag
import dev.jyotiraditya.dmt.ui.components.TextLink
import dev.jyotiraditya.dmt.ui.components.WaveformSeekBar
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.motion.FADE_MS
import dev.jyotiraditya.dmt.ui.motion.SurfaceSpring
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Night
import dev.jyotiraditya.dmt.ui.theme.NightInk
import dev.jyotiraditya.dmt.ui.theme.Numerals
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.ui.theme.inkOn
import dev.jyotiraditya.dmt.ui.theme.secondary
import dev.jyotiraditya.dmt.util.AtmospherePalette
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.asTime
import kotlinx.coroutines.delay

/** Scale of the cover while paused. */
private const val PAUSED_COVER_SCALE = 0.92f
private const val COVER_DRAG_DAMPING = 0.45f
private const val SEEK_FLASH_MS = 650L

/**
 * Cover, title, seek bar, transport and extras; in a wide window the cover sits beside it instead.
 */
@Composable
internal fun PlayingPage(
    state: NowPlayingUiState,
    player: Player,
    steps: SeekSteps,
    field: Color,
    actions: NowPlayingActions,
    showCover: Boolean,
    coverHidden: Boolean,
    onCoverPlaced: (LayoutCoordinates) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenQueue: () -> Unit,
    atmospherePalette: AtmospherePalette? = null,
    turntable: TurntableState = rememberTurntableState(playing = rememberIsPlaying(player), active = false),
    sheetProgress: () -> Float = { 1f },
    onSeekBarPlaced: (LayoutCoordinates) -> Unit = {},
    onPlayButtonPlaced: (LayoutCoordinates) -> Unit = {},
    onCoverLongPress: () -> Unit = {},
    armedSkip: ArmedSkip? = null,
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    onConfirmArmedSkip: () -> Unit = {},
    visualizerEngine: AudioVisualizerEngine? = null,
    visualizerStyle: VisualizerStyle = VisualizerStyle.OFF,
) {
    val ink = field.inkOn()
    val dim = ink.secondary(field)
    val haptics = state.settings.hapticsEnabled
    PlayingLayout(
        cover =
            if (showCover) {
                {
                    PlayerCover(
                        state = state,
                        player = player,
                        steps = steps,
                        hidden = coverHidden,
                        onPlaced = onCoverPlaced,
                        atmospherePalette = atmospherePalette,
                        turntable = turntable,
                        sheetProgress = sheetProgress,
                        onLongPress = onCoverLongPress,
                        onRequestSkip = onRequestSkip,
                        visualizerEngine = visualizerEngine,
                        visualizerStyle = visualizerStyle,
                    )
                }
            } else {
                null
            },
        title = {
            Column(modifier = Modifier.revealStep(sheetProgress, 0.34f, 0.78f, riseDp = 20f)) {
                TrackTitle(state, ink, dim, onOpenArtist)
                if (
                    visualizerEngine != null &&
                        (visualizerStyle == VisualizerStyle.VU_BARS || visualizerStyle == VisualizerStyle.TAPE_SCOPE)
                ) {
                    val palette = atmospherePalette ?: rememberAtmospherePalette(state.cover, fallback = field)
                    val vizAccent =
                        if (LocalCoverPalette.current.active) LocalCoverPalette.current.highlight else LocalAccent.current.highlight
                    HiFiVisualizerStrip(
                        style = visualizerStyle,
                        engine = visualizerEngine,
                        accent = vizAccent,
                        secondary = palette.secondary,
                        ink = ink,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        seek = {
            Box(modifier = Modifier.revealStep(sheetProgress, 0.44f, 0.86f, riseDp = 28f)) {
                SeekRow(state, player, field, ink, dim, onSeekBarPlaced = onSeekBarPlaced)
            }
        },
        transport = {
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
                Transport(
                    player,
                    steps,
                    field,
                    ink,
                    haptics = haptics,
                    albumMode = state.settings.albumMode,
                    onRequestSkip = onRequestSkip,
                    onShuffleLocked = actions::notifyShuffleLocked,
                    onPlayButtonPlaced = onPlayButtonPlaced,
                )
            }
        },
        extras = {
            Column(modifier = Modifier.revealStep(sheetProgress, 0.60f, 0.98f, riseDp = 40f)) {
                Extras(state, player, field, ink, actions, onOpenQueue)
                SkipGuardBar(
                    armed = armedSkip,
                    onConfirm = onConfirmArmedSkip,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Notice(error = state.error, notice = state.notice)
            }
        },
        maxCover = PlayerDimens.MaxCover,
        modifier = Modifier.fillMaxSize().padding(horizontal = Margin),
    )
}

/** Smoothly reveals an expanded-player control block along a staggered sheet progress window. */
internal fun Modifier.revealStep(
    progress: () -> Float,
    start: Float,
    end: Float,
    riseDp: Float,
    startScale: Float = 1f,
): Modifier = graphicsLayer {
    val t = transitionSegment(progress(), start, end)
    alpha = t
    translationY = riseDp.dp.toPx() * (1f - t)
    if (startScale != 1f) {
        val s = startScale + (1f - startScale) * t
        scaleX = s
        scaleY = s
    }
}

/**
 * The largest square cover that fits, shrinking while paused; [onPlaced] reports where it lands.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun PlayerCover(
    state: NowPlayingUiState,
    player: Player,
    steps: SeekSteps,
    hidden: Boolean,
    onPlaced: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
    atmospherePalette: AtmospherePalette? = null,
    turntable: TurntableState = rememberTurntableState(playing = rememberIsPlaying(player), active = false),
    sheetProgress: () -> Float = { 1f },
    onLongPress: () -> Unit = {},
    onRequestSkip: ((GuardedSkip) -> Unit)? = null,
    visualizerEngine: AudioVisualizerEngine? = null,
    visualizerStyle: VisualizerStyle = VisualizerStyle.OFF,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val haptics = state.settings.hapticsEnabled
    val swipeEnabled = state.settings.coverSwipeSkip
    val doubleTapEnabled = state.settings.coverDoubleTapSeek
    val longPressAction = state.settings.coverLongPress
    val paused = rememberPlayPauseButtonState(player).showPlay
    val stepMs by steps.stepMs.collectAsStateWithLifecycle(null)
    val scale by
        animateFloatAsState(
            targetValue = if (paused) PAUSED_COVER_SCALE else 1f,
            animationSpec = SurfaceSpring,
            label = "coverScale",
        )
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragX by
        animateFloatAsState(
            targetValue = dragOffsetPx,
            animationSpec = SurfaceSpring,
            label = "coverSwipeX",
        )
    var seekFlash by remember { mutableStateOf<Int?>(null) }
    var seekFlashSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekFlashSeq) {
        if (seekFlashSeq > 0) {
            delay(SEEK_FLASH_MS)
            seekFlash = null
        }
    }
    val maxDragPx = with(density) { 120.dp.toPx() }
    val swipeThresholdPx = with(density) { 72.dp.toPx() }

    val tapGestureModifier =
        if (doubleTapEnabled || longPressAction != CoverLongPressAction.OFF) {
            Modifier.pointerInput(doubleTapEnabled, longPressAction, haptics, state.durationMs) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        if (!doubleTapEnabled) return@detectTapGestures
                        val forward = offset.x >= size.width / 2f
                        val delta = if (forward) COVER_SEEK_STEP_MS else -COVER_SEEK_STEP_MS
                        val target = seekOffsetTarget(player.currentPosition, state.durationMs, delta)
                        player.seekTo(target)
                        steps.onStep(delta)
                        seekFlash = if (forward) 1 else -1
                        seekFlashSeq++
                        DmtHaptics.tick(view, haptics)
                    },
                    onLongPress = {
                        if (longPressAction == CoverLongPressAction.OFF) return@detectTapGestures
                        DmtHaptics.heavy(view, haptics)
                        onLongPress()
                    },
                )
            }
        } else {
            Modifier
        }

    val swipeGestureModifier =
        if (swipeEnabled) {
            Modifier.pointerInput(swipeEnabled, haptics) {
                var rawDragPx = 0f
                var thresholdActive = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        rawDragPx = 0f
                        thresholdActive = false
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        rawDragPx += dragAmount
                        val nowActive = resolveSwipeDirection(rawDragPx, swipeThresholdPx) != null
                        if (nowActive && !thresholdActive) {
                            DmtHaptics.thresholdActivate(view, haptics)
                        } else if (!nowActive && thresholdActive) {
                            DmtHaptics.thresholdDeactivate(view, haptics)
                        }
                        thresholdActive = nowActive
                        dragOffsetPx =
                            (rawDragPx * COVER_DRAG_DAMPING).coerceIn(-maxDragPx, maxDragPx)
                    },
                    onDragEnd = {
                        when (resolveSwipeDirection(rawDragPx, swipeThresholdPx)) {
                            SwipeDirection.NEXT ->
                                if (onRequestSkip != null) {
                                    onRequestSkip(GuardedSkip.NEXT)
                                } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)) {
                                    player.seekToNext()
                                    DmtHaptics.click(view, haptics)
                                }

                            SwipeDirection.PREVIOUS ->
                                if (onRequestSkip != null) {
                                    onRequestSkip(GuardedSkip.PREVIOUS)
                                } else if (player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)) {
                                    player.seekToPrevious()
                                    DmtHaptics.click(view, haptics)
                                }

                            null -> Unit
                        }
                        thresholdActive = false
                        dragOffsetPx = 0f
                    },
                    onDragCancel = {
                        thresholdActive = false
                        dragOffsetPx = 0f
                    },
                )
            }
        } else {
            Modifier
        }

    val style = state.settings.playerStyle
    val playing = rememberIsPlaying(player)
    val palette = atmospherePalette ?: rememberAtmospherePalette(state.cover, fallback = Night)
    val overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
        stepMs?.let { step ->
            SeekReadout(player, step, modifier = Modifier.align(Alignment.Center))
        }
        seekFlash?.let { direction ->
            Text(
                text =
                    stringResource(
                        if (direction > 0) {
                            R.string.player_seek_forward_10s
                        } else {
                            R.string.player_seek_back_10s
                        },
                    ),
                style = MaterialTheme.typography.titleMedium,
                color = NightInk,
                modifier =
                    Modifier.align(
                        if (direction > 0) Alignment.CenterEnd else Alignment.CenterStart,
                    )
                        .padding(horizontal = 16.dp)
                        .background(Night)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        val hideFrame = hidden && (style == PlayerStyle.CLASSIC || style == PlayerStyle.VINYL)
        if (visualizerStyle == VisualizerStyle.BASS_HALO && visualizerEngine != null) {
            val haloAccent =
                if (LocalCoverPalette.current.active) LocalCoverPalette.current.highlight else LocalAccent.current.highlight
            BassHaloBackdrop(
                engine = visualizerEngine,
                accent = haloAccent,
                secondary = palette.secondary,
                visibility = { transitionSegment(sheetProgress(), 0.30f, 0.90f) * (if (hideFrame) 0f else 1f) },
                modifier =
                    Modifier.sizeIn(maxWidth = PlayerDimens.MaxCover + 44.dp, maxHeight = PlayerDimens.MaxCover + 44.dp)
                        .aspectRatio(1f),
            )
        }
        val frameModifier =
            Modifier.sizeIn(maxWidth = PlayerDimens.MaxCover, maxHeight = PlayerDimens.MaxCover)
                .aspectRatio(1f)
                .graphicsLayer {
                    alpha = if (hideFrame) 0f else 1f
                    scaleX = scale
                    scaleY = scale
                    translationX = animatedDragX
                    transformOrigin = TransformOrigin.Center
                }
                .then(tapGestureModifier)
                .then(swipeGestureModifier)

        when (style) {
            PlayerStyle.CLASSIC ->
                Box(modifier = frameModifier.onGloballyPositioned(onPlaced)) {
                    Artwork(
                        cover = state.cover,
                        modifier = Modifier.fillMaxSize(),
                    )
                    state.animatedArtUrl?.let { url ->
                        AnimatedCover(
                            url = url,
                            playing = playing,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    overlay()
                }

            PlayerStyle.VINYL ->
                Box(modifier = frameModifier) {
                    VinylCoverFrame(
                        cover = state.cover,
                        animatedArtUrl = state.animatedArtUrl,
                        playing = playing,
                        turntable = turntable,
                        vinylTint = palette.primary,
                        onPlaced = onPlaced,
                        overlay = overlay,
                    )
                }

            PlayerStyle.EDITORIAL ->
                Box(modifier = frameModifier) {
                    val caption =
                        remember(state.track, state.queuePosition, state.tech, state.quality) {
                            buildEditorialCaption(
                                track = state.track,
                                queuePosition = state.queuePosition,
                                tech = state.tech,
                                quality = state.quality,
                            )
                        }
                    EditorialCoverFrame(
                        cover = state.cover,
                        animatedArtUrl = state.animatedArtUrl,
                        playing = playing,
                        caption = caption,
                        onPlaced = onPlaced,
                        artworkHidden = hidden,
                        reveal = { transitionSegment(sheetProgress(), 0.56f, 0.96f) },
                        overlay = overlay,
                    )
                }

            PlayerStyle.ATMOSPHERE ->
                Box(modifier = frameModifier) {
                    AtmosphereCoverFrame(
                        cover = state.cover,
                        animatedArtUrl = state.animatedArtUrl,
                        playing = playing,
                        palette = palette,
                        onPlaced = onPlaced,
                        artworkHidden = hidden,
                        reveal = { transitionSegment(sheetProgress(), 0.35f, 0.92f) },
                        overlay = overlay,
                    )
                }
        }
    }
}

/** Where a hold-to-seek of [stepMs] each repeat has reached. */
@OptIn(UnstableApi::class)
@Composable
private fun SeekReadout(player: Player, stepMs: Long, modifier: Modifier = Modifier) {
    val progress = rememberProgressStateWithTickInterval(player, tickIntervalMs = 1000L)
    Text(
        text = (if (stepMs > 0) "+ " else "− ") + progress.currentPositionMs.asTime(),
        style = MaterialTheme.typography.titleLarge,
        color = NightInk,
        modifier = modifier.background(Night).padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

/** Title and credit on one line each; a long title scrolls so the layout never shifts. */
@Composable
internal fun TrackTitle(
    state: NowPlayingUiState,
    ink: Color,
    dim: Color,
    onOpenArtist: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedContent(
            targetState = state.title,
            transitionSpec = {
                fadeIn(
                    tween(
                        FADE_MS,
                        delayMillis = FADE_MS / 3,
                    ),
                ) togetherWith fadeOut(tween(FADE_MS / 2))
            },
            label = "title",
        ) { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = ink,
                maxLines = 1,
                modifier =
                    Modifier.fillMaxWidth()
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = PlayerDimens.MARQUEE_DELAY_MS,
                        ),
            )
        }
        Text(
            text =
                state.fault?.asString()
                    ?: listOf(state.artist.asCredit(), state.album)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = dim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier.padding(top = PlayerDimens.LineGap)
                    .pressable(onClick = onOpenArtist, label = state.artist),
        )
    }
}

/** The seek bar with elapsed and remaining time, and the track's tags between them. */
@OptIn(UnstableApi::class)
@Composable
internal fun SeekRow(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    ink: Color,
    dim: Color,
    onSeekBarPlaced: (LayoutCoordinates) -> Unit = {},
) {
    var width by remember { mutableIntStateOf(0) }
    val hold = rememberSeekHold(player, width)
    val clock = rememberProgressStateWithTickInterval(player, tickIntervalMs = 1000L)
    val cue = state.track?.cue == true
    val shown = hold.shownMs(clock.currentPositionMs)

    Column(modifier = Modifier.fillMaxWidth()) {
        val abLoop =
            if (state.abLoop.mediaId == state.nowPlayingId && state.durationMs > 0L) {
                state.abLoop
            } else {
                null
            }
        val abColor = LocalAccent.current.highlight
        val barModifier =
            Modifier.onSizeChanged { width = it.width }
                .onGloballyPositioned(onSeekBarPlaced)
                .drawWithContent {
                    drawContent()
                    if (abLoop != null && abLoop.hasStart) {
                        val dur = state.durationMs.toFloat()
                        val startFrac = (checkNotNull(abLoop.startMs) / dur).coerceIn(0f, 1f)
                        val startX = size.width * startFrac
                        val endFrac = abLoop.endMs?.let { (it / dur).coerceIn(startFrac, 1f) }
                        if (endFrac != null) {
                            val endX = size.width * endFrac
                            drawRect(
                                color = abColor.copy(alpha = 0.22f),
                                topLeft = Offset(startX, size.height * 0.2f),
                                size = Size((endX - startX).coerceAtLeast(2f), size.height * 0.6f),
                            )
                            drawLine(
                                color = abColor,
                                start = Offset(endX, 0f),
                                end = Offset(endX, size.height),
                                strokeWidth = 2.dp.toPx(),
                            )
                        }
                        drawLine(
                            color = abColor,
                            start = Offset(startX, 0f),
                            end = Offset(startX, size.height),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
        if (state.settings.waveformSeekBar && state.waveform != WaveformState.Unavailable) {
            WaveformSeekBar(
                bars = (state.waveform as? WaveformState.Ready)?.bars,
                fraction = { hold.fraction },
                scrubbing = hold.scrubbing,
                ink = ink,
                onScrub = hold::onScrub,
                onSeek = hold::onSeek,
                modifier = barModifier,
            )
        } else {
            SeekBar(
                fraction = { hold.fraction },
                scrubbing = hold.scrubbing,
                ink = ink,
                onScrub = hold::onScrub,
                onSeek = hold::onSeek,
                modifier = barModifier,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = PlayerDimens.LineGap)) {
            Text(
                text = shown.asTime(),
                style = Numerals,
                color = dim,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            TrackTags(
                quality = state.quality,
                cue = cue,
                ink = ink,
                field = field,
                modifier = Modifier.align(Alignment.Center),
            )
            Text(
                text = "−" + (state.durationMs - shown).coerceAtLeast(0).asTime(),
                style = Numerals,
                color = dim,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** Opacity of the ink tint behind the cue tag. */
private const val CUE_TAG_TINT = 0.18f

/** The quality badge and, for a track cut from a cue sheet, a cue tag beside it. */
@Composable
internal fun TrackTags(
    quality: AudioQuality?,
    cue: Boolean,
    ink: Color,
    field: Color,
    modifier: Modifier = Modifier,
) {
    if (quality == null && !cue) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        quality?.let { QualityBadge(it, ink = ink, field = field) }
        if (cue) {
            Tag(
                text = stringResource(R.string.library_cue_tag),
                color = ink,
                field = ink.copy(alpha = CUE_TAG_TINT).compositeOver(field),
            )
        }
    }
}

/** Soft confirmation bar displayed briefly when trying to skip a track in Album Mode. */
@Composable
internal fun SkipGuardBar(
    armed: ArmedSkip?,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = armed?.action,
        transitionSpec = {
            (fadeIn() + slideInVertically { it }) togetherWith
                (fadeOut() + slideOutVertically { it })
        },
        label = "skipGuard",
        modifier = modifier,
    ) { direction ->
        if (direction != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier =
                    Modifier.fillMaxWidth()
                        .background(Surface2)
                        .padding(horizontal = Margin, vertical = 6.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            if (direction == GuardedSkip.NEXT) {
                                R.string.album_mode_skip_next_guard
                            } else {
                                R.string.album_mode_skip_prev_guard
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextLink(
                    label = stringResource(R.string.album_mode_skip_confirm),
                    onClick = onConfirm,
                    color = LocalAccent.current.highlight,
                )
            }
        }
    }
}
