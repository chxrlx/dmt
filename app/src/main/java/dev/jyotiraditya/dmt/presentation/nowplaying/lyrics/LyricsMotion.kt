package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.compose.runtime.compositionLocalOf
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.presentation.nowplaying.WaveformState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val POST_WORD_DECAY_MS = 260f
private const val WAVE_PROXIMITY_WINDOW_MS = 850f
private const val NEUTRAL_ENERGY = 0.5f

/** Concrete [AmbientScene] active in the current player hierarchy (resolving [AmbientScene.AUTO]). */
internal val LocalResolvedAmbientScene = compositionLocalOf<AmbientScene?> { null }

/**
 * Resolves [LyricsMotionStyle.SCENE_SYNC] into the matching concrete motion dialect for [scene],
 * or returns [style] unchanged.
 */
internal fun resolveEffectiveLyricsMotion(
    style: LyricsMotionStyle,
    scene: AmbientScene,
): LyricsMotionStyle {
    if (style != LyricsMotionStyle.SCENE_SYNC) return style
    return when (scene) {
        AmbientScene.STORM -> LyricsMotionStyle.PRISM_GLITCH
        AmbientScene.EMBERS -> LyricsMotionStyle.GRAVITY_DROP
        AmbientScene.WINDOW_RAIN -> LyricsMotionStyle.NEON_SURGE
        AmbientScene.AURORA -> LyricsMotionStyle.ECHO_TRAIL
        AmbientScene.SUNLIT -> LyricsMotionStyle.CINEMA_FOCUS
        AmbientScene.RAINY_CHILL, AmbientScene.SNOWFALL -> LyricsMotionStyle.WAVE_DRIFT
        AmbientScene.NEBULA, AmbientScene.AUTO, AmbientScene.NONE -> LyricsMotionStyle.SHINKAI_GLOW
    }
}

/**
 * Samples smoothed acoustic intensity in `[0f, 1f]` at [positionMs] from [waveform], or returns
 * [NEUTRAL_ENERGY] when waveform data is unavailable.
 */
internal fun trackEnergyAt(
    waveform: WaveformState,
    positionMs: Long,
    durationMs: Long,
): Float {
    val bars = (waveform as? WaveformState.Ready)?.bars ?: return NEUTRAL_ENERGY
    if (bars.isEmpty() || durationMs <= 0L) return NEUTRAL_ENERGY
    val fraction = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val index = (fraction * bars.lastIndex).toInt().coerceIn(0, bars.lastIndex)
    val next = (index + 1).coerceAtMost(bars.lastIndex)
    return (0.7f * bars[index] + 0.3f * bars[next]).coerceIn(0f, 1f)
}

/** Per-word spatial, glow and highlight state at a single playback timestamp. */
internal data class WordKineticPose(
    val fillFraction: Float,
    val dyDp: Float,
    val dxDp: Float,
    val scale: Float,
    val glowAlpha: Float,
    val accentTint: Float,
    val underlineFraction: Float,
    val scaleX: Float = scale,
    val scaleY: Float = scale,
    val unsungAlphaMul: Float = 1f,
    val prismSplitDp: Float = 0f,
    val neonDoubleGlow: Float = 0f,
    val echoProgress: Float = 0f,
    val inkBrushAlpha: Float = 0f,
    val slantedReveal: Boolean = false,
    val hardReveal: Boolean = false,
    val typeCursorAlpha: Float = 0f,
)

/**
 * Computes deterministic anime-OP word animation parameters for a single word at [positionMs],
 * scaled by acoustic [energy] and display [intensity] (`1f` in full lyrics, `0.5f` in strips).
 */
