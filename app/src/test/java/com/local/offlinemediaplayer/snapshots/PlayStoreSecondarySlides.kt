package com.local.offlinemediaplayer.snapshots

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.offlinemediaplayer.domain.ActivityBucket
import com.local.offlinemediaplayer.domain.StatsRange
import com.local.offlinemediaplayer.model.MediaFile
import com.local.offlinemediaplayer.ui.components.MiniPlayerContent
import com.local.offlinemediaplayer.ui.screens.me.ActivityTrendsSection
import com.local.offlinemediaplayer.ui.screens.me.LibraryStatsSection
import com.local.offlinemediaplayer.ui.screens.me.ThemeSwitcherRow
import com.local.offlinemediaplayer.viewmodel.LibraryStats
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Slide 05 — Private On-Device Analytics ("Me" tab with real [ActivityTrendsSection]).
 */
@Composable
internal fun Slide05PrivateAnalytics() {
    val weekBuckets =
        listOf(
            ActivityBucket("MON", 52),
            ActivityBucket("TUE", 84),
            ActivityBucket("WED", 65),
            ActivityBucket("THU", 110),
            ActivityBucket("FRI", 95),
            ActivityBucket("SAT", 142),
            ActivityBucket("SUN", 118),
        )

    PlayStorePhoneCard(
        badge = "100% ON-DEVICE ANALYTICS",
        headlineLine1 = "Your Listening Insights",
        headlineLine2 = "Streaks & Trends, Privately",
        subtitle = "Daily habits, records & top tracks—zero cloud tracking",
        accent = EmeraldBrand,
        themeConfig = EmeraldThemeConfig,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CompactFastBeatTopBar(section = "ME", accent = EmeraldBrand)

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Streak + Today hero tiles
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CompactStatTile(
                        icon = Icons.Outlined.Today,
                        iconTint = EmeraldBrand,
                        label = "Today",
                        value = "2h 45m",
                        sub = "+24% vs last wk",
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatTile(
                        icon = Icons.Default.LocalFireDepartment,
                        iconTint = AmberBrand,
                        label = "Streak",
                        value = "18 Days",
                        sub = "Personal Best!",
                        modifier = Modifier.weight(1f),
                    )
                }

                // Real FastBeat ActivityTrendsSection bar chart!
                ActivityTrendsSection(
                    buckets = weekBuckets,
                    selectedRange = StatsRange.WEEK,
                    onRangeSelected = {},
                    primaryColor = EmeraldBrand,
                )

                // Current Obsession card
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProceduralArtwork(
                            preset = ArtPreset.EMERALD_MIST,
                            cornerRadius = 10.dp,
                            modifier = Modifier.size(38.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "CURRENT OBSESSION • 42 PLAYS",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldBrand,
                            )
                            Text("Midnight Drift — Lumina Collective", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            DemoBottomNav(selectedTab = 3)
        }
    }
}

@Composable
private fun CompactStatTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(label, fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(3.dp))
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(sub, fontSize = 8.5.sp, color = iconTint, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Slide 06 — Smart Library Organization (Decades, Smart Playlists, Track List & real [MiniPlayerContent]).
 */
@Composable
internal fun Slide06SmartLibrary() {
    val activeTrack =
        MediaFile(
            id = 10L,
            uri = Uri.EMPTY,
            title = "Neon Horizon",
            duration = 226_000L,
            isVideo = false,
            artist = "Kairo Vance",
        )
    val tracks =
        listOf(
            Triple("Neon Horizon", "Kairo Vance • 03:46", ArtPreset.NEON_SUNSET),
            Triple("Midnight Drift", "Lumina Collective • 04:12", ArtPreset.CYBER_PRISM),
            Triple("Solar Echoes", "Astra & The Waves • 03:28", ArtPreset.SOLAR_WAVES),
            Triple("Emerald Canopy", "Sylvan Pulse • 05:04", ArtPreset.EMERALD_MIST),
        )

    PlayStorePhoneCard(
        badge = "SMART LIBRARY & PLAYLISTS",
        headlineLine1 = "Every File, Organized",
        headlineLine2 = "Decades, Folders & Queues",
        subtitle = "Auto-playlists by language, decade & listening habits",
        accent = CyanBrand,
        themeConfig = CyanThemeConfig,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CompactFastBeatTopBar(section = "AUDIO", accent = CyanBrand)
            AudioTabsStrip()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmartDeckCard("Most Played", "84 tracks", CyanBrand, Modifier.weight(1f))
                SmartDeckCard("90s & 00s", "126 tracks", AmberBrand, Modifier.weight(1f))
                SmartDeckCard("Favorites", "62 tracks", VioletBrand, Modifier.weight(1f))
            }
            SmartLibraryTrackRows(tracks = tracks, modifier = Modifier.weight(1f))
            MiniPlayerContent(
                track = activeTrack,
                isPlaying = true,
                duration = 226_000L,
                positionFlow = MutableStateFlow(142_000L),
                hasPrevious = true,
                hasNext = true,
                onTap = {},
                onPlayPause = {},
                onPrevious = {},
                onNext = {},
            )
            DemoBottomNav(selectedTab = 1)
        }
    }
}

