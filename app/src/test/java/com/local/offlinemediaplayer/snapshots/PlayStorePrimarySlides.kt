package com.local.offlinemediaplayer.snapshots

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.offlinemediaplayer.shrinkit.Segment
import com.local.offlinemediaplayer.shrinkit.TrimSelection
import com.local.offlinemediaplayer.ui.screens.shrinkit.WaveformTimeline
import kotlin.math.sin

/**
 * 00 — Google Play Feature Graphic (1024 × 500 px at xhdpi = 512dp × 250dp).
 */
@Composable
internal fun FeatureGraphicBanner() {
    Box(
        modifier =
            Modifier
                .size(512.dp, 250.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF09090F), Color(0xFF151524), Color(0xFF0D0D16)),
                    ),
                ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush =
                    Brush.radialGradient(
                        listOf(AmberBrand.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.78f),
                        radius = size.width * 0.42f,
                    ),
                radius = size.width * 0.42f,
                center = Offset(size.width * 0.22f, size.height * 0.78f),
            )
            drawCircle(
                brush =
                    Brush.radialGradient(
                        listOf(CyanBrand.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.80f, size.height * 0.28f),
                        radius = size.width * 0.38f,
                    ),
                radius = size.width * 0.38f,
                center = Offset(size.width * 0.80f, size.height * 0.28f),
            )
        }

        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(modifier = Modifier.weight(1.18f)) {
                MarketingPill(badge = "100% OFFLINE  •  ZERO ADS", accent = AmberBrand)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(listOf(AmberBrand, VioletBrand))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("Fast", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Beat", color = AmberBrand, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Offline Video, Music\n& Audio Studio",
                    color = Color(0xFFF4F4FA),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 24.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeatureBadgeChip("4K Video & PiP", CyanBrand)
                    FeatureBadgeChip("Waveform Cutter", AmberBrand)
                    FeatureBadgeChip("Studio EQ", EmeraldBrand)
                }
            }

            // Dual mini-cards on right
            Row(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiniPreviewPhoneCard(
                    title = "Neon Horizon",
                    subtitle = "Kairo Vance",
                    preset = ArtPreset.NEON_SUNSET,
                    accent = AmberBrand,
                    tag = "NOW PLAYING",
                    modifier = Modifier.weight(1f).fillMaxHeight(0.94f),
                )
                MiniPreviewPhoneCard(
                    title = "Alpine Aurora 4K",
                    subtitle = "18 Days Streak • EQ",
                    preset = ArtPreset.ALPINE_AURORA,
                    accent = CyanBrand,
                    tag = "VIDEO & STATS",
                    modifier = Modifier.weight(1f).fillMaxHeight(0.86f),
                )
            }
        }
    }
}

@Composable
private fun FeatureBadgeChip(
    label: String,
    accent: Color,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1D1D2B))
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(label, color = Color(0xFFEAEAF5), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MiniPreviewPhoneCard(
    title: String,
    subtitle: String,
    preset: ArtPreset,
    accent: Color,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF181824))
                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(tag, color = accent, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        ProceduralArtwork(
            preset = preset,
            cornerRadius = 12.dp,
            modifier = Modifier.fillMaxWidth().height(92.dp),
        )
        Column {
            Text(title, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subtitle, color = Color(0xFFA8A8BE), fontSize = 8.5.sp, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2E2E40)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(0.68f)
                            .height(3.dp)
                            .background(Brush.horizontalGradient(listOf(accent, Color(0xFFE44CD8), CyanBrand))),
                )
            }
        }
    }
}

/**
 * Slide 01 — Hero Offline Audio Player (`NowPlayingScreen` faithful presentation).
 */
