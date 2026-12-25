package com.local.offlinemediaplayer.ui.screens.image

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.ImageFolder
import com.local.offlinemediaplayer.ui.adaptive.LocalWindowSizeClass
import com.local.offlinemediaplayer.ui.adaptive.adaptiveGridColumns
import com.local.offlinemediaplayer.ui.components.CollapsibleSearchBox
import com.local.offlinemediaplayer.ui.components.EmptyState
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme
import com.local.offlinemediaplayer.viewmodel.LibraryViewModel
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import kotlinx.coroutines.launch

private const val PAGE_PHOTOS = 0
private const val PAGE_FOLDERS = 1
private const val PAGE_FAVORITES = 2
private const val IMAGE_TAB_COUNT = 3

/**
 * Root of the Images tab: Photos, Folders (matching the Video library's folder architecture),
 * and Favorites.
 */
@Composable
fun ImageLibraryScreen(
    viewModel: PlaybackViewModel,
    onFolderClick: (String) -> Unit,
    isSearchVisible: Boolean,
    libraryViewModel: LibraryViewModel = hiltViewModel(),
) {
    val pagerState = rememberPagerState(pageCount = { IMAGE_TAB_COUNT })
    val coroutineScope = rememberCoroutineScope()
    val primaryAccent = LocalAppTheme.current.primaryColor

    val isSelectionMode by libraryViewModel.isSelectionMode.collectAsStateWithLifecycle()
    val isGridView by libraryViewModel.imageFolderGridView.collectAsStateWithLifecycle()
    val folders by libraryViewModel.imageFolders.collectAsStateWithLifecycle()
    val favoriteImages by libraryViewModel.favoriteImages.collectAsStateWithLifecycle()
    val folderSearchQuery by libraryViewModel.imageFolderSearchQuery.collectAsStateWithLifecycle()
    val isRefreshing by libraryViewModel.isLibraryLoading.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()

    val isMiniPlayerVisible = currentTrack != null && !currentTrack!!.isVideo
    val bottomPadding = if (isMiniPlayerVisible) 100.dp else 16.dp

    // Clear selection mode when swiping between tabs so selection never leaks across views.
    LaunchedEffect(pagerState.currentPage) {
        if (isSelectionMode) {
            libraryViewModel.toggleSelectionMode(false)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ImageLibraryTabRow(
            selectedPage = pagerState.currentPage,
            isGridView = isGridView,
            primaryAccent = primaryAccent,
            onTabSelected = { index -> coroutineScope.launch { pagerState.animateScrollToPage(index) } },
            onToggleFolderView = { libraryViewModel.toggleImageFolderGridView() },
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            when (page) {
                PAGE_PHOTOS ->
                    ImageListScreen(
                        viewModel = viewModel,
                        isSearchVisible = isSearchVisible,
                        libraryViewModel = libraryViewModel,
                    )
                PAGE_FOLDERS ->
                    ImageFoldersTab(
                        state =
                            ImageFoldersTabState(
                                folders = folders,
                                searchQuery = folderSearchQuery,
                                isSearchVisible = isSearchVisible,
                                isRefreshing = isRefreshing,
                                isGridView = isGridView,
                                bottomPadding = bottomPadding,
                                primaryAccent = primaryAccent,
                            ),
                        onSearchQueryChange = libraryViewModel::updateImageFolderSearchQuery,
                        onRefresh = { libraryViewModel.scanMedia() },
                        onFolderClick = onFolderClick,
                    )
                PAGE_FAVORITES ->
                    ImageListScreen(
                        viewModel = viewModel,
                        isSearchVisible = isSearchVisible,
                        libraryViewModel = libraryViewModel,
                        imageListOverride = favoriteImages,
                        emptyMessage =
                            stringResource(R.string.ui_no_favorite_images_yet_tap_the),
                    )
            }
        }
    }
}

@Composable
private fun ImageLibraryTabRow(
    selectedPage: Int,
    isGridView: Boolean,
    primaryAccent: Color,
    onTabSelected: (Int) -> Unit,
    onToggleFolderView: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            ScrollableTabRow(
                selectedTabIndex = selectedPage,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                edgePadding = 0.dp,
                indicator = { tabPositions ->
                    Box(
                        Modifier
                            .tabIndicatorOffset(tabPositions[selectedPage])
                            .height(3.dp)
                            .background(primaryAccent),
                    )
                },
                divider = {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                val tabs =
                    listOf(R.string.image_tab_photos, R.string.image_tab_folders, R.string.image_tab_favorites)
                        .map { stringResource(it).uppercase() }
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedPage == index,
                        onClick = { onTabSelected(index) },
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (selectedPage == index) FontWeight.Bold else FontWeight.Normal,
                                letterSpacing = 1.sp,
                                color =
                                    if (selectedPage == index) {
                                        primaryAccent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        },
                    )
                }
            }
        }

        if (selectedPage == PAGE_FOLDERS) {
            IconButton(
                onClick = onToggleFolderView,
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Icon(
                    imageVector =
                        if (isGridView) {
                            Icons.AutoMirrored.Filled.ViewList
                        } else {
                            Icons.Default.GridView
                        },
                    contentDescription = stringResource(R.string.ui_change_view),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

private data class ImageFoldersTabState(
    val folders: List<ImageFolder>,
    val searchQuery: String,
    val isSearchVisible: Boolean,
    val isRefreshing: Boolean,
    val isGridView: Boolean,
    val bottomPadding: Dp,
    val primaryAccent: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageFoldersTab(
    state: ImageFoldersTabState,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onFolderClick: (String) -> Unit,
) {
    val filteredFolders =
        remember(state.folders, state.searchQuery) {
            if (state.searchQuery.isEmpty()) {
                state.folders
            } else {
                state.folders.filter { it.name.contains(state.searchQuery, ignoreCase = true) }
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        CollapsibleSearchBox(
            isVisible = state.isSearchVisible,
            query = state.searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholderText = stringResource(R.string.ui_search_folders),
        )

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            if (filteredFolders.isEmpty()) {
                EmptyState(
                    message = stringResource(R.string.ui_no_photo_folders_found),
                    isLoading = state.isRefreshing,
                    searchQuery = state.searchQuery,
                )
            } else if (state.isGridView) {
                val widthClass = LocalWindowSizeClass.current
                LazyVerticalGrid(
                    columns = GridCells.Fixed(adaptiveGridColumns(widthClass)),
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = state.bottomPadding,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filteredFolders, key = { it.id }) { folder ->
                        ImageFolderGridItem(folder, onFolderClick, state.primaryAccent)
                    }
                }
            } else {
                LazyColumn(
                    contentPadding =
                        PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = state.bottomPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filteredFolders, key = { it.id }) { folder ->
                        ImageFolderListItem(folder, onFolderClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageFolderGridItem(
    folder: ImageFolder,
    onClick: (String) -> Unit,
    accentColor: Color,
) {
    val countLabel = pluralStringResource(R.plurals.count_photos, folder.imageCount, folder.imageCount)
    Column(modifier = Modifier.fillMaxWidth().clickable { onClick(folder.id) }) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.4f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface),
        ) {
            AsyncImage(
                model = folder.thumbnailUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                            ),
                        ),
            )

            Surface(
                color = Color.Black.copy(alpha = 0.7f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            ) {
                Text(
                    text = pluralStringResource(R.plurals.count_items, folder.imageCount, folder.imageCount),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = countLabel,
            style = MaterialTheme.typography.bodySmall,
            color = accentColor.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun ImageFolderListItem(
    folder: ImageFolder,
    onClick: (String) -> Unit,
) {
    val countLabel = pluralStringResource(R.plurals.count_photos, folder.imageCount, folder.imageCount)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onClick(folder.id) }
                .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = folder.thumbnailUri,
            contentDescription = null,
            modifier = Modifier.size(80.dp).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = countLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
