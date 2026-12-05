package com.local.offlinemediaplayer.shrinkit

import com.local.offlinemediaplayer.shrinkit.TrimSelection.Companion.MIN_SEGMENT_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The editing rules. Export and preview both assume the two invariants documented on
 * [TrimSelection] — sorted & non-overlapping, and every segment in range and >= the minimum — so
 * most tests here end by checking them via [assertInvariants].
 */
class TrimSelectionTest {
    private val fourMinutes = 240_000L

    private fun assertInvariants(sel: TrimSelection) {
        sel.segments.forEach {
            assertTrue("in range: $it", it.startMs >= 0 && it.endMs <= sel.durationMs)
            assertTrue("min length: $it", it.lengthMs >= MIN_SEGMENT_MS)
        }
        sel.segments.zipWithNext().forEach { (a, b) -> assertTrue("sorted, no overlap: $a $b", a.endMs <= b.startMs) }
    }

    @Test
    fun `the user's example - ten seconds from each of the first three minutes`() {
        var sel = TrimSelection(fourMinutes)
        listOf(5_000L, 65_000L, 125_000L).forEach { sel = sel.add(it).first }
        assertEquals(listOf(Segment(5_000, 15_000), Segment(65_000, 75_000), Segment(125_000, 135_000)), sel.segments)
        assertEquals(30_000L, sel.totalMs)
        assertInvariants(sel)
    }

    @Test
    fun `segments added out of order are kept in song order`() {
        val (sel, index) = TrimSelection(fourMinutes).add(100_000).first.add(10_000)
        assertEquals(0, index)
        assertEquals(10_000L, sel.segments.first().startMs)
        assertInvariants(sel)
    }

    @Test
    fun `add fits into the gap before the next segment instead of overlapping it`() {
        val base = TrimSelection(fourMinutes).add(20_000).first // 20s..30s
        val (sel, _) = base.add(15_000) // wants 15..25, gap ends at 20
        assertEquals(Segment(15_000, 20_000), sel.segments.first())
        assertInvariants(sel)
    }

    @Test
    fun `add near the end of the song is clamped to the duration`() {
        val (sel, _) = TrimSelection(30_000).add(25_000)
        assertEquals(Segment(25_000, 30_000), sel.segments.single())
    }

    @Test
    fun `add at the very end still yields a minimum-length segment`() {
        val (sel, _) = TrimSelection(30_000).add(30_000 - 100)
        // The position is past the last valid start, so the segment backs up to fit.
        assertEquals(Segment(30_000 - MIN_SEGMENT_MS, 30_000), sel.segments.single())
    }

    @Test
    fun `add with the playhead at the song end uses the last free gap before it`() {
        // Last part runs to the end of the song; free space is only earlier.
        val base = TrimSelection(100_000).add(80_000, 20_000).first
        val (sel, index) = base.add(100_000)
        assertEquals(0, index)
        assertEquals(Segment(70_000, 80_000), sel.segments.first()) // butts up against the existing part
        assertInvariants(sel)
    }

    @Test
    fun `fallback gap shorter than the requested length is filled, not overrun`() {
        val base = TrimSelection(100_000).add(0, 96_000).first // only 96s..100s is free
        val (sel, index) = base.add(100_000) // wants 10s, only 4s exist
        assertEquals(1, index)
        assertEquals(Segment(96_000, 100_000), sel.segments.last())
        assertInvariants(sel)
    }

    @Test
    fun `add reports no room when the whole track is selected`() {
        val full = TrimSelection(5_000).add(0, 5_000).first
        val (same, index) = full.add(1_000)
        assertEquals(-1, index)
        assertSame(full, same)
    }

    @Test
    fun `dragging a start past the left neighbour stops at the neighbour`() {
        val sel =
            TrimSelection(fourMinutes)
                .add(10_000)
                .first
                .add(40_000)
                .first
        val moved = sel.moveStart(1, 0)
        assertEquals(20_000L, moved.segments[1].startMs)
        assertInvariants(moved)
    }

    @Test
    fun `dragging a start past its own end keeps the minimum length`() {
        val sel = TrimSelection(fourMinutes).add(10_000).first
        val moved = sel.moveStart(0, 50_000)
        assertEquals(Segment(20_000 - MIN_SEGMENT_MS, 20_000), moved.segments.single())
    }

    @Test
    fun `dragging an end past the right neighbour and past the song end is clamped`() {
        val sel =
            TrimSelection(fourMinutes)
                .add(10_000)
                .first
                .add(40_000)
                .first
        assertEquals(40_000L, sel.moveEnd(0, 99_000).segments[0].endMs)
        assertEquals(fourMinutes, sel.moveEnd(1, fourMinutes * 2).segments[1].endMs)
        assertInvariants(sel.moveEnd(0, 99_000))
    }

    @Test
    fun `shift keeps the length and stops at neighbours and bounds`() {
        val sel =
            TrimSelection(fourMinutes)
                .add(10_000)
                .first
                .add(40_000)
                .first
        assertEquals(Segment(25_000, 35_000), sel.shift(0, 15_000).segments[0]) // room before the neighbour at 40
        assertEquals(Segment(30_000, 40_000), sel.shift(0, 60_000).segments[0]) // clamped against neighbour
        assertEquals(Segment(0, 10_000), sel.shift(0, -60_000).segments[0]) // clamped at 0
        assertEquals(Segment(fourMinutes - 10_000, fourMinutes), sel.shift(1, fourMinutes).segments[1])
    }

    @Test
    fun `invalid indexes are no-ops`() {
        val sel = TrimSelection(fourMinutes).add(10_000).first
        assertSame(sel, sel.moveStart(5, 0))
        assertSame(sel, sel.moveEnd(-1, 0))
        assertSame(sel, sel.shift(3, 10))
        assertSame(sel, sel.remove(9))
    }

    @Test
    fun `free gaps are the complement of the selection`() {
        val sel =
            TrimSelection(100_000)
                .add(0, 10_000)
                .first
                .add(50_000)
                .first
        assertEquals(listOf(Segment(10_000, 50_000), Segment(60_000, 100_000)), sel.freeGaps())
    }

    @Test
    fun `output position maps back to source time and clamps inside the segment`() {
        val sel = TrimSelection(fourMinutes).add(60_000).first
        assertEquals(63_000L, sel.sourcePositionOf(0, 3_000))
        assertEquals(70_000L, sel.sourcePositionOf(0, 99_000))
        assertEquals(null, sel.sourcePositionOf(4, 0))
    }

    @Test
    fun `indexAt treats the end as exclusive`() {
        val sel = TrimSelection(fourMinutes).add(10_000).first
        assertEquals(0, sel.indexAt(10_000))
        assertEquals(-1, sel.indexAt(20_000))
    }
}
