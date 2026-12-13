package dev.jyotiraditya.dmt.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val VISUALIZER_BAND_COUNT = 24
internal const val VISUALIZER_SCOPE_COUNT = 64
internal const val VISUALIZER_FFT_SIZE = 512
private const val MIN_UPDATE_INTERVAL_MS = 16L

/** Immutable FFT spectrum + oscilloscope snapshot published at ~60 Hz while UI consumers watch. */
internal data class LiveAudioSnapshot(
    val bands: FloatArray,
    val scope: FloatArray,
    val bass: Float,
    val mid: Float,
    val treble: Float,
    val timestampMs: Long,
)

/**
 * Decodes up to [outMono.size] interleaved PCM frames from [buffer] into normalized mono float
 * samples (`-1f..+1f`) without mutating [buffer]'s position or limit.
 */
internal fun decodePcmToMono(
    buffer: ByteBuffer,
    encoding: Int,
    channelCount: Int,
    outMono: FloatArray,
): Int {
    if (channelCount <= 0 || outMono.isEmpty()) return 0
    val bytesPerSample =
        when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return 0
        }
    val frameBytes = bytesPerSample * channelCount
    val availableBytes = buffer.remaining()
    val totalFrames = availableBytes / frameBytes
    if (totalFrames <= 0) return 0

    val src = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    val startPos = src.position()
    val count = minOf(totalFrames, outMono.size)
    // Pick frames from the end of the chunk so the visualizer matches the freshest samples.
    val frameStart = totalFrames - count
    val invChannels = 1f / channelCount.toFloat()

    for (i in 0 until count) {
        val frameOffset = startPos + (frameStart + i) * frameBytes
        var sum = 0f
        for (ch in 0 until channelCount) {
            val pos = frameOffset + ch * bytesPerSample
            val sample =
                when (encoding) {
                    C.ENCODING_PCM_16BIT -> src.getShort(pos).toFloat() / 32768f

                    C.ENCODING_PCM_24BIT -> {
                        val b0 = src.get(pos).toInt() and 0xFF
                        val b1 = src.get(pos + 1).toInt() and 0xFF
                        val b2 = src.get(pos + 2).toInt() // sign-extended MSB
                        val s24 = (b2 shl 16) or (b1 shl 8) or b0
                        s24.toFloat() / 8388608f
                    }

                    C.ENCODING_PCM_32BIT -> src.getInt(pos).toFloat() / 2147483648f

                    C.ENCODING_PCM_FLOAT -> src.getFloat(pos).coerceIn(-1f, 1f)

                    else -> 0f
                }
            sum += sample
        }
        outMono[i] = (sum * invChannels).coerceIn(-1f, 1f)
    }
    return count
}

/** Precomputed Hann window for zero-allocation audio-thread FFT. */
private val HannWindow =
    FloatArray(VISUALIZER_FFT_SIZE) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / (VISUALIZER_FFT_SIZE - 1))).toFloat()
    }

/**
 * Computes 24 logarithmic spectral bands (`0f..1f`), 64 oscilloscope waveform points (`-1f..+1f`),
 * and bass/mid/treble energy summaries from [monoSamples].
 */
