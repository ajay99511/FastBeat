package com.local.offlinemediaplayer.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.local.offlinemediaplayer.ui.adaptive.AdaptiveMainLayout
import com.local.offlinemediaplayer.ui.adaptive.AdaptiveMeScreen
import com.local.offlinemediaplayer.ui.adaptive.AppWidthClass
import com.local.offlinemediaplayer.ui.adaptive.DevicePosture
import com.local.offlinemediaplayer.ui.adaptive.LocalDevicePosture
import com.local.offlinemediaplayer.ui.adaptive.LocalWindowSizeClass
import com.local.offlinemediaplayer.ui.adaptive.NavigationComponentType
import com.local.offlinemediaplayer.ui.adaptive.TwoPaneVideoNavigationHost
import com.local.offlinemediaplayer.ui.adaptive.navigationComponentFor
import com.local.offlinemediaplayer.ui.adaptive.showFastBeatHeader
import com.local.offlinemediaplayer.ui.navigation.AudioNavigationHost
import com.local.offlinemediaplayer.ui.navigation.ImageNavigationHost
import com.local.offlinemediaplayer.ui.navigation.VideoNavigationHost
import com.local.offlinemediaplayer.ui.screens.backup.BackupScreen
import com.local.offlinemediaplayer.ui.screens.onboarding.AccessibilityGuideScreen
import com.local.offlinemediaplayer.ui.screens.onboarding.PermissionRationaleScreen
import com.local.offlinemediaplayer.ui.screens.onboarding.PermissionRequestScreen
import com.local.offlinemediaplayer.ui.screens.onboarding.PermissionSettingsScreen
import com.local.offlinemediaplayer.ui.screens.video.VideoPlayerScreen
import com.local.offlinemediaplayer.ui.theme.Headers.FastBeatHeader
import com.local.offlinemediaplayer.ui.theme.LocalAppTheme
import com.local.offlinemediaplayer.viewmodel.PlaybackViewModel

@Composable
fun MainScreen(
    viewModel: PlaybackViewModel = hiltViewModel(),
    widthClass: AppWidthClass = AppWidthClass.Compact,
    devicePosture: DevicePosture = DevicePosture.Normal,
) {
    val context = LocalContext.current

    // Media permissions gate the content. On Android 14+ a partial grant
    // (READ_MEDIA_VISUAL_USER_SELECTED) counts as access, and an audio-only or
    // visual-only grant still lets the app show what it can read.
    val mediaPermissions =
        remember {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                    listOf(
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_AUDIO,
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                    )
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                    listOf(
                        Manifest.permission.READ_MEDIA_VIDEO,
                        Manifest.permission.READ_MEDIA_AUDIO,
                        Manifest.permission.READ_MEDIA_IMAGES,
                    )
                else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

    // POST_NOTIFICATIONS is asked for in the same prompt on 13+ but declining
    // it must never lock the user out of their media.
    val requestedPermissions =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                mediaPermissions + Manifest.permission.POST_NOTIFICATIONS
            } else {
                mediaPermissions
            }
        }

    fun hasMediaAccess(): Boolean =
        mediaPermissions.any { permission ->
            ContextCompat.checkSelfPermission(context, permission) ==
                PermissionChecker.PERMISSION_GRANTED
        }

    var mediaAccessGranted by remember { mutableStateOf(hasMediaAccess()) }
    var denialState by remember { mutableStateOf(MediaPermissionDenial.NONE) }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { _ ->
            // Re-check from the framework instead of the result map: a
            // partial visual grant reports READ_MEDIA_VIDEO/IMAGES as
            // denied even though the app has usable access.
            val granted = hasMediaAccess()
            mediaAccessGranted = granted

            if (granted) {
                viewModel.scanMedia()
            } else {
                // After a denial, no rationale available means the system
                // dialog will not be shown again — only Settings can help.
                val canAskAgain =
                    mediaPermissions.any { permission ->
                        (context as? ComponentActivity)
                            ?.shouldShowRequestPermissionRationale(permission) == true
                    }
                denialState =
                    if (canAskAgain) {
                        MediaPermissionDenial.CAN_ASK_AGAIN
                    } else {
                        MediaPermissionDenial.PERMANENT
                    }
            }
        }

    // Request permissions on first launch
    LaunchedEffect(Unit) {
        if (mediaAccessGranted) {
            viewModel.scanMedia()
        } else {
            permissionLauncher.launch(requestedPermissions.toTypedArray())
        }
    }

    // Re-check on resume so a grant made in system Settings (or a changed
    // photo selection on Android 14+) is picked up without an app restart.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    val granted = hasMediaAccess()
                    if (granted && !mediaAccessGranted) {
                        viewModel.scanMedia()
                    }
                    mediaAccessGranted = granted
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            },
        )
    }

    // Main content or permission request UI
    when {
        mediaAccessGranted -> {
            CompositionLocalProvider(
                LocalWindowSizeClass provides widthClass,
                LocalDevicePosture provides devicePosture,
            ) {
                MediaPlayerAppContent(viewModel)
            }
        }
        denialState == MediaPermissionDenial.PERMANENT -> {
            PermissionSettingsScreen(onOpenSettings = openAppSettings)
        }
        denialState == MediaPermissionDenial.CAN_ASK_AGAIN -> {
            PermissionRationaleScreen(
                onRequestPermission = {
                    permissionLauncher.launch(requestedPermissions.toTypedArray())
                },
                onOpenSettings = openAppSettings,
            )
        }
        else -> {
            PermissionRequestScreen(
                onRequestPermission = {
                    permissionLauncher.launch(requestedPermissions.toTypedArray())
                },
            )
        }
    }
}

