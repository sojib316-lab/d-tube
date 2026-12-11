package com.sojib.dtube.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sojib.dtube.browser.BrowserScreen
import com.sojib.dtube.data.AudioTrack
import com.sojib.dtube.data.FileCategory
import com.sojib.dtube.database.DownloadMediaType
import com.sojib.dtube.database.DownloadStatus
import com.sojib.dtube.player.VideoPlayerScreen
import com.sojib.dtube.shields.ShieldsScreen
import com.sojib.dtube.settings.SettingsScreen
import com.sojib.dtube.ui.DTubeViewModel
import com.sojib.dtube.ui.downloads.DownloadsScreen
import com.sojib.dtube.ui.files.FileManagerScreen
import com.sojib.dtube.ui.home.HomeScreen
import com.sojib.dtube.ui.music.FullScreenNowPlaying
import com.sojib.dtube.ui.music.MiniMusicPlayerBar
import com.sojib.dtube.ui.music.MusicScreen
import com.sojib.dtube.ui.theme.TealAccent
import com.sojib.dtube.ui.videos.VideoLibraryScreen
import com.sojib.dtube.utils.ShareUtils

object DTubeRoutes {
    const val HOME = "home"
    const val BROWSER = "browser"
    const val DOWNLOADS = "downloads"
    const val MUSIC = "music"
    const val SETTINGS = "settings"
    const val VIDEOS = "videos"
    const val FILES = "files"
    const val SHIELDS = "shields"
    const val NOW_PLAYING = "now_playing"
    const val VIDEO_PLAYER = "video_player"
}

