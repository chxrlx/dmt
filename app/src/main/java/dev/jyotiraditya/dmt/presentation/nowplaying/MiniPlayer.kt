package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberNextButtonState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPreviousButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickCount
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.core.common.asString
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.PlayerStyle
import dev.jyotiraditya.dmt.domain.model.asCredit
import dev.jyotiraditya.dmt.domain.model.effectiveLyricPositionMs
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LiveLyricsPreview
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.SweepText
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.liveLyricsPreviewAt
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.trackEnergyAt
import dev.jyotiraditya.dmt.ui.components.Artwork
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.motion.FADE_MS
import dev.jyotiraditya.dmt.ui.motion.PressSpring
import dev.jyotiraditya.dmt.ui.motion.SurfaceSpring
import dev.jyotiraditya.dmt.ui.theme.Danger
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalAccent
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.ui.theme.Surface
import dev.jyotiraditya.dmt.ui.theme.Surface2
import dev.jyotiraditya.dmt.ui.theme.inkOn
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.lyrics.LyricWord
import dev.jyotiraditya.lyrics.Voice
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin

/** The mini player's height, without the navigation bar. */
val MiniPlayerHeight = 88.dp

private val ProgressHeight = 3.dp
private val CoverSize = 68.dp
private val CoverInset = 12.dp
private val MiniSwipeThreshold = 56.dp
private val MiniSwipeMaxVisual = 52.dp
private const val MINI_LYRIC_TICK_MS = 80L
private val SecondaryVoiceColor = Color(0xFF9CC3E0)

internal object MiniPlayerCover {
    /** Where the mini player's cover sits, from the top left of the surface. */
    fun bounds(density: Density): Rect = with(density) {
        val left = CoverInset.toPx()
        val top = (ProgressHeight + (MiniPlayerHeight - ProgressHeight - CoverSize) / 2).toPx()
        Rect(left, top, left + CoverSize.toPx(), top + CoverSize.toPx())
    }
}

/** Semantic subtitle state rendered below the title in the collapsed player bar. */
internal sealed interface MiniSubtitle {
    data class Fault(val text: String) : MiniSubtitle

    data class LiveLyric(
        val text: String,
        val secondaryVoice: Boolean,
        val words: List<LyricWord> = emptyList(),
        val startMs: Long = 0L,
        val endMs: Long = 0L,
    ) : MiniSubtitle

    data class Artist(val text: String) : MiniSubtitle
}

/**
 * Computes the vertical scroll offset inside a 2-line mini lyric viewport so wrapped rap or long
 * verses pan cleanly either by centering the active word's line or tracking [verseProgress].
 */
internal fun miniLyricScrollOffsetPx(
    totalTextHeightPx: Float,
    viewportHeightPx: Float,
    lineTopPx: Float?,
    lineBottomPx: Float?,
    verseProgress: Float,
): Float {
    val maxScroll = (totalTextHeightPx - viewportHeightPx).coerceAtLeast(0f)
    if (maxScroll <= 0.5f) return 0f
    if (lineTopPx != null && lineBottomPx != null) {
        val lineCenter = (lineTopPx + lineBottomPx) / 2f
        return (lineCenter - viewportHeightPx / 2f).coerceIn(0f, maxScroll)
    }
    val p = ((verseProgress - 0.15f) / 0.73f).coerceIn(0f, 1f)
    return maxScroll * p
}

/**
 * Maps a raw horizontal drag on the mini player into a bounded spring-feel offset, resisting
 * harder when [canCommit] is false (e.g., at the start/end of the queue).
 */
internal fun dampedMiniDragPx(
    rawDragPx: Float,
    maxVisualPx: Float,
    canCommit: Boolean,
): Float {
    if (rawDragPx == 0f || maxVisualPx <= 0f) return 0f
    val responsiveness = if (canCommit) 0.72f else 0.24f
    return sign(rawDragPx) * maxVisualPx * (1f - exp(-abs(rawDragPx) * responsiveness / maxVisualPx))
}

/** Adaptive corner radius in dp for the mini player's Play/Pause button. */
internal fun miniPlayCornerDp(playing: Boolean): Float = if (playing) 22f else 13f

