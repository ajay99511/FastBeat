package com.local.offlinemediaplayer.data.backup

import com.local.offlinemediaplayer.model.BackupError
import com.local.offlinemediaplayer.model.BackupException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * The only place that knows the backup is JSON. Pure: no Android, no I/O, no dispatcher.
 *
 * The import file is **untrusted input the user picked** — it may be truncated, hand-edited, a
 * different app's JSON, or a photo with a .json name. Decoding therefore checks, in order: that it
 * is JSON at all, that it carries our magic string, that it is not from a newer format, that it
 * deserializes, and that every `m` index points inside `media` and no count is negative. Anything
 * failing rejects the whole file — there is no partially-valid backup.
 */
internal object BackupCodec {
    const val FORMAT = "fastbeat.backup"
    const val FORMAT_VERSION = 1

    /** Realistic backups are a few hundred KB. The cap exists for hostile input, not real users. */
    const val MAX_BYTES = 32L * 1024 * 1024

    /**
     * Strict on purpose, unlike PlaylistRepository's legacy decoder: this is our own format, so
     * leniency would only hide bugs. `ignoreUnknownKeys` is the one relaxation — it lets this build
     * read a file from a future v1.x that added a field.
     */
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = false
            coerceInputValues = false
            encodeDefaults = true
            explicitNulls = false
        }

    fun encode(snapshot: BackupSnapshot): String = json.encodeToString(BackupSnapshot.serializer(), snapshot)

    fun decode(text: String): Result<BackupSnapshot> =
        runCatching {
            val root =
                try {
                    json.parseToJsonElement(text) as? JsonObject
                } catch (e: SerializationException) {
                    throw BackupException(BackupError.NOT_A_BACKUP, e)
                } ?: throw BackupException(BackupError.NOT_A_BACKUP)

            if (root["format"]?.jsonPrimitive?.contentOrNull != FORMAT) {
                throw BackupException(BackupError.NOT_A_BACKUP)
            }
            val version =
                root["formatVersion"]?.jsonPrimitive?.intOrNull
                    ?: throw BackupException(BackupError.CORRUPT)
            if (version > FORMAT_VERSION) throw BackupException(BackupError.TOO_NEW)

            val snapshot =
                try {
                    json.decodeFromJsonElement(BackupSnapshot.serializer(), root)
                } catch (e: SerializationException) {
                    throw BackupException(BackupError.CORRUPT, e)
                } catch (e: IllegalArgumentException) {
                    throw BackupException(BackupError.CORRUPT, e)
                }
            if (!snapshot.isInternallyValid()) throw BackupException(BackupError.CORRUPT)
            snapshot
        }

    private fun BackupSnapshot.isInternallyValid(): Boolean {
        val indices = media.indices
        return media.all { it.size >= 0 && it.durationMs >= 0 } &&
            history.all { it.m in indices && it.positionMs >= 0 && it.durationMs >= 0 } &&
            analytics.all { it.m in indices && it.playCount >= 0 && it.skipCount >= 0 } &&
            dailyPlaytime.all { it.totalPlaytimeMs >= 0 } &&
            playEvents.all { it.m in indices } &&
            playlists.all { playlist -> playlist.name.isNotBlank() && playlist.items.all { it.m in indices } } &&
            bookmarks.all { it.m in indices && it.timestampMs >= 0 }
    }
}
