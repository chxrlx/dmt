package dev.jyotiraditya.dmt.data.repository

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.inspector.MediaExtractorCompat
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

private const val TAG = "WaveformRepository"
private const val MEMORY_CACHE_SIZE = 128
private const val DISK_CACHE_MAX_FILES = 500
private const val DECODE_TIMEOUT_US = 25_000L
private const val MIN_MAX_INPUT_SIZE = 128 * 1024
private const val MAX_PACKETS_PER_BIN = 10
private const val MAX_OUTPUT_POLLS = 28
private const val MIN_PCM_SAMPLES_PER_BIN = 1024
private const val WARMUP_BIN_DEADLINE_MS = 500L
private const val BIN_DEADLINE_MS = 220L
private const val ENVELOPE_SCRATCH_BYTES = 256 * 1024
private const val MAX_ENVELOPE_SCRATCH_BYTES = 2 * 1024 * 1024

/**
 * Extracts lightweight acoustic amplitude silhouettes for local tracks using sparse-window decoding
 * (Media3 `MediaExtractorCompat` with platform `MediaExtractor` fallback + `MediaCodec`) and caches
 * results in memory and internal app cache storage.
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

    @OptIn(UnstableApi::class)
    private suspend fun extractLocalWaveform(track: Track): List<Float>? {
        runCatching {
            MediaExtractorCompatSource(context, track.uri).use { source ->
                extractFromSource(source, track, sourceLabel = "media3")?.let { return it }
            }
        }.onFailure { err ->
            Log.w(TAG, "media3 extractor failed for ${track.uri}: ${err.message}", err)
        }

        return runCatching {
            PlatformMediaExtractorSource(context, track.uri).use { source ->
                extractFromSource(source, track, sourceLabel = "platform")
            }
        }.onFailure { err ->
            Log.w(TAG, "platform extractor failed for ${track.uri}: ${err.message}", err)
        }.getOrNull()
    }

    private suspend fun extractFromSource(
        source: SampleSource,
        track: Track,
        sourceLabel: String,
    ): List<Float>? {
        val audioIndex = selectFirstAudioTrack(source) ?: return null
        val format = source.getTrackFormat(audioIndex)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        val containerDurationUs =
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).takeIf { it > 0L }
                    ?: track.durationMs.coerceAtLeast(0L) * 1_000L
            } else {
                track.durationMs.coerceAtLeast(0L) * 1_000L
            }
        val startUs = (track.clipStartMs ?: 0L).coerceAtLeast(0L) * 1_000L
        val endUs =
            (track.clipEndMs?.times(1_000L) ?: containerDurationUs)
                .coerceAtMost(containerDurationUs.takeIf { it > 0L } ?: Long.MAX_VALUE)
        val spanUs = (endUs - startUs).coerceAtLeast(1_000L)

        for (candidateMime in candidateMimesForWaveform(mime)) {
            val configured = MediaFormat(format).apply {
                setString(MediaFormat.KEY_MIME, candidateMime)
                val existingMax =
                    if (containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                    } else {
                        0
                    }
                if (existingMax < MIN_MAX_INPUT_SIZE) {
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MIN_MAX_INPUT_SIZE)
                }
            }

            val rawDecoded = decodeSparseWindows(
                source = source,
                format = configured,
                mime = candidateMime,
                startUs = startUs,
                spanUs = spanUs,
                flushBetweenBins = true,
            )
            if (hasSufficientWaveformCoverage(rawDecoded)) {
                normalizeWaveformPeaks(rawDecoded)?.let { bars ->
                    Log.d(TAG, "Decoded waveform via $sourceLabel ($candidateMime) for ${track.uri}")
                    return bars
                }
            }

            if (isDolbyMime(candidateMime) && rawDecoded.any { it > 0f }) {
                val retryDecoded = decodeSparseWindows(
                    source = source,
                    format = configured,
                    mime = candidateMime,
                    startUs = startUs,
                    spanUs = spanUs,
                    flushBetweenBins = false,
                )
                if (hasSufficientWaveformCoverage(retryDecoded)) {
                    normalizeWaveformPeaks(retryDecoded)?.let { bars ->
                        Log.d(TAG, "Decoded waveform via $sourceLabel no-flush retry ($candidateMime) for ${track.uri}")
                        return bars
                    }
                }
            }
        }

        // Fallback envelope from compressed packet sizes (handles FFmpeg-only VBR codecs cleanly).
        val rawEnvelope = sampleCompressedEnvelope(source, startUs, spanUs)
        if (!isInformativeEnvelope(rawEnvelope)) {
            Log.d(TAG, "Rejected uninformative envelope via $sourceLabel ($mime) for ${track.uri}")
            return null
        }
        return normalizeWaveformPeaks(rawEnvelope)
    }

    private fun selectFirstAudioTrack(source: SampleSource): Int? {
        for (i in 0 until source.trackCount) {
            val format = source.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                source.selectTrack(i)
                return i
            }
        }
        return null
    }

    private fun isDolbyMime(mime: String): Boolean {
        val lower = mime.lowercase()
        return lower == "audio/ac4" ||
            lower == "audio/eac3-joc" ||
            lower == "audio/eac3" ||
            lower == "audio/ac3"
    }

    private suspend fun decodeSparseWindows(
        source: SampleSource,
        format: MediaFormat,
        mime: String,
        startUs: Long,
        spanUs: Long,
        flushBetweenBins: Boolean,
    ): FloatArray {
        val peaks = FloatArray(WAVEFORM_BINS)
        val codec = runCatching { MediaCodec.createDecoderByType(mime) }
            .onFailure { Log.w(TAG, "Cannot create decoder for $mime: ${it.message}") }
            .getOrNull() ?: return peaks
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
            var fedAnyInput = false
            var eosSentInPrevBin = false

            for (bin in 0 until WAVEFORM_BINS) {
                currentCoroutineContext().ensureActive()
                val targetUs = startUs + (((bin + 0.5f) / WAVEFORM_BINS) * spanUs).toLong()
                source.seekToPreviousSync(targetUs)
                if (bin > 0 && fedAnyInput && (flushBetweenBins || eosSentInPrevBin)) {
                    runCatching { codec.flush() }
                    eosSentInPrevBin = false
                }

                var sumSq = 0.0
                var sampleCount = 0
                var packetsFed = 0
                var outputPolls = 0
                var emptyPolls = 0
                var eosSent = false
                val deadlineMs =
                    SystemClock.elapsedRealtime() + if (bin == 0) WARMUP_BIN_DEADLINE_MS else BIN_DEADLINE_MS

                while (outputPolls < MAX_OUTPUT_POLLS && SystemClock.elapsedRealtime() < deadlineMs) {
                    if (!eosSent && packetsFed < MAX_PACKETS_PER_BIN) {
                        val inTimeoutUs = if (packetsFed == 0) DECODE_TIMEOUT_US else 5_000L
                        val inIdx = codec.dequeueInputBuffer(inTimeoutUs)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            val sampleSize = source.sampleSize
                            if (inBuf == null) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                            } else if (sampleSize > inBuf.capacity()) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                                source.advance()
                            } else {
                                inBuf.clear()
                                val readSize = runCatching { source.readSampleData(inBuf) }.getOrDefault(-1)
                                if (readSize > 0) {
                                    val pts = source.sampleTimeUs.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inIdx, 0, readSize, pts, 0)
                                    source.advance()
                                    packetsFed++
                                    fedAnyInput = true
                                } else {
                                    codec.queueInputBuffer(
                                        inIdx,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    eosSent = true
                                    fedAnyInput = true
                                    eosSentInPrevBin = true
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, DECODE_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }

                        outIdx >= 0 -> {
                            outputPolls++
                            emptyPolls = 0
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                val (sq, cnt) = measurePcmEnergy(outBuf, info.offset, info.size, pcmEncoding)
                                sumSq += sq
                                sampleCount += cnt
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 ||
                                sampleCount >= MIN_PCM_SAMPLES_PER_BIN
                            ) {
                                break
                            }
                        }

                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            outputPolls++
                            emptyPolls++
                            if (eosSent && emptyPolls >= 4) break
                        }

                        else -> {
                            outputPolls++
                        }
                    }
                }

                peaks[bin] = if (sampleCount > 0) sqrt(sumSq / sampleCount).toFloat() else 0f
            }
        } catch (t: Throwable) {
            Log.w(TAG, "decodeSparseWindows failed for $mime: ${t.message}", t)
            return peaks
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
        return peaks
    }

    private suspend fun sampleCompressedEnvelope(
        source: SampleSource,
        startUs: Long,
        spanUs: Long,
    ): FloatArray {
        val peaks = FloatArray(WAVEFORM_BINS)
        var scratch = ByteBuffer.allocateDirect(ENVELOPE_SCRATCH_BYTES)
        for (bin in 0 until WAVEFORM_BINS) {
            currentCoroutineContext().ensureActive()
            val targetUs = startUs + (((bin + 0.5f) / WAVEFORM_BINS) * spanUs).toLong()
            source.seekToPreviousSync(targetUs)
            var totalBytes = 0
            var frames = 0
            for (p in 0 until 4) {
                val expected = source.sampleSize
                if (expected > scratch.capacity()) {
                    if (expected > MAX_ENVELOPE_SCRATCH_BYTES) break
                    scratch = ByteBuffer.allocateDirect(expected.toInt().coerceAtMost(MAX_ENVELOPE_SCRATCH_BYTES))
                }
                scratch.clear()
                val size = runCatching { source.readSampleData(scratch) }.getOrDefault(-1)
                if (size <= 0) break
                totalBytes += size
                frames++
                if (!source.advance()) break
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

    private interface SampleSource : AutoCloseable {
        val trackCount: Int
        fun getTrackFormat(index: Int): MediaFormat
        fun selectTrack(index: Int)
        fun seekToPreviousSync(timeUs: Long)
        fun readSampleData(buffer: ByteBuffer): Int
        val sampleTimeUs: Long
        val sampleSize: Long
        fun advance(): Boolean
    }

    @OptIn(UnstableApi::class)
    private class MediaExtractorCompatSource(
        context: Context,
        uri: android.net.Uri,
    ) : SampleSource {
        private val extractor = MediaExtractorCompat(
            DefaultExtractorsFactory()
                .setDisableArtworkMetadata(true)
                .setConstantBitrateSeekingEnabled(true),
            DefaultDataSource.Factory(context),
        )

        init {
            extractor.setDataSource(uri, 0L)
        }

        override val trackCount: Int
            get() = extractor.trackCount

        override fun getTrackFormat(index: Int): MediaFormat = extractor.getTrackFormat(index)

        override fun selectTrack(index: Int) = extractor.selectTrack(index)

        override fun seekToPreviousSync(timeUs: Long) =
            extractor.seekTo(timeUs, MediaExtractorCompat.SEEK_TO_PREVIOUS_SYNC)

        override fun readSampleData(buffer: ByteBuffer): Int = extractor.readSampleData(buffer, 0)

        override val sampleTimeUs: Long
            get() = extractor.sampleTime

        override val sampleSize: Long
            get() = extractor.sampleSize

        override fun advance(): Boolean = extractor.advance()

        override fun close() {
            runCatching { extractor.release() }
        }
    }

    private class PlatformMediaExtractorSource(
        context: Context,
        uri: android.net.Uri,
    ) : SampleSource {
        private var pfd: ParcelFileDescriptor? = null
        private val extractor = MediaExtractor()

        init {
            pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            val fd = pfd
            if (fd != null) {
                extractor.setDataSource(fd.fileDescriptor)
            } else {
                extractor.setDataSource(context, uri, null)
            }
        }

        override val trackCount: Int
            get() = extractor.trackCount

        override fun getTrackFormat(index: Int): MediaFormat = extractor.getTrackFormat(index)

        override fun selectTrack(index: Int) = extractor.selectTrack(index)

        override fun seekToPreviousSync(timeUs: Long) =
            extractor.seekTo(timeUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

        override fun readSampleData(buffer: ByteBuffer): Int = extractor.readSampleData(buffer, 0)

        override val sampleTimeUs: Long
            get() = extractor.sampleTime

        override val sampleSize: Long
            get() = extractor.sampleSize

        override fun advance(): Boolean = extractor.advance()

        override fun close() {
            runCatching { extractor.release() }
            runCatching { pfd?.close() }
        }
    }
}
