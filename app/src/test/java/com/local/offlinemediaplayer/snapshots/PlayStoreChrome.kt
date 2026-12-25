package com.local.offlinemediaplayer.snapshots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.offlinemediaplayer.ui.theme.AppThemeConfig
import com.local.offlinemediaplayer.ui.theme.OfflineMediaPlayerTheme

internal val AmberBrand = Color(0xFFFF5500)
internal val CyanBrand = Color(0xFF00E5FF)
internal val EmeraldBrand = Color(0xFF22C55E)
internal val VioletBrand = Color(0xFF9B5CF6)

internal val AmberThemeConfig =
    AppThemeConfig(
        id = "orange",
        primaryColor = AmberBrand,
        subtitle = "OFFLINE MEDIA STUDIO",
        curatedTitle = "Curated Selections",
    )

internal val CyanThemeConfig =
    AppThemeConfig(
        id = "blue",
        primaryColor = CyanBrand,
        subtitle = "DIGITAL WAVES EDITION",
        curatedTitle = "Midnight Waves",
    )

internal val EmeraldThemeConfig =
    AppThemeConfig(
        id = "green",
        primaryColor = EmeraldBrand,
        subtitle = "ECO FREQUENCY EDITION",
        curatedTitle = "Organic Flow",
    )

internal enum class ArtPreset {
    NEON_SUNSET,
    ALPINE_AURORA,
    CYBER_PRISM,
    EMERALD_MIST,
    SOLAR_WAVES,
    VELVET_DUSK,
}

@Composable
internal fun PlayStorePhoneCard(
    badge: String,
    headlineLine1: String,
    headlineLine2: String,
    subtitle: String,
    accent: Color,
    themeConfig: AppThemeConfig = AmberThemeConfig,
    darkTheme: Boolean = true,
    screenContent: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(360.dp, 640.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0A0A10), Color(0xFF13131E), Color(0xFF0D0D15)),
                    ),
                ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.24f),
                        radius = size.width * 0.72f,
                    ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.5f, size.height * 0.24f),
            )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(VioletBrand.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.85f),
                        radius = size.width * 0.55f,
                    ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.85f),
            )
        }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = 18.dp, start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MarketingPill(badge = badge, accent = accent)
            Spacer(Modifier.height(8.dp))
            Text(
                text = headlineLine1,
                color = Color(0xFFF8F8FC),
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
                lineHeight = 24.sp,
            )
            Text(
                text = headlineLine2,
                color = accent,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
                lineHeight = 24.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = subtitle,
                color = Color(0xFFB4B4C8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp,
            )
            Spacer(Modifier.height(12.dp))

            PhoneDeviceBezel(
                accent = accent,
                themeConfig = themeConfig,
                darkTheme = darkTheme,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                screenContent = screenContent,
            )
        }
    }
}

@Composable
internal fun PlayStoreTabletCard(
    badge: String,
    headline: String,
    subtitle: String,
    accent: Color,
    themeConfig: AppThemeConfig = AmberThemeConfig,
    screenContent: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(960.dp, 600.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0A0A10), Color(0xFF141422), Color(0xFF0C0C14)),
                    ),
                ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.2f),
                        radius = size.width * 0.45f,
                    ),
                radius = size.width * 0.45f,
                center = Offset(size.width * 0.5f, size.height * 0.2f),
            )
        }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MarketingPill(badge = badge, accent = accent)
                Text(
                    text = headline,
                    color = Color(0xFFF8F8FC),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                color = Color(0xFFB4B4C8),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(14.dp))

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF222230))
                        .border(1.5.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(24.dp))
                        .padding(6.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(Color.Black)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(16.dp)),
            ) {
                OfflineMediaPlayerTheme(currentThemeConfig = themeConfig, darkTheme = true) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                    ) {
                        DemoStatusBar(darkIcons = false)
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            screenContent()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MarketingPill(
    badge: String,
    accent: Color,
) {
    Row(
        modifier =
            Modifier
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent),
        )
        Text(
            text = badge,
            color = accent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
        )
    }
}

