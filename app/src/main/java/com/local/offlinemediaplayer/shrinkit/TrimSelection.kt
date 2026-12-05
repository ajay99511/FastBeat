package com.local.offlinemediaplayer.shrinkit

/**
 * One kept portion of the source track, in source-time milliseconds. `endMs` is exclusive.
 */
data class Segment(
    val startMs: Long,
    val endMs: Long,
) {
    val lengthMs: Long get() = endMs - startMs

    operator fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs
}

/**
 * The set of portions the user wants to keep from one track, and every edit rule applied to it.
 *
 * Kept free of Android types so every rule is unit-testable. Two invariants hold after every
 * operation, and the export and preview code relies on both:
 *  1. segments are sorted by start and never overlap, so the output order is the song's order and
 *     no audio is ever duplicated by accident;
 *  2. every segment is at least [MIN_SEGMENT_MS] long and lies inside `0..durationMs`.
 *
 * Edits that would break an invariant are clamped rather than rejected: a drag past a neighbour
 * stops at the neighbour, which is what a finger on a timeline expects.
 */
data class TrimSelection(
    val durationMs: Long,
    val segments: List<Segment> = emptyList(),
) {
    init {
        require(durationMs >= 0) { "durationMs must be >= 0" }
    }

    val totalMs: Long get() = segments.sumOf { it.lengthMs }

    val isEmpty: Boolean get() = segments.isEmpty()

    /** Index of the segment containing [positionMs], or -1. */
    fun indexAt(positionMs: Long): Int = segments.indexOfFirst { positionMs in it }

    /**
     * Adds a segment of [lengthMs] starting at [atMs], fitted into the free gap that contains
     * [atMs] (or the nearest one after it). When nothing after [atMs] has room (the playhead is at
     * the end of the song, say) the segment goes at the end of the last gap before it that does.
     * Returns this unchanged, with index -1, only when no gap of at least [MIN_SEGMENT_MS] exists
     * anywhere. The second value is the index of the new segment.
     */
    fun add(
        atMs: Long,
        lengthMs: Long = DEFAULT_SEGMENT_MS,
    ): Pair<TrimSelection, Int> {
        val length = lengthMs.coerceAtLeast(MIN_SEGMENT_MS)
        val roomy = freeGaps().filter { it.lengthMs >= MIN_SEGMENT_MS }
        val ahead = roomy.firstOrNull { atMs < it.endMs }
        val gap = ahead ?: roomy.lastOrNull() ?: return this to -1
        val start =
            if (ahead != null) {
                atMs.coerceIn(gap.startMs, gap.endMs - MIN_SEGMENT_MS)
            } else {
                (gap.endMs - length).coerceAtLeast(gap.startMs)
            }
        val end = (start + length).coerceAtMost(gap.endMs)
        val added = Segment(start, end)
        val list = (segments + added).sortedBy { it.startMs }
        return copy(segments = list) to list.indexOf(added)
    }

    fun remove(index: Int): TrimSelection =
        if (index !in segments.indices) this else copy(segments = segments.filterIndexed { i, _ -> i != index })

    /** Moves the start of segment [index], clamped between its left neighbour and its own end. */
    fun moveStart(
        index: Int,
        startMs: Long,
    ): TrimSelection {
        val seg = segments.getOrNull(index) ?: return this
        val lower = segments.getOrNull(index - 1)?.endMs ?: 0L
        val upper = seg.endMs - MIN_SEGMENT_MS
        return replace(index, seg.copy(startMs = startMs.coerceIn(lower, upper.coerceAtLeast(lower))))
    }

    /** Moves the end of segment [index], clamped between its own start and its right neighbour. */
    fun moveEnd(
        index: Int,
        endMs: Long,
    ): TrimSelection {
        val seg = segments.getOrNull(index) ?: return this
        val upper = segments.getOrNull(index + 1)?.startMs ?: durationMs
        val lower = seg.startMs + MIN_SEGMENT_MS
        return replace(index, seg.copy(endMs = endMs.coerceIn(lower.coerceAtMost(upper), upper)))
    }

    /** Slides segment [index] keeping its length, clamped between its neighbours. */
    fun shift(
        index: Int,
        deltaMs: Long,
    ): TrimSelection {
        val seg = segments.getOrNull(index) ?: return this
        val lower = segments.getOrNull(index - 1)?.endMs ?: 0L
        val upper = (segments.getOrNull(index + 1)?.startMs ?: durationMs) - seg.lengthMs
        val start = (seg.startMs + deltaMs).coerceIn(lower, upper.coerceAtLeast(lower))
        return replace(index, Segment(start, start + seg.lengthMs))
    }

    /** The unselected stretches of the track, in order. */
    fun freeGaps(): List<Segment> {
        val gaps = mutableListOf<Segment>()
        var cursor = 0L
        for (seg in segments) {
            if (seg.startMs > cursor) gaps += Segment(cursor, seg.startMs)
            cursor = seg.endMs
        }
        if (durationMs > cursor) gaps += Segment(cursor, durationMs)
        return gaps
    }

    /**
     * Maps a position inside the concatenated output back to source time, which is how the
     * timeline's playhead follows a selection preview. Returns null past the end.
     */
    fun sourcePositionOf(
        segmentIndex: Int,
        offsetInSegmentMs: Long,
    ): Long? {
        val seg = segments.getOrNull(segmentIndex) ?: return null
        return (seg.startMs + offsetInSegmentMs).coerceIn(seg.startMs, seg.endMs)
    }

    private fun replace(
        index: Int,
        segment: Segment,
    ): TrimSelection = copy(segments = segments.toMutableList().also { it[index] = segment })

    companion object {
        /** Shorter than this is inaudible as a ringtone and impossible to grab on a timeline. */
        const val MIN_SEGMENT_MS = 500L

        /** The user's own example: "10 sec in the 1st minute, 10 in the second". */
        const val DEFAULT_SEGMENT_MS = 10_000L
    }
}
