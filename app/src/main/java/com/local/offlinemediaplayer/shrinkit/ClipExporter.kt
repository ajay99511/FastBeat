package com.local.offlinemediaplayer.shrinkit

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Renders a [TrimSelection] of one source file into a single AAC/M4A file in the app's cache.
 *
 * Built on Media3 Transformer, which the app already shares a version with: hardware codecs, no
 * native FFmpeg binary (no extra ABI splits, no licence questions), and segment clipping plus
 * concatenation are first-class. Every segment becomes one item of a single sequence, so the output
 * plays the segments back to back in song order — exactly what the editor's preview plays.
 *
 * Output is always re-encoded to AAC so the file is a valid ringtone on every Android version,
 * whatever the source codec (MP3, FLAC, OGG, ...). M4A is the container both the ringtone
 * player and MediaStore handle everywhere.
 *
 * Cancellation is real: cancelling the calling coroutine cancels the Transformer and deletes the
 * partial file.
 */
@Singleton
@OptIn(UnstableApi::class)
class ClipExporter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private companion object {
            const val TAG = "ClipExporter"
            const val PROGRESS_POLL_MS = 150L
            const val US_PER_MS = 1000L
            const val PROGRESS_DONE = 100
        }

        data class Options(
            /** Audible fade at the very start and end of the ringtone. */
            val softFade: Boolean,
        )

        /**
         * Exports and returns the cache file. [onProgress] receives 0..100 on the main thread.
         * Throws [IOException] on failure.
         */
        suspend fun export(
            source: Uri,
            selection: TrimSelection,
            options: Options,
            onProgress: (Int) -> Unit,
        ): File {
            require(!selection.isEmpty) { "Nothing selected" }
            val output =
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "shrinkit").apply { mkdirs() }
                    // Leftovers from a process killed mid-export are never reused, so sweep them first.
                    dir.listFiles()?.forEach { it.delete() }
                    File(dir, "export-${System.currentTimeMillis()}.${ClipFileNames.EXTENSION}")
                }
            val composition = buildComposition(source, selection, options)

            // Transformer must be built, started, polled and cancelled on one Looper thread.
            return withContext(Dispatchers.Main) {
                val progressJob =
                    launch {
                        val holder = ProgressHolder()
                        while (isActive) {
                            delay(PROGRESS_POLL_MS)
                            currentTransformer?.let { t ->
                                if (t.getProgress(holder) ==
                                    Transformer.PROGRESS_STATE_AVAILABLE
                                ) {
                                    onProgress(holder.progress)
                                }
                            }
                        }
                    }
                try {
                    run(composition, output)
                    onProgress(PROGRESS_DONE)
                    output
                } catch (e: Throwable) {
                    output.delete()
                    throw e
                } finally {
                    progressJob.cancel()
                    currentTransformer = null
                }
            }
        }

        @Volatile
        private var currentTransformer: Transformer? = null

        private suspend fun run(
            composition: Composition,
            output: File,
        ) = suspendCancellableCoroutine { cont ->
            val listener =
                object : Transformer.Listener {
                    override fun onCompleted(
                        composition: Composition,
                        exportResult: ExportResult,
                    ) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        Log.e(TAG, "Export failed: ${exportException.errorCodeName}", exportException)
                        if (cont.isActive) {
                            cont.resumeWithException(
                                IOException(exportException.errorCodeName, exportException),
                            )
                        }
                    }
                }
            val transformer =
                Transformer
                    .Builder(context)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(listener)
                    .build()
            currentTransformer = transformer
            cont.invokeOnCancellation {
                // invokeOnCancellation may run off the main thread; Transformer is single-threaded.
                android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel() }
            }
            transformer.start(composition, output.absolutePath)
        }

        private fun buildComposition(
            source: Uri,
            selection: TrimSelection,
            options: Options,
        ): Composition {
            val segments = selection.segments
            val items =
                segments.mapIndexed { index, seg ->
                    val clipping =
                        MediaItem.ClippingConfiguration
                            .Builder()
                            .setStartPositionMs(seg.startMs)
                            .setEndPositionMs(seg.endMs)
                            .build()
                    val mediaItem =
                        MediaItem
                            .Builder()
                            .setUri(source)
                            .setClippingConfiguration(clipping)
                            .build()
                    val soft = FadeAudioProcessor.SOFT_FADE_US
                    val join = FadeAudioProcessor.JOIN_FADE_US
                    val fade =
                        FadeAudioProcessor(
                            segmentDurationUs = seg.lengthMs * US_PER_MS,
                            fadeInUs = if (index == 0 && options.softFade) soft else join,
                            fadeOutUs = if (index == segments.lastIndex && options.softFade) soft else join,
                        )
                    EditedMediaItem
                        .Builder(mediaItem)
                        .setRemoveVideo(true)
                        .setEffects(Effects(listOf(fade), emptyList()))
                        .build()
                }
            return Composition.Builder(EditedMediaItemSequence.Builder(items).build()).build()
        }
    }