@Composable
private fun PhoneDeviceBezel(
    accent: Color,
    themeConfig: AppThemeConfig,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    screenContent: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF343448), Color(0xFF1F1F2B)),
                    ),
                ).border(1.5.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(28.dp))
                .padding(4.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF07070A))
                .padding(3.dp)
                .clip(RoundedCornerShape(21.dp)),
    ) {
        OfflineMediaPlayerTheme(currentThemeConfig = themeConfig, darkTheme = darkTheme) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
            ) {
                DemoStatusBar(darkIcons = !darkTheme)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    screenContent()
                }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .width(84.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.28f)),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DemoStatusBar(darkIcons: Boolean) {
    val fg = if (darkIcons) Color(0xFF16161F) else Color(0xFFEAEAF2)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "9:41",
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            modifier =
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0E)),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = fg.copy(alpha = 0.85f),
                modifier = Modifier.size(10.dp),
            )
            Text(
                text = "100%",
                color = fg.copy(alpha = 0.85f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.Default.BatteryFull,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
internal fun DemoBottomNav(selectedTab: Int) {
    val labels = listOf("Videos", "Music", "Images", "Me")
    val filled = listOf(Icons.Filled.PlayArrow, Icons.Filled.MusicNote, Icons.Filled.Image, Icons.Filled.Analytics)
    val outlined =
        listOf(
            Icons.Outlined.PlayArrow,
            Icons.Outlined.MusicNote,
            Icons.Outlined.Image,
            Icons.Outlined.Analytics,
        )
    val primary = MaterialTheme.colorScheme.primary
    NavigationBar(
        modifier = Modifier.height(54.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedTab
            NavigationBarItem(
                selected = selected,
                onClick = {},
                icon = {
                    Icon(
                        imageVector = if (selected) filled[idx] else outlined[idx],
                        contentDescription = label,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold) },
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        selectedTextColor = primary,
                        indicatorColor = primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
        }
    }
}

@Composable
internal fun DemoNavRail(selectedTab: Int) {
    val labels = listOf("Videos", "Music", "Images", "Me")
    val filled = listOf(Icons.Filled.PlayArrow, Icons.Filled.MusicNote, Icons.Filled.Image, Icons.Filled.Analytics)
    val outlined =
        listOf(
            Icons.Outlined.PlayArrow,
            Icons.Outlined.MusicNote,
            Icons.Outlined.Image,
            Icons.Outlined.Analytics,
        )
    val primary = MaterialTheme.colorScheme.primary
    NavigationRail(
        modifier = Modifier.fillMaxHeight().width(72.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("F", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            Text("B", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = primary)
        }
        Spacer(Modifier.height(18.dp))
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedTab
            NavigationRailItem(
                selected = selected,
                onClick = {},
                icon = {
                    Icon(
                        imageVector = if (selected) filled[idx] else outlined[idx],
                        contentDescription = label,
                        modifier = Modifier.size(20.dp),
                    )
                },
                label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                colors =
                    NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        selectedTextColor = primary,
                        indicatorColor = primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
        }
    }
}

@Composable
internal fun ProceduralArtwork(
    preset: ArtPreset,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
) {
    val palette =
        when (preset) {
            ArtPreset.NEON_SUNSET -> listOf(Color(0xFF1E0B36), Color(0xFF8C1D6B), Color(0xFFFF5500))
            ArtPreset.ALPINE_AURORA -> listOf(Color(0xFF071324), Color(0xFF0E4B68), Color(0xFF1EE3CF))
            ArtPreset.CYBER_PRISM -> listOf(Color(0xFF0E1026), Color(0xFF3A1D7A), Color(0xFF00E5FF))
            ArtPreset.EMERALD_MIST -> listOf(Color(0xFF081F1A), Color(0xFF115E46), Color(0xFF22C55E))
            ArtPreset.SOLAR_WAVES -> listOf(Color(0xFF231108), Color(0xFFB43E0E), Color(0xFFFFB800))
            ArtPreset.VELVET_DUSK -> listOf(Color(0xFF1A0F2E), Color(0xFF642891), Color(0xFFF472B6))
        }

    Canvas(
        modifier =
            modifier
                .clip(RoundedCornerShape(cornerRadius))
                .background(Brush.linearGradient(palette)),
    ) {
        val w = size.width
        val h = size.height
        // Glowing sun / orb
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors =
                        listOf(
                            Color.White.copy(alpha = 0.85f),
                            palette.last().copy(alpha = 0.45f),
                            Color.Transparent,
                        ),
                    center = Offset(w * 0.52f, h * 0.40f),
                    radius = w * 0.36f,
                ),
            radius = w * 0.36f,
            center = Offset(w * 0.52f, h * 0.40f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.24f),
            radius = w * 0.21f,
            center = Offset(w * 0.52f, h * 0.40f),
            style = Stroke(width = 2f),
        )
        // Layered geometric mountain / wave ridge
        val backMountain =
            Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.66f)
                lineTo(w * 0.28f, h * 0.48f)
                lineTo(w * 0.55f, h * 0.62f)
                lineTo(w * 0.82f, h * 0.44f)
                lineTo(w, h * 0.58f)
                lineTo(w, h)
                close()
            }
        drawPath(backMountain, color = Color(0xFF0B0B14).copy(alpha = 0.50f))

        val frontRidge =
            Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.78f)
                lineTo(w * 0.38f, h * 0.58f)
                lineTo(w * 0.68f, h * 0.74f)
                lineTo(w, h * 0.63f)
                lineTo(w, h)
                close()
            }
        drawPath(frontRidge, color = Color(0xFF08080F).copy(alpha = 0.78f))

        // Subtle horizon grid bars
        for (i in 1..3) {
            val y = h * (0.76f + i * 0.06f)
            drawRect(
                color = palette.last().copy(alpha = 0.22f),
                topLeft = Offset(0f, y),
                size = Size(w, 1.5f),
            )
        }
    }
}
