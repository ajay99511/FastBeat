package com.local.offlinemediaplayer.shrinkit

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.net.toUri
import com.local.offlinemediaplayer.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Which system sound slot a clip is assigned to. */
enum class SoundSlot(
    val ringtoneManagerType: Int,
    @param:StringRes val labelRes: Int,
) {
    RINGTONE(RingtoneManager.TYPE_RINGTONE, R.string.shrinkit_slot_ringtone),
    NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, R.string.shrinkit_slot_notification),
    ALARM(RingtoneManager.TYPE_ALARM, R.string.shrinkit_slot_alarm),
}

/**
 * Sets a clip as the device's default ringtone, notification or alarm sound.
 *
 * Changing a system default needs WRITE_SETTINGS. It is a *special* permission: there is no runtime
 * dialog, the user flips "Modify system settings" for the app on a Settings screen, which
 * [permissionIntent] opens. The editor and list screens check [canWrite] first and route through that
 * screen only when needed, then retry.
 */
@Singleton
class SystemSoundSetter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        fun canWrite(): Boolean = Settings.System.canWrite(context)

        fun permissionIntent(): Intent =
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri())

        /** Returns false when the permission is missing or the platform refused the change. */
        fun set(
            slot: SoundSlot,
            uri: Uri,
        ): Boolean {
            if (!canWrite()) return false
            return try {
                RingtoneManager.setActualDefaultRingtoneUri(context, slot.ringtoneManagerType, uri)
                true
            } catch (e: SecurityException) {
                Log.e(TAG, "Not allowed to set ${slot.name}", e)
                false
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "Rejected ${slot.name} uri $uri", e)
                false
            }
        }

        private companion object {
            const val TAG = "SystemSoundSetter"
        }
    }
