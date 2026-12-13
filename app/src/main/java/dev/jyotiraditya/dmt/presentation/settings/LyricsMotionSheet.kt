package dev.jyotiraditya.dmt.presentation.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jyotiraditya.dmt.R
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.LocalResolvedAmbientScene
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.SweepText
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.resolveEffectiveLyricsMotion
import dev.jyotiraditya.dmt.ui.components.DmtIcon
import dev.jyotiraditya.dmt.ui.components.DmtSheet
import dev.jyotiraditya.dmt.ui.components.SheetHeader
import dev.jyotiraditya.dmt.ui.components.pressable
import dev.jyotiraditya.dmt.ui.icons.DmtIcons
import dev.jyotiraditya.dmt.ui.theme.Ink
import dev.jyotiraditya.dmt.ui.theme.LocalCoverPalette
import dev.jyotiraditya.dmt.ui.theme.Margin
import dev.jyotiraditya.dmt.ui.theme.Muted
import dev.jyotiraditya.dmt.util.DmtHaptics
import dev.jyotiraditya.dmt.util.LocalHapticsEnabled
import dev.jyotiraditya.lyrics.LyricWord

internal const val MOTION_PREVIEW_CYCLE_MS = 2400L
private const val PREVIEW_WINDOW_START_MS = 240L
private const val PREVIEW_WINDOW_END_MS = 1860L

private val SCENE_PREVIEW_CYCLE =
    listOf(
        LyricsMotionStyle.SHINKAI_GLOW,
        LyricsMotionStyle.NEON_SURGE,
        LyricsMotionStyle.PRISM_GLITCH,
        LyricsMotionStyle.ECHO_TRAIL,
    )

private val PREVIEW_PILL_SHAPE = RoundedCornerShape(10.dp)
private val PREVIEW_PILL_BG = Color(0xFF0A0B0F)

/** Distributes each non-whitespace word of [sampleText] inside `[240ms, 1860ms]` for live loop previews. */
internal fun buildMotionPreviewWords(sampleText: String): List<LyricWord> {
    val spans = mutableListOf<IntRange>()
    var i = 0
    while (i < sampleText.length) {
        while (i < sampleText.length && sampleText[i].isWhitespace()) i++
        if (i >= sampleText.length) break
        val start = i
        while (i < sampleText.length && !sampleText[i].isWhitespace()) i++
        spans += start until i
    }
    if (spans.isEmpty()) return emptyList()
    val window = PREVIEW_WINDOW_END_MS - PREVIEW_WINDOW_START_MS
    val count = spans.size.toLong()
    return spans.mapIndexed { index, range ->
        val startMs = PREVIEW_WINDOW_START_MS + (index * window) / count
        val endMs = maxOf(startMs + 1L, PREVIEW_WINDOW_START_MS + ((index + 1L) * window) / count)
        LyricWord(
            startMs = startMs,
            endMs = endMs,
            start = range.first,
            end = range.last + 1,
            background = false,
        )
    }
}

/** Resolves the concrete effect rendered inside the [style] preview pill for loop [loopIndex]. */
internal fun previewMotionForLoop(
    style: LyricsMotionStyle,
    activeScene: AmbientScene?,
    loopIndex: Int,
): LyricsMotionStyle {
    if (style != LyricsMotionStyle.SCENE_SYNC) return style
    if (activeScene != null && activeScene != AmbientScene.NONE && activeScene != AmbientScene.AUTO) {
        return resolveEffectiveLyricsMotion(LyricsMotionStyle.SCENE_SYNC, activeScene)
    }
    return SCENE_PREVIEW_CYCLE[Math.floorMod(loopIndex, SCENE_PREVIEW_CYCLE.size)]
}

/** Deterministic 3D X-tilt curve for [LyricsMotionStyle.STAGE_FLIP] preview loops. */
internal fun stageFlipPreviewRotationX(positionMs: Long): Float {
    val p = Math.floorMod(positionMs, MOTION_PREVIEW_CYCLE_MS)
    fun smoothstep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }
    return when {
        p < 200L -> 22f
        p < 520L -> 22f * (1f - smoothstep((p - 200L) / 320f))
        p <= 1860L -> 0f
        p < 2180L -> -14f * smoothstep((p - 1860L) / 320f)
        else -> -14f + 36f * smoothstep((p - 2180L) / 220f)
    }
}

