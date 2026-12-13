package dev.jyotiraditya.dmt.presentation.nowplaying

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.media3.common.Player
import dev.jyotiraditya.dmt.domain.model.PlayerLayout
import dev.jyotiraditya.dmt.domain.model.VisualizerStyle
import dev.jyotiraditya.dmt.playback.LiveAudioSnapshot
import dev.jyotiraditya.dmt.playback.LiveAudioTap
import dev.jyotiraditya.dmt.playback.VISUALIZER_BAND_COUNT
import dev.jyotiraditya.dmt.playback.VISUALIZER_SCOPE_COUNT
import dev.jyotiraditya.dmt.presentation.nowplaying.lyrics.trackEnergyAt
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val LIVE_PCM_STALE_MS = 220L
private const val PEAK_HOLD_SEC = 0.22f
private const val PEAK_GRAVITY = 1.85f

/** Resolves [VisualizerStyle.AUTO] to the tailored visualizer style matching [layout]. */
internal fun resolveVisualizerStyle(
    configured: VisualizerStyle,
    layout: PlayerLayout,
): VisualizerStyle =
    when (configured) {
        VisualizerStyle.AUTO ->
            when (layout) {
                PlayerLayout.MODULAR -> VisualizerStyle.VU_BARS
                PlayerLayout.MORPHING -> VisualizerStyle.TAPE_SCOPE
                PlayerLayout.LIVE_LYRICS, PlayerLayout.TABS -> VisualizerStyle.BASS_HALO
            }

        else -> configured
    }

/**
 * Hybrid acoustic visualization engine: prefers live zero-permission PCM FFT frames when PCM
 * flows through ExoPlayer, and automatically synthesizes rich reactive motion from [WaveformState]
 * whenever hardware offload (e.g., Dolby Atmos) bypasses the PCM tee.
 */
@Stable
internal class AudioVisualizerEngine {
    val bands = FloatArray(VISUALIZER_BAND_COUNT)
    val peaks = FloatArray(VISUALIZER_BAND_COUNT)
    private val peakHoldTimers = FloatArray(VISUALIZER_BAND_COUNT)
    private val peakVelocities = FloatArray(VISUALIZER_BAND_COUNT)

    val scope = FloatArray(VISUALIZER_SCOPE_COUNT)

    var bassEnergy by mutableFloatStateOf(0f)
        private set
    var midEnergy by mutableFloatStateOf(0f)
        private set
    var trebleEnergy by mutableFloatStateOf(0f)
        private set
    var usingLivePcm by mutableStateOf(false)
        private set
    var frameClock by mutableLongStateOf(0L)
        private set

    private var elapsedSec = 0f
    private val targetBands = FloatArray(VISUALIZER_BAND_COUNT)
    private val targetScope = FloatArray(VISUALIZER_SCOPE_COUNT)

    fun step(
        dtSec: Float,
        playing: Boolean,
        liveFrame: LiveAudioSnapshot?,
        liveAgeMs: Long,
        waveform: WaveformState,
        positionMs: Long,
        durationMs: Long,
    ) {
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        elapsedSec += dt * (if (playing) 1f else 0.25f)

        val liveActive = playing && liveFrame != null && liveAgeMs in 0L..LIVE_PCM_STALE_MS
        usingLivePcm = liveActive

        val targetBass: Float
        val targetMid: Float
        val targetTreble: Float

        if (!playing) {
            targetBands.fill(0f)
            targetScope.fill(0f)
            targetBass = 0f
            targetMid = 0f
            targetTreble = 0f
        } else if (liveActive && liveFrame != null) {
            for (i in 0 until VISUALIZER_BAND_COUNT) {
                targetBands[i] = liveFrame.bands.getOrElse(i) { 0f }.coerceIn(0f, 1f)
            }
            for (i in 0 until VISUALIZER_SCOPE_COUNT) {
                targetScope[i] = liveFrame.scope.getOrElse(i) { 0f }.coerceIn(-1f, 1f)
            }
            targetBass = liveFrame.bass.coerceIn(0f, 1f)
            targetMid = liveFrame.mid.coerceIn(0f, 1f)
            targetTreble = liveFrame.treble.coerceIn(0f, 1f)
        } else {
            val (b, m, tr) = synthesizeFromWaveform(waveform, positionMs, durationMs)
            targetBass = b
            targetMid = m
            targetTreble = tr
        }

        val riseRate = 1f - exp(-24f * dt)
        val fallRate = 1f - exp(-7.5f * dt)
        val scopeRate = 1f - exp(-18f * dt)

        for (i in 0 until VISUALIZER_BAND_COUNT) {
            val target = targetBands[i]
            val current = bands[i]
            val alpha = if (target > current) riseRate else fallRate
            val next = (current + (target - current) * alpha).coerceIn(0f, 1f)
            bands[i] = next

            if (next >= peaks[i]) {
                peaks[i] = next
                peakHoldTimers[i] = PEAK_HOLD_SEC
                peakVelocities[i] = 0f
            } else if (peakHoldTimers[i] > 0f) {
                peakHoldTimers[i] = (peakHoldTimers[i] - dt).coerceAtLeast(0f)
            } else {
                peakVelocities[i] += PEAK_GRAVITY * dt
                peaks[i] = (peaks[i] - peakVelocities[i] * dt).coerceAtLeast(next)
            }
        }

        for (i in 0 until VISUALIZER_SCOPE_COUNT) {
            scope[i] = (scope[i] + (targetScope[i] - scope[i]) * scopeRate).coerceIn(-1f, 1f)
        }

        val energyAlpha = 1f - exp(-12f * dt)
        bassEnergy += (targetBass - bassEnergy) * energyAlpha
        midEnergy += (targetMid - midEnergy) * energyAlpha
        trebleEnergy += (targetTreble - trebleEnergy) * energyAlpha
        frameClock++
    }

