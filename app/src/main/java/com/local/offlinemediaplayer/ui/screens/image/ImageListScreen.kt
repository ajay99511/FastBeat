package com.local.offlinemediaplayer.ui.screens.image

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.playback.supportsTrash
import com.local.offlinemediaplayer.ui.adaptive.LocalWindowSizeClass
import com.local.offlinemediaplayer.ui.adaptive.adaptiveImageCellSize
import com.local.offlinemediaplayer.ui.components.CollapsibleSearchBox
import com.local.offlinemediaplayer.ui.components.DeleteConfirmationDialog
import com.local.offlinemediaplayer.ui.components.EmptyState
import com.local.offlinemediaplayer.ui.components.SortDropdownMenu
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme
import com.local.offlinemediaplayer.viewmodel.ImageSortField
import com.local.offlinemediaplayer.viewmodel.LibraryViewModel
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import com.local.offlinemediaplayer.viewmodel.SortState

private val FAVORITE_HEART_TINT = Color(0xFFFF4D6D)

/**
 * The Images grid, bound to its ViewModels. Can display all photos, a specific device folder
 * ([imageListOverride] + [title] + [onBack]), or the Favorites list.
 *
 * This half owns only what needs a ViewModel: the scoped-storage consent round-trip and the
 * user-message toasts. Everything that draws is [ImageListContent], which takes data and callbacks
 * and can therefore be driven from a test.
 */
@Composable
fun ImageListScreen(
    viewModel: PlaybackViewModel,
    isSearchVisible: Boolean,
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    imageListOverride: List<MediaFile>? = null,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    emptyMessage: String? = null,
) {
    val allImages by libraryViewModel.sortedImageList.collectAsStateWithLifecycle()
    val images = imageListOverride ?: allImages
    val favoriteIds by libraryViewModel.favoriteImageIds.collectAsStateWithLifecycle()
    val sortState by libraryViewModel.imageSortState.collectAsStateWithLifecycle()
    val isRefreshing by libraryViewModel.isLibraryLoading.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isSelectionMode by libraryViewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedIds by libraryViewModel.selectedMediaIds.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val isMiniPlayerVisible = currentTrack != null && !currentTrack!!.isVideo
    val bottomPadding = if (isMiniPlayerVisible) 100.dp else 16.dp

    // Deletion Flow (for Android 11+ scoped storage)
    val intentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                viewModel.onImageDeleteSuccess()
            } else {
                viewModel.onDeleteCancelled()
            }
        }

    LaunchedEffect(Unit) {
        viewModel.deleteIntentEvent.collect { intentSender ->
            intentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
        }
    }

    val selectionIntentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                libraryViewModel.onDeleteSuccess()
            } else {
                libraryViewModel.onDeleteCancelled()
            }
        }

    LaunchedEffect(Unit) {
        libraryViewModel.deleteIntentEvent.collect { intentSender ->
            selectionIntentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg.resolve(context), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        libraryViewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg.resolve(context), Toast.LENGTH_SHORT).show()
        }
    }

    ImageListContent(
        state =
            ImageGridState(
                images = images,
                favoriteIds = favoriteIds,
                isRefreshing = isRefreshing,
                isSearchVisible = isSearchVisible,
                bottomPadding = bottomPadding,
                sort = sortState,
                selection = ImageSelection(isActive = isSelectionMode, selectedIds = selectedIds),
                emptyMessage = emptyMessage,
                folderTitle = title,
            ),
        actions =
            ImageGridActions(
                refresh = { libraryViewModel.scanMedia() },
                delete = { image -> viewModel.deleteImage(image) },
                share = { image ->
                    context.startActivity(Intent.createChooser(shareIntentFor(image), null))
                },
                toggleFavorite = { image -> libraryViewModel.toggleFavoriteImage(image.id) },
                sortBy = libraryViewModel::updateImageSort,
                selection =
                    ImageSelectionActions(
                        start = { id ->
                            libraryViewModel.toggleSelectionMode(true)
                            libraryViewModel.toggleSelection(id)
                        },
                        toggle = libraryViewModel::toggleSelection,
                        selectAll = { libraryViewModel.selectAll(images.map { it.id }) },
                        clear = { libraryViewModel.toggleSelectionMode(false) },
                        deleteSelected = { libraryViewModel.deleteSelectedMedia(moveToTrash = supportsTrash()) },
                        favoriteSelected = { favorite ->
                            libraryViewModel.setSelectedImagesFavorite(favorite)
                        },
                        shareSelected = {
                            val selected = images.filter { it.id in selectedIds }
                            if (selected.isNotEmpty()) {
                                context.startActivity(Intent.createChooser(shareImagesIntentFor(selected), null))
                            }
                        },
                    ),
            ),
        onBack = onBack,
    )
}

/**
 * Everything the Images grid draws: the optional folder header, the grid, the search box, the
 * empty states and the full-screen viewer.
 *
 * Stateless with respect to the app — it takes a list and reports intent through callbacks.
 */
