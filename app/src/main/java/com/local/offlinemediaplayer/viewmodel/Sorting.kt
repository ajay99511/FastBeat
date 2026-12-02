package com.local.offlinemediaplayer.viewmodel

import com.local.offlinemediaplayer.data.AppPreferencesManager
import com.local.offlinemediaplayer.data.LibrarySort
import com.local.offlinemediaplayer.model.MediaFile

/**
 * A sortable field shown in a sort menu. Each field carries its display label
 * and the direction that makes sense when the field is first selected
 * (e.g. Title starts A-Z, Date Added starts newest-first).
 */
interface SortableField {
    val label: String
    val defaultAscending: Boolean
}

/**
 * Sort state = which field plus the current direction. Selecting the already
 * active field flips the direction; selecting a new field applies that
 * field's default direction.
 */
data class SortState<T>(
    val field: T,
    val ascending: Boolean,
) where T : Enum<T>, T : SortableField {
    constructor(field: T) : this(field, field.defaultAscending)

    fun select(clicked: T): SortState<T> = if (clicked == field) copy(ascending = !ascending) else SortState(clicked)
}

/** Sort fields for the audio, video and movie library lists. */
enum class SortField(
    override val label: String,
    override val defaultAscending: Boolean,
) : SortableField {
    DATE_ADDED("Date Added", false),
    TITLE("Title", true),
    DURATION("Runtime", true),
    MOST_PLAYED("Play Count", false),
}

/**
 * Applies a [SortState] to a media list. [playCounts] is only consulted for
 * [SortField.MOST_PLAYED].
 */
fun List<MediaFile>.applySort(
    state: SortState<SortField>,
    playCounts: Map<Long, Int> = emptyMap(),
): List<MediaFile> {
    val comparator: Comparator<MediaFile> =
        when (state.field) {
            SortField.DATE_ADDED -> compareBy { it.dateAdded }
            SortField.TITLE -> compareBy { it.title.lowercase() }
            SortField.DURATION -> compareBy { it.duration }
            SortField.MOST_PLAYED -> compareBy { playCounts[it.id] ?: 0 }
        }
    return sortedWith(if (state.ascending) comparator else comparator.reversed())
}

/**
 * Sort fields for the image grid.
 *
 * A separate enum rather than reusing [SortField], which carries `Runtime` and `Play Count` — a
 * photo has neither, and offering a user a sort that cannot order anything is worse than offering
 * three that can. `Size` is the field images need and audio and video do not expose.
 *
 * Newest-first and largest-first are the defaults people expect from a camera roll; only name
 * starts ascending.
 */
enum class ImageSortField(
    override val label: String,
    override val defaultAscending: Boolean,
) : SortableField {
    DATE_ADDED("Date Added", false),
    NAME("Name", true),
    SIZE("Size", false),
}

/** Applies an [ImageSortField] ordering. */
fun List<MediaFile>.applyImageSort(state: SortState<ImageSortField>): List<MediaFile> {
    val comparator: Comparator<MediaFile> =
        when (state.field) {
            ImageSortField.DATE_ADDED -> compareBy { it.dateAdded }
            ImageSortField.NAME -> compareBy { it.title.lowercase() }
            ImageSortField.SIZE -> compareBy { it.size }
        }
    return sortedWith(if (state.ascending) comparator else comparator.reversed())
}

/** Sort fields for the album grid/list. */
enum class AlbumSortField(
    override val label: String,
    override val defaultAscending: Boolean,
) : SortableField {
    NAME("Name", true),
    ARTIST("Artist", true),
    YEAR("Year", false),
    SONG_COUNT("Song Count", false),
}

/**
 * Sort options for the audio playlist detail screen.
 *
 * Declared here rather than in the screen that renders the menu because `SortPreferencesManager`
 * persists the selected ordinal: a `data` class must not have to import from `ui`. Unlike
 * [SortField] these do not carry a default direction — the playlist screens sort in one direction
 * only — so they deliberately do not implement [SortableField].
 */
