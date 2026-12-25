
package com.local.offlinemediaplayer.ui.screens.playlist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.domain.LanguagePlaylist
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.components.DeletePlaylistDialog
import com.local.offlinemediaplayer.ui.components.RenamePlaylistDialog
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel
import com.local.offlinemediaplayer.viewmodel.PlaylistViewModel
import com.local.offlinemediaplayer.viewmodel.SmartPlaylistType
import com.local.offlinemediaplayer.viewmodel.SmartPlaylistViewModel

@Composable
fun PlaylistListScreen(
    viewModel: PlaybackViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    onPlaylistClick: (String) -> Unit,
    onCreateClick: () -> Unit,
    isVideo: Boolean = false, // Added flag to distinguish list source
    onRename: ((String, String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onSmartPlaylistClick: ((String) -> Unit)? = null,
    smartPlaylistViewModel: SmartPlaylistViewModel = hiltViewModel(),
) {
    // Observe specific list based on flag
    val playlists by if (isVideo) {
        playlistViewModel.videoPlaylists.collectAsStateWithLifecycle()
    } else {
        playlistViewModel.audioPlaylists.collectAsStateWithLifecycle()
    }

    // Smart (auto-generated) playlists are an audio-only concept. The video path below is
    // intentionally left untouched.
    val showSmart = !isVideo && onSmartPlaylistClick != null

    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isMiniPlayerVisible = currentTrack != null && !currentTrack!!.isVideo
    val bottomPadding = if (isMiniPlayerVisible) 100.dp else 16.dp

    // State for actions
    var playlistToRename by remember { mutableStateOf<Pair<String, String>?>(null) } // id, currentName
    var playlistToDelete by remember { mutableStateOf<String?>(null) } // id

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        // 1. Header with Add Button
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    if (isVideo) {
                        stringResource(
                            R.string.ui_video_playlists,
                        )
                    } else {
                        stringResource(R.string.ui_playlists_2)
                    },
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
            )

            // Add Button (Top Right)
            Card(
                onClick = onCreateClick,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.ui_new_playlist),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ui_create),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))

        // Smart (auto) playlists are collected here but rendered as the first item of the
        // LazyColumn below, so they scroll together with the user's playlists instead of
        // occupying fixed height and squeezing the list into a tiny viewport.
        val smartPlaylists by smartPlaylistViewModel.smartPlaylists.collectAsStateWithLifecycle()
        val languagePlaylists by smartPlaylistViewModel.languagePlaylists.collectAsStateWithLifecycle()

        // 2. Scrollable content: smart section + the user's playlists (or empty state) all
        //    live in one LazyColumn so the whole screen scrolls and every playlist is reachable.
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding), // Space for MiniPlayer
        ) {
            // 1b. Smart / Auto playlists (audio only) — derived from existing analytics, read-only.
            if (showSmart) {
                item(key = "smart-section") {
                    SmartPlaylistsSection(
                        smartPlaylists = smartPlaylists,
                        languagePlaylists = languagePlaylists,
                        onClick = { typeId -> onSmartPlaylistClick?.invoke(typeId) },
                    )
                }
            }

            if (playlists.isEmpty()) {
                item(key = "empty-state") {
                    Box(
                        modifier =
                            Modifier
                                .fillParentMaxWidth()
                                .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.FormatListNumbered,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(64.dp),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.ui_no_playlists_created),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            TextButton(
                                onClick = onCreateClick,
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text(
                                    stringResource(R.string.ui_create_your_first_playlist),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            } else {
                items(playlists, key = { it.id }) { playlist ->
                    PlaylistListItem(
                        name = playlist.name,
                        count = playlist.mediaIds.size,
                        isVideo = isVideo,
                        onClick = { onPlaylistClick(playlist.id) },
                        onRename =
                            if (onRename !=
                                null
                            ) {
                                { playlistToRename = playlist.id to playlist.name }
                            } else {
                                null
                            },
                        onDelete =
                            if (onDelete != null) {
                                { playlistToDelete = playlist.id }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }

    // Dialogs
    if (playlistToRename != null && onRename != null) {
        RenamePlaylistDialog(
            currentName = playlistToRename!!.second,
            onDismiss = { playlistToRename = null },
            onRename = { newName ->
                onRename(playlistToRename!!.first, newName)
                playlistToRename = null
            },
        )
    }

    if (playlistToDelete != null && onDelete != null) {
        DeletePlaylistDialog(
            playlistName = playlists.firstOrNull { it.id == playlistToDelete }?.name.orEmpty(),
            onConfirm = {
                onDelete(playlistToDelete!!)
                playlistToDelete = null
            },
            onDismiss = { playlistToDelete = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistListItem(
    name: String,
    count: Int,
    isVideo: Boolean = false,
    onClick: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    var showMenu by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val hasMenu = onRename != null || onDelete != null

    // Outer Box anchors the long-press context menu to this row, and provides the
    // inter-card spacing now that each item is a self-contained card (no divider).
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onClick,
                        onLongClickLabel = stringResource(R.string.a11y_long_press_options),
                        onLongClick =
                            if (hasMenu) {
                                { showMenu = true }
                            } else {
                                null
                            },
                    ),
            shape = RoundedCornerShape(20.dp),
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                ),
            elevation = CardDefaults.cardElevation(0.dp),
            border = BorderStroke(1.dp, primary.copy(alpha = 0.08f)),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Gradient art tile — the "futuristic" accent, tinted from the live theme color.
                Box(
                    modifier =
                        Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    colors =
                                        listOf(
                                            primary.copy(alpha = 0.90f),
                                            primary.copy(alpha = 0.45f),
                                        ),
                                ),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Movie else Icons.Default.LibraryMusic,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Info
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = primary.copy(alpha = 0.9f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text =
                                if (isVideo) {
                                    pluralStringResource(
                                        R.plurals.count_videos,
                                        count,
                                        count,
                                    )
                                } else {
                                    pluralStringResource(R.plurals.count_songs, count, count)
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Open affordance — a subtle circular chevron (decorative; tap anywhere opens).
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Dropdown Menu for Context Actions (unchanged behavior)
        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            modifier = Modifier.background(MaterialTheme.colorScheme.surface),
        ) {
            if (onRename != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ui_rename), color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        showMenu = false
                        onRename()
                    },
                    leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = MaterialTheme.colorScheme.onSurface) },
                )
            }
            if (onDelete != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ui_delete), color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        showMenu = false
                        onDelete()
                    },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                )
            }
        }
    }
}

