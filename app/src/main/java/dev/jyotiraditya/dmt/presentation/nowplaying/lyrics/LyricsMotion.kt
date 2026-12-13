package dev.jyotiraditya.dmt.presentation.nowplaying.lyrics

import androidx.compose.runtime.compositionLocalOf
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.domain.model.LyricsMotionStyle
import dev.jyotiraditya.dmt.presentation.nowplaying.WaveformState
import kotlin.math.PI
import kotlin.math.cos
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
        AmbientScene.STORM -> LyricsMotionStyle.CUT_IMPACT
        AmbientScene.EMBERS -> LyricsMotionStyle.KINETIC_BOUNCE
        AmbientScene.RAINY_CHILL, AmbientScene.SNOWFALL, AmbientScene.WINDOW_RAIN ->
            LyricsMotionStyle.WAVE_DRIFT
        AmbientScene.NEBULA, AmbientScene.AURORA, AmbientScene.SUNLIT, AmbientScene.AUTO, AmbientScene.NONE ->
            LyricsMotionStyle.SHINKAI_GLOW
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