@Composable
internal fun ImageListContent(
    state: ImageGridState,
    actions: ImageGridActions = ImageGridActions(),
    onBack: (() -> Unit)? = null,
) {
    val images = state.images
    val selection = state.selection
    var selectedImageIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var localSearchVisible by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = selectedImageIndex != null) {
        selectedImageIndex = null
    }

    BackHandler(enabled = selectedImageIndex == null && selection.isActive) {
        actions.selection.clear()
    }

    val filteredImages =
        remember(images, searchQuery) {
            if (searchQuery.isEmpty()) {
                images
            } else {
                images.filter { it.title.contains(searchQuery, ignoreCase = true) }
            }
        }

    LaunchedEffect(filteredImages.isEmpty()) {
        if (filteredImages.isEmpty()) selectedImageIndex = null
    }

    if (selectedImageIndex != null && filteredImages.isNotEmpty()) {
        ImageViewer(
            images = filteredImages,
            initialIndex = selectedImageIndex!!,
            onBack = { selectedImageIndex = null },
            onDelete = actions.delete,
            onShare = actions.share,
            favoriteIds = state.favoriteIds,
            onToggleFavorite = actions.toggleFavorite,
        )
    } else {
        ImageGridScreenBody(
            state = state,
            filteredImages = filteredImages,
            searchQuery = searchQuery,
            localSearchVisible = localSearchVisible,
            onSearchQueryChange = { searchQuery = it },
            onToggleLocalSearch = {
                localSearchVisible = !localSearchVisible
                if (!localSearchVisible) searchQuery = ""
            },
            onOpenViewer = { selectedImageIndex = it },
            actions = actions,
            onBack = onBack,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageGridScreenBody(
    state: ImageGridState,
    filteredImages: List<MediaFile>,
    searchQuery: String,
    localSearchVisible: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onToggleLocalSearch: () -> Unit,
    onOpenViewer: (Int) -> Unit,
    actions: ImageGridActions,
    onBack: (() -> Unit)?,
) {
    val selection = state.selection
    var showDeleteSelectedDialog by rememberSaveable { mutableStateOf(false) }

    if (showDeleteSelectedDialog) {
        DeleteConfirmationDialog(
            count = selection.count,
            onConfirm = actions.selection.deleteSelected,
            onDismiss = { showDeleteSelectedDialog = false },
            movesToTrash = supportsTrash(),
        )
    }

    val isFolderView = state.folderTitle != null && onBack != null
    val allSelectedAreFavorites =
        selection.count > 0 && selection.selectedIds.all { it in state.favoriteIds }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (isFolderView && !selection.isActive) {
            ImageFolderTopBar(
                title = state.folderTitle,
                isSearchVisible = localSearchVisible,
                onToggleSearch = onToggleLocalSearch,
                onBack = onBack,
            )
        }

        if (selection.isActive) {
            SelectionBar(
                count = selection.count,
                allSelectedAreFavorites = allSelectedAreFavorites,
                isFolderView = isFolderView,
                onSelectAll = actions.selection.selectAll,
                onToggleFavoriteSelected = {
                    actions.selection.favoriteSelected(!allSelectedAreFavorites)
                },
                onShareSelected = actions.selection.shareSelected,
                onDelete = { showDeleteSelectedDialog = true },
                onClose = actions.selection.clear,
            )
        } else {
            CollapsibleSearchBox(
                isVisible = if (isFolderView) localSearchVisible else state.isSearchVisible,
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholderText = stringResource(R.string.ui_search_images),
            )
        }

        if (!selection.isActive && filteredImages.isNotEmpty()) {
            ImageListHeader(
                count = filteredImages.size,
                sortState = state.sort,
                onSortChange = actions.sortBy,
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (filteredImages.isEmpty()) {
                EmptyImages(
                    searchQuery = searchQuery,
                    isLoading = state.isRefreshing,
                    emptyMessage = state.emptyMessage,
                )
            } else {
                ImageGrid(
                    images = filteredImages,
                    favoriteIds = state.favoriteIds,
                    bottomPadding = state.bottomPadding,
                    selection = selection,
                    onImageClick = { index ->
                        when (tapIntent(selection)) {
                            TapIntent.OPEN_VIEWER -> onOpenViewer(index)
                            TapIntent.TOGGLE_SELECTION -> actions.selection.toggle(filteredImages[index].id)
                        }
                    },
                    onImageLongClick = { index -> actions.selection.start(filteredImages[index].id) },
                )
            }
        }
    }
}

@Composable
private fun ImageFolderTopBar(
    title: String,
    isSearchVisible: Boolean,
    onToggleSearch: () -> Unit,
    onBack: () -> Unit,
) {
    val primaryAccent = LocalAppTheme.current.primaryColor
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier =
                    Modifier
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .size(40.dp),
            ) {
                Icon(
                    Icons.Default.ArrowBackIosNew,
                    contentDescription = stringResource(R.string.action_back),
                    tint = primaryAccent,
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = stringResource(R.string.ui_folders),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = primaryAccent,
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onToggleSearch,
                modifier =
                    Modifier
                        .background(
                            if (isSearchVisible) MaterialTheme.colorScheme.surface else Color.Transparent,
                            CircleShape,
                        ).size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.ui_search),
                    tint =
                        if (isSearchVisible) {
                            primaryAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.surface,
            thickness = 1.dp,
        )
    }
}

@Composable
private fun EmptyImages(
    searchQuery: String,
    isLoading: Boolean,
    emptyMessage: String? = null,
) {
    if (isLoading || searchQuery.isNotEmpty()) {
        EmptyState(message = "", isLoading = isLoading, searchQuery = searchQuery)
        return
    }
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text =
                    when {
                        emptyMessage != null -> emptyMessage
                        else -> stringResource(R.string.ui_no_images_found_on_device)
                    },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ImageGrid(
    images: List<MediaFile>,
    favoriteIds: Set<Long>,
    bottomPadding: Dp,
    selection: ImageSelection,
    onImageClick: (Int) -> Unit,
    onImageLongClick: (Int) -> Unit,
) {
    val widthClass = LocalWindowSizeClass.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = adaptiveImageCellSize(widthClass)),
        contentPadding = PaddingValues(bottom = bottomPadding),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(images, key = { _, image -> image.id }) { index, image ->
            ImageItem(
                image = image,
                position = index + 1,
                total = images.size,
                isFavorite = image.id in favoriteIds,
                isSelectionMode = selection.isActive,
                isSelected = selection.contains(image.id),
                onClick = { onImageClick(index) },
                onLongClick = { onImageLongClick(index) },
            )
        }
    }
}

