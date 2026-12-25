package com.local.offlinemediaplayer.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.UserMessage
import com.local.offlinemediaplayer.shrinkit.AudioClip
import com.local.offlinemediaplayer.shrinkit.ClipExporter
import com.local.offlinemediaplayer.shrinkit.ClipFileNames
import com.local.offlinemediaplayer.shrinkit.ClipStore
import com.local.offlinemediaplayer.shrinkit.Segment
import com.local.offlinemediaplayer.shrinkit.SoundSlot
import com.local.offlinemediaplayer.shrinkit.SystemSoundSetter
import com.local.offlinemediaplayer.shrinkit.TrimSelection
import com.local.offlinemediaplayer.shrinkit.WaveformExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** One-off requests from a Shrink-it ViewModel that only the UI can carry out. */
sealed interface ShrinkItEvent {
    data class Message(
        val message: UserMessage,
    ) : ShrinkItEvent

    /** Open the "Modify system settings" screen, then call back `onWriteSettingsReturned()`. */
    data class RequestWriteSettings(
        val intent: Intent,
    ) : ShrinkItEvent

    /** Launch a system delete-consent dialog, then call back `onDeleteConsent(granted)`. */
    data class DeleteConsent(
        val intentSender: android.content.IntentSender,
    ) : ShrinkItEvent
}

/** Whether the preview plays the whole song or only what will be exported. */
enum class PreviewMode { FULL, SELECTION }

sealed interface ExportState {
    data object Idle : ExportState

    data class Exporting(
        val progress: Int,
    ) : ExportState

    data class Saved(
        val uri: Uri,
        val name: String,
    ) : ExportState
}

data class TrimEditorUiState(
    val clip: AudioClip? = null,
    val notFound: Boolean = false,
    val selection: TrimSelection = TrimSelection(0),
    val selectedIndex: Int = -1,
    /** Normalised peaks, or null while unavailable. Partially filled while decoding. */
    val waveform: FloatArray? = null,
    val isPlaying: Boolean = false,
    /** Playhead in SOURCE time, whatever the mode. */
    val positionMs: Long = 0,
    val mode: PreviewMode = PreviewMode.FULL,
    val softFade: Boolean = true,
    val export: ExportState = ExportState.Idle,
)

/**
 * The Shrink-it editor: pick portions of one song, hear them, and save them as one clip.
 *
 * Preview uses a player private to this screen rather than the app's playback service, so trying out
 * cuts neither replaces the user's queue nor counts as listening in their stats. It requests audio
 * focus like any player, which pauses the main player while a preview runs.
 *
 * The selection preview queues one clipped [MediaItem] per segment — the same clipping the exporter
 * applies — so what is heard is what gets saved (minus the short fades at the joins).
 *
 * `TooManyFunctions` is suppressed deliberately: there is one public function per user action
 * (play, each kind of edit, save, set-as). Hiding them behind a single dispatch function would not
 * shorten that list, and the app's other screen ViewModels have the same shape.
 */
