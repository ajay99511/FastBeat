package com.local.offlinemediaplayer.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.local.offlinemediaplayer.FeatureFlags
import com.local.offlinemediaplayer.ui.screens.audio.AlbumDetailScreen
import com.local.offlinemediaplayer.ui.screens.audio.ArtistDetailScreen
import com.local.offlinemediaplayer.ui.screens.audio.AudioLibraryScreen
import com.local.offlinemediaplayer.ui.screens.audio.DecadeDetailScreen
import com.local.offlinemediaplayer.ui.screens.audio.SmartPlaylistDetailScreen
import com.local.offlinemediaplayer.ui.screens.playlist.PlaylistDetailScreen
import com.local.offlinemediaplayer.ui.screens.shrinkit.TrimEditorScreen
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel

@Composable
fun AudioNavigationHost(
    viewModel: PlaybackViewModel,
    navController: NavHostController,
    isSearchVisible: Boolean,
) {
    val navigateToPlayer by viewModel.navigateToPlayer.collectAsStateWithLifecycle()

    LaunchedEffect(navigateToPlayer) {
        if (navigateToPlayer) {
            navController.navigate("now_playing") { launchSingleTop = true }
            viewModel.onPlayerNavigationConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = "audio_library",
        enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300))
        },
        exitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(300))
        },
        popEnterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300))
        },
        popExitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300))
        },
    ) {
        composable("audio_library") {
            AudioLibraryScreen(
                viewModel = viewModel,
                onNavigateToPlayer = { navController.navigate("now_playing") },
                onNavigateToPlaylist = { id -> navController.navigate("playlist_detail/$id") },
                onNavigateToAlbum = { id -> navController.navigate("album_detail/$id") },
                onNavigateToArtist = { name ->
                    if (FeatureFlags.ENABLE_ARTISTS_TAB) {
                        navController.navigate("artist_detail/${android.net.Uri.encode(name)}")
                    }
                },
                onNavigateToSmartPlaylist = { typeId ->
                    navController.navigate("smart_playlist_detail/$typeId")
                },
                onNavigateToDecade = { decadeStart ->
                    navController.navigate("decade_detail/$decadeStart")
                },
                onNavigateToShrinkIt = { audioId -> navController.navigate("shrink_it/$audioId") },
                isSearchVisible = isSearchVisible,
            )
        }
        // The argument name must match TrimEditorViewModel's SavedStateHandle key.
        composable("shrink_it/{audioId}") {
            TrimEditorScreen(onBack = { navController.popBackStack() })
        }
        composable("decade_detail/{decadeStart}") { backStackEntry ->
            val decadeStart =
                backStackEntry.arguments?.getString("decadeStart")?.toIntOrNull()
                    ?: return@composable
            DecadeDetailScreen(
                decadeStart = decadeStart,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToPlayer = { navController.navigate("now_playing") },
            )
        }
        composable("smart_playlist_detail/{typeId}") { backStackEntry ->
            val typeId = backStackEntry.arguments?.getString("typeId") ?: return@composable
            SmartPlaylistDetailScreen(
                typeId = typeId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToPlayer = { navController.navigate("now_playing") },
            )
        }
        composable("now_playing") {
            com.local.offlinemediaplayer.ui.adaptive.AdaptiveNowPlayingScreen(viewModel = viewModel, onBack = {
                navController.popBackStack()
            })
        }
        composable("playlist_detail/{playlistId}") { backStackEntry ->
            val playlistId = backStackEntry.arguments?.getString("playlistId") ?: return@composable
            PlaylistDetailScreen(
                playlistId = playlistId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToPlayer = { navController.navigate("now_playing") },
            )
        }
        composable("album_detail/{albumId}") { backStackEntry ->
            val albumId =
                backStackEntry.arguments?.getString("albumId")?.toLongOrNull()
                    ?: return@composable
            AlbumDetailScreen(
                albumId = albumId,
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToPlayer = { navController.navigate("now_playing") },
            )
        }
        if (FeatureFlags.ENABLE_ARTISTS_TAB) {
            composable("artist_detail/{artistName}") { backStackEntry ->
                val artistName =
                    backStackEntry.arguments?.getString("artistName")?.let { android.net.Uri.decode(it) }
                        ?: return@composable
                ArtistDetailScreen(
                    artistName = artistName,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onNavigateToPlayer = { navController.navigate("now_playing") },
                )
            }
        }
    }
}