@Composable
private fun ImageListHeader(
    count: Int,
    sortState: SortState<ImageSortField>,
    onSortChange: (SortState<ImageSortField>) -> Unit,
) {
    var showSortMenu by remember { mutableStateOf(false) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = pluralStringResource(R.plurals.count_photos, count, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )

        Spacer(modifier = Modifier.width(8.dp))

        Box {
            Row(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClickLabel = stringResource(R.string.image_change_sort_order)) {
                            showSortMenu =
                                true
                        }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (sortState.ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription =
                        if (sortState.ascending) {
                            stringResource(
                                R.string.ui_sorted_ascending,
                            )
                        } else {
                            stringResource(R.string.ui_sorted_descending)
                        },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.fmt_sort_by, sortState.field.label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SortDropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { showSortMenu = false },
                fields = ImageSortField.entries,
                sortState = sortState,
                onSortChange = onSortChange,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ImageItem(
    image: MediaFile,
    position: Int,
    total: Int,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isFavorite: Boolean = false,
) {
    val description = imageDescription(image.title, position, total)
    val stateLabel = if (isSelected) SELECTED_LABEL else NOT_SELECTED_LABEL
    Box(
        modifier =
            Modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .combinedClickable(
                    onClickLabel = if (isSelectionMode) TOGGLE_SELECTION_LABEL else VIEW_IMAGE_LABEL,
                    onLongClickLabel = SELECT_IMAGE_LABEL,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ).semantics {
                    contentDescription = description
                    if (isSelectionMode) stateDescription = stateLabel
                },
    ) {
        AsyncImage(
            model = image.uri,
            contentDescription = null,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(if (isSelected) 8.dp else 0.dp),
            contentScale = ContentScale.Crop,
        )

        if (isFavorite) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .padding(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = FAVORITE_HEART_TINT,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(20.dp),
            )
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    allSelectedAreFavorites: Boolean,
    isFolderView: Boolean,
    onSelectAll: () -> Unit,
    onToggleFavoriteSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val modifier =
        if (isFolderView) {
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
        }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_cancel_selection))
        }
        Text(
            text = pluralStringResource(R.plurals.count_selected, count, count),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSelectAll) {
            Text(stringResource(R.string.ui_select_all_2))
        }
        IconButton(onClick = onToggleFavoriteSelected, enabled = count > 0) {
            Icon(
                imageVector = if (allSelectedAreFavorites) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription =
                    if (allSelectedAreFavorites) {
                        stringResource(R.string.ui_remove_selected_from_favorites)
                    } else {
                        stringResource(R.string.ui_favorite_selected)
                    },
                tint =
                    when {
                        count == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                        allSelectedAreFavorites -> FAVORITE_HEART_TINT
                        else -> MaterialTheme.colorScheme.onSurface
                    },
            )
        }
        IconButton(onClick = onShareSelected, enabled = count > 0) {
            Icon(
                Icons.Outlined.Share,
                contentDescription = stringResource(R.string.ui_share_selected),
                tint =
                    if (count > 0) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        IconButton(onClick = onDelete, enabled = count > 0) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.ui_delete_selected_2),
                tint =
                    if (count > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}
