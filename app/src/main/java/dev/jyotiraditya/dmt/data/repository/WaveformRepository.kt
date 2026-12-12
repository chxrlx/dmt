package dev.jyotiraditya.dmt.data.repository

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.ParcelFileDescriptor
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jyotiraditya.dmt.core.model.SourceMode
import dev.jyotiraditya.dmt.core.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.sqrt

private const val MEMORY_CACHE_SIZE = 128
private const val DISK_CACHE_MAX_FILES = 500
private const val DECODE_TIMEOUT_US = 15_000L

/**
 * Extracts lightweight acoustic amplitude silhouettes for local tracks using sparse-window decoding
 * (`MediaExtractor` + `MediaCodec`) and caches results in memory and internal app cache storage.
 */
@Singleton
class WaveformRepository
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val memory = LruCache<String, List<Float>>(MEMORY_CACHE_SIZE)
    private val cacheDir by lazy { File(context.cacheDir, "waveforms").apply { mkdirs() } }

    /** Fast synchronous in-memory hit when revisiting a recently played track. */
    fun cached(track: Track): List<Float>? {
        if (track.source != SourceMode.LOCAL) return null
        return memory.get(keyFor(track))
    }

    /** Returns the normalized waveform bars for local [track], reading cache or extracting on IO. */
    suspend fun load(track: Track): List<Float>? {
        if (track.source != SourceMode.LOCAL) return null
        val key = keyFor(track)
        memory.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            readDiskCache(key)?.let { cached ->
                memory.put(key, cached)
                return@withContext cached
            }

            val bars = extractLocalWaveform(track) ?: return@withContext null
            memory.put(key, bars)
            writeDiskCache(key, bars)
            bars
        }
    }

    private fun keyFor(track: Track): String =
        waveformCacheKey(
            trackId = track.id,
            path = track.path,
            durationMs = track.durationMs,
            dateModified = track.dateModified,
            clipStartMs = track.clipStartMs,
            clipEndMs = track.clipEndMs,
        )

    private fun readDiskCache(key: String): List<Float>? {
        val file = File(cacheDir, "$key.wf")
        if (!file.isFile) return null
        return runCatching { decodeWaveform(file.readBytes()) }.getOrNull()
    }

    private fun writeDiskCache(key: String, bars: List<Float>) {
        runCatching {
            val file = File(cacheDir, "$key.wf")
            file.writeBytes(encodeWaveform(bars))
            pruneDiskCacheIfNeeded()
        }
    }

    private fun pruneDiskCacheIfNeeded() {
        val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".wf") } ?: return
        if (files.size <= DISK_CACHE_MAX_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - DISK_CACHE_MAX_FILES)
            .forEach { it.delete() }
    }

    private suspend fun extractLocalWaveform(track: Track): List<Float>? {
        var pfd: ParcelFileDescriptor? = null
        val extractor = MediaExtractor()
        try {
            pfd = runCatching { context.contentResolver.openFileDescriptor(track.uri, "r") }.getOrNull()
            if (pfd != null) {
                extractor.setDataSource(pfd.fileDescriptor)
            } else {
                extractor.setDataSource(context, track.uri, null)
            }

            val audioIndex = selectFirstAudioTrack(extractor) ?: return null
            val format = extractor.getTrackFormat(audioIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val containerDurationUs =
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    format.getLong(MediaFormat.KEY_DURATION)
                } else {
                    track.durationMs.coerceAtLeast(0L) * 1_000L
                }
            val startUs = (track.clipStartMs ?: 0L).coerceAtLeast(0L) * 1_000L
            val endUs =
                (track.clipEndMs?.times(1_000L) ?: containerDurationUs)
                    .coerceAtMost(containerDurationUs.takeIf { it > 0L } ?: Long.MAX_VALUE)
            val spanUs = (endUs - startUs).coerceAtLeast(1_000L)

            val rawDecoded = decodeSparseWindows(extractor, format, mime, startUs, spanUs)
            normalizeWaveformPeaks(rawDecoded)?.let { return it }

            // Fallback envelope from compressed packet sizes (handles FFmpeg-only codecs cleanly).
            val rawEnvelope = sampleCompressedEnvelope(extractor, startUs, spanUs)
            return normalizeWaveformPeaks(rawEnvelope)
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { extractor.release() }
            runCatching { pfd?.close() }
        }
    }

    private fun selectFirstAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                extractor.selectTrack(i)
                return i
            }
        }
        return null
    }

    private suspend fun decodeSparseWindows(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        startUs: Long,
        spanUs: Long,
    ): FloatArray {
        val peaks = FloatArray(WAVEFORM_BINS)
        val codec = runCatching { MediaCodec.createDecoderByType(mime) }.getOrNull() ?: return peaks
        val info = MediaCodec.BufferInfo()
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            var pcmEncoding =
                if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                    format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else {
                    AudioFormat.ENCODING_PCM_16BIT
                }

            for (bin in 0 until WAVEFORM_BINS) {
                currentCoroutineContext().ensureActive()
                val targetUs = startUs + (((bin + 0.5f) / WAVEFORM_BINS) * spanUs).toLong()
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                runCatching { codec.flush() }

                var sumSq = 0.0
                var sampleCount = 0
                var packetsFed = 0
                var outputAttempts = 0

                while (outputAttempts < 6) {
                    if (packetsFed < 3) {
                        val inIdx = codec.dequeueInputBuffer(DECODE_TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            val readSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                            if (readSize > 0) {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, readSize, pts, 0)
                                extractor.advance()
                                packetsFed++
                            } else {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                                packetsFed = 3
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, DECODE_TIMEOUT_US)
                    outputAttempts++
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }

                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                val (sq, cnt) = measurePcmEnergy(outBuf, info.offset, info.size, pcmEncoding)
                                sumSq += sq
                                sampleCount += cnt
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (sampleCount >= 512) break
                        }
                    }
                }

                peaks[bin] = if (sampleCount > 0) sqrt(sumSq / sampleCount).toFloat() else 0f
            }
        } catch (_: Throwable) {
            return peaks
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
        return peaks
    }

    private suspend fun sampleCompressedEnvelope(
        extractor: MediaExtractor,
        startUs: Long,
        spanUs: Long,
    ): FloatArray {
        val peaks = FloatArray(WAVEFORM_BINS)
        val scratch = ByteBuffer.allocateDirect(64 * 1024)
        for (bin in 0 until WAVEFORM_BINS) {
            currentCoroutineContext().ensureActive()
            val targetUs = startUs + (((bin + 0.5f) / WAVEFORM_BINS) * spanUs).toLong()
            extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            var totalBytes = 0
            var frames = 0
            for (p in 0 until 4) {
                scratch.clear()
                val size = extractor.readSampleData(scratch, 0)
                if (size <= 0) break
                totalBytes += size
                frames++
                if (!extractor.advance()) break
            }
            peaks[bin] = if (frames > 0) (totalBytes.toFloat() / frames) else 0f
        }
        return peaks
    }

    private fun measurePcmEnergy(
        buffer: ByteBuffer,
        offset: Int,
        size: Int,
        encoding: Int,
    ): Pair<Double, Int> {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        dup.position(offset)
        dup.limit((offset + size).coerceAtMost(dup.capacity()))
        var sumSq = 0.0
        var count = 0

        when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                while (dup.remaining() >= 4) {
                    val sample = dup.float.toDouble().coerceIn(-1.0, 1.0)
                    sumSq += sample * sample
                    count++
                }
            }

            AudioFormat.ENCODING_PCM_8BIT -> {
                while (dup.hasRemaining()) {
                    val sample = ((dup.get().toInt() and 0xFF) - 128) / 128.0
                    sumSq += sample * sample
                    count++
                }
            }

            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                while (dup.remaining() >= 3) {
                    val b0 = dup.get().toInt() and 0xFF
                    val b1 = dup.get().toInt() and 0xFF
                    val b2 = dup.get().toInt()
                    val signed = (b2 shl 16) or (b1 shl 8) or b0
                    val sample = signed / 8_388_608.0
                    sumSq += sample * sample
                    count++
                }
            }

            AudioFormat.ENCODING_PCM_32BIT -> {
                while (dup.remaining() >= 4) {
                    val sample = dup.int / 2_147_483_648.0
                    sumSq += sample * sample
                    count++
                }
            }

            else -> {
                // Default 16-bit signed PCM.
                while (dup.remaining() >= 2) {
                    val sample = abs(dup.short.toInt()) / 32_768.0
                    sumSq += sample * sample
                    count++
                }
            }
        }
        return sumSq to count
    }
}
