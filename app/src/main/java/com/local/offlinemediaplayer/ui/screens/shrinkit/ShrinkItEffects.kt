package com.local.offlinemediaplayer.ui.screens.shrinkit

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.shrinkit.SoundSlot
import com.local.offlinemediaplayer.viewmodel.ShrinkItEvent
import kotlinx.coroutines.flow.Flow

/**
 * Carries out the [ShrinkItEvent]s a Shrink-it ViewModel cannot: toasts, the "Modify system
 * settings" screen and the system delete-consent dialog. Shared by the tab and the editor so both
 * behave identically.
 */
@Composable
internal fun ShrinkItEventEffect(
    events: Flow<ShrinkItEvent>,
    onWriteSettingsReturned: () -> Unit,
    onDeleteConsent: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val writeSettingsNeeded = stringResource(R.string.clip_write_settings_needed)
    val settingsReturned by rememberUpdatedState(onWriteSettingsReturned)
    val deleteConsent by rememberUpdatedState(onDeleteConsent)
    val writeSettingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // That settings screen returns no meaningful result code; the ViewModel re-checks instead.
            settingsReturned()
        }
    val deleteLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            deleteConsent(result.resultCode == Activity.RESULT_OK)
        }
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is ShrinkItEvent.Message ->
                    Toast.makeText(context, event.message.resolve(context), Toast.LENGTH_SHORT).show()
                is ShrinkItEvent.RequestWriteSettings -> {
                    Toast
                        .makeText(
                            context,
                            writeSettingsNeeded,
                            Toast.LENGTH_LONG,
                        ).show()
                    writeSettingsLauncher.launch(event.intent)
                }
                is ShrinkItEvent.DeleteConsent ->
                    deleteLauncher.launch(IntentSenderRequest.Builder(event.intentSender).build())
            }
        }
    }
}

/** Runs [onStop] whenever the screen stops being visible (home button, another app on top). */
@Composable
internal fun OnStopEffect(onStop: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnStop by rememberUpdatedState(onStop)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) currentOnStop() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

/**
 * Returns a save function that first obtains WRITE_EXTERNAL_STORAGE on Android 8–9, where writing to
 * the public Ringtones folder needs it, and calls [save] straight away everywhere else.
 */
@Composable
internal fun rememberStorageGatedSave(save: (String, SoundSlot?) -> Unit): (String, SoundSlot?) -> Unit {
    val context = LocalContext.current
    val storageNeeded = stringResource(R.string.clip_storage_needed)
    val currentSave by rememberUpdatedState(save)
    var pending by remember { mutableStateOf<Pair<String, SoundSlot?>?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val request = pending
            pending = null
            when {
                granted && request != null -> currentSave(request.first, request.second)
                !granted ->
                    Toast
                        .makeText(
                            context,
                            storageNeeded,
                            Toast.LENGTH_LONG,
                        ).show()
            }
        }
    return { name, slot ->
        val needsPermission =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pending = name to slot
            launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            currentSave(name, slot)
        }
    }
}
