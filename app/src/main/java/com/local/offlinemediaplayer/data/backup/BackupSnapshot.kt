package com.local.offlinemediaplayer.data.backup

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Backup file format v1 — **an external contract**. Once a user has a file on disk, its shape is a
 * promise: a later build must still read it. Add fields only with defaults; never rename or remove
 * one; bump [BackupCodec.FORMAT_VERSION] for anything that changes meaning. See
 * docs/plans/data-portability-and-material-you.md §3 for the format and the reasoning behind it.
 *
 * Every row that refers to a media file does so with `m`, an index into [media]. No MediaStore id
 * and no absolute path appears anywhere in the file.
 */
@Serializable
internal data class BackupSnapshot(
    val format: String,
    val formatVersion: Int,
    val createdAt: Long,
    val app: BackupAppInfo,
    /** Informational only — the importer does not gate on it. */
    val dbSchemaVersion: Int,
    val media: List<BackupMedia> = emptyList(),
    val history: List<BackupHistory> = emptyList(),
    val analytics: List<BackupAnalytics> = emptyList(),
    val dailyPlaytime: List<BackupDailyPlaytime> = emptyList(),
    val playEvents: List<BackupPlayEvent> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val preferences: BackupPreferences = BackupPreferences(),
)

@Serializable
internal data class BackupAppInfo(
    val versionName: String,
    val versionCode: Long,
)

@Serializable
internal data class BackupMedia(
    val displayName: String,
    val size: Long,
    val durationMs: Long,
    val mimeType: String = "",
)

@Serializable
internal data class BackupHistory(
    val m: Int,
    val positionMs: Long,
    val durationMs: Long,
    val timestamp: Long,
    val mediaType: String,
    val audioTrackIndex: Int = -1,
    val subtitleTrackIndex: Int = -1,
)

@Serializable
internal data class BackupAnalytics(
    val m: Int,
    val playCount: Int,
    val skipCount: Int,
    val lastPlayed: Long,
)

/** Not media-keyed: [date] is the local-midnight epoch-ms the app already stores. */
@Serializable
internal data class BackupDailyPlaytime(
    val date: Long,
    val totalPlaytimeMs: Long,
)

@Serializable
internal data class BackupPlayEvent(
    val m: Int,
    val timestamp: Long,
)

/** No id: playlist identity across devices is `(name, isVideo)` (plan DR-A4). */
@Serializable
internal data class BackupPlaylist(
    val name: String,
    val isVideo: Boolean,
    val createdAt: Long,
    val items: List<BackupPlaylistItem> = emptyList(),
)

@Serializable
internal data class BackupPlaylistItem(
    val m: Int,
    val addedAt: Long,
)

@Serializable
internal data class BackupBookmark(
    val m: Int,
    val timestampMs: Long,
    val label: String,
    val createdAt: Long,
)

/**
 * The allowlisted settings. Serial names are the exact keys `AppPreferencesManager` stores, so the
 * file can be read without knowing Kotlin. Every field is nullable: absent means "leave the current
 * value alone". Session state (queue, shuffle, repeat, interrupted session) is excluded on purpose —
 * restoring a queue that points at missing media is worse than restoring nothing.
 */
@Serializable
internal data class BackupPreferences(
    @SerialName("is_dark_mode") val isDarkMode: Boolean? = null,
    @SerialName("current_theme_id") val themeId: String? = null,
    @SerialName("video_brightness") val videoBrightness: Float? = null,
    /** Keyed by the list's stored prefix, e.g. `sort_audio`. */
    val sorts: Map<String, BackupSort> = emptyMap(),
    /** Keyed by the stored layout key, e.g. `view_video_grid`. */
    val layouts: Map<String, Boolean> = emptyMap(),
)

@Serializable
internal data class BackupSort(
    val field: Int,
    val ascending: Boolean? = null,
)
