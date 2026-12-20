package com.local.offlinemediaplayer.diagnostics

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps the last few crashes **on the device**, so a tester can hand them over with "Export
 * diagnostics" on the Backup screen.
 *
 * FastBeat has no network access, so there is no crash reporter and there will not be one. Play
 * Console's Android vitals still receives crashes from Play-installed builds through the system —
 * that is why [install] chains to the previous handler instead of replacing it. This file covers
 * what vitals cannot: sideloaded test builds, and the exact trace a particular tester hit.
 *
 * What is written: the time, app version, device model, Android version, thread name and stack
 * trace. No file names, no library contents, nothing typed by the user. The file stays in the
 * app's private storage and leaves only when the user exports it to a place they pick.
 */
object CrashRecorder {
    private const val TAG = "CrashRecorder"
    private const val DIR = "diagnostics"
    private const val PREFIX = "crash-"
    private const val KEPT = 5

    /** Kept small: the top of a trace is what identifies a crash; a 10 000-line cause chain is noise. */
    private const val MAX_TRACE_CHARS = 32_000

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            // Must never throw: an exception here would replace the real crash with our own.
            runCatching { record(appContext, thread, throwable) }
                .onFailure { Log.e(TAG, "Could not record crash", it) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun crashDir(context: Context): File = File(context.filesDir, DIR)

    /** Recorded crash files, newest first. */
    fun recordedCrashes(context: Context): List<File> =
        crashDir(context)
            .listFiles { file -> file.name.startsWith(PREFIX) }
            ?.sortedByDescending { it.name }
            .orEmpty()

    fun clear(context: Context) {
        recordedCrashes(context).forEach { it.delete() }
    }

    private fun record(
        context: Context,
        thread: Thread,
        throwable: Throwable,
    ) {
        val now = System.currentTimeMillis()
        val dir = crashDir(context).apply { mkdirs() }
        val trace = StringWriter().also { throwable.printStackTrace(PrintWriter(it)) }.toString().take(MAX_TRACE_CHARS)
        val body =
            buildString {
                appendLine("time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(now))}")
                appendLine("app: ${DiagnosticsReport.appVersion(context)}")
                appendLine("device: ${DiagnosticsReport.deviceLine()}")
                appendLine("thread: ${thread.name}")
                appendLine()
                append(trace)
            }
        File(dir, "$PREFIX${SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(now))}.txt").writeText(body)
        recordedCrashes(context).drop(KEPT).forEach { it.delete() }
    }
}
