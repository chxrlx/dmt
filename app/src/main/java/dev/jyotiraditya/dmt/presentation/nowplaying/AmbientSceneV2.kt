package dev.jyotiraditya.dmt.presentation.nowplaying

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import dev.jyotiraditya.dmt.domain.model.AmbientScene
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.trackEnergyAt
import dev.jyotiraditya.dmt.util.AtmospherePalette
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

internal const val MAX_AURORA_STARS = 48
internal const val MAX_AURORA_MOTES = 22
internal const val MAX_GLASS_BEADS = 54
internal const val MAX_GLASS_RUNNERS = 24

private const val MINUTE_POLL_MS = 60_000L
private const val AURORA_ENERGY_TICK_MS = 120L

/** Concrete scene and intensity resolved for [AmbientScene.AUTO] or fixed scenes. */
internal data class ChameleonResolution(
    val scene: AmbientScene,
    val intensity: Float,
)

/**
 * Computes mean normalized acoustic intensity (`0f..1f`) across [waveform] bars, or `0.5f`
 * when waveform data is unavailable.
 */
internal fun averageTrackEnergy(waveform: WaveformState): Float {
    val bars = (waveform as? WaveformState.Ready)?.bars ?: return 0.5f
    if (bars.isEmpty()) return 0.5f
    var sum = 0f
    for (bar in bars) {
        sum += bar.coerceIn(0f, 1f)
    }
    return (sum / bars.size).coerceIn(0f, 1f)
}

