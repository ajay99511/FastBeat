package com.local.offlinemediaplayer.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.local.offlinemediaplayer.data.db.AppDatabase
import com.local.offlinemediaplayer.data.db.BookmarkEntity
import com.local.offlinemediaplayer.data.db.DailyPlaytime
import com.local.offlinemediaplayer.data.db.MediaAnalytics
import com.local.offlinemediaplayer.data.db.PlayEvent
import com.local.offlinemediaplayer.data.db.PlaybackHistory
import com.local.offlinemediaplayer.data.db.PlaylistEntity
import com.local.offlinemediaplayer.data.db.PlaylistMediaCrossRef
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The import write path against a real (in-memory) Room database. The two properties that make
 * a restore safe are tested directly here: it is idempotent, and it is all-or-nothing.
 */
@RunWith(RobolectricTestRunner::class)
class BackupImporterTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private val rows =
        LocalRows(
            history = listOf(PlaybackHistory(1, 5_000, 60_000, 100, "VIDEO")),
            analytics = listOf(MediaAnalytics(1, 7, 1, 100), MediaAnalytics(2, 3, 0, 50)),
            dailyPlaytime = listOf(DailyPlaytime(86_400_000, 120_000)),
            playEvents = listOf(PlayEvent(mediaId = 1, timestamp = 10), PlayEvent(mediaId = 2, timestamp = 20)),
            playlists = listOf(LocalPlaylist("Gym", false, createdAt = 1, items = listOf(2L to 5L, 1L to 6L))),
            bookmarks = listOf(BookmarkEntity(mediaId = 1, timestamp = 30_000, label = "chorus", createdAt = 1)),
        )

    /** Every table, in a comparable form (generated ids and UUIDs left out). */
    private suspend fun dump(): List<Any> {
        val dao = db.mediaDao()
        return listOf(
            dao.getAllHistory().sortedBy { it.mediaId },
            dao.getAllAnalytics().sortedBy { it.mediaId },
            dao.getAllDailyPlaytimeOnce(),
            dao.getAllPlayEvents().map { it.mediaId to it.timestamp },
            dao.getAllPlaylistsWithRefsOnce().map { p ->
                p.playlist.name to p.refs.map { it.mediaId to it.addedAt }.sortedBy { it.second }
            },
            dao.getAllBookmarks().map { Triple(it.mediaId, it.timestamp, it.label) },
        )
    }

    @Test
    fun `import into an empty database restores everything`() =
        runBlocking {
            val counts = BackupImporter.apply(db, rows)
            assertEquals(1, counts.history)
            assertEquals(2, counts.analytics)
            assertEquals(1, counts.playlists)
            assertEquals(2, counts.playlistItems)
            assertEquals(1, counts.bookmarks)
            assertEquals(2, counts.playEventsImported)
            val refs =
                db
                    .mediaDao()
                    .getAllPlaylistsWithRefsOnce()
                    .single()
                    .refs
            assertEquals(listOf(2L, 1L), refs.sortedBy { it.addedAt }.map { it.mediaId })
        }

    @Test
    fun `importing the same backup twice changes nothing the second time`() =
        runBlocking {
            BackupImporter.apply(db, rows)
            val afterFirst = dump()
            val second = BackupImporter.apply(db, rows)
            assertEquals(afterFirst, dump())
            assertEquals(ImportCounts(playEventsSkipped = 2), second)
        }

    @Test
    fun `merge keeps local data the file does not mention and never lowers a count`() =
        runBlocking {
            val dao = db.mediaDao()
            dao.upsertAnalytics(listOf(MediaAnalytics(1, 50, 0, 999), MediaAnalytics(3, 1, 0, 1)))
            dao.insertPlaylist(PlaylistEntity("local-id", "Gym", 1, false))
            dao.addMediaToPlaylist(PlaylistMediaCrossRef("local-id", 3, addedAt = 1))

            BackupImporter.apply(db, rows)

            val analytics = dao.getAllAnalytics().associateBy { it.mediaId }
            assertEquals(MediaAnalytics(1, 50, 1, 999), analytics[1])
            assertTrue(3L in analytics)
            val gym = dao.getAllPlaylistsWithRefsOnce().single()
            assertEquals("local-id", gym.playlist.id) // matched by name, not duplicated
            assertEquals(setOf(1L, 2L, 3L), gym.refs.map { it.mediaId }.toSet())
        }

    @Test
    fun `a failure at the last moment leaves the database exactly as it was`() =
        runBlocking {
            db.mediaDao().upsertAnalytics(listOf(MediaAnalytics(9, 1, 0, 1)))
            val before = dump()
            val failure = runCatching { BackupImporter.apply(db, rows) { error("disk full") } }
            assertTrue(failure.isFailure)
            assertEquals(before, dump())
        }
}
