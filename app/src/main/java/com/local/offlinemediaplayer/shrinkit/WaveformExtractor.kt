package com.local.offlinemediaplayer.shrinkit

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Reduces PCM samples to one peak amplitude (0..1) per time bucket. Pure, so it is unit-tested;
 * [WaveformExtractor] only feeds it.
 */
class PeakAccumulator(
    val bucketCount: Int,
    private val durationUs: Long,
) {
    private val peaks = FloatArray(bucketCount)

    /** Highest bucket that has received data, so partial waveforms render left to right. */
    var filledUpTo: Int = -1
        private set

    fun add(
        timeUs: Long,
        amplitude: Float,
    ) {
        if (durationUs <= 0) return
        val bucket = ((timeUs.coerceAtLeast(0) * bucketCount) / durationUs).toInt().coerceIn(0, bucketCount - 1)
        val a = abs(amplitude).coerceAtMost(1f)
        if (a > peaks[bucket]) peaks[bucket] = a
        if (bucket > filledUpTo) filledUpTo = bucket
    }

    /**
     * A copy normalised so the loudest bucket is 1: mastered tracks differ in loudness by a lot, and
     * an un-normalised quiet song would draw as a flat line.
     */
    fun snapshot(): FloatArray {
        val max = peaks.maxOrNull() ?: 0f
        return if (max <= 0f) peaks.copyOf() else FloatArray(bucketCount) { peaks[it] / max }
    }
}

/**
 * Decodes a track with the platform codec and emits its waveform progressively.
 *
 * Every frame is decoded (MP3 and AAC frames depend on their neighbours, so skipping is not safe),
 * but only one sample in [SAMPLE_STRIDE] per channel-frame is inspected, which keeps the reduction
 * cheap. Any failure ends the flow quietly: the waveform is decoration, and the editor works on a
 * plain timeline without it.
 */
@Singleton
class WaveformExtractor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private companion object {
            const val TAG = "WaveformExtractor"
            const val US_PER_MS = 1000L
        }

        fun extract(
            uri: Uri,
            durationMs: Long,
            buckets: Int,
        ): Flow<FloatArray> =
            channelFlow {
                val extractor = MediaExtractor()
                var codec: MediaCodec? = null
                try {
                    extractor.setDataSource(context, uri, null)
                    val track =
                        (0 until extractor.trackCount).firstOrNull {
                            extractor.getTrackFormat(it).mime()?.startsWith("audio/") == true
                        } ?: return@channelFlow
                    extractor.selectTrack(track)
                    val format = extractor.getTrackFormat(track)
                    val mime = format.mime() ?: return@channelFlow
                    val durationUs =
                        if (format.containsKey(MediaFormat.KEY_DURATION)) {
                            format.getLong(MediaFormat.KEY_DURATION)
                        } else {
                            durationMs * US_PER_MS
                        }
                    val acc = PeakAccumulator(buckets, durationUs)
                    codec = MediaCodec.createDecoderByType(mime).apply { configure(format, null, null, 0) }
                    codec.start()
                    DecodeSession(extractor, codec, acc).run { send(it) }
                    send(acc.snapshot())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Waveform unavailable for $uri", e)
                } finally {
                    runCatching { codec?.stop() }
                    runCatching { codec?.release() }
                    extractor.release()
                }
            }.flowOn(Dispatchers.Default)

        private fun MediaFormat.mime(): String? = getString(MediaFormat.KEY_MIME)
    }

/**
 * One synchronous MediaCodec decode loop: feed compressed samples in, read PCM out, reduce it into
 * the accumulator. Split out of [WaveformExtractor] so each step is small enough to read.
 */
private class DecodeSession(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    private val acc: PeakAccumulator,
) {
    private companion object {
        const val TIMEOUT_US = 10_000L
        const val SAMPLE_STRIDE = 16
        const val EMIT_EVERY_BUCKETS = 12
        const val PCM16_MAX = 32768f
        const val MAX_IDLE_LOOPS = 500
        const val DEFAULT_SAMPLE_RATE = 44_100
        const val US_PER_SECOND = 1_000_000L
        const val BYTES_FLOAT = 4
        const val BYTES_PCM16 = 2
    }

    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var outputDone = false
    private var isFloat = false
    private var channels = 1
    private var sampleRate = DEFAULT_SAMPLE_RATE
    private var lastEmitted = -1
    private var idleLoops = 0

    suspend fun run(emitPartial: suspend (FloatArray) -> Unit) {
        // A codec that never flags end-of-stream is cut off after MAX_IDLE_LOOPS empty polls.
        while (!outputDone && idleLoops < MAX_IDLE_LOOPS) {
            currentCoroutineContext().ensureActive()
            if (!inputDone) feedInput()
            if (drainOutput() && acc.filledUpTo - lastEmitted >= EMIT_EVERY_BUCKETS) {
                lastEmitted = acc.filledUpTo
                emitPartial(acc.snapshot())
            }
        }
    }

    private fun feedInput() {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return
        val buffer = codec.getInputBuffer(index)
        val size = if (buffer == null) -1 else extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
        } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }

    /** Returns true when a PCM buffer was consumed. */
    private fun drainOutput(): Boolean {
        val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            readFormat(codec.outputFormat)
            return false
        }
        if (index < 0) {
            if (inputDone) idleLoops++
            return false
        }
        idleLoops = 0
        val buffer = codec.getOutputBuffer(index)
        if (buffer != null && info.size > 0) {
            buffer.position(info.offset)
            buffer.limit(info.offset + info.size)
            readPeaks(buffer.order(ByteOrder.nativeOrder()), info.presentationTimeUs)
        }
        codec.releaseOutputBuffer(index, false)
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
        return true
    }

    private fun readFormat(format: MediaFormat) {
        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
        isFloat = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
    }

    /** Inspects the first channel of every [SAMPLE_STRIDE]-th frame. */
    private fun readPeaks(
        buffer: ByteBuffer,
        startUs: Long,
    ) {
        val frameBytes = (if (isFloat) BYTES_FLOAT else BYTES_PCM16) * channels
        val frames = buffer.remaining() / frameBytes
        val base = buffer.position()
        var frame = 0
        while (frame < frames) {
            val pos = base + frame * frameBytes
            val amp = if (isFloat) buffer.getFloat(pos) else buffer.getShort(pos) / PCM16_MAX
            acc.add(startUs + frame * US_PER_SECOND / sampleRate, amp)
            frame += SAMPLE_STRIDE
        }
    }
}
