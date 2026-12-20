package com.local.offlinemediaplayer.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.local.offlinemediaplayer.data.AppPreferencesManager
import com.local.offlinemediaplayer.data.backup.BackupRepository
import com.local.offlinemediaplayer.data.backup.ExportSummary
import com.local.offlinemediaplayer.data.backup.FolderSnapshot
import com.local.offlinemediaplayer.data.backup.ImportSummary
import com.local.offlinemediaplayer.diagnostics.CrashRecorder
import com.local.offlinemediaplayer.diagnostics.DiagnosticsReport
import com.local.offlinemediaplayer.model.BackupError
import com.local.offlinemediaplayer.model.BackupException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** The outcome of the last thing the user did on the Backup screen. Kept on screen until replaced. */
sealed interface BackupResult {
    data class Exported(
        val summary: ExportSummary,
    ) : BackupResult

    data class Imported(
        val summary: ImportSummary,
    ) : BackupResult

    data class Failed(
        val error: BackupError,
    ) : BackupResult

    data object DiagnosticsSaved : BackupResult

    data object AutoBackupOn : BackupResult

    data object AutoBackupOff : BackupResult

    data object BackedUpToFolder : BackupResult
}

data class BackupUiState(
    val busy: Boolean = false,
    /** Display name of the automatic-backup folder; null when automatic backup is off. */
    val folderName: String? = null,
    /** False when a folder is set but its grant was revoked (folder deleted, SD card removed). */
    val folderAccessOk: Boolean = true,
    val lastAutoBackupAt: Long = 0L,
    val crashCount: Int = 0,
    val result: BackupResult? = null,
    /** A backup found in a newly chosen folder — the UI offers to restore it. */
    val restoreOffer: FolderSnapshot? = null,
)

@HiltViewModel
class BackupViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val backup: BackupRepository,
        prefs: AppPreferencesManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(BackupUiState())
        val state: StateFlow<BackupUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                combine(prefs.autoBackupFolderFlow, prefs.lastAutoBackupAtFlow, ::Pair).collect { (folder, last) ->
                    val status = withContext(Dispatchers.IO) { backup.folderStatus(folder) }
                    _state.update {
                        it.copy(
                            folderName = status?.first,
                            folderAccessOk = status?.second ?: true,
                            lastAutoBackupAt = last,
                        )
                    }
                }
            }
            viewModelScope.launch {
                val count = withContext(Dispatchers.IO) { CrashRecorder.recordedCrashes(context).size }
                _state.update { it.copy(crashCount = count) }
            }
        }

        fun export(target: Uri) = perform { backup.export(target).map(BackupResult::Exported) }

        fun import(source: Uri) = perform { backup.import(source).map(BackupResult::Imported) }

        fun chooseFolder(tree: Uri) =
            perform {
                backup.setAutoBackupFolder(tree).map { found ->
                    if (found != null) {
                        // The folder already holds a backup -- most likely the user reinstalled. Offer
                        // it before writing anything, so the offer is about THEIR old backup and not
                        // the snapshot this device would write next.
                        _state.update { it.copy(restoreOffer = found) }
                    } else {
                        // First snapshot straight away, so the user sees the folder working. An empty
                        // database writes nothing (see BackupRepository), which is not an error here.
                        backup.writeAutoBackup(force = false)
                    }
                    BackupResult.AutoBackupOn
                }
            }

        fun turnOffAutoBackup() =
            perform {
                backup.disableAutoBackup()
                Result.success(BackupResult.AutoBackupOff)
            }

        fun backUpNow() = perform { backup.writeAutoBackup(force = true).map { BackupResult.BackedUpToFolder } }

        fun restoreLatest() = perform { backup.restoreLatestFromFolder().map(BackupResult::Imported) }

        /** Restores exactly the file that was offered, not whatever is newest by the time the user taps. */
        fun acceptRestoreOffer() {
            val offer = _state.value.restoreOffer ?: return
            _state.update { it.copy(restoreOffer = null) }
            perform { backup.import(offer.uri).map(BackupResult::Imported) }
        }

        fun dismissRestoreOffer() = _state.update { it.copy(restoreOffer = null) }

        fun exportDiagnostics(target: Uri) =
            perform {
                withContext(Dispatchers.IO) {
                    try {
                        val text = DiagnosticsReport.build(context)
                        context.contentResolver.openOutputStream(target, "w")?.use { it.write(text.toByteArray()) }
                            ?: throw IOException("No output stream for $target")
                        Result.success(BackupResult.DiagnosticsSaved)
                    } catch (e: IOException) {
                        Log.e(TAG, "Diagnostics export failed", e)
                        Result.failure(BackupException(BackupError.IO, e))
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Diagnostics export denied", e)
                        Result.failure(BackupException(BackupError.IO, e))
                    }
                }
            }

        /** Runs one user action with the busy flag set and turns its outcome into a [BackupResult]. */
        private fun perform(action: suspend () -> Result<BackupResult>) {
            if (_state.value.busy) return
            viewModelScope.launch {
                _state.update { it.copy(busy = true) }
                val outcome =
                    action().getOrElse { error ->
                        BackupResult.Failed((error as? BackupException)?.error ?: BackupError.IO)
                    }
                _state.update { it.copy(busy = false, result = outcome) }
            }
        }

        private companion object {
            const val TAG = "BackupViewModel"
        }
    }