    private fun synthesizeFromWaveform(
        waveform: WaveformState,
        positionMs: Long,
        durationMs: Long,
    ): Triple<Float, Float, Float> {
        val macroEnergy = trackEnergyAt(waveform, positionMs, durationMs)
        val prevEnergy = trackEnergyAt(waveform, (positionMs - 140L).coerceAtLeast(0L), durationMs)
        val nextEnergy = trackEnergyAt(waveform, (positionMs + 140L).coerceAtMost(durationMs), durationMs)
        val transientBoost = ((macroEnergy - prevEnergy) * 2.2f + (macroEnergy - nextEnergy) * 0.8f).coerceIn(0f, 0.35f)
        val energy = (macroEnergy + transientBoost).coerceIn(0.08f, 1f)

        var bassAcc = 0f
        var midAcc = 0f
        var trebleAcc = 0f
        for (i in 0 until VISUALIZER_BAND_COUNT) {
            val x = i.toFloat() / (VISUALIZER_BAND_COUNT - 1)
            val rolloff = 1.04f - 0.42f * x
            val ripple1 = 0.5f + 0.5f * sin(elapsedSec * (3.6f + x * 4.8f) + i * 0.62f)
            val ripple2 = 0.5f + 0.5f * sin(elapsedSec * (7.2f - x * 2.4f) - i * 1.15f)
            val mod = 0.56f + 0.28f * ripple1 + 0.16f * ripple2
            val level = (energy * rolloff * mod).coerceIn(0f, 1f)
            targetBands[i] = level
            when {
                i < 5 -> bassAcc += level
                i < 15 -> midAcc += level
                else -> trebleAcc += level
            }
        }

        val amp = (0.20f + 0.72f * energy).coerceIn(0f, 0.96f)
        for (i in 0 until VISUALIZER_SCOPE_COUNT) {
            val t = i.toFloat() / (VISUALIZER_SCOPE_COUNT - 1)
            val window = sin(t * PI).toFloat()
            val fundamental = sin(t * 2f * PI.toFloat() * 2.2f - elapsedSec * 9.5f)
            val harmonic2 = 0.48f * sin(t * 2f * PI.toFloat() * 5.4f + elapsedSec * 14.2f)
            val harmonic3 = 0.24f * sin(t * 2f * PI.toFloat() * 11.1f - elapsedSec * 21.0f)
            targetScope[i] = ((fundamental + harmonic2 + harmonic3) * 0.58f * amp * window).coerceIn(-1f, 1f)
        }

        return Triple(
            (bassAcc / 5f).coerceIn(0f, 1f),
            (midAcc / 10f).coerceIn(0f, 1f),
            (trebleAcc / 9f).coerceIn(0f, 1f),
        )
    }
}

@Composable
internal fun rememberAudioVisualizerEngine(
    style: VisualizerStyle,
    player: Player,
    waveform: WaveformState,
    durationMs: Long,
    playing: Boolean,
    active: Boolean,
): AudioVisualizerEngine {
    val engine = remember { AudioVisualizerEngine() }
    val running = active && style != VisualizerStyle.OFF

    DisposableEffect(running) {
        if (running) LiveAudioTap.acquire()
        onDispose {
            if (running) LiveAudioTap.release()
        }
    }

    LaunchedEffect(running, playing, waveform, durationMs) {
        if (!running) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val snap = LiveAudioTap.latestSnapshot()
                    val ageMs =
                        if (snap != null) {
                            (SystemClock.uptimeMillis() - snap.timestampMs).coerceAtLeast(0L)
                        } else {
                            Long.MAX_VALUE
                        }
                    engine.step(
                        dtSec = dt,
                        playing = playing,
                        liveFrame = snap,
                        liveAgeMs = ageMs,
                        waveform = waveform,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = durationMs,
                    )
                }
                lastNs = nowNs
            }
        }
    }

    return engine
}