private enum class MediaPermissionDenial { NONE, CAN_ASK_AGAIN, PERMANENT }

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MediaPlayerAppContent(viewModel: PlaybackViewModel) {
    // 0 = Videos, 1 = Music, 2 = Images, 3 = Stats
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    // UI Logic: Video Player Visibility is now controlled by ViewModel state
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val isVideoPlayingFullscreen by viewModel.isVideoPlayerVisible.collectAsStateWithLifecycle()

    // Global Search Visibility State (Controlled by Header)
    var isSearchVisible by remember { mutableStateOf(false) }

    // Which full-screen page from the Me tab is open over the tabs, if any. One value rather than a
    // boolean per page: every tab switch resets it in one assignment, so adding a page can never
    // leave one stuck open because a reset site was missed.
    var meOverlay by remember { mutableStateOf(MeOverlay.None) }

    // Reset search visibility when changing tabs
    LaunchedEffect(selectedTab) { isSearchVisible = false }

    // Handle deep link navigation to player
    val navigateToPlayer by viewModel.navigateToPlayer.collectAsStateWithLifecycle()
    LaunchedEffect(navigateToPlayer) {
        if (navigateToPlayer) {
            selectedTab = 1 // Switch to Music Tab
            // Navigation within the tab is handled by AudioNavigationHost
        }
    }

    // Hoist Navigation State
    val audioNavController = rememberNavController()
    val videoNavController = rememberNavController()
    val imageNavController = rememberNavController()

    // Determine current routes for conditional UI logic
    val audioNavBackStackEntry by audioNavController.currentBackStackEntryAsState()
    val videoNavBackStackEntry by videoNavController.currentBackStackEntryAsState()
    val imageNavBackStackEntry by imageNavController.currentBackStackEntryAsState()

    val currentAudioRoute = audioNavBackStackEntry?.destination?.route
    val currentVideoRoute = videoNavBackStackEntry?.destination?.route
    val currentImageRoute = imageNavBackStackEntry?.destination?.route

    val isAudioDetailScreen = currentAudioRoute != "audio_library"

    // Video and image roots show the FastBeat header; drilled-in folder screens render their own.
    val isVideoRoot = currentVideoRoute == "video_folders"
    val isImageRoot = currentImageRoute == "image_home"

    // Theme Color
    val themeColor = LocalAppTheme.current.primaryColor

    val widthClass = LocalWindowSizeClass.current
    val navComponent = navigationComponentFor(widthClass, isVideoPlayingFullscreen)
    val hasAdaptiveNav = navComponent == NavigationComponentType.Rail || navComponent == NavigationComponentType.Drawer
    val isHeaderVisibleCond =
        !isVideoPlayingFullscreen &&
            (
                (selectedTab == 0 && isVideoRoot) ||
                    (selectedTab == 1 && !isAudioDetailScreen) ||
                    (selectedTab == 2 && isImageRoot) ||
                    selectedTab == 3
            )
    val showHeader = showFastBeatHeader(widthClass, hasAdaptiveNav, isHeaderVisibleCond)

    val mainContent = @Composable { padding: androidx.compose.foundation.layout.PaddingValues ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            // Animate transition between Main Content and Fullscreen Video Player
            AnimatedContent(
                targetState = isVideoPlayingFullscreen,
                transitionSpec = {
                    if (targetState) {
                        // Opening Video: Scale up and Fade In
                        scaleIn(initialScale = 0.9f, animationSpec = tween(300)) +
                            fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                    } else {
                        // Closing Video: Fade Out (revealing content behind)
                        fadeIn(tween(300)) togetherWith
                            scaleOut(targetScale = 0.9f, animationSpec = tween(300)) +
                            fadeOut(tween(300))
                    }
                },
                label = "VideoPlayerTransition",
            ) { isVideoMode ->
                if (isVideoMode) {
                    VideoPlayerScreen(viewModel = viewModel, onBack = { viewModel.closeVideo() })
                } else if (meOverlay == MeOverlay.AccessibilityGuide) {
                    // Accessibility Guide Screen (overlay on Stats tab)
                    AccessibilityGuideScreen(onBack = { meOverlay = MeOverlay.None })
                } else if (meOverlay == MeOverlay.Backup) {
                    BackupScreen(onBack = { meOverlay = MeOverlay.None })
                } else {
                    // Animate transition between Tabs
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            // Standard Fade Through for Bottom Tabs
                            fadeIn(animationSpec = tween(300)) togetherWith
                                fadeOut(animationSpec = tween(300))
                        },
                        label = "TabTransition",
                    ) { targetTab ->
                        when (targetTab) {
                            0 -> {
                                if (widthClass == AppWidthClass.Expanded) {
                                    TwoPaneVideoNavigationHost(
                                        viewModel = viewModel,
                                        libraryViewModel = hiltViewModel(),
                                        onVideoClick = { file, list ->
                                            viewModel.playVideoFromList(file, list)
                                        },
                                        isSearchVisible = isSearchVisible,
                                    )
                                } else {
                                    VideoNavigationHost(
                                        viewModel = viewModel,
                                        navController = videoNavController,
                                        onVideoClick = { file, list ->
                                            viewModel.playVideoFromList(file, list)
                                        },
                                        isSearchVisible = isSearchVisible, // Pass visibility
                                    )
                                }
                            }
                            1 ->
                                AudioNavigationHost(
                                    viewModel = viewModel,
                                    navController = audioNavController,
                                    isSearchVisible = isSearchVisible, // Pass visibility
                                )
                            2 ->
                                ImageNavigationHost(
                                    viewModel = viewModel,
                                    navController = imageNavController,
                                    isSearchVisible = isSearchVisible,
                                )
                            3 ->
                                AdaptiveMeScreen(
                                    viewModel = viewModel,
                                    onPlayMedia = { file ->
                                        viewModel.playMedia(file)
                                        if (!file.isVideo) {
                                            selectedTab = 1 // Switch to Music tab
                                        }
                                    },
                                    onNavigateToAccessibilityGuide = {
                                        meOverlay = MeOverlay.AccessibilityGuide
                                    },
                                    onNavigateToBackup = { meOverlay = MeOverlay.Backup },
                                    isSearchVisible = isSearchVisible, // Pass visibility
                                )
                        }
                    }
                }
            }
        }
    }

    if (widthClass == AppWidthClass.Compact) {
        Scaffold(
            // Custom Top Bar
            topBar = {
                if (showHeader) {
                    // Crossfade animation for headers to match tab switch
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                        },
                        label = "HeaderTransition",
                    ) { targetTab ->
                        val sectionTitle =
                            when (targetTab) {
                                0 -> "Videos"
                                1 -> "Music"
                                2 -> "Gallery"
                                3 -> "Stats"
                                else -> "App"
                            }
                        FastBeatHeader(
                            sectionTitle = sectionTitle,
                            themeColor = themeColor,
                            onSearchClick = { isSearchVisible = !isSearchVisible },
                        )
                    }
                }
            },
            bottomBar = {
                if (!isVideoPlayingFullscreen) {
                    // FastBeat Custom Navigation Bar
                    val navContainerColor = MaterialTheme.colorScheme.background
                    val primaryColor = LocalAppTheme.current.primaryColor
                    val activeIndicatorColor = primaryColor.copy(alpha = 0.15f)
                    val activeIconColor = primaryColor
                    val inactiveIconColor =
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)

                    Column {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        NavigationBar(
                            containerColor = navContainerColor,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                            tonalElevation = 0.dp,
                        ) {
                            // 0. Videos
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        if (selectedTab == 0) {
                                            Icons.Filled.PlayArrow
                                        } else {
                                            Icons.Outlined.PlayArrow
                                        },
                                        "Videos",
                                    )
                                },
                                label = {
                                    Text(
                                        "Videos",
                                        fontWeight =
                                            if (selectedTab == 0) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                    )
                                },
                                selected = selectedTab == 0,
                                onClick = {
                                    selectedTab = 0
                                    meOverlay = MeOverlay.None
                                },
                                colors =
                                    NavigationBarItemDefaults.colors(
                                        selectedIconColor = activeIconColor,
                                        selectedTextColor = activeIconColor,
                                        indicatorColor = activeIndicatorColor,
                                        unselectedIconColor = inactiveIconColor,
                                        unselectedTextColor = inactiveIconColor,
                                    ),
                            )

                            // 1. Music
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        if (selectedTab == 1) {
                                            Icons.Filled.MusicNote
                                        } else {
                                            Icons.Outlined.MusicNote
                                        },
                                        "Music",
                                    )
                                },
                                label = {
                                    Text(
                                        "Music",
                                        fontWeight =
                                            if (selectedTab == 1) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                    )
                                },
                                selected = selectedTab == 1,
                                onClick = {
                                    selectedTab = 1
                                    meOverlay = MeOverlay.None
                                },
                                colors =
                                    NavigationBarItemDefaults.colors(
                                        selectedIconColor = activeIconColor,
                                        selectedTextColor = activeIconColor,
                                        indicatorColor = activeIndicatorColor,
                                        unselectedIconColor = inactiveIconColor,
                                        unselectedTextColor = inactiveIconColor,
                                    ),
                            )

                            // 2. Images
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        if (selectedTab == 2) {
                                            Icons.Filled.Image
                                        } else {
                                            Icons.Outlined.Image
                                        },
                                        "Images",
                                    )
                                },
                                label = {
                                    Text(
                                        "Images",
                                        fontWeight =
                                            if (selectedTab == 2) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                    )
                                },
                                selected = selectedTab == 2,
                                onClick = {
                                    selectedTab = 2
                                    meOverlay = MeOverlay.None
                                },
                                colors =
                                    NavigationBarItemDefaults.colors(
                                        selectedIconColor = activeIconColor,
                                        selectedTextColor = activeIconColor,
                                        indicatorColor = activeIndicatorColor,
                                        unselectedIconColor = inactiveIconColor,
                                        unselectedTextColor = inactiveIconColor,
                                    ),
                            )

                            // 3. Stats
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        if (selectedTab == 3) {
                                            Icons.Filled.Analytics
                                        } else {
                                            Icons.Outlined.Analytics
                                        },
                                        "Stats",
                                    )
                                },
                                label = {
                                    Text(
                                        "Stats",
                                        fontWeight =
                                            if (selectedTab == 3) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                    )
                                },
                                selected = selectedTab == 3,
                                onClick = {
                                    selectedTab = 3
                                    meOverlay = MeOverlay.None
                                },
                                colors =
                                    NavigationBarItemDefaults.colors(
                                        selectedIconColor = activeIconColor,
                                        selectedTextColor = activeIconColor,
                                        indicatorColor = activeIndicatorColor,
                                        unselectedIconColor = inactiveIconColor,
                                        unselectedTextColor = inactiveIconColor,
                                    ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            mainContent(padding)
        }
    } else {
        AdaptiveMainLayout(
            widthClass = widthClass,
            selectedTab = selectedTab,
            onTabSelected = {
                selectedTab = it
                meOverlay = MeOverlay.None
            },
            isVideoPlayingFullscreen = isVideoPlayingFullscreen,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (showHeader) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                        },
                        label = "HeaderTransition",
                    ) { targetTab ->
                        val sectionTitle =
                            when (targetTab) {
                                0 -> "Videos"
                                1 -> "Music"
                                2 -> "Gallery"
                                3 -> "Stats"
                                else -> "App"
                            }
                        FastBeatHeader(
                            sectionTitle = sectionTitle,
                            themeColor = themeColor,
                            onSearchClick = { isSearchVisible = !isSearchVisible },
                        )
                    }
                }
                mainContent(
                    androidx.compose.foundation.layout
                        .PaddingValues(0.dp),
                )
            }
        }
    }
}

/** Full-screen pages opened from the Me tab and drawn over the tab content. */
private enum class MeOverlay { None, AccessibilityGuide, Backup }
