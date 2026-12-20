package com.local.offlinemediaplayer.ui.screens.backup

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.data.backup.BackupRepository
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme
import com.local.offlinemediaplayer.viewmodel.BackupResult
import com.local.offlinemediaplayer.viewmodel.BackupUiState
import com.local.offlinemediaplayer.viewmodel.BackupViewModel

/**
 * Backup & restore, reached from the Me tab. Three things live here: a backup file the user saves
 * or opens through the system picker, an optional folder that receives automatic snapshots, and the
 * diagnostics report for a tester to send after a crash.
 *
 * Every outcome is reported as counts in a polite live region ("Restored. 312 of 340 media files
 * matched."), never a bare "Done" — a restore that matched nothing must look different from one
 * that worked, and a screen-reader user must hear it without hunting for it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accent = LocalAppTheme.current.primaryColor

    BackHandler(onBack = onBack)

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let(viewModel::export)
        }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(viewModel::import)
        }
    val folderLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let(viewModel::chooseFolder)
        }
    val diagnosticsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            uri?.let(viewModel::exportDiagnostics)
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.backup_title),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.backup_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.backup_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent)
            }
            ResultCard(state)

            Section(title = stringResource(R.string.backup_section_file)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportLauncher.launch(stampedName(BackupRepository.MANUAL_PREFIX, ".json")) },
                        enabled = !state.busy,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                    ) { Text(stringResource(R.string.backup_export)) }
                    OutlinedButton(
                        onClick = { importLauncher.launch(IMPORT_MIME_TYPES) },
                        enabled = !state.busy,
                    ) { Text(stringResource(R.string.backup_import)) }
                }
                BodyText(stringResource(R.string.backup_import_hint))
            }

            AutoBackupSection(
                state = state,
                accent = accent,
                onChooseFolder = { folderLauncher.launch(null) },
                onBackUpNow = viewModel::backUpNow,
                onRestoreLatest = viewModel::restoreLatest,
                onTurnOff = viewModel::turnOffAutoBackup,
            )

            Section(title = stringResource(R.string.backup_section_diagnostics)) {
                BodyText(stringResource(R.string.backup_diagnostics_body))
                BodyText(stringResource(R.string.backup_diagnostics_count, state.crashCount))
                OutlinedButton(
                    onClick = { diagnosticsLauncher.launch(stampedName("fastbeat-diagnostics-", ".txt")) },
                    enabled = !state.busy,
                ) { Text(stringResource(R.string.backup_diagnostics_export)) }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    state.restoreOffer?.let { offer ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRestoreOffer,
            title = { Text(stringResource(R.string.backup_restore_offer_title)) },
            text = { Text(stringResource(R.string.backup_restore_offer_body, formatDateTime(offer.modifiedAt))) },
            confirmButton = {
                TextButton(onClick = viewModel::acceptRestoreOffer) {
                    Text(stringResource(R.string.backup_restore_offer_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRestoreOffer) {
                    Text(stringResource(R.string.backup_restore_offer_dismiss))
                }
            },
        )
    }
}

@Composable
private fun AutoBackupSection(
    state: BackupUiState,
    accent: Color,
    onChooseFolder: () -> Unit,
    onBackUpNow: () -> Unit,
    onRestoreLatest: () -> Unit,
    onTurnOff: () -> Unit,
) {
    Section(title = stringResource(R.string.backup_section_auto)) {
        BodyText(stringResource(R.string.backup_auto_body))
        val folder = state.folderName
        if (folder != null) {
            BodyText(stringResource(R.string.backup_auto_folder, folder))
            if (!state.folderAccessOk) {
                Text(
                    text = stringResource(R.string.backup_auto_access_lost),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            BodyText(
                if (state.lastAutoBackupAt > 0) {
                    stringResource(R.string.backup_auto_last, formatDateTime(state.lastAutoBackupAt))
                } else {
                    stringResource(R.string.backup_auto_never)
                },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onChooseFolder,
                enabled = !state.busy,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Text(stringResource(if (folder == null) R.string.backup_auto_choose else R.string.backup_auto_change))
            }
            if (folder != null) {
                OutlinedButton(onClick = onBackUpNow, enabled = !state.busy) {
                    Text(stringResource(R.string.backup_auto_now))
                }
                OutlinedButton(onClick = onRestoreLatest, enabled = !state.busy) {
                    Text(stringResource(R.string.backup_auto_restore))
                }
                TextButton(onClick = onTurnOff, enabled = !state.busy) {
                    Text(stringResource(R.string.backup_auto_off))
                }
            }
        }
    }
}

@Composable
private fun ResultCard(state: BackupUiState) {
    val lines = resultLines(state.result)
    if (lines.isEmpty()) return
    val isError = state.result is BackupResult.Failed
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors =
            CardDefaults.cardColors(
                containerColor = if (isError) scheme.errorContainer else scheme.surfaceVariant,
            ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) scheme.onErrorContainer else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun resultLines(result: BackupResult?): List<String> =
    when (result) {
        null -> emptyList()
        is BackupResult.Failed -> listOf(stringResource(result.error.messageRes))
        is BackupResult.Exported ->
            listOfNotNull(
                stringResource(R.string.backup_result_exported, result.summary.mediaCount),
                result.summary.skippedRows
                    .takeIf { it > 0 }
                    ?.let { stringResource(R.string.backup_result_exported_skipped, it) },
            )
        is BackupResult.Imported -> {
            val s = result.summary
            val c = s.counts
            listOfNotNull(
                stringResource(R.string.backup_result_imported, s.matched, s.matched + s.unmatched),
                stringResource(
                    R.string.backup_result_import_details,
                    c.playlists,
                    c.playlistItems,
                    c.bookmarks,
                    c.analytics,
                    c.history,
                ),
                s.unmatched.takeIf { it > 0 }?.let { stringResource(R.string.backup_result_unmatched, it) },
                c.playEventsSkipped
                    .takeIf { it > 0 }
                    ?.let { stringResource(R.string.backup_result_events_skipped, it) },
            )
        }
        BackupResult.DiagnosticsSaved -> listOf(stringResource(R.string.backup_result_diagnostics))
        BackupResult.AutoBackupOn -> listOf(stringResource(R.string.backup_result_auto_on))
        BackupResult.AutoBackupOff -> listOf(stringResource(R.string.backup_result_auto_off))
        BackupResult.BackedUpToFolder -> listOf(stringResource(R.string.backup_result_backed_up))
    }

@Composable
private fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun formatDateTime(millis: Long): String {
    val context = LocalContext.current
    val date = DateFormat.getMediumDateFormat(context).format(millis)
    return date + " " + DateFormat.getTimeFormat(context).format(millis)
}

/**
 * Some file managers label .json as octet-stream or plain text; offering all three stops a real
 * backup from appearing greyed out in the picker.
 */
private val IMPORT_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream")

private fun stampedName(
    prefix: String,
    extension: String,
): String = prefix + BackupRepository.fileStamp(System.currentTimeMillis()) + extension
