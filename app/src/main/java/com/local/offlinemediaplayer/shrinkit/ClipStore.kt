package com.local.offlinemediaplayer.shrinkit

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Shrink-it's window onto MediaStore: lists every audio file, saves new clips, deletes our own.
 *
 * WHERE CLIPS GO — `Ringtones/FastBeat/`. A top-level `FastBeat/` folder (next to Music, DCIM and
 * Download) is what was asked for, but since Android 10 an app may only create audio files under the
 * standard collections (Music, Ringtones, Alarms, Notifications, Podcasts, Audiobooks, Recordings)
 * unless it holds "All files access", a permission Play grants only to file managers and the like.
 * `Ringtones/` is the right collection for this content anyway: the system ringtone picker lists
 * what is there, so a saved clip is selectable from Settings too, not only from this app.
 */
@Singleton
class ClipStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        companion object {
            /** RELATIVE_PATH of saved clips, without the trailing slash. */
            const val FOLDER = "Ringtones/FastBeat"

            private const val TAG = "ClipStore"
        }

        private val collection: Uri =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

        /** All audio with a known, non-zero duration. Never throws; an unreadable store is empty. */
        suspend fun queryAll(): List<AudioClip> =
            withContext(Dispatchers.IO) {
                query("${MediaStore.Audio.Media.DURATION} > 0", null)
            }

        suspend fun findById(id: Long): AudioClip? =
            withContext(Dispatchers.IO) {
                query("${MediaStore.Audio.Media._ID} = ?", arrayOf(id.toString())).firstOrNull()
            }

        private fun query(
            selection: String,
            args: Array<String>?,
        ): List<AudioClip> {
            val projection =
                buildList {
                    add(MediaStore.Audio.Media._ID)
                    add(MediaStore.Audio.Media.TITLE)
                    add(MediaStore.Audio.Media.ARTIST)
                    add(MediaStore.Audio.Media.DURATION)
                    add(MediaStore.Audio.Media.DISPLAY_NAME)
                    add(MediaStore.Audio.Media.MIME_TYPE)
                    add(MediaStore.Audio.Media.SIZE)
                    add(MediaStore.Audio.Media.DATE_ADDED)
                    add(MediaStore.Audio.Media.ALBUM_ID)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        add(MediaStore.Audio.Media.RELATIVE_PATH)
                    } else {
                        @Suppress("DEPRECATION")
                        add(MediaStore.Audio.Media.DATA)
                    }
                }.toTypedArray()
            val result = mutableListOf<AudioClip>()
            try {
                context.contentResolver.query(collection, projection, selection, args, null)?.use { c ->
                    while (c.moveToNext()) result += c.toClip()
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Audio permission missing", e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to query audio", e)
            }
            return result
        }

        private fun Cursor.toClip(): AudioClip {
            fun str(col: String) = getColumnIndex(col).takeIf { it >= 0 && !isNull(it) }?.let { getString(it) }

            fun long(col: String) = getColumnIndex(col).takeIf { it >= 0 && !isNull(it) }?.let { getLong(it) } ?: 0L
            val id = long(MediaStore.Audio.Media._ID)
            val displayName = str(MediaStore.Audio.Media.DISPLAY_NAME).orEmpty()
            val folder =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    str(MediaStore.Audio.Media.RELATIVE_PATH).orEmpty()
                } else {
                    @Suppress("DEPRECATION")
                    str(MediaStore.Audio.Media.DATA).orEmpty().substringBeforeLast('/', "")
                }
            return AudioClip(
                id = id,
                uri = ContentUris.withAppendedId(collection, id),
                title =
                    str(MediaStore.Audio.Media.TITLE)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.'),
                artist =
                    str(MediaStore.Audio.Media.ARTIST)?.takeUnless {
                        it.isBlank() ||
                            it == MediaStore.UNKNOWN_STRING
                    },
                durationMs = long(MediaStore.Audio.Media.DURATION),
                displayName = displayName,
                mimeType = str(MediaStore.Audio.Media.MIME_TYPE).orEmpty(),
                sizeBytes = long(MediaStore.Audio.Media.SIZE),
                dateAddedSec = long(MediaStore.Audio.Media.DATE_ADDED),
                albumId = long(MediaStore.Audio.Media.ALBUM_ID),
                folder = folder,
            )
        }

        /**
         * Publishes [source] (a finished export in the app's cache) as `Ringtones/FastBeat/<name>.m4a`
         * and returns its MediaStore URI. The source file is deleted either way.
         *
         * Android 10+: inserted with IS_PENDING so no other app (or our own list) can see a half-written
         * file; on any failure the pending row is deleted, so a crash mid-copy leaves nothing behind.
         * Android 8–9: written to the public folder directly (needs WRITE_EXTERNAL_STORAGE, requested by
         * the editor before saving) and handed to the media scanner.
         */
        suspend fun save(
            source: File,
            baseName: String,
            title: String,
        ): Uri =
            withContext(Dispatchers.IO) {
                try {
                    if (Build.VERSION.SDK_INT >=
                        Build.VERSION_CODES.Q
                    ) {
                        saveScoped(source, baseName, title)
                    } else {
                        saveLegacy(source, baseName)
                    }
                } finally {
                    if (!source.delete() && source.exists()) Log.w(TAG, "Could not delete temp export ${source.name}")
                }
            }

        @RequiresApi(Build.VERSION_CODES.Q)
        private fun saveScoped(
            source: File,
            baseName: String,
            title: String,
        ): Uri {
            val resolver = context.contentResolver
            val values =
                ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, ClipFileNames.displayName(baseName))
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.MIME_TYPE, ClipFileNames.MIME_TYPE)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "$FOLDER/")
                    put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            val target =
                resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                    ?: throw IOException("MediaStore refused the new clip")
            // Any failure after the insert removes the pending row, so nothing half-written survives.
            return runCatching {
                copyInto(target, source)
                val publish = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                resolver.update(target, publish, null, null)
                target
            }.onFailure {
                runCatching { resolver.delete(target, null, null) }
                    .onFailure { Log.w(TAG, "Could not remove pending clip $target", it) }
            }.getOrThrow()
        }

        private fun copyInto(
            target: Uri,
            source: File,
        ) {
            val out =
                context.contentResolver.openOutputStream(target, "w")
                    ?: throw IOException("No output stream for $target")
            out.use { o -> source.inputStream().use { it.copyTo(o) } }
        }

        @Suppress("DEPRECATION")
        private suspend fun saveLegacy(
            source: File,
            baseName: String,
        ): Uri {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), "FastBeat")
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create ${dir.path}")
            val target = File(dir, ClipFileNames.unique(baseName) { File(dir, it).exists() })
            return runCatching {
                source.inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
                scan(target) ?: throw IOException("Media scanner did not index ${target.name}")
            }.onFailure { target.delete() }
                .getOrThrow()
        }

        private suspend fun scan(file: File): Uri? =
            suspendCancellableCoroutine { cont ->
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath),
                    arrayOf(ClipFileNames.MIME_TYPE),
                ) { _, uri ->
                    if (cont.isActive) cont.resume(uri)
                }
            }

        /**
         * Deletes a clip this app saved. Returns false when the platform wants user consent instead
         * (Android 10+ after a reinstall, when the file is no longer "ours"); the caller then routes
         * through the system delete dialog.
         */
        suspend fun deleteOwned(uri: Uri): Boolean =
            withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.delete(uri, null, null) > 0
                } catch (e: SecurityException) {
                    Log.i(TAG, "Delete of $uri needs consent", e)
                    false
                }
            }
    }
