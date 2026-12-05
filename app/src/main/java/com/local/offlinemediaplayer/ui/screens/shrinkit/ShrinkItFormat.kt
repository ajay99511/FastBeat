package com.local.offlinemediaplayer.ui.screens.shrinkit

import java.util.Locale

/** `m:ss.t` — tenths matter when cutting a ringtone. */
fun formatClock(ms: Long): String {
    val clamped = ms.coerceAtLeast(0)
    val minutes = clamped / 60_000
    val seconds = (clamped / 1000) % 60
    val tenths = (clamped / 100) % 10
    return String.format(Locale.ROOT, "%d:%02d.%d", minutes, seconds, tenths)
}

/** `12.3s` — clip lengths read better in seconds than as a clock. */
internal fun formatSeconds(ms: Long): String = String.format(Locale.ROOT, "%.1fs", ms / 1000.0)