@get:StringRes
internal val LyricsMotionStyle.label: Int
    get() =
        when (this) {
            LyricsMotionStyle.KINETIC_BOUNCE -> R.string.lyrics_motion_kinetic_bounce
            LyricsMotionStyle.SHINKAI_GLOW -> R.string.lyrics_motion_shinkai_glow
            LyricsMotionStyle.CUT_IMPACT -> R.string.lyrics_motion_cut_impact
            LyricsMotionStyle.WAVE_DRIFT -> R.string.lyrics_motion_wave_drift
            LyricsMotionStyle.CINEMA_FOCUS -> R.string.lyrics_motion_cinema_focus
            LyricsMotionStyle.PRISM_GLITCH -> R.string.lyrics_motion_prism_glitch
            LyricsMotionStyle.NEON_SURGE -> R.string.lyrics_motion_neon_surge
            LyricsMotionStyle.ECHO_TRAIL -> R.string.lyrics_motion_echo_trail
            LyricsMotionStyle.INK_BRUSH -> R.string.lyrics_motion_ink_brush
            LyricsMotionStyle.STAGE_FLIP -> R.string.lyrics_motion_stage_flip
            LyricsMotionStyle.TYPE_PULSE -> R.string.lyrics_motion_type_pulse
            LyricsMotionStyle.GRAVITY_DROP -> R.string.lyrics_motion_gravity_drop
            LyricsMotionStyle.SCENE_SYNC -> R.string.lyrics_motion_scene_sync
            LyricsMotionStyle.CLASSIC -> R.string.lyrics_motion_classic
        }

@get:StringRes
private val LyricsMotionStyle.hint: Int
    get() =
        when (this) {
            LyricsMotionStyle.KINETIC_BOUNCE -> R.string.lyrics_motion_kinetic_bounce_hint
            LyricsMotionStyle.SHINKAI_GLOW -> R.string.lyrics_motion_shinkai_glow_hint
            LyricsMotionStyle.CUT_IMPACT -> R.string.lyrics_motion_cut_impact_hint
            LyricsMotionStyle.WAVE_DRIFT -> R.string.lyrics_motion_wave_drift_hint
            LyricsMotionStyle.CINEMA_FOCUS -> R.string.lyrics_motion_cinema_focus_hint
            LyricsMotionStyle.PRISM_GLITCH -> R.string.lyrics_motion_prism_glitch_hint
            LyricsMotionStyle.NEON_SURGE -> R.string.lyrics_motion_neon_surge_hint
            LyricsMotionStyle.ECHO_TRAIL -> R.string.lyrics_motion_echo_trail_hint
            LyricsMotionStyle.INK_BRUSH -> R.string.lyrics_motion_ink_brush_hint
            LyricsMotionStyle.STAGE_FLIP -> R.string.lyrics_motion_stage_flip_hint
            LyricsMotionStyle.TYPE_PULSE -> R.string.lyrics_motion_type_pulse_hint
            LyricsMotionStyle.GRAVITY_DROP -> R.string.lyrics_motion_gravity_drop_hint
            LyricsMotionStyle.SCENE_SYNC -> R.string.lyrics_motion_scene_sync_hint
            LyricsMotionStyle.CLASSIC -> R.string.lyrics_motion_classic_hint
        }