@Composable
internal fun Slide01HeroAudioPlayer() {
    PlayStorePhoneCard(
        badge = "100% OFFLINE • ZERO ADS",
        headlineLine1 = "Pure Offline Music",
        headlineLine2 = "With Smart Auto-Queue",
        subtitle = "Lossless audio, persistent queues & dynamic gradients",
        accent = AmberBrand,
        themeConfig = AmberThemeConfig,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HeroAudioTopBar()
            Spacer(Modifier.height(14.dp))
            ProceduralArtwork(
                preset = ArtPreset.NEON_SUNSET,
                cornerRadius = 22.dp,
                modifier =
                    Modifier
                        .size(196.dp)
                        .border(1.dp, AmberBrand.copy(alpha = 0.30f), RoundedCornerShape(22.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Box(
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(AmberBrand.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "FLAC • 24-BIT / 96KHZ • OFFLINE",
                    color = AmberBrand,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            HeroAudioControlsSection(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroAudioTopBar() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.ArrowBackIosNew, null, modifier = Modifier.size(13.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "NOW PLAYING",
                color = AmberBrand,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Text(
                text = "From \"Synthwave Favorites\"",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 9.5.sp,
            )
        }
        Icon(Icons.Outlined.LibraryMusic, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun HeroAudioControlsSection(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Neon Horizon",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Kairo Vance • Midnight Drive",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = AmberBrand,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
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
                            .fillMaxWidth(0.62f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(AmberBrand, Color(0xFFE44CD8), Color(0xFF42E8E0)),
                                ),
                            ),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("02:18", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("03:46", fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Shuffle, null, tint = AmberBrand, modifier = Modifier.size(20.dp))
            Icon(Icons.Default.SkipPrevious, null, modifier = Modifier.size(28.dp))
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(AmberBrand, Color(0xFF8B51E6)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Pause, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Icon(Icons.Default.SkipNext, null, modifier = Modifier.size(28.dp))
            Icon(
                Icons.Outlined.Repeat,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "UP NEXT • Midnight Drift — Lumina",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(Icons.Default.GraphicEq, null, tint = AmberBrand, modifier = Modifier.size(15.dp))
        }
    }
}

/**
 * Slide 02 — Cinema Video Player (Gestures, Subtitles, Multi-Audio & PiP).
 */
@Composable
internal fun Slide02CinemaVideoPlayer() {
    PlayStorePhoneCard(
        badge = "4K MEDIA3 VIDEO ENGINE",
        headlineLine1 = "Cinema-Grade Video",
        headlineLine2 = "Gestures, Subtitles & PiP",
        subtitle = "Swipe brightness & volume, dual-audio, bookmarks & PiP",
        accent = CyanBrand,
        themeConfig = CyanThemeConfig,
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF070B12))) {
            ProceduralArtwork(
                preset = ArtPreset.ALPINE_AURORA,
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(95.dp)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent))),
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.90f)))),
            )
            VideoTopChrome()
            VideoGestureOverlays(modifier = Modifier.align(Alignment.CenterStart))
            VideoCenterTransport(modifier = Modifier.align(Alignment.Center))
            VideoBottomChrome(modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun VideoTopChrome() {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Alpine Aurora 4K HDR.mkv",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = "HEVC • Dual Audio • SRT",
                color = CyanBrand,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Icon(Icons.Default.Audiotrack, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.Subtitles, null, tint = CyanBrand, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.Bookmarks, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.PictureInPictureAlt, null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun VideoGestureOverlays(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .padding(start = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.68f))
                .border(1.dp, CyanBrand.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.LightMode, null, tint = CyanBrand, modifier = Modifier.size(14.dp))
        Spacer(Modifier.height(6.dp))
        Box(
            modifier =
                Modifier
                    .width(5.dp)
                    .height(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(5.dp)
                        .fillMaxHeight(0.82f)
                        .clip(CircleShape)
                        .background(CyanBrand),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text("82%", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun VideoCenterTransport(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, CyanBrand.copy(alpha = 0.5f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text("+00:10s  •  18:42", color = CyanBrand, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Icon(Icons.Default.Replay10, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CyanBrand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Pause, null, tint = Color(0xFF061318), modifier = Modifier.size(26.dp))
            }
            Icon(Icons.Default.Forward10, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun VideoBottomChrome(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                "\"Above the treeline, the northern sky ignites.\"",
                color = Color.White,
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.44f)
                        .height(4.dp)
                        .background(CyanBrand),
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("18:42 / 42:15", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Medium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.LockOpen, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text("1.25x", color = CyanBrand, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                Text("PiP Ready", color = Color(0xFFD0D0E0), fontSize = 9.sp)
            }
        }
    }
}

/**
 * Slide 03 — Shrink-It Ringtone & Waveform Trimmer (uses FastBeat's real [WaveformTimeline]).
 */
@Composable
internal fun Slide03ShrinkItWaveformTrimmer() {
    val syntheticPeaks =
        FloatArray(84) { idx ->
            val wave = kotlin.math.abs(sin(idx * 0.27f)) * 0.65f + kotlin.math.abs(sin(idx * 0.73f)) * 0.30f
            wave.coerceIn(0.14f, 0.96f)
        }
    val selection =
        TrimSelection(
            durationMs = 180_000L,
            segments =
                listOf(
                    Segment(startMs = 36_000L, endMs = 64_000L),
                    Segment(startMs = 108_000L, endMs = 132_000L),
                ),
        )

    PlayStorePhoneCard(
        badge = "SHRINK-IT AUDIO STUDIO",
        headlineLine1 = "Trim Songs & Ringtones",
        headlineLine2 = "Multi-Part Waveform Cutter",
        subtitle = "Cut, join & fade your favorite drops into custom ringtones",
        accent = AmberBrand,
        themeConfig = AmberThemeConfig,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Shrink-it Studio", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Box(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(AmberBrand)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("Save M4A", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Song header card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProceduralArtwork(
                        preset = ArtPreset.SOLAR_WAVES,
                        cornerRadius = 10.dp,
                        modifier = Modifier.size(42.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Solar Echoes", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        Text(
                            "Astra & The Waves • 26.0s selected",
                            fontSize = 9.5.sp,
                            color = AmberBrand,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Icon(Icons.Default.ContentCut, null, tint = AmberBrand, modifier = Modifier.size(18.dp))
                }
            }

            // Real FastBeat WaveformTimeline composable!
            WaveformTimeline(
                selection = selection,
                selectedIndex = 0,
                waveform = syntheticPeaks,
                positionMs = 50_000L,
                onEdit = {},
                modifier = Modifier.height(104.dp),
            )

            // Kept segments list
            Text(
                "KEPT PARTS (2) • JOINED SEAMLESSLY",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            TrimPartRow(label = "Part 1 • Chorus Drop", range = "00:36.0 – 01:04.0", selected = true)
            TrimPartRow(label = "Part 2 • Synth Outro", range = "01:48.0 – 02:12.0", selected = false)
            ShrinkItFadeCard()
        }
    }
}

@Composable
private fun ShrinkItFadeCard() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Smooth Fade In & Out", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Set directly as Ringtone or Alarm",
                    fontSize = 8.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = true,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = AmberBrand),
            )
        }
    }
}

@Composable
private fun TrimPartRow(
    label: String,
    range: String,
    selected: Boolean,
) {
    val borderMod =
        if (selected) {
            Modifier.border(1.dp, AmberBrand.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
        } else {
            Modifier
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .then(borderMod)
                .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.PlayArrow,
                null,
                tint = if (selected) AmberBrand else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(range, fontSize = 9.5.sp, color = AmberBrand, fontWeight = FontWeight.Bold)
    }
}

/**
 * Slide 04 — Studio Equalizer, Presets, Bass Boost & Virtualizer.
 */
@Composable
internal fun Slide04StudioEqualizer() {
    val bands =
        listOf(
            "60Hz" to 0.80f,
            "230Hz" to 0.66f,
            "910Hz" to 0.48f,
            "3.6k" to 0.72f,
            "14k" to 0.84f,
        )

    PlayStorePhoneCard(
        badge = "STUDIO DSP & AUDIO FX",
        headlineLine1 = "Studio-Tuned Equalizer",
        headlineLine2 = "Bass Boost & Virtualizer",
        subtitle = "Custom multi-band EQ presets tied to your audio session",
        accent = VioletBrand,
        themeConfig = AmberThemeConfig,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProceduralArtwork(
                    preset = ArtPreset.VELVET_DUSK,
                    cornerRadius = 8.dp,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Velvet Static", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Echo Park Ensemble", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("DSP ON", color = AmberBrand, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            VioletBrand.copy(alpha = 0.35f),
                            RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        ).padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(32.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outline),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Equalizer & Effects", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Switch(
                        checked = true,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(checkedTrackColor = AmberBrand),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Custom", "Bass+", "Electronic", "Vocal").forEachIndexed { idx, name ->
                        FilterChip(
                            selected = idx == 0,
                            onClick = {},
                            label = { Text(name, fontSize = 9.sp) },
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberBrand.copy(alpha = 0.2f),
                                    selectedLabelColor = AmberBrand,
                                ),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                EqualizerSpectrumCard(bands = bands)
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))
                EffectMeterRow(label = "Bass Boost", percent = 0.78f, accent = AmberBrand)
                Spacer(Modifier.height(8.dp))
                EffectMeterRow(label = "3D Virtualizer", percent = 0.64f, accent = VioletBrand)
            }
        }
    }
}

@Composable
private fun EqualizerSpectrumCard(bands: List<Pair<String, Float>>) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(138.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val path = Path()
            bands.forEachIndexed { i, (_, level) ->
                val x = size.width * (i + 0.5f) / bands.size
                val y = size.height * (1f - level * 0.78f) - 8f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(listOf(AmberBrand, VioletBrand, CyanBrand)),
                style = Stroke(width = 3.5f),
            )
        }
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            bands.forEach { (freq, level) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Text(
                        "+${((level - 0.45f) * 15).toInt()}dB",
                        fontSize = 7.5.sp,
                        color = AmberBrand,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier =
                            Modifier
                                .width(8.dp)
                                .weight(1f)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .width(8.dp)
                                    .fillMaxHeight(level)
                                    .clip(CircleShape)
                                    .background(Brush.verticalGradient(listOf(VioletBrand, AmberBrand))),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(freq, fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun EffectMeterRow(
    label: String,
    percent: Float,
    accent: Color,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            Text("${(percent * 100).toInt()}%", fontSize = 10.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(percent)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(accent),
            )
        }
    }
}
