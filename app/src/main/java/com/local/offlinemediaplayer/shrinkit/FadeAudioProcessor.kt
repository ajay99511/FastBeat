package com.local.offlinemediaplayer.shrinkit

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Linear fade-in and fade-out over one exported segment.
 *
 * WHY: cutting audio at an arbitrary sample almost never lands on a zero crossing, so every join
 * between two segments produces an audible click. A ramp of a few tens of milliseconds removes it
 * without being heard as a fade. The first and last segment can additionally get a longer, audible
 * fade when the user asks for one.
 *
 * One instance per segment: Transformer builds a fresh processing pipeline for each item of a
 * sequence and flushes it before use, so the frame counter restarts at every segment. Formats other
 * than 16-bit and float PCM leave the processor inactive (audio passes through untouched) rather than
 * failing the export.
 */
@OptIn(UnstableApi::class)
class FadeAudioProcessor(
    private val segmentDurationUs: Long,
    private val fadeInUs: Long,
    private val fadeOutUs: Long,
) : BaseAudioProcessor() {
    private var totalFrames = 0L
    private var fadeInFrames = 0L
    private var fadeOutFrames = 0L
    private var framesSeen = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported =
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported || (fadeInUs <= 0 && fadeOutUs <= 0)) return AudioProcessor.AudioFormat.NOT_SET
        val rate = inputAudioFormat.sampleRate.toLong()
        totalFrames = segmentDurationUs * rate / US_PER_SECOND
        // A fade may never take more than half the segment, or the two would overlap.
        val cap = totalFrames / 2
        fadeInFrames = (fadeInUs * rate / US_PER_SECOND).coerceAtMost(cap)
        fadeOutFrames = (fadeOutUs * rate / US_PER_SECOND).coerceAtMost(cap)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val format = inputAudioFormat
        val bytesPerFrame = format.bytesPerFrame
        val channels = format.channelCount
        val output = replaceOutputBuffer(remaining)
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val frames = remaining / bytesPerFrame
        repeat(frames) {
            val gain = fadeGain(framesSeen, totalFrames, fadeInFrames, fadeOutFrames)
            repeat(channels) {
                if (format.encoding == C.ENCODING_PCM_16BIT) {
                    output.putShort((input.getShort() * gain).toInt().toShort())
                } else {
                    output.putFloat(input.getFloat() * gain)
                }
            }
            framesSeen++
        }
        // Copy through any trailing partial frame untouched (should not happen with PCM).
        while (input.hasRemaining()) output.put(input.get())
        output.flip()
    }

    override fun onFlush() {
        framesSeen = 0
    }

    override fun onReset() {
        framesSeen = 0
        totalFrames = 0
        fadeInFrames = 0
        fadeOutFrames = 0
    }

    companion object {
        private const val US_PER_SECOND = 1_000_000L

        /** Ramp applied at every join; short enough to be inaudible as a fade. */
        const val JOIN_FADE_US = 15_000L

        /** The audible fade used when the user turns on "Fade in & out". */
        const val SOFT_FADE_US = 1_500_000L

        /**
         * Gain in `0..1` for frame [frame] of a segment of [totalFrames]. Frames at or beyond the
         * expected end are silent, so a decoder that delivers a few extra frames cannot undo the fade.
         */
        fun fadeGain(
            frame: Long,
            totalFrames: Long,
            fadeInFrames: Long,
            fadeOutFrames: Long,
        ): Float {
            if (totalFrames <= 0) return 1f
            if (frame >= totalFrames) return if (fadeOutFrames > 0) 0f else 1f
            val inGain = if (fadeInFrames > 0 && frame < fadeInFrames) frame.toFloat() / fadeInFrames else 1f
            val framesLeft = totalFrames - frame
            val outGain =
                if (fadeOutFrames > 0 &&
                    framesLeft <= fadeOutFrames
                ) {
                    (framesLeft - 1).toFloat() / fadeOutFrames
                } else {
                    1f
                }
            return minOf(inGain, outGain).coerceIn(0f, 1f)
        }
    }
}
