package com.local.offlinemediaplayer.data.backup

import androidx.room.withTransaction
import com.local.offlinemediaplayer.data.db.AppDatabase
import com.local.offlinemediaplayer.data.db.PlaylistEntity
import com.local.offlinemediaplayer.data.db.PlaylistMediaCrossRef
import java.util.UUID

/**
 * What an import actually changed. Shown to the user, so a restore that matched nothing looks
 * different from one that worked.
 */
data class ImportCounts(
    val history: Int = 0,
    val analytics: Int = 0,
    val dailyPlaytime: Int = 0,
    val playlists: Int = 0,
    val playlistItems: Int = 0,
    val bookmarks: Int = 0,
    val playEventsImported: Int = 0,
    /** Plan DR-A3: play events are imported only into an empty table, otherwise skipped and counted here. */
    val playEventsSkipped: Int = 0,
)

/**
 * Writes a translated backup into the database as **one transaction**: it fully applies or the
 * database is left exactly as it was. Split from [BackupRepository] so the write path can be tested
 * against an in-memory Room database without SAF or a media library.
 */
internal object BackupImporter {
    suspend fun apply(
        db: AppDatabase,
        rows: LocalRows,
        // Test seam: runs inside the transaction after every write, so a test can prove a failure
        // at the last moment rolls everything back.
        beforeCommit: suspend () -> Unit = {},
    ): ImportCounts =
        db.withTransaction {
            val dao = db.mediaDao()

            val existingHistory = dao.getAllHistory().associateBy { it.mediaId }
            val history = rows.history.mapNotNull { BackupMapping.mergeHistory(existingHistory[it.mediaId], it) }
            dao.upsertHistory(history)

            val existingAnalytics = dao.getAllAnalytics().associateBy { it.mediaId }
            val analytics =
                rows.analytics.mapNotNull { BackupMapping.analyticsChange(existingAnalytics[it.mediaId], it) }
            dao.upsertAnalytics(analytics)

            val existingDaily = dao.getAllDailyPlaytimeOnce().associateBy { it.date }
            val daily = rows.dailyPlaytime.mapNotNull { BackupMapping.dailyPlaytimeChange(existingDaily[it.date], it) }
            dao.upsertDailyPlaytime(daily)

            val eventsAllowed = dao.countPlayEvents() == 0
            if (eventsAllowed) dao.insertPlayEvents(rows.playEvents)

            var playlistsCreated = 0
            var itemsAdded = 0
            rows.playlists.forEach { playlist ->
                val id =
                    dao.getPlaylistIdByName(playlist.name, playlist.isVideo)
                        ?: UUID.randomUUID().toString().also {
                            dao.insertPlaylist(PlaylistEntity(it, playlist.name, playlist.createdAt, playlist.isVideo))
                            playlistsCreated++
                        }
                val already = dao.getMediaIdsForPlaylist(id).toSet()
                val refs =
                    playlist.items
                        .filter { (mediaId, _) -> mediaId !in already }
                        .distinctBy { it.first }
                        .map { (mediaId, addedAt) -> PlaylistMediaCrossRef(id, mediaId, addedAt) }
                dao.insertPlaylistMediaBatch(refs)
                itemsAdded += refs.size
            }

            val bookmarks = BackupMapping.newBookmarks(dao.getAllBookmarks(), rows.bookmarks)
            dao.insertBookmarks(bookmarks)

            beforeCommit()

            ImportCounts(
                history = history.size,
                analytics = analytics.size,
                dailyPlaytime = daily.size,
                playlists = playlistsCreated,
                playlistItems = itemsAdded,
                bookmarks = bookmarks.size,
                playEventsImported = if (eventsAllowed) rows.playEvents.size else 0,
                playEventsSkipped = if (eventsAllowed) 0 else rows.playEvents.size,
            )
        }
}
