package com.local.offlinemediaplayer.shrinkit

import android.net.Uri
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioClipTest {
    private fun clip(
        id: Long,
        durationMs: Long,
        title: String = "Song $id",
        folder: String = "Music/",
        added: Long = id,
        artist: String? = null,
    ) = AudioClip(
        id = id,
        uri = mockk<Uri>(),
        title = title,
        artist = artist,
        durationMs = durationMs,
        displayName = "$title.mp3",
        mimeType = "audio/mpeg",
        sizeBytes = 0,
        dateAddedSec = added,
        albumId = 0,
        folder = folder,
    )

    @Test
    fun `under a minute is a ringtone, a minute or more is a song`() {
        assertTrue(isRingtoneLength(1))
        assertTrue(isRingtoneLength(59_999))
        assertFalse(isRingtoneLength(60_000))
        assertFalse(isRingtoneLength(0)) // unknown duration is not "short"
    }

    @Test
    fun `the clip folder is recognised in scoped and legacy form, case-insensitively`() {
        assertTrue(isInShrinkItFolder("Ringtones/FastBeat/"))
        assertTrue(isInShrinkItFolder("Ringtones/FastBeat"))
        assertTrue(isInShrinkItFolder("/storage/emulated/0/Ringtones/FastBeat"))
        assertTrue(isInShrinkItFolder("ringtones/fastbeat/"))
        assertFalse(isInShrinkItFolder("Ringtones/"))
        assertFalse(isInShrinkItFolder("Music/FastBeat/"))
        assertFalse(isInShrinkItFolder("Ringtones/FastBeatOld/"))
    }

    @Test
    fun `filters split the library and every clip lands in exactly one of ringtones or songs`() {
        val all =
            listOf(
                clip(1, 30_000),
                clip(2, 200_000),
                clip(3, 15_000, folder = "Ringtones/FastBeat/"),
                clip(4, 60_000),
            )
        assertEquals(listOf(3L, 1L), all.filtered(ClipFilter.RINGTONES, "").map { it.id })
        assertEquals(listOf(4L, 2L), all.filtered(ClipFilter.SONGS, "").map { it.id })
        assertEquals(listOf(3L), all.filtered(ClipFilter.MADE_HERE, "").map { it.id })
        assertEquals(4, all.filtered(ClipFilter.ALL, "").size)
        assertEquals(
            all.size,
            all.filtered(ClipFilter.RINGTONES, "").size + all.filtered(ClipFilter.SONGS, "").size,
        )
    }

    @Test
    fun `search matches title, artist or file name, ignoring case and surrounding space`() {
        val all =
            listOf(
                clip(1, 30_000, title = "Morning Bell"),
                clip(2, 30_000, title = "Other", artist = "Bellamy"),
                clip(3, 30_000),
            )
        assertEquals(listOf(2L, 1L), all.filtered(ClipFilter.ALL, "  BELL ").map { it.id })
        assertEquals(listOf(3L), all.filtered(ClipFilter.ALL, "song 3.mp3").map { it.id })
    }

    @Test
    fun `results are newest first`() {
        val all = listOf(clip(1, 1_000, added = 10), clip(2, 1_000, added = 30), clip(3, 1_000, added = 20))
        assertEquals(listOf(2L, 3L, 1L), all.filtered(ClipFilter.ALL, "").map { it.id })
    }
}
