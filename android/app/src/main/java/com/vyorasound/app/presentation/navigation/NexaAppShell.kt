package com.vyorasound.app.presentation.navigation

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.vyorasound.app.presentation.search.SearchScreen
import com.vyorasound.app.presentation.search.SearchViewModel
import com.vyorasound.app.presentation.theme.NexaAmbientBackground
import com.vyorasound.app.presentation.theme.NexaColors
import kotlinx.coroutines.launch

object NexaRoutes {
    const val DETAIL = "detail/{type}/{id}?title={title}&params={params}"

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

    val playerState by container.playerController.uiState.collectAsStateWithLifecycle()
    val offlineSongs by container.playerController.offlineSongs.collectAsStateWithLifecycle()
    val downloadProgress by container.playerController.downloadProgress.collectAsStateWithLifecycle()
    val savedPlaylists by container.libraryRepository.savedPlaylists.collectAsStateWithLifecycle(initialValue = emptyList())
    val likedSongs by container.libraryRepository.likedSongs.collectAsStateWithLifecycle(initialValue = emptyList())
    val isYouTubeSignedIn by container.youTubeSessionManager.isSignedIn.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var nowPlayingOpen by remember { mutableStateOf(false) }
    var songForPlaylistSheet by remember { mutableStateOf<Song?>(null) }
    var showYouTubeSignIn by remember { mutableStateOf(false) }
    var showYouTubeDisconnectConfirm by remember { mutableStateOf(false) }
    var showVyoraIntro by remember { mutableStateOf(true) }
    var revealVyoraName by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1380)
        revealVyoraName = true
        kotlinx.coroutines.delay(1450)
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
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = NexaTab.HOME.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    fadeIn(animationSpec = tween(190, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(
                            initialOffsetX = { fullWidth -> fullWidth / 28 },
                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                        )
                },
                exitTransition = {
                    fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(
                            targetOffsetX = { fullWidth -> -fullWidth / 36 },
                            animationSpec = tween(170, easing = FastOutSlowInEasing)
                        )
                },
                popEnterTransition = {
                    fadeIn(animationSpec = tween(190, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(
                            initialOffsetX = { fullWidth -> -fullWidth / 28 },
                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                        )
                },
                popExitTransition = {
                    fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(
                            targetOffsetX = { fullWidth -> fullWidth / 36 },
                            animationSpec = tween(170, easing = FastOutSlowInEasing)
                        )
                }
            ) {
                composable(NexaTab.HOME.route) {
                    HomeScreen(
                        viewModel = homeViewModel,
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
                        isYouTubeSignedIn = isYouTubeSignedIn,
                        onYouTubeAccountClick = {
                            if (isYouTubeSignedIn) {
                                showYouTubeDisconnectConfirm = true
                            } else {
                                showYouTubeSignIn = true
                            }
                        }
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

            // Floating Mini Player + Floating Glass Bottom Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                MiniPlayer(
                    playerState = playerState,
                    onOpenNowPlaying = { nowPlayingOpen = true },
                    onTogglePlayPause = container.playerController::togglePlayPause,
                    onSkipNext = container.playerController::skipToNext,
                    onRetry = container.playerController::retryCurrent,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                FloatingGlassBottomBar(
                    currentRoute = currentRoute,
                    onTabSelected = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            AnimatedVisibility(
                visible = showVyoraIntro,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(260))
            ) {
                VyoraIntroOverlay(revealName = revealVyoraName)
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

            if (showYouTubeDisconnectConfirm) {
                AlertDialog(
                    onDismissRequest = { showYouTubeDisconnectConfirm = false },
                    containerColor = NexaColors.SurfaceHigh,
                    title = {
                        Text("Akun YouTube Terhubung", color = NexaColors.TextPrimary)
                    },
                    text = {
                        Text(
                            text = "Sesi YouTube aktif untuk memutar musik saat jaringan membatasi mode anonim. Putuskan sesi jika ingin kembali ke mode tanpa login.",
                            color = NexaColors.TextSecondary
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                container.youTubeSessionManager.signOut()
                                showYouTubeDisconnectConfirm = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NexaColors.Primary,
                                contentColor = NexaColors.OnPrimary
                            )
                        ) {
                            Text("Putuskan")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showYouTubeDisconnectConfirm = false }) {
                            Text("Tutup", color = NexaColors.TextSecondary)
                        }
                    }
                )
            }
        }
    }
}


@Composable
private fun VyoraIntroOverlay(revealName: Boolean) {
    val waveProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        waveProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(1500, easing = FastOutSlowInEasing)
        )
    }

    val nameOffset by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (revealName) 0f else 24f,
        animationSpec = tween(720, easing = FastOutSlowInEasing),
        label = "name_slide"
    )
    val nameAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (revealName) 1f else 0f,
        animationSpec = tween(720, easing = FastOutSlowInEasing),
        label = "name_fade"
    )

    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFF09090D)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.size(220.dp)) {
                val scale = size.width / 300f
                val ox = (size.width - 300f * scale) / 2f
                val oy = (size.height - 300f * scale) / 2f
                fun point(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(
                    ox + x * scale, oy + y * scale
                )
                fun logoPath(build: androidx.compose.ui.graphics.Path.() -> Unit) =
                    androidx.compose.ui.graphics.Path().apply(build)

                // Static V: its silhouette is present from the first frame.
                val vShape = logoPath {
                    moveTo(point(72f, 82f).x, point(72f, 82f).y)
                    cubicTo(
                        point(100f, 82f).x, point(100f, 82f).y,
                        point(112f, 93f).x, point(112f, 93f).y,
                        point(126f, 125f).x, point(126f, 125f).y
                    )
                    lineTo(point(150f, 230f).x, point(150f, 230f).y)
                    lineTo(point(174f, 125f).x, point(174f, 125f).y)
                    cubicTo(
                        point(188f, 93f).x, point(188f, 93f).y,
                        point(200f, 82f).x, point(200f, 82f).y,
                        point(228f, 82f).x, point(228f, 82f).y
                    )
                }
                val vBrush = androidx.compose.ui.graphics.Brush.linearGradient(
                    colors = listOf(Color(0xFFE8CFFF), Color(0xFF9D62F5), Color(0xFFDAB8FF)),
                    start = point(70f, 80f),
                    end = point(230f, 230f)
                )
                drawPath(
                    vShape,
                    color = Color(0xFFAD70FF).copy(alpha = 0.20f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 25f * scale,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawPath(
                    vShape,
                    brush = vBrush,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 13f * scale,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawPath(
                    vShape,
                    color = Color(0xFFF0DFFF),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2.2f * scale,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )

                // The original logo's ribbon waveform is its own moving layer.
                // It begins outside the V and slides through the center gap to its
                // final interlocked position; no square icon background is drawn.
                val wave = logoPath {
                    moveTo(point(70f, 151f).x, point(70f, 151f).y)
                    cubicTo(
                        point(98f, 151f).x, point(98f, 151f).y,
                        point(105f, 139f).x, point(105f, 139f).y,
                        point(116f, 116f).x, point(116f, 116f).y
                    )
                    cubicTo(
                        point(130f, 88f).x, point(130f, 88f).y,
                        point(140f, 122f).x, point(140f, 122f).y,
                        point(151f, 158f).x, point(151f, 158f).y
                    )
                    cubicTo(
                        point(163f, 193f).x, point(163f, 193f).y,
                        point(176f, 171f).x, point(176f, 171f).y,
                        point(190f, 153f).x, point(190f, 153f).y
                    )
                    cubicTo(
                        point(202f, 139f).x, point(202f, 139f).y,
                        point(214f, 151f).x, point(214f, 151f).y,
                        point(230f, 151f).x, point(230f, 151f).y
                    )
                }
                val travel = (1f - waveProgress.value) * 88f * scale
                drawContext.transform.translate(left = -travel, top = 0f)
                drawPath(
                    wave,
                    color = Color(0xFFB77BFF).copy(alpha = 0.28f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 27f * scale,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawPath(
                    wave,
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(Color(0xFFDCC0FF), Color(0xFF9B5AF3), Color(0xFFE8CEFF)),
                        start = point(70f, 110f),
                        end = point(230f, 190f)
                    ),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 17f * scale,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawPath(
                    wave,
                    color = Color(0xFFF2E5FF),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f * scale,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
                drawContext.transform.translate(left = travel, top = 0f)
            }

            Spacer(Modifier.size(18.dp))
            Text(
                text = "Vyora",
                color = Color.White,
                fontFamily = FontFamily(Font(com.vyorasound.app.R.font.outfit)),
                fontSize = 36.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
                modifier = Modifier.graphicsLayer {
                    translationY = nameOffset
                    alpha = nameAlpha
                }
            )
        }
    }
}
