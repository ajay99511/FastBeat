package com.local.offlinemediaplayer.model

import com.local.offlinemediaplayer.FeatureFlags

/**
 * Helpers for turning messy offline audio metadata into clean, reliable artist entries.
 *
 * Real-world offline audio tags suffer from several common problems:
 *  1. MediaStore's `<unknown>` placeholder, blank values, or voice-note filename prefixes.
 *  2. Download watermarks (`MassTamilan.dev`, `www.PagalWorld.com`), bitrates (`[320kbps]`), file
 *     extensions (`.mp3`), leading track numbers (`01. `, `02 - `), and suffixes (`(Official Video)`).
 *  3. Combined tags (`Artist - Title`, reversed `Title - Artist`, or `Album - Title`) and songs
 *     whose title/filename was copied directly into the `artist` tag.
 *  4. Multi-artist strings joined by `,`, `;`, `|`, `/`, `&`, `vs.`, or `feat.` / `ft.` / `featuring`
 *     (including parenthesized `(feat. X)`).
 *  5. Inconsistent casing, dots, or `"The "` prefixes (`"A.R. Rahman"` vs `"AR Rahman"`,
 *     `"The Beatles"` vs `"beatles"`).
 */
object ArtistGrouping {
    const val UNKNOWN_ARTIST = "Unknown Artist"

    private const val AC_DC_PLACEHOLDER = "AC\u0000DC"
    private const val MIN_WORDS_FOR_TITLE_DUPLICATE = 4
    private const val STRAY_LEADING_CHARS = "-–—_:;|/\\*~#@\"'•,. "

    // Excludes '.' so trailing initials ("Jr.", "S. P. B.") stay intact.
    private const val STRAY_TRAILING_CHARS = "-–—_:;|/\\*~#@\"'•, "

    private val WHITESPACE = Regex("\\s+")
    private val UNDERSCORES = Regex("_+")

    /** Unwraps `(feat. X)` or `[ft. X]` into `, X` before general bracket stripping runs. */
    private val BRACKETED_FEAT =
        Regex("(?i)[(\\[{]\\s*(?:feat\\.?|ft\\.?|featuring|with)\\s+([^)\\]}]+)[)\\]}]")

    /**
     * Strips remaining `[...]`, `{...}`, `<...>`, and `(...)` metadata tags.
     * Closing `\]` and `\}` must remain escaped for Android's ICU regex engine.
     */
    @Suppress("RegExpRedundantEscape")
    private val BRACKETED_NOISE =
        Regex("\\[[^\\]]*\\]|\\{[^}]*\\}|<[^>]*>|\\([^)]*\\)")

    /** Strips leaked audio file extensions and bitrate/encoding markers (`320kbps`, `.mp3`). */
    private val AUDIO_TECH_NOISE =
        Regex("(?i)(?:\\.(?:mp3|m4a|flac|wav|ogg|aac|opus|wma)\\b|\\b\\d{2,4}\\s*kbps\\b|\\bvbr\\b)")

    /** Strips download-site URLs and domain watermarks (`MassTamilan.dev`, `www.PagalWorld.com`). */
    private val URL_OR_DOMAIN =
        Regex(
            "(?i)(?:https?://\\S+|(?:www\\.)?[\\w-]+\\." +
                "(?:com|net|org|in|io|dev|co|info|biz|me|la|xyz|site|online|live|club|wap|mobi|pk|fm|tv|cc|to)" +
                "\\b(?:/\\S*)?)",
        )

    /**
     * Strips leading track numbers (`01 - `, `02. `, `3) `, `#04 `, `Track 05: `, or zero-padded
     * `01 `) while preserving numeric artist names like `50 Cent`, `21 Savage`, and `3 Doors Down`.
     */
    private val LEADING_TRACK_NUMBER =
        Regex("(?i)^(?:(?:track\\s*)?#?\\d{1,3}\\s*(?:[-–—.):]+\\s*)+|0\\d{1,2}\\s+)")

    /** Detects raw tags carrying filename/ripping artifacts before sanitization runs. */
    private val RAW_FILENAME_ARTIFACTS =
        Regex("(?i)(?:_|\\.(?:mp3|m4a|flac|wav|ogg|aac|opus|wma)\\b|\\b\\d{2,4}\\s*kbps\\b|^0?\\d{1,2}\\s*[-.)])")

    /** Spaced dash separating segments in `Artist - Title`, `Title - Artist`, or `Album - Title`. */
    private val TITLE_BOUNDARY = Regex("\\s+[-–—]\\s+")

