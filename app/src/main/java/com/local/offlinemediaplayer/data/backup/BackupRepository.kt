package com.local.offlinemediaplayer.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import androidx.room.withTransaction
import com.local.offlinemediaplayer.data.AppPreferencesManager
import com.local.offlinemediaplayer.data.backup.BackupMapping.hasUserData
import com.local.offlinemediaplayer.data.db.AppDatabase
import com.local.offlinemediaplayer.model.BackupError
import com.local.offlinemediaplayer.model.BackupException
import com.local.offlinemediaplayer.repository.MediaRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ExportSummary(
    val mediaCount: Int,
    val bytes: Int,
    /** Rows left out because their media is no longer on the device (no content key exists for them). */
    val skippedRows: Int,
)

data class ImportSummary(
    val matched: Int,
    val unmatched: Int,
    val counts: ImportCounts,
)

/**
 * The Android-facing half of backup and restore: the database read, and the manual and automatic
 * backup operations the Backup screen offers. Rules live in the pure classes beside this one
 * ([BackupMapping], [MediaResolver], [BackupCodec]); SAF mechanics live in [BackupFiles].
 *
 * **Nothing here opens a network path.** A backup is a file written to a location the user chose
 * through the system picker; `INTERNET` stays stripped from the manifest.
 *
 * One [Mutex] serialises every operation, so an automatic backup fired by the app going to the
 * background can never interleave with an import the user started a moment earlier.
 */