/** Chooses the mini-player subtitle: fault first, then live synced lyric, otherwise artist. */
internal fun resolveMiniSubtitle(
    faultText: String?,
    artistText: String,
    livePreview: LiveLyricsPreview?,
    liveLyricsEnabled: Boolean,
): MiniSubtitle {
    if (faultText != null) return MiniSubtitle.Fault(faultText)
    if (liveLyricsEnabled && livePreview != null && livePreview.isSynced) {
        val primary = livePreview.primary
        val verse = primary?.text?.trim().orEmpty()
        if (verse.isNotEmpty() && primary != null) {
            return MiniSubtitle.LiveLyric(
                text = verse,
                secondaryVoice = primary.voice == Voice.SECONDARY || primary.isBacking,
                words = primary.words,
                startMs = primary.startMs,
                endMs = primary.endMs,
            )
        }
    }
    return MiniSubtitle.Artist(artistText)
}

/** The collapsed player: reactive progress, cover/vinyl peek, live lyrics, swipe skip and controls. */
@OptIn(UnstableApi::class)
@Composable
internal fun MiniPlayer(
    state: NowPlayingUiState,
    player: Player,
    field: Color,
    coverHidden: Boolean,
    collapseProgress: () -> Float = { 0f },
    turntable: TurntableState = rememberTurntableState(playing = false, active = false),
    vinylTint: Color = field,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(0) }
    val progress = rememberProgressStateWithTickCount(player, totalTickCount = width)
    val next = rememberNextButtonState(player)
    val previous = rememberPreviousButtonState(player)
    val playing = rememberIsPlaying(player)
    val progressColor = if (field.inkOn() == Ink) LocalAccent.current.highlight else field

    val needTickClock =
        (state.settings.miniLiveLyrics && state.lyrics.lyrics?.synced == true && state.fault == null) ||
            (playing && state.waveform is WaveformState.Ready)
    val tickClock =
        if (needTickClock) {
            rememberProgressStateWithTickInterval(player, tickIntervalMs = MINI_LYRIC_TICK_MS)
        } else {
            null
        }
    val livePositionMs = tickClock?.currentPositionMs ?: 0L
    val lyricsOffsetMs = state.lyrics.offsetMs
    val livePositionState =
        remember(tickClock, lyricsOffsetMs) {
            derivedStateOf {
                effectiveLyricPositionMs(
                    playbackMs = tickClock?.currentPositionMs ?: 0L,
                    offsetMs = lyricsOffsetMs,
                    leadMs = 0L,
                )
            }
        }

    val rawEnergy =
        if (playing && state.waveform is WaveformState.Ready) {
            trackEnergyAt(state.waveform, livePositionMs, state.durationMs)
        } else {
            0.2f
        }
    val smoothEnergy by animateFloatAsState(
        targetValue = rawEnergy,
        animationSpec = tween(160),
        label = "miniEnergy",
    )

    val livePreview by
        remember(
            state.lyrics.lyrics,
            state.settings.miniLiveLyrics,
            state.settings.romanizedLyrics,
            state.settings.lyricsReadingMode,
            state.fault,
            livePositionState,
        ) {
            derivedStateOf {
                if (
                    state.settings.miniLiveLyrics &&
                        state.lyrics.lyrics?.synced == true &&
                        state.fault == null
                ) {
                    liveLyricsPreviewAt(
                        lyrics = state.lyrics.lyrics,
                        positionMs = livePositionState.value,
                        romanized = state.settings.romanizedLyrics,
                        readingMode = state.settings.lyricsReadingMode,
                    )
                } else {
                    null
                }
            }
        }
    val faultText = state.fault?.asString()
    val artistText = state.artist.asCredit()
    val subtitle =
        resolveMiniSubtitle(
            faultText = faultText,
            artistText = artistText,
            livePreview = livePreview,
            liveLyricsEnabled = state.settings.miniLiveLyrics,
        )

    val thresholdPx = with(density) { MiniSwipeThreshold.toPx() }
    val maxVisualPx = with(density) { MiniSwipeMaxVisual.toPx() }
    var rawDragPx by remember { mutableFloatStateOf(0f) }
    var armedDirection by remember { mutableStateOf<SwipeDirection?>(null) }
    var lastSwipeDirection by remember(state.nowPlayingId) { mutableStateOf<SwipeDirection?>(null) }
    val dragVisualOffset = remember { Animatable(0f) }

    val latestSwipeEnabled by rememberUpdatedState(state.settings.miniSwipeSkip)
    val latestHapticsEnabled by rememberUpdatedState(state.settings.hapticsEnabled)
    val latestCanNext by rememberUpdatedState(next.isEnabled)
    val latestCanPrev by rememberUpdatedState(previous.isEnabled)
    val latestCollapse by rememberUpdatedState(collapseProgress)

    val isVinyl = state.settings.playerStyle == PlayerStyle.VINYL
    val textStartPadding by
        animateDpAsState(
            targetValue = if (isVinyl) 12.dp + 14.dp * turntable.playPull else 12.dp,
            label = "miniTextStart",
        )
    val contentExitModifier =
        Modifier.graphicsLayer {
            val exit = transitionSegment(collapseProgress(), 0f, 0.34f)
            alpha = 1f - exit
            translationY = -12.dp.toPx() * exit
            val scale = 1f - 0.03f * exit
            scaleX = scale
            scaleY = scale
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .drawBehind {
                    val exit = 1f - transitionSegment(collapseProgress(), 0f, 0.22f)
                    if (exit <= 0.001f) return@drawBehind
                    val sheenBoost = (if (playing) 1f else 0.45f) * exit
                    drawRect(
                        brush =
                            Brush.horizontalGradient(
                                0f to field.copy(alpha = 0.12f * sheenBoost),
                                0.55f to field.copy(alpha = 0.05f * sheenBoost),
                                1f to Color.Transparent,
                            ),
                    )
                }.navigationBarsPadding(),
    ) {
        MiniReactiveProgressBar(
            fraction = { progress.currentPositionProgress },
            energy = { smoothEnergy },
            color = progressColor,
            playing = playing,
            height = ProgressHeight,
            modifier =
                Modifier.onSizeChanged { width = it.width }
                    .graphicsLayer { alpha = 1f - transitionSegment(collapseProgress(), 0f, 0.16f) },
        )
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(MiniPlayerHeight - ProgressHeight)
                    .pointerInput(state.settings.miniSwipeSkip, state.nowPlayingId) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                if (!latestSwipeEnabled || latestCollapse() >= 0.05f) return@detectHorizontalDragGestures
                                rawDragPx = 0f
                                armedDirection = null
                                scope.launch { dragVisualOffset.stop() }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                if (!latestSwipeEnabled || latestCollapse() >= 0.05f) return@detectHorizontalDragGestures
                                rawDragPx += dragAmount
                                val visualDir =
                                    when {
                                        rawDragPx < 0f -> SwipeDirection.NEXT
                                        rawDragPx > 0f -> SwipeDirection.PREVIOUS
                                        else -> null
                                    }
                                val canCommit =
                                    when (visualDir) {
                                        SwipeDirection.NEXT -> latestCanNext
                                        SwipeDirection.PREVIOUS -> latestCanPrev
                                        null -> false
                                    }
                                val nextArmed =
                                    resolveSwipeDirection(rawDragPx, thresholdPx)?.takeIf { canCommit }
                                if (nextArmed != null && armedDirection == null) {
                                    DmtHaptics.thresholdActivate(view, latestHapticsEnabled)
                                } else if (nextArmed == null && armedDirection != null) {
                                    DmtHaptics.thresholdDeactivate(view, latestHapticsEnabled)
                                }
                                armedDirection = nextArmed
                                val visual = dampedMiniDragPx(rawDragPx, maxVisualPx, canCommit)
                                scope.launch { dragVisualOffset.snapTo(visual) }
                            },
                            onDragEnd = {
                                val commit = armedDirection
                                rawDragPx = 0f
                                armedDirection = null
                                scope.launch { dragVisualOffset.animateTo(0f, SurfaceSpring) }
                                if (commit != null) {
                                    lastSwipeDirection = commit
                                    DmtHaptics.detent(view, latestHapticsEnabled)
                                    when (commit) {
                                        SwipeDirection.NEXT -> next.onClick()
                                        SwipeDirection.PREVIOUS -> previous.onClick()
                                    }
                                }
                            },
                            onDragCancel = {
                                rawDragPx = 0f
                                armedDirection = null
                                scope.launch { dragVisualOffset.animateTo(0f, SurfaceSpring) }
                            },
                        )
                    },
        ) {
            if (rawDragPx > 6f) {
                val ratio = (rawDragPx / thresholdPx).coerceIn(0f, 1f)
                val armed = armedDirection == SwipeDirection.PREVIOUS
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier =
                        Modifier.align(Alignment.CenterStart)
                            .padding(start = 14.dp)
                            .graphicsLayer {
                                alpha = ratio * (1f - transitionSegment(collapseProgress(), 0f, 0.2f))
                                val s = 0.78f + 0.28f * ratio
                                scaleX = s
                                scaleY = s
                            },
                ) {
                    DmtIcon(
                        icon = DmtIcons.Prev,
                        tint = if (armed) progressColor else Muted,
                        size = 20.dp,
                    )
                }
            } else if (rawDragPx < -6f) {
                val ratio = (-rawDragPx / thresholdPx).coerceIn(0f, 1f)
                val armed = armedDirection == SwipeDirection.NEXT
                Box(
                    contentAlignment = Alignment.CenterEnd,
                    modifier =
                        Modifier.align(Alignment.CenterEnd)
                            .padding(end = 14.dp)
                            .graphicsLayer {
                                alpha = ratio * (1f - transitionSegment(collapseProgress(), 0f, 0.2f))
                                val s = 0.78f + 0.28f * ratio
                                scaleX = s
                                scaleY = s
                            },
                ) {
                    DmtIcon(
                        icon = DmtIcons.Next,
                        tint = if (armed) progressColor else Muted,
                        size = 20.dp,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.fillMaxSize()
                        .padding(start = CoverInset, end = 10.dp)
                        .graphicsLayer { translationX = dragVisualOffset.value },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(CoverSize),
                ) {
                    if (isVinyl) {
                        val discSize = CoverSize * (VINYL_DISC_RATIO / VINYL_SLEEVE_RATIO)
                        VinylDisc(
                            cover = state.cover,
                            angle = turntable.angle,
                            tint = vinylTint,
                            modifier =
                                Modifier.size(discSize).graphicsLayer {
                                    alpha = if (coverHidden) 0f else 1f
                                    val peekOffset =
                                        CoverSize.toPx() *
                                            (VINYL_PULL_TRAVEL_RATIO / VINYL_SLEEVE_RATIO) *
                                            MINI_VINYL_PEEK_RATIO *
                                            turntable.playPull
                                    translationX = peekOffset + dragVisualOffset.value * 0.14f
                                },
                        )
                    }
                    Artwork(
                        cover = state.cover,
                        modifier =
                            Modifier.fillMaxSize().graphicsLayer {
                                alpha = if (coverHidden) 0f else 1f
                                if (isVinyl) shadowElevation = 6.dp.toPx()
                            },
                    )
                }
                Column(
                    modifier =
                        Modifier.weight(1f)
                            .clipToBounds()
                            .then(contentExitModifier)
                            .padding(start = textStartPadding, end = 10.dp),
                ) {
                    AnimatedContent(
                        targetState = state.title,
                        transitionSpec = {
                            val dir = lastSwipeDirection
                            if (dir != null) {
                                val sign = if (dir == SwipeDirection.NEXT) 1 else -1
                                (fadeIn(tween(FADE_MS)) +
                                    slideInHorizontally(tween(FADE_MS)) { it / 5 * sign }) togetherWith
                                    (fadeOut(tween(FADE_MS / 2)) +
                                        slideOutHorizontally(tween(FADE_MS / 2)) { -it / 6 * sign })
                            } else {
                                fadeIn(tween(FADE_MS)) togetherWith fadeOut(tween(FADE_MS / 2))
                            }
                        },
                        label = "miniTitle",
                        modifier = Modifier.fillMaxWidth(),
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                            maxLines = 1,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = PlayerDimens.MARQUEE_DELAY_MS,
                                    ),
                        )
                    }
                    AnimatedContent(
                        targetState = subtitle,
                        transitionSpec = {
                            if (targetState is MiniSubtitle.LiveLyric) {
                                (fadeIn(tween(180)) +
                                    slideInVertically(tween(200)) { it / 3 }) togetherWith
                                    (fadeOut(tween(110)) +
                                        slideOutVertically(tween(130)) { -it / 4 })
                            } else {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                            }
                        },
                        label = "miniSubtitle",
                        modifier = Modifier.fillMaxWidth(),
                    ) { current ->
                        when (current) {
                            is MiniSubtitle.Fault ->
                                Text(
                                    text = current.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Danger,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                            is MiniSubtitle.LiveLyric -> {
                                val accentTint =
                                    if (current.secondaryVoice && state.settings.singerColors) {
                                        SecondaryVoiceColor
                                    } else {
                                        progressColor
                                    }
                                val sungColor =
                                    if (current.secondaryVoice && state.settings.singerColors) {
                                        SecondaryVoiceColor
                                    } else {
                                        Ink.copy(alpha = 0.94f)
                                    }
                                MiniLiveLyricViewport(
                                    lyric = current,
                                    position = livePositionState,
                                    accentTint = accentTint,
                                    sungColor = sungColor,
                                )
                            }

                            is MiniSubtitle.Artist ->
                                Text(
                                    text = current.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                        }
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = contentExitModifier.padding(start = 2.dp, end = 2.dp),
                ) {
                    MiniAnimatedPlayButton(
                        player = player,
                        accent = progressColor,
                        energy = { smoothEnergy },
                        hapticsEnabled = state.settings.hapticsEnabled,
                    )
                }
            }
        }
    }
}

