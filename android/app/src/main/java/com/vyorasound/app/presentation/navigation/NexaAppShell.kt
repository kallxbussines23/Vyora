package com.vyorasound.app.presentation.navigation

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint as NativePaint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.sin
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vyorasound.app.AppContainer
import com.vyorasound.app.domain.model.Album
import com.vyorasound.app.domain.model.Artist
import com.vyorasound.app.domain.model.MoodCategory
import com.vyorasound.app.domain.model.Playlist
import com.vyorasound.app.domain.model.Song
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.vyorasound.app.presentation.components.AddToPlaylistSheet
import com.vyorasound.app.presentation.components.FloatingGlassBottomBar
import com.vyorasound.app.presentation.components.MiniPlayer
import com.vyorasound.app.presentation.components.NexaTab
import com.vyorasound.app.presentation.components.YouTubeSignInDialog
import com.vyorasound.app.presentation.detail.DetailScreen
import com.vyorasound.app.presentation.detail.DetailViewModel
import com.vyorasound.app.presentation.explore.ExploreScreen
import com.vyorasound.app.presentation.explore.ExploreViewModel
import com.vyorasound.app.presentation.home.HomeScreen
import com.vyorasound.app.presentation.home.HomeViewModel
import com.vyorasound.app.presentation.library.LibraryScreen
import com.vyorasound.app.presentation.library.LibraryViewModel
import com.vyorasound.app.presentation.player.NowPlayingScreen
import com.vyorasound.app.presentation.profile.MusicTasteOnboardingScreen
import com.vyorasound.app.presentation.profile.ProfileScreen
import com.vyorasound.app.presentation.search.SearchScreen
import com.vyorasound.app.presentation.search.SearchViewModel
import com.vyorasound.app.presentation.settings.SettingsScreen
import com.vyorasound.app.presentation.settings.DownloadInfoScreen
import com.vyorasound.app.presentation.settings.ThemeAppearanceScreen
import com.vyorasound.app.presentation.theme.NexaAmbientBackground
import com.vyorasound.app.presentation.theme.NexaColors
import com.vyorasound.app.presentation.theme.LocalPureGlassBackdrop
import com.vyorasound.app.presentation.theme.PureGlassSurface
import com.styropyr0.prismal.sources.prismalGlassLayer
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

object NexaRoutes {
    const val DETAIL = "detail/{type}/{id}?title={title}&params={params}"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val DOWNLOAD_INFO = "download_info"
    const val THEME_APPEARANCE = "theme_appearance"

    fun detailRoute(
        type: String,
        id: String,
        title: String? = null,
        params: String? = null
    ): String {
        val encId = Uri.encode(id)
        val encTitle = Uri.encode(title.orEmpty())
        val encParams = Uri.encode(params.orEmpty())
        return "detail/$type/$encId?title=$encTitle&params=$encParams"
    }
}

