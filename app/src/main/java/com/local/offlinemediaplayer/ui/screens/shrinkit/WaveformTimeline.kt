package com.local.offlinemediaplayer.ui.screens.shrinkit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.local.offlinemediaplayer.shrinkit.TrimSelection
import com.local.offlinemediaplayer.ui.theme.inactiveTrack
import kotlin.math.abs

/** What a drag that started at a given point is moving. */
private sealed interface DragTarget {
    data class Start(
        val index: Int,
    ) : DragTarget

    data class End(
        val index: Int,
    ) : DragTarget

    data class Body(
        val index: Int,
        val grabMs: Long,
        val originalStartMs: Long,
    ) : DragTarget

    data object Playhead : DragTarget
}

/**
 * The whole song as one strip: waveform bars, the kept segments highlighted with a handle at each
 * edge, and the playhead.
 *
 * Gestures, decided by where the finger lands:
 *  - near a segment edge (within [HANDLE_TOUCH_DP]) → drag that edge;
 *  - inside a segment → slide the segment, keeping its length;
 *  - anywhere else → scrub the playhead.
 * A tap seeks there and selects the segment under the finger, if any.
 */
@Composable
fun WaveformTimeline(
    selection: TrimSelection,
    selectedIndex: Int,
    waveform: FloatArray?,
    positionMs: Long,
    onEdit: (TimelineEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val handleTouchPx = with(LocalDensity.current) { HANDLE_TOUCH_DP.dp.toPx() }
    // pointerInput blocks are started once; they read the latest values through these.
    val currentSelection = rememberUpdatedState(selection)
    val edit = rememberUpdatedState(onEdit)

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics {
                    contentDescription =
                        "Timeline. ${selection.segments.size} parts selected, ${formatClock(
                            selection.totalMs,
                        )} in total"
                }.timelineGestures(currentSelection, edit, handleTouchPx),
    ) {
        val duration = selection.durationMs.coerceAtLeast(1)
        drawRoundRect(colors.surfaceVariant, size = size, cornerRadius = CornerRadius(12.dp.toPx()))
        drawSegments(selection, selectedIndex, duration, colors)
        drawWaveform(selection, waveform, duration, colors)
        drawHandles(selection, selectedIndex, duration, colors)
        drawPlayhead(positionMs, duration, colors)
    }
}

private fun Modifier.timelineGestures(
    selection: State<TrimSelection>,
    edit: State<(TimelineEdit) -> Unit>,
    handleTouchPx: Float,
): Modifier =
    pointerInput(Unit) {
        detectTapGestures { offset ->
            val ms = xToMs(offset.x, size.width.toFloat(), selection.value.durationMs)
            edit.value(TimelineEdit.Seek(ms))
            val hit = selection.value.indexAt(ms)
            if (hit >= 0) edit.value(TimelineEdit.Select(hit))
        }
    }.pointerInput(Unit) {
        var target: DragTarget = DragTarget.Playhead
        var x = 0f
        detectDragGestures(
            onDragStart = { offset ->
                x = offset.x
                target = pickTarget(selection.value, offset.x, size.width.toFloat(), handleTouchPx)
                target.index()?.let { edit.value(TimelineEdit.Select(it)) }
            },
            onDrag = { change, amount ->
                change.consume()
                x = (x + amount.x).coerceIn(0f, size.width.toFloat())
                val ms = xToMs(x, size.width.toFloat(), selection.value.durationMs)
                dragEdit(target, ms, selection.value)?.let { edit.value(it) }
            },
        )
    }

private fun DragTarget.index(): Int? =
    when (this) {
        is DragTarget.Start -> index
        is DragTarget.End -> index
        is DragTarget.Body -> index
        DragTarget.Playhead -> null
    }

private fun dragEdit(
    target: DragTarget,
    ms: Long,
    selection: TrimSelection,
): TimelineEdit? =
    when (target) {
        is DragTarget.Start -> TimelineEdit.MoveStart(target.index, ms)
        is DragTarget.End -> TimelineEdit.MoveEnd(target.index, ms)
        // Absolute, not incremental: after hitting a neighbour and coming back, the part lines up with the finger.
        is DragTarget.Body ->
            selection.segments.getOrNull(target.index)?.let { current ->
                TimelineEdit.Shift(target.index, target.originalStartMs + (ms - target.grabMs) - current.startMs)
            }
        DragTarget.Playhead -> TimelineEdit.Seek(ms)
    }

