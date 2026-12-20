package com.local.offlinemediaplayer.data.backup

import java.util.Locale
import kotlin.math.abs

/**
 * The device-independent identity of a media file inside a backup: `displayName|size`.
 *
 * A MediaStore `_ID` means nothing on another device and is not promised to survive a rescan on
 * this one, so a backup never stores it (plan DR-A2). File name plus exact byte size identifies the
 * overwhelming majority of real files; the name is lower-cased because some file systems and copy
 * tools change its case. Duration is deliberately NOT part of the key — it is 0 for images and
 * missing for some files — and is used only to break ties (see [MediaResolver]).
 */
@JvmInline
internal value class MediaKey(
    val value: String,
) {
    companion object {
        /** null when [displayName] is blank: a nameless file cannot be identified, only guessed at. */
        fun of(
            displayName: String,
            size: Long,
        ): MediaKey? =
            displayName
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let { MediaKey("${it.lowercase(Locale.ROOT)}|$size") }
    }
}

/**
 * One file in the device's current library, reduced to the fields identity needs.
 *
 * Kept separate from `MediaFile` on purpose: `MediaFile` carries an `android.net.Uri`, and keeping
 * this file free of Android types is what lets the resolver — the riskiest logic in the backup
 * feature — be tested on the plain JVM in CI.
 */
internal data class LibraryEntry(
    val id: Long,
    val displayName: String,
    val size: Long,
    val durationMs: Long,
)

/**
 * Maps the media listed in a backup onto files present on this device.
 *
 * The one rule that matters: **an ambiguous match is reported as unmatched, never guessed.** When
 * two library files share a key, the candidate whose duration agrees is taken; if that still leaves
 * zero or several, the entry is skipped. A skipped row is visible in the import summary; a row
 * attached to the wrong song is invisible corruption.
 */
internal object MediaResolver {
    /**
     * Durations read by different MediaStore versions for the same file can differ by a few
     * milliseconds; a second is far below any real difference between two distinct tracks.
     */
    private const val DURATION_TOLERANCE_MS = 1_000L

    data class Resolution(
        /** Backup media index -> local MediaStore id, for matched entries only. */
        val byIndex: Map<Int, Long>,
        val matched: Int,
        val unmatched: Int,
    )

    fun resolve(
        exported: List<BackupMedia>,
        library: Collection<LibraryEntry>,
    ): Resolution {
        val candidatesByKey =
            library
                .mapNotNull { entry -> MediaKey.of(entry.displayName, entry.size)?.let { it to entry } }
                .groupBy(keySelector = { it.first }, valueTransform = { it.second })

        val byIndex = mutableMapOf<Int, Long>()
        exported.forEachIndexed { index, media ->
            val candidates = MediaKey.of(media.displayName, media.size)?.let(candidatesByKey::get).orEmpty()
            val pick =
                candidates.singleOrNull()
                    ?: candidates.singleOrNull { abs(it.durationMs - media.durationMs) <= DURATION_TOLERANCE_MS }
            if (pick != null) byIndex[index] = pick.id
        }
        return Resolution(byIndex = byIndex, matched = byIndex.size, unmatched = exported.size - byIndex.size)
    }
}