/** Icon for each auto-generated playlist type (UI concern kept out of the ViewModel). */
private fun SmartPlaylistType.icon(): ImageVector =
    when (this) {
        SmartPlaylistType.MOST_PLAYED -> Icons.Default.TrendingUp
        SmartPlaylistType.RECENTLY_ADDED -> Icons.Default.FiberNew
        SmartPlaylistType.FORGOTTEN -> Icons.Default.History
        SmartPlaylistType.NEVER_PLAYED -> Icons.Default.MusicOff
        SmartPlaylistType.MOST_SKIPPED -> Icons.Default.SkipNext
    }

/**
 * "Made for you" grid of auto-generated playlists. Always shows all types (with their live
 * counts) for discoverability; tapping an empty one simply opens an empty detail view.
 *
 * Below it, "By language" lists one card per language detected in the library. Unlike the fixed
 * types these only appear when they have songs — the set is open-ended and an empty "Swahili" card
 * would be noise.
 */
@Composable
private fun SmartPlaylistsSection(
    smartPlaylists: Map<SmartPlaylistType, List<MediaFile>>,
    languagePlaylists: List<LanguagePlaylist>,
    onClick: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.playlists_section_made_for_you).uppercase(), top = 16)

        // Two-column grid laid out as rows (cheap; the set is fixed at 5 items).
        SmartCardGrid(SmartPlaylistType.entries) { type, modifier ->
            SmartPlaylistCard(
                title = type.title,
                icon = type.icon(),
                count = smartPlaylists[type]?.size ?: 0,
                onClick = { onClick(type.id) },
                modifier = modifier,
            )
        }

        if (languagePlaylists.isNotEmpty()) {
            SectionLabel(stringResource(R.string.playlists_section_by_language).uppercase(), top = 20)
            SmartCardGrid(languagePlaylists) { playlist, modifier ->
                SmartPlaylistCard(
                    title = playlist.title,
                    icon = Icons.Default.Translate,
                    count = playlist.songs.size,
                    onClick = { onClick(playlist.id) },
                    modifier = modifier,
                )
            }
        }

        SectionLabel(stringResource(R.string.playlists_section_yours).uppercase(), top = 20, bottom = 4)
    }
}

@Composable
private fun SectionLabel(
    text: String,
    top: Int,
    bottom: Int = 8,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = top.dp, bottom = bottom.dp),
    )
}

/** Two-column grid laid out as rows; the last odd card stays half-width. */
@Composable
private fun <T> SmartCardGrid(
    items: List<T>,
    card: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    items.chunked(2).forEach { row ->
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            row.forEach { item -> card(item, Modifier.weight(1f)) }
            if (row.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    title: String,
    icon: ImageVector,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        // Grows with the text: two lines at 200% font scale do not fit in a fixed 72dp (UX audit M7).
        modifier = modifier.heightIn(min = 72.dp),
        shape = RoundedCornerShape(12.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            ),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .padding(vertical = 8.dp)
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            RoundedCornerShape(10.dp),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = pluralStringResource(R.plurals.count_songs, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
