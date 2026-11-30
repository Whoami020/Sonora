package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.OfflinePin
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.TrackEntity
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.PlayQueueSheet
import com.example.ui.components.PlaylistEditorSheet
import com.example.ui.navigation.AlbumDetailRoute
import com.example.ui.navigation.ArtistDetailRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.OfflineRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.PlaylistDetailRoute
import com.example.ui.navigation.PlaylistsRoute
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OfflineScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.theme.SonoraTheme
import com.example.ui.viewmodel.AlbumDetailUiState
import com.example.ui.viewmodel.ArtistDetailUiState
import com.example.ui.viewmodel.MusicLibraryViewModel
import com.example.ui.viewmodel.PlaylistDetailUiState
import com.example.ui.viewmodel.SonoraViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: SonoraViewModel by viewModels {
        val app = application as SonoraApplication
        SonoraViewModel.Factory(app.musicRepository, app.playbackController)
    }

    private val libraryViewModel: MusicLibraryViewModel by viewModels {
        val app = application as SonoraApplication
        MusicLibraryViewModel.Factory(app.musicRepository)
    }

    override fun onStart() {
        super.onStart()
        (application as SonoraApplication).playbackController.connect()
    }

    override fun onStop() {
        (application as SonoraApplication).playbackController.disconnect()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            SonoraTheme(darkTheme = uiState.preferences.darkThemeEnabled) {
                SonoraAppShell(
                    viewModel = viewModel,
                    libraryViewModel = libraryViewModel
                )
            }
        }
    }
}

private enum class TopLevelTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: Any,
    val testTag: String
) {
    HOME(
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        route = HomeRoute,
        testTag = "nav_home"
    ),
    PLAYLISTS(
        labelRes = R.string.nav_playlists,
        selectedIcon = Icons.AutoMirrored.Rounded.QueueMusic,
        unselectedIcon = Icons.AutoMirrored.Outlined.QueueMusic,
        route = PlaylistsRoute,
        testTag = "nav_playlists"
    ),
    OFFLINE(
        labelRes = R.string.nav_offline,
        selectedIcon = Icons.Rounded.OfflinePin,
        unselectedIcon = Icons.Outlined.OfflinePin,
        route = OfflineRoute,
        testTag = "nav_offline"
    )
}