internal fun computeSpectrumAndScope(
    monoSamples: FloatArray,
    sampleRateHz: Int,
    timestampMs: Long = 0L,
): LiveAudioSnapshot {
    val n = VISUALIZER_FFT_SIZE
    val half = n / 2
    val real = FloatArray(n)
    val imag = FloatArray(n)

    val available = minOf(monoSamples.size, n)
    var peakAbs = 0f
    for (i in 0 until available) {
        val v = monoSamples[monoSamples.size - available + i].let { if (it.isFinite()) it else 0f }
        peakAbs = maxOf(peakAbs, abs(v))
        real[i] = v * HannWindow[i]
    }

    val scope = FloatArray(VISUALIZER_SCOPE_COUNT)
    if (peakAbs < 1e-5f || sampleRateHz <= 0) {
        return LiveAudioSnapshot(
            bands = FloatArray(VISUALIZER_BAND_COUNT),
            scope = scope,
            bass = 0f,
            mid = 0f,
            treble = 0f,
            timestampMs = timestampMs,
        )
    }

    // Downsample crisp oscilloscope trace normalized gently toward comfortable amplitude.
    val scopeNorm = 1f / maxOf(peakAbs, 0.25f)
    val scopeSourceLen = maxOf(1, available)
    for (i in 0 until VISUALIZER_SCOPE_COUNT) {
        val srcIdx = (monoSamples.size - available) + ((i * (scopeSourceLen - 1)) / maxOf(1, VISUALIZER_SCOPE_COUNT - 1))
        val raw = monoSamples[srcIdx.coerceIn(0, monoSamples.lastIndex)]
        scope[i] = (raw * scopeNorm).coerceIn(-1f, 1f)
    }

    // In-place radix-2 Cooley-Tukey FFT.
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            val tr = real[i]
            real[i] = real[j]
            real[j] = tr
        }
    }
    var len = 2
    while (len <= n) {
        val ang = -2.0 * PI / len
        val wLenR = cos(ang).toFloat()
        val wLenI = sin(ang).toFloat()
        val halfLen = len shr 1
        var i = 0
        while (i < n) {
            var wr = 1f
            var wi = 0f
            for (k in 0 until halfLen) {
                val uIdx = i + k
                val vIdx = uIdx + halfLen
                val vr = real[vIdx] * wr - imag[vIdx] * wi
                val vi = real[vIdx] * wi + imag[vIdx] * wr
                real[vIdx] = real[uIdx] - vr
                imag[vIdx] = imag[uIdx] - vi
                real[uIdx] += vr
                imag[uIdx] += vi
                val nextWr = wr * wLenR - wi * wLenI
                wi = wr * wLenI + wi * wLenR
                wr = nextWr
            }
            i += len
        }
        len = len shl 1
    }

    val mag = FloatArray(half)
    val normScale = 2f / n.toFloat()
    for (k in 1 until half) {
        mag[k] = sqrt(real[k] * real[k] + imag[k] * imag[k]) * normScale
    }

    val minFreq = 50.0
    val maxFreq = minOf(14_000.0, sampleRateHz * 0.46)
    val freqRatio = (maxFreq / minFreq).coerceAtLeast(1.1)
    val binHz = sampleRateHz.toDouble() / n.toDouble()
    val bands = FloatArray(VISUALIZER_BAND_COUNT)

    for (b in 0 until VISUALIZER_BAND_COUNT) {
        val t = b.toDouble() / (VISUALIZER_BAND_COUNT - 1).coerceAtLeast(1)
        val centerHz = minFreq * freqRatio.pow(t)
        val exactBin = (centerHz / binHz).toFloat().coerceIn(1f, (half - 2).toFloat())
        val lo = exactBin.toInt().coerceIn(1, half - 2)
        val frac = (exactBin - lo).coerceIn(0f, 1f)
        val interpMag = mag[lo] * (1f - frac) + mag[lo + 1] * frac
        val db = 20f * log10(maxOf(interpMag, 1e-6f))
        // Perceptual normalization (-56 dB floor -> -6 dB ceiling) with slight bass balance.
        val bassTrim = if (b < 4) 0.88f else 1f
        bands[b] = (((db + 56f) / 50f) * bassTrim).coerceIn(0f, 1f)
    }

    val bass = ((0..4).sumOf { bands[it].toDouble() } / 5.0).toFloat().coerceIn(0f, 1f)
    val mid = ((5..14).sumOf { bands[it].toDouble() } / 10.0).toFloat().coerceIn(0f, 1f)
    val treble = ((15 until VISUALIZER_BAND_COUNT).sumOf { bands[it].toDouble() } / 9.0).toFloat().coerceIn(0f, 1f)

    return LiveAudioSnapshot(
        bands = bands,
        scope = scope,
        bass = bass,
        mid = mid,
        treble = treble,
        timestampMs = timestampMs,
    )
}

/**
 * Lightweight zero-permission PCM tap attached as a non-intrusive [TeeAudioProcessor.AudioBufferSink]
 * on ExoPlayer. Does zero work unless at least one UI screen holds an active consumer token.
 */
@OptIn(UnstableApi::class)
internal object LiveAudioTap : TeeAudioProcessor.AudioBufferSink {
    private val consumers = AtomicInteger(0)
    private val latest = AtomicReference<LiveAudioSnapshot?>(null)

    @Volatile private var sampleRateHz = 48_000
    @Volatile private var channelCount = 2
    @Volatile private var encoding = C.ENCODING_PCM_16BIT
    @Volatile private var lastPublishMs = 0L

    private val scratchMono = FloatArray(VISUALIZER_FFT_SIZE)
    private val ringBuffer = FloatArray(VISUALIZER_FFT_SIZE)
    private var ringCursor = 0
    private var ringFilled = 0

    fun acquire() {
        consumers.incrementAndGet()
    }

    fun release() {
        val remaining = consumers.decrementAndGet()
        if (remaining <= 0) {
            consumers.set(0)
            latest.set(null)
        }
    }

    fun latestSnapshot(): LiveAudioSnapshot? = latest.get()

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = sampleRateHz
        this.channelCount = channelCount
        this.encoding = encoding
        ringCursor = 0
        ringFilled = 0
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (consumers.get() <= 0 || !buffer.hasRemaining()) return
        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - lastPublishMs < MIN_UPDATE_INTERVAL_MS) return

        val decoded = decodePcmToMono(buffer, encoding, channelCount, scratchMono)
        if (decoded <= 0) return

        for (i in 0 until decoded) {
            ringBuffer[ringCursor] = scratchMono[i]
            ringCursor = (ringCursor + 1) % VISUALIZER_FFT_SIZE
            if (ringFilled < VISUALIZER_FFT_SIZE) ringFilled++
        }
        if (ringFilled < 128) return

        val ordered = FloatArray(VISUALIZER_FFT_SIZE)
        val start = if (ringFilled == VISUALIZER_FFT_SIZE) ringCursor else 0
        for (i in 0 until ringFilled) {
            ordered[i] = ringBuffer[(start + i) % VISUALIZER_FFT_SIZE]
        }

        lastPublishMs = nowMs
        latest.set(computeSpectrumAndScope(ordered, sampleRateHz, timestampMs = nowMs))
    }
}
