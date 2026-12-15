package com.local.offlinemediaplayer.snapshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Generates Play Store marketing & UI screenshots using 100% synthetic, copyright-safe data into
 * the root `snapshots/` directory.
 *
 * Uses Robolectric's native graphics renderer (`GraphicsMode.Mode.NATIVE`) so Compose gradients,
 * rounded clips, Canvas waveforms, and charts render identically to Android Skia.
 *
 * Skips automatically during CI runs (or once all 11 PNGs exist unless `snapshots/.regenerate` is
 * present) so regular `testDebugUnitTest` runs incur zero disk overhead.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlayStoreSnapshotGeneratorTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun snapshotsDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val repoRoot = if (cwd.name == "app") cwd.parentFile else cwd
        return File(repoRoot, "snapshots").apply { mkdirs() }
    }

    private fun shouldGenerate(fileName: String): Boolean {
        if (System.getenv("CI") == "true") return false
        val dir = snapshotsDir()
        return File(dir, ".regenerate").exists() || !File(dir, fileName).exists()
    }

    @Test
    @Config(qualifiers = "w512dp-h250dp-xhdpi")
    fun generateFeatureGraphic() {
        val fileName = "00_feature_graphic_1024x500.png"
        assumeTrue(shouldGenerate(fileName))
        renderBatch(
            slides = listOf(fileName to { FeatureGraphicBanner() }),
            expectedWidth = 1024,
            expectedHeight = 500,
        )
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun generatePhoneSlides01To04() {
        val slides: List<Pair<String, @Composable () -> Unit>> =
            listOf(
                "01_phone_hero_audio_player.png" to { Slide01HeroAudioPlayer() },
                "02_phone_cinema_video_player.png" to { Slide02CinemaVideoPlayer() },
                "03_phone_shrinkit_waveform_trimmer.png" to { Slide03ShrinkItWaveformTrimmer() },
                "04_phone_studio_equalizer_fx.png" to { Slide04StudioEqualizer() },
            )
        assumeTrue(slides.any { (name, _) -> shouldGenerate(name) })
        renderBatch(slides, expectedWidth = 1080, expectedHeight = 1920)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    fun generatePhoneSlides05To08() {
        val slides: List<Pair<String, @Composable () -> Unit>> =
            listOf(
                "05_phone_private_analytics_me.png" to { Slide05PrivateAnalytics() },
                "06_phone_smart_library_playlists.png" to { Slide06SmartLibrary() },
                "07_phone_offline_image_gallery.png" to { Slide07OfflineImageGallery() },
                "08_phone_curated_themes_modes.png" to { Slide08CuratedThemes() },
            )
        assumeTrue(slides.any { (name, _) -> shouldGenerate(name) })
        renderBatch(slides, expectedWidth = 1080, expectedHeight = 1920)
    }

    @Test
    @Config(qualifiers = "w960dp-h600dp-xhdpi")
    fun generateTabletSlides09To10() {
        val slides: List<Pair<String, @Composable () -> Unit>> =
            listOf(
                "09_tablet_two_pane_cinema_player.png" to { Slide09TabletTwoPaneVideo() },
                "10_tablet_analytics_audio_command_center.png" to { Slide10TabletAnalyticsStudio() },
            )
        assumeTrue(slides.any { (name, _) -> shouldGenerate(name) })
        renderBatch(slides, expectedWidth = 1920, expectedHeight = 1200)
    }

    private fun renderBatch(
        slides: List<Pair<String, @Composable () -> Unit>>,
        expectedWidth: Int,
        expectedHeight: Int,
    ) {
        composeRule.activityRule.scenario.onActivity { activity ->
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        }
        val stateHolder = androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)>({})
        composeRule.setContent {
            stateHolder.value.invoke()
        }

        slides.forEach { (fileName, content) ->
            composeRule.runOnIdle {
                stateHolder.value = content
            }
            composeRule.mainClock.advanceTimeBy(1500L)
            composeRule.waitForIdle()
            saveRootBitmap(composeRule, fileName, expectedWidth, expectedHeight)
        }
    }

    private fun saveRootBitmap(
        rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>,
        fileName: String,
        expectedWidth: Int,
        expectedHeight: Int,
    ) {
        val bitmap = Bitmap.createBitmap(expectedWidth, expectedHeight, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread {
            val contentView = rule.activity.findViewById<ViewGroup>(android.R.id.content)
            contentView.measure(
                View.MeasureSpec.makeMeasureSpec(expectedWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(expectedHeight, View.MeasureSpec.EXACTLY),
            )
            contentView.layout(0, 0, expectedWidth, expectedHeight)
            contentView.draw(Canvas(bitmap))
        }
        val outFile = File(snapshotsDir(), fileName)
        outFile.outputStream().use { stream ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        assertEquals(expectedWidth, bitmap.width)
        assertEquals(expectedHeight, bitmap.height)
        assertTrue("Generated snapshot is empty: ${outFile.absolutePath}", outFile.length() > 1024L)
    }
}
