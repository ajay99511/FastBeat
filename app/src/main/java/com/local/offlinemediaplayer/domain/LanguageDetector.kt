package com.local.offlinemediaplayer.domain

import com.local.offlinemediaplayer.model.MediaFile
import java.util.Locale

/**
 * Best-effort, metadata-only guess at the language a song is sung in, as a BCP-47 language code
 * ("te", "hi", "en", ...). Returns null whenever the evidence is missing or contradictory — an
 * unclassified song is fine, a misclassified one is a bug the user sees in a playlist.
 *
 * MediaStore has no language column, so this reads the signals taggers actually leave, strongest
 * first, and the first signal that names exactly ONE language wins:
 *
 *  1. **Genre** — "Telugu", "Bollywood", "K-Pop", "తెలుగు".
 *  2. **A bracketed tag in title or album** — "Srivalli (Hindi Version)", "RRR [Tamil]". Brackets
 *     starting with "from" are skipped: `(From "English Vinglish")` names a film, not a language.
 *  3. **A folder name** — "/Music/Malayalam/...".
 *  4. **The script of title/artist/album** — only scripts used by a single major language.
 *     Devanagari (Hindi/Marathi/Nepali), Arabic, Cyrillic, Bengali and Han-only text are
 *     deliberately NOT mapped: guessing there is wrong too often.
 *
 * Language names are NOT hard-coded: the vocabulary is generated from every ISO language the
 * platform knows, in both English and native spelling, so this works for any user's library.
 */
object LanguageDetector {
    // Display names that collide with genre or everyday words. "Latin" is a music genre (Latin
    // American), "Irish" is usually English-language folk.
    private val EXCLUDED_KEYS = setOf("latin", "latina", "irish")
    private val EXCLUDED_CODES = setOf("la")

    /** Film-industry and genre nicknames that imply a language but are not language names. */
    private val ALIASES =
        mapOf(
            "bollywood" to "hi",
            "हिंदी" to "hi",
            "tollywood" to "te",
            "kollywood" to "ta",
            "mollywood" to "ml",
            "sandalwood" to "kn",
            "pollywood" to "pa",
            "bhangra" to "pa",
            "odia" to "or",
            "oriya" to "or",
            "bangla" to "bn",
            "farsi" to "fa",
            "bhojpuri" to "bho",
            "haryanvi" to "bgc",
            "konkani" to "kok",
            "tulu" to "tcy",
            "rajasthani" to "raj",
            "kpop" to "ko",
            "k pop" to "ko",
            "jpop" to "ja",
            "j pop" to "ja",
            "cpop" to "zh",
            "c pop" to "zh",
            "mandopop" to "zh",
            "cantopop" to "zh",
        )

    /** Normalized phrase (1-3 words) -> language code. Built once; ~400 entries. */
    private val keywords: Map<String, String> by lazy { buildKeywords() }

    private const val MAX_NGRAM = 3
    private const val MIN_SCRIPT_LETTERS = 3
    private const val MIN_SCRIPT_SHARE = 0.6
    private const val MIN_ASCII_KEYWORD_LENGTH = 4
    private const val MAX_ASCII_CODE_POINT = 127

    private val SCRIPT_LANGUAGES =
        mapOf(
            Character.UnicodeScript.TELUGU to "te",
            Character.UnicodeScript.TAMIL to "ta",
            Character.UnicodeScript.MALAYALAM to "ml",
            Character.UnicodeScript.KANNADA to "kn",
            Character.UnicodeScript.GUJARATI to "gu",
            Character.UnicodeScript.GURMUKHI to "pa",
            Character.UnicodeScript.ORIYA to "or",
            Character.UnicodeScript.SINHALA to "si",
            Character.UnicodeScript.HANGUL to "ko",
            Character.UnicodeScript.HIRAGANA to "ja",
            Character.UnicodeScript.KATAKANA to "ja",
            Character.UnicodeScript.THAI to "th",
            Character.UnicodeScript.LAO to "lo",
            Character.UnicodeScript.KHMER to "km",
            Character.UnicodeScript.MYANMAR to "my",
            Character.UnicodeScript.GEORGIAN to "ka",
            Character.UnicodeScript.ARMENIAN to "hy",
            Character.UnicodeScript.GREEK to "el",
            Character.UnicodeScript.HEBREW to "he",
        )

    private val IGNORED_SCRIPTS =
        setOf(
            Character.UnicodeScript.COMMON,
            Character.UnicodeScript.INHERITED,
            Character.UnicodeScript.UNKNOWN,
            Character.UnicodeScript.LATIN,
        )

    fun detect(song: MediaFile): String? =
        detect(
            title = song.title,
            artist = song.artist,
            album = song.album,
            genre = song.genre,
            path = song.path,
        )

    fun detect(
        title: String,
        artist: String?,
        album: String?,
        genre: String?,
        path: String,
    ): String? {
        languagesIn(genre).singleOrNull()?.let { return it }

        val bracketed = bracketedTags(title) + bracketedTags(album)
        bracketed.flatMapTo(mutableSetOf()) { languagesIn(it) }.singleOrNull()?.let { return it }

        folderNames(path).flatMapTo(mutableSetOf()) { languagesIn(it) }.singleOrNull()?.let { return it }

        return scriptLanguage(listOfNotNull(title, album, artist))
    }

