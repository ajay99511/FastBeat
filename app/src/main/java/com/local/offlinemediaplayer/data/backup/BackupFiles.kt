package com.local.offlinemediaplayer.data.backup

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.local.offlinemediaplayer.model.BackupError
import com.local.offlinemediaplayer.model.BackupException
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.InputStream

/** A backup file found in the automatic-backup folder. */
data class FolderSnapshot(
    val uri: Uri,
    val name: String,
    val modifiedAt: Long,
)

/**
 * Storage Access Framework mechanics for backups: reading and writing a picked document, and the
 * persisted folder that receives automatic snapshots. No backup rules live here — only how bytes get
 * to and from a place the user chose.
 */
internal class BackupFiles(
    private val resolver: ContentResolver,
) {
    /** Reads [source] as UTF-8, refusing anything over [BackupCodec.MAX_BYTES] before it is all in memory. */
    fun readText(source: Uri): String =
        resolver.openInputStream(source)?.use(::readCapped) ?: throw BackupException(BackupError.IO)

    /** "wt" truncates an existing file; a few providers reject it, and plain "w" is the fallback. */
    fun write(
        target: Uri,
        bytes: ByteArray,
    ) {
        val stream =
            try {
                resolver.openOutputStream(target, "wt")
            } catch (e: FileNotFoundException) {
                Log.w(TAG, "Provider rejected mode wt, retrying with w", e)
                resolver.openOutputStream(target, "w")
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Provider rejected mode wt, retrying with w", e)
                resolver.openOutputStream(target, "w")
            } ?: throw BackupException(BackupError.IO)
        stream.use { it.write(bytes) }
    }

    fun createIn(
        folder: Uri,
        name: String,
        mime: String,
    ): Uri =
        DocumentsContract.createDocument(resolver, folder.asParentDocument(), mime, name)
            ?: throw BackupException(BackupError.IO)

    fun takeGrant(folder: Uri) = resolver.takePersistableUriPermission(folder, GRANT_FLAGS)

    fun releaseGrant(folder: Uri) {
        runCatching { resolver.releasePersistableUriPermission(folder, GRANT_FLAGS) }
            .onFailure { Log.w(TAG, "Could not release folder grant", it) }
    }

    fun hasGrant(folder: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == folder && it.isReadPermission && it.isWritePermission }

    fun displayName(folder: Uri): String? =
        runCatching {
            val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            resolver
                .query(folder.asParentDocument(), projection, null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: folder.lastPathSegment

    /** FastBeat backups in [folder] (manual and automatic), identified by file-name prefix. */
    fun listBackups(folder: Uri): List<FolderSnapshot> {
        val children =
            DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val projection =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
        val rows = mutableListOf<Triple<String, String?, Long>>()
        resolver.query(children, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) rows += Triple(c.getString(0), c.getString(1), c.getLong(2))
        }
        return rows.mapNotNull { (id, name, modified) ->
            name
                ?.takeIf { it.startsWith(FILE_PREFIX) && it.endsWith(".json") }
                ?.let { FolderSnapshot(DocumentsContract.buildDocumentUriUsingTree(folder, id), it, modified) }
        }
    }

    fun latestIn(folder: Uri): FolderSnapshot? = listBackups(folder).maxByOrNull { it.modifiedAt }

    /** Keeps the newest [keep] automatic snapshots. Manual exports are never touched. */
    fun pruneAutomatic(
        folder: Uri,
        keep: Int,
    ) {
        listBackups(folder)
            .filter { it.name.startsWith(AUTO_PREFIX) }
            .sortedByDescending { it.name } // the timestamp in the name sorts chronologically
            .drop(keep)
            .forEach { old ->
                runCatching { DocumentsContract.deleteDocument(resolver, old.uri) }
                    .onFailure { Log.w(TAG, "Could not prune ${old.name}", it) }
            }
    }

    companion object {
        private const val TAG = "BackupFiles"
        private const val GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** Every file this app writes starts with this, so a folder scan never picks up a stranger's JSON. */
        const val FILE_PREFIX = "fastbeat-"
        const val AUTO_PREFIX = "fastbeat-auto-"
    }
}

/** Reads [input] as UTF-8, failing with TOO_LARGE as soon as it passes [BackupCodec.MAX_BYTES]. */
private fun readCapped(input: InputStream): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(READ_BUFFER_SIZE)
    var total = 0L
    var read = input.read(buffer)
    while (read >= 0) {
        total += read
        if (total > BackupCodec.MAX_BYTES) throw BackupException(BackupError.TOO_LARGE)
        out.write(buffer, 0, read)
        read = input.read(buffer)
    }
    return out.toString(Charsets.UTF_8.name())
}

private const val READ_BUFFER_SIZE = 64 * 1024

/** The document URI of a picked tree's root, which is what SAF calls need as a parent. */
private fun Uri.asParentDocument(): Uri =
    DocumentsContract.buildDocumentUriUsingTree(this, DocumentsContract.getTreeDocumentId(this))
