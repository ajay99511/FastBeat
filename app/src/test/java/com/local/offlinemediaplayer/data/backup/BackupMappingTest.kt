package com.local.offlinemediaplayer.data.backup

import com.local.offlinemediaplayer.data.backup.BackupMapping.hasUserData
import com.local.offlinemediaplayer.data.db.BookmarkEntity
import com.local.offlinemediaplayer.data.db.DailyPlaytime
import com.local.offlinemediaplayer.data.db.MediaAnalytics
import com.local.offlinemediaplayer.data.db.PlayEvent
import com.local.offlinemediaplayer.data.db.PlaybackHistory
import com.local.offlinemediaplayer.data.db.PlaylistEntity
import com.local.offlinemediaplayer.data.db.PlaylistMediaCrossRef
import com.local.offlinemediaplayer.data.db.PlaylistWithRefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMappingTest {
    private val library =
        mapOf(
            10L to LibraryEntry(10, "a.mp3", 100, 1_000),
            20L to LibraryEntry(20, "b.mp4", 200, 2_000),
        )

    private fun build(rows: BackupRows) =
        BackupMapping.build(rows, library, BackupPreferences(), BackupAppInfo("1", 1), 0, dbSchemaVersion = 5)

    @Test
    fun `rows for media no longer on the device are left out and counted`() {
        val rows = BackupRows(analytics = listOf(MediaAnalytics(10, 1, 0, 0), MediaAnalytics(99, 5, 0, 0)))
        val built = build(rows)
        assertEquals(1, built.snapshot.analytics.size)
        assertEquals(1, built.skippedRows)
        assertEquals(listOf(BackupMedia("a.mp3", 100, 1_000)), built.snapshot.media)
    }

    @Test
    fun `each media file is listed once however many rows refer to it`() {
        val rows =
            BackupRows(
                history = listOf(PlaybackHistory(10, 5, 1_000, 1, "AUDIO")),
                analytics = listOf(MediaAnalytics(10, 1, 0, 0)),
                bookmarks = listOf(BookmarkEntity(1, 10, 500, "x", 1)),
            )
        assertEquals(1, build(rows).snapshot.media.size)
    }

    @Test
    fun `playlist items keep their order by addedAt`() {
        val playlist =
            PlaylistWithRefs(
                PlaylistEntity("p", "Mix", 1, false),
                listOf(PlaylistMediaCrossRef("p", 20, addedAt = 9), PlaylistMediaCrossRef("p", 10, addedAt = 3)),
            )
        val items =
            build(BackupRows(playlists = listOf(playlist)))
                .snapshot.playlists
                .single()
                .items
        assertEquals(listOf(3L, 9L), items.map { it.addedAt })
    }

    @Test
    fun `a backup of an empty database holds no user data`() {
        assertFalse(build(BackupRows()).snapshot.hasUserData())
        assertTrue(build(BackupRows(dailyPlaytime = listOf(DailyPlaytime(1, 1)))).snapshot.hasUserData())
    }

    @Test
    fun `round trip through the file returns the same rows on the same device`() {
        val rows =
            BackupRows(
                history = listOf(PlaybackHistory(10, 5, 1_000, 1, "AUDIO")),
                analytics = listOf(MediaAnalytics(20, 4, 1, 77)),
                playEvents = listOf(PlayEvent(mediaId = 10, timestamp = 3)),
                bookmarks = listOf(BookmarkEntity(mediaId = 20, timestamp = 500, label = "x", createdAt = 1)),
            )
        val snapshot = build(rows).snapshot
        val resolution = MediaResolver.resolve(snapshot.media, library.values)
        val local = BackupMapping.toLocal(snapshot, resolution.byIndex)
        assertEquals(rows.history, local.history)
        assertEquals(rows.analytics, local.analytics)
        assertEquals(listOf(10L), local.playEvents.map { it.mediaId })
        assertEquals(listOf(20L), local.bookmarks.map { it.mediaId })
    }

    // ------------------------------------------------------------------ merge rules

    @Test
    fun `analytics merge takes the maximum, so a second import changes nothing`() {
        val existing = MediaAnalytics(1, playCount = 10, skipCount = 0, lastPlayed = 500)
        val incoming = MediaAnalytics(1, playCount = 4, skipCount = 2, lastPlayed = 900)
        val merged = BackupMapping.analyticsChange(existing, incoming)!!
        assertEquals(MediaAnalytics(1, 10, 2, 900), merged)
        assertNull(BackupMapping.analyticsChange(merged, incoming))
    }

    @Test
    fun `history keeps the most recently saved position`() {
        val older = PlaybackHistory(1, 100, 1_000, timestamp = 5, mediaType = "VIDEO")
        val newer = older.copy(position = 900, timestamp = 9)
        assertEquals(newer, BackupMapping.mergeHistory(older, newer))
        assertNull(BackupMapping.mergeHistory(newer, older))
        assertNull(BackupMapping.mergeHistory(newer, newer))
    }

    @Test
    fun `daily playtime takes the larger total`() {
        assertNull(BackupMapping.dailyPlaytimeChange(DailyPlaytime(1, 500), DailyPlaytime(1, 400)))
        val bigger = DailyPlaytime(1, 600)
        assertEquals(bigger, BackupMapping.dailyPlaytimeChange(DailyPlaytime(1, 500), bigger))
    }

    @Test
    fun `bookmarks are deduplicated by media, position and label`() {
        val existing = listOf(BookmarkEntity(1, mediaId = 5, timestamp = 100, label = "intro", createdAt = 1))
        val incoming =
            listOf(
                BookmarkEntity(mediaId = 5, timestamp = 100, label = "intro", createdAt = 99),
                BookmarkEntity(mediaId = 5, timestamp = 200, label = "solo", createdAt = 99),
                BookmarkEntity(mediaId = 5, timestamp = 200, label = "solo", createdAt = 100),
            )
        assertEquals(listOf(200L), BackupMapping.newBookmarks(existing, incoming).map { it.timestamp })
    }
}
