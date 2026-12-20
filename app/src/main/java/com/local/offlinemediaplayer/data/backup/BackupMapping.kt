package com.local.offlinemediaplayer.data.backup

import com.local.offlinemediaplayer.data.db.BookmarkEntity
import com.local.offlinemediaplayer.data.db.DailyPlaytime
import com.local.offlinemediaplayer.data.db.MediaAnalytics
import com.local.offlinemediaplayer.data.db.PlayEvent
import com.local.offlinemediaplayer.data.db.PlaybackHistory
import com.local.offlinemediaplayer.data.db.PlaylistWithRefs

/** Every table a backup covers, read in one go. `current_queue` is excluded on purpose. */
internal data class BackupRows(
    val history: List<PlaybackHistory> = emptyList(),
    val analytics: List<MediaAnalytics> = emptyList(),
    val dailyPlaytime: List<DailyPlaytime> = emptyList(),
    val playEvents: List<PlayEvent> = emptyList(),
    val playlists: List<PlaylistWithRefs> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
)

/** A playlist from the file, its media already translated to local ids. */
internal data class LocalPlaylist(
    val name: String,
    val isVideo: Boolean,
    val createdAt: Long,
    /** (local media id, addedAt), in the file's order. */
    val items: List<Pair<Long, Long>>,
)

/** A backup translated onto this device: every row now carries a local MediaStore id. */
internal data class LocalRows(
    val history: List<PlaybackHistory>,
    val analytics: List<MediaAnalytics>,
    val dailyPlaytime: List<DailyPlaytime>,
    val playEvents: List<PlayEvent>,
    val playlists: List<LocalPlaylist>,
    val bookmarks: List<BookmarkEntity>,
)

/**
 * Pure translation between database rows and the file format, in both directions, plus the merge
 * rules. Kept free of Android and I/O so every rule here runs as a JVM test in CI.
 */
internal object BackupMapping {
    data class Built(
        val snapshot: BackupSnapshot,
        /**
         * Rows whose media is no longer in the library. They cannot be given a content key, so they
         * cannot be restored anywhere — reported rather than silently dropped.
         */
        val skippedRows: Int,
    )

    @Suppress("LongParameterList") // one parameter per envelope field; a holder type would only rename them
    fun build(
        rows: BackupRows,
        library: Map<Long, LibraryEntry>,
        preferences: BackupPreferences,
        app: BackupAppInfo,
        createdAt: Long,
        dbSchemaVersion: Int,
    ): Built {
        val media = mutableListOf<BackupMedia>()
        val indexById = mutableMapOf<Long, Int>()
        var skipped = 0

        // Returns the file index for a local id, adding the media entry on first use, or null (and
        // counts a skip) when the id is not in the library any more.
        fun indexOf(mediaId: Long): Int? {
            indexById[mediaId]?.let { return it }
            val entry = library[mediaId]
            if (entry == null || MediaKey.of(entry.displayName, entry.size) == null) {
                skipped++
                return null
            }
            media += BackupMedia(entry.displayName, entry.size, entry.durationMs)
            return (media.size - 1).also { indexById[mediaId] = it }
        }

        val history =
            rows.history.mapNotNull { h ->
                indexOf(h.mediaId)?.let {
                    BackupHistory(
                        m = it,
                        positionMs = h.position,
                        durationMs = h.duration,
                        timestamp = h.timestamp,
                        mediaType = h.mediaType,
                        audioTrackIndex = h.audioTrackIndex,
                        subtitleTrackIndex = h.subtitleTrackIndex,
                    )
                }
            }
        val analytics =
            rows.analytics.mapNotNull { a ->
                indexOf(a.mediaId)?.let { BackupAnalytics(it, a.playCount, a.skipCount, a.lastPlayed) }
            }
        val playEvents =
            rows.playEvents.mapNotNull { e -> indexOf(e.mediaId)?.let { BackupPlayEvent(it, e.timestamp) } }
        val playlists =
            rows.playlists.map { p ->
                BackupPlaylist(
                    name = p.playlist.name,
                    isVideo = p.playlist.isVideo,
                    createdAt = p.playlist.createdAt,
                    items =
                        p.refs
                            .sortedBy { it.addedAt }
                            .mapNotNull { ref -> indexOf(ref.mediaId)?.let { BackupPlaylistItem(it, ref.addedAt) } },
                )
            }
        val bookmarks =
            rows.bookmarks.mapNotNull { b ->
                indexOf(b.mediaId)?.let { BackupBookmark(it, b.timestamp, b.label, b.createdAt) }
            }

        val snapshot =
            BackupSnapshot(
                format = BackupCodec.FORMAT,
                formatVersion = BackupCodec.FORMAT_VERSION,
                createdAt = createdAt,
                app = app,
                dbSchemaVersion = dbSchemaVersion,
                media = media,
                history = history,
                analytics = analytics,
                dailyPlaytime = rows.dailyPlaytime.map { BackupDailyPlaytime(it.date, it.totalPlaytimeMs) },
                playEvents = playEvents,
                playlists = playlists,
                bookmarks = bookmarks,
                preferences = preferences,
            )
        return Built(snapshot, skipped)
    }