private data class TopNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun DTubeApp(
    viewModel: DTubeViewModel,
    isExpandedScreen: Boolean,
    isInPipMode: Boolean
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val history by viewModel.browserHistory.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val recentPlays by viewModel.recentPlays.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val blockedDomains by viewModel.blockedDomains.collectAsStateWithLifecycle()
    val musicState by viewModel.musicPlayerState.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val analysisResult by viewModel.analysisResult.collectAsStateWithLifecycle()
    val audioTracks by viewModel.audioTracks.collectAsStateWithLifecycle()
    val isScanningAudio by viewModel.isScanningAudio.collectAsStateWithLifecycle()
    val videoItems by viewModel.videoItems.collectAsStateWithLifecycle()
    val isScanningVideos by viewModel.isScanningVideos.collectAsStateWithLifecycle()
    val managedFiles by viewModel.managedFiles.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()

    var pendingBrowserUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(musicState.errorMessage) {
        musicState.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearMusicError()
        }
    }

    val topDestinations = remember {
        listOf(
            TopNavItem(DTubeRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
            TopNavItem(DTubeRoutes.BROWSER, "Browser", Icons.Filled.Language, Icons.Outlined.Language),
            TopNavItem(DTubeRoutes.DOWNLOADS, "Downloads", Icons.Filled.Download, Icons.Outlined.Download),
            TopNavItem(DTubeRoutes.MUSIC, "Music", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
            TopNavItem(DTubeRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isFullScreenOverlay = currentRoute?.startsWith(DTubeRoutes.VIDEO_PLAYER) == true ||
        currentRoute == DTubeRoutes.NOW_PLAYING

    fun navigateTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openVideoPlayer(uri: String, title: String) {
        val encUri = Uri.encode(uri)
        val encTitle = Uri.encode(title)
        navController.navigate("${DTubeRoutes.VIDEO_PLAYER}?uri=$encUri&title=$encTitle")
    }

    fun openCompletedDownload(dl: com.sojib.dtube.database.DownloadEntity) {
        val target = dl.localUri ?: dl.localPath
        if (target == null) {
            viewModel.showMessage("File not available locally yet.")
            return
        }
        when (dl.mediaType) {
            DownloadMediaType.VIDEO -> openVideoPlayer(target, dl.title)
            DownloadMediaType.AUDIO -> {
                val track = AudioTrack(
                    id = dl.id,
                    uri = target,
                    title = dl.title,
                    artist = "D Tube Download",
                    album = "Downloads",
                    albumId = -1L,
                    artworkUri = null,
                    folderName = "DTube Audio",
                    durationMs = 0L,
                    sizeBytes = dl.downloadedBytes,
                    mimeType = dl.mimeType,
                    dateAddedSec = dl.updatedAt / 1000L
                )
                viewModel.playAudioTrack(track, listOf(track))
                navController.navigate(DTubeRoutes.NOW_PLAYING)
            }
            DownloadMediaType.OTHER -> {
                ShareUtils.openFileExternally(context, target, dl.mimeType)
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        if (isExpandedScreen && !isFullScreenOverlay && !isInPipMode) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                topDestinations.forEach { item ->
                    val selected = currentRoute == item.route
                    NavigationRailItem(
                        selected = selected,
                        onClick = { navigateTop(item.route) },
                        icon = { Icon(if (selected) item.selectedIcon else item.unselectedIcon, contentDescription = item.label) },
                        label = { Text(item.label) },
                        modifier = Modifier.testTag("nav_${item.route}")
                    )
                }
            }
        }

        Scaffold(
            contentWindowInsets = if (isFullScreenOverlay) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isFullScreenOverlay && !isInPipMode) {
                    Column {
                        if (musicState.currentTrack != null) {
                            MiniMusicPlayerBar(
                                state = musicState,
                                onTogglePlayPause = viewModel::toggleMusicPlayPause,
                                onNext = viewModel::skipNextTrack,
                                onExpand = { navController.navigate(DTubeRoutes.NOW_PLAYING) }
                            )
                        }
                        if (!isExpandedScreen) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                topDestinations.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTop(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = TealAccent,
                                            selectedTextColor = TealAccent,
                                            indicatorColor = TealAccent.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier.testTag("nav_${item.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = DTubeRoutes.HOME
                ) {
                    composable(DTubeRoutes.HOME) {
                        HomeScreen(
                            urlInput = urlInput,
                            isAnalyzing = isAnalyzing,
                            analysisResult = analysisResult,
                            downloads = downloads,
                            recentPlays = recentPlays,
                            storageStats = storageStats,
                            blockedCount = settings.totalBlockedRequests,
                            onUrlChange = viewModel::updateUrlInput,
                            onAnalyze = viewModel::analyzeUrl,
                            onClearAnalysis = viewModel::clearAnalysis,
                            onStartDownload = { opt, src ->
                                viewModel.startDownload(opt, src)
                                navigateTop(DTubeRoutes.DOWNLOADS)
                            },
                            onOpenDownloads = { navigateTop(DTubeRoutes.DOWNLOADS) },
                            onOpenMusic = { navigateTop(DTubeRoutes.MUSIC) },
                            onOpenVideos = { navController.navigate(DTubeRoutes.VIDEOS) },
                            onOpenFiles = {
                                viewModel.refreshFiles()
                                navController.navigate(DTubeRoutes.FILES)
                            },
                            onOpenShields = { navController.navigate(DTubeRoutes.SHIELDS) },
                            onOpenBrowserWithUrl = { url ->
                                pendingBrowserUrl = url
                                navigateTop(DTubeRoutes.BROWSER)
                            },
                            onPlayRecent = { recent ->
                                if (recent.mediaType == "VIDEO") {
                                    openVideoPlayer(recent.mediaKey, recent.title)
                                } else {
                                    val t = audioTracks.firstOrNull { it.uri == recent.mediaKey } ?: AudioTrack(
                                        id = recent.mediaKey.hashCode().toLong(),
                                        uri = recent.mediaKey,
                                        title = recent.title,
                                        artist = recent.subtitle,
                                        album = "Recent",
                                        albumId = -1L,
                                        artworkUri = recent.artworkUri,
                                        folderName = "Recent",
                                        durationMs = recent.durationMs,
                                        sizeBytes = 0L,
                                        mimeType = "audio/*",
                                        dateAddedSec = 0L
                                    )
                                    viewModel.playAudioTrack(t, audioTracks.ifEmpty { listOf(t) })
                                }
                            },
                            onOpenDownloadItem = { dl ->
                                if (dl.status == DownloadStatus.COMPLETED) {
                                    openCompletedDownload(dl)
                                } else {
                                    navigateTop(DTubeRoutes.DOWNLOADS)
                                }
                            }
                        )
                    }

                    composable(DTubeRoutes.BROWSER) {
                        BrowserScreen(
                            initialUrl = pendingBrowserUrl,
                            settings = settings,
                            history = history,
                            historyDao = viewModel.browserHistoryDao,
                            shieldsEngine = viewModel.shieldsEngine,
                            onOpenShields = { navController.navigate(DTubeRoutes.SHIELDS) },
                            onAnalyzeMediaUrl = { url ->
                                viewModel.updateUrlInput(url)
                                viewModel.analyzeUrl(url)
                                navigateTop(DTubeRoutes.HOME)
                            },
                            onShowMessage = viewModel::showMessage
                        )
                    }

                    composable(DTubeRoutes.DOWNLOADS) {
                        DownloadsScreen(
                            downloads = downloads,
                            onPause = viewModel::pauseDownload,
                            onResume = viewModel::resumeDownload,
                            onRetry = viewModel::retryDownload,
                            onCancel = viewModel::cancelDownload,
                            onDelete = { dl -> viewModel.deleteDownload(dl, deleteFile = false) },
                            onOpenItem = { dl -> openCompletedDownload(dl) },
                            onOpenFileManager = {
                                viewModel.refreshFiles()
                                navController.navigate(DTubeRoutes.FILES)
                            }
                        )
                    }

                    composable(DTubeRoutes.MUSIC) {
                        MusicScreen(
                            tracks = audioTracks,
                            isScanning = isScanningAudio,
                            hasPermission = viewModel.mediaScanner.hasAudioPermission(),
                            favorites = favorites,
                            recentPlays = recentPlays,
                            playlists = playlists,
                            playerState = musicState,
                            observePlaylistTracks = viewModel::observePlaylistTracks,
                            onPermissionGranted = viewModel::refreshAudioLibrary,
                            onPickAudioUri = viewModel::playPickedAudioUri,
                            onRefresh = viewModel::refreshAudioLibrary,
                            onPlayTrack = viewModel::playAudioTrack,
                            onAddToQueue = viewModel::addToMusicQueue,
                            onToggleFavorite = { track ->
                                viewModel.toggleFavorite(
                                    mediaKey = track.uri,
                                    title = track.title,
                                    subtitle = track.artist,
                                    mediaType = "AUDIO",
                                    durationMs = track.durationMs,
                                    artworkUri = track.artworkUri
                                )
                            },
                            onCreatePlaylist = viewModel::createPlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                            onRemovePlaylistTrack = viewModel::removeTrackFromPlaylist,
                            onExpandPlayer = { navController.navigate(DTubeRoutes.NOW_PLAYING) }
                        )
                    }

                    composable(DTubeRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            onThemeChange = viewModel::setThemeMode,
                            onDownloadFolderSelected = viewModel::setDownloadFolder,
                            onQualityChange = viewModel::setDefaultVideoQuality,
                            onToggleNotifications = viewModel::setDownloadNotifications,
                            onToggleResumeVideo = viewModel::setResumeVideoPosition,
                            onToggleHeadsetPause = viewModel::setPauseOnHeadsetDisconnect,
                            onSpeedChange = viewModel::setDefaultPlaybackSpeed,
                            onToggleJavascript = viewModel::setJavascriptEnabled,
                            onToggleSafeBrowsing = viewModel::setSafeBrowsingEnabled,
                            onOpenShields = { navController.navigate(DTubeRoutes.SHIELDS) },
                            onClearCache = viewModel::clearAppCache,
                            onClearHistory = viewModel::clearBrowsingData
                        )
                    }

                    composable(DTubeRoutes.VIDEOS) {
                        VideoLibraryScreen(
                            videos = videoItems,
                            isScanning = isScanningVideos,
                            hasPermission = viewModel.mediaScanner.hasVideoPermission(),
                            favorites = favorites,
                            recentPlays = recentPlays,
                            mediaScanner = viewModel.mediaScanner,
                            onPermissionGranted = viewModel::refreshVideoLibrary,
                            onRefresh = viewModel::refreshVideoLibrary,
                            onPlayVideo = ::openVideoPlayer,
                            onToggleFavorite = { video ->
                                viewModel.toggleFavorite(
                                    mediaKey = video.uri,
                                    title = video.title,
                                    subtitle = video.folderName,
                                    mediaType = "VIDEO",
                                    durationMs = video.durationMs
                                )
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(DTubeRoutes.FILES) {
                        FileManagerScreen(
                            files = managedFiles,
                            storageStats = storageStats,
                            currentFolderLabel = settings.downloadFolderLabel,
                            onSelectSafFolder = viewModel::setDownloadFolder,
                            onPlayMedia = { file ->
                                if (file.category == FileCategory.VIDEOS) {
                                    openVideoPlayer(file.uriString, file.name)
                                } else {
                                    val t = AudioTrack(
                                        id = file.id.hashCode().toLong(),
                                        uri = file.uriString,
                                        title = file.name.substringBeforeLast('.'),
                                        artist = "D Tube File",
                                        album = "Files",
                                        albumId = -1L,
                                        artworkUri = null,
                                        folderName = "Files",
                                        durationMs = 0L,
                                        sizeBytes = file.sizeBytes,
                                        mimeType = file.mimeType,
                                        dateAddedSec = file.lastModifiedMs / 1000L
                                    )
                                    viewModel.playAudioTrack(t, listOf(t))
                                    navController.navigate(DTubeRoutes.NOW_PLAYING)
                                }
                            },
                            onRenameFile = viewModel::renameManagedFile,
                            onDeleteFile = viewModel::deleteManagedFile,
                            onRefresh = viewModel::refreshFiles,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(DTubeRoutes.SHIELDS) {
                        ShieldsScreen(
                            settings = settings,
                            domains = blockedDomains,
                            onToggleShields = viewModel::setShieldsEnabled,
                            onToggleTrackers = viewModel::setBlockTrackers,
                            onToggleDomain = viewModel::toggleBlockedDomain,
                            onAddCustomDomain = viewModel::addCustomBlockedDomain,
                            onDeleteCustomDomain = viewModel::deleteCustomBlockedDomain,
                            onResetStats = viewModel::resetShieldsStats,
                            onClearBrowsingData = viewModel::clearBrowsingData,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(DTubeRoutes.NOW_PLAYING) {
                        val track = musicState.currentTrack
                        val isFav = track != null && favorites.any { it.mediaKey == track.uri }
                        FullScreenNowPlaying(
                            state = musicState,
                            isFavorite = isFav,
                            onCollapse = { navController.popBackStack() },
                            onTogglePlayPause = viewModel::toggleMusicPlayPause,
                            onNext = viewModel::skipNextTrack,
                            onPrevious = viewModel::skipPrevTrack,
                            onSeekTo = viewModel::seekMusicTo,
                            onToggleShuffle = viewModel::toggleMusicShuffle,
                            onCycleRepeat = viewModel::cycleMusicRepeat,
                            onSetSpeed = viewModel::setMusicSpeed,
                            onToggleFavorite = {
                                track?.let {
                                    viewModel.toggleFavorite(
                                        mediaKey = it.uri,
                                        title = it.title,
                                        subtitle = it.artist,
                                        mediaType = "AUDIO",
                                        durationMs = it.durationMs,
                                        artworkUri = it.artworkUri
                                    )
                                }
                            },
                            onStartSleepTimer = viewModel::startSleepTimer,
                            onCancelSleepTimer = viewModel::cancelSleepTimer,
                            onJumpToQueueIndex = viewModel::jumpToMusicQueueIndex,
                            onRemoveFromQueue = viewModel::removeFromMusicQueue
                        )
                    }

                    composable(
                        route = "${DTubeRoutes.VIDEO_PLAYER}?uri={uri}&title={title}",
                        arguments = listOf(
                            navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                            navArgument("title") { type = NavType.StringType; defaultValue = "Video" }
                        )
                    ) { backStackEntry ->
                        val uri = backStackEntry.arguments?.getString("uri") ?: ""
                        val title = backStackEntry.arguments?.getString("title") ?: "Video"
                        VideoPlayerScreen(
                            videoUri = uri,
                            videoTitle = title,
                            resumeLastPosition = settings.resumeVideoPosition,
                            defaultSpeed = settings.defaultPlaybackSpeed,
                            isInPipMode = isInPipMode,
                            mediaLibraryDao = viewModel.mediaLibraryDao,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
