package com.local.offlinemediaplayer.ui.screens.audio

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.offlinemediaplayer.FeatureFlags
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.components.AddToPlaylistDialog
import com.local.offlinemediaplayer.ui.components.CreatePlaylistDialog
import com.local.offlinemediaplayer.ui.components.MiniPlayer
import com.local.offlinemediaplayer.ui.screens.playlist.PlaylistListScreen
import com.local.offlinemediaplayer.ui.screens.shrinkit.ShrinkItScreen
import com.local.offlinemediaplayer.viewmodel.LibraryViewModel
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import com.local.offlinemediaplayer.viewmodel.PlaylistViewModel
import kotlinx.coroutines.launch

private enum class AudioLibraryTab(
    @StringRes val titleRes: Int,
) {
    TRACKS(R.string.audio_tab_tracks),
    ALBUMS(R.string.audio_tab_albums),
    PLAYLISTS(R.string.audio_tab_playlists),
    ARTISTS(R.string.audio_tab_artists),
    DECADES(R.string.audio_tab_decades),
    SHRINK_IT(R.string.audio_tab_shrink_it),
}

private fun visibleAudioTabs(enableArtists: Boolean = FeatureFlags.ENABLE_ARTISTS_TAB): List<AudioLibraryTab> =
    AudioLibraryTab.entries.filter { tab -> tab != AudioLibraryTab.ARTISTS || enableArtists }

/** String resources of the visible tabs, in order. Resource ids, so the check is locale-independent. */
internal fun visibleAudioLibraryTabTitles(enableArtists: Boolean = FeatureFlags.ENABLE_ARTISTS_TAB): List<Int> =
    visibleAudioTabs(enableArtists).map { it.titleRes }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AudioLibraryScreen(
    viewModel: PlaybackViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    onNavigateToPlayer: () -> Unit,
    onNavigateToPlaylist: (String) -> Unit,
    onNavigateToAlbum: (Long) -> Unit,
    onNavigateToArtist: (String) -> Unit,
    onNavigateToSmartPlaylist: (String) -> Unit,
    onNavigateToDecade: (Int) -> Unit,
    onNavigateToShrinkIt: (Long) -> Unit,
    isSearchVisible: Boolean,
) {
    val tabs = remember { visibleAudioTabs() }
    val pagerState =
        androidx.compose.foundation.pager
            .rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    // Lifted state observation
    val isSelectionMode by libraryViewModel.isSelectionMode.collectAsStateWithLifecycle()
    val isAlbumSelectionMode by libraryViewModel.isAlbumSelectionMode.collectAsStateWithLifecycle()

    // Reset selection mode when swiping away from the relevant tab
    LaunchedEffect(pagerState.currentPage, tabs) {
        val currentTab = tabs.getOrNull(pagerState.currentPage)
        if (currentTab != AudioLibraryTab.TRACKS && isSelectionMode) {
            libraryViewModel.toggleSelectionMode(false)
        }
        if (currentTab != AudioLibraryTab.ALBUMS && isAlbumSelectionMode) {
            libraryViewModel.toggleAlbumSelectionMode(false)
        }
    }

    // Modal Dialog States
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var songsToAdd by remember { mutableStateOf<List<MediaFile>>(emptyList()) }

    // Create Playlist Dialog State
    var showCreateDialog by remember { mutableStateOf(false) }

    // App Theme Colors
    val primaryAccent = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val selectedTabIndex = pagerState.currentPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column {
            // Styled Tab Row
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color.Transparent, // Transparent to show background
                contentColor = MaterialTheme.colorScheme.onBackground,
                edgePadding = 0.dp,
                indicator = { tabPositions ->
                    val safeIndex = selectedTabIndex.coerceIn(0, (tabPositions.size - 1).coerceAtLeast(0))
                    Box(
                        Modifier
                            .tabIndicatorOffset(tabPositions[safeIndex])
                            .height(3.dp)
                            .padding(horizontal = 24.dp)
                            .background(primaryAccent, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                    )
                },
                divider = {
                    HorizontalDivider(
                        Modifier,
                        DividerDefaults.Thickness,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        },
                        text = {
                            Text(
                                text = stringResource(tab.titleRes).uppercase(),
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                                letterSpacing = 1.sp,
                                color = if (selectedTabIndex == index) primaryAccent else inactiveColor,
                            )
                        },
                    )
                }
            }

            // Content Area
            androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                when (tabs[page]) {
                    AudioLibraryTab.TRACKS -> {
                        AudioListScreen(
                            viewModel = viewModel,
                            libraryViewModel = libraryViewModel,
                            onAudioClick = { file ->
                                viewModel.playMedia(file)
                            },
                            onAddToPlaylist = { file ->
                                songsToAdd = listOf(file)
                                showAddToPlaylistDialog = true
                            },
                            onAddMultipleToPlaylist = { files ->
                                songsToAdd = files
                                showAddToPlaylistDialog = true
                            },
                            isSearchVisible = isSearchVisible,
                        )
                    }
                    AudioLibraryTab.ALBUMS -> {
                        AlbumListScreen(
                            viewModel = viewModel,
                            libraryViewModel = libraryViewModel,
                            onAlbumClick = onNavigateToAlbum,
                            onAddMultipleToPlaylist = { files ->
                                songsToAdd = files
                                showAddToPlaylistDialog = true
                            },
                            isSearchVisible = isSearchVisible,
                        )
                    }
                    AudioLibraryTab.PLAYLISTS -> {
                        PlaylistListScreen(
                            viewModel = viewModel,
                            playlistViewModel = playlistViewModel,
                            onPlaylistClick = onNavigateToPlaylist,
                            onCreateClick = { showCreateDialog = true },
                            isVideo = false, // Explicitly Audio
                            onRename = { id, newName -> playlistViewModel.renamePlaylist(id, newName) },
                            onDelete = { id -> playlistViewModel.deletePlaylist(id) },
                            onSmartPlaylistClick = onNavigateToSmartPlaylist,
                        )
                    }
                    AudioLibraryTab.ARTISTS -> {
                        ArtistListScreen(
                            viewModel = viewModel,
                            libraryViewModel = libraryViewModel,
                            onArtistClick = onNavigateToArtist,
                            isSearchVisible = isSearchVisible,
                        )
                    }
                    AudioLibraryTab.DECADES -> {
                        DecadeListScreen(
                            viewModel = viewModel,
                            libraryViewModel = libraryViewModel,
                            onDecadeClick = onNavigateToDecade,
                        )
                    }
                    AudioLibraryTab.SHRINK_IT -> {
                        val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
                        val miniPlayerVisible = currentTrack?.isVideo == false
                        ShrinkItScreen(
                            onOpenEditor = onNavigateToShrinkIt,
                            bottomPadding = if (miniPlayerVisible) 100.dp else 16.dp,
                        )
                    }
                }
            }
        }

        // Mini Player
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            MiniPlayer(
                viewModel = viewModel,
                onTap = onNavigateToPlayer,
            )
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name -> playlistViewModel.createPlaylist(name, isVideo = false) },
        )
    }

    if (showAddToPlaylistDialog && songsToAdd.isNotEmpty()) {
        AddToPlaylistDialog(
            songs = songsToAdd,
            onDismiss = { showAddToPlaylistDialog = false },
            onCreateNew = { showCreateDialog = true }, // Stack dialogs
        )
    }
}
