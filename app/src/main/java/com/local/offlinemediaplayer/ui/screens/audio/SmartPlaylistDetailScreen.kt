package com.local.offlinemediaplayer.ui.screens.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.domain.LanguagePlaylist
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.components.MiniPlayer
import com.local.offlinemediaplayer.ui.screens.playlist.AudioPlaylistItemCard
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import com.local.offlinemediaplayer.viewmodel.SmartPlaylistType
import com.local.offlinemediaplayer.viewmodel.SmartPlaylistViewModel

/**
 * Read-only detail view for an auto-generated ("smart") playlist — either a fixed
 * [SmartPlaylistType] or a detected-language playlist (`lang_<code>`). The song ordering is intrinsic
 * to the category (e.g. Most Played is play-count descending), so this screen does NOT offer
 * re-sorting or editing — it mirrors the visuals of [PlaylistDetailScreen] but omits add/remove.
 */
@Composable
fun SmartPlaylistDetailScreen(
    typeId: String,
    viewModel: PlaybackViewModel,
    smartPlaylistViewModel: SmartPlaylistViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onNavigateToPlayer: () -> Unit,
) {
    val type = remember(typeId) { SmartPlaylistType.fromId(typeId) }
    val languageTitle = remember(typeId) { LanguagePlaylist.titleForId(typeId) }

    // Invalid route argument — bail back rather than crash.
    if (type == null && languageTitle == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val smartPlaylists by smartPlaylistViewModel.smartPlaylists.collectAsStateWithLifecycle()
    val languagePlaylists by smartPlaylistViewModel.languagePlaylists.collectAsStateWithLifecycle()
    val (title, songs) =
        resolveSmartPlaylist(
            typeId = typeId,
            type = type,
            languageTitle = languageTitle,
            smartPlaylists = smartPlaylists,
            languagePlaylists = languagePlaylists,
        )

    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isMiniPlayerVisible = currentTrack != null && !currentTrack!!.isVideo
    val bottomPadding = if (isMiniPlayerVisible) 120.dp else 16.dp

    val primaryAccent = LocalAppTheme.current.primaryColor

    var searchQuery by remember { mutableStateOf("") }
    val filteredSongs = remember(songs, searchQuery) { filterSmartSongs(songs, searchQuery) }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Warm gradient overlay at top (matches PlaylistDetailScreen)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    primaryAccent.copy(alpha = 0.28f),
                                    primaryAccent.copy(alpha = 0.08f),
                                    MaterialTheme.colorScheme.background,
                                ),
                        ),
                    ),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            SmartPlaylistTopBar(
                title = title,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                primaryAccent = primaryAccent,
                onBack = onBack,
            )

            SmartPlaylistHeader(
                title = title,
                songCount = songs.size,
                hasFilteredSongs = filteredSongs.isNotEmpty(),
                primaryAccent = primaryAccent,
                onPlayAll = { viewModel.playSmartPlaylist(typeId, filteredSongs, false) },
                onShuffle = { viewModel.playSmartPlaylist(typeId, filteredSongs, true) },
            )

            // ── Song List ──
            SmartPlaylistSongList(
                filteredSongs = filteredSongs,
                emptyMessage =
                    when {
                        searchQuery.isNotEmpty() -> stringResource(R.string.search_no_results, searchQuery)
                        type == null -> stringResource(R.string.fmt_smart_empty, title)
                        else -> stringResource(R.string.ui_nothing_here_yet_keep_listening_and)
                    },
                accentColor = primaryAccent,
                bottomPadding = bottomPadding,
                onSongClick = { index -> viewModel.playFromSmartPlaylist(typeId, filteredSongs, index) },
                onPlayNext = { viewModel.playNext(it) },
                onAddToQueue = { viewModel.addToQueue(it) },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }

        MiniPlayer(
            viewModel = viewModel,
            onTap = onNavigateToPlayer,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun SmartPlaylistSongList(
    filteredSongs: List<MediaFile>,
    emptyMessage: String,
    accentColor: Color,
    bottomPadding: Dp,
    onSongClick: (Int) -> Unit,
    onPlayNext: (MediaFile) -> Unit,
    onAddToQueue: (MediaFile) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (filteredSongs.isEmpty()) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyMessage,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(filteredSongs, key = { _, song -> song.id }) { index, song ->
                AudioPlaylistItemCard(
                    song = song,
                    accentColor = accentColor,
                    onClick = { onSongClick(index) },
                    onPlayNext = { onPlayNext(song) },
                    onAddToQueue = { onAddToQueue(song) },
                    // No onRemove — smart playlists are read-only.
                )
            }
        }
    }
}

@Composable
private fun SmartPlaylistTopBar(
    title: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    primaryAccent: Color,
    onBack: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier =
                Modifier
                    .size(40.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        CircleShape,
                    ),
        ) {
            Icon(
                Icons.Default.ArrowBackIosNew,
                contentDescription = stringResource(R.string.action_back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }

        TextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    stringResource(R.string.fmt_search_in, title),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.ui_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = primaryAccent,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
            singleLine = true,
            modifier =
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        )
    }
}

@Composable
private fun SmartPlaylistHeader(
    title: String,
    songCount: Int,
    hasFilteredSongs: Boolean,
    primaryAccent: Color,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(R.plurals.count_songs, songCount, songCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledIconButton(
                onClick = onPlayAll,
                // Disabled, not silently inert, when there is nothing to play.
                enabled = hasFilteredSongs,
                modifier = Modifier.size(48.dp),
                colors =
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = primaryAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.ui_play_all),
                    modifier = Modifier.size(22.dp),
                )
            }

            FilledIconButton(
                onClick = onShuffle,
                // Disabled, not silently inert, when there is nothing to play.
                enabled = hasFilteredSongs,
                modifier = Modifier.size(48.dp),
                colors =
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Icon(
                    Icons.Outlined.Shuffle,
                    contentDescription = stringResource(R.string.ui_shuffle),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun resolveSmartPlaylist(
    typeId: String,
    type: SmartPlaylistType?,
    languageTitle: String?,
    smartPlaylists: Map<SmartPlaylistType, List<MediaFile>>,
    languagePlaylists: List<LanguagePlaylist>,
): Pair<String, List<MediaFile>> {
    if (type != null) {
        return type.title to (smartPlaylists[type] ?: emptyList())
    }
    val languagePlaylist = languagePlaylists.find { it.id == typeId }
    val resolvedTitle = languagePlaylist?.title ?: languageTitle.orEmpty()
    return resolvedTitle to (languagePlaylist?.songs ?: emptyList())
}

private fun filterSmartSongs(
    songs: List<MediaFile>,
    query: String,
): List<MediaFile> {
    if (query.isEmpty()) return songs
    return songs.filter {
        it.title.contains(query, ignoreCase = true) ||
            (it.artist?.contains(query, ignoreCase = true) == true)
    }
}
