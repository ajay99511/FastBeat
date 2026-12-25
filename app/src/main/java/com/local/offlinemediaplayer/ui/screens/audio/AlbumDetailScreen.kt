package com.local.offlinemediaplayer.ui.screens.audio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.common.FormatUtils
import com.local.offlinemediaplayer.ui.common.fallbackArtwork
import com.local.offlinemediaplayer.ui.components.AddToPlaylistDialog
import com.local.offlinemediaplayer.ui.components.CreatePlaylistDialog
import com.local.offlinemediaplayer.ui.components.DeleteConfirmationDialog
import com.local.offlinemediaplayer.ui.components.MiniPlayer
import com.local.offlinemediaplayer.viewmodel.LibraryViewModel
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import com.local.offlinemediaplayer.viewmodel.PlaylistViewModel

@Composable
fun AlbumDetailScreen(
    albumId: Long,
    viewModel: PlaybackViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    onBack: () -> Unit,
    onNavigateToPlayer: () -> Unit,
) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val allAudio by viewModel.audioList.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isMiniPlayerVisible = currentTrack != null && !currentTrack!!.isVideo
    val bottomPadding = if (isMiniPlayerVisible) 100.dp else 16.dp

    val album = remember(albums, albumId) { albums.find { it.id == albumId } }
    val albumSongs = remember(allAudio, albumId) { allAudio.filter { it.albumId == albumId } }

    // Check if album is "Favorited" (i.e., all its songs are in the Favorites playlist).
    // Uses a Set for O(1) membership instead of repeated List.contains scans.
    val favIds =
        remember(playlists) {
            playlists.find { it.name == "Favorites" && !it.isVideo }?.mediaIds?.toSet() ?: emptySet()
        }
    val isFavorite =
        remember(albumSongs, favIds) {
            albumSongs.isNotEmpty() && albumSongs.all { favIds.contains(it.id) }
        }

    // LibraryViewModel selections
    val isSelectionMode by libraryViewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedIds by libraryViewModel.selectedMediaIds.collectAsStateWithLifecycle()

    // Back Handler for Selection Mode
    BackHandler(enabled = isSelectionMode) {
        libraryViewModel.toggleSelectionMode(false)
    }

    // Modal Dialog States
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var songsToAdd by remember { mutableStateOf<List<MediaFile>>(emptyList()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    // Intent Event Launcher for Deletion
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == android.app.Activity.RESULT_OK) {
                libraryViewModel.onDeleteSuccess()
            } else {
                libraryViewModel.onDeleteCancelled()
            }
        }

    LaunchedEffect(Unit) {
        libraryViewModel.userMessage.collect { msg ->
            android.widget.Toast
                .makeText(context, msg.resolve(context), android.widget.Toast.LENGTH_SHORT)
                .show()
        }
    }

    LaunchedEffect(Unit) {
        libraryViewModel.deleteIntentEvent.collect { intentSender ->
            val request = IntentSenderRequest.Builder(intentSender).build()
            launcher.launch(request)
        }
    }

    if (album == null) {
        onBack()
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // CONTENT (Removed full screen background image and gradient overlay to support Light Mode)

        // 3. Content
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSelectionMode) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { libraryViewModel.toggleSelectionMode(false) }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.ui_close_selection),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = pluralStringResource(R.plurals.count_selected, selectedIds.size, selectedIds.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Select All Toggle
                        val allSelected = albumSongs.isNotEmpty() && selectedIds.size == albumSongs.size
                        IconButton(onClick = {
                            if (allSelected) {
                                libraryViewModel.toggleSelectionMode(false) // Deselects all
                            } else {
                                libraryViewModel.selectAll(albumSongs.map { it.id })
                            }
                        }) {
                            Icon(
                                Icons.Default.SelectAll,
                                contentDescription = stringResource(R.string.ui_select_all),
                                tint =
                                    if (allSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                            )
                        }
                        // Add to Playlist
                        IconButton(onClick = {
                            val selectedSongs = albumSongs.filter { selectedIds.contains(it.id) }
                            if (selectedSongs.isNotEmpty()) {
                                songsToAdd = selectedSongs
                                showAddToPlaylistDialog = true
                            }
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.PlaylistAdd,
                                contentDescription = stringResource(R.string.ui_add_to_playlist),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // Delete
                        IconButton(onClick = { showDeleteConfirmDialog = true }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(R.string.ui_delete_selected),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    thickness = 0.5.dp,
                )
            } else {
                // Custom Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Back Button with theme-aware background
                    IconButton(
                        onClick = onBack,
                        modifier =
                            Modifier.background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                CircleShape,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowBackIosNew,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding), // Space for MiniPlayer
            ) {
                // Header Content
                item {
                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Spacer(modifier = Modifier.height(10.dp))

                        // Small Album Art Card
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            elevation = CardDefaults.cardElevation(8.dp),
                            modifier = Modifier.size(140.dp),
                        ) {
                            AsyncImage(
                                model = album.albumArtUri,
                                error = painterResource(fallbackArtwork),
                                fallback = painterResource(fallbackArtwork),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // "ALBUM" Label
                        Text(
                            text = stringResource(R.string.ui_album_2),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary, // Theme primary
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Album Title
                        Text(
                            text = album.name,
                            style =
                                MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                            color = MaterialTheme.colorScheme.onBackground,
                            lineHeight = 40.sp,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Metadata Row (Artist Image + Info)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Artist Avatar (Placeholder or re-use album art)
                            AsyncImage(
                                model = album.albumArtUri,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${album.artist} • ${pluralStringResource(
                                    R.plurals.count_songs,
                                    album.songCount,
                                    album.songCount,
                                )}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        // Buttons Row (Play, Heart, More)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            // Big Primary Play Button
                            Button(
                                onClick = {
                                    if (albumSongs.isNotEmpty()) {
                                        viewModel.playAlbum(album, false)
                                    }
                                },
                                shape = CircleShape,
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor =
                                            MaterialTheme.colorScheme.primary,
                                    ),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = stringResource(R.string.ui_play),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(32.dp),
                                )
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            // Heart Icon (Favorites)
                            IconButton(onClick = { playlistViewModel.toggleAlbumInFavorites(albumSongs) }) {
                                Icon(
                                    imageVector =
                                        if (isFavorite) {
                                            Icons.Default.Favorite
                                        } else {
                                            Icons.Outlined.FavoriteBorder
                                        },
                                    contentDescription = stringResource(R.string.ui_favorite),
                                    tint =
                                        if (isFavorite) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            // More Options
                            Box {
                                IconButton(onClick = { showMoreMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = stringResource(R.string.ui_more),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.ui_shuffle_all),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.playAlbum(album, true)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Shuffle,
                                                null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.ui_play_next),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.playNext(albumSongs)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.PlayArrow,
                                                null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(R.string.ui_add_to_queue),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            showMoreMenu = false
                                            viewModel.addToQueue(albumSongs)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.QueueMusic,
                                                null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    // List Headers
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.width(32.dp),
                        )
                        Text(
                            text = stringResource(R.string.ui_title_2),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = stringResource(R.string.ui_duration),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        thickness = DividerDefaults.Thickness,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f),
                    )
                }

                // Song List
                itemsIndexed(albumSongs, key = { _, song -> song.id }) { index, song ->
                    val isSelected = selectedIds.contains(song.id)
                    AlbumSongRow(
                        index = index + 1,
                        song = song,
                        isPlaying = song.id == currentTrack?.id,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        onClick = {
                            if (isSelectionMode) {
                                libraryViewModel.toggleSelection(song.id)
                            } else {
                                viewModel.playFromAlbum(albumId, albumSongs, index)
                            }
                        },
                        onLongClick = {
                            libraryViewModel.toggleSelectionMode(true)
                            libraryViewModel.toggleSelection(song.id)
                        },
                        onPlayNext = { viewModel.playNext(song) },
                        onAddToQueue = { viewModel.addToQueue(song) },
                        onAddToPlaylist = {
                            songsToAdd = listOf(song)
                            showAddToPlaylistDialog = true
                        },
                    )
                }
            }
        }
        MiniPlayer(
            viewModel = viewModel,
            onTap = onNavigateToPlayer,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name -> playlistViewModel.createPlaylist(name, isVideo = false) },
        )
    }

    if (showDeleteConfirmDialog) {
        DeleteConfirmationDialog(
            count = selectedIds.size,
            onConfirm = { libraryViewModel.deleteSelectedMedia() },
            onDismiss = { showDeleteConfirmDialog = false },
        )
    }

    if (showAddToPlaylistDialog && songsToAdd.isNotEmpty()) {
        AddToPlaylistDialog(
            songs = songsToAdd,
            playlistViewModel = playlistViewModel,
            onDismiss = { showAddToPlaylistDialog = false },
            onCreateNew = { showCreateDialog = true }, // Stack dialogs
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumSongRow(
    index: Int,
    song: MediaFile,
    isPlaying: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(
                            alpha = 0.1f,
                        )
                    } else {
                        androidx.compose.ui.graphics.Color.Transparent
                    },
                ).combinedClickable(
                    onClick = onClick,
                    onLongClickLabel = stringResource(R.string.a11y_long_press_select),
                    onLongClick = onLongClick,
                ).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = stringResource(R.string.ui_select),
                tint =
                    if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
        } else {
            // Index
            Text(
                text = "$index",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.width(32.dp),
            )
        }

        // Title & Artist
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist ?: stringResource(R.string.ui_unknown),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Duration (Hide if menu is shown? No, just keep it)
        Text(
            text = FormatUtils.formatDuration(song.duration),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )

        Spacer(modifier = Modifier.width(8.dp))

        // More Menu
        Box {
            IconButton(onClick = { showMenu = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.ui_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ui_play_next), color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        showMenu = false
                        onPlayNext()
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.PlayArrow,
                            null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.ui_add_to_queue), color = MaterialTheme.colorScheme.onSurface)
                    },
                    onClick = {
                        showMenu = false
                        onAddToQueue()
                    },
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.ui_add_to_playlist), color = MaterialTheme.colorScheme.onSurface)
                    },
                    onClick = {
                        showMenu = false
                        onAddToPlaylist()
                    },
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistAdd,
                            null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
            }
        }
    }
}
