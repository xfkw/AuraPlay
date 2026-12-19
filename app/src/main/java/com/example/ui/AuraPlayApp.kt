package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.MediaItemEntity
import com.example.data.local.MediaType
import com.example.data.local.ThirdPartySourceType
import com.example.data.network.AppUpdateCheckState
import com.example.ui.car.CarModeScreen
import com.example.ui.components.AboutAndUpdateSheet
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.CloudAccountSheet
import com.example.ui.components.FoldersManagerSheet
import com.example.ui.components.GeminiAiAssistantSheet
import com.example.ui.components.LyricsEditorSheet
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.Mp3RingtoneTrimmerSheet
import com.example.ui.components.PlaylistNameDialog
import com.example.ui.components.ThemePickerSheet
import com.example.ui.components.VideoToMp3Sheet
import com.example.ui.player.AudioPlayerScreen
import com.example.ui.player.EqualizerBottomSheet
import com.example.ui.player.PlaybackQueueSheet
import com.example.ui.player.SleepTimerBottomSheet
import com.example.ui.player.SpeedSelectorSheet
import com.example.ui.player.VideoPlayerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MusicLibraryScreen
import com.example.ui.screens.NetworkScreen
import com.example.ui.screens.PlaylistDetailTarget
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.VideoLibraryScreen
import com.example.ui.viewmodel.CloudSyncViewModel
import com.example.ui.viewmodel.CloudUiState
import com.example.ui.viewmodel.GeminiAiViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.NetworkAndToolsViewModel
import com.example.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object MusicRoute
@Serializable data object VideoRoute
@Serializable data object NetworkRoute
@Serializable data object PlaylistsRoute
@Serializable data object AudioPlayerRoute
@Serializable data object VideoPlayerRoute