    /** Multi-artist delimiters: `,`, `;`, `|`, `/`, `feat.`/`ft.`/`featuring`, ` & `, ` vs. `. */
    private val SEPARATORS =
        Regex(
            "(?i)\\s*[,;|/]\\s*" +
                "|\\s+(?:feat(?:\\.\\s*|\\s+)|ft(?:\\.\\s*|\\s+)|featuring\\s+)" +
                "|^\\s*(?:feat(?:\\.\\s*|\\s+)|ft(?:\\.\\s*|\\s+)|featuring\\s+)" +
                "|\\s+(?:&|vs\\.?)\\s+",
        )

    /** Protects `AC/DC` from `/` splitting. */
    private val AC_DC_REGEX = Regex("(?i)\\bac\\s*/\\s*dc\\b")

    /** Non-music voice-note / messaging prefixes that should never become artist names. */
    private val NON_MUSIC_ARTIFACT =
        Regex(
            "(?i)^(?:whatsapp\\s+(?:audio|ptt)\\b.*|aud[-_ ]?\\d+.*|ptt[-_ ]?\\d+.*" +
                "|voice\\s*\\d+.*|record(?:ing)?[-_ ]?\\d+.*)$",
        )

    /** A usable name must contain at least one Unicode letter (any script). */
    private val HAS_LETTER = Regex("\\p{L}")

    /** Known placeholder values representing a missing artist rather than a performer. */
    private val UNKNOWN_SENTINELS =
        setOf(
            "<unknown>",
            "unknown",
            "unknown artist",
            "unknown artists",
            "n/a",
            "na",
            "null",
            "none",
            "no artist",
        )

    /**
     * Splits a raw `artist` tag into cleaned individual artist names, stripping watermarks,
     * bracketed noise, track numbers, and `"- Title"` suffixes.
     *
     * Blank, placeholder, or unparseable tags yield a single [UNKNOWN_ARTIST] entry.
     */
    fun splitTokens(rawArtist: String?): List<String> {
        val segments = sanitizeSegments(rawArtist)
        if (segments.isEmpty()) return listOf(UNKNOWN_ARTIST)

        val names = tokenizeSegment(segments.first())
        return names.ifEmpty { listOf(UNKNOWN_ARTIST) }
    }

    /**
     * Extracts artist names for a [MediaFile] by cross-checking `song.artist` against `song.title`,
     * `song.album`, and `song.displayName` (to avoid listing song or movie titles as artists) and
     * falling back to `song.albumArtist` when `song.artist` is missing or contains only title/album text.
     */
    fun extractArtists(song: MediaFile): List<String> {
        val fromPrimary = resolveFromTag(rawTag = song.artist, song = song)
        if (fromPrimary.isNotEmpty()) return fromPrimary

        val fromAlbumArtist = resolveFromTag(rawTag = song.albumArtist, song = song)
        return fromAlbumArtist.ifEmpty { listOf(UNKNOWN_ARTIST) }
    }

    /**
     * Returns `true` when [song] belongs to [artistName] under normalized [key] matching.
     *
     * Used by `ArtistDetailScreen` so detail song lists always match [buildArtists] counts.
     */
    fun matchesArtist(
        song: MediaFile,
        artistName: String,
    ): Boolean {
        val targetKey = key(artistName)
        return extractArtists(song).any { name -> key(name) == targetKey }
    }

    /**
     * Builds the sorted [Artist] directory from [songs], respecting [FeatureFlags] toggles.
     */
    fun buildArtists(
        songs: List<MediaFile>,
        enabled: Boolean = FeatureFlags.ENABLE_ARTISTS_TAB,
        includeUnknown: Boolean = FeatureFlags.INCLUDE_UNKNOWN_ARTIST,
        minSongs: Int = FeatureFlags.MIN_SONGS_PER_ARTIST,
    ): List<Artist> {
        if (!enabled || songs.isEmpty()) return emptyList()

        val unknownKey = key(UNKNOWN_ARTIST)
        val effectiveMinSongs = minSongs.coerceAtLeast(1)

        return songs
            .flatMap { song ->
                extractArtists(song).map { name -> name to song }
            }.groupBy { (name, _) ->
                key(name)
            }.filter { (artistKey, _) ->
                includeUnknown || artistKey != unknownKey
            }.mapNotNull { (_, pairs) ->
                val distinctSongs = pairs.map { it.second }.distinctBy { it.id }
                if (distinctSongs.size < effectiveMinSongs) {
                    null
                } else {
                    Artist(
                        name = displayName(pairs.map { it.first }),
                        songCount = distinctSongs.size,
                        albumCount = distinctSongs.mapNotNull { it.albumId.takeIf { id -> id > 0 } }.distinct().size,
                        albumArtUri = distinctSongs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                    )
                }
            }.sortedBy { it.name.lowercase() }
    }

    /**
     * Stable grouping key for a single artist name (case-insensitive, dot-insensitive, ignoring
     * extra whitespace and a leading `"The "`).
     */
    fun key(name: String?): String {
        val cleaned = name?.replace(WHITESPACE, " ")?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned.lowercase() in UNKNOWN_SENTINELS) {
            return UNKNOWN_ARTIST.lowercase()
        }