@Suppress("TooManyFunctions")
@HiltViewModel
class TrimEditorViewModel
    @Inject
    constructor(
        private val app: Application,
        private val savedStateHandle: SavedStateHandle,
        private val store: ClipStore,
        private val exporter: ClipExporter,
        private val waveforms: WaveformExtractor,
        private val soundSetter: SystemSoundSetter,
    ) : ViewModel() {
        private companion object {
            const val TAG = "TrimEditorViewModel"
            const val TICK_MS = 50L
            const val WAVEFORM_BUCKETS = 240
            const val INITIAL_SEGMENT_MS = 30_000L

            /** SavedStateHandle keys: the selection survives process death, not just rotation. */
            const val KEY_SEGMENTS = "trim_segments"
            const val KEY_CLEAN_SEGMENTS = "trim_clean_segments"

            /** Decoding is linear in length; past this a waveform costs more than it helps. */
            const val WAVEFORM_MAX_SOURCE_MS = 20 * 60_000L
        }

        private val audioId: Long = savedStateHandle.get<String>("audioId")?.toLongOrNull() ?: -1L

        private val _state = MutableStateFlow(TrimEditorUiState())
        val state: StateFlow<TrimEditorUiState> = _state.asStateFlow()

        private val _events = MutableSharedFlow<ShrinkItEvent>(extraBufferCapacity = 4)
        val events: SharedFlow<ShrinkItEvent> = _events.asSharedFlow()

        private val player: ExoPlayer =
            ExoPlayer
                .Builder(app)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                ).setHandleAudioBecomingNoisy(true)
                .build()

        private var tickJob: Job? = null
        private var exportJob: Job? = null
        private var pendingSlot: Pair<SoundSlot, Uri>? = null

        /**
         * The selection as it was when the editor opened or was last saved. Leaving with anything
         * different would throw the user's work away, so the screen asks first (see
         * [hasUnsavedEdits]).
         */
        private var cleanSegments: List<Segment> = emptyList()

        /** Segment being previewed on its own, or -1 when the queue holds the whole selection. */
        private var soloSegment = -1

        init {
            player.addListener(
                object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                        if (isPlaying) startTicker() else syncPosition()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) syncPosition()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "Preview failed", error)
                        _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_preview_failed)))
                    }
                },
            )
            viewModelScope.launch { load() }
            viewModelScope.launch {
                state.map { it.selection.segments }.distinctUntilChanged().collect { segments ->
                    if (segments.isNotEmpty()) savedStateHandle[KEY_SEGMENTS] = segments.flatten()
                }
            }
        }

        /** True when leaving now would lose parts the user has not saved. */
        fun hasUnsavedEdits(): Boolean = _state.value.selection.segments != cleanSegments

        private fun List<Segment>.flatten(): LongArray = flatMap { listOf(it.startMs, it.endMs) }.toLongArray()

        /** Segments restored from [key], or null when absent or no longer valid for [durationMs]. */
        private fun restoredSegments(
            key: String,
            durationMs: Long,
        ): List<Segment>? {
            val flat = savedStateHandle.get<LongArray>(key) ?: return null
            if (flat.isEmpty() || flat.size % 2 != 0) return null
            val segments = flat.toList().chunked(2).map { (start, end) -> Segment(start, end) }
            val valid =
                segments.all { it.startMs >= 0 && it.endMs <= durationMs && it.startMs < it.endMs } &&
                    segments.zipWithNext().all { (a, b) -> a.endMs <= b.startMs }
            return segments.takeIf { valid }
        }

        private suspend fun load() {
            val clip = store.findById(audioId)
            if (clip == null || clip.durationMs <= 0) {
                _state.update { it.copy(notFound = true) }
                return
            }
            val (initial, initialIndex) = TrimSelection(clip.durationMs).add(0, INITIAL_SEGMENT_MS)
            // After process death the user's parts come back exactly as they left them.
            val restored = restoredSegments(KEY_SEGMENTS, clip.durationMs)
            val selection = restored?.let { TrimSelection(clip.durationMs, it) } ?: initial
            val index = if (restored != null) 0 else initialIndex
            cleanSegments = restoredSegments(KEY_CLEAN_SEGMENTS, clip.durationMs) ?: initial.segments
            savedStateHandle[KEY_CLEAN_SEGMENTS] = cleanSegments.flatten()
            _state.update { it.copy(clip = clip, selection = selection, selectedIndex = index) }
            loadFull(startMs = 0, play = false)
            if (clip.durationMs <= WAVEFORM_MAX_SOURCE_MS) {
                waveforms.extract(clip.uri, clip.durationMs, WAVEFORM_BUCKETS).collect { peaks ->
                    _state.update { it.copy(waveform = peaks) }
                }
            }
        }

        // ---------------------------------------------------------------- playback

        fun togglePlay() {
            val s = _state.value
            when {
                player.isPlaying -> player.pause()
                s.mode == PreviewMode.SELECTION && player.playbackState == Player.STATE_ENDED ->
                    if (soloSegment >= 0) previewSegment(soloSegment) else previewSelection()
                player.playbackState == Player.STATE_ENDED -> loadFull(0, play = true)
                else -> player.play()
            }
        }

        fun pause() = player.pause()

        /** Plays everything that will be exported, back to back. */
        fun previewSelection() {
            val s = _state.value
            val clip = s.clip ?: return
            if (s.selection.isEmpty) return
            soloSegment = -1
            player.setMediaItems(s.selection.segments.map { clippedItem(clip.uri, it) })
            player.prepare()
            player.play()
            _state.update {
                it.copy(
                    mode = PreviewMode.SELECTION,
                    positionMs =
                        s.selection.segments
                            .first()
                            .startMs,
                )
            }
        }

        /** Plays one segment only. */
        fun previewSegment(index: Int) {
            val s = _state.value
            val clip = s.clip ?: return
            val seg = s.selection.segments.getOrNull(index) ?: return
            soloSegment = index
            player.setMediaItems(listOf(clippedItem(clip.uri, seg)))
            player.prepare()
            player.play()
            _state.update { it.copy(mode = PreviewMode.SELECTION, selectedIndex = index, positionMs = seg.startMs) }
        }

        /** Moves the playhead to [ms] of the song, switching back to whole-song playback if needed. */
        fun seekTo(ms: Long) {
            val s = _state.value
            val target = ms.coerceIn(0, s.selection.durationMs)
            if (s.mode == PreviewMode.FULL && player.playbackState != Player.STATE_ENDED) {
                player.seekTo(target)
                _state.update { it.copy(positionMs = target) }
            } else {
                loadFull(target, play = player.isPlaying)
            }
        }

        private fun loadFull(
            startMs: Long,
            play: Boolean,
        ) {
            val clip = _state.value.clip ?: return
            player.setMediaItem(MediaItem.fromUri(clip.uri), startMs)
            player.prepare()
            player.playWhenReady = play
            _state.update { it.copy(mode = PreviewMode.FULL, positionMs = startMs) }
        }

        private fun clippedItem(
            uri: Uri,
            seg: Segment,
        ): MediaItem =
            MediaItem
                .Builder()
                .setUri(uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration
                        .Builder()
                        .setStartPositionMs(seg.startMs)
                        .setEndPositionMs(seg.endMs)
                        .build(),
                ).build()

        private fun startTicker() {
            tickJob?.cancel()
            tickJob =
                viewModelScope.launch {
                    while (isActive && player.isPlaying) {
                        syncPosition()
                        delay(TICK_MS)
                    }
                }
        }

        private fun syncPosition() {
            val s = _state.value
            val pos =
                when (s.mode) {
                    PreviewMode.FULL -> player.currentPosition
                    PreviewMode.SELECTION -> {
                        val index = if (soloSegment >= 0) soloSegment else player.currentMediaItemIndex
                        s.selection.sourcePositionOf(index, player.currentPosition) ?: s.positionMs
                    }
                }
            _state.update { it.copy(positionMs = pos) }
        }

        // ---------------------------------------------------------------- editing

        fun select(index: Int) = _state.update { it.copy(selectedIndex = index) }

        /** Adds a segment at the playhead, or at the end of the last one when the playhead is inside a segment. */
        fun addSegment() =
            edit { s ->
                val at =
                    if (s.selection.indexAt(s.positionMs) >= 0) {
                        s.selection.segments
                            .last()
                            .endMs
                    } else {
                        s.positionMs
                    }
                val (sel, index) = s.selection.add(at)
                if (index < 0) {
                    _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_no_room)))
                    s
                } else {
                    s.copy(selection = sel, selectedIndex = index)
                }
            }

        fun removeSegment(index: Int) =
            edit { s ->
                val sel = s.selection.remove(index)
                s.copy(selection = sel, selectedIndex = (index - 1).coerceAtLeast(if (sel.isEmpty) -1 else 0))
            }

        fun moveStart(
            index: Int,
            ms: Long,
        ) = edit { it.copy(selection = it.selection.moveStart(index, ms), selectedIndex = index) }

        fun moveEnd(
            index: Int,
            ms: Long,
        ) = edit { it.copy(selection = it.selection.moveEnd(index, ms), selectedIndex = index) }

        fun shift(
            index: Int,
            deltaMs: Long,
        ) = edit { it.copy(selection = it.selection.shift(index, deltaMs), selectedIndex = index) }

        fun nudgeStart(deltaMs: Long) = withSelected { i, seg -> moveStart(i, seg.startMs + deltaMs) }

        fun nudgeEnd(deltaMs: Long) = withSelected { i, seg -> moveEnd(i, seg.endMs + deltaMs) }

        fun startAtPlayhead() = withSelected { i, _ -> moveStart(i, _state.value.positionMs) }

        fun endAtPlayhead() = withSelected { i, _ -> moveEnd(i, _state.value.positionMs) }

        fun setSoftFade(enabled: Boolean) = _state.update { it.copy(softFade = enabled) }

        private inline fun withSelected(block: (Int, Segment) -> Unit) {
            val s = _state.value
            val seg = s.selection.segments.getOrNull(s.selectedIndex) ?: return
            block(s.selectedIndex, seg)
        }

        /**
         * Applies an edit. A selection preview in progress is stopped first: its queue was built from
         * the old segments, so it would keep playing audio that is no longer selected.
         */
        private inline fun edit(transform: (TrimEditorUiState) -> TrimEditorUiState) {
            if (_state.value.mode == PreviewMode.SELECTION) loadFull(_state.value.positionMs, play = false)
            _state.update(transform)
        }

        // ---------------------------------------------------------------- export

        fun suggestedName(): String =
            ClipFileNames.suggest(
                _state.value.clip
                    ?.title
                    .orEmpty(),
            )

        fun save(
            name: String,
            thenSetAs: SoundSlot?,
        ) {
            val s = _state.value
            val clip = s.clip ?: return
            if (s.selection.isEmpty || s.export is ExportState.Exporting) return
            player.pause()
            val baseName = ClipFileNames.sanitize(name)
            exportJob =
                viewModelScope.launch {
                    _state.update { it.copy(export = ExportState.Exporting(0)) }
                    try {
                        val file =
                            exporter.export(clip.uri, s.selection, ClipExporter.Options(softFade = s.softFade)) { p ->
                                _state.update { st ->
                                    if (st.export is ExportState.Exporting) {
                                        st.copy(
                                            export = ExportState.Exporting(p),
                                        )
                                    } else {
                                        st
                                    }
                                }
                            }
                        // Once the export exists, publishing it must finish: a cancel landing here
                        // would otherwise leave a saved clip behind a "cancelled" screen, and a retry
                        // would create a duplicate.
                        val uri = withContext(NonCancellable) { store.save(file, baseName, title = baseName) }
                        cleanSegments = s.selection.segments
                        savedStateHandle[KEY_CLEAN_SEGMENTS] = cleanSegments.flatten()
                        _state.update { it.copy(export = ExportState.Saved(uri, ClipFileNames.displayName(baseName))) }
                        if (thenSetAs != null) setAs(thenSetAs, uri)
                    } catch (e: CancellationException) {
                        _state.update { it.copy(export = ExportState.Idle) }
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Save failed", e)
                        _state.update { it.copy(export = ExportState.Idle) }
                        _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_save_failed)))
                    }
                }
        }

        fun cancelExport() {
            exportJob?.cancel()
            exportJob = null
            _state.update { it.copy(export = ExportState.Idle) }
        }

        fun dismissSaved() = _state.update { it.copy(export = ExportState.Idle) }

        // ---------------------------------------------------------------- system sound

        fun setAs(
            slot: SoundSlot,
            uri: Uri,
        ) {
            if (!soundSetter.canWrite()) {
                pendingSlot = slot to uri
                _events.tryEmit(ShrinkItEvent.RequestWriteSettings(soundSetter.permissionIntent()))
                return
            }
            val ok = soundSetter.set(slot, uri)
            val msg = if (ok) R.string.shrinkit_set_as_done else R.string.shrinkit_set_as_failed
            _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(msg, app.getString(slot.labelRes))))
        }

        /** The user came back from the settings screen; finish the assignment if they allowed it. */
        fun onWriteSettingsReturned() {
            val (slot, uri) = pendingSlot ?: return
            pendingSlot = null
            if (soundSetter.canWrite()) {
                setAs(slot, uri)
            } else {
                _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_write_settings_denied)))
            }
        }

        override fun onCleared() {
            tickJob?.cancel()
            player.release()
        }
    }
