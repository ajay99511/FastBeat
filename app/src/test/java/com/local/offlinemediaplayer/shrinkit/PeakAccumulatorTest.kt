package com.local.offlinemediaplayer.shrinkit

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PeakAccumulatorTest {
    @Test
    fun `each bucket keeps its loudest sample and the result is normalised`() {
        val acc = PeakAccumulator(bucketCount = 4, durationUs = 4_000)
        acc.add(100, 0.1f)
        acc.add(900, -0.2f) // negative counts by magnitude
        acc.add(1_500, 0.4f)
        acc.add(3_999, 0.1f)
        assertArrayEquals(floatArrayOf(0.5f, 1f, 0f, 0.25f), acc.snapshot(), 1e-6f)
    }

    @Test
    fun `out-of-range times land in the edge buckets instead of crashing`() {
        val acc = PeakAccumulator(bucketCount = 2, durationUs = 1_000)
        acc.add(-50, 0.5f)
        acc.add(5_000, 1f)
        assertArrayEquals(floatArrayOf(0.5f, 1f), acc.snapshot(), 1e-6f)
    }

    @Test
    fun `filledUpTo tracks progress so partial waveforms draw left to right`() {
        val acc = PeakAccumulator(bucketCount = 10, durationUs = 10_000)
        assertEquals(-1, acc.filledUpTo)
        acc.add(3_500, 0.1f)
        assertEquals(3, acc.filledUpTo)
    }

    @Test
    fun `silence stays silent rather than dividing by zero`() {
        val acc = PeakAccumulator(bucketCount = 3, durationUs = 3_000)
        acc.add(0, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), acc.snapshot(), 0f)
    }
}