@Suppress("TooManyFunctions") // nine public operations of one feature plus their shared plumbing; SAF already split out
@Singleton
class BackupRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val db: AppDatabase,
        private val prefs: AppPreferencesManager,
        private val mediaRepository: MediaRepository,
    ) {
        private val mutex = Mutex()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val files = BackupFiles(context.contentResolver)

        // ------------------------------------------------------------------ manual export / import

        suspend fun export(target: Uri): Result<ExportSummary> =
            locked {
                val built = buildSnapshot()
                if (!built.snapshot.hasUserData()) throw BackupException(BackupError.NOTHING_TO_BACK_UP)
                val bytes = BackupCodec.encode(built.snapshot).toByteArray(Charsets.UTF_8)
                files.write(target, bytes)
                Log.i(TAG, "Exported ${built.snapshot.media.size} media, ${bytes.size} B, ${built.skippedRows} skipped")
                ExportSummary(built.snapshot.media.size, bytes.size, built.skippedRows)
            }

        suspend fun import(source: Uri): Result<ImportSummary> = locked { importFrom(source) }

        // ------------------------------------------------------------------ automatic backups

        /**
         * Called whenever the app leaves the foreground. Throttled to one snapshot per
         * [AUTO_BACKUP_INTERVAL_MS], so it costs nothing on the common path. Fire-and-forget: a
         * failure is logged and shown on the Backup screen, never thrown at the Activity.
         */
        fun onAppBackgrounded() {
            scope.launch {
                writeAutoBackup(force = false).onFailure { Log.w(TAG, "Automatic backup skipped: ${it.message}") }
            }
        }

        /** Writes a snapshot to the chosen folder now (`force`), or only if the last one is old enough. */
        suspend fun writeAutoBackup(force: Boolean): Result<ExportSummary?> =
            locked {
                val folder = prefs.getAutoBackupFolder()?.let(Uri::parse) ?: return@locked null
                val now = System.currentTimeMillis()
                if (!force && now - prefs.getLastAutoBackupAt() < AUTO_BACKUP_INTERVAL_MS) return@locked null
                if (!files.hasGrant(folder)) throw BackupException(BackupError.FOLDER_ACCESS_LOST)

                val built = buildSnapshot()
                // Never write an empty snapshot: on a fresh install it would start rotating the
                // user's real backups out of the folder before they have had a chance to restore one.
                if (!built.snapshot.hasUserData()) {
                    if (force) throw BackupException(BackupError.NOTHING_TO_BACK_UP)
                    return@locked null
                }
                val bytes = BackupCodec.encode(built.snapshot).toByteArray(Charsets.UTF_8)
                val name = BackupFiles.AUTO_PREFIX + fileStamp(now) + ".json"
                files.write(files.createIn(folder, name, MIME_JSON), bytes)
                files.pruneAutomatic(folder, AUTO_BACKUPS_KEPT)
                prefs.setLastAutoBackupAt(now)
                Log.i(TAG, "Automatic backup written: $name (${bytes.size} bytes)")
                ExportSummary(built.snapshot.media.size, bytes.size, built.skippedRows)
            }

        /**
         * Points automatic backups at [tree], taking a persistable grant so the folder stays
         * writable across reboots. Returns the newest FastBeat backup already in the folder, so the
         * UI can offer to restore it — the reinstall path.
         */
        suspend fun setAutoBackupFolder(tree: Uri): Result<FolderSnapshot?> =
            locked {
                prefs
                    .getAutoBackupFolder()
                    ?.let(Uri::parse)
                    ?.takeIf { it != tree }
                    ?.let(files::releaseGrant)
                files.takeGrant(tree)
                prefs.setAutoBackupFolder(tree.toString())
                prefs.setLastAutoBackupAt(0L)
                files.latestIn(tree)
            }

        suspend fun disableAutoBackup() {
            mutex.withLock {
                prefs.getAutoBackupFolder()?.let(Uri::parse)?.let(files::releaseGrant)
                prefs.setAutoBackupFolder(null)
                prefs.setLastAutoBackupAt(0L)
            }
        }

        /** Restores the newest backup in the automatic-backup folder — what a user does after reinstalling. */
        suspend fun restoreLatestFromFolder(): Result<ImportSummary> =
            locked {
                val folder =
                    prefs.getAutoBackupFolder()?.let(Uri::parse)
                        ?: throw BackupException(BackupError.FOLDER_ACCESS_LOST)
                if (!files.hasGrant(folder)) throw BackupException(BackupError.FOLDER_ACCESS_LOST)
                val latest = files.latestIn(folder) ?: throw BackupException(BackupError.NO_SNAPSHOT_IN_FOLDER)
                importFrom(latest.uri)
            }

        /** The chosen folder's display name and whether it is still writable; null when automatic backup is off. */
        fun folderStatus(folderUri: String?): Pair<String, Boolean>? =
            folderUri?.let(Uri::parse)?.let { folder ->
                (files.displayName(folder) ?: folderUri) to files.hasGrant(folder)
            }

        // ------------------------------------------------------------------ internals

        private suspend fun <T> locked(block: suspend () -> T): Result<T> =
            mutex.withLock {
                withContext(Dispatchers.IO) {
                    try {
                        Result.success(block())
                    } catch (e: BackupException) {
                        Log.e(TAG, "Backup operation failed: ${e.error}", e)
                        Result.failure(e)
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Backup folder or file access denied", e)
                        Result.failure(BackupException(BackupError.FOLDER_ACCESS_LOST, e))
                    } catch (e: IOException) {
                        Log.e(TAG, "Backup I/O failed", e)
                        Result.failure(BackupException(BackupError.IO, e))
                    } catch (e: IllegalArgumentException) {
                        // DocumentsContract throws this for a tree URI whose provider has gone away.
                        Log.e(TAG, "Backup document operation rejected", e)
                        Result.failure(BackupException(BackupError.IO, e))
                    }
                }
            }

        private suspend fun importFrom(source: Uri): ImportSummary {
            val snapshot = BackupCodec.decode(files.readText(source)).getOrThrow()
            val library = library()
            if (library.isEmpty()) throw BackupException(BackupError.LIBRARY_EMPTY)

            val resolution = MediaResolver.resolve(snapshot.media, library.values)
            val counts = BackupImporter.apply(db, BackupMapping.toLocal(snapshot, resolution.byIndex))
            // DataStore cannot join a Room transaction, so settings are applied only after the
            // database commit succeeded: a failed import never leaves new settings over old data.
            prefs.importBackupPreferences(snapshot.preferences)
            Log.i(TAG, "Imported: ${resolution.matched} matched, ${resolution.unmatched} unmatched, $counts")
            return ImportSummary(resolution.matched, resolution.unmatched, counts)
        }

        private suspend fun buildSnapshot(): BackupMapping.Built {
            val library = library()
            if (library.isEmpty()) throw BackupException(BackupError.LIBRARY_EMPTY)
            val dao = db.mediaDao()
            // One transaction, so the snapshot is a consistent moment even while playback keeps writing.
            val rows =
                db.withTransaction {
                    BackupRows(
                        history = dao.getAllHistory(),
                        analytics = dao.getAllAnalytics(),
                        dailyPlaytime = dao.getAllDailyPlaytimeOnce(),
                        playEvents = dao.getAllPlayEvents(),
                        playlists = dao.getAllPlaylistsWithRefsOnce(),
                        bookmarks = dao.getAllBookmarks(),
                    )
                }
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            return BackupMapping.build(
                rows = rows,
                library = library,
                preferences = prefs.exportBackupPreferences(),
                app = BackupAppInfo(info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info)),
                createdAt = System.currentTimeMillis(),
                dbSchemaVersion = db.openHelper.readableDatabase.version,
            )
        }

        /**
         * The library keyed by id. Read from the repository's lists rather than `mediaById`, which
         * is derived asynchronously and can lag a scan that has only just finished.
         */
        private suspend fun library(): Map<Long, LibraryEntry> {
            fun current() =
                (mediaRepository.audioList.value + mediaRepository.videoList.value + mediaRepository.imageList.value)
                    .associate { it.id to LibraryEntry(it.id, it.displayName, it.size, it.duration) }
            return current().ifEmpty {
                mediaRepository.scanMedia()
                current()
            }
        }

        companion object {
            private const val TAG = "BackupRepository"
            private const val MIME_JSON = "application/json"
            const val MANUAL_PREFIX = "fastbeat-backup-"
            const val AUTO_BACKUPS_KEPT = 5

            /** At most one automatic snapshot per 12 hours; the app goes to the background far more often. */
            const val AUTO_BACKUP_INTERVAL_MS = 12L * 60 * 60 * 1000

            fun fileStamp(millis: Long): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(millis))
        }
    }
