package com.local.offlinemediaplayer.domain

import android.net.Uri
import com.local.offlinemediaplayer.model.MediaFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class LanguagePlaylistsTest {
    private var nextId = 1L

    private fun song(
        title: String,
        artist: String? = "Artist",
        album: String? = null,
        genre: String? = null,
        path: String = "",
    ) = MediaFile(
        id = nextId++,
        uri = Uri.EMPTY,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        path = path,
        duration = 180_000L,
        isVideo = false,
    )

    @Test
    fun omitsUnidentifiedSongsAndDoesNothingWhenNoneDetected() {
        val plain = listOf(song("Track One"), song("Track Two", genre = "Pop"))
        assertTrue(LanguagePlaylists.from(plain, Locale.ENGLISH).isEmpty())
    }

    @Test
    fun groupsByDetectedLanguageAndOrdersPlaylistsByCountDescThenTitle() {
        val songs =
            listOf(
                song("Zebra", genre = "Hindi"),
                song("Alpha", genre = "Hindi"),
                song("Srivalli", genre = "Telugu"),
                song("Unknown Song"),
                song("Rowdy Baby", genre = "Tamil"),
            )

        val result = LanguagePlaylists.from(songs, Locale.ENGLISH)

        // Hindi has 2 songs (first), Tamil & Telugu tie at 1 and break alphabetically (Tamil, Telugu).
        assertEquals(listOf("Hindi", "Tamil", "Telugu"), result.map { it.title })
        assertEquals(listOf("lang_hi", "lang_ta", "lang_te"), result.map { it.id })
        // Within each playlist, songs are sorted alphabetically case-insensitively.
        assertEquals(listOf("Alpha", "Zebra"), result.first().songs.map { it.title })
    }

    @Test
    fun idRoundTripResolvesLanguageCodeAndTitle() {
        val id = LanguagePlaylist.idFor("ml")
        assertEquals("lang_ml", id)
        assertEquals("ml", LanguagePlaylist.codeFromId(id))
        assertEquals("Malayalam", LanguageDetector.displayName("ml", Locale.ENGLISH))
        assertNull(LanguagePlaylist.codeFromId("most_played"))
        assertNull(LanguagePlaylist.codeFromId("lang_"))
        assertNull(LanguagePlaylist.titleForId("most_played"))
    }
}