/** Pure JVM-safe RGB -> `(hueDeg 0..360, saturation 0..1, value 0..1)`. */
internal fun rgbToHueSatVal(color: Color): Triple<Float, Float, Float> {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue =
        when {
            delta < 1e-5f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
    val sat = if (max <= 1e-5f) 0f else delta / max
    return Triple(hue, sat, max)
}

private fun relativeLuminance(color: Color): Float =
    0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue

private fun classifyMood(primary: Color, secondary: Color): Int {
    // 0 = NEUTRAL, 1 = WARM_FIERY, 2 = GOLD_GREEN, 3 = TEAL_EMERALD, 4 = COOL_BLUE, 5 = VIOLET_COSMIC
    val (h1, s1, _) = rgbToHueSatVal(primary)
    val (h2, s2, _) = rgbToHueSatVal(secondary)
    val hue = if (s1 >= s2) h1 else h2
    val sat = maxOf(s1, s2)
    if (sat < 0.14f) return 0
    return when {
        hue < 52f || hue >= 332f -> 1
        hue < 118f -> 2
        hue < 194f -> 3
        hue < 252f -> 4
        else -> 5
    }
}

/**
 * Chameleon resolver selecting the best-fitting concrete [AmbientScene] and intensity from cover
 * palette temperature/hue/luminance, [trackEnergy] (`0..1`), and local [hourOfDay] (`0..23`).
 * Never returns [AmbientScene.AUTO] or [AmbientScene.NONE].
 */
internal fun resolveChameleonScene(
    primary: Color,
    secondary: Color,
    hourOfDay: Int,
    trackEnergy: Float,
): ChameleonResolution {
    val hour = ((hourOfDay % 24) + 24) % 24
    val energy = trackEnergy.coerceIn(0f, 1f)
    val mood = classifyMood(primary, secondary)
    val lum = maxOf(relativeLuminance(primary), relativeLuminance(secondary) * 0.9f)
    val intensity = (0.76f + 0.24f * energy).coerceIn(0.74f, 1.0f)

    val scene =
        when {
            energy >= 0.68f ->
                when (mood) {
                    1 -> AmbientScene.EMBERS
                    3 -> AmbientScene.AURORA
                    5 -> AmbientScene.NEBULA
                    4 -> AmbientScene.STORM
                    2 -> if (hour in 7..18) AmbientScene.SUNLIT else AmbientScene.AURORA
                    else -> if (hour in 7..17) AmbientScene.EMBERS else AmbientScene.STORM
                }

            (hour in 17..19 || hour == 6) && (mood == 1 || mood == 2 || lum >= 0.52f) ->
                AmbientScene.SUNLIT

            hour in 7..16 ->
                when (mood) {
                    1, 2 -> AmbientScene.SUNLIT
                    3 -> AmbientScene.AURORA
                    5 -> AmbientScene.NEBULA
                    4 -> if (lum >= 0.50f) AmbientScene.SNOWFALL else AmbientScene.RAINY_CHILL
                    else -> if (lum >= 0.48f) AmbientScene.SNOWFALL else AmbientScene.RAINY_CHILL
                }

            else ->
                when (mood) {
                    1 -> if (energy >= 0.44f) AmbientScene.EMBERS else AmbientScene.WINDOW_RAIN
                    2 -> if (energy >= 0.46f) AmbientScene.AURORA else AmbientScene.WINDOW_RAIN
                    3 -> AmbientScene.AURORA
                    5 -> AmbientScene.NEBULA
                    4 -> if (lum >= 0.56f && energy < 0.40f) AmbientScene.SNOWFALL else AmbientScene.WINDOW_RAIN
                    else -> if (lum >= 0.54f) AmbientScene.SNOWFALL else AmbientScene.WINDOW_RAIN
                }
        }

    return ChameleonResolution(scene = scene, intensity = intensity)
}

/**
 * Resolves the active [AmbientScene] to display: returns concrete scenes verbatim with full
 * intensity, or computes the live Chameleon pick when [configured] is [AmbientScene.AUTO].
 */
@Composable
internal fun rememberEffectiveAmbientScene(
    configured: AmbientScene,
    palette: AtmospherePalette,
    waveform: WaveformState,
): ChameleonResolution {
    if (configured != AmbientScene.AUTO) {
        return ChameleonResolution(scene = configured, intensity = 1f)
    }
    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LaunchedEffect(configured) {
        while (true) {
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            delay(MINUTE_POLL_MS)
        }
    }
    val energy = remember(waveform) { averageTrackEnergy(waveform) }
    return remember(palette, currentHour, energy) {
        resolveChameleonScene(
            primary = palette.primary,
            secondary = palette.secondary,
            hourOfDay = currentHour,
            trackEnergy = energy,
        )
    }
}

/** Lightweight waveform-energy reader active only when a sound-reactive scene (Aurora) runs. */
@OptIn(UnstableApi::class)
@Composable
internal fun rememberSceneEnergyProvider(
    player: Player,
    waveform: WaveformState,
    durationMs: Long,
    active: Boolean,
): () -> Float {
    val clock =
        if (active && waveform is WaveformState.Ready && durationMs > 0L) {
            rememberProgressStateWithTickInterval(player, tickIntervalMs = AURORA_ENERGY_TICK_MS)
        } else {
            null
        }
    return {
        val pos = clock?.currentPositionMs ?: 0L
        trackEnergyAt(waveform, pos, durationMs)
    }
}

internal data class AuroraStar(
    val xFrac: Float,
    val yFrac: Float,
    val radiusScale: Float,
    val phase: Float,
    val speed: Float,
    val magnitude: Float,
)

internal class AuroraMote(
    var xFrac: Float = 0f,
    var yFrac: Float = 0f,
    var vxFrac: Float = 0f,
    var vyFrac: Float = 0f,
    var radiusScale: Float = 1f,
    var phase: Float = 0f,
    var tintSlot: Int = 0,
    var foreground: Boolean = false,
)

/** Fixed-pool particle simulation accompanying the AGSL [AmbientScene.AURORA] curtain shader. */
internal class AuroraSimulation(private val random: Random = Random.Default) {
    val stars: List<AuroraStar> =
        List(MAX_AURORA_STARS) { index ->
            AuroraStar(
                xFrac = random.nextFloat(),
                yFrac = (random.nextFloat() * 0.72f),
                radiusScale = 0.75f + random.nextFloat() * 1.15f,
                phase = random.nextFloat() * (2f * PI).toFloat(),
                speed = 0.45f + random.nextFloat() * 1.15f,
                magnitude = 0.25f + random.nextFloat() * 0.75f,
            )
        }

    val motes =
        Array(MAX_AURORA_MOTES) { i ->
            AuroraMote(
                xFrac = random.nextFloat(),
                yFrac = random.nextFloat(),
                vxFrac = (random.nextFloat() - 0.5f) * 0.018f,
                vyFrac = -0.008f - random.nextFloat() * 0.014f,
                radiusScale = 0.9f + random.nextFloat() * 1.4f,
                phase = random.nextFloat() * (2f * PI).toFloat(),
                tintSlot = i % 3,
                foreground = i >= 14,
            )
        }

    var timeSec: Float = 0f
        private set

    var energySmoothed: Float = 0.5f
        private set

    fun step(
        dtSec: Float,
        playing: Boolean,
        energy: Float,
    ) {
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        val pace = if (playing) 1f else 0.24f
        timeSec += dt * pace
        val targetEnergy = if (playing) energy.coerceIn(0f, 1f) else 0.28f
        val blend = (dt * 3.8f).coerceIn(0f, 1f)
        energySmoothed += (targetEnergy - energySmoothed) * blend

        for (m in motes) {
            m.xFrac += m.vxFrac * dt * pace + sin(timeSec * 0.7f + m.phase) * 0.003f * dt
            m.yFrac += m.vyFrac * dt * pace
            if (m.yFrac < -0.06f) {
                m.yFrac = 1.04f
                m.xFrac = random.nextFloat()
            }
            if (m.xFrac < -0.05f) m.xFrac += 1.10f
            if (m.xFrac > 1.05f) m.xFrac -= 1.10f
        }
    }
}

internal class GlassBead(
    var xFrac: Float = 0f,
    var yFrac: Float = 0f,
    var radiusScale: Float = 1f,
    var refractionSlot: Int = 0,
    var phase: Float = 0f,
    var alphaScale: Float = 1f,
)

internal class GlassRunner(
    var xFrac: Float = 0f,
    var yFrac: Float = 0f,
    var vyFrac: Float = 0f,
    var radiusScale: Float = 1f,
    var wobbleFreq: Float = 18f,
    var wobblePhase: Float = 0f,
    var trailLenFrac: Float = 0.14f,
    var pauseTimer: Float = 0f,
    var refractionSlot: Int = 0,
    var alpha: Float = 0.78f,
)

/**
 * Fixed-pool condensation and sliding-rivulet glass physics for [AmbientScene.WINDOW_RAIN].
 */
internal class WindowRainSimulation(private val random: Random = Random.Default) {
    val beads =
        Array(MAX_GLASS_BEADS) { i ->
            GlassBead(
                xFrac = 0.03f + random.nextFloat() * 0.94f,
                yFrac = 0.04f + random.nextFloat() * 0.92f,
                radiusScale = 0.75f + random.nextFloat() * 1.15f,
                refractionSlot = i % 4,
                phase = random.nextFloat() * (2f * PI).toFloat(),
                alphaScale = 0.55f + random.nextFloat() * 0.45f,
            )
        }

    val runners =
        Array(MAX_GLASS_RUNNERS) { i ->
            GlassRunner().also { resetRunner(it, initialY = random.nextFloat(), slot = i) }
        }

    var timeSec: Float = 0f
        private set

    fun step(dtSec: Float, playing: Boolean) {
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        val pace = if (playing) 1f else 0.18f
        timeSec += dt * pace

        for ((index, r) in runners.withIndex()) {
            if (r.pauseTimer > 0f) {
                r.pauseTimer = (r.pauseTimer - dt * pace).coerceAtLeast(0f)
                continue
            }
            val speedBoost = 1f + 0.35f * abs(sin(r.yFrac * 6.5f + r.wobblePhase))
            r.yFrac += r.vyFrac * speedBoost * dt * pace
            val lateral = sin(r.yFrac * r.wobbleFreq + r.wobblePhase) * 0.012f * dt * pace
            r.xFrac = (r.xFrac + lateral).coerceIn(0.02f, 0.98f)
            if (random.nextFloat() < 0.008f * pace) {
                r.pauseTimer = 0.18f + random.nextFloat() * 0.45f
            }
            if (r.yFrac - r.trailLenFrac > 1.06f) {
                resetRunner(r, initialY = -0.02f - random.nextFloat() * 0.12f, slot = index)
            }
        }
    }

    private fun resetRunner(runner: GlassRunner, initialY: Float, slot: Int) {
        runner.xFrac = 0.04f + random.nextFloat() * 0.92f
        runner.yFrac = initialY
        runner.vyFrac = 0.045f + random.nextFloat() * 0.075f
        runner.radiusScale = 1.45f + random.nextFloat() * 1.45f
        runner.wobbleFreq = 12f + random.nextFloat() * 14f
        runner.wobblePhase = random.nextFloat() * (2f * PI).toFloat()
        runner.trailLenFrac = 0.09f + random.nextFloat() * 0.16f
        runner.pauseTimer = 0f
        runner.refractionSlot = slot % 4
        runner.alpha = 0.70f + random.nextFloat() * 0.25f
    }
}
