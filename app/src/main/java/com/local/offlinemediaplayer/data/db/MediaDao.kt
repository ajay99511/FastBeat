package com.local.offlinemediaplayer.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    // --- Playback History ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveHistory(history: PlaybackHistory)

    @Query("SELECT * FROM playback_history WHERE mediaId = :mediaId")
    suspend fun getHistory(mediaId: Long): PlaybackHistory?

    // Position-only update used by the service's onTaskRemoved() so that swiping the app
    // away durably records the latest position WITHOUT clobbering mediaType or the saved
    // audio/subtitle track selections written by the full saveHistory() path.
    @Query(
        "UPDATE playback_history SET position = :position, duration = :duration, timestamp = :timestamp WHERE mediaId = :mediaId",
    )
    suspend fun updateHistoryPosition(
        mediaId: Long,
        position: Long,
        duration: Long,
        timestamp: Long,
    )

    @Query("SELECT * FROM playback_history ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastPlayed(): PlaybackHistory?

    @Query("SELECT * FROM playback_history WHERE mediaType = 'AUDIO' ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastPlayedAudio(): PlaybackHistory?

    @Query("SELECT * FROM playback_history WHERE mediaType = 'AUDIO' ORDER BY timestamp DESC LIMIT 1")
    fun getLastPlayedAudioFlow(): Flow<PlaybackHistory?>

    // Fetch unfinished videos (progress > 0 and < 95% complete), ordered by most recently watched
    @Query(
        "SELECT * FROM playback_history WHERE mediaType = 'VIDEO' AND position > 0 AND (duration = 0 OR position < (duration * 0.95)) ORDER BY timestamp DESC LIMIT 10",
    )
    fun getContinueWatching(): Flow<List<PlaybackHistory>>

    // All in-progress video history (used to render resume progress bars on video thumbnails)
    @Query("SELECT * FROM playback_history WHERE mediaType = 'VIDEO' AND position > 0")
    fun getAllVideoHistory(): Flow<List<PlaybackHistory>>

    // --- Analytics ---
    @Query(
        "INSERT OR IGNORE INTO media_analytics (mediaId, playCount, skipCount, lastPlayed) VALUES (:mediaId, 0, 0, :timestamp)",
    )
    suspend fun initAnalytics(
        mediaId: Long,
        timestamp: Long,
    )

    @Query("UPDATE media_analytics SET playCount = playCount + 1, lastPlayed = :timestamp WHERE mediaId = :mediaId")
    suspend fun incrementPlayCount(
        mediaId: Long,
        timestamp: Long,
    )

    // Records a skip (track abandoned before it crossed the play-count threshold). Does NOT touch
    // lastPlayed so skips never masquerade as plays in "Forgotten"/"Recent Favorite" analytics.
    @Query("UPDATE media_analytics SET skipCount = skipCount + 1 WHERE mediaId = :mediaId")
    suspend fun incrementSkipCount(mediaId: Long)

    @Query("SELECT * FROM media_analytics WHERE mediaId = :mediaId")
    suspend fun getAnalytics(mediaId: Long): MediaAnalytics?

    @Query("SELECT * FROM media_analytics WHERE mediaId IN (:mediaIds)")
    suspend fun getAnalyticsForIds(mediaIds: List<Long>): List<MediaAnalytics>

    @Query("SELECT mediaId FROM media_analytics ORDER BY playCount DESC LIMIT 1")
    fun getOverallFavoriteMediaIdFlow(): Flow<Long?>

    // Reactive stream of all analytics rows. Used to derive Smart/Auto playlists
    // (Most Played, Forgotten, Never Played, Most Skipped) in the ViewModel layer.
    @Query("SELECT * FROM media_analytics")
    fun getAllAnalyticsFlow(): Flow<List<MediaAnalytics>>

    // --- Advanced Analytics (New) ---

    // Playtime
    @Query("INSERT OR IGNORE INTO daily_playtime (date, totalPlaytimeMs) VALUES (:date, 0)")
    suspend fun initDailyPlaytime(date: Long)

    @Query("UPDATE daily_playtime SET totalPlaytimeMs = totalPlaytimeMs + :durationMs WHERE date = :date")
    suspend fun addToDailyPlaytime(
        date: Long,
        durationMs: Long,
    )

    @Query("SELECT totalPlaytimeMs FROM daily_playtime WHERE date = :date")
    fun getPlaytimeForDay(date: Long): Flow<Long?>

    @Query("SELECT SUM(totalPlaytimeMs) FROM daily_playtime WHERE date >= :startDate AND date <= :endDate")
    fun getPlaytimeRange(
        startDate: Long,
        endDate: Long,
    ): Flow<Long?>

    /**
     * Every millisecond ever recorded. Null when the table is empty — `SUM` over no rows is NULL,
     * not 0, which is why every caller of these aggregates must handle a null.
     */
    @Query("SELECT SUM(totalPlaytimeMs) FROM daily_playtime")
    fun getTotalPlaytimeFlow(): Flow<Long?>

    /**
     * The first day that recorded any playback at all, or null before anything has been played.
     *
     * The predicate is `> 0`, not the `> 60000` that [getActiveDays] uses. The streak deliberately
     * ignores a day with only a few seconds on it; "listening since" is answering a different
     * question — when the history starts — and a day the user did play on is part of that history
     * however briefly.
     */
    @Query("SELECT MIN(date) FROM daily_playtime WHERE totalPlaytimeMs > 0")
    fun getFirstActiveDayFlow(): Flow<Long?>

    /**
     * Lifetime play count.
     *
     * Sourced from `play_events` rather than summing `media_analytics.playCount` because the two
     * genuinely differ: both are cleared for deleted media, but only this one is a row-per-play log
     * that the range queries also read, so a total taken from here can never disagree with the
     * per-period numbers shown beside it.
     */
    @Query("SELECT COUNT(*) FROM play_events")
    fun getTotalPlayCountFlow(): Flow<Int>

    /**
     * Every recorded day, for the personal-best records.
     *
     * Unbounded, and deliberately so: a record is over all history or it is not a record. The table
     * holds at most one row per day the app has been used, so a decade of daily listening is a few
     * thousand rows — smaller than a single album's metadata.
     */
    @Query("SELECT * FROM daily_playtime")
    fun getAllDailyPlaytimes(): Flow<List<DailyPlaytime>>

    // Get all dates with activity to calculate streak in code
    @Query("SELECT date FROM daily_playtime WHERE totalPlaytimeMs > 60000 ORDER BY date DESC")
    fun getActiveDays(): Flow<List<Long>>

    /**
     * Daily playtime rows in a closed day-key range, oldest first — the raw material the activity
     * chart buckets.
     *
     * Was `getWeekDailyPlaytimes`, which the query never was: nothing here is week-shaped, and the
     * name was the only thing suggesting the chart could not show anything else.
     */
    @Query("SELECT * FROM daily_playtime WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    fun getDailyPlaytimes(
        startDate: Long,
        endDate: Long,
    ): Flow<List<DailyPlaytime>>

    // Play Events
    @Insert
    suspend fun logPlayEvent(event: PlayEvent)

    /**
     * Play counts per track since [sinceTimestamp], busiest first.
     *
     * Unlimited on purpose. The top *tracks* could be a `LIMIT 10`, but the top artists and albums
     * are sums over their tracks, and a track outside the track top ten can still belong to the
     * busiest artist — cutting the list here would quietly rank artists by their best song rather
     * than by their total. The result is bounded by the number of distinct tracks played in the
     * window, never by library size.
     *
     * `mediaId` breaks ties so the ordering is total and the list does not reshuffle between
     * emissions for rows SQLite happens to visit in a different order.
     */
    @Query(
        "SELECT mediaId, COUNT(*) AS plays FROM play_events WHERE timestamp >= :sinceTimestamp " +
            "GROUP BY mediaId ORDER BY plays DESC, mediaId ASC",
    )
    fun getPlayCountsSince(sinceTimestamp: Long): Flow<List<MediaPlayCount>>

    // Most played in range (Current Favorite)
    @Query(
        "SELECT mediaId FROM play_events WHERE timestamp >= :sinceTimestamp GROUP BY mediaId ORDER BY COUNT(*) DESC LIMIT 1",
    )
    fun getMostPlayedMediaIdSinceFlow(sinceTimestamp: Long): Flow<Long?>

    // --- Playlists ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun getAllPlaylistsWithRefs(): Flow<List<PlaylistWithRefs>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMediaToPlaylist(crossRef: PlaylistMediaCrossRef)

    @Query("SELECT * FROM playlist_media_cross_ref WHERE playlistId = :playlistId AND mediaId = :mediaId LIMIT 1")
    suspend fun getPlaylistMediaRef(
        playlistId: String,
        mediaId: Long,
    ): PlaylistMediaCrossRef?

    @Query("DELETE FROM playlist_media_cross_ref WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeMediaFromPlaylist(
        playlistId: String,
        mediaId: Long,
    )

    @Query("DELETE FROM playlist_media_cross_ref WHERE playlistId = :playlistId")
    suspend fun clearPlaylistMedia(playlistId: String)

    @Query("SELECT mediaId FROM playlist_media_cross_ref WHERE playlistId = :playlistId ORDER BY addedAt ASC")
    suspend fun getMediaIdsForPlaylist(playlistId: String): List<Long>

    // New methods for Playlist management
    @Query("SELECT COUNT(*) FROM playlists WHERE name = :name AND isVideo = :isVideo")
    suspend fun getPlaylistCount(
        name: String,
        isVideo: Boolean,
    ): Int

    @Query("SELECT id FROM playlists WHERE name = :name AND isVideo = :isVideo LIMIT 1")
    suspend fun getPlaylistIdByName(
        name: String,
        isVideo: Boolean,
    ): String?

    // Reactive playlist count for Library Stats
    @Query("SELECT COUNT(*) FROM playlists")
    fun getPlaylistCountFlow(): Flow<Int>

    @Query("UPDATE playlists SET name = :newName WHERE id = :id")
    suspend fun updatePlaylistName(
        id: String,
        newName: String,
    )

    // --- Bookmarks ---
    @Query("SELECT * FROM bookmarks WHERE mediaId = :mediaId ORDER BY timestamp ASC")
    fun getBookmarks(mediaId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    // --- Persistent Queue ---
    @Query("SELECT * FROM current_queue ORDER BY sortOrder ASC")
    suspend fun getSavedQueue(): List<QueueItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Query("DELETE FROM current_queue")
    suspend fun clearQueue()

    @Transaction
    suspend fun replaceQueue(items: List<QueueItemEntity>) {
        clearQueue()
        insertQueueItems(items)
    }

    // --- Batch Playlist Media Operations ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistMediaBatch(refs: List<PlaylistMediaCrossRef>)

    @Transaction
    suspend fun replacePlaylistMedia(
        playlistId: String,
        refs: List<PlaylistMediaCrossRef>,
    ) {
        clearPlaylistMedia(playlistId)
        insertPlaylistMediaBatch(refs)
    }

    @Query("DELETE FROM playlist_media_cross_ref WHERE mediaId IN (:mediaIds)")
    suspend fun removeMediaFromAllPlaylists(mediaIds: List<Long>)

    @Query("DELETE FROM current_queue WHERE mediaId IN (:mediaIds)")
    suspend fun removeMediaFromQueue(mediaIds: List<Long>)

    @Query("DELETE FROM media_analytics WHERE mediaId IN (:mediaIds)")
    suspend fun deleteAnalytics(mediaIds: List<Long>)

    @Query("DELETE FROM playback_history WHERE mediaId IN (:mediaIds)")
    suspend fun deleteHistory(mediaIds: List<Long>)

    @Query("DELETE FROM bookmarks WHERE mediaId IN (:mediaIds)")
    suspend fun deleteBookmarksForMedia(mediaIds: List<Long>)

    @Query("DELETE FROM play_events WHERE mediaId IN (:mediaIds)")
    suspend fun deletePlayEvents(mediaIds: List<Long>)

    // --- Backup and restore (data/backup/BackupRepository) ---
    // One-shot bulk reads and batch writes. The Flow variants above exist for the UI; a backup
    // needs a single consistent read, taken inside a transaction by the caller.

    @Query("SELECT * FROM playback_history")
    suspend fun getAllHistory(): List<PlaybackHistory>

    @Query("SELECT * FROM media_analytics")
    suspend fun getAllAnalytics(): List<MediaAnalytics>

    @Query("SELECT * FROM daily_playtime")
    suspend fun getAllDailyPlaytimeOnce(): List<DailyPlaytime>

    @Query("SELECT * FROM play_events ORDER BY timestamp ASC")
    suspend fun getAllPlayEvents(): List<PlayEvent>

    @Query("SELECT * FROM bookmarks")
    suspend fun getAllBookmarks(): List<BookmarkEntity>

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt ASC")
    suspend fun getAllPlaylistsWithRefsOnce(): List<PlaylistWithRefs>

    @Query("SELECT COUNT(*) FROM play_events")
    suspend fun countPlayEvents(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(rows: List<PlaybackHistory>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnalytics(rows: List<MediaAnalytics>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyPlaytime(rows: List<DailyPlaytime>)

    @Insert
    suspend fun insertPlayEvents(rows: List<PlayEvent>)

    @Insert
    suspend fun insertBookmarks(rows: List<BookmarkEntity>)
}
