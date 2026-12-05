package com.local.offlinemediaplayer.ui.screens.shrinkit

import com.local.offlinemediaplayer.shrinkit.TrimSelection

/** An edit the timeline asks for. [TrimSelection] clamps every one of them. */
sealed interface TimelineEdit {
    data class Seek(
        val ms: Long,
    ) : TimelineEdit

    data class Select(
        val index: Int,
    ) : TimelineEdit

    data class MoveStart(
        val index: Int,
        val ms: Long,
    ) : TimelineEdit

    data class MoveEnd(
        val index: Int,
        val ms: Long,
    ) : TimelineEdit

    data class Shift(
        val index: Int,
        val deltaMs: Long,
    ) : TimelineEdit
}