    /**
     * User-facing name for [code] in [displayLocale] — "Telugu" on an English device, "తెలుగు" on
     * a Telugu one. Falls back to the upper-cased code if the platform has no name for it.
     */
    fun displayName(
        code: String,
        displayLocale: Locale = Locale.getDefault(),
    ): String {
        val name = Locale.forLanguageTag(code).getDisplayLanguage(displayLocale)
        if (name.isBlank() || name.equals(code, ignoreCase = true)) return code.uppercase(Locale.ROOT)
        return name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(displayLocale) else it.toString() }
    }

    // ------------------------------------------------------------------ signals

    /** Every language whose name appears as a whole word (or 2-3 word phrase) in [text]. */
    internal fun languagesIn(text: String?): Set<String> {
        if (text.isNullOrBlank()) return emptySet()
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return emptySet()
        val found = mutableSetOf<String>()
        for (start in tokens.indices) {
            for (length in 1..MAX_NGRAM) {
                if (start + length > tokens.size) break
                val phrase = tokens.subList(start, start + length).joinToString(" ")
                keywords[phrase]?.let { found += it }
            }
        }
        return found
    }

    private val BRACKETS = Regex("""[(\[{]([^)\]}]*)[)\]}]""")

    private fun bracketedTags(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        return BRACKETS
            .findAll(text)
            .map { it.groupValues[1].trim() }
            // (From "Movie") / (Feat. ...) name other works or people, not the language.
            .filterNot { inner ->
                val lower = inner.lowercase(Locale.ROOT)
                lower.startsWith("from") ||
                    lower.startsWith("feat") ||
                    lower.startsWith("ft") ||
                    inner.contains('"') ||
                    inner.contains('“')
            }.toList()
    }

    private fun folderNames(path: String): List<String> {
        if (path.isBlank()) return emptyList()
        return path
            .replace('\\', '/')
            .split('/')
            .dropLast(1) // the file name itself
            .filter { it.isNotBlank() }
    }

    private fun scriptLanguage(texts: List<String>): String? {
        val counts = HashMap<String, Int>()
        var hanLetters = 0
        var otherLetters = 0

        for (text in texts) {
            forEachLetterCodePoint(text) { cp ->
                val script = Character.UnicodeScript.of(cp)
                if (script !in IGNORED_SCRIPTS) {
                    val lang = SCRIPT_LANGUAGES[script]
                    when {
                        lang != null -> counts.merge(lang, 1, Int::plus)
                        script == Character.UnicodeScript.HAN -> hanLetters++
                        else -> otherLetters++
                    }
                }
            }
        }

        // Kanji alongside kana is Japanese; Han on its own could be Chinese or Japanese -> unknown.
        if ((counts["ja"] ?: 0) > 0) counts["ja"] = counts.getValue("ja") + hanLetters else otherLetters += hanLetters

        val (lang, count) = counts.entries.singleOrNull() ?: return null
        val total = count + otherLetters
        if (count < MIN_SCRIPT_LETTERS) return null
        if (count.toDouble() / total < MIN_SCRIPT_SHARE) return null
        return lang
    }

    // ------------------------------------------------------------------ vocabulary

    private fun buildKeywords(): Map<String, String> {
        val map = HashMap<String, String>()
        val ambiguous = HashSet<String>()

        fun put(
            name: String,
            code: String,
        ) {
            val key = normalizeKeyword(name, code) ?: return
            val existing = map[key]
            if (existing != null && existing != code) ambiguous += key else map[key] = code
        }

        for (iso in Locale.getISOLanguages()) {
            val locale = Locale.forLanguageTag(iso)
            // toLanguageTag canonicalizes legacy codes (iw -> he, in -> id, ji -> yi).
            val code = locale.toLanguageTag()
            if (code !in EXCLUDED_CODES && code != "und") {
                put(locale.getDisplayLanguage(Locale.ENGLISH), code)
                put(locale.getDisplayLanguage(locale), code)
            }
        }
        ambiguous.forEach { map.remove(it) }

        // Aliases are curated, so they win over anything generated.
        ALIASES.forEach { (alias, code) -> map[tokenize(alias).joinToString(" ")] = code }
        return map
    }

    private fun normalizeKeyword(
        name: String,
        code: String,
    ): String? {
        val key = tokenize(name).joinToString(" ")
        if (key.isEmpty() || key in EXCLUDED_KEYS || key == code) return null
        // Short ASCII names ("Ewe", "Ido", "Twi") collide with ordinary words.
        val isShortAscii = key.length < MIN_ASCII_KEYWORD_LENGTH && key.all { it.code <= MAX_ASCII_CODE_POINT }
        return if (isShortAscii) null else key
    }

    /**
     * Lower-cases and splits on anything that is not a letter, digit or combining mark. Marks must
     * be kept: Indic vowel signs (e.g. the "ె" in "తెలుగు") are marks, not letters, and splitting
     * on them would shred every native-script name.
     */
    private fun tokenize(text: String): List<String> {
        val lower = text.lowercase(Locale.ROOT)
        val sb = StringBuilder(lower.length)
        var i = 0
        while (i < lower.length) {
            val cp = lower.codePointAt(i)
            i += Character.charCount(cp)
            val keep =
                Character.isLetterOrDigit(cp) ||
                    when (Character.getType(cp).toByte()) {
                        Character.NON_SPACING_MARK,
                        Character.COMBINING_SPACING_MARK,
                        Character.ENCLOSING_MARK,
                        -> true
                        else -> false
                    }
            if (keep) sb.appendCodePoint(cp) else sb.append(' ')
        }
        return sb.split(' ').filter { it.isNotEmpty() }
    }
}

private inline fun forEachLetterCodePoint(
    text: String,
    action: (Int) -> Unit,
) {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        i += Character.charCount(cp)
        if (Character.isLetter(cp)) action(cp)
    }
}
