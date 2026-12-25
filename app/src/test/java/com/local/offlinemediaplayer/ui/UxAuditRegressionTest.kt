package com.local.offlinemediaplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.local.offlinemediaplayer.ui.components.DeletePlaylistDialog
import com.local.offlinemediaplayer.ui.components.EmptyState
import com.local.offlinemediaplayer.ui.screens.onboarding.PermissionRequestScreen
import com.local.offlinemediaplayer.ui.theme.AccentContrast
import com.local.offlinemediaplayer.ui.theme.OfflineMediaPlayerTheme
import com.local.offlinemediaplayer.ui.theme.inactiveTrack
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression guards for the UX audit of 2026-12-24. Each test pins one finding so it cannot quietly
 * come back. Robolectric, so it runs in CI without an emulator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UxAuditRegressionTest {
    @get:Rule
    val compose = createComposeRule()

    // ------------------------------------------------------------------ M6: contrast of shared tokens

    private fun schemeFor(dark: Boolean): ColorScheme {
        lateinit var scheme: ColorScheme
        compose.setContent {
            OfflineMediaPlayerTheme(darkTheme = dark) { scheme = MaterialTheme.colorScheme }
        }
        compose.waitForIdle()
        return scheme
    }

    private fun ratio(
        fg: Color,
        bg: Color,
    ) = AccentContrast.ratio(fg.compositeOver(bg), bg)

    @Test
    fun darkTheme_textAndTrackTokensMeetWcagAa() = assertTokensPass(schemeFor(dark = true))

    @Test
    fun lightTheme_textAndTrackTokensMeetWcagAa() = assertTokensPass(schemeFor(dark = false))

    private fun assertTokensPass(scheme: ColorScheme) {
        // Secondary text (nav labels, header title, search placeholder, metadata): 4.5:1.
        for (bg in listOf(scheme.background, scheme.surface, scheme.surfaceVariant)) {
            val r = ratio(scheme.onSurfaceVariant, bg)
            assertTrue("onSurfaceVariant on $bg is $r, needs 4.5", r >= AccentContrast.AA_TEXT)
        }
        // Unfilled track of a seek bar / waveform: a control part the user must see, 3:1.
        for (bg in listOf(scheme.background, scheme.surfaceVariant)) {
            val r = ratio(scheme.inactiveTrack, bg)
            assertTrue("inactiveTrack on $bg is $r, needs 3.0", r >= 3f)
        }
    }

    // ------------------------------------------------------------------ M5: first screen at 200% text

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h480dp")
    fun permissionScreen_buttonIsReachableAtDoubleTextOnASmallPhone() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                OfflineMediaPlayerTheme { PermissionRequestScreen(onRequestPermission = {}) }
            }
        }
        compose.onNodeWithText("Continue").performScrollTo().assertIsDisplayed()
    }

    // ------------------------------------------------------------------ M2 / m5: empty states tell the truth

    @Test
    fun emptyState_whileLoading_saysItIsLookingNotThatNothingExists() {
        compose.setContent {
            OfflineMediaPlayerTheme {
                Box(Modifier.size(400.dp)) { EmptyState(message = "No music found", isLoading = true) }
            }
        }
        compose.onNodeWithText("Looking for your media…").assertIsDisplayed()
        compose.onNodeWithText("No music found").assertDoesNotExist()
    }

    @Test
    fun emptyState_withASearch_namesTheQuery() {
        compose.setContent {
            OfflineMediaPlayerTheme {
                Box(Modifier.size(400.dp)) { EmptyState(message = "No music found", searchQuery = "abba") }
            }
        }
        compose.onNodeWithText("No results for “abba”").assertIsDisplayed()
    }

    // ------------------------------------------------------------------ M1: playlist delete copy

    @Test
    fun deletePlaylistDialog_saysTheFilesStay_andNeverMentionsDeletingFiles() {
        compose.setContent {
            OfflineMediaPlayerTheme { DeletePlaylistDialog(playlistName = "Road trip", onConfirm = {}, onDismiss = {}) }
        }
        compose.onNodeWithText("The files in it stay on your device", substring = true).assertIsDisplayed()
        compose.onNodeWithText("permanently delete", substring = true).assertDoesNotExist()
    }
}
