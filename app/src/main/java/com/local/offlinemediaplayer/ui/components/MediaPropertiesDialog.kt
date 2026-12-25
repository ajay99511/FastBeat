package com.local.offlinemediaplayer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.common.FormatUtils
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme

@Composable
fun MediaPropertiesDialog(
    mediaFile: MediaFile,
    onDismiss: () -> Unit,
) {
    val primaryAccent = LocalAppTheme.current.primaryColor

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = primaryAccent,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.ui_properties),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(16.dp))

                // Properties List (scrollable so all fields stay reachable on small screens)
                Column(
                    modifier =
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                ) {
                    PropertyItem(label = stringResource(R.string.ui_title), value = mediaFile.title)

                    if (mediaFile.displayName.isNotEmpty() && mediaFile.displayName != mediaFile.title) {
                        PropertyItem(label = stringResource(R.string.ui_file_name_2), value = mediaFile.displayName)
                    }

                    if (!mediaFile.artist.isNullOrBlank() && mediaFile.artist != "<unknown>") {
                        PropertyItem(label = stringResource(R.string.ui_artist), value = mediaFile.artist)
                    }

                    if (!mediaFile.album.isNullOrBlank() && mediaFile.album != "<unknown>") {
                        PropertyItem(label = stringResource(R.string.ui_album), value = mediaFile.album)
                    }

                    mediaFile.year?.let {
                        PropertyItem(
                            label = stringResource(R.string.ui_year),
                            value = it.toString(),
                        )
                    }

                    if (mediaFile.duration > 0) {
                        PropertyItem(
                            label = stringResource(R.string.ui_duration),
                            value = FormatUtils.formatDuration(mediaFile.duration),
                        )
                    }

                    if (mediaFile.size > 0) {
                        PropertyItem(
                            label = stringResource(R.string.ui_size),
                            value = FormatUtils.formatSize(mediaFile.size),
                        )
                    }

                    if (mediaFile.resolution.isNotEmpty()) {
                        PropertyItem(label = stringResource(R.string.ui_resolution), value = mediaFile.resolution)
                    }

                    if (mediaFile.mimeType.isNotEmpty()) {
                        PropertyItem(label = stringResource(R.string.ui_format), value = mediaFile.mimeType)
                    }

                    if (mediaFile.bucketName.isNotEmpty()) {
                        PropertyItem(label = stringResource(R.string.ui_folder), value = mediaFile.bucketName)
                    }

                    PropertyItem(
                        label = stringResource(R.string.ui_path),
                        value = mediaFile.path.ifEmpty { mediaFile.uri.path ?: stringResource(R.string.ui_unknown) },
                    )

                    if (mediaFile.dateAdded > 0) {
                        PropertyItem(
                            label = stringResource(R.string.ui_date_added),
                            value = FormatUtils.formatDate(mediaFile.dateAdded),
                        )
                    }

                    if (mediaFile.dateModified > 0) {
                        PropertyItem(
                            label = stringResource(R.string.ui_date_modified),
                            value = FormatUtils.formatDate(mediaFile.dateModified),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Close Button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                ) { Text(stringResource(R.string.ui_close)) }
            }
        }
    }
}

@Composable
private fun PropertyItem(
    label: String,
    value: String,
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
    }
}
