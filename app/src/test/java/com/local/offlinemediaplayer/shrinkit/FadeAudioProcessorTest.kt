package com.local.offlinemediaplayer.shrinkit

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.local.offlinemediaplayer.shrinkit.FadeAudioProcessor.Companion.fadeGain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FadeAudioProcessorTest {
    @Test
    fun `gain ramps up from silence and down to silence`() {
        assertEquals(0f, fadeGain(0, 1000, 100, 100), 0f)
        assertEquals(0.5f, fadeGain(50, 1000, 100, 100), 1e-6f)
        assertEquals(1f, fadeGain(500, 1000, 100, 100), 0f)
        assertEquals(0f, fadeGain(999, 1000, 100, 100), 0f) // last frame is silent
    }

    @Test
    fun `frames past the expected end stay silent when fading out`() {
        assertEquals(0f, fadeGain(1005, 1000, 0, 100), 0f)
        assertEquals(1f, fadeGain(1005, 1000, 0, 0), 0f)
    }

    @Test
    fun `no fades means unity gain everywhere`() {
        (0L until 1000L step 37).forEach { assertEquals(1f, fadeGain(it, 1000, 0, 0), 0f) }
    }

    @Test
    fun `gain is never outside 0 to 1`() {
        for (frame in 0L..1100L) {
            val g = fadeGain(frame, 1000, 700, 700)
            assertTrue(g in 0f..1f)
        }
    }

    @Test
    fun `fades are capped at half the segment so they cannot overlap`() {
        // 1s segment at 1kHz asking for 2s fades: capped at 500 frames each.
        val p = FadeAudioProcessor(segmentDurationUs = 1_000_000, fadeInUs = 2_000_000, fadeOutUs = 2_000_000)
        p.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT))
        p.flush()
        val out = process(p, ShortArray(1000) { 10_000 })
        assertEquals(0, out[0].toInt())
        // The two ramps meet in the middle: the loudest frame is there and only just below full scale.
        val loudest = out.indices.maxBy { out[it] }
        assertTrue(loudest in 498..501)
        assertTrue(out[loudest] in 9_950..10_000)
        assertEquals(0, out[999].toInt())
    }

    @Test
    fun `16-bit stereo is faded per frame, both channels alike`() {
        val p = FadeAudioProcessor(segmentDurationUs = 1_000_000, fadeInUs = 100_000, fadeOutUs = 0)
        p.configure(AudioProcessor.AudioFormat(1000, 2, C.ENCODING_PCM_16BIT))
        p.flush()
        val out = process(p, ShortArray(2000) { 20_000 })
        assertEquals(0, out[0].toInt())
        assertEquals(out[100].toInt(), out[101].toInt()) // L and R of frame 50
        assertEquals(10_000, out[100].toInt())
        assertEquals(20_000, out[1998].toInt()) // untouched after the fade-in
    }

    @Test
    fun `flush restarts the fade, as at the start of each segment`() {
        val p = FadeAudioProcessor(segmentDurationUs = 1_000_000, fadeInUs = 100_000, fadeOutUs = 0)
        p.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT))
        p.flush()
        process(p, ShortArray(500) { 1000 })
        p.flush()
        assertEquals(0, process(p, ShortArray(10) { 1000 })[0].toInt())
    }

    @Test
    fun `unsupported encodings and zero fades leave the processor inactive`() {
        val p = FadeAudioProcessor(1_000_000, 100_000, 100_000)
        p.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_24BIT))
        assertFalse(p.isActive)
        val none = FadeAudioProcessor(1_000_000, 0, 0)
        none.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        assertFalse(none.isActive)
    }

    private fun process(
        p: FadeAudioProcessor,
        samples: ShortArray,
    ): ShortArray {
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it) }
        input.flip()
        p.queueInput(input)
        val output = p.output.order(ByteOrder.nativeOrder())
        return ShortArray(output.remaining() / 2) { output.getShort() }
    }
}
