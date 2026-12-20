package com.local.offlinemediaplayer.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The resolver decides which local file a backup row belongs to. A wrong answer here is silent
 * corruption (play counts on the wrong song), so every ambiguous case must come out UNMATCHED.
 */
class MediaResolverTest {
    private fun media(
        name: String,
        size: Long = 1_000,
        duration: Long = 200_000,
    ) = BackupMedia(name, size, duration)

    private fun entry(
        id: Long,
        name: String,
        size: Long = 1_000,
        duration: Long = 200_000,
    ) = LibraryEntry(id, name, size, duration)

    @Test
    fun `exact name and size match`() {
        val r = MediaResolver.resolve(listOf(media("song.mp3")), listOf(entry(42, "song.mp3")))
        assertEquals(mapOf(0 to 42L), r.byIndex)
        assertEquals(1, r.matched)
        assertEquals(0, r.unmatched)
    }

    @Test
    fun `name comparison ignores case and surrounding whitespace`() {
        val r = MediaResolver.resolve(listOf(media(" Song.MP3 ")), listOf(entry(7, "song.mp3")))
        assertEquals(7L, r.byIndex[0])
    }

    @Test
    fun `different size is a different file`() {
        val r = MediaResolver.resolve(listOf(media("song.mp3", size = 1_000)), listOf(entry(1, "song.mp3", 1_001)))
        assertNull(r.byIndex[0])
        assertEquals(1, r.unmatched)
    }

    @Test
    fun `a duplicate key is settled by duration`() {
        val library = listOf(entry(1, "intro.mp3", duration = 30_000), entry(2, "intro.mp3", duration = 95_000))
        val r = MediaResolver.resolve(listOf(media("intro.mp3", duration = 95_400)), library)
        assertEquals(2L, r.byIndex[0])
    }

    @Test
    fun `a duplicate key that duration cannot settle is unmatched, never guessed`() {
        val library = listOf(entry(1, "intro.mp3"), entry(2, "intro.mp3"))
        val r = MediaResolver.resolve(listOf(media("intro.mp3")), library)
        assertNull(r.byIndex[0])
        assertEquals(1, r.unmatched)
    }

    @Test
    fun `blank names never match`() {
        val r = MediaResolver.resolve(listOf(media("")), listOf(entry(1, "")))
        assertEquals(0, r.matched)
    }

    @Test
    fun `an empty library reports every entry as unmatched`() {
        val r = MediaResolver.resolve(listOf(media("a.mp3"), media("b.mp3")), emptyList())
        assertEquals(0, r.matched)
        assertEquals(2, r.unmatched)
    }
}
