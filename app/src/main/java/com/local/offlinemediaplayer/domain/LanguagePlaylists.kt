package com.local.offlinemediaplayer.domain

import com.local.offlinemediaplayer.model.MediaFile
import java.util.Locale

/**
 * An auto-generated playlist of every song [LanguageDetector] attributed to [code]. Like the other
 * smart playlists it is derived on the fly from the library and never persisted, so it tracks
 * additions/deletions for free and can't collide with the user's own playlists.
 */
data class LanguagePlaylist(
    val code: String,
    val title: String,
    val songs: List<MediaFile>,
) {
    /** Route / playback-context id; shares the "SMART_<id>" context namespace with SmartPlaylistType. */
    val id: String get() = idFor(code)

    companion object {
        private const val ID_PREFIX = "lang_"

        fun idFor(code: String): String = ID_PREFIX + code

        fun codeFromId(id: String): String? =
            id
                .takeIf { it.startsWith(ID_PREFIX) }
                ?.removePrefix(ID_PREFIX)
                ?.ifBlank { null }

        fun titleForId(id: String): String? = codeFromId(id)?.let { LanguageDetector.displayName(it) }
    }
}

object LanguagePlaylists {
    /**
     * Groups [audio] into one playlist per detected language. Songs whose language can't be
     * determined are left out entirely. Largest playlists first; songs alphabetical within each.
     */
    fun from(
        audio: List<MediaFile>,
        displayLocale: Locale = Locale.getDefault(),
    ): List<LanguagePlaylist> =
        audio
            .mapNotNull { song -> LanguageDetector.detect(song)?.let { it to song } }
            .groupBy({ it.first }, { it.second })
            .map { (code, songs) ->
                LanguagePlaylist(
                    code = code,
                    title = LanguageDetector.displayName(code, displayLocale),
                    songs = songs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }),
                )
            }.sortedWith(compareByDescending<LanguagePlaylist> { it.songs.size }.thenBy { it.title })
}
