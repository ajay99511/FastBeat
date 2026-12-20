package com.local.offlinemediaplayer.model

import androidx.annotation.StringRes
import com.local.offlinemediaplayer.R

/**
 * Why a backup export or import did not happen, phrased once, from string resources.
 *
 * Each case is a different thing the user can do something about, which is why they are not
 * collapsed into "Import failed": a file from a newer app means "update FastBeat", a file that is
 * not a backup means "pick another file", an empty library means "grant media access first".
 */
enum class BackupError(
    @param:StringRes val messageRes: Int,
) {
    NOT_A_BACKUP(R.string.backup_error_not_a_backup),
    TOO_NEW(R.string.backup_error_too_new),
    CORRUPT(R.string.backup_error_corrupt),
    TOO_LARGE(R.string.backup_error_too_large),
    LIBRARY_EMPTY(R.string.backup_error_library_empty),
    NOTHING_TO_BACK_UP(R.string.backup_error_nothing_to_back_up),
    FOLDER_ACCESS_LOST(R.string.backup_error_folder_access_lost),
    NO_SNAPSHOT_IN_FOLDER(R.string.backup_error_no_snapshot_in_folder),
    IO(R.string.backup_error_io),
}

/** Carries a [BackupError] through `Result`/exceptions without losing which one it was. */
class BackupException(
    val error: BackupError,
    cause: Throwable? = null,
) : Exception(error.name, cause)