/**
 * 2-line wrapped live-lyric viewport for the mini player that tracks the active word (or verse
 * progress) vertically so fast/long rap verses stay readable inside the collapsed bar.
 */
@Composable
private fun MiniLiveLyricViewport(
    lyric: MiniSubtitle.LiveLyric,
    position: State<Long>,
    accentTint: Color,
    sungColor: Color,
) {
    var textLayout by remember(lyric.text, lyric.startMs) { mutableStateOf<TextLayoutResult?>(null) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }

    val targetScrollPx by
        remember(lyric, textLayout, viewportHeightPx) {
            derivedStateOf {
                val layout = textLayout ?: return@derivedStateOf 0f
                val totalHeight = layout.size.height.toFloat()
                val pos = position.value
                var lineTop: Float? = null
                var lineBottom: Float? = null
                if (lyric.words.isNotEmpty() && lyric.text.isNotEmpty()) {
                    val activeWord = lyric.words.lastOrNull { pos >= it.startMs } ?: lyric.words.first()
                    val charIndex = activeWord.start.coerceIn(0, lyric.text.lastIndex)
                    val lineIndex = layout.getLineForOffset(charIndex)
                    lineTop = layout.getLineTop(lineIndex)
                    lineBottom = layout.getLineBottom(lineIndex)
                }
                val verseProgress =
                    if (lyric.endMs > lyric.startMs) {
                        ((pos - lyric.startMs).toFloat() / (lyric.endMs - lyric.startMs).toFloat())
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                miniLyricScrollOffsetPx(
                    totalTextHeightPx = totalHeight,
                    viewportHeightPx = viewportHeightPx,
                    lineTopPx = lineTop,
                    lineBottomPx = lineBottom,
                    verseProgress = verseProgress,
                )
            }
        }

    val scrollPx by animateFloatAsState(
        targetValue = targetScrollPx,
        animationSpec = tween(160),
        label = "miniLyricScroll",
    )

    val compactStyle =
        MaterialTheme.typography.bodyMedium.copy(
            fontSize = 12.5.sp,
            lineHeight = 15.5.sp,
        )
    val unsungColor = remember(sungColor) { sungColor.copy(alpha = 0.34f).compositeOver(Surface) }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth(),
    ) {
        DmtIcon(
            icon = DmtIcons.SyncWave,
            tint = accentTint,
            size = 12.dp,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.width(5.dp))
        Box(
            contentAlignment = Alignment.TopStart,
            modifier =
                Modifier.weight(1f)
                    .heightIn(max = 32.dp)
                    .clipToBounds()
                    .onSizeChanged { viewportHeightPx = it.height.toFloat() },
        ) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .wrapContentHeight(align = Alignment.Top, unbounded = true)
                        .graphicsLayer { translationY = -scrollPx },
            ) {
                key(lyric.text, lyric.startMs) {
                    if (lyric.words.isNotEmpty()) {
                        SweepText(
                            text = lyric.text,
                            words = lyric.words,
                            position = position,
                            style = compactStyle,
                            sung = sungColor,
                            unsung = unsungColor,
                            motion = LyricsMotionStyle.CLASSIC,
                            accent = accentTint,
                            onTextLayout = { textLayout = it },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        BasicText(
                            text = lyric.text,
                            style = compactStyle.copy(color = sungColor),
                            onTextLayout = { textLayout = it },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/** Tactile morphing Play/Pause control with energy halo, ripple pulse and geometric glyph morph. */
@OptIn(UnstableApi::class)
@Composable
private fun MiniAnimatedPlayButton(
    player: Player,
    accent: Color,
    energy: () -> Float,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = rememberPlayPauseButtonState(player)
    val playing = !state.showPlay
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = PressSpring,
        label = "miniPlayPress",
    )
    val corner by animateDpAsState(
        targetValue = miniPlayCornerDp(playing).dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
        label = "miniPlayCorner",
    )
    val morph by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
        label = "miniPlayMorph",
    )
    val containerColor by animateColorAsState(
        targetValue = if (playing) accent else Surface2,
        animationSpec = tween(220),
        label = "miniPlayFill",
    )
    val glyphColor by animateColorAsState(
        targetValue = if (playing) accent.inkOn() else Ink,
        animationSpec = tween(220),
        label = "miniPlayGlyph",
    )
    val borderColor by animateColorAsState(
        targetValue = if (playing) Color.Transparent else Ink.copy(alpha = 0.18f),
        animationSpec = tween(220),
        label = "miniPlayBorder",
    )

    val shockwave = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (!initialized) {
            initialized = true
        } else {
            shockwave.snapTo(0f)
            shockwave.animateTo(1f, tween(380))
        }
    }

    val shape = RoundedCornerShape(corner)
    val label =
        stringResource(if (state.showPlay) R.string.player_play else R.string.player_pause)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(56.dp),
    ) {
        Canvas(modifier = Modifier.size(54.dp)) {
            val e = energy().coerceIn(0f, 1f)
            if (playing) {
                val baseRadius = size.minDimension * (0.41f + 0.045f * e)
                drawCircle(
                    color = accent.copy(alpha = 0.24f + 0.22f * e),
                    radius = baseRadius,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            val wave = shockwave.value
            if (wave < 0.99f) {
                val waveRadius = size.minDimension * (0.36f + 0.14f * wave)
                drawCircle(
                    color = accent.copy(alpha = (1f - wave) * 0.55f),
                    radius = waveRadius,
                    style = Stroke(width = 2.dp.toPx() * (1f - wave * 0.5f)),
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(44.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clip(shape)
                    .background(containerColor, shape)
                    .border(1.dp, borderColor, shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = state.isEnabled,
                        role = Role.Button,
                        onClickLabel = label,
                    ) {
                        DmtHaptics.detent(view, hapticsEnabled)
                        state.onClick()
                    },
        ) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val m = morph.coerceIn(0f, 1f)
                val (leftVerts, rightVerts) = playPauseMorphPolygons(m)
                val arc = sin(m * PI).toFloat()
                val punch = 1f + 0.08f * arc
                val twistDeg = 16f * arc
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
                rotate(degrees = twistDeg, pivot = Offset(cx, cy)) {
                    drawPath(leftPath, color = glyphColor)
                    drawPath(rightPath, color = glyphColor)
                    val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    drawPath(leftPath, color = glyphColor, style = stroke)
                    drawPath(rightPath, color = glyphColor, style = stroke)
                }
            }
        }
    }
}

/** Reactive top progress strip tinted by artwork palette and subtly pulsed by track energy. */
@Composable
private fun MiniReactiveProgressBar(
    fraction: () -> Float,
    energy: () -> Float,
    color: Color,
    playing: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        drawRect(Surface2)
        val clamped = fraction().coerceIn(0f, 1f)
        if (clamped <= 0f) return@Canvas
        val e = energy().coerceIn(0f, 1f)
        val fillWidth = size.width * clamped
        val headColor = lerp(color, Color.White, 0.20f + 0.28f * e)
        drawRect(
            brush =
                Brush.horizontalGradient(
                    0f to color.copy(alpha = 0.82f),
                    1f to headColor,
                    startX = 0f,
                    endX = fillWidth.coerceAtLeast(1f),
                ),
            size = Size(fillWidth, size.height),
        )
        if (playing && clamped in 0.005f..0.997f) {
            val pulseRadius = size.height * (0.72f + 0.45f * e)
            drawCircle(
                color = headColor.copy(alpha = 0.55f + 0.35f * e),
                radius = pulseRadius,
                center = Offset(fillWidth, size.height / 2f),
            )
        }
    }
}