private data class TopTabItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AuraPlayApp(
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    networkToolsViewModel: NetworkAndToolsViewModel,
    cloudSyncViewModel: CloudSyncViewModel?,
    geminiAiViewModel: GeminiAiViewModel,
    isCloudSignedIn: Boolean,
    isGoogleSigningIn: Boolean,
    googleSignInError: String?,
    userDisplayName: String,
    userEmail: String,
    onRequestGoogleSignIn: () -> Unit,
    onSwitchToLocalMode: () -> Unit,
    onSignOut: () -> Unit,
    isInPipMode: Boolean,
    onRequestEnterPip: () -> Unit,
    onVideoScreenStateChanged: (Boolean) -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val themeStyle by libraryViewModel.themeStyle.collectAsStateWithLifecycle()
    val isMatchingMetadata by libraryViewModel.isMatchingMetadata.collectAsStateWithLifecycle()
    val githubRepoUrl by libraryViewModel.githubRepoUrl.collectAsStateWithLifecycle()
    val autoCheckUpdates by libraryViewModel.autoCheckUpdates.collectAsStateWithLifecycle()
    val useGithubMirror by libraryViewModel.useGithubMirror.collectAsStateWithLifecycle()
    val hasGithubToken by libraryViewModel.hasGithubToken.collectAsStateWithLifecycle()
    val updateCheckState by libraryViewModel.updateCheckState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val media3Player by playerViewModel.player.collectAsStateWithLifecycle()
    val eqState by playerViewModel.equalizerState.collectAsStateWithLifecycle()
    val sleepTimerState by playerViewModel.sleepTimerState.collectAsStateWithLifecycle()
    val visualizerBands by playerViewModel.visualizerBands.collectAsStateWithLifecycle()

    val networkServers by networkToolsViewModel.servers.collectAsStateWithLifecycle()
    val networkBrowserState by networkToolsViewModel.browserState.collectAsStateWithLifecycle()
    val customSources by networkToolsViewModel.customSources.collectAsStateWithLifecycle()
    val thirdPartyState by networkToolsViewModel.thirdPartyState.collectAsStateWithLifecycle()
    val installedPlugins by networkToolsViewModel.installedPlugins.collectAsStateWithLifecycle()
    val isImportingPlugin by networkToolsViewModel.isImportingPlugin.collectAsStateWithLifecycle()
    val conversionState by networkToolsViewModel.conversionState.collectAsStateWithLifecycle()
    val trimmerState by networkToolsViewModel.trimmerState.collectAsStateWithLifecycle()

    val emptyFavFlow = remember { MutableStateFlow<CloudUiState<List<com.example.firebase.CloudFavorite>>>(CloudUiState.Success(emptyList())) }
    val emptySrcFlow = remember { MutableStateFlow<CloudUiState<List<com.example.firebase.CloudAudioSource>>>(CloudUiState.Success(emptyList())) }
    val emptyNotesFlow = remember { MutableStateFlow<CloudUiState<List<com.example.firebase.AiMusicNote>>>(CloudUiState.Success(emptyList())) }
    val emptySyncFlow = remember { MutableStateFlow(false) }

    val cloudFavoritesState by (cloudSyncViewModel?.favoritesState ?: emptyFavFlow).collectAsStateWithLifecycle()
    val cloudSourcesState by (cloudSyncViewModel?.sourcesState ?: emptySrcFlow).collectAsStateWithLifecycle()
    val cloudAiNotesState by (cloudSyncViewModel?.aiNotesState ?: emptyNotesFlow).collectAsStateWithLifecycle()
    val isCloudSyncing by (cloudSyncViewModel?.isSyncing ?: emptySyncFlow).collectAsStateWithLifecycle()
    val geminiAiState by geminiAiViewModel.uiState.collectAsStateWithLifecycle()

    var playlistDetailTarget by remember { mutableStateOf<PlaylistDetailTarget?>(null) }
    var addToPlaylistMedia by remember { mutableStateOf<MediaItemEntity?>(null) }
    var videoToConvert by remember { mutableStateOf<MediaItemEntity?>(null) }
    var audioToTrim by remember { mutableStateOf<MediaItemEntity?>(null) }
    var showCreatePlaylistForMedia by remember { mutableStateOf(false) }
    var showFoldersSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showThemePickerSheet by remember { mutableStateOf(false) }
    var showLyricsEditorSheet by remember { mutableStateOf(false) }
    var showAiAssistantSheet by remember { mutableStateOf(false) }
    var showCloudAccountSheet by remember { mutableStateOf(false) }
    var showAboutUpdateSheet by remember { mutableStateOf(false) }
    var dismissedUpdateTag by remember { mutableStateOf<String?>(null) }
    var manualCarModePreview by remember { mutableStateOf(false) }
    var requestedNotificationPerm by remember { mutableStateOf(false) }

    // Scan local media ONLY on first launch ever, seed built-in open audio sources, and run optional update check
    LaunchedEffect(Unit) {
        libraryViewModel.runAutoScanOnStartup()
        networkToolsViewModel.seedBuiltInSourcesIfNeeded()
        libraryViewModel.runStartupUpdateCheckIfEnabled()
    }

    // Automatically match missing cover art & synced LRC lyrics in the background when a track starts playing
    LaunchedEffect(playerState.currentMedia?.uri) {
        val current = playerState.currentMedia ?: return@LaunchedEffect
        if (current.mediaType == MediaType.AUDIO &&
            (current.thumbnailPath.isNullOrBlank() || current.lyricsText.isNullOrBlank())
        ) {
            libraryViewModel.matchOnlineCoverAndLyrics(
                media = current,
                silent = true,
                forceRefresh = false
            ) { thumb, lrc ->
                playerViewModel.updateCurrentTrackMetadata(current.uri, thumb, lrc)
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri -> uri?.let { libraryViewModel.importFolder(it) } }
    )

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) libraryViewModel.importFiles(uris, MediaType.AUDIO)
        }
    )

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30),
        onResult = { uris ->
            if (uris.isNotEmpty()) libraryViewModel.importFiles(uris, MediaType.VIDEO)
        }
    )

    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            val currentUri = playerState.currentMedia?.uri
            if (uri != null && currentUri != null) {
                libraryViewModel.importLyricsFile(currentUri, uri) { loaded ->
                    if (!loaded.isNullOrBlank()) {
                        playerViewModel.updateCurrentTrackLyrics(loaded)
                        showLyricsEditorSheet = false
                    }
                }
            }
        }
    )

    val pluginFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            uri?.let { networkToolsViewModel.importPluginFromUri(it) }
        }
    )

    val launchFolderImport = { folderPickerLauncher.launch(null) }
    val launchMusicImport = { audioPickerLauncher.launch(arrayOf("audio/*")) }
    val launchVideoImport = {
        videoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    val openAudioTrimmer: (MediaItemEntity) -> Unit = { audio ->
        playerViewModel.pausePlayback()
        networkToolsViewModel.prepareTrimmer(audio)
        audioToTrim = audio
    }

    val openVideoConverter: (MediaItemEntity) -> Unit = { video ->
        networkToolsViewModel.resetConversionState()
        videoToConvert = video
    }

    val playQueueAndRequestNotif: (List<MediaItemEntity>, Int) -> Unit = { queue, index ->
        if (!requestedNotificationPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestedNotificationPerm = true
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val target = queue.getOrNull(index)
        if (target?.mediaType == MediaType.VIDEO) {
            manualCarModePreview = false
        }
        playerViewModel.playQueue(queue, index, openPlayerScreen = true)
    }

    LaunchedEffect(Unit) {
        libraryViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(Unit) {
        playerViewModel.playerToast.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(Unit) {
        networkToolsViewModel.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(cloudSyncViewModel) {
        cloudSyncViewModel?.events?.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(Unit) {
        playerViewModel.openFullPlayerEvent.collect { type ->
            val targetRoute: Any = if (type == MediaType.VIDEO) VideoPlayerRoute else AudioPlayerRoute
            navController.navigate(targetRoute) {
                launchSingleTop = true
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isFullPlayer = currentDestination?.hasRoute<AudioPlayerRoute>() == true ||
        currentDestination?.hasRoute<VideoPlayerRoute>() == true
    val isOnVideoScreen = currentDestination?.hasRoute<VideoPlayerRoute>() == true

    LaunchedEffect(isOnVideoScreen) {
        onVideoScreenStateChanged(isOnVideoScreen)
    }

    val tabs = remember {
        listOf(
            TopTabItem(HomeRoute, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            TopTabItem(MusicRoute, R.string.nav_music, Icons.Filled.MusicNote, Icons.Outlined.MusicNote, "nav_music"),
            TopTabItem(VideoRoute, R.string.nav_video, Icons.Filled.Movie, Icons.Outlined.Movie, "nav_video"),
            TopTabItem(NetworkRoute, R.string.nav_network, Icons.Filled.Cloud, Icons.Outlined.Cloud, "nav_network"),
            TopTabItem(PlaylistsRoute, R.string.nav_playlists, Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic, "nav_playlists")
        )
    }

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Landscape automatically activates adaptive Car Headunit Mode across all car resolutions
        // (unless actively watching a fullscreen video or in PiP)
        val isAutoLandscapeCar = maxWidth > maxHeight && maxWidth >= 560.dp && !isOnVideoScreen && !isInPipMode
        val showCarMode = (isAutoLandscapeCar || manualCarModePreview) && !isOnVideoScreen && !isInPipMode

        if (showCarMode) {
            CarModeScreen(
                libraryState = libraryState,
                playerState = playerState,
                visualizerBands = visualizerBands,
                eqState = eqState,
                sleepTimerState = sleepTimerState,
                themeStyle = themeStyle,
                servers = networkServers,
                customSources = customSources,
                isManualPreview = manualCarModePreview && !isAutoLandscapeCar,
                onExitManualPreview = { manualCarModePreview = false },
                onTogglePlayPause = playerViewModel::togglePlayPause,
                onNext = playerViewModel::skipNext,
                onPrevious = playerViewModel::skipPrevious,
                onSeekTo = playerViewModel::seekTo,
                onSelectQueueIndex = playerViewModel::playQueueIndex,
                onToggleFavorite = playerViewModel::toggleFavoriteCurrent,
                onPlayQueue = { queue, idx ->
                    val target = queue.getOrNull(idx)
                    if (target?.mediaType == MediaType.VIDEO) {
                        manualCarModePreview = false
                        playQueueAndRequestNotif(queue, idx)
                    } else {
                        playerViewModel.playQueue(queue, idx, openPlayerScreen = false)
                    }
                },
                onOpenLyricsEditor = {
                    if (playerState.currentMedia != null) showLyricsEditorSheet = true
                },
                onOpenThemePicker = { showThemePickerSheet = true },
                onOpenEqualizer = { showEqualizerSheet = true },
                onOpenSleepTimer = { showSleepTimerSheet = true },
                onImportFolder = launchFolderImport,
                onOpenNetworkTab = {
                    manualCarModePreview = false
                    navigateToTab(NetworkRoute)
                },
                onQuickPlayCustomSource = { src ->
                    if (src.sourceType == ThirdPartySourceType.DIRECT_STREAM) {
                        val streamItem = MediaItemEntity(
                            uri = src.endpointUrl,
                            mediaType = MediaType.AUDIO,
                            title = src.name,
                            artist = "在线电台 / 直链",
                            album = src.name,
                            folderName = src.name,
                            folderTreeUri = null,
                            durationMs = 0L
                        )
                        playerViewModel.playQueue(listOf(streamItem), 0, openPlayerScreen = false)
                    } else {
                        manualCarModePreview = false
                        networkToolsViewModel.openCustomSource(src)
                        navigateToTab(NetworkRoute)
                    }
                }
            )
        } else {
            val useRail = maxWidth >= 600.dp && !isFullPlayer && !isInPipMode
            val showMiniPlayer = !isFullPlayer && !isInPipMode && playerState.currentMedia != null
            val miniPlayerBottomReserve = if (showMiniPlayer) 80.dp else 0.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = if (isFullPlayer) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!isFullPlayer && !useRail && !isInPipMode) {
                            Column {
                                if (showMiniPlayer) {
                                    playerState.currentMedia?.let { media ->
                                        MiniPlayerBar(
                                            media = media,
                                            isPlaying = playerState.isPlaying,
                                            positionMs = playerState.positionMs,
                                            durationMs = playerState.durationMs,
                                            onExpand = {
                                                val target: Any = if (media.mediaType == MediaType.VIDEO) {
                                                    VideoPlayerRoute
                                                } else {
                                                    AudioPlayerRoute
                                                }
                                                navController.navigate(target) { launchSingleTop = true }
                                            },
                                            onTogglePlayPause = playerViewModel::togglePlayPause,
                                            onNext = playerViewModel::skipNext
                                        )
                                    }
                                }
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    tabs.forEach { tab ->
                                        val selected = currentDestination?.hasRoute(tab.route::class) == true
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateToTab(tab.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = stringResource(tab.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(tab.labelRes)) },
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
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
                            startDestination = HomeRoute,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    libraryState = libraryState,
                                    currentMediaUri = playerState.currentMedia?.uri,
                                    onImportFolder = launchFolderImport,
                                    onImportMusic = launchMusicImport,
                                    onImportVideo = launchVideoImport,
                                    onManualScan = libraryViewModel::manualScanLocalMedia,
                                    onOpenAiAssistant = { showAiAssistantSheet = true },
                                    onOpenCloudAccount = { showCloudAccountSheet = true },
                                    onOpenAboutSheet = { showAboutUpdateSheet = true },
                                    hasUpdateAvailable = updateCheckState is AppUpdateCheckState.Available,
                                    isCloudSignedIn = isCloudSignedIn,
                                    onOpenFoldersSheet = { showFoldersSheet = true },
                                    onOpenEqualizerSheet = { showEqualizerSheet = true },
                                    onOpenThemePicker = { showThemePickerSheet = true },
                                    onOpenCarModePreview = { manualCarModePreview = true },
                                    onOpenFavorites = {
                                        playlistDetailTarget = PlaylistDetailTarget.Favorites
                                        navigateToTab(PlaylistsRoute)
                                    },
                                    onPlayQueue = playQueueAndRequestNotif,
                                    onToggleFavorite = libraryViewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistMedia = it },
                                    onTrimRingtone = openAudioTrimmer,
                                    onRemoveMedia = libraryViewModel::removeMedia,
                                    contentBottomPadding = if (useRail) miniPlayerBottomReserve else 8.dp
                                )
                            }

                            composable<MusicRoute> {
                                MusicLibraryScreen(
                                    libraryState = libraryState,
                                    currentMediaUri = playerState.currentMedia?.uri,
                                    onSearchChange = libraryViewModel::setSearchQuery,
                                    onFilterChange = libraryViewModel::setMusicFilter,
                                    onImportMusic = launchMusicImport,
                                    onImportFolder = launchFolderImport,
                                    onManualScan = libraryViewModel::manualScanLocalMedia,
                                    onPlayQueue = playQueueAndRequestNotif,
                                    onShufflePlay = { list ->
                                        if (list.isNotEmpty()) playQueueAndRequestNotif(list.shuffled(), 0)
                                    },
                                    onToggleFavorite = libraryViewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistMedia = it },
                                    onTrimRingtone = openAudioTrimmer,
                                    onRemoveMedia = libraryViewModel::removeMedia,
                                    contentBottomPadding = if (useRail) miniPlayerBottomReserve else 8.dp
                                )
                            }

                            composable<VideoRoute> {
                                VideoLibraryScreen(
                                    libraryState = libraryState,
                                    currentMediaUri = playerState.currentMedia?.uri,
                                    onSearchChange = libraryViewModel::setSearchQuery,
                                    onSortChange = libraryViewModel::setVideoSort,
                                    onFolderFilterChange = libraryViewModel::setSelectedFolderFilter,
                                    onImportVideo = launchVideoImport,
                                    onImportFolder = launchFolderImport,
                                    onManualScan = libraryViewModel::manualScanLocalMedia,
                                    onPlayQueue = playQueueAndRequestNotif,
                                    onToggleFavorite = libraryViewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistMedia = it },
                                    onConvertToMp3 = openVideoConverter,
                                    onRemoveMedia = libraryViewModel::removeMedia,
                                    contentBottomPadding = if (useRail) miniPlayerBottomReserve else 8.dp
                                )
                            }

                            composable<NetworkRoute> {
                                NetworkScreen(
                                    servers = networkServers,
                                    browserState = networkBrowserState,
                                    customSources = customSources,
                                    thirdPartyState = thirdPartyState,
                                    installedPlugins = installedPlugins,
                                    isImportingPlugin = isImportingPlugin,
                                    onOpenServer = networkToolsViewModel::openServer,
                                    onNavigateUp = networkToolsViewModel::navigateUpDirectory,
                                    onOpenDirectory = networkToolsViewModel::openDirectory,
                                    onRefreshDirectory = networkToolsViewModel::refreshCurrentDirectory,
                                    onPlayRemoteEntry = { entry ->
                                        networkToolsViewModel.buildRemoteQueue(entry)?.let { (queue, idx) ->
                                            playQueueAndRequestNotif(queue, idx)
                                        }
                                    },
                                    onSaveServer = { id, name, proto, host, port, share, path, domain, user, pwd, keep ->
                                        networkToolsViewModel.saveServer(
                                            id = id,
                                            name = name,
                                            protocol = proto,
                                            hostOrUrl = host,
                                            port = port,
                                            shareName = share,
                                            basePath = path,
                                            domain = domain,
                                            username = user,
                                            password = pwd,
                                            keepExistingPasswordIfBlank = keep
                                        )
                                    },
                                    onTestConnection = networkToolsViewModel::testServerConnection,
                                    onClearTestMessage = networkToolsViewModel::clearTestMessage,
                                    onDeleteServer = networkToolsViewModel::deleteServer,
                                    onOpenCustomSource = networkToolsViewModel::openCustomSource,
                                    onCloseCustomSource = networkToolsViewModel::closeCustomSource,
                                    onUpdateCustomSourceQuery = networkToolsViewModel::updateCustomSourceQuery,
                                    onSearchCustomSource = networkToolsViewModel::searchCustomSource,
                                    onRefreshCustomSource = networkToolsViewModel::refreshCustomSource,
                                    onPlayThirdPartyTrack = { track ->
                                        networkToolsViewModel.resolveAndBuildThirdPartyQueue(track) { queue, idx ->
                                            playQueueAndRequestNotif(queue, idx)
                                        }
                                    },
                                    onSaveCustomSource = { id, name, type, url, hName, hVal, keep, playTpl, lyricTpl ->
                                        networkToolsViewModel.saveCustomSource(
                                            id = id,
                                            name = name,
                                            sourceType = type,
                                            endpointUrl = url,
                                            headerName = hName,
                                            headerValue = hVal,
                                            keepExistingHeaderIfBlank = keep,
                                            playUrlTemplate = playTpl,
                                            lyricUrlTemplate = lyricTpl
                                        )
                                    },
                                    onDeleteCustomSource = networkToolsViewModel::deleteCustomSource,
                                    onImportPluginUrl = networkToolsViewModel::importPluginFromUrl,
                                    onImportPluginFile = {
                                        pluginFilePickerLauncher.launch(
                                            arrayOf("application/json", "application/zip", "text/plain", "*/*")
                                        )
                                    },
                                    onTogglePlugin = networkToolsViewModel::setPluginEnabled,
                                    onDeletePlugin = networkToolsViewModel::deletePlugin,
                                    contentBottomPadding = if (useRail) miniPlayerBottomReserve else 8.dp
                                )
                            }

                            composable<PlaylistsRoute> {
                                PlaylistsScreen(
                                    libraryState = libraryState,
                                    currentMediaUri = playerState.currentMedia?.uri,
                                    activeDetail = playlistDetailTarget,
                                    onOpenDetail = { playlistDetailTarget = it },
                                    observePlaylistItems = libraryViewModel::observePlaylistItems,
                                    onCreatePlaylist = libraryViewModel::createPlaylist,
                                    onRenamePlaylist = libraryViewModel::renamePlaylist,
                                    onDeletePlaylist = libraryViewModel::deletePlaylist,
                                    onRemoveFromPlaylist = libraryViewModel::removeMediaFromPlaylist,
                                    onPlayQueue = playQueueAndRequestNotif,
                                    onShufflePlay = { list ->
                                        if (list.isNotEmpty()) playQueueAndRequestNotif(list.shuffled(), 0)
                                    },
                                    onToggleFavorite = libraryViewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistMedia = it },
                                    contentBottomPadding = if (useRail) miniPlayerBottomReserve else 8.dp
                                )
                            }

                            composable<AudioPlayerRoute> {
                                AudioPlayerScreen(
                                    uiState = playerState,
                                    visualizerBands = visualizerBands,
                                    eqState = eqState,
                                    sleepTimerState = sleepTimerState,
                                    onCollapse = { navController.popBackStack() },
                                    onTogglePlayPause = playerViewModel::togglePlayPause,
                                    onSeekTo = playerViewModel::seekTo,
                                    onSelectQueueIndex = playerViewModel::playQueueIndex,
                                    onNext = playerViewModel::skipNext,
                                    onPrevious = playerViewModel::skipPrevious,
                                    onCycleRepeat = playerViewModel::cycleRepeatMode,
                                    onToggleShuffle = playerViewModel::toggleShuffle,
                                    onToggleFavorite = playerViewModel::toggleFavoriteCurrent,
                                    onOpenLyricsEditor = { showLyricsEditorSheet = true },
                                    onAutoMatchMetadata = {
                                        playerState.currentMedia?.let { cur ->
                                            libraryViewModel.matchOnlineCoverAndLyrics(
                                                media = cur,
                                                silent = false,
                                                forceRefresh = true
                                            ) { thumb, lrc ->
                                                playerViewModel.updateCurrentTrackMetadata(cur.uri, thumb, lrc)
                                            }
                                        }
                                    },
                                    isMatchingMetadata = isMatchingMetadata,
                                    onOpenCarModePreview = { manualCarModePreview = true },
                                    onOpenEqualizer = { showEqualizerSheet = true },
                                    onOpenSleepTimer = { showSleepTimerSheet = true },
                                    onOpenQueue = { showQueueSheet = true },
                                    onOpenSpeed = { showSpeedSheet = true },
                                    onAddToPlaylist = {
                                        playerState.currentMedia?.let { addToPlaylistMedia = it }
                                    },
                                    onTrimRingtone = {
                                        playerState.currentMedia?.let { openAudioTrimmer(it) }
                                    },
                                    onSwitchToVideoView = {
                                        navController.navigate(VideoPlayerRoute) {
                                            popUpTo<AudioPlayerRoute> { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            }

                            composable<VideoPlayerRoute> {
                                VideoPlayerScreen(
                                    player = media3Player,
                                    uiState = playerState,
                                    sleepTimerState = sleepTimerState,
                                    isInPipMode = isInPipMode,
                                    onBack = { navController.popBackStack() },
                                    onTogglePlayPause = playerViewModel::togglePlayPause,
                                    onSeekTo = playerViewModel::seekTo,
                                    onSeekBy = playerViewModel::seekBy,
                                    onNext = playerViewModel::skipNext,
                                    onPrevious = playerViewModel::skipPrevious,
                                    onSetFastForward2x = playerViewModel::setTemporaryFastSpeed,
                                    onCycleAspectMode = playerViewModel::cycleVideoAspectMode,
                                    onOpenSpeed = { showSpeedSheet = true },
                                    onOpenSleepTimer = { showSleepTimerSheet = true },
                                    onSwitchToAudioMode = {
                                        navController.navigate(AudioPlayerRoute) {
                                            popUpTo<VideoPlayerRoute> { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onEnterPip = onRequestEnterPip
                                )
                            }
                        }

                        if (useRail && showMiniPlayer) {
                            playerState.currentMedia?.let { media ->
                                MiniPlayerBar(
                                    media = media,
                                    isPlaying = playerState.isPlaying,
                                    positionMs = playerState.positionMs,
                                    durationMs = playerState.durationMs,
                                    onExpand = {
                                        val target: Any = if (media.mediaType == MediaType.VIDEO) {
                                            VideoPlayerRoute
                                        } else {
                                            AudioPlayerRoute
                                        }
                                        navController.navigate(target) { launchSingleTop = true }
                                    },
                                    onTogglePlayPause = playerViewModel::togglePlayPause,
                                    onNext = playerViewModel::skipNext,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Theme Style Picker Sheet (5 Curated Themes)
    if (showThemePickerSheet) {
        ThemePickerSheet(
            currentStyle = themeStyle,
            onSelectStyle = libraryViewModel::setThemeStyle,
            onDismiss = { showThemePickerSheet = false }
        )
    }

    // Synced Lyrics Import / Editor Sheet
    if (showLyricsEditorSheet) {
        val current = playerState.currentMedia
        if (current != null) {
            LyricsEditorSheet(
                trackTitle = current.title,
                initialLyrics = current.lyricsText.orEmpty(),
                isMatchingOnline = isMatchingMetadata,
                onAutoMatchOnline = {
                    libraryViewModel.matchOnlineCoverAndLyrics(
                        media = current,
                        silent = false,
                        forceRefresh = true
                    ) { thumb, lrc ->
                        playerViewModel.updateCurrentTrackMetadata(current.uri, thumb, lrc)
                    }
                },
                onImportLrcFile = {
                    lrcPickerLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                },
                onSaveLyrics = { text ->
                    playerViewModel.updateCurrentTrackLyrics(text)
                    libraryViewModel.saveLyricsText(current.uri, text)
                },
                onDismiss = { showLyricsEditorSheet = false }
            )
        }
    }

    // Video -> MP3 Converter Sheet
    videoToConvert?.let { video ->
        VideoToMp3Sheet(
            video = video,
            state = conversionState,
            onDismiss = {
                networkToolsViewModel.resetConversionState()
                videoToConvert = null
            },
            onStartConvert = { outName, bitrate ->
                networkToolsViewModel.startVideoToMp3(video, outName, bitrate)
            },
            onCancelConvert = networkToolsViewModel::cancelConversion,
            onPlayConvertedMp3 = { mp3Item ->
                videoToConvert = null
                playQueueAndRequestNotif(listOf(mp3Item), 0)
            },
            onTrimConvertedMp3 = { mp3Item ->
                videoToConvert = null
                openAudioTrimmer(mp3Item)
            }
        )
    }

    // MP3 Trimmer & Ringtone Maker Sheet
    audioToTrim?.let { audio ->
        Mp3RingtoneTrimmerSheet(
            audio = audio,
            state = trimmerState,
            audioEngine = networkToolsViewModel.audioEngine,
            onDismiss = {
                networkToolsViewModel.stopClipPreview()
                audioToTrim = null
            },
            onStartPreview = { startMs, endMs ->
                networkToolsViewModel.startClipPreview(audio.uri, startMs, endMs)
            },
            onStopPreview = networkToolsViewModel::stopClipPreview,
            onExecuteTrim = { clipName, startMs, endMs, target ->
                networkToolsViewModel.executeTrimAndSave(audio, clipName, startMs, endMs, target)
            }
        )
    }

    // Existing Modals & Bottom Sheets
    addToPlaylistMedia?.let { media ->
        AddToPlaylistSheet(
            media = media,
            playlists = libraryState.playlists,
            onDismiss = { addToPlaylistMedia = null },
            onSelectPlaylist = { summary ->
                libraryViewModel.addMediaToPlaylist(summary.playlist.id, summary.playlist.name, media)
                addToPlaylistMedia = null
            },
            onCreateNewPlaylist = { showCreatePlaylistForMedia = true }
        )
    }

    if (showCreatePlaylistForMedia) {
        PlaylistNameDialog(
            title = stringResource(R.string.action_create_playlist),
            onDismiss = { showCreatePlaylistForMedia = false },
            onConfirm = { name ->
                libraryViewModel.createPlaylist(name)
                showCreatePlaylistForMedia = false
            }
        )
    }

    if (showFoldersSheet) {
        FoldersManagerSheet(
            folders = libraryState.folders,
            onDismiss = { showFoldersSheet = false },
            onImportFolder = {
                showFoldersSheet = false
                launchFolderImport()
            },
            onRescanAll = {
                showFoldersSheet = false
                libraryViewModel.manualScanLocalMedia()
            },
            onPruneInvalid = {
                showFoldersSheet = false
                libraryViewModel.pruneInvalidMedia()
            },
            onRemoveFolder = { folder ->
                libraryViewModel.removeFolder(folder.treeUri, folder.displayName)
            }
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            state = eqState,
            onDismiss = { showEqualizerSheet = false },
            onToggleEnabled = playerViewModel::setEqEnabled,
            onSelectPreset = playerViewModel::selectEqPreset,
            onBandLevelChange = playerViewModel::setEqBandLevel,
            onBassBoostChange = playerViewModel::setBassBoost,
            onReset = playerViewModel::resetEqualizer
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            state = sleepTimerState,
            onDismiss = { showSleepTimerSheet = false },
            onSelectMinutes = playerViewModel::startSleepTimer,
            onSelectEndOfTrack = playerViewModel::startSleepTimerEndOfTrack,
            onCancelTimer = playerViewModel::cancelSleepTimer
        )
    }

    if (showQueueSheet) {
        PlaybackQueueSheet(
            queue = playerState.queue,
            currentIndex = playerState.currentIndex,
            onDismiss = { showQueueSheet = false },
            onSelectIndex = playerViewModel::playQueueIndex
        )
    }

    if (showSpeedSheet) {
        SpeedSelectorSheet(
            currentSpeed = playerState.playbackSpeed,
            onDismiss = { showSpeedSheet = false },
            onSelectSpeed = playerViewModel::setPlaybackSpeed
        )
    }

    if (showAiAssistantSheet) {
        GeminiAiAssistantSheet(
            currentTrack = playerState.currentMedia,
            aiState = geminiAiState,
            isCloudSignedIn = isCloudSignedIn,
            aiNotesState = cloudAiNotesState,
            onAnalyzeTrack = { geminiAiViewModel.analyzeTrack(playerState.currentMedia) },
            onAnalyzeLyrics = { geminiAiViewModel.analyzeLyrics(playerState.currentMedia) },
            onRecommendEq = { geminiAiViewModel.recommendEq(playerState.currentMedia) },
            onAskCustom = { prompt -> geminiAiViewModel.askCustomPrompt(prompt, playerState.currentMedia) },
            onSaveNote = { title, type, prompt, resp ->
                cloudSyncViewModel?.saveAiNote(title, type, prompt, resp)
            },
            onDeleteNote = { id -> cloudSyncViewModel?.deleteAiNote(id) },
            onRequestGoogleSignIn = {
                showAiAssistantSheet = false
                onRequestGoogleSignIn()
            },
            onDismiss = { showAiAssistantSheet = false }
        )
    }

    if (showCloudAccountSheet) {
        CloudAccountSheet(
            isCloudSignedIn = isCloudSignedIn,
            isGoogleSigningIn = isGoogleSigningIn,
            googleSignInError = googleSignInError,
            userDisplayName = userDisplayName,
            userEmail = userEmail,
            isSyncing = isCloudSyncing,
            favoritesState = cloudFavoritesState,
            sourcesState = cloudSourcesState,
            aiNotesState = cloudAiNotesState,
            onBackupFavorites = { cloudSyncViewModel?.syncFavoritesToCloud(libraryState.favorites) },
            onBackupSources = { cloudSyncViewModel?.syncSourcesToCloud(customSources) },
            onDeleteCloudFavorite = { id -> cloudSyncViewModel?.deleteCloudFavorite(id) },
            onDeleteCloudSource = { id -> cloudSyncViewModel?.deleteCloudSource(id) },
            onRequestGoogleSignIn = onRequestGoogleSignIn,
            onSwitchToLocalMode = {
                showCloudAccountSheet = false
                onSwitchToLocalMode()
            },
            onOpenAboutSheet = {
                showCloudAccountSheet = false
                showAboutUpdateSheet = true
            },
            onSignOut = {
                showCloudAccountSheet = false
                onSignOut()
            },
            onDismiss = { showCloudAccountSheet = false }
        )
    }

    val availableUpdate = (updateCheckState as? AppUpdateCheckState.Available)?.release
    if (availableUpdate != null && !showAboutUpdateSheet && dismissedUpdateTag != availableUpdate.tagName) {
        UpdateAvailableDialog(
            release = availableUpdate,
            useGithubMirror = useGithubMirror,
            onOpenDetails = {
                dismissedUpdateTag = availableUpdate.tagName
                showAboutUpdateSheet = true
            },
            onDismiss = {
                dismissedUpdateTag = availableUpdate.tagName
            }
        )
    }

    if (showAboutUpdateSheet) {
        AboutAndUpdateSheet(
            githubRepoUrl = githubRepoUrl,
            autoCheckUpdates = autoCheckUpdates,
            useGithubMirror = useGithubMirror,
            hasGithubToken = hasGithubToken,
            updateCheckState = updateCheckState,
            onSaveGithubRepoUrl = libraryViewModel::saveGithubRepoUrl,
            onToggleAutoCheckUpdates = libraryViewModel::setAutoCheckUpdates,
            onToggleUseGithubMirror = libraryViewModel::setUseGithubMirror,
            onSaveGithubToken = libraryViewModel::saveGithubToken,
            onCheckForUpdates = { overrideUrl ->
                libraryViewModel.checkForUpdates(silent = false, repoUrlOverride = overrideUrl)
            },
            onDismiss = { showAboutUpdateSheet = false }
        )
    }
}
