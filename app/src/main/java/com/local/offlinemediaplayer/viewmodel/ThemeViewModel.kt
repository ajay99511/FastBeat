package com.local.offlinemediaplayer.viewmodel

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.local.offlinemediaplayer.data.AppPreferencesManager
import com.local.offlinemediaplayer.ui.theme.AppThemeConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel
    @Inject
    constructor(
        private val appPrefs: AppPreferencesManager,
    ) : ViewModel() {
        val themes =
            mapOf(
                "blue" to AppThemeConfig("blue", Color(0xFF00E5FF), "DIGITAL WAVES", "Quick Mix"),
                "green" to AppThemeConfig("green", Color(0xFF22C55E), "ECO FREQUENCY", "Fresh Finds"),
                "orange" to AppThemeConfig("orange", Color(0xFFFF5500), "AMBER HORIZON", "Jump Back In"),
            )

        private val defaultTheme = themes.getValue(AppPreferencesManager.DEFAULT_THEME_ID)

        private val _isDarkTheme = MutableStateFlow(true)

        /** The stored dark/light choice; ignored while [themeMode] is [ThemeMode.System]. */
        val isDarkTheme = _isDarkTheme.asStateFlow()

        private val followSystemTheme = MutableStateFlow(false)

        /** What the user picked: follow the system, or always light / always dark. */
        val themeMode: StateFlow<ThemeMode> =
            combine(followSystemTheme, _isDarkTheme) { follow, dark ->
                when {
                    follow -> ThemeMode.System
                    dark -> ThemeMode.Dark
                    else -> ThemeMode.Light
                }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.Dark)

        private val _currentTheme = MutableStateFlow(defaultTheme)
        val currentTheme = _currentTheme.asStateFlow()

        /**
         * False until the stored theme has been read back.
         *
         * P5-C.3 moved these two values from SharedPreferences to DataStore, which cannot be read
         * synchronously, so the flows above start on the defaults and settle a few milliseconds
         * later. For a *theme* that difference is visible: a user on light mode would have seen the
         * app open dark and snap to light. `MainActivity` therefore withholds the first composition
         * until this turns true, which keeps the launch background on screen for those frames
         * exactly as it already is during activity start — no new dependency, and no flash.
         */
        private val _isLoaded = MutableStateFlow(false)
        val isLoaded = _isLoaded.asStateFlow()

        init {
            viewModelScope.launch {
                _isDarkTheme.value = appPrefs.getDarkTheme()
                followSystemTheme.value = appPrefs.getFollowSystemTheme()
                _currentTheme.value = themes[appPrefs.getThemeId()] ?: defaultTheme
                _isLoaded.value = true
            }
        }

        fun updateTheme(themeId: String) {
            _currentTheme.value = themes[themeId] ?: defaultTheme
            viewModelScope.launch { appPrefs.setThemeId(themeId) }
        }

        fun setThemeMode(mode: ThemeMode) {
            val follow = mode == ThemeMode.System
            followSystemTheme.value = follow
            viewModelScope.launch { appPrefs.setFollowSystemTheme(follow) }
            if (!follow) {
                val dark = mode == ThemeMode.Dark
                _isDarkTheme.value = dark
                viewModelScope.launch { appPrefs.setDarkTheme(dark) }
            }
        }
    }

/** The appearance setting on the Me tab. */
enum class ThemeMode { System, Light, Dark }