@Composable
private fun SonoraAppShell(
    viewModel: SonoraViewModel,
    libraryViewModel: MusicLibraryViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryTracks by libraryViewModel.tracks.collectAsStateWithLifecycle()
    val libraryArtists by libraryViewModel.artists.collectAsStateWithLifecycle()
    val libraryAlbums by libraryViewModel.albums.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Playback proceeds regardless; notification appears when granted */ }
    )

    fun maybeRequestMediaNotificationPermission() {
        if (askedNotificationPermission) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val audioScanPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioScanPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                viewModel.scanDeviceAudio()
            } else {
                viewModel.showMessage("Activa el permiso de audio para escanear las pistas del teléfono.")
            }
        }
    )

    fun requestDeviceAudioScan() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            audioScanPermission
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.scanDeviceAudio()
        } else {
            audioScanPermissionLauncher.launch(audioScanPermission)
        }
    }

    var showQueueSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistSheet by remember { mutableStateOf(false) }
    var pendingTrackForNewPlaylist by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForPlaylistPicker by remember { mutableStateOf<TrackEntity?>(null) }

    val isOnPlayerScreen = currentDestination?.hasRoute<PlayerRoute>() == true

    val navigateToTab: (TopLevelTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
            bottomBar = {
                if (!useRail && !isOnPlayerScreen) {
                    Column(
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        AnimatedVisibility(
                            visible = playbackState.currentTrack != null,
                            enter = slideInVertically { it },
                            exit = slideOutVertically { it }
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onExpand = {
                                    navController.navigate(PlayerRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onSkipNext = { viewModel.playbackController.skipToNext() }
                            )
                        }

                        NavigationBar(
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            TopLevelTab.entries.forEach { tab ->
                                val selected = when (tab) {
                                    TopLevelTab.HOME -> currentDestination?.hasRoute<HomeRoute>() == true
                                    TopLevelTab.PLAYLISTS -> {
                                        currentDestination?.hasRoute<PlaylistsRoute>() == true ||
                                            currentDestination?.hasRoute<PlaylistDetailRoute>() == true
                                    }
                                    TopLevelTab.OFFLINE -> currentDestination?.hasRoute<OfflineRoute>() == true
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab) },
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
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (isOnPlayerScreen) 0.dp else innerPadding.calculateTopPadding())
            ) {
                if (useRail && !isOnPlayerScreen) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        TopLevelTab.entries.forEach { tab ->
                            val selected = when (tab) {
                                TopLevelTab.HOME -> currentDestination?.hasRoute<HomeRoute>() == true
                                TopLevelTab.PLAYLISTS -> {
                                    currentDestination?.hasRoute<PlaylistsRoute>() == true ||
                                        currentDestination?.hasRoute<PlaylistDetailRoute>() == true
                                }
                                TopLevelTab.OFFLINE -> currentDestination?.hasRoute<OfflineRoute>() == true
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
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
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val contentBottomPadding = if (isOnPlayerScreen) {
                        PaddingValues(0.dp)
                    } else if (useRail) {
                        PaddingValues(bottom = if (playbackState.currentTrack != null) 88.dp else 16.dp)
                    } else {
                        PaddingValues(bottom = innerPadding.calculateBottomPadding())
                    }

                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                uiState = uiState,
                                tracks = libraryTracks,
                                albums = libraryAlbums,
                                artists = libraryArtists,
                                playbackState = playbackState,
                                downloadProgress = downloadProgress,
                                bottomPadding = contentBottomPadding,
                                onToggleOfflineMode = { viewModel.setOfflineMode(it) },
                                onToggleDarkTheme = { viewModel.setDarkTheme(it) },
                                onScanDeviceAudio = { requestDeviceAudioScan() },
                                onPlayTrack = { track, queue ->
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playTrack(track, queue)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadOffline = { viewModel.downloadTrackOffline(it) },
                                onRemoveOffline = { viewModel.removeOfflineCopy(it) },
                                onAddToPlaylist = { trackForPlaylistPicker = it },
                                onPlayNext = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playNext(it)
                                },
                                onOpenPlaylist = { playlistId ->
                                    navController.navigate(PlaylistDetailRoute(playlistId))
                                },
                                onOpenAlbum = { albumId ->
                                    navController.navigate(AlbumDetailRoute(albumId))
                                },
                                onOpenArtist = { artistId ->
                                    navController.navigate(ArtistDetailRoute(artistId))
                                },
                                onOpenCreatePlaylist = { showCreatePlaylistSheet = true }
                            )
                        }

                        composable<AlbumDetailRoute> { entry ->
                            val route = entry.toRoute<AlbumDetailRoute>()
                            val detailFlow = remember(route.albumId) {
                                libraryViewModel.observeAlbumDetail(route.albumId)
                            }
                            val detailState by detailFlow.collectAsStateWithLifecycle(
                                initialValue = AlbumDetailUiState()
                            )
                            AlbumDetailScreen(
                                detailState = detailState,
                                playbackState = playbackState,
                                offlineModeEnabled = uiState.preferences.offlineModeEnabled,
                                downloadProgress = downloadProgress,
                                bottomPadding = contentBottomPadding,
                                onBack = { navController.popBackStack() },
                                onOpenArtist = { artistId ->
                                    navController.navigate(ArtistDetailRoute(artistId))
                                },
                                onPlayAll = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playAlbum(route.albumId, shuffle = false)
                                },
                                onShufflePlay = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playAlbum(route.albumId, shuffle = true)
                                },
                                onDownloadAlbumOffline = {
                                    viewModel.downloadAlbumOffline(route.albumId)
                                },
                                onPlayTrack = { track, queue, title ->
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playTrack(track, queue, title)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadTrackOffline = { viewModel.downloadTrackOffline(it) },
                                onRemoveTrackOffline = { viewModel.removeOfflineCopy(it) },
                                onAddToPlaylist = { trackForPlaylistPicker = it },
                                onPlayNext = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playNext(it)
                                }
                            )
                        }

                        composable<ArtistDetailRoute> { entry ->
                            val route = entry.toRoute<ArtistDetailRoute>()
                            val detailFlow = remember(route.artistId) {
                                libraryViewModel.observeArtistDetail(route.artistId)
                            }
                            val detailState by detailFlow.collectAsStateWithLifecycle(
                                initialValue = ArtistDetailUiState()
                            )
                            ArtistDetailScreen(
                                detailState = detailState,
                                playbackState = playbackState,
                                offlineModeEnabled = uiState.preferences.offlineModeEnabled,
                                downloadProgress = downloadProgress,
                                bottomPadding = contentBottomPadding,
                                onBack = { navController.popBackStack() },
                                onOpenAlbum = { albumId ->
                                    navController.navigate(AlbumDetailRoute(albumId))
                                },
                                onPlayTrack = { track, queue, title ->
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playTrack(track, queue, title)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadTrackOffline = { viewModel.downloadTrackOffline(it) },
                                onRemoveTrackOffline = { viewModel.removeOfflineCopy(it) },
                                onAddToPlaylist = { trackForPlaylistPicker = it },
                                onPlayNext = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playNext(it)
                                }
                            )
                        }

                        composable<PlaylistsRoute> {
                            PlaylistsScreen(
                                playlists = uiState.playlists,
                                bottomPadding = contentBottomPadding,
                                onOpenPlaylist = { playlistId ->
                                    navController.navigate(PlaylistDetailRoute(playlistId))
                                },
                                onQuickPlayPlaylist = { playlistId ->
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playPlaylist(playlistId)
                                },
                                onCreatePlaylist = { showCreatePlaylistSheet = true }
                            )
                        }

                        composable<PlaylistDetailRoute> { entry ->
                            val route = entry.toRoute<PlaylistDetailRoute>()
                            val detailFlow = remember(route.playlistId) {
                                viewModel.observePlaylistDetail(route.playlistId)
                            }
                            val detailState by detailFlow.collectAsStateWithLifecycle(
                                initialValue = PlaylistDetailUiState()
                            )
                            PlaylistDetailScreen(
                                detailState = detailState,
                                allLibraryTracks = uiState.tracks,
                                playbackState = playbackState,
                                offlineModeEnabled = uiState.preferences.offlineModeEnabled,
                                downloadProgress = downloadProgress,
                                bottomPadding = contentBottomPadding,
                                onBack = { navController.popBackStack() },
                                onPlayAll = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playPlaylist(route.playlistId, shuffle = false)
                                },
                                onShufflePlay = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playPlaylist(route.playlistId, shuffle = true)
                                },
                                onPlayTrack = { track, queue, title ->
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playTrack(track, queue, title)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadTrackOffline = { viewModel.downloadTrackOffline(it) },
                                onRemoveTrackOffline = { viewModel.removeOfflineCopy(it) },
                                onAddToAnotherPlaylist = { trackForPlaylistPicker = it },
                                onPlayNext = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playNext(it)
                                },
                                onTogglePlaylistOffline = { pin ->
                                    viewModel.togglePlaylistOffline(route.playlistId, pin)
                                },
                                onUpdatePlaylist = { name, desc, cover ->
                                    viewModel.updatePlaylist(route.playlistId, name, desc, cover)
                                },
                                onDeletePlaylist = {
                                    viewModel.deletePlaylist(route.playlistId)
                                    navController.popBackStack()
                                },
                                onAddTracksToPlaylist = { trackIds ->
                                    viewModel.addTracksToPlaylist(route.playlistId, trackIds)
                                },
                                onRemoveTrackFromPlaylist = { trackId ->
                                    viewModel.removeTrackFromPlaylist(route.playlistId, trackId)
                                },
                                onMoveTrack = { fromIdx, toIdx ->
                                    viewModel.moveTrackInPlaylist(route.playlistId, fromIdx, toIdx)
                                }
                            )
                        }

                        composable<OfflineRoute> {
                            OfflineScreen(
                                uiState = uiState,
                                playbackState = playbackState,
                                downloadProgress = downloadProgress,
                                bottomPadding = contentBottomPadding,
                                onToggleOfflineMode = { viewModel.setOfflineMode(it) },
                                onDownloadAllCatalog = { viewModel.downloadAllCatalogOffline() },
                                onScanDeviceAudio = { requestDeviceAudioScan() },
                                onImportAudioUris = { uris -> viewModel.importAudioUris(uris) },
                                onPlayTrack = { track, queue ->
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playTrack(track, queue)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadOffline = { viewModel.downloadTrackOffline(it) },
                                onRemoveOffline = { viewModel.removeOfflineCopy(it) },
                                onAddToPlaylist = { trackForPlaylistPicker = it },
                                onPlayNext = {
                                    maybeRequestMediaNotificationPermission()
                                    viewModel.playNext(it)
                                }
                            )
                        }
                        composable<PlayerRoute> {
                            PlayerScreen(
                                playbackState = playbackState,
                                downloadProgress = downloadProgress,
                                onBack = { navController.popBackStack() },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onSeekTo = { viewModel.playbackController.seekTo(it) },
                                onSkipNext = { viewModel.playbackController.skipToNext() },
                                onSkipPrevious = { viewModel.playbackController.skipToPrevious() },
                                onToggleShuffle = { viewModel.toggleShuffle() },
                                onCycleRepeat = { viewModel.cycleRepeatMode() },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onDownloadOffline = { viewModel.downloadTrackOffline(it) },
                                onAddToPlaylist = { trackForPlaylistPicker = it },
                                onOpenQueue = { showQueueSheet = true },
                                onPlayDefaultOffline = {
                                    val offlineTracks = uiState.tracks.filter { it.isOfflineReady }
                                    offlineTracks.firstOrNull()?.let { first ->
                                        maybeRequestMediaNotificationPermission()
                                        viewModel.playTrack(first, offlineTracks)
                                    }
                                }
                            )
                        }
                    }

                    if (useRail && !isOnPlayerScreen && playbackState.currentTrack != null) {
                        Box(
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.BottomCenter)
                                .navigationBarsPadding()
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onExpand = {
                                    navController.navigate(PlayerRoute) {
                                        launchSingleTop = true
                                    }
                                },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onSkipNext = { viewModel.playbackController.skipToNext() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        PlayQueueSheet(
            playbackState = playbackState,
            onDismiss = { showQueueSheet = false },
            onJumpToIndex = { viewModel.playbackController.skipToQueueIndex(it) },
            onRemoveAtIndex = { viewModel.playbackController.removeFromQueue(it) }
        )
    }

    val pendingTrack = trackForPlaylistPicker
    if (pendingTrack != null) {
        AddToPlaylistSheet(
            track = pendingTrack,
            playlists = uiState.playlists,
            onDismiss = { trackForPlaylistPicker = null },
            onSelectPlaylist = { summary ->
                viewModel.addTrackToPlaylist(summary.playlist.id, pendingTrack.id, summary.playlist.name)
                trackForPlaylistPicker = null
            },
            onCreateNewPlaylist = {
                pendingTrackForNewPlaylist = pendingTrack
                trackForPlaylistPicker = null
                showCreatePlaylistSheet = true
            }
        )
    }

    if (showCreatePlaylistSheet) {
        PlaylistEditorSheet(
            title = "Nueva lista de reproducción",
            confirmLabel = "Crear lista",
            onDismiss = {
                showCreatePlaylistSheet = false
                pendingTrackForNewPlaylist = null
            },
            onConfirm = { name, desc, cover ->
                val trackToAdd = pendingTrackForNewPlaylist
                viewModel.createPlaylist(name, desc, cover) { newPlaylistId ->
                    if (trackToAdd != null) {
                        viewModel.addTracksToPlaylist(newPlaylistId, listOf(trackToAdd.id))
                    }
                }
                showCreatePlaylistSheet = false
                pendingTrackForNewPlaylist = null
            }
        )
    }
}