/** Sheet for selecting the anime-opening-inspired kinetic lyrics animation style. */
@Composable
internal fun LyricsMotionSheet(
    current: LyricsMotionStyle,
    onPick: (LyricsMotionStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = LocalView.current
    val haptics = LocalHapticsEnabled.current
    val previewAccent = LocalCoverPalette.current.highlight
    val activeScene = LocalResolvedAmbientScene.current
    val sampleText = stringResource(R.string.lyrics_motion_preview_sample)
    val sampleWords = remember(sampleText) { buildMotionPreviewWords(sampleText) }

    val previewPos = remember { mutableLongStateOf(0L) }
    val previewLoopIndex = remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val startNs = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val elapsedMs = ((now - startNs) / 1_000_000L).coerceAtLeast(0L)
                previewPos.longValue = elapsedMs % MOTION_PREVIEW_CYCLE_MS
                val cycle = (elapsedMs / MOTION_PREVIEW_CYCLE_MS).toInt()
                if (previewLoopIndex.intValue != cycle) {
                    previewLoopIndex.intValue = cycle
                }
            }
        }
    }

    val options =
        listOf(
            LyricsMotionStyle.SCENE_SYNC,
            LyricsMotionStyle.KINETIC_BOUNCE,
            LyricsMotionStyle.SHINKAI_GLOW,
            LyricsMotionStyle.CUT_IMPACT,
            LyricsMotionStyle.WAVE_DRIFT,
            LyricsMotionStyle.CINEMA_FOCUS,
            LyricsMotionStyle.PRISM_GLITCH,
            LyricsMotionStyle.NEON_SURGE,
            LyricsMotionStyle.ECHO_TRAIL,
            LyricsMotionStyle.INK_BRUSH,
            LyricsMotionStyle.STAGE_FLIP,
            LyricsMotionStyle.TYPE_PULSE,
            LyricsMotionStyle.GRAVITY_DROP,
            LyricsMotionStyle.CLASSIC,
        )
    DmtSheet(onDismiss = onDismiss) {
        SheetHeader(title = stringResource(R.string.settings_lyrics_motion))
        LazyColumn(
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(max = 540.dp),
        ) {
            items(options, key = { it.name }) { choice ->
                val labelText = stringResource(choice.label)
                val hintText = stringResource(choice.hint)
                val chosen = choice == current
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .pressable(
                                onClick = {
                                    DmtHaptics.detent(view, haptics)
                                    onPick(choice)
                                    dismiss()
                                },
                                sink = 0.985f,
                                label = labelText,
                            )
                            .padding(horizontal = Margin, vertical = 10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                        )
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    LyricsMotionPreviewPill(
                        style = choice,
                        sampleText = sampleText,
                        sampleWords = sampleWords,
                        position = previewPos,
                        activeScene = activeScene,
                        loopIndex = { previewLoopIndex.intValue },
                        accent = previewAccent,
                        selected = chosen,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.size(20.dp)) {
                        if (chosen) DmtIcon(icon = DmtIcons.Check, tint = Ink, size = 20.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsMotionPreviewPill(
    style: LyricsMotionStyle,
    sampleText: String,
    sampleWords: List<LyricWord>,
    position: State<Long>,
    activeScene: AmbientScene?,
    loopIndex: () -> Int,
    accent: Color,
    selected: Boolean,
) {
    val effectiveMotion =
        previewMotionForLoop(
            style = style,
            activeScene = activeScene,
            loopIndex = if (style == LyricsMotionStyle.SCENE_SYNC) loopIndex() else 0,
        )
    val borderColor = if (selected) accent.copy(alpha = 0.75f) else Ink.copy(alpha = 0.14f)
    val previewStyle =
        MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .width(104.dp)
                .height(40.dp)
                .clip(PREVIEW_PILL_SHAPE)
                .background(PREVIEW_PILL_BG)
                .border(1.dp, borderColor, PREVIEW_PILL_SHAPE)
                .drawBehind {
                    if (effectiveMotion == LyricsMotionStyle.CUT_IMPACT || effectiveMotion == LyricsMotionStyle.INK_BRUSH) {
                        val p = position.value
                        val active = p in 180L..1950L
                        if (active) {
                            val barW = (if (effectiveMotion == LyricsMotionStyle.INK_BRUSH) 2.2.dp else 2.6.dp).toPx()
                            val barH = size.height * 0.54f
                            drawRect(
                                color = accent.copy(alpha = 0.90f),
                                topLeft = Offset(3.dp.toPx(), (size.height - barH) * 0.5f),
                                size = Size(barW, barH),
                            )
                        }
                    }
                },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val pos = position.value
                        when (effectiveMotion) {
                            LyricsMotionStyle.STAGE_FLIP -> {
                                rotationX = stageFlipPreviewRotationX(pos)
                                cameraDistance = 10f * density
                            }

                            LyricsMotionStyle.CINEMA_FOCUS -> {
                                val focused = pos in 220L..2050L
                                val s = if (focused) 1.04f else 0.90f
                                scaleX = s
                                scaleY = s
                                alpha = if (focused) 1f else 0.45f
                            }

                            else -> Unit
                        }
                    },
        ) {
            key(effectiveMotion) {
                SweepText(
                    text = sampleText,
                    words = sampleWords,
                    position = position,
                    style = previewStyle,
                    sung = Ink,
                    unsung = Ink.copy(alpha = 0.34f),
                    motion = effectiveMotion,
                    accent = accent,
                    energy = { 0.84f },
                    intensity = 0.72f,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                )
            }
        }
    }
}