@Composable
fun NexaAppShell(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val pureGlassBackdrop = LocalPureGlassBackdrop.current

    val playerState by container.playerController.uiState.collectAsStateWithLifecycle()
    val offlineSongs by container.playerController.offlineSongs.collectAsStateWithLifecycle()
    val downloadProgress by container.playerController.downloadProgress.collectAsStateWithLifecycle()
    val savedPlaylists by container.libraryRepository.savedPlaylists.collectAsStateWithLifecycle(initialValue = emptyList())
    val likedSongs by container.libraryRepository.likedSongs.collectAsStateWithLifecycle(initialValue = emptyList())
    val recentlyPlayed by container.libraryRepository.recentlyPlayed.collectAsStateWithLifecycle(initialValue = emptyList())
    val tasteSetupDone by container.dataStore.tasteSetupDoneFlow.collectAsStateWithLifecycle(initialValue = true)
    val selectedTheme by container.dataStore.selectedThemeFlow.collectAsStateWithLifecycle(initialValue = "default")
    val profileName by container.dataStore.profileNameFlow.collectAsStateWithLifecycle(initialValue = "")
    val preferredGenres by container.dataStore.preferredGenresFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val preferredArtists by container.dataStore.preferredArtistsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val totalListeningMs by container.dataStore.totalListeningMsFlow.collectAsStateWithLifecycle(initialValue = 0L)
    val totalPlays by container.dataStore.totalPlaysFlow.collectAsStateWithLifecycle(initialValue = 0)
    val listeningStats by container.dataStore.listeningStatsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()
    var nowPlayingOpen by remember { mutableStateOf(false) }
    var songForPlaylistSheet by remember { mutableStateOf<Song?>(null) }
    var showYouTubeSignIn by remember { mutableStateOf(false) }
    var showTasteOnboarding by remember { mutableStateOf(false) }
    var profileArtistResults by remember { mutableStateOf(emptyList<Artist>()) }
    var showVyoraIntro by remember { mutableStateOf(true) }
    var scrollPulse by remember { mutableIntStateOf(0) }
    var isScrollingContent by remember { mutableStateOf(false) }
    val dockScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (abs(consumed.y) > 1f) scrollPulse++
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(scrollPulse) {
        if (scrollPulse > 0) {
            isScrollingContent = true
            delay(850)
            isScrollingContent = false
        }
    }
    val compactDock = playerState.currentSong != null && playerState.isPlaying && isScrollingContent

    LaunchedEffect(Unit) {
        // Keep the intro visible for the full animation, then dismiss it.
        kotlinx.coroutines.delay(10000)
        showVyoraIntro = false
    }

    // Request notification permission on Android 13+ for foreground playback media controls
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(tasteSetupDone) { if (!tasteSetupDone) showTasteOnboarding = true }

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(container.musicRepository, container.libraryRepository)
    )
    val exploreViewModel: ExploreViewModel = viewModel(
        factory = ExploreViewModel.Factory(container.musicRepository, container.libraryRepository)
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = SearchViewModel.Factory(container.musicRepository, container.libraryRepository)
    )
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(container.libraryRepository)
    )

    LaunchedEffect(preferredGenres, preferredArtists) {
        homeViewModel.setMusicTaste(preferredGenres, preferredArtists)
        exploreViewModel.setMusicTaste(preferredGenres, preferredArtists)
    }

    LaunchedEffect(preferredArtists, showTasteOnboarding, currentRoute) {
        val shouldLoad = preferredArtists.isNotEmpty()
        if (shouldLoad) {
            profileArtistResults = preferredArtists.take(8).mapNotNull { artistName ->
                container.musicRepository.search(artistName, com.vyorasound.app.domain.model.SearchFilter.ARTISTS).getOrNull()?.artists?.firstOrNull()
            }.distinctBy { it.browseId }
        }
    }

    val onSaveMusicTaste: (String, List<String>, List<String>) -> Unit = { name, genres, artists ->
        scope.launch {
            container.dataStore.saveMusicTaste(name, genres, artists)
            homeViewModel.loadHome(isRefresh = true)
            exploreViewModel.loadExplore(isRefresh = true)
            showTasteOnboarding = false
        }
    }

    val onPlaySong: (Song, List<Song>?) -> Unit = { song, queue ->
        container.playerController.playSong(song, queue)
    }
    val onToggleLike: (Song) -> Unit = { song ->
        scope.launch { container.libraryRepository.toggleLikeSong(song) }
    }
    val onOpenAlbum: (Album) -> Unit = { album ->
        navController.navigate(NexaRoutes.detailRoute("album", album.browseId, album.title))
    }
    val onOpenArtist: (Artist) -> Unit = { artist ->
        navController.navigate(NexaRoutes.detailRoute("artist", artist.browseId, artist.name))
    }
    val onOpenPlaylist: (Playlist) -> Unit = { playlist ->
        navController.navigate(NexaRoutes.detailRoute("playlist", playlist.browseId, playlist.title))
    }
    val onOpenMood: (MoodCategory) -> Unit = { mood ->
        navController.navigate(NexaRoutes.detailRoute("category", mood.browseId, mood.title, mood.params))
    }

    NexaAmbientBackground {
        Box(modifier = Modifier.fillMaxSize().nestedScroll(dockScrollConnection)) {
            NavHost(
                navController = navController,
                startDestination = NexaTab.HOME.route,
                modifier = Modifier.fillMaxSize().then(
                    if (NexaColors.IsPureGlass) pureGlassBackdrop?.let { Modifier.prismalGlassLayer(it) } ?: Modifier
                    else Modifier
                ),
                enterTransition = {
                    val fromIndex = NexaTab.entries.indexOfFirst { it.route == initialState.destination.route }
                    val toIndex = NexaTab.entries.indexOfFirst { it.route == targetState.destination.route }
                    val direction = if (fromIndex >= 0 && toIndex >= 0 && toIndex < fromIndex) -1 else 1
                    (fadeIn(animationSpec = tween(340, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(
                            initialOffsetX = { fullWidth -> fullWidth * direction / 4 },
                            animationSpec = tween(420, easing = FastOutSlowInEasing)
                        ) + scaleIn(initialScale = 0.985f, animationSpec = tween(420, easing = FastOutSlowInEasing)))
                },
                exitTransition = {
                    val fromIndex = NexaTab.entries.indexOfFirst { it.route == initialState.destination.route }
                    val toIndex = NexaTab.entries.indexOfFirst { it.route == targetState.destination.route }
                    val direction = if (fromIndex >= 0 && toIndex >= 0 && toIndex < fromIndex) -1 else 1
                    fadeOut(animationSpec = tween(300, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(
                            targetOffsetX = { fullWidth -> -fullWidth * direction / 6 },
                            animationSpec = tween(360, easing = FastOutSlowInEasing)
                        ) + scaleOut(targetScale = 0.992f, animationSpec = tween(360, easing = FastOutSlowInEasing))
                },
                popEnterTransition = {
                    val fromIndex = NexaTab.entries.indexOfFirst { it.route == initialState.destination.route }
                    val toIndex = NexaTab.entries.indexOfFirst { it.route == targetState.destination.route }
                    val direction = if (fromIndex >= 0 && toIndex >= 0 && toIndex < fromIndex) -1 else 1
                    fadeIn(animationSpec = tween(340, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(
                            initialOffsetX = { fullWidth -> fullWidth * direction / 4 },
                            animationSpec = tween(420, easing = FastOutSlowInEasing)
                        ) + scaleIn(initialScale = 0.985f, animationSpec = tween(420, easing = FastOutSlowInEasing))
                },
                popExitTransition = {
                    val fromIndex = NexaTab.entries.indexOfFirst { it.route == initialState.destination.route }
                    val toIndex = NexaTab.entries.indexOfFirst { it.route == targetState.destination.route }
                    val direction = if (fromIndex >= 0 && toIndex >= 0 && toIndex < fromIndex) -1 else 1
                    fadeOut(animationSpec = tween(300, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(
                            targetOffsetX = { fullWidth -> -fullWidth * direction / 6 },
                            animationSpec = tween(360, easing = FastOutSlowInEasing)
                        ) + scaleOut(targetScale = 0.992f, animationSpec = tween(360, easing = FastOutSlowInEasing))
                }
            ) {
                composable(NexaTab.HOME.route) {
                    HomeScreen(
                        viewModel = homeViewModel,
                        profileName = profileName,
                        currentSongId = playerState.currentSong?.id,
                        onPlaySong = onPlaySong,
                        onPlayNext = container.playerController::playNext,
                        onAddToQueue = container.playerController::addToQueue,
                        onToggleLike = onToggleLike,
                        onAddToPlaylist = { songForPlaylistSheet = it },
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenMood = onOpenMood,
                        onOpenBrowseSection = { title, browseId, params ->
                            navController.navigate(NexaRoutes.detailRoute("category", browseId, title, params))
                        }
                    )
                }

                composable(NexaTab.EXPLORE.route) {
                    ExploreScreen(
                        viewModel = exploreViewModel,
                        currentSongId = playerState.currentSong?.id,
                        onPlaySong = onPlaySong,
                        onPlayNext = container.playerController::playNext,
                        onAddToQueue = container.playerController::addToQueue,
                        onToggleLike = onToggleLike,
                        onAddToPlaylist = { songForPlaylistSheet = it },
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenMood = onOpenMood
                    )
                }

                composable(NexaTab.SEARCH.route) {
                    SearchScreen(
                        viewModel = searchViewModel,
                        currentSongId = playerState.currentSong?.id,
                        onPlaySong = onPlaySong,
                        onPlayNext = container.playerController::playNext,
                        onAddToQueue = container.playerController::addToQueue,
                        onToggleLike = onToggleLike,
                        onAddToPlaylist = { songForPlaylistSheet = it },
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        onOpenPlaylist = onOpenPlaylist
                    )
                }

                composable(NexaTab.LIBRARY.route) {
                    LibraryScreen(
                        viewModel = libraryViewModel,
                        currentSongId = playerState.currentSong?.id,
                        onPlaySong = onPlaySong,
                        onPlayNext = container.playerController::playNext,
                        onAddToQueue = container.playerController::addToQueue,
                        onToggleLike = onToggleLike,
                        onAddToPlaylist = { songForPlaylistSheet = it },
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        onOpenPlaylist = onOpenPlaylist,
                        onNavigateToSearch = {
                            navController.navigate(NexaTab.SEARCH.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        offlineSongs = offlineSongs,
                        downloadProgress = downloadProgress,
                        onPlayOfflineSong = container.playerController::playOfflineSong,
                        onDeleteOfflineSong = container.playerController::deleteOfflineSong,
                        onDismissFailedDownload = container.playerController::dismissFailedDownload,
                        onClearFailedDownloadHistory = container.playerController::clearFailedDownloadHistory,
                        onProfileClick = { navController.navigate(NexaRoutes.SETTINGS) { launchSingleTop = true } }
                    )
                }

                composable(NexaRoutes.SETTINGS) {
                    SettingsScreen(
                        downloadCount = downloadProgress.size,
                        onOpenProfile = { navController.navigate(NexaRoutes.PROFILE) { launchSingleTop = true } },
                        onOpenDownloads = { navController.navigate(NexaRoutes.DOWNLOAD_INFO) { launchSingleTop = true } },
                        onOpenAppearance = { navController.navigate(NexaRoutes.THEME_APPEARANCE) { launchSingleTop = true } },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(NexaRoutes.THEME_APPEARANCE) {
                    ThemeAppearanceScreen(
                        selectedTheme = selectedTheme,
                        onSelectTheme = { themeId ->
                            scope.launch { container.dataStore.setSelectedTheme(themeId) }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(NexaRoutes.DOWNLOAD_INFO) {
                    DownloadInfoScreen(
                        downloadProgress = downloadProgress,
                        offlineSongs = offlineSongs,
                        onDeleteOfflineSong = container.playerController::deleteOfflineSong,
                        onDismissFailedDownload = container.playerController::dismissFailedDownload,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(NexaRoutes.PROFILE) {
                    ProfileScreen(
                        name = profileName,
                        totalListeningMs = totalListeningMs,
                        totalPlays = totalPlays,
                        listeningStats = listeningStats,
                        preferredGenres = preferredGenres,
                        preferredArtists = preferredArtists,
                        artistProfiles = profileArtistResults,
                        recentlyPlayed = recentlyPlayed,
                        musicRepository = container.musicRepository,
                        onBack = { navController.popBackStack() },
                        onSaveMusicTaste = onSaveMusicTaste,
                        onPlaySong = onPlaySong
                    )
                }

                composable(
                    route = NexaRoutes.DETAIL,
                    arguments = listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("id") { type = NavType.StringType },
                        navArgument("title") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("params") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val type = entry.arguments?.getString("type").orEmpty()
                    val id = entry.arguments?.getString("id").orEmpty()
                    val title = entry.arguments?.getString("title")?.takeIf { it.isNotBlank() }
                    val params = entry.arguments?.getString("params")?.takeIf { it.isNotBlank() }

                    val detailViewModel: DetailViewModel = viewModel(
                        key = "detail_${type}_${id}_${params.orEmpty()}",
                        factory = DetailViewModel.Factory(
                            type = type,
                            id = id,
                            titleHint = title,
                            params = params,
                            musicRepository = container.musicRepository,
                            libraryRepository = container.libraryRepository
                        )
                    )

                    DetailScreen(
                        viewModel = detailViewModel,
                        currentSongId = playerState.currentSong?.id,
                        onBack = { navController.popBackStack() },
                        onPlaySong = onPlaySong,
                        onPlayNext = container.playerController::playNext,
                        onAddToQueue = container.playerController::addToQueue,
                        onToggleLike = onToggleLike,
                        onAddToPlaylist = { songForPlaylistSheet = it },
                        onOpenAlbum = onOpenAlbum,
                        onOpenArtist = onOpenArtist,
                        onOpenPlaylist = onOpenPlaylist,
                        onOpenMood = onOpenMood,
                        onDownloadSongs = container.playerController::downloadSongs
                    )
                }
            }

            // Normal full-width navigation by default. While music is playing and
            // the user scrolls, it smoothly contracts into the active-tab orb beside MiniPlayer.
            if (!showTasteOnboarding && currentRoute != NexaRoutes.PROFILE && currentRoute != NexaRoutes.SETTINGS && currentRoute != NexaRoutes.DOWNLOAD_INFO && currentRoute != NexaRoutes.THEME_APPEARANCE) {
            AnimatedContent(
                targetState = compactDock,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                transitionSpec = {
                    (fadeIn(tween(190)) + scaleIn(initialScale = 0.97f, animationSpec = tween(190))) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.97f, animationSpec = tween(120)))
                },
                label = "vyora_dock_morph"
            ) { compact ->
                if (compact) {
                    PureGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 25.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().then(if (NexaColors.IsPureGlass) Modifier.padding(5.dp) else Modifier),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(9.dp)
                        ) {
                            FloatingGlassBottomBar(
                                currentRoute = currentRoute,
                                compact = true,
                                onTabSelected = { tab ->
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                            MiniPlayer(
                                playerState = playerState,
                                onOpenNowPlaying = { nowPlayingOpen = true },
                                onTogglePlayPause = container.playerController::togglePlayPause,
                                onSkipNext = container.playerController::skipToNext,
                                onRetry = container.playerController::retryCurrent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    PureGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 25.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().then(if (NexaColors.IsPureGlass) Modifier.padding(5.dp) else Modifier),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                        ) {
                            MiniPlayer(
                                playerState = playerState,
                                onOpenNowPlaying = { nowPlayingOpen = true },
                                onTogglePlayPause = container.playerController::togglePlayPause,
                                onSkipNext = container.playerController::skipToNext,
                                onRetry = container.playerController::retryCurrent
                            )
                            FloatingGlassBottomBar(
                                currentRoute = currentRoute,
                                onTabSelected = { tab ->
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                }
            }

            }

            AnimatedVisibility(
                visible = showVyoraIntro,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(260))
            ) {
                VyoraIntroOverlay()
            }

            // Full-Screen Now Playing Overlay
            AnimatedVisibility(
                visible = nowPlayingOpen,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                val isCurrentLiked = playerState.currentSong?.id?.let { id ->
                    likedSongs.any { it.id == id }
                } ?: false

                NowPlayingScreen(
                    playerState = playerState,
                    isLiked = isCurrentLiked,
                    onClose = { nowPlayingOpen = false },
                    onTogglePlayPause = container.playerController::togglePlayPause,
                    onSkipNext = container.playerController::skipToNext,
                    onSkipPrevious = container.playerController::skipToPrevious,
                    onSeekTo = container.playerController::seekTo,
                    onToggleShuffle = container.playerController::toggleShuffle,
                    onCycleRepeat = container.playerController::cycleRepeatMode,
                    onToggleLike = onToggleLike,
                    onAddToPlaylist = { songForPlaylistSheet = it },
                    onJumpToQueueIndex = container.playerController::jumpToQueueIndex,
                    onRemoveFromQueue = container.playerController::removeFromQueue,
                    onMoveQueueItem = container.playerController::moveQueueItem,
                    onOpenArtist = onOpenArtist,
                    onRetry = container.playerController::retryCurrent,
                    onSignInYouTube = { showYouTubeSignIn = true },
                    onDownloadSong = container.playerController::downloadSong
                )
            }

            songForPlaylistSheet?.let { song ->
                AddToPlaylistSheet(
                    song = song,
                    playlists = savedPlaylists,
                    onSelectPlaylist = { playlist ->
                        scope.launch {
                            container.libraryRepository.addSongToPlaylist(playlist.id, song)
                        }
                    },
                    onCreatePlaylist = { name ->
                        scope.launch {
                            container.libraryRepository.createPlaylist(name, initialSong = song)
                        }
                    },
                    onDismiss = { songForPlaylistSheet = null }
                )
            }

            if (showYouTubeSignIn) {
                YouTubeSignInDialog(
                    sessionManager = container.youTubeSessionManager,
                    onSignedIn = {
                        showYouTubeSignIn = false
                        container.playerController.retryCurrent()
                    },
                    onDismiss = { showYouTubeSignIn = false }
                )
            }


            if (showTasteOnboarding) {
                MusicTasteOnboardingScreen(
                    name = profileName,
                    initialGenres = preferredGenres,
                    initialArtists = preferredArtists,
                    musicRepository = container.musicRepository,
                    modifier = Modifier.fillMaxSize().align(Alignment.TopCenter),
                    onSave = onSaveMusicTaste
                )
            }

        }
    }
}


@Composable
private fun VyoraIntroOverlay() {
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            android.widget.ImageView(context).apply {
                // Keep the complete intro frame visible on portrait screens without zooming or cropping.
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(android.graphics.Color.BLACK)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = android.graphics.ImageDecoder.createSource(context.resources, com.vyorasound.app.R.drawable.vyora_intro)
                    val drawable = android.graphics.ImageDecoder.decodeDrawable(source)
                    setImageDrawable(drawable)
                    (drawable as? android.graphics.drawable.AnimatedImageDrawable)?.apply {
                        repeatCount = 0
                        start()
                    }
                } else {
                    setImageResource(com.vyorasound.app.R.drawable.vyora_intro)
                }
            }
        },
        update = { view ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                (view.drawable as? android.graphics.drawable.AnimatedImageDrawable)?.let {
                    if (!it.isRunning) it.start()
                }
            }
        },
        onRelease = { view ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                (view.drawable as? android.graphics.drawable.AnimatedImageDrawable)?.stop()
            }
        }
    )
}