@Composable
private fun AudioTabsStrip() {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        listOf("TRACKS", "ALBUMS", "PLAYLISTS", "DECADES", "SHRINK-IT").forEachIndexed { idx, tab ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = tab,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (idx == 0) CyanBrand else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (idx == 0) {
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .background(CyanBrand, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartLibraryTrackRows(
    tracks: List<Triple<String, String, ArtPreset>>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tracks.forEachIndexed { index, (title, artist, preset) ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (index == 0) {
                                CyanBrand.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProceduralArtwork(
                    preset = preset,
                    cornerRadius = 8.dp,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (index == 0) CyanBrand else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(artist, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(
                    Icons.Default.MoreVert,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SmartDeckCard(
    title: String,
    count: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
                .padding(8.dp),
    ) {
        Text(title, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(count, fontSize = 8.sp, color = accent, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Slide 07 — Fast Offline Image & Animated GIF Gallery.
 */
@Composable
internal fun Slide07OfflineImageGallery() {
    val presets =
        listOf(
            ArtPreset.ALPINE_AURORA,
            ArtPreset.NEON_SUNSET,
            ArtPreset.EMERALD_MIST,
            ArtPreset.SOLAR_WAVES,
            ArtPreset.CYBER_PRISM,
            ArtPreset.VELVET_DUSK,
            ArtPreset.SOLAR_WAVES,
            ArtPreset.ALPINE_AURORA,
            ArtPreset.NEON_SUNSET,
            ArtPreset.VELVET_DUSK,
            ArtPreset.EMERALD_MIST,
            ArtPreset.CYBER_PRISM,
        )

    PlayStorePhoneCard(
        badge = "PHOTO & GIF GALLERY",
        headlineLine1 = "Instant Offline Gallery",
        headlineLine2 = "Folders, GIFs & Pinch-Zoom",
        subtitle = "Smooth photo grid, animated WebP/GIFs & safe system trash",
        accent = AmberBrand,
        themeConfig = AmberThemeConfig,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CompactFastBeatTopBar(section = "IMAGES", accent = AmberBrand)

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("All • 1,420", "Folders • 18", "Favorites", "GIFs").forEachIndexed { idx, chip ->
                    Box(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    if (idx == 0) AmberBrand else MaterialTheme.colorScheme.surface,
                                ).padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            chip,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx == 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (col in 0 until 3) {
                            val index = row * 3 + col
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                ProceduralArtwork(
                                    preset = presets[index],
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (index == 1 || index == 7) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text(
                                            text = "GIF",
                                            color = CyanBrand,
                                            fontSize = 7.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                }
                                if (index == 0 || index == 4 || index == 8) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        null,
                                        tint = AmberBrand,
                                        modifier =
                                            Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(5.dp)
                                                .size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            DemoBottomNav(selectedTab = 2)
        }
    }
}

/**
 * Slide 08 — Curated Neon Themes & Dark / Light Mode Contrast.
 */
@Composable
internal fun Slide08CuratedThemes() {
    PlayStorePhoneCard(
        badge = "PERSONALIZED THEMING",
        headlineLine1 = "3 Signature Neon Themes",
        headlineLine2 = "In Dark & Crisp Light Mode",
        subtitle = "Amber Horizon, Digital Waves & Eco Frequency palettes",
        accent = CyanBrand,
        themeConfig = CyanThemeConfig,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CompactFastBeatTopBar(section = "THEMES", accent = CyanBrand)

            // Real FastBeat ThemeSwitcherRow!
            ThemeSwitcherRow(activeThemeId = "blue", onThemeSelected = {})

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeShowcaseCard(
                    name = "Amber Horizon • Dark",
                    subtitle = "Warm high-energy studio contrast",
                    accent = AmberBrand,
                    icon = Icons.Filled.Bolt,
                    surfaceColor = Color(0xFF1C1C22),
                    textColor = Color(0xFFF0F0F5),
                )
                ThemeShowcaseCard(
                    name = "Digital Waves • Dark",
                    subtitle = "Electric cyan & deep obsidian",
                    accent = CyanBrand,
                    icon = Icons.Filled.Star,
                    surfaceColor = Color(0xFF1C1C22),
                    textColor = Color(0xFFF0F0F5),
                )
                ThemeShowcaseCard(
                    name = "Eco Frequency • Light Mode",
                    subtitle = "WCAG contrast-tuned daylight surface",
                    accent = Color(0xFF15803D),
                    icon = Icons.Filled.OpenWith,
                    surfaceColor = Color(0xFFF5F5FA),
                    textColor = Color(0xFF111118),
                )
            }

            DemoBottomNav(selectedTab = 3)
        }
    }
}

@Composable
private fun ThemeShowcaseCard(
    name: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    surfaceColor: Color,
    textColor: Color,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(surfaceColor)
                .border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = textColor.copy(alpha = 0.68f), fontSize = 8.5.sp)
            }
            Box(
                modifier =
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.PlayArrow, null, tint = accent, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.height(7.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f)),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.72f)
                        .height(4.dp)
                        .background(Brush.horizontalGradient(listOf(accent, VioletBrand))),
            )
        }
    }
}

/**
 * Slide 09 — Tablet Landscape (1920 × 1200 px): Adaptive Two-Pane Video & Folders.
 */
@Composable
internal fun Slide09TabletTwoPaneVideo() {
    val folders =
        listOf(
            Triple("4K Nature & Travel", "18 videos • 14.2 GB", ArtPreset.ALPINE_AURORA),
            Triple("Indie Short Films", "12 videos • 8.6 GB", ArtPreset.NEON_SUNSET),
            Triple("Music Concerts Live", "24 videos • 19.4 GB", ArtPreset.CYBER_PRISM),
            Triple("Cinematography Reels", "9 videos • 4.1 GB", ArtPreset.SOLAR_WAVES),
        )

    PlayStoreTabletCard(
        badge = "TABLET & FOLDABLE READY",
        headline = "Adaptive Two-Pane Video Experience",
        subtitle = "Browse video folders & Continue Watching alongside instant widescreen Media3 playback",
        accent = AmberBrand,
        themeConfig = AmberThemeConfig,
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            DemoNavRail(selectedTab = 0)
            TabletFoldersPane(folders = folders)
            TabletCinemaDetailPane(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TabletFoldersPane(folders: List<Triple<String, String, ArtPreset>>) {
    Column(
        modifier =
            Modifier
                .width(310.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fast", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Text("Beat", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = AmberBrand)
            Spacer(Modifier.width(10.dp))
            Text(
                "VIDEO FOLDERS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        folders.forEachIndexed { idx, (name, meta, preset) ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (idx == 0) AmberBrand.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        ).border(
                            width = if (idx == 0) 1.dp else 0.dp,
                            color = if (idx == 0) AmberBrand.copy(alpha = 0.5f) else Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                        ).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProceduralArtwork(preset = preset, cornerRadius = 10.dp, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text(meta, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Folder, null, tint = AmberBrand, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun TabletCinemaDetailPane(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp)),
        ) {
            ProceduralArtwork(
                preset = ArtPreset.ALPINE_AURORA,
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))),
                        ),
            )
            Row(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "NOW PLAYING • Alpine Aurora 4K HDR.mkv",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(14.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.58f)
                                .height(5.dp)
                                .background(AmberBrand),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("24:18 / 42:15 • Chapter 3: Summit Ridge", color = Color.White, fontSize = 10.5.sp)
                    Text(
                        text = "1.0x • Subtitles EN • PiP",
                        color = AmberBrand,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/**
 * Slide 10 — Tablet Landscape (1920 × 1200 px): Adaptive Audio & Private Analytics Command Center.
 */
@Composable
internal fun Slide10TabletAnalyticsStudio() {
    val weekBuckets =
        listOf(
            ActivityBucket("MON", 58),
            ActivityBucket("TUE", 92),
            ActivityBucket("WED", 74),
            ActivityBucket("THU", 120),
            ActivityBucket("FRI", 104),
            ActivityBucket("SAT", 150),
            ActivityBucket("SUN", 128),
        )
    val stats =
        LibraryStats(
            songCount = 1842,
            videoCount = 164,
            imageCount = 3210,
            playlistCount = 28,
            audioStorageBytes = 14_800_000_000L,
            videoStorageBytes = 42_500_000_000L,
            imageStorageBytes = 8_900_000_000L,
        )

    PlayStoreTabletCard(
        badge = "LARGE-SCREEN AUDIO & STATS",
        headline = "Big-Screen Music Studio & Private Analytics",
        subtitle = "Two-column adaptive Now Playing alongside live on-device listening trends & library totals",
        accent = CyanBrand,
        themeConfig = CyanThemeConfig,
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            DemoNavRail(selectedTab = 3)

            // Left column: Now Playing card
            Column(
                modifier =
                    Modifier
                        .width(330.dp)
                        .fillMaxHeight()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("NOW PLAYING • LOSSLESS", color = CyanBrand, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                ProceduralArtwork(
                    preset = ArtPreset.CYBER_PRISM,
                    cornerRadius = 18.dp,
                    modifier = Modifier.size(180.dp),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Midnight Drift", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Lumina Collective", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.65f)
                                .height(5.dp)
                                .background(Brush.horizontalGradient(listOf(CyanBrand, VioletBrand, AmberBrand))),
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(CyanBrand),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Pause, null, tint = Color(0xFF061318), modifier = Modifier.size(26.dp))
                }
            }

            // Right column: Real ActivityTrendsSection + LibraryStatsSection
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(top = 12.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActivityTrendsSection(
                    buckets = weekBuckets,
                    selectedRange = StatsRange.WEEK,
                    onRangeSelected = {},
                    primaryColor = CyanBrand,
                )
                LibraryStatsSection(
                    stats = stats,
                    primaryColor = CyanBrand,
                )
            }
        }
    }
}

@Composable
private fun CompactFastBeatTopBar(
    section: String,
    accent: Color,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fast", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text("Beat", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Box(
                modifier =
                    Modifier
                        .padding(horizontal = 10.dp)
                        .width(1.dp)
                        .height(13.dp)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)),
            )
            Text(
                section,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier =
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Search, null, modifier = Modifier.size(14.dp))
        }
    }
}
