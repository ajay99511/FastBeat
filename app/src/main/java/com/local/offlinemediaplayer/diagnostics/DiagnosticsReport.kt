package com.local.offlinemediaplayer.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.pm.PackageInfoCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds the plain-text report "Export diagnostics" writes: app and device facts, the crashes
 * [CrashRecorder] kept, and — on Android 11+ — the system's own record of why recent app processes
 * ended (`ApplicationExitInfo`). The last part is the only way to see an ANR or a low-memory kill,
 * neither of which passes through an uncaught-exception handler.
 *
 * Plain text on purpose: the person reading it is a developer with a text editor, and a tester
 * should be able to open it and see that nothing private is inside before sending it.
 */
object DiagnosticsReport {
    private const val EXIT_REASONS_SHOWN = 10

    /** ANR traces can run to megabytes; the head names the blocked thread, which is what matters. */
    private const val MAX_ANR_TRACE_CHARS = 16_000

    fun appVersion(context: Context): String =
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${PackageInfoCompat.getLongVersionCode(info)})"
        }.getOrDefault("unknown")

    fun deviceLine(): String =
        "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"

    fun build(context: Context): String =
        buildString {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
            appendLine("FastBeat diagnostics report")
            appendLine("generated: ${stamp.format(Date())}")
            appendLine("app: ${appVersion(context)}  package: ${context.packageName}")
            appendLine("device: ${deviceLine()}")
            appendLine("abis: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine()

            val crashes = CrashRecorder.recordedCrashes(context)
            appendLine("== Recorded crashes (${crashes.size}, newest first) ==")
            if (crashes.isEmpty()) appendLine("none")
            crashes.forEach { file ->
                appendLine("--- ${file.name}")
                appendLine(file.readText())
            }
            appendLine()

            appendLine("== Recent process exits (system record) ==")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                appendExitReasons(context, stamp)
            } else {
                appendLine("not available before Android 11")
            }
        }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun StringBuilder.appendExitReasons(
        context: Context,
        stamp: SimpleDateFormat,
    ) {
        val am = context.getSystemService(ActivityManager::class.java)
        val exits =
            runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, EXIT_REASONS_SHOWN) }
                .getOrDefault(emptyList())
        if (exits.isEmpty()) appendLine("none")
        exits.forEach { exit ->
            appendLine(
                "${stamp.format(Date(exit.timestamp))}  ${reasonName(exit.reason)}  " +
                    "importance=${exit.importance}  pss=${exit.pss}kB  ${exit.description.orEmpty()}",
            )
            if (exit.reason == ApplicationExitInfo.REASON_ANR) {
                val trace =
                    runCatching { exit.traceInputStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                if (!trace.isNullOrBlank()) {
                    appendLine(trace.take(MAX_ANR_TRACE_CHARS))
                }
            }
        }
    }

    private fun reasonName(reason: Int): String = REASON_NAMES[reason] ?: "UNKNOWN($reason)"

    private val REASON_NAMES =
        mapOf(
            ApplicationExitInfo.REASON_CRASH to "CRASH",
            ApplicationExitInfo.REASON_CRASH_NATIVE to "CRASH_NATIVE",
            ApplicationExitInfo.REASON_ANR to "ANR",
            ApplicationExitInfo.REASON_LOW_MEMORY to "LOW_MEMORY",
            ApplicationExitInfo.REASON_EXIT_SELF to "EXIT_SELF",
            ApplicationExitInfo.REASON_USER_REQUESTED to "USER_REQUESTED",
            ApplicationExitInfo.REASON_USER_STOPPED to "USER_STOPPED",
            ApplicationExitInfo.REASON_SIGNALED to "SIGNALED",
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE to "EXCESSIVE_RESOURCE_USAGE",
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE to "INITIALIZATION_FAILURE",
            ApplicationExitInfo.REASON_PERMISSION_CHANGE to "PERMISSION_CHANGE",
            ApplicationExitInfo.REASON_DEPENDENCY_DIED to "DEPENDENCY_DIED",
            ApplicationExitInfo.REASON_OTHER to "OTHER",
        )
}
