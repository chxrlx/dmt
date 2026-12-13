package dev.jyotiraditya.dmt.data.repository

import java.security.MessageDigest
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

internal const val WAVEFORM_BINS = 72
internal const val WAVEFORM_MIN_BAR = 0.12f

/** Stable hex cache key incorporating file identity, timestamps and CUE clip boundaries. */
internal fun waveformCacheKey(
    trackId: Long,
    path: String,
    durationMs: Long,
    dateModified: Long,
    clipStartMs: Long?,
    clipEndMs: Long?,
): String {
    val raw = "v2|$trackId|$path|$durationMs|$dateModified|${clipStartMs ?: -1}|${clipEndMs ?: -1}"
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** Candidate decoder MIME types for waveform extraction, with E-AC-3 JOC fallback to base E-AC-3. */
internal fun candidateMimesForWaveform(mime: String): List<String> =
    if (mime.equals("audio/eac3-joc", ignoreCase = true)) {
        listOf("audio/eac3-joc", "audio/eac3")
    } else {
        listOf(mime)
    }

/**
 * Returns true when at least [minFraction] of decoded waveform bins contain finite non-zero energy.
 */
internal fun hasSufficientWaveformCoverage(
    raw: FloatArray,
    minFraction: Float = 0.25f,
): Boolean {
    if (raw.isEmpty()) return false
    val required = ceil(raw.size * minFraction).toInt().coerceAtLeast(1)
    val nonZero = raw.count { it.isFinite() && it > 1e-6f }
    return nonZero >= required
}

/**
 * Returns true only when compressed packet sizes carry real dynamic variation (not constant CBR frames
 * or 1-byte padding jitter).
 */
internal fun isInformativeEnvelope(
    raw: FloatArray,
    minRelativeSpread: Float = 0.05f,
): Boolean {
    if (!hasSufficientWaveformCoverage(raw, minFraction = 0.5f)) return false
    val finite = raw.filter { it.isFinite() && it > 1e-6f }.sorted()
    if (finite.isEmpty()) return false
    val peakMax = finite.last()
    if (peakMax <= 1e-6f) return false
    val lowIndex = floor((finite.size - 1) * 0.05f).toInt().coerceIn(0, finite.lastIndex)
    val highIndex = ceil((finite.size - 1) * 0.98f).toInt().coerceIn(lowIndex, finite.lastIndex)
    val spread = (finite[highIndex] - finite[lowIndex]) / peakMax
    return spread >= minRelativeSpread
}

/**
 * Normalizes [raw] linear amplitudes into [targetBins] perceptually scaled bars inside
 * `[WAVEFORM_MIN_BAR, 1f]`. Returns null if the signal is empty or silent.
 */
internal fun normalizeWaveformPeaks(
    raw: FloatArray,
    targetBins: Int = WAVEFORM_BINS,
): List<Float>? {
    if (raw.isEmpty() || targetBins <= 0) return null
    val peakMax = raw.maxOrNull() ?: 0f
    if (!peakMax.isFinite() || peakMax <= 1e-6f) return null

    val resampled = resamplePeaks(raw, targetBins)
    val sorted = resampled.sorted()
    val lowIndex = floor((sorted.size - 1) * 0.05f).toInt().coerceIn(0, sorted.lastIndex)
    val highIndex = ceil((sorted.size - 1) * 0.98f).toInt().coerceIn(lowIndex, sorted.lastIndex)
    val floorVal = sorted[lowIndex]
    val ceilVal = sorted[highIndex].coerceAtLeast(peakMax * 0.55f)
    val span = (ceilVal - floorVal).coerceAtLeast(1e-6f)

    val shaped = FloatArray(targetBins) { i ->
        val norm = ((resampled[i] - floorVal) / span).coerceIn(0f, 1f)
        norm.pow(0.78f)
    }

    // Light 3-tap smoothing [0.15, 0.70, 0.15] so neighbouring bars flow organically.
    return List(targetBins) { i ->
        val prev = shaped[(i - 1).coerceAtLeast(0)]
        val curr = shaped[i]
        val next = shaped[(i + 1).coerceAtMost(targetBins - 1)]
        val smooth = prev * 0.15f + curr * 0.70f + next * 0.15f
        (WAVEFORM_MIN_BAR + (1f - WAVEFORM_MIN_BAR) * smooth).coerceIn(WAVEFORM_MIN_BAR, 1f)
    }
}

/** Encodes normalized bars (`0f..1f`) into compact 1-byte-per-bar storage. */
internal fun encodeWaveform(bars: List<Float>): ByteArray =
    ByteArray(bars.size) { i ->
        (bars[i].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toByte()
    }

/** Decodes cached waveform bytes back into `[WAVEFORM_MIN_BAR, 1f]`, or null when invalid. */
internal fun decodeWaveform(bytes: ByteArray, expectedSize: Int = WAVEFORM_BINS): List<Float>? {
    if (bytes.size != expectedSize) return null
    return List(expectedSize) { i ->
        val v = (bytes[i].toInt() and 0xFF) / 255f
        v.coerceIn(WAVEFORM_MIN_BAR, 1f)
    }
}

private fun resamplePeaks(raw: FloatArray, targetBins: Int): FloatArray {
    if (raw.size == targetBins) return raw.copyOf()
    if (raw.size > targetBins) {
        return FloatArray(targetBins) { bin ->
            val start = floor(bin * raw.size.toFloat() / targetBins).toInt().coerceIn(0, raw.lastIndex)
            val end = ceil((bin + 1) * raw.size.toFloat() / targetBins).toInt().coerceIn(start + 1, raw.size)
            var maxVal = 0f
            for (idx in start until end) {
                val sample = raw[idx]
                if (sample.isFinite() && sample > maxVal) maxVal = sample
            }
            maxVal
        }
    }
    return FloatArray(targetBins) { bin ->
        val pos = if (targetBins == 1) 0f else bin * (raw.lastIndex.toFloat() / (targetBins - 1))
        val lo = floor(pos).toInt().coerceIn(0, raw.lastIndex)
        val hi = ceil(pos).toInt().coerceIn(0, raw.lastIndex)
        val frac = pos - lo
        val a = raw[lo].takeIf { it.isFinite() } ?: 0f
        val b = raw[hi].takeIf { it.isFinite() } ?: 0f
        a + (b - a) * frac
    }
}
