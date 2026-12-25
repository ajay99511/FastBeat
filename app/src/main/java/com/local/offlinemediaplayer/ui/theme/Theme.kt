
package com.local.offlinemediaplayer.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// --- Theme Configuration Data Class ---
data class AppThemeConfig(
    val id: String,
    val primaryColor: Color,
    val subtitle: String,
    val curatedTitle: String,
)

// --- Default Theme (Fallback) ---
val DefaultTheme =
    AppThemeConfig(
        id = "orange",
        primaryColor = Color(0xFFFF5500),
        // Mirrors the "orange" entry in ThemeViewModel; only seen if no theme config is supplied.
        subtitle = "AMBER HORIZON",
        curatedTitle = "Jump Back In",
    )

// --- CompositionLocal Provider ---
val LocalAppTheme = staticCompositionLocalOf { DefaultTheme }

private val DarkColorScheme =
    darkColorScheme(
        primary = Purple80,
        secondary = PurpleGrey80,
        tertiary = Pink80,
    )

private val LightColorScheme =
    lightColorScheme(
        primary = Purple40,
        secondary = PurpleGrey40,
        tertiary = Pink40,
    )

@Composable
fun OfflineMediaPlayerTheme(
    currentThemeConfig: AppThemeConfig? = null,
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    // 1. Determine active config (default to fallback if null). In light mode the bright brand
    //    accent is darkened just enough to be legible as text on light surfaces (see
    //    AccentContrast); dark mode uses it as-is. The adjusted colour is what LocalAppTheme
    //    provides too, so screens that read `LocalAppTheme.current.primaryColor` get it as well.
    val brandTheme = currentThemeConfig ?: DefaultTheme
    val accent =
        if (darkTheme) {
            brandTheme.primaryColor
        } else {
            AccentContrast.legibleOn(brandTheme.primaryColor, LightSurfaceContainerHigh)
        }
    val onAccent = AccentContrast.contentOn(accent)
    val activeTheme = brandTheme.copy(primaryColor = accent)

    // 2. Build ColorScheme based on Dark/Light mode
    val colorScheme =
        if (darkTheme) {
            darkColorScheme(
                primary = accent,
                onPrimary = onAccent,
                secondary = accent,
                onSecondary = onAccent,
                tertiary = Pink80,
                background = DarkSurfaceBase,
                surface = DarkSurfaceContainer,
                surfaceVariant = DarkSurfaceContainerHigh,
                surfaceContainer = DarkSurfaceContainerHigh,
                surfaceContainerLow = DarkSurfaceContainer,
                surfaceContainerHigh = DarkSurfaceContainerHighest,
                surfaceDim = DarkSurfaceDim,
                surfaceBright = DarkSurfaceBright,
                onBackground = DarkTextPrimary,
                onSurface = DarkTextPrimary,
                onSurfaceVariant = DarkTextSecondary,
                outline = DarkOutline,
                outlineVariant = DarkOutlineVariant,
                inverseSurface = LightSurfaceBase,
                inverseOnSurface = LightTextPrimary,
                primaryContainer = accent.copy(alpha = 0.12f),
                onPrimaryContainer = accent,
                error = Color(0xFFFF6B6B),
                onError = Color.White,
            )
        } else {
            lightColorScheme(
                primary = accent,
                onPrimary = onAccent,
                secondary = accent,
                onSecondary = onAccent,
                tertiary = Pink40,
                background = LightSurfaceBase,
                surface = LightSurfaceBright,
                surfaceVariant = LightSurfaceContainer,
                surfaceContainer = LightSurfaceContainerHigh,
                surfaceContainerLow = LightSurfaceContainer,
                surfaceContainerHigh = LightSurfaceContainerHighest,
                surfaceDim = LightSurfaceDim,
                surfaceBright = LightSurfaceBright,
                onBackground = LightTextPrimary,
                onSurface = LightTextPrimary,
                onSurfaceVariant = LightTextSecondary,
                outline = LightOutline,
                outlineVariant = LightOutlineVariant,
                inverseSurface = DarkSurfaceBase,
                inverseOnSurface = DarkTextPrimary,
                primaryContainer = accent.copy(alpha = 0.10f),
                onPrimaryContainer = accent,
                error = Color(0xFFDC3545),
                onError = Color.White,
            )
        }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            // If light theme, status bar icons should be dark
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    // 3. Wrap in CompositionLocalProvider
    CompositionLocalProvider(LocalAppTheme provides activeTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}

/**
 * A fixed decorative accent (a stat card's gold or green, say) as a colour that is still legible as
 * text or an icon on the current theme's surfaces. Unchanged on the dark theme; darkened just enough
 * on the light theme, where bright accents fall far below readable contrast. See [AccentContrast].
 */
@Composable
@ReadOnlyComposable
fun Color.legibleOnSurface(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background.luminance() > LIGHT_BACKGROUND_LUMINANCE) {
        AccentContrast.legibleOn(this, scheme.surfaceContainerHigh)
    } else {
        this
    }
}

private const val LIGHT_BACKGROUND_LUMINANCE = 0.5f

/**
 * The unfilled part of a track or meter: a seek bar's remainder, the waveform outside the selection.
 *
 * WCAG 1.4.11 needs 3:1 for parts of a control the user must see to operate it. The theme's
 * `surfaceVariant` used before measured 1.2:1 (dark) and 1.06:1 (light) against the background,
 * so the remaining length of a song was invisible. `onSurfaceVariant` at 65% measures 4.30:1 /
 * 3.37:1 on the background and 3.89:1 / 3.27:1 on `surfaceVariant` (UX audit M6). Guarded by
 * `ThemeContrastTest`.
 */
val ColorScheme.inactiveTrack: Color
    get() = onSurfaceVariant.copy(alpha = INACTIVE_TRACK_ALPHA)

internal const val INACTIVE_TRACK_ALPHA = 0.65f
