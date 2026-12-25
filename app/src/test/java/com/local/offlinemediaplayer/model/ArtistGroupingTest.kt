package com.local.offlinemediaplayer.model

import android.net.Uri
import android.provider.MediaStore
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.repository.sanitizeMediaStoreArtist
import com.local.offlinemediaplayer.ui.screens.audio.visibleAudioLibraryTabTitles
import com.local.offlinemediaplayer.ui.screens.me.visibleTopListTabLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArtistGroupingTest {
    private var nextId = 1L

    private fun song(
        title: String,
        artist: String? = null,
        album: String? = null,
        albumArtist: String? = null,
        displayName: String = "",
        albumId: Long = 10L,
    ) = MediaFile(
        id = nextId++,
        uri = Uri.EMPTY,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        displayName = displayName,
        albumId = albumId,
        duration = 180_000L,
        isVideo = false,
    )

    // ------------------------------------------------------------------ MediaStore sentinel

    @Test
    fun mediaStoreUnknownSentinelAndBlanksSanitizeToNull() {
        assertNull(sanitizeMediaStoreArtist(null))
        assertNull(sanitizeMediaStoreArtist(""))
        assertNull(sanitizeMediaStoreArtist("   "))
        assertNull(sanitizeMediaStoreArtist(MediaStore.UNKNOWN_STRING))
        assertNull(sanitizeMediaStoreArtist("<unknown>"))
        assertNull(sanitizeMediaStoreArtist("<UNKNOWN>"))
        assertEquals("Anirudh", sanitizeMediaStoreArtist("  Anirudh  "))
    }

    @Test
    fun unknownPlaceholdersResolveToUnknownArtist() {
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.splitTokens(null))
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.splitTokens("   "))
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.splitTokens("<unknown>"))
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.splitTokens("Unknown Artist"))
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.splitTokens("N/A"))
    }

    // ------------------------------------------------------------------ Watermarks, noise & feat.

    @Test
    fun watermarksBitratesTrackNumbersAndBracketsAreStrippedWhileUnwrappingFeaturedArtists() {
        val raw =
            "02. Anirudh Ravichander (feat. Jonita Gandhi) [320kbps] {Official Audio} <HQ> " +
                "(From \"Beast\") - MassTamilan.dev.mp3"

        assertEquals(
            listOf("Anirudh Ravichander", "Jonita Gandhi"),
            ArtistGrouping.splitTokens(raw),
        )
    }

    @Test
    fun multiArtistDelimitersSplitWithoutBreakingProtectedNames() {
        assertEquals(
            listOf("Arijit Singh", "Shreya Ghoshal", "Pritam"),
            ArtistGrouping.splitTokens("Arijit Singh & Shreya Ghoshal feat. Pritam"),
        )
        assertEquals(
            listOf("Eminem", "Rihanna"),
            ArtistGrouping.splitTokens("Eminem ft. Rihanna"),
        )
        assertEquals(
            listOf("Sid Sriram", "Chinmayi"),
            ArtistGrouping.splitTokens("Sid Sriram / Chinmayi"),
        )

        // Real artist names with internal hyphens, slashes, numbers, or 'ft' substrings survive intact.
        assertEquals(listOf("Jay-Z"), ArtistGrouping.splitTokens("Jay-Z"))
        assertEquals(listOf("AC/DC"), ArtistGrouping.splitTokens("AC/DC - Back In Black"))
        assertEquals(listOf("50 Cent"), ArtistGrouping.splitTokens("50 Cent"))
        assertEquals(listOf("21 Savage"), ArtistGrouping.splitTokens("21 Savage"))
        assertEquals(listOf("Daft Punk"), ArtistGrouping.splitTokens("Daft Punk"))
    }

    @Test
    fun indicAndUnicodeScriptsKeepCombiningMarksIntact() {
        assertEquals(listOf("அனிருத்"), ArtistGrouping.splitTokens("அனிருத் - பாடல்"))
        assertEquals(listOf("अरिजीत सिंह"), ArtistGrouping.splitTokens("01 - अरिजीत सिंह [320kbps]"))
    }

    @Test
    fun messagingAndVoiceRecorderArtifactsDoNotBecomeArtists() {
        assertEquals(
            listOf(ArtistGrouping.UNKNOWN_ARTIST),
            ArtistGrouping.splitTokens("WhatsApp Audio 2026-05-01 at 10.20.30"),
        )
        assertEquals(
            listOf(ArtistGrouping.UNKNOWN_ARTIST),
            ArtistGrouping.splitTokens("AUD-20260501-WA0004"),
        )
    }

    // ------------------------------------------------------------------ Song title vs Artist dilemma

    @Test
    fun reversedTitleDashArtistExtractsArtistInsteadOfSongTitle() {
        val track =
            song(
                title = "Why This Kolaveri Di",
                artist = "Why This Kolaveri Di - Dhanush, Anirudh",
                album = "3",
            )

        assertEquals(listOf("Dhanush", "Anirudh"), ArtistGrouping.extractArtists(track))
    }

    @Test
    fun albumDashTitleTagFallsBackToAlbumArtistOrUnknownInsteadOfListingMovieOrSong() {
        val withAlbumArtist =
            song(
                title = "Hukum",
                artist = "Jailer - Hukum",
                album = "Jailer",
                albumArtist = "Anirudh Ravichander",
            )
        val withoutAlbumArtist =
            song(
                title = "Hukum",
                artist = "Jailer - Hukum",
                album = "Jailer",
                albumArtist = null,
            )

        assertEquals(listOf("Anirudh Ravichander"), ArtistGrouping.extractArtists(withAlbumArtist))
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.extractArtists(withoutAlbumArtist))
    }

    @Test
    fun filenameCopiedIntoArtistTagDoesNotCreateFakeSongTitleArtist() {
        val untaggedRip =
            song(
                title = "01_Kesariya_Full_Video_320kbps",
                artist = "01_Kesariya_Full_Video_320kbps.mp3",
                displayName = "01_Kesariya_Full_Video_320kbps.mp3",
                albumArtist = "Arijit Singh",
            )
        val untaggedWithoutFallback =
            song(
                title = "Kesariya_320kbps",
                artist = "Kesariya_320kbps",
                displayName = "Kesariya_320kbps.mp3",
                albumArtist = null,
            )

        assertEquals(listOf("Arijit Singh"), ArtistGrouping.extractArtists(untaggedRip))
        assertEquals(listOf(ArtistGrouping.UNKNOWN_ARTIST), ArtistGrouping.extractArtists(untaggedWithoutFallback))
    }

    @Test
    fun selfTitledAlbumsStillPreserveRealArtist() {
        val track =
            song(
                title = "Enter Sandman",
                artist = "Metallica",
                album = "Metallica",
            )

        assertEquals(listOf("Metallica"), ArtistGrouping.extractArtists(track))
    }

    // ------------------------------------------------------------------ Grouping & List/Detail parity

    @Test
    fun buildArtistsCollapsesSpellingVariantsAndMatchesDetailFilterExactly() {
        val library =
            listOf(
                song(title = "Jai Ho", artist = "A.R. Rahman"),
                song(title = "Kun Faya Kun", artist = "AR Rahman, Javed Ali"),
                song(title = "Roja", artist = "a.r. rahman - Roja"),
                song(title = "Untagged", artist = "<unknown>"),
            )

        val artists =
            ArtistGrouping.buildArtists(
                songs = library,
                enabled = true,
                includeUnknown = false,
                minSongs = 1,
            )

        assertEquals(listOf("A.R. Rahman", "Javed Ali"), artists.map { it.name })
        for (artist in artists) {
            val detailMatches = library.filter { ArtistGrouping.matchesArtist(it, artist.name) }
            assertEquals(artist.songCount, detailMatches.size)
        }
    }

    // ------------------------------------------------------------------ FeatureFlag toggles

    @Test
    fun disablingArtistsFeatureFlagShortCircuitsIndexingAndHidesTab() {
        val library = listOf(song(title = "Track 1", artist = "Dhanush"))

        assertTrue(ArtistGrouping.buildArtists(songs = library, enabled = false).isEmpty())

        val tabsWhenEnabled = visibleAudioLibraryTabTitles(enableArtists = true)
        val tabsWhenDisabled = visibleAudioLibraryTabTitles(enableArtists = false)

        assertTrue(R.string.audio_tab_artists in tabsWhenEnabled)
        assertFalse(R.string.audio_tab_artists in tabsWhenDisabled)
        assertEquals(
            listOf(
                R.string.audio_tab_tracks,
                R.string.audio_tab_albums,
                R.string.audio_tab_playlists,
                R.string.audio_tab_decades,
                R.string.audio_tab_shrink_it,
            ),
            tabsWhenDisabled,
        )
    }

    @Test
    fun includeUnknownAndMinSongsFlagsControlStrictness() {
        val library =
            listOf(
                song(title = "Hit 1", artist = "Anirudh"),
                song(title = "Hit 2", artist = "Anirudh"),
                song(title = "One Off", artist = "Rare Guest"),
                song(title = "No Tag", artist = "<unknown>"),
            )

        val withUnknown =
            ArtistGrouping.buildArtists(
                songs = library,
                enabled = true,
                includeUnknown = true,
                minSongs = 1,
            )
        assertTrue(withUnknown.any { it.name == ArtistGrouping.UNKNOWN_ARTIST })

        val strict =
            ArtistGrouping.buildArtists(
                songs = library,
                enabled = true,
                includeUnknown = false,
                minSongs = 2,
            )
        assertEquals(listOf("Anirudh"), strict.map { it.name })
    }

    @Test
    fun topListsArtistsTabRespectsStatsFeatureFlag() {
        assertEquals(
            listOf(R.string.top_tab_tracks, R.string.top_tab_artists, R.string.top_tab_albums),
            visibleTopListTabLabels(enableArtists = true),
        )
        assertEquals(
            listOf(R.string.top_tab_tracks, R.string.top_tab_albums),
            visibleTopListTabLabels(enableArtists = false),
        )
    }
}
