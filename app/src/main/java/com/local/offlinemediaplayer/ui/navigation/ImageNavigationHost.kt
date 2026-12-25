package com.local.offlinemediaplayer.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.local.offlinemediaplayer.R
import com.local.offlinemediaplayer.ui.screens.image.ImageLibraryScreen
import com.local.offlinemediaplayer.ui.screens.image.ImageListScreen
import com.local.offlinemediaplayer.viewmodel.LibraryViewModel
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel

private const val TRANSITION_MS = 300

@Composable
fun ImageNavigationHost(
    viewModel: PlaybackViewModel,
    navController: NavHostController,
    isSearchVisible: Boolean,
    libraryViewModel: LibraryViewModel = hiltViewModel(),
) {
    NavHost(
        navController = navController,
        startDestination = "image_home",
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(TRANSITION_MS),
            )
        },
        exitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(TRANSITION_MS),
            )
        },
        popEnterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(TRANSITION_MS),
            )
        },
        popExitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(TRANSITION_MS),
            )
        },
    ) {
        composable("image_home") {
            ImageLibraryScreen(
                viewModel = viewModel,
                libraryViewModel = libraryViewModel,
                onFolderClick = { bucketId ->
                    navController.navigate("image_folder?bucketId=${Uri.encode(bucketId)}")
                },
                isSearchVisible = isSearchVisible,
            )
        }

        composable(
            route = "image_folder?bucketId={bucketId}",
            arguments =
                listOf(
                    navArgument("bucketId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
        ) { backStackEntry ->
            val bucketId = backStackEntry.arguments?.getString("bucketId").orEmpty()
            val allImages by libraryViewModel.sortedImageList.collectAsStateWithLifecycle()
            val folderImages =
                remember(allImages, bucketId) {
                    allImages.filter { it.bucketId == bucketId }
                }

            ImageListScreen(
                viewModel = viewModel,
                libraryViewModel = libraryViewModel,
                isSearchVisible = false,
                imageListOverride = folderImages,
                title = folderImages.firstOrNull()?.bucketName ?: stringResource(R.string.tab_images),
                onBack = { navController.popBackStack() },
                emptyMessage = stringResource(R.string.ui_no_images_in_this_folder),
            )
        }
    }
}