    /** True when the snapshot holds nothing worth restoring — preferences alone do not count. */
    fun BackupSnapshot.hasUserData(): Boolean =
        history.isNotEmpty() ||
            analytics.isNotEmpty() ||
            dailyPlaytime.isNotEmpty() ||
            playEvents.isNotEmpty() ||
            playlists.isNotEmpty() ||
            bookmarks.isNotEmpty()

    /**
     * Translates the file onto this device. Rows whose media did not resolve are dropped here; the
     * caller already reports them through [MediaResolver.Resolution.unmatched]. Where two rows land
     * on the same local id, the same max/latest rule the merge uses picks one, so the result never
     * holds duplicate primary keys.
     */
    fun toLocal(
        snapshot: BackupSnapshot,
        byIndex: Map<Int, Long>,
    ): LocalRows {
        val history =
            snapshot.history
                .mapNotNull { h ->
                    byIndex[h.m]?.let {
                        PlaybackHistory(
                            mediaId = it,
                            position = h.positionMs,
                            duration = h.durationMs,
                            timestamp = h.timestamp,
                            mediaType = h.mediaType,
                            audioTrackIndex = h.audioTrackIndex,
                            subtitleTrackIndex = h.subtitleTrackIndex,
                        )
                    }
                }.groupBy { it.mediaId }
                .map { (_, rows) -> rows.maxBy { it.timestamp } }
        val analytics =
            snapshot.analytics
                .mapNotNull { a -> byIndex[a.m]?.let { MediaAnalytics(it, a.playCount, a.skipCount, a.lastPlayed) } }
                .groupBy { it.mediaId }
                .map { (_, rows) -> rows.reduce { acc, row -> mergeAnalytics(acc, row) } }
        val daily =
            snapshot.dailyPlaytime
                .groupBy { it.date }
                .map { (date, rows) -> DailyPlaytime(date, rows.maxOf { it.totalPlaytimeMs }) }
        val events =
            snapshot.playEvents.mapNotNull { e ->
                byIndex[e.m]?.let { PlayEvent(mediaId = it, timestamp = e.timestamp) }
            }
        val playlists =
            snapshot.playlists.map { p ->
                LocalPlaylist(
                    name = p.name,
                    isVideo = p.isVideo,
                    createdAt = p.createdAt,
                    items = p.items.mapNotNull { item -> byIndex[item.m]?.let { it to item.addedAt } },
                )
            }
        val bookmarks =
            snapshot.bookmarks.mapNotNull { b ->
                byIndex[b.m]?.let {
                    BookmarkEntity(mediaId = it, timestamp = b.timestampMs, label = b.label, createdAt = b.createdAt)
                }
            }
        return LocalRows(history, analytics, daily, events, playlists, bookmarks)
    }

    // ------------------------------------------------------------------ merge rules
    //
    // Every rule is idempotent: applying the same backup twice leaves the database as applying it
    // once did. That is why counts take the MAX and never the SUM — a summing merge would double a
    // user's play counts the second time they restored the same file, and nobody would notice until
    // the numbers were already wrong. Each returns null when nothing would change, so the caller
    // writes only real changes.

    /** Last write wins, by the time the position was saved. */
    fun mergeHistory(
        existing: PlaybackHistory?,
        incoming: PlaybackHistory,
    ): PlaybackHistory? = incoming.takeIf { existing == null || incoming.timestamp > existing.timestamp }

    fun mergeAnalytics(
        existing: MediaAnalytics,
        incoming: MediaAnalytics,
    ): MediaAnalytics =
        MediaAnalytics(
            mediaId = existing.mediaId,
            playCount = maxOf(existing.playCount, incoming.playCount),
            skipCount = maxOf(existing.skipCount, incoming.skipCount),
            lastPlayed = maxOf(existing.lastPlayed, incoming.lastPlayed),
        )

    fun analyticsChange(
        existing: MediaAnalytics?,
        incoming: MediaAnalytics,
    ): MediaAnalytics? {
        val merged = if (existing == null) incoming else mergeAnalytics(existing, incoming)
        return merged.takeIf { it != existing }
    }

    fun dailyPlaytimeChange(
        existing: DailyPlaytime?,
        incoming: DailyPlaytime,
    ): DailyPlaytime? = incoming.takeIf { existing == null || incoming.totalPlaytimeMs > existing.totalPlaytimeMs }

    /**
     * Bookmarks have no natural key; `(media, position, label)` is what a person means by "the same
     * bookmark". Duplicates inside the incoming list are collapsed too.
     */
    fun newBookmarks(
        existing: List<BookmarkEntity>,
        incoming: List<BookmarkEntity>,
    ): List<BookmarkEntity> {
        val seen = existing.mapTo(mutableSetOf()) { Triple(it.mediaId, it.timestamp, it.label) }
        return incoming.filter { seen.add(Triple(it.mediaId, it.timestamp, it.label)) }
    }
}