        val lower =
            cleaned
                .lowercase()
                .replace(".", "")
                .replace(WHITESPACE, " ")
                .trim()
                .ifEmpty { cleaned.lowercase() }
        val withoutThe = if (lower.startsWith("the ")) lower.removePrefix("the ").trim() else lower
        return withoutThe.ifEmpty { lower }
    }

    /**
     * Picks the best display label for a group of spellings sharing a [key]: most frequent spelling
     * wins, breaking ties by longest variant (`"The Beatles"` over `"Beatles"`) then alphabetically.
     */
    fun displayName(names: Collection<String?>): String {
        val cleaned =
            names
                .map { it?.replace(WHITESPACE, " ")?.trim().orEmpty() }
                .filter { it.isNotEmpty() }

        if (cleaned.isEmpty()) return UNKNOWN_ARTIST

        return cleaned
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { it.key.length }
                    .thenBy { it.key },
            ).first()
            .key
    }

    private fun resolveFromTag(
        rawTag: String?,
        song: MediaFile,
    ): List<String> {
        val segments = sanitizeSegments(rawTag)
        if (segments.isEmpty()) return emptyList()

        val titleKey = sanitizeSegments(song.title).joinToString(" ").takeIf { it.isNotEmpty() }?.let(::key)
        val albumKey = sanitizeSegments(song.album).joinToString(" ").takeIf { it.isNotEmpty() }?.let(::key)

        val chosenSegment =
            if (segments.size > 1) {
                segments.firstOrNull { segment ->
                    val segKey = key(segment)
                    segKey != titleKey && segKey != albumKey
                }
            } else {
                val single = segments.first()
                val singleKey = key(single)
                val rawStem = song.displayName.substringBeforeLast('.').trim()
                val stemKey = sanitizeSegments(rawStem).joinToString(" ").takeIf { it.isNotEmpty() }?.let(::key)
                val isDuplicatedTitle =
                    titleKey != null &&
                        singleKey == titleKey &&
                        (
                            RAW_FILENAME_ARTIFACTS.containsMatchIn(rawTag.orEmpty()) ||
                                single.split(WHITESPACE).size >= MIN_WORDS_FOR_TITLE_DUPLICATE ||
                                (rawStem.isNotEmpty() && singleKey == stemKey && rawTag?.trim() == rawStem)
                        )
                if (isDuplicatedTitle) null else single
            }

        return chosenSegment?.let(::tokenizeSegment).orEmpty()
    }

    private fun sanitizeSegments(raw: String?): List<String> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.lowercase() in UNKNOWN_SENTINELS) return emptyList()

        val normalized =
            trimmed
                .replace(UNDERSCORES, " ")
                .replace(AUDIO_TECH_NOISE, " ")
                .replace(URL_OR_DOMAIN, " ")
                .replace(BRACKETED_FEAT, ", $1 ")
                .replace(BRACKETED_NOISE, " ")
                .replace(WHITESPACE, " ")
                .trim()

        if (normalized.isEmpty() || normalized.lowercase() in UNKNOWN_SENTINELS) return emptyList()

        return normalized
            .split(TITLE_BOUNDARY)
            .map(::cleanEdgeAndTrackNumber)
            .filter { segment ->
                segment.isNotEmpty() &&
                    HAS_LETTER.containsMatchIn(segment) &&
                    segment.lowercase() !in UNKNOWN_SENTINELS &&
                    !NON_MUSIC_ARTIFACT.matches(segment)
            }
    }

    private fun tokenizeSegment(segment: String): List<String> {
        val protectedSegment = segment.replace(AC_DC_REGEX, AC_DC_PLACEHOLDER)
        return protectedSegment
            .split(SEPARATORS)
            .map { token ->
                cleanEdgeAndTrackNumber(token.replace(AC_DC_PLACEHOLDER, "AC/DC"))
            }.filter { token ->
                token.isNotEmpty() &&
                    HAS_LETTER.containsMatchIn(token) &&
                    token.lowercase() !in UNKNOWN_SENTINELS &&
                    !NON_MUSIC_ARTIFACT.matches(token)
            }.distinctBy(::key)
    }

    private fun cleanEdgeAndTrackNumber(text: String): String {
        val trimmedEdges =
            text
                .replace(WHITESPACE, " ")
                .trim()
                .trimStart { it in STRAY_LEADING_CHARS }
                .trimEnd { it in STRAY_TRAILING_CHARS }
        val withoutTrackNumber =
            trimmedEdges
                .replace(LEADING_TRACK_NUMBER, "")
                .trimStart { it in STRAY_LEADING_CHARS }
                .trimEnd { it in STRAY_TRAILING_CHARS }
        return withoutTrackNumber.replace(WHITESPACE, " ").trim()
    }
}
