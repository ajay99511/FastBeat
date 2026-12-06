package com.local.offlinemediaplayer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Contrast rules for the curated accent colours.
 *
 * The three brand accents (orange `FF5500`, cyan `00E5FF`, green `22C55E`) are bright by design:
 * they read well on the dark surfaces, but on the light theme's near-white surfaces cyan text is
 * about 1.5:1 and green about 2.3:1, both well under the WCAG AA minimum of 4.5:1 for body text.
 * Material 3 solves the same problem with a darker tone of the brand colour in light mode, and this
 * does the same thing without needing a tonal-palette library: darken just enough to pass, so the
 * accent stays recognisably the brand colour.
 *
 * Kept free of Android and Compose-runtime types so it is unit-tested directly.
 */
object AccentContrast {
    /** WCAG 2.x AA for normal-size text. */
    const val AA_TEXT = 4.5f

    private const val LUMINANCE_OFFSET = 0.05f
    private const val STEPS = 40

    /** WCAG contrast ratio between two opaque colours, 1..21. */
    fun ratio(
        a: Color,
        b: Color,
    ): Float {
        val la = a.luminance() + LUMINANCE_OFFSET
        val lb = b.luminance() + LUMINANCE_OFFSET
        return if (la > lb) la / lb else lb / la
    }

    /**
     * [accent] darkened toward [ink] in small steps until it reaches [minRatio] against
     * [background], or [accent] unchanged when it already does. Used for the light theme only.
     */
    fun legibleOn(
        accent: Color,
        background: Color,
        minRatio: Float = AA_TEXT,
        ink: Color = Color.Black,
    ): Color {
        if (ratio(accent, background) >= minRatio) return accent
        for (step in 1..STEPS) {
            val candidate = lerp(accent, ink, step.toFloat() / STEPS)
            if (ratio(candidate, background) >= minRatio) return candidate
        }
        return ink
    }

    /** Whichever of [light] and [dark] content reads better on [fill]. */
    fun contentOn(
        fill: Color,
        light: Color = Color.White,
        dark: Color = LightTextPrimary,
    ): Color = if (ratio(fill, dark) >= ratio(fill, light)) dark else light
}