private fun DrawScope.drawSegments(
    selection: TrimSelection,
    selectedIndex: Int,
    duration: Long,
    colors: ColorScheme,
) {
    selection.segments.forEachIndexed { i, seg ->
        val left = size.width * seg.startMs / duration
        val right = size.width * seg.endMs / duration
        val alpha = if (i == selectedIndex) 0.35f else 0.18f
        drawRect(colors.primary.copy(alpha = alpha), topLeft = Offset(left, 0f), size = Size(right - left, size.height))
    }
}

/** One bar per bucket, mirrored around the middle; a flat guide line until decoding produces data. */
private fun DrawScope.drawWaveform(
    selection: TrimSelection,
    waveform: FloatArray?,
    duration: Long,
    colors: ColorScheme,
) {
    val mid = size.height / 2
    if (waveform == null || waveform.isEmpty()) {
        drawLine(
            colors.inactiveTrack,
            Offset(0f, mid),
            Offset(size.width, mid),
            strokeWidth = 2.dp.toPx(),
        )
        return
    }
    val step = size.width / waveform.size
    val barWidth = (step * 0.6f).coerceAtLeast(1f)
    val unselected = colors.inactiveTrack
    waveform.forEachIndexed { i, peak ->
        val cx = i * step + step / 2
        val bucketMs = (duration * (i + 0.5f) / waveform.size).toLong()
        val barH = peak.coerceIn(0.04f, 1f) * (size.height * 0.8f)
        drawRect(
            color = if (selection.indexAt(bucketMs) >= 0) colors.primary else unselected,
            topLeft = Offset(cx - barWidth / 2, mid - barH / 2),
            size = Size(barWidth, barH),
        )
    }
}

private fun DrawScope.drawHandles(
    selection: TrimSelection,
    selectedIndex: Int,
    duration: Long,
    colors: ColorScheme,
) {
    val hw = 4.dp.toPx()
    val knob = 7.dp.toPx()
    selection.segments.forEachIndexed { i, seg ->
        val color = if (i == selectedIndex) colors.primary else colors.primary.copy(alpha = 0.7f)
        for (ms in longArrayOf(seg.startMs, seg.endMs)) {
            val x = size.width * ms / duration
            drawRect(color, topLeft = Offset(x - hw / 2, 0f), size = Size(hw, size.height))
            drawCircle(color, radius = knob, center = Offset(x, size.height - knob))
        }
    }
}

private fun DrawScope.drawPlayhead(
    positionMs: Long,
    duration: Long,
    colors: ColorScheme,
) {
    val px = size.width * positionMs.coerceIn(0, duration) / duration
    drawLine(colors.onSurface, Offset(px, 0f), Offset(px, size.height), strokeWidth = 2.dp.toPx())
    drawCircle(colors.onSurface, radius = 5.dp.toPx(), center = Offset(px, 5.dp.toPx()))
}

private const val HANDLE_TOUCH_DP = 24

private fun xToMs(
    x: Float,
    width: Float,
    durationMs: Long,
): Long = if (width <= 0f) 0L else (x / width * durationMs).toLong().coerceIn(0L, durationMs)

/**
 * Edges win over bodies so a short segment can still be resized, and the nearest edge wins when two
 * segments touch.
 */
private fun pickTarget(
    selection: TrimSelection,
    x: Float,
    width: Float,
    touchPx: Float,
): DragTarget {
    if (width <= 0f) return DragTarget.Playhead
    val duration = selection.durationMs.coerceAtLeast(1)
    var best: DragTarget? = null
    var bestDistance = touchPx
    selection.segments.forEachIndexed { i, seg ->
        val startDistance = abs(x - width * seg.startMs / duration)
        if (startDistance <= bestDistance) {
            bestDistance = startDistance
            best = DragTarget.Start(i)
        }
        val endDistance = abs(x - width * seg.endMs / duration)
        if (endDistance <= bestDistance) {
            bestDistance = endDistance
            best = DragTarget.End(i)
        }
    }
    best?.let { return it }
    val ms = xToMs(x, width, selection.durationMs)
    val inside = selection.indexAt(ms)
    return if (inside >= 0) DragTarget.Body(inside, ms, selection.segments[inside].startMs) else DragTarget.Playhead
}
