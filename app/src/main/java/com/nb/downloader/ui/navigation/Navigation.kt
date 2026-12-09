package com.nb.downloader.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nb.downloader.ui.screens.DownloadScreen
import com.nb.downloader.ui.screens.HomeScreen
import com.nb.downloader.ui.screens.MyVideosScreen
import com.nb.downloader.ui.screens.SettingsScreen
import com.nb.downloader.ui.screens.VideoPlayerScreen
import com.nb.downloader.ui.theme.DeepTealContainer
import com.nb.downloader.ui.theme.DeepVoid
import com.nb.downloader.ui.theme.NeonCyan
import com.nb.downloader.ui.theme.ObsidianBlack
import com.nb.downloader.ui.theme.TextSecondary
import com.nb.downloader.ui.viewmodel.MainViewModel
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object DownloadsRoute

@Serializable
data object MyVideosRoute

@Serializable
data object VideoPlayerRoute

@Serializable
data object SettingsRoute

private data class NavSection(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_SECTIONS = listOf(
    NavSection(HomeRoute, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavSection(DownloadsRoute, "Downloads", Icons.Filled.Download, Icons.Outlined.Download, "nav_downloads"),
    NavSection(MyVideosRoute, "My Videos", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_my_videos"),
    NavSection(VideoPlayerRoute, "Player", Icons.Filled.PlayCircle, Icons.Outlined.PlayCircleOutline, "nav_player"),
    NavSection(SettingsRoute, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun NBDownloaderNavRoot(
    viewModel: MainViewModel,
    isInPiPMode: Boolean,
    openPlayerTrigger: Int,
    openHomeTrigger: Int
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val linkInput by viewModel.linkInput.collectAsStateWithLifecycle()
    val linkCheckState by viewModel.linkCheckState.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val localVideos by viewModel.localVideos.collectAsStateWithLifecycle()
    val playbackPositions by viewModel.playbackPositionsMap.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playerSession by viewModel.playerSession.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var isPlayerFullscreen by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully; downloads proceed either way */ }

    fun navigateTopLevel(route: Any) {
        isPlayerFullscreen = false
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(openPlayerTrigger) {
        if (openPlayerTrigger > 0) {
            navigateTopLevel(VideoPlayerRoute)
        }
    }

    LaunchedEffect(openHomeTrigger) {
        if (openHomeTrigger > 0) {
            navigateTopLevel(HomeRoute)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val hideChrome = isPlayerFullscreen || isInPiPMode

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBlack,
            contentWindowInsets = if (hideChrome) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!hideChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = DeepVoid,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        NAV_SECTIONS.forEach { section ->
                            val selected = currentDestination?.hasRoute(section.route::class) == true
                            val showActiveBadge = section.route == DownloadsRoute && activeDownloads.isNotEmpty()
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(section.route) },
                                modifier = Modifier.testTag(section.testTag),
                                icon = {
                                    if (showActiveBadge) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = NeonCyan, contentColor = ObsidianBlack) {
                                                    Text("${activeDownloads.size}")
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) section.selectedIcon else section.unselectedIcon,
                                                contentDescription = section.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) section.selectedIcon else section.unselectedIcon,
                                            contentDescription = section.label
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = section.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = DeepTealContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!hideChrome && useNavRail) {
                    NavigationRail(
                        containerColor = DeepVoid
                    ) {
                        NAV_SECTIONS.forEach { section ->
                            val selected = currentDestination?.hasRoute(section.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(section.route) },
                                modifier = Modifier.testTag(section.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) section.selectedIcon else section.unselectedIcon,
                                        contentDescription = section.label
                                    )
                                },
                                label = { Text(section.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = DeepTealContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                NBNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    linkInput = linkInput,
                    linkCheckState = linkCheckState,
                    allDownloads = allDownloads,
                    activeDownloads = activeDownloads,
                    localVideos = localVideos,
                    playbackPositions = playbackPositions,
                    storageStats = storageStats,
                    settings = settings,
                    playerSession = playerSession,
                    isInPiPMode = isInPiPMode,
                    isPlayerFullscreen = isPlayerFullscreen,
                    onFullscreenChanged = { isPlayerFullscreen = it },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted && settings.downloadNotificationsEnabled) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                    onNavigate = { navigateTopLevel(it) }
                )
            }
        }
    }
}

@Composable
private fun NBNavHost(
    navController: NavHostController,
    viewModel: MainViewModel,
    linkInput: String,
    linkCheckState: com.nb.downloader.ui.viewmodel.LinkCheckUiState,
    allDownloads: List<com.nb.downloader.data.local.DownloadRecord>,
    activeDownloads: List<com.nb.downloader.data.local.DownloadRecord>,
    localVideos: List<com.nb.downloader.storage.LocalVideoItem>,
    playbackPositions: Map<String, com.nb.downloader.data.local.PlaybackPositionEntity>,
    storageStats: com.nb.downloader.storage.StorageStats,
    settings: com.nb.downloader.data.local.AppSettings,
    playerSession: com.nb.downloader.ui.viewmodel.PlayerSessionState,
    isInPiPMode: Boolean,
    isPlayerFullscreen: Boolean,
    onFullscreenChanged: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onNavigate: (Any) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = Modifier.fillMaxSize()
    ) {
        composable<HomeRoute> {
            HomeScreen(
                linkInput = linkInput,
                linkCheckState = linkCheckState,
                activeDownloads = activeDownloads,
                totalDownloadsCount = allDownloads.size,
                storageStats = storageStats,
                onLinkInputChanged = viewModel::onLinkInputChanged,
                onPasteText = viewModel::onPasteClipboardText,
                onClearLink = viewModel::onClearLink,
                onCheckLink = viewModel::onCheckLink,
                onSelectQuality = viewModel::onSelectQuality,
                onStartDownload = {
                    onRequestNotificationPermission()
                    viewModel.onStartDownload(onEnqueued = { onNavigate(DownloadsRoute) })
                },
                onOpenDownloads = { onNavigate(DownloadsRoute) },
                onOpenSettings = { onNavigate(SettingsRoute) }
            )
        }

        composable<DownloadsRoute> {
            DownloadScreen(
                downloads = allDownloads,
                onPause = viewModel::onPauseDownload,
                onResume = viewModel::onResumeDownload,
                onCancel = viewModel::onCancelDownload,
                onRetry = viewModel::onRetryDownload,
                onPlay = { record ->
                    viewModel.openDownloadInPlayer(record)
                    onNavigate(VideoPlayerRoute)
                },
                onDelete = viewModel::onDeleteDownload,
                onClearFinishedHistory = viewModel::onClearFinishedHistory,
                onGoHome = { onNavigate(HomeRoute) }
            )
        }

        composable<MyVideosRoute> {
            MyVideosScreen(
                videos = localVideos,
                playbackPositions = playbackPositions,
                storageStats = storageStats,
                onRefresh = viewModel::refreshLocalLibrary,
                onPlayVideo = { item ->
                    viewModel.openVideoInPlayer(item, localVideos)
                    onNavigate(VideoPlayerRoute)
                },
                onImportLocalVideo = { uri ->
                    viewModel.onImportLocalVideo(uri) { imported ->
                        viewModel.openVideoInPlayer(imported, viewModel.localVideos.value)
                        onNavigate(VideoPlayerRoute)
                    }
                },
                onDeleteVideo = viewModel::onDeleteLocalVideo
            )
        }

        composable<VideoPlayerRoute> {
            VideoPlayerScreen(
                playerSession = playerSession,
                localVideos = localVideos,
                autoResumeEnabled = settings.autoResumePlayback,
                isInPiPMode = isInPiPMode,
                isFullscreen = isPlayerFullscreen,
                onFullscreenChanged = onFullscreenChanged,
                onPreviousEpisode = viewModel::playPreviousEpisode,
                onNextEpisode = viewModel::playNextEpisode,
                onSelectLocalVideo = { item -> viewModel.openVideoInPlayer(item, localVideos) },
                onImportLocalVideo = { uri ->
                    viewModel.onImportLocalVideo(uri) { imported ->
                        viewModel.openVideoInPlayer(imported, viewModel.localVideos.value)
                    }
                },
                onSavePlaybackPosition = viewModel::savePlaybackProgress,
                onLoadPlaybackPosition = viewModel::getSavedPlaybackPosition,
                onBack = { onNavigate(MyVideosRoute) }
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                settings = settings,
                storageStats = storageStats,
                onPreferredQualityChange = viewModel::setPreferredQuality,
                onWifiOnlyChange = viewModel::setWifiOnlyDownloads,
                onMaxConcurrentChange = viewModel::setMaxConcurrentDownloads,
                onAutoResumeChange = viewModel::setAutoResumePlayback,
                onNotificationsToggle = viewModel::setDownloadNotificationsEnabled,
                onClearTempCache = viewModel::clearOrphanedTempCache
            )
        }
    }
}
