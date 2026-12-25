package com.local.offlinemediaplayer.ui.screens.shrinkit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.shrinkit.SoundSlot
import com.local.offlinemediaplayer.viewmodel.ExportState

// Dialogs of the Shrink-it editor: naming the clip, export progress, and what to do once saved.

/** Shows the progress or result dialog for the current [ExportState]; nothing while idle. */
@Composable
internal fun ExportDialogs(
    export: ExportState,
    onCancel: () -> Unit,
    onSetAs: (SoundSlot, android.net.Uri) -> Unit,
    onDone: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    when (export) {
        is ExportState.Exporting -> ExportingDialog(export.progress, onCancel = onCancel)
        is ExportState.Saved ->
            SavedDialog(
                name = export.name,
                onSetAs = { slot -> onSetAs(slot, export.uri) },
                onDone = onDone,
                onKeepEditing = onKeepEditing,
            )
        ExportState.Idle -> Unit
    }
}

@Composable
internal fun SaveDialog(
    suggestedName: String,
    onDismiss: () -> Unit,
    onSave: (String, SoundSlot?) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(suggestedName) }
    var slot by rememberSaveable { mutableStateOf<SoundSlot?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_save_clip)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.ui_name)) },
                    singleLine = true,
                )
                Text(
                    stringResource(R.string.ui_saved_to_ringtones_fastbeat),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(R.string.ui_after_saving),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                SlotOption(stringResource(R.string.clip_just_save), slot == null) { slot = null }
                SoundSlot.entries.forEach { s ->
                    SlotOption(stringResource(R.string.fmt_set_as, stringResource(s.labelRes)), slot == s) { slot = s }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, slot) },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.ui_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SlotOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
internal fun ExportingDialog(
    progress: Int,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.ui_making_your_clip)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                Text("$progress%")
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun SavedDialog(
    name: String,
    onSetAs: (SoundSlot) -> Unit,
    onDone: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(R.string.ui_saved)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.fmt_clip_saved_in, name))
                SoundSlot.entries.forEach { slot ->
                    TextButton(
                        onClick = { onSetAs(slot) },
                    ) { Text(stringResource(R.string.fmt_set_as, stringResource(slot.labelRes))) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.ui_done)) } },
        dismissButton = { TextButton(onClick = onKeepEditing) { Text(stringResource(R.string.ui_keep_editing)) } },
    )
}