enum class AudioSortOption(
    val label: String,
) {
    DEFAULT("Default"),
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration"),
    SIZE("Size"),
    DATE_MODIFIED("Date Modified"),
    MOST_PLAYED("Most Played"),
    LATEST("Latest"),
}

/** Sort options for the video playlist detail screen. See [AudioSortOption] for why this lives here. */
enum class VideoSortOption(
    val label: String,
) {
    DEFAULT("Default"),
    TITLE("Title"),
    DURATION("Duration"),
    SIZE("Size"),
    DATE_MODIFIED("Date Modified"),
    MOST_PLAYED("Most Played"),
    LATEST("Latest"),
}

// Legacy combined field+direction sort enums. Superseded by SortState; retained only so persisted
// preference ordinals can be migrated. Do not reorder or remove entries.
enum class SortOption {
    TITLE_ASC,
    TITLE_DESC,
    DURATION_ASC,
    DURATION_DESC,
    DATE_ADDED_DESC,
    MOST_PLAYED,
}

enum class AlbumSortOption {
    NAME_ASC,
    ARTIST_ASC,
    YEAR_DESC,
    SONG_COUNT_DESC,
}

internal suspend fun AppPreferencesManager.loadMediaSortState(sort: LibrarySort): SortState<SortField> {
    val stored = getSort(sort)
    if (stored == null) {
        val legacy = SortOption.entries.getOrNull(getLegacySortOrdinal(sort) ?: -1)
        val migrated =
            when (legacy) {
                SortOption.TITLE_ASC -> SortState(SortField.TITLE, ascending = true)
                SortOption.TITLE_DESC -> SortState(SortField.TITLE, ascending = false)
                SortOption.DURATION_ASC -> SortState(SortField.DURATION, ascending = true)
                SortOption.DURATION_DESC -> SortState(SortField.DURATION, ascending = false)
                SortOption.MOST_PLAYED -> SortState(SortField.MOST_PLAYED)
                SortOption.DATE_ADDED_DESC, null -> SortState(SortField.DATE_ADDED)
            }
        setSort(sort, migrated.field.ordinal, migrated.ascending)
        return migrated
    }
    val field = SortField.entries.getOrElse(stored.fieldOrdinal) { SortField.DATE_ADDED }
    return SortState(field, stored.ascending ?: field.defaultAscending)
}

internal suspend fun AppPreferencesManager.loadImageSortState(): SortState<ImageSortField> {
    val stored = getSort(LibrarySort.IMAGES) ?: return SortState(ImageSortField.DATE_ADDED)
    val field = ImageSortField.entries.getOrElse(stored.fieldOrdinal) { ImageSortField.DATE_ADDED }
    return SortState(field, stored.ascending ?: field.defaultAscending)
}

internal suspend fun AppPreferencesManager.loadAlbumSortState(sort: LibrarySort): SortState<AlbumSortField> {
    val stored = getSort(sort)
    if (stored == null) {
        val legacy = AlbumSortOption.entries.getOrNull(getLegacySortOrdinal(sort) ?: -1)
        val migrated =
            when (legacy) {
                AlbumSortOption.ARTIST_ASC -> SortState(AlbumSortField.ARTIST)
                AlbumSortOption.YEAR_DESC -> SortState(AlbumSortField.YEAR)
                AlbumSortOption.SONG_COUNT_DESC -> SortState(AlbumSortField.SONG_COUNT)
                AlbumSortOption.NAME_ASC, null -> SortState(AlbumSortField.NAME)
            }
        setSort(sort, migrated.field.ordinal, migrated.ascending)
        return migrated
    }
    val field = AlbumSortField.entries.getOrElse(stored.fieldOrdinal) { AlbumSortField.NAME }
    return SortState(field, stored.ascending ?: field.defaultAscending)
}
