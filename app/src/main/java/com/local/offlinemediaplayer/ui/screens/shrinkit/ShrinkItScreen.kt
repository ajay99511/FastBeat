package com.local.offlinemediaplayer.ui.screens.shrinkit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.local.offlinemediaplayer.shrinkit.AudioClip
import com.local.offlinemediaplayer.shrinkit.ClipFilter
import com.local.offlinemediaplayer.shrinkit.SoundSlot
import com.local.offlinemediaplayer.ui.common.fallbackArtwork
import com.local.offlinemediaplayer.viewmodel.ShrinkItViewModel

/**
 * The Shrink-it tab: every audio file on the phone, split into ringtones (under a minute) and songs.
 * Tap one to cut a clip from it; use the menu to set it as a system sound.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShrinkItScreen(
    onOpenEditor: (Long) -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp,
    viewModel: ShrinkItViewModel = hiltViewModel(),
) {
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<AudioClip?>(null) }

    // Re-read on every return to the tab: the editor may just have saved a clip.
    LaunchedEffect(Unit) { viewModel.refresh() }

    ShrinkItEventEffect(
        events = viewModel.events,
        onWriteSettingsReturned = viewModel::onWriteSettingsReturned,
        onDeleteConsent = viewModel::onDeleteConsent,
    )

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::setQuery,
            placeholder = { Text("Search audio") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ClipFilter.entries) { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { viewModel.setFilter(f) },
                    label = { Text("${f.label()} (${counts[f] ?: 0})") },
                )
            }
        }
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f),
        ) {
            if (clips.isEmpty() && !isLoading) {
                EmptyState(filter)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(clips, key = { it.id }) { clip ->
                        ClipRow(
                            clip = clip,
                            onOpen = { onOpenEditor(clip.id) },
                            onSetAs = { slot -> viewModel.setAs(slot, clip) },
                            onDelete = { pendingDelete = clip },
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { clip ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete clip?") },
            text = {
                Text(
                    "\"${clip.title}\" will be deleted from Ringtones/FastBeat. " +
                        "If it is your ringtone, the phone falls back to its default.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.delete(clip)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ClipRow(
    clip: AudioClip,
    onOpen: () -> Unit,
    onSetAs: (SoundSlot) -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpen),
    ) {
        Row(
            Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = "content://media/external/audio/albumart/${clip.albumId}".toUri(),
                contentDescription = null,
                placeholder = painterResource(fallbackArtwork),
                error = painterResource(fallbackArtwork),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(clip.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        formatClock(clip.durationMs).substringBeforeLast('.'),
                        if (clip.isRingtone) "Ringtone" else "Song",
                        "Made in FastBeat".takeIf { clip.isMadeHere },
                        clip.artist,
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onOpen,
            ) { Icon(Icons.Default.ContentCut, contentDescription = "Cut a clip from ${clip.title}") }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                ) { Icon(Icons.Default.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    SoundSlot.entries.forEach { slot ->
                        DropdownMenuItem(
                            text = { Text("Set as ${context.getString(slot.labelRes)}") },
                            onClick = {
                                menuOpen = false
                                onSetAs(slot)
                            },
                        )
                    }
                    if (clip.isMadeHere) {
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(filter: ClipFilter) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            when (filter) {
                ClipFilter.MADE_HERE -> "Clips you save appear here. Pick a song to start."
                ClipFilter.RINGTONES -> "No audio under a minute on this phone yet."
                else -> "No audio found."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun ClipFilter.label(): String =
    when (this) {
        ClipFilter.ALL -> "All"
        ClipFilter.RINGTONES -> "Ringtones"
        ClipFilter.SONGS -> "Songs"
        ClipFilter.MADE_HERE -> "My clips"
    }
