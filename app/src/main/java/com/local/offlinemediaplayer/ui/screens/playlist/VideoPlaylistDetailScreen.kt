package com.local.offlinemediaplayer.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.common.FormatUtils
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme
import com.local.offlinemediaplayer.viewmodel.LibraryViewModel
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import com.local.offlinemediaplayer.viewmodel.PlaylistViewModel
import com.local.offlinemediaplayer.viewmodel.VideoSortOption
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun VideoPlaylistDetailScreen(
    playlistId: String,
    viewModel: PlaybackViewModel,
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onNavigateToPlayer: (MediaFile, List<MediaFile>) -> Unit,
) {
    val playlists by playlistViewModel.videoPlaylists.collectAsStateWithLifecycle()
    val allVideos by libraryViewModel.videoList.collectAsStateWithLifecycle()

    // Show loading state if playlists haven't hydrated from DB yet
    if (playlists.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    val playlist = playlists.find { it.id == playlistId }

    // Safety check if playlist was deleted
    if (playlist == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val videosById = remember(allVideos) { allVideos.associateBy { it.id } }
    val videos =
        remember(playlist.mediaIds, videosById) {
            playlist.mediaIds.mapNotNull { id -> videosById[id] }
        }

    // Colors
    val primaryAccent = LocalAppTheme.current.primaryColor

    // UI States
    var searchQuery by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }

    // Removing an item is instant; the snackbar offers it back in its original place (UX audit m3).
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val removedMessage = stringResource(R.string.undo_playlist_item_removed)
    val undoLabel = stringResource(R.string.action_undo)
    val removeWithUndo: (Long) -> Unit = { mediaId ->
        playlistViewModel.removeSongFromPlaylist(playlistId, mediaId)
        snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(removedMessage, undoLabel, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) playlistViewModel.undoRemoveFromPlaylist()
        }
    }

    // Sort state — restored from persistence, keyed by playlistId
    // Seeded with the default and hydrated by the LaunchedEffect below (P5-C.2).
    var selectedSort by remember { mutableStateOf(VideoSortOption.DEFAULT) }
    var sortAscending by remember { mutableStateOf(true) }

    // Persist sort changes immediately
    fun persistSortState(
        sort: VideoSortOption,
        ascending: Boolean,
    ) {
        selectedSort = sort
        sortAscending = ascending
        playlistViewModel.saveVideoPlaylistSort(playlistId, sort, ascending)
    }

    // Reset sort state when playlistId changes
    LaunchedEffect(playlistId) {
        val (sort, asc) = playlistViewModel.getVideoPlaylistSort(playlistId)
        selectedSort = sort
        sortAscending = asc
    }

    // Fetch analytics for Most Played sort
    var playCountMap by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    LaunchedEffect(videos) {
        if (videos.isNotEmpty()) {
            val analytics = playlistViewModel.getAnalyticsForIds(videos.map { it.id })
            playCountMap = analytics.associate { it.mediaId to it.playCount }
        }
    }

    // Sort + Filter
    val sortedAndFilteredVideos =
        remember(videos, searchQuery, selectedSort, sortAscending, playCountMap) {
            val filtered =
                if (searchQuery.isEmpty()) {
                    videos
                } else {
                    videos.filter { it.title.contains(searchQuery, ignoreCase = true) }
                }

            val sorted =
                when (selectedSort) {
                    VideoSortOption.DEFAULT -> filtered
                    VideoSortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
                    VideoSortOption.DURATION -> filtered.sortedBy { it.duration }
                    VideoSortOption.SIZE -> filtered.sortedBy { it.size }
                    VideoSortOption.DATE_MODIFIED -> filtered.sortedBy { it.dateModified }
                    VideoSortOption.MOST_PLAYED -> filtered.sortedBy { playCountMap[it.id] ?: 0 }
                    VideoSortOption.LATEST -> filtered.sortedBy { it.dateAdded }
                }

            if (selectedSort != VideoSortOption.DEFAULT && !sortAscending) {
                sorted.reversed()
            } else {
                sorted
            }
        }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Warm gradient overlay at top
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

        // CONTENT
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Top Bar: Back + Search + Grid Toggle ──
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Back Button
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

                // Search Field
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.fmt_search_in, playlist.name),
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
                            IconButton(onClick = { searchQuery = "" }) {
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
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            ),
                )

                // Sort Toggle
                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.ui_sort),
                            tint =
                                if (selectedSort != VideoSortOption.DEFAULT) {
                                    primaryAccent
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                    ) {
                        VideoSortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            option.label,
                                            color =
                                                if (selectedSort == option) {
                                                    primaryAccent
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                        )
                                        if (selectedSort == option && option != VideoSortOption.DEFAULT) {
                                            Icon(
                                                if (!sortAscending) {
                                                    Icons.Default.ArrowDownward
                                                } else {
                                                    Icons.Default.ArrowUpward
                                                },
                                                contentDescription = null,
                                                tint = primaryAccent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    if (selectedSort == option && option != VideoSortOption.DEFAULT) {
                                        persistSortState(option, !sortAscending)
                                    } else {
                                        persistSortState(option, true)
                                    }
                                    showSortMenu = false
                                },
                            )
                        }
                    }
                }
            }

            // ── Header Row: Playlist Name + Count ──
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = playlist.name,
                        style =
                            MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(R.plurals.count_videos, videos.size, videos.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Sort indicator chip (when not default)
                if (selectedSort != VideoSortOption.DEFAULT) {
                    AssistChip(
                        onClick = {
                            persistSortState(VideoSortOption.DEFAULT, true)
                        },
                        label = {
                            Text(
                                selectedSort.label,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.ui_clear_sort),
                                modifier = Modifier.size(14.dp),
                            )
                        },
                        colors =
                            AssistChipDefaults.assistChipColors(
                                containerColor = primaryAccent.copy(alpha = 0.15f),
                                labelColor = primaryAccent,
                            ),
                        border = null,
                    )
                }
            }

            // ── Video List ──
            if (sortedAndFilteredVideos.isEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text =
                            if (searchQuery.isNotEmpty()) {
                                stringResource(R.string.search_no_results, searchQuery)
                            } else {
                                stringResource(R.string.ui_no_videos_yet_add_some_videos)
                            },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(sortedAndFilteredVideos) { _, video ->
                        VideoPlaylistItemCard(
                            video = video,
                            accentColor = primaryAccent,
                            playCount = playCountMap[video.id] ?: 0,
                            onClick = { onNavigateToPlayer(video, sortedAndFilteredVideos) },
                            onRemove = {
                                removeWithUndo(video.id)
                            },
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
    }
}

@Composable
fun VideoPlaylistItemCard(
    video: MediaFile,
    accentColor: Color,
    playCount: Int = 0,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Thumbnail with play overlay + duration badge
            Box(
                modifier =
                    Modifier
                        .width(120.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = video.thumbnailPath?.let { File(it) } ?: video.uri,
                    contentDescription = video.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )

                // Play icon overlay
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(32.dp)
                                .background(
                                    Color.Black.copy(alpha = 0.5f),
                                    CircleShape,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.ui_play),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Duration badge at bottom-right
                if (video.duration > 0) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(4.dp),
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp),
                    ) {
                        Text(
                            text = FormatUtils.formatDuration(video.duration),
                            color = Color.White,
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            modifier =
                                Modifier.padding(
                                    horizontal = 4.dp,
                                    vertical = 1.dp,
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Info column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                // Title in accent color
                Text(
                    text = video.title,
                    style =
                        MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Resolution badge + File size row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Resolution badge
                    if (video.resolution.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = accentColor,
                        ) {
                            Text(
                                text = video.resolution,
                                color = Color.White,
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                modifier =
                                    Modifier.padding(
                                        horizontal = 6.dp,
                                        vertical = 2.dp,
                                    ),
                            )
                        }
                    }

                    // File size
                    if (video.size > 0) {
                        Text(
                            text = FormatUtils.formatSize(video.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 3-dot menu
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.ui_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.ui_remove_from_playlist),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            showMenu = false
                            onRemove()
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Delete,
                                null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                    )
                }
            }
        }
    }
}
