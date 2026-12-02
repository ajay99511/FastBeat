package com.local.offlinemediaplayer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class LanguageDetectorTest {
    private fun detect(
        title: String = "Untitled",
        artist: String? = null,
        album: String? = null,
        genre: String? = null,
        path: String = "",
    ): String? =
        LanguageDetector.detect(
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            path = path,
        )

    // ------------------------------------------------------------------ genre signal

    @Test
    fun genre_detectsCommonAndIndicLanguages() {
        assertEquals("te", detect(genre = "Telugu"))
        assertEquals("hi", detect(genre = "Hindi"))
        assertEquals("en", detect(genre = "English"))
        assertEquals("ta", detect(genre = "Tamil"))
        assertEquals("ml", detect(genre = "Malayalam"))
        assertEquals("fr", detect(genre = "French"))
        assertEquals("es", detect(genre = "Spanish"))
    }

    @Test
    fun genre_detectsIndustryNicknamesAndNativeNames() {
        assertEquals("hi", detect(genre = "Bollywood"))
        assertEquals("te", detect(genre = "Tollywood"))
        assertEquals("ta", detect(genre = "Kollywood"))
        assertEquals("ml", detect(genre = "Mollywood"))
        assertEquals("ko", detect(genre = "K-Pop"))
        assertEquals("ja", detect(genre = "J-Pop"))
        assertEquals("te", detect(genre = "తెలుగు"))
        assertEquals("hi", detect(genre = "हिंदी"))
        assertEquals("ta", detect(genre = "தமிழ்"))
        assertEquals("ml", detect(genre = "മലയാളം"))
    }

    @Test
    fun genre_excludesAmbiguousGenresAndShortAsciiCodes() {
        assertNull(detect(genre = "Latin"))
        assertNull(detect(genre = "Irish"))
        assertNull(detect(genre = "Pop"))
        assertNull(detect(genre = "Rock"))
        assertNull(detect(genre = "Ewe"))
        assertNull(detect(genre = "Ido"))
        assertNull(detect(genre = "Twi"))
    }

    @Test
    fun genre_ignoresMixedOrContradictoryTagsUnlessDisambiguated() {
        assertNull(detect(genre = "Telugu, Hindi"))
        // Bracketed tag resolves the tie when genre names two languages.
        assertEquals("te", detect(title = "Srivalli (Telugu)", genre = "Telugu, Hindi"))
    }

    // ------------------------------------------------------------------ bracketed tags

    @Test
    fun brackets_detectsLanguageInsideParenthesesBracketsOrBraces() {
        assertEquals("te", detect(title = "Naatu Naatu (Telugu Version)"))
        assertEquals("ta", detect(title = "RRR [Tamil]"))
        assertEquals("ml", detect(album = "Pushpa {Malayalam}"))
        assertEquals("hi", detect(album = "Kesariya (Hindi Soundtrack)"))
    }

    @Test
    fun brackets_skipsFromAndFeaturingClauses() {
        assertNull(detect(title = "Song (From \"English Vinglish\")"))
        assertNull(detect(title = "Track (From English Vinglish)"))
        assertNull(detect(title = "Track (feat. Hindi Boy)"))
        assertNull(detect(title = "Track (ft. Tamil Star)"))
    }

    @Test
    fun brackets_genreTakesPrecedenceOverBrackets() {
        assertEquals("te", detect(title = "Song (Hindi Version)", genre = "Telugu"))
    }

    // ------------------------------------------------------------------ folder names

    @Test
    fun folders_detectsLanguageFromParentDirectory() {
        assertEquals("te", detect(path = "/storage/emulated/0/Music/Telugu/Pushpa/Srivalli.mp3"))
        assertEquals("ml", detect(path = "/storage/emulated/0/Music/Malayalam/Track.flac"))
        assertEquals("hi", detect(path = "C:\\Music\\Hindi\\Song.mp3"))
    }

    @Test
    fun folders_ignoresFileNameAndAmbiguousMultipleFolders() {
        // File name itself is dropped — only parent folders count.
        assertNull(detect(path = "/storage/emulated/0/Music/Telugu.mp3"))
        assertNull(detect(path = "/storage/emulated/0/Music/Telugu/Hindi/Song.mp3"))
    }

    // ------------------------------------------------------------------ script fallback

    @Test
    fun script_detectsUnambiguousNativeScripts() {
        assertEquals("te", detect(title = "నాటు నాటు"))
        assertEquals("ta", detect(title = "வாத்தி கம்மிங்"))
        assertEquals("ml", detect(title = "ജിമിക്കി കമ്മൽ"))
        assertEquals("ko", detect(title = "강남스타일"))
        assertEquals("ja", detect(title = "さくらんぼ"))
        // Kanji alongside kana resolves to Japanese.
        assertEquals("ja", detect(title = "東京のさくら"))
    }

    @Test
    fun script_skipsSharedOrAmbiguousScriptsAndTooFewLetters() {
        // Devanagari is shared across Hindi, Marathi, Nepali, etc.
        assertNull(detect(title = "नमस्ते"))
        // Han-only could be Chinese or Japanese.
        assertNull(detect(title = "東京物語"))
        // Latin script alone gives no language.
        assertNull(detect(title = "Hello World", artist = "Unknown", album = "Hits"))
        // Too few non-Latin letters (< 3).
        assertNull(detect(title = "నా"))
        // Mixed scripts with no clear majority (< 60%).
        assertNull(detect(title = "నాటు नमस्ते"))
    }

    // ------------------------------------------------------------------ display name

    @Test
    fun displayName_resolvesDynamicallyForAnyBcp47Code() {
        assertEquals("Telugu", LanguageDetector.displayName("te", Locale.ENGLISH))
        assertEquals("Hindi", LanguageDetector.displayName("hi", Locale.ENGLISH))
        assertEquals("English", LanguageDetector.displayName("en", Locale.ENGLISH))
        assertEquals("Tamil", LanguageDetector.displayName("ta", Locale.ENGLISH))
        assertEquals("Malayalam", LanguageDetector.displayName("ml", Locale.ENGLISH))
        assertEquals("Korean", LanguageDetector.displayName("ko", Locale.ENGLISH))
    }

    @Test
    fun displayName_fallsBackToUppercasedCodeWhenUnknown() {
        assertEquals("XYZ", LanguageDetector.displayName("xyz", Locale.ENGLISH))
    }
}