internal fun wordKineticPose(
    motion: LyricsMotionStyle,
    positionMs: Long,
    wordStartMs: Long,
    wordEndMs: Long,
    wordIndex: Int,
    energy: Float,
    intensity: Float = 1f,
): WordKineticPose {
    val safeEnd = maxOf(wordEndMs, wordStartMs + 1L)
    val dur = (safeEnd - wordStartMs).toFloat()
    val fill = ((positionMs - wordStartMs).toFloat() / dur).coerceIn(0f, 1f)
    val clampedIntensity = intensity.coerceAtLeast(0f)

    if (motion == LyricsMotionStyle.CLASSIC || motion == LyricsMotionStyle.SCENE_SYNC) {
        return WordKineticPose(
            fillFraction = fill,
            dyDp = 0f,
            dxDp = 0f,
            scale = 1f,
            glowAlpha = 0f,
            accentTint = 0f,
            underlineFraction = 0f,
        )
    }

    val activeEnv =
        when {
            positionMs < wordStartMs -> 0f
            positionMs <= safeEnd -> sin(fill * PI).toFloat()
            else -> {
                val sinceEnd = (positionMs - safeEnd).toFloat()
                ((1f - sinceEnd / POST_WORD_DECAY_MS).coerceIn(0f, 1f)) * 0.35f
            }
        }
    val eBoost = 0.72f + 0.56f * energy.coerceIn(0f, 1f)

    return when (motion) {
        LyricsMotionStyle.KINETIC_BOUNCE -> {
            val lift = -4.5f * activeEnv * eBoost * clampedIntensity
            val pop = 1f + 0.068f * activeEnv * eBoost * clampedIntensity
            WordKineticPose(
                fillFraction = fill,
                dyDp = lift,
                dxDp = 0f,
                scale = pop,
                glowAlpha = (0.28f * activeEnv * eBoost).coerceIn(0f, 0.45f),
                accentTint = (0.36f * activeEnv * eBoost).coerceIn(0f, 0.55f),
                underlineFraction = 0f,
            )
        }

        LyricsMotionStyle.SHINKAI_GLOW -> {
            val glowDrive = (0.35f * fill + 0.65f * activeEnv)
            WordKineticPose(
                fillFraction = fill,
                dyDp = -1.6f * activeEnv * clampedIntensity,
                dxDp = 0f,
                scale = 1f + 0.025f * activeEnv * clampedIntensity,
                glowAlpha = (0.72f * glowDrive * eBoost).coerceIn(0f, 0.85f),
                accentTint = (0.24f * activeEnv).coerceIn(0f, 0.35f),
                underlineFraction = 0f,
            )
        }

        LyricsMotionStyle.CUT_IMPACT -> {
            val isSinging = positionMs in wordStartMs..safeEnd
            val attack =
                if (isSinging) (1f - (fill * 1.4f - 0.7f).coerceAtLeast(0f)) else 0f
            val highEnergyKick =
                if (energy > 0.68f && activeEnv > 0.25f) {
                    (if (wordIndex % 2 == 0) 1.4f else -1.4f) * activeEnv * clampedIntensity
                } else {
                    0f
                }
            val underline =
                if (positionMs in wordStartMs..(safeEnd + 120L)) {
                    sin(fill.coerceIn(0.08f, 1f) * PI).toFloat()
                        .coerceAtLeast(if (positionMs <= safeEnd) 0.35f else 0f)
                } else {
                    0f
                }
            WordKineticPose(
                fillFraction = fill,
                dyDp = -1.4f * activeEnv * clampedIntensity,
                dxDp = highEnergyKick,
                scale = 1f + 0.03f * attack * eBoost * clampedIntensity,
                glowAlpha = 0f,
                accentTint = (0.22f * activeEnv).coerceIn(0f, 0.30f),
                underlineFraction = underline,
            )
        }

        LyricsMotionStyle.WAVE_DRIFT -> {
            val distMs =
                when {
                    positionMs < wordStartMs -> (wordStartMs - positionMs).toFloat()
                    positionMs > safeEnd -> (positionMs - safeEnd).toFloat()
                    else -> 0f
                }
            val proximity =
                (0.22f + 0.78f * (1f - distMs / WAVE_PROXIMITY_WINDOW_MS).coerceIn(0f, 1f))
            val phase = (positionMs / 240.0) - wordIndex * 0.75
            WordKineticPose(
                fillFraction = fill,
                dyDp = (sin(phase) * 3.4 * proximity * eBoost * clampedIntensity).toFloat(),
                dxDp = (cos(phase * 0.6) * 1.1 * proximity * clampedIntensity).toFloat(),
                scale = 1f + 0.02f * activeEnv * clampedIntensity,
                glowAlpha = (0.22f * activeEnv).coerceIn(0f, 0.30f),
                accentTint = (0.18f * activeEnv).coerceIn(0f, 0.28f),
                underlineFraction = 0f,
            )
        }

        LyricsMotionStyle.CINEMA_FOCUS -> {
            if (positionMs < wordStartMs) {
                WordKineticPose(
                    fillFraction = 0f,
                    dyDp = 0f,
                    dxDp = 0f,
                    scale = 0.94f,
                    glowAlpha = 0f,
                    accentTint = 0f,
                    underlineFraction = 0f,
                    unsungAlphaMul = 0.56f,
                )
            } else {
                val pop = 1f + 0.05f * activeEnv * clampedIntensity
                WordKineticPose(
                    fillFraction = fill,
                    dyDp = -1.6f * activeEnv * clampedIntensity,
                    dxDp = 0f,
                    scale = pop,
                    glowAlpha = (0.26f * activeEnv * eBoost).coerceIn(0f, 0.38f),
                    accentTint = (0.18f * activeEnv).coerceIn(0f, 0.28f),
                    underlineFraction = 0f,
                    scaleX = pop + 0.015f * activeEnv * clampedIntensity,
                    scaleY = pop,
                )
            }
        }

        LyricsMotionStyle.PRISM_GLITCH -> {
            val isSinging = positionMs in wordStartMs..safeEnd
            val attack = if (isSinging) (1f - fill / 0.48f).coerceIn(0f, 1f) else 0f
            val split = (3.4f * attack * eBoost * clampedIntensity).coerceIn(0f, 5.2f)
            val jitter =
                if (attack > 0.15f) {
                    val sign = if ((wordIndex + (positionMs / 28L).toInt()) % 2 == 0) 1f else -1f
                    sign * 1.8f * attack * clampedIntensity
                } else {
                    0f
                }
            WordKineticPose(
                fillFraction = fill,
                dyDp = -0.9f * attack * clampedIntensity,
                dxDp = jitter,
                scale = 1f + 0.035f * attack * eBoost * clampedIntensity,
                glowAlpha = 0f,
                accentTint = (0.30f * attack).coerceIn(0f, 0.42f),
                underlineFraction = 0f,
                prismSplitDp = split,
            )
        }

        LyricsMotionStyle.NEON_SURGE -> {
            if (positionMs < wordStartMs) {
                WordKineticPose(
                    fillFraction = 0f,
                    dyDp = 0f,
                    dxDp = 0f,
                    scale = 1f,
                    glowAlpha = 0f,
                    accentTint = 0f,
                    underlineFraction = 0f,
                    unsungAlphaMul = 0.42f,
                )
            } else {
                val flicker =
                    when {
                        positionMs > safeEnd -> 1f
                        fill < 0.06f -> 0.40f
                        fill < 0.11f -> 1f
                        fill < 0.16f -> 0.32f
                        else -> 1f
                    }
                val neonDrive =
                    if (positionMs <= safeEnd) {
                        (0.45f * fill + 0.55f * activeEnv) * flicker
                    } else {
                        maxOf(activeEnv * 1.6f, 0.42f)
                    }
                val doubleGlow = (neonDrive * eBoost).coerceIn(0f, 1f)
                WordKineticPose(
                    fillFraction = fill,
                    dyDp = -1.2f * activeEnv * clampedIntensity,
                    dxDp = 0f,
                    scale = 1f + 0.025f * activeEnv * clampedIntensity,
                    glowAlpha = (0.68f * doubleGlow).coerceIn(0f, 0.90f),
                    accentTint = (0.52f * doubleGlow).coerceIn(0f, 0.68f),
                    underlineFraction = 0f,
                    neonDoubleGlow = doubleGlow,
                )
            }
        }

        LyricsMotionStyle.ECHO_TRAIL -> {
            val echoSpanMs = dur * 0.65f + 420f
            val echoProgress =
                if (positionMs < wordStartMs) {
                    0f
                } else {
                    val raw = (positionMs - wordStartMs).toFloat() / echoSpanMs
                    if (raw >= 1f) 0f else raw.coerceIn(0f, 1f)
                }
            WordKineticPose(
                fillFraction = fill,
                dyDp = -2.2f * activeEnv * clampedIntensity,
                dxDp = 0f,
                scale = 1f + 0.032f * activeEnv * clampedIntensity,
                glowAlpha = (0.24f * activeEnv).coerceIn(0f, 0.35f),
                accentTint = (0.28f * activeEnv).coerceIn(0f, 0.40f),
                underlineFraction = 0f,
                echoProgress = echoProgress,
            )
        }

        LyricsMotionStyle.INK_BRUSH -> {
            val brushAlpha =
                if (positionMs in wordStartMs..(safeEnd + 180L)) {
                    (0.35f + 0.65f * activeEnv).coerceIn(0f, 1f)
                } else {
                    0f
                }
            val sx = 1f + 0.025f * activeEnv * clampedIntensity
            val sy = 1f + 0.055f * activeEnv * clampedIntensity
            WordKineticPose(
                fillFraction = fill,
                dyDp = -1.0f * activeEnv * clampedIntensity,
                dxDp = 0f,
                scale = (sx + sy) * 0.5f,
                glowAlpha = 0f,
                accentTint = (0.34f * activeEnv).coerceIn(0f, 0.48f),
                underlineFraction = 0f,
                scaleX = sx,
                scaleY = sy,
                inkBrushAlpha = brushAlpha,
                slantedReveal = true,
            )
        }

        LyricsMotionStyle.STAGE_FLIP ->
            when {
                positionMs < wordStartMs ->
                    WordKineticPose(
                        fillFraction = 0f,
                        dyDp = 2.0f * clampedIntensity,
                        dxDp = 0f,
                        scale = 0.87f,
                        glowAlpha = 0f,
                        accentTint = 0f,
                        underlineFraction = 0f,
                        scaleX = 0.98f,
                        scaleY = 0.76f,
                        unsungAlphaMul = 0.70f,
                    )

                positionMs <= safeEnd -> {
                    val flip = sin(fill * PI).toFloat().coerceAtLeast(0f)
                    val sy = (0.86f + 0.22f * flip + 0.14f * fill).coerceIn(0.76f, 1.08f)
                    val sx = 1f + 0.02f * activeEnv * clampedIntensity
                    WordKineticPose(
                        fillFraction = fill,
                        dyDp = -1.5f * activeEnv * clampedIntensity,
                        dxDp = 0f,
                        scale = sy,
                        glowAlpha = (0.22f * activeEnv).coerceIn(0f, 0.35f),
                        accentTint = (0.22f * activeEnv).coerceIn(0f, 0.35f),
                        underlineFraction = 0f,
                        scaleX = sx,
                        scaleY = sy,
                    )
                }

                else ->
                    WordKineticPose(
                        fillFraction = 1f,
                        dyDp = 0f,
                        dxDp = 0f,
                        scale = 0.98f,
                        glowAlpha = 0f,
                        accentTint = 0f,
                        underlineFraction = 0f,
                        scaleX = 1f,
                        scaleY = 0.96f,
                    )
            }

        LyricsMotionStyle.TYPE_PULSE -> {
            val cursorAlpha =
                when {
                    positionMs in wordStartMs..safeEnd -> 1f
                    positionMs in (safeEnd + 1L)..(safeEnd + 360L) -> {
                        val since = (positionMs - safeEnd).toFloat()
                        val fade = (1f - since / 360f).coerceIn(0f, 1f)
                        val pulse = 0.5f + 0.5f * sin((since / 90f) * PI).toFloat()
                        (pulse * fade).coerceIn(0f, 1f)
                    }
                    else -> 0f
                }
            WordKineticPose(
                fillFraction = fill,
                dyDp = -0.8f * activeEnv * clampedIntensity,
                dxDp = 0f,
                scale = 1f + 0.02f * activeEnv * clampedIntensity,
                glowAlpha = 0f,
                accentTint = (0.24f * activeEnv).coerceIn(0f, 0.35f),
                underlineFraction = 0f,
                hardReveal = true,
                typeCursorAlpha = cursorAlpha,
            )
        }

        LyricsMotionStyle.GRAVITY_DROP -> {
            if (positionMs < wordStartMs) {
                WordKineticPose(
                    fillFraction = 0f,
                    dyDp = -6.2f * clampedIntensity,
                    dxDp = 0f,
                    scale = 0.98f,
                    glowAlpha = 0f,
                    accentTint = 0f,
                    underlineFraction = 0f,
                    unsungAlphaMul = 0.68f,
                )
            } else {
                val elapsedSec = ((positionMs - wordStartMs).toFloat() / 1000f).coerceIn(0f, 0.9f)
                val wave = (exp(-5.4 * elapsedSec) * cos(14.5 * elapsedSec)).toFloat()
                val impact = (exp(-8.5 * elapsedSec) * sin(14.5 * elapsedSec)).toFloat().coerceAtLeast(0f)
                val sx = 1f + 0.065f * impact * eBoost * clampedIntensity
                val sy = 1f - 0.075f * impact * eBoost * clampedIntensity
                WordKineticPose(
                    fillFraction = fill,
                    dyDp = (-6.2f * wave * eBoost * clampedIntensity).coerceIn(-8f, 3.2f),
                    dxDp = 0f,
                    scale = 1f + 0.02f * activeEnv * clampedIntensity,
                    glowAlpha = (0.18f * activeEnv).coerceIn(0f, 0.28f),
                    accentTint = (0.30f * activeEnv).coerceIn(0f, 0.45f),
                    underlineFraction = 0f,
                    scaleX = sx,
                    scaleY = sy,
                )
            }
        }

        LyricsMotionStyle.SCENE_SYNC, LyricsMotionStyle.CLASSIC ->
            WordKineticPose(
                fillFraction = fill,
                dyDp = 0f,
                dxDp = 0f,
                scale = 1f,
                glowAlpha = 0f,
                accentTint = 0f,
                underlineFraction = 0f,
            )
    }
}
