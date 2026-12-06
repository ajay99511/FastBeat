package com.local.offlinemediaplayer.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The guarantees the theme relies on. The brand colours are the curated themes from
 * `ThemeViewModel.themes`; if one is added there it belongs in [brands] here too.
 */
class AccentContrastTest {
    private val brands =
        mapOf(
            "orange" to Color(0xFFFF5500),
            "blue" to Color(0xFF00E5FF),
            "green" to Color(0xFF22C55E),
        )

    @Test
    fun `ratio matches the WCAG reference values`() {
        assertEquals(21f, AccentContrast.ratio(Color.Black, Color.White), 0.01f)
        assertEquals(1f, AccentContrast.ratio(Color.White, Color.White), 0.001f)
        // Symmetric.
        assertEquals(
            AccentContrast.ratio(Color(0xFFFF5500), Color.White),
            AccentContrast.ratio(Color.White, Color(0xFFFF5500)),
            0.0001f,
        )
    }

    @Test
    fun `the raw brand accents fail as text on the light surfaces - the reason this exists`() {
        brands.forEach { (name, c) ->
            assertTrue(name, AccentContrast.ratio(c, LightSurfaceContainerHigh) < AccentContrast.AA_TEXT)
        }
    }

    @Test
    fun `light-theme accent reaches AA on every light surface text sits on`() {
        brands.forEach { (name, c) ->
            val accent = AccentContrast.legibleOn(c, LightSurfaceContainerHigh)
            listOf(LightSurfaceBright, LightSurfaceBase, LightSurfaceContainer, LightSurfaceContainerHigh).forEach {
                assertTrue("$name on $it", AccentContrast.ratio(accent, it) >= AccentContrast.AA_TEXT)
            }
        }
    }

    @Test
    fun `an accent that already passes is returned unchanged`() {
        val dark = Color(0xFF1A237E)
        assertEquals(dark, AccentContrast.legibleOn(dark, Color.White))
    }

    @Test
    fun `content on every accent fill reaches AA in both themes`() {
        brands.forEach { (name, c) ->
            val darkFill = c
            val lightFill = AccentContrast.legibleOn(c, LightSurfaceContainerHigh)
            listOf(darkFill, lightFill).forEach { fill ->
                val ink = AccentContrast.contentOn(fill)
                assertTrue("$name: $ink on $fill", AccentContrast.ratio(ink, fill) >= AccentContrast.AA_TEXT)
            }
        }
    }

    @Test
    fun `bright fills get dark ink - white on cyan was 1_5 to 1`() {
        assertEquals(LightTextPrimary, AccentContrast.contentOn(Color(0xFF00E5FF)))
        assertEquals(Color.White, AccentContrast.contentOn(Color(0xFF1A237E)))
    }
}
