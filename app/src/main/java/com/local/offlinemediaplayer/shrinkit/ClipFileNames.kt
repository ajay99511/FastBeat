package com.local.offlinemediaplayer.shrinkit

/**
 * File naming for saved clips. Pure functions so the rules are tested rather than trusted.
 */
object ClipFileNames {
    const val EXTENSION = "m4a"
    const val MIME_TYPE = "audio/mp4"

    /** Leaves room for a " (12)" collision suffix and the extension inside FAT's 255-byte limit. */
    private const val MAX_BASE_LENGTH = 80

    // Reserved on FAT/exFAT SD cards and on Windows when the phone is browsed over MTP.
    private val ILLEGAL = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val WHITESPACE = Regex("""\s+""")

    /** Suggested base name for a clip cut from [sourceTitle]. */
    fun suggest(sourceTitle: String): String = sanitize("$sourceTitle ringtone")

    /**
     * Makes [input] safe as a file base name: strips reserved characters and any extension the user
     * typed, collapses whitespace, drops leading dots (hidden files) and caps the length. Falls back
     * to "Ringtone" when nothing usable is left.
     */
    fun sanitize(input: String): String {
        var name = input.replace(ILLEGAL, " ").replace(WHITESPACE, " ").trim()
        if (name.endsWith(".$EXTENSION", ignoreCase = true)) name = name.dropLast(EXTENSION.length + 1).trim()
        name = name.trimStart('.').trim()
        if (name.length > MAX_BASE_LENGTH) name = name.take(MAX_BASE_LENGTH).trim()
        return name.ifEmpty { "Ringtone" }
    }

    fun displayName(baseName: String): String = "${sanitize(baseName)}.$EXTENSION"

    /**
     * First of `name.m4a`, `name (1).m4a`, ... not in [taken]. Only the pre-Android-10 path needs
     * this; MediaStore renames collisions itself from API 29.
     */
    fun unique(
        baseName: String,
        taken: (String) -> Boolean,
    ): String {
        val base = sanitize(baseName)
        var candidate = "$base.$EXTENSION"
        var n = 1
        while (taken(candidate)) {
            candidate = "$base ($n).$EXTENSION"
            n++
        }
        return candidate
    }
}
