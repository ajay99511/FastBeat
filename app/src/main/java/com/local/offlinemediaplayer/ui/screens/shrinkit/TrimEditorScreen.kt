package com.local.offlinemediaplayer.ui.screens.shrinkit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.local.offlinemediaplayer.shrinkit.AudioClip
import com.local.offlinemediaplayer.shrinkit.RINGTONE_MAX_MS
import com.local.offlinemediaplayer.ui.common.fallbackArtwork
import com.local.offlinemediaplayer.viewmodel.PreviewMode
import com.local.offlinemediaplayer.viewmodel.TrimEditorUiState
import com.local.offlinemediaplayer.viewmodel.TrimEditorViewModel

/**
 * Shrink-it editor for one song: pick one or more parts on the timeline, hear them, save them as a
 * single clip in Ringtones/FastBeat, and optionally make it the phone's ringtone straight away.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimEditorScreen(
    onBack: () -> Unit,
    viewModel: TrimEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }

    // Leaving the screen stops the preview, like any media editor.
    OnStopEffect(viewModel::pause)
    ShrinkItEventEffect(viewModel.events, onWriteSettingsReturned = viewModel::onWriteSettingsReturned)
    val startSave = rememberStorageGatedSave(viewModel::save)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Shrink-it", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val clip = state.clip
        when {
            state.notFound -> CenteredText("This song is no longer on the device.", Modifier.padding(padding))
            clip == null -> CenteredText("Loading…", Modifier.padding(padding))
            else ->
                EditorContent(
                    clip = clip,
                    state = state,
                    viewModel = viewModel,
                    onSave = { showSaveDialog = true },
                    modifier = Modifier.padding(padding),
                )
        }
    }

    if (showSaveDialog) {
        SaveDialog(
            suggestedName = viewModel.suggestedName(),
            onDismiss = { showSaveDialog = false },
            onSave = { name, slot ->
                showSaveDialog = false
                startSave(name, slot)
            },
        )
    }

    ExportDialogs(
        export = state.export,
        onCancel = viewModel::cancelExport,
        onSetAs = viewModel::setAs,
        onDone = {
            viewModel.dismissSaved()
            onBack()
        },
        onKeepEditing = viewModel::dismissSaved,
    )
}

@Composable
private fun EditorContent(
    clip: AudioClip,
    state: TrimEditorUiState,
    viewModel: TrimEditorViewModel,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SongCard(clip, state, viewModel) }
        item {
            Text(
                "Drag the edges to trim, drag inside a part to move it, tap anywhere to jump there.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { SelectedPartControls(state, viewModel) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Parts (${state.selection.segments.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = viewModel::addSegment) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add part at playhead")
                }
            }
        }
        itemsIndexed(state.selection.segments, key = { _, seg -> seg.startMs }) { index, seg ->
            SegmentRow(
                index = index,
                startMs = seg.startMs,
                endMs = seg.endMs,
                selected = index == state.selectedIndex,
                onSelect = { viewModel.select(index) },
                onPlay = { viewModel.previewSegment(index) },
                onRemove = { viewModel.removeSegment(index) },
            )
        }
        item { SaveSection(state, viewModel, onSave) }
    }
}

@Composable
private fun SongCard(
    clip: AudioClip,
    state: TrimEditorUiState,
    viewModel: TrimEditorViewModel,
) {
    Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = "content://media/external/audio/albumart/${clip.albumId}".toUri(),
                    contentDescription = null,
                    placeholder =
                        androidx.compose.ui.res
                            .painterResource(fallbackArtwork),
                    error =
                        androidx.compose.ui.res
                            .painterResource(fallbackArtwork),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(clip.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(clip.artist, formatClock(clip.durationMs)).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            WaveformTimeline(
                selection = state.selection,
                selectedIndex = state.selectedIndex,
                waveform = state.waveform,
                positionMs = state.positionMs,
                onEdit = { edit ->
                    when (edit) {
                        is TimelineEdit.Seek -> viewModel.seekTo(edit.ms)
                        is TimelineEdit.Select -> viewModel.select(edit.index)
                        is TimelineEdit.MoveStart -> viewModel.moveStart(edit.index, edit.ms)
                        is TimelineEdit.MoveEnd -> viewModel.moveEnd(edit.index, edit.ms)
                        is TimelineEdit.Shift -> viewModel.shift(edit.index, edit.deltaMs)
                    }
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledIconButton(onClick = viewModel::togglePlay) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${formatClock(state.positionMs)} / ${formatClock(clip.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        if (state.mode == PreviewMode.SELECTION) "Playing selected parts" else "Playing whole song",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = viewModel::previewSelection, enabled = !state.selection.isEmpty) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Preview")
                }
            }
        }
    }
}

@Composable
private fun SelectedPartControls(
    state: TrimEditorUiState,
    viewModel: TrimEditorViewModel,
) {
    val seg = state.selection.segments.getOrNull(state.selectedIndex) ?: return
    Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Part ${state.selectedIndex + 1} — fine tune",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            EdgeRow(
                label = "Start",
                valueMs = seg.startMs,
                onNudge = viewModel::nudgeStart,
                onAtPlayhead = viewModel::startAtPlayhead,
            )
            EdgeRow(
                label = "End",
                valueMs = seg.endMs,
                onNudge = viewModel::nudgeEnd,
                onAtPlayhead = viewModel::endAtPlayhead,
            )
        }
    }
}

@Composable
private fun EdgeRow(
    label: String,
    valueMs: Long,
    onNudge: (Long) -> Unit,
    onAtPlayhead: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$label ${formatClock(valueMs)}",
            modifier = Modifier.width(96.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = { onNudge(-1000) }) { Text("-1s") }
        TextButton(onClick = { onNudge(-100) }) { Text("-0.1") }
        TextButton(onClick = { onNudge(100) }) { Text("+0.1") }
        TextButton(onClick = { onNudge(1000) }) { Text("+1s") }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onAtPlayhead) { Text("Here") }
    }
}

@Composable
private fun SegmentRow(
    index: Int,
    startMs: Long,
    endMs: Long,
    selected: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .clickable(onClick = onSelect)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Part ${index + 1}", fontWeight = FontWeight.Bold)
            Text(
                "${formatClock(startMs)} – ${formatClock(endMs)}  (${formatSeconds(endMs - startMs)})",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        IconButton(onClick = onPlay) { Icon(Icons.Default.PlayArrow, contentDescription = "Play part ${index + 1}") }
        IconButton(onClick = onRemove) { Icon(Icons.Default.Delete, contentDescription = "Remove part ${index + 1}") }
    }
}

@Composable
private fun SaveSection(
    state: TrimEditorUiState,
    viewModel: TrimEditorViewModel,
    onSave: () -> Unit,
) {
    val total = state.selection.totalMs
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Fade in & out", fontWeight = FontWeight.Medium)
                Text(
                    "Softens the first and last second. Joins between parts are always smoothed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.softFade, onCheckedChange = viewModel::setSoftFade)
        }
        Text(
            buildString {
                append("New clip length: ${formatSeconds(total)}")
                if (total >= RINGTONE_MAX_MS) append(" — over a minute, so it will be listed under Songs")
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = onSave, enabled = !state.selection.isEmpty, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Save, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save clip")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CenteredText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
