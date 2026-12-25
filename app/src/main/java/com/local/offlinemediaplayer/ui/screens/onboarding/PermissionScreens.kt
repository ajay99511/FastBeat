package com.local.offlinemediaplayer.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.local.offlinemediaplayer.R

/**
 * The first screen a new user sees. It explains *before* the system dialog appears (MainScreen no
 * longer fires the request on launch), and it scrolls, so at 200% text on a small phone the button
 * can never be pushed off screen (UX audit M4 / M5).
 */
@Composable
fun PermissionRequestScreen(onRequestPermission: () -> Unit) {
    PermissionLayout(
        icon = Icons.Default.Lock,
        iconTint = MaterialTheme.colorScheme.primary,
        title = stringResource(R.string.permission_request_title),
        body = stringResource(R.string.permission_request_body),
    ) {
        Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.permission_request_button))
        }
    }
}

@Composable
fun PermissionRationaleScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    PermissionLayout(
        icon = Icons.Default.Warning,
        iconTint = MaterialTheme.colorScheme.error,
        title = stringResource(R.string.permission_rationale_title),
        body = stringResource(R.string.permission_rationale_body),
    ) {
        Button(onClick = onRequestPermission, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.permission_try_again))
        }
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.permission_open_settings))
        }
    }
}

/**
 * Shown when media access was denied with "Don't ask again": the system
 * permission dialog can no longer be displayed, so Settings is the only way.
 */
@Composable
fun PermissionSettingsScreen(onOpenSettings: () -> Unit) {
    PermissionLayout(
        icon = Icons.Default.Warning,
        iconTint = MaterialTheme.colorScheme.error,
        title = stringResource(R.string.permission_settings_title),
        body = stringResource(R.string.permission_settings_body),
    ) {
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.permission_open_settings))
        }
    }
}

@Composable
private fun PermissionLayout(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    body: String,
    actions: @Composable () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = iconTint,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            actions()
        }
    }
}
