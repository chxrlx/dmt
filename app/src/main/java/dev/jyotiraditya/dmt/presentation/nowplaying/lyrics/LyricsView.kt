package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jyotiraditya.dmt.domain.model.AbLoopState
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.domain.model.LyricsReadingMode
import dev.jyotiraditya.dmt.domain.model.isLyricLineInAbLoop
import dev.jyotiraditya.dmt.domain.model.playbackMsForLyricMs
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.util.lingering
import dev.jyotiraditya.lyrics.LyricLine
import dev.jyotiraditya.lyrics.Lyrics
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlin.time.Duration.Companion.milliseconds

/** How long auto-scroll stays paused after the user scrolls by hand. */
private const val HAND_SCROLL_HOLD_MS = 3500L

/** Where the active line sits, as a fraction of the view height from the top. */
private const val ACTIVE_LINE_AT = 0.3f

/** Lyrics that scroll with playback and light each word as it is sung; tap a line to seek. */
@Composable
internal fun LyricsView(
    lyrics: Lyrics,
    trackId: String?,
    position: State<Long>,
    durationMs: Long,
    romanized: Boolean,
    colors: LyricColors,
    captureMode: Boolean,
    savedVerses: Set<String>,
    onSeek: (Float) -> Unit,
    onSelectVerse: (LyricLine) -> Unit,
    modifier: Modifier = Modifier,
    offsetMs: Long = 0L,
    abLoop: AbLoopState = AbLoopState(),
    mediaId: String? = null,
    stanzaLoopActive: Boolean = false,
    onStartStanzaLoop: ((Int) -> Unit)? = null,
    onExtendStanzaLoop: ((Int) -> Unit)? = null,
    readingMode: LyricsReadingMode = LyricsReadingMode.BILINGUAL,
    motion: LyricsMotionStyle = LyricsMotionStyle.CLASSIC,
    accent: Color = LocalCoverPalette.current.highlight,
    energy: () -> Float = { 0.5f },
) {
    val listState = rememberLazyListState()
    val activeIndex by
        remember(lyrics, position) {
            derivedStateOf { if (lyrics.synced) lyrics.lines.indexAt(position.value) else -1 }
        }

    val handHeld by
        remember(listState) {
            listState.interactionSource.interactions
                .filterIsInstance<DragInteraction.Start>()
                .lingering(HAND_SCROLL_HOLD_MS.milliseconds)
                .map { it != null }
        }
            .collectAsStateWithLifecycle(false)
    LaunchedEffect(trackId) { listState.scrollToItem(0) }
    LaunchedEffect(lyrics, listState) {
        snapshotFlow { if (handHeld) -1 else activeIndex }
            .collect { index ->
                if (index < 0) return@collect
                val viewport = listState.layoutInfo.viewportSize.height
                listState.animateScrollToItem(
                    index,
                    scrollOffset = -(viewport * ACTIVE_LINE_AT).toInt(),
                )
            }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 32.dp, bottom = 360.dp),
        modifier = modifier.fadingEdges(listState),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val seekable = lyrics.synced && durationMs > 0 && line.startMs >= 0
            val saved = line.text.trim().lowercase() in savedVerses
            val inLoop =
                isLyricLineInAbLoop(
                    lines = lyrics.lines,
                    index = index,
                    abLoop = abLoop,
                    mediaId = mediaId,
                    offsetMs = offsetMs,
                    durationMs = durationMs,
                )
            LyricLineView(
                line = line,
                position = position,
                synced = lyrics.synced,
                romanized = romanized,
                colors = colors,
                saved = saved,
                inLoop = inLoop,
                onSeek =
                    when {
                        line.interlude -> null
                        captureMode || !seekable -> { { onSelectVerse(line) } }
                        stanzaLoopActive && onExtendStanzaLoop != null -> {
                            { onExtendStanzaLoop(index) }
                        }
                        else -> {
                            {
                                val targetMs = playbackMsForLyricMs(line.startMs, offsetMs, durationMs)
                                onSeek((targetMs.toFloat() / durationMs).coerceIn(0f, 1f))
                            }
                        }
                    },
                onSelectVerse =
                    when {
                        line.interlude -> null
                        !captureMode && seekable && onStartStanzaLoop != null -> {
                            { onStartStanzaLoop(index) }
                        }
                        else -> { { onSelectVerse(line) } }
                    },
                readingMode = readingMode,
                motion = motion,
                accent = accent,
                energy = energy,
            )
        }
    }
}

private const val TOP_FADE = 0.08f
private const val BOTTOM_FADE = 0.16f

/** Fades the list out towards an edge while there is more to scroll to beyond it. */
@Composable
private fun Modifier.fadingEdges(state: LazyListState): Modifier {
    val top = animateFloatAsState(if (state.canScrollBackward) 1f else 0f, label = "topFade")
    val bottom = animateFloatAsState(if (state.canScrollForward) 1f else 0f, label = "bottomFade")
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        drawRect(
            brush =
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 1f - top.value),
                    TOP_FADE to Color.Black,
                    1f - BOTTOM_FADE to Color.Black,
                    1f to Color.Black.copy(alpha = 1f - bottom.value),
                ),
            blendMode = BlendMode.DstIn,
        )
    }
}
