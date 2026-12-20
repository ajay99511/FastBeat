package com.local.offlinemediaplayer.data.backup

import com.local.offlinemediaplayer.model.BackupError
import com.local.offlinemediaplayer.model.BackupException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The import file is untrusted input; every malformed shape must be rejected whole, with the right reason. */
class BackupCodecTest {
    private val snapshot =
        BackupSnapshot(
            format = BackupCodec.FORMAT,
            formatVersion = BackupCodec.FORMAT_VERSION,
            createdAt = 1_700_000_000_000,
            app = BackupAppInfo("1.8.0", 280),
            dbSchemaVersion = 5,
            media = listOf(BackupMedia("song.mp3", 5_000, 200_000)),
            history = listOf(BackupHistory(0, 1_000, 200_000, 10, "AUDIO")),
            analytics = listOf(BackupAnalytics(0, 3, 1, 10)),
            dailyPlaytime = listOf(BackupDailyPlaytime(86_400_000, 60_000)),
            playEvents = listOf(BackupPlayEvent(0, 10)),
            playlists = listOf(BackupPlaylist("Gym", false, 5, listOf(BackupPlaylistItem(0, 6)))),
            bookmarks = listOf(BackupBookmark(0, 30_000, "chorus", 7)),
            preferences =
                BackupPreferences(
                    isDarkMode = true,
                    themeId = "blue",
                    sorts = mapOf("sort_audio" to BackupSort(2, true)),
                ),
        )

    private fun errorOf(text: String): BackupError? =
        (BackupCodec.decode(text).exceptionOrNull() as? BackupException)?.error

    @Test
    fun `encode then decode is lossless`() {
        assertEquals(snapshot, BackupCodec.decode(BackupCodec.encode(snapshot)).getOrThrow())
    }

    @Test
    fun `the file carries the magic and version and no local ids or paths`() {
        val text = BackupCodec.encode(snapshot)
        assertTrue(text.contains("\"format\":\"fastbeat.backup\""))
        assertTrue(text.contains("\"formatVersion\":1"))
        assertFalse(text.contains("mediaId"))
        assertFalse(text.contains("/storage/"))
    }

    @Test
    fun `a file that is not JSON is not a backup`() {
        assertEquals(BackupError.NOT_A_BACKUP, errorOf("\u0089PNG\r\n"))
    }

    @Test
    fun `another app's JSON is not a backup`() {
        assertEquals(BackupError.NOT_A_BACKUP, errorOf("""{"name":"something else"}"""))
        assertEquals(BackupError.NOT_A_BACKUP, errorOf("""[1,2,3]"""))
    }

    @Test
    fun `a file from a newer format is refused with its own reason`() {
        val text = BackupCodec.encode(snapshot).replace("\"formatVersion\":1", "\"formatVersion\":2")
        assertEquals(BackupError.TOO_NEW, errorOf(text))
    }

    @Test
    fun `a truncated file is not a backup`() {
        val text = BackupCodec.encode(snapshot)
        assertEquals(BackupError.NOT_A_BACKUP, errorOf(text.take(text.length / 2)))
    }

    @Test
    fun `a media index outside the media list makes the whole file corrupt`() {
        val bad = snapshot.copy(bookmarks = listOf(BackupBookmark(m = 9, timestampMs = 1, label = "", createdAt = 1)))
        assertEquals(BackupError.CORRUPT, errorOf(BackupCodec.encode(bad)))
    }

    @Test
    fun `negative counts make the file corrupt`() {
        val bad = snapshot.copy(analytics = listOf(BackupAnalytics(0, -1, 0, 0)))
        assertEquals(BackupError.CORRUPT, errorOf(BackupCodec.encode(bad)))
    }

    @Test
    fun `unknown fields from a future minor version are ignored`() {
        val text = BackupCodec.encode(snapshot).replaceFirst("{", """{"addedLater":{"x":1},""")
        assertEquals(snapshot, BackupCodec.decode(text).getOrThrow())
    }
}
