package com.local.offlinemediaplayer.shrinkit

import android.net.Uri

/**
 * Any audio file on the device as Shrink-it sees it.
 *
 * Deliberately NOT [com.local.offlinemediaplayer.model.MediaFile] from the music library: that
 * list is filtered to `IS_MUSIC != 0` and at least 45 seconds, which by design hides every
 * ringtone. Shrink-it's whole point is to show those short files, so it reads MediaStore itself.
 */
data class AudioClip(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String?,
    val durationMs: Long,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val albumId: Long,
    /** MediaStore RELATIVE_PATH (API 29+) or the parent of DATA below it; "" when unknown. */
    val folder: String,
) {
    /** The app's simplification, as agreed: anything under a minute counts as a ringtone. */
    val isRingtone: Boolean get() = isRingtoneLength(durationMs)

    /** True for files Shrink-it itself saved, i.e. those in [ClipStore.FOLDER]. */
    val isMadeHere: Boolean get() = isInShrinkItFolder(folder)
}

const val RINGTONE_MAX_MS = 60_000L

fun isRingtoneLength(durationMs: Long): Boolean = durationMs in 1 until RINGTONE_MAX_MS

/** Accepts both `Ringtones/FastBeat/` (RELATIVE_PATH) and a legacy absolute parent directory. */
fun isInShrinkItFolder(folder: String): Boolean {
    val normalized = folder.trimEnd('/').lowercase()
    return normalized == ClipStore.FOLDER.lowercase() || normalized.endsWith("/" + ClipStore.FOLDER.lowercase())
}

enum class ClipFilter {
    ALL,
    RINGTONES,
    SONGS,
    MADE_HERE,
    ;

    fun accepts(clip: AudioClip): Boolean =
        when (this) {
            ALL -> true
            RINGTONES -> clip.isRingtone
            SONGS -> !clip.isRingtone
            MADE_HERE -> clip.isMadeHere
        }
}

/** Filter + case-insensitive search over title, artist and file name, newest first. */
fun List<AudioClip>.filtered(
    filter: ClipFilter,
    query: String,
): List<AudioClip> {
    val q = query.trim()
    return asSequence()
        .filter(filter::accepts)
        .filter {
            q.isEmpty() ||
                it.title.contains(q, ignoreCase = true) ||
                it.artist?.contains(q, ignoreCase = true) == true ||
                it.displayName.contains(q, ignoreCase = true)
        }.sortedByDescending { it.dateAddedSec }
        .toList()
}
