package com.local.offlinemediaplayer

/**
 * Central code-level feature switches and artist-extraction tuning variables.
 *
 * Flip these constants to toggle the Artists feature (or tune its strictness) across UI tabs,
 * navigation routes, and ViewModel indexing without commenting out screens or shifting tab indices.
 */
object FeatureFlags {
    /**
     * Master switch for the **Music -> Artists** tab and **Artist Detail** screen.
     *
     * - `true`: Shows the `ARTISTS` tab in `AudioLibraryScreen`, enables `artist_detail` navigation,
     *   and indexes sanitized artists in `LibraryViewModel`.
     * - `false`: Hides the `ARTISTS` tab, skips artist indexing in `LibraryViewModel`, and disables
     *   the `artist_detail` route in `AudioNavigationHost`.
     */
    const val ENABLE_ARTISTS_TAB: Boolean = true

    /**
     * Controls whether tracks with no identifiable artist are grouped under `"Unknown Artist"` in
     * the **Music -> Artists** list.
     *
     * Defaults to `false` so untagged or unparseable files do not create a noisy catch-all entry.
     */
    const val INCLUDE_UNKNOWN_ARTIST: Boolean = false

    /**
     * Minimum number of songs an artist must have to appear in the **Music -> Artists** tab.
     *
     * Increase to `2` if you want one-off outlier tags hidden automatically.
     */
    const val MIN_SONGS_PER_ARTIST: Int = 1

    /**
     * Controls whether the **Artists** chip is shown in **Me / Stats -> Top This Week/Month/Year**.
     */
    const val ENABLE_TOP_ARTISTS_STATS: Boolean = true
}
