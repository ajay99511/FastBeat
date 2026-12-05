package com.local.offlinemediaplayer.viewmodel

import android.app.Application
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.model.UserMessage
import com.local.offlinemediaplayer.shrinkit.AudioClip
import com.local.offlinemediaplayer.shrinkit.ClipFilter
import com.local.offlinemediaplayer.shrinkit.ClipStore
import com.local.offlinemediaplayer.shrinkit.SoundSlot
import com.local.offlinemediaplayer.shrinkit.SystemSoundSetter
import com.local.offlinemediaplayer.shrinkit.filtered
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Shrink-it tab's list: every audio file on the device, filterable into ringtones (under a
 * minute) and songs, plus the clips made here. Each row can be opened in the editor, set as a system
 * sound, or — for clips this app made — deleted.
 */
@HiltViewModel
class ShrinkItViewModel
    @Inject
    constructor(
        private val app: Application,
        private val store: ClipStore,
        private val soundSetter: SystemSoundSetter,
    ) : ViewModel() {
        private companion object {
            /** Survives a rotation without re-filtering; same idiom as the rest of the app's flows. */
            const val STOP_TIMEOUT_MS = 5_000L
        }

        private val all = MutableStateFlow<List<AudioClip>>(emptyList())

        private val _filter = MutableStateFlow(ClipFilter.ALL)
        val filter: StateFlow<ClipFilter> = _filter.asStateFlow()

        private val _query = MutableStateFlow("")
        val query: StateFlow<String> = _query.asStateFlow()

        private val _isLoading = MutableStateFlow(true)
        val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

        val clips: StateFlow<List<AudioClip>> =
            combine(all, _filter, _query) { list, f, q -> list.filtered(f, q) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

        /** Count per filter, for the chip labels. */
        val counts: StateFlow<Map<ClipFilter, Int>> =
            combine(all, _query) { list, q -> ClipFilter.entries.associateWith { list.filtered(it, q).size } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

        private val _events = MutableSharedFlow<ShrinkItEvent>(extraBufferCapacity = 4)
        val events: SharedFlow<ShrinkItEvent> = _events.asSharedFlow()

        private var pendingSlot: Pair<SoundSlot, Uri>? = null
        private var pendingDeleteId: Long? = null

        fun refresh() {
            viewModelScope.launch {
                _isLoading.value = true
                all.value = store.queryAll()
                _isLoading.value = false
            }
        }

        fun setFilter(filter: ClipFilter) {
            _filter.value = filter
        }

        fun setQuery(query: String) {
            _query.value = query
        }

        fun setAs(
            slot: SoundSlot,
            clip: AudioClip,
        ) {
            if (!soundSetter.canWrite()) {
                pendingSlot = slot to clip.uri
                _events.tryEmit(ShrinkItEvent.RequestWriteSettings(soundSetter.permissionIntent()))
                return
            }
            val ok = soundSetter.set(slot, clip.uri)
            val msg = if (ok) R.string.shrinkit_set_as_done else R.string.shrinkit_set_as_failed
            _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(msg, app.getString(slot.labelRes))))
        }

        fun onWriteSettingsReturned() {
            val (slot, uri) = pendingSlot ?: return
            pendingSlot = null
            if (!soundSetter.canWrite()) {
                _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_write_settings_denied)))
                return
            }
            val ok = soundSetter.set(slot, uri)
            val msg = if (ok) R.string.shrinkit_set_as_done else R.string.shrinkit_set_as_failed
            _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(msg, app.getString(slot.labelRes))))
        }

        /**
         * Deletes a clip made here. A clip saved by this install is deleted directly; after a
         * reinstall Android no longer counts it as ours, so on Android 11+ the system consent dialog
         * is shown instead. Only clips in our folder are offered for deletion at all: deleting the
         * user's music is the library's job, with its own confirmation and trash handling.
         */
        fun delete(clip: AudioClip) {
            if (!clip.isMadeHere) return
            viewModelScope.launch {
                if (store.deleteOwned(clip.uri)) {
                    removeLocally(clip.id)
                    _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_deleted)))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pendingDeleteId = clip.id
                    val request = MediaStore.createDeleteRequest(app.contentResolver, listOf(clip.uri))
                    _events.tryEmit(ShrinkItEvent.DeleteConsent(request.intentSender))
                } else {
                    _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_delete_failed)))
                }
            }
        }

        fun onDeleteConsent(granted: Boolean) {
            val id = pendingDeleteId ?: return
            pendingDeleteId = null
            if (granted) {
                removeLocally(id)
                _events.tryEmit(ShrinkItEvent.Message(UserMessage.of(R.string.shrinkit_deleted)))
            }
        }

        private fun removeLocally(id: Long) = all.update { list -> list.filterNot { it.id == id } }
    }
