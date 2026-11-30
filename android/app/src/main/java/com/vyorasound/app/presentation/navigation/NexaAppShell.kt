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
        kotlinx.coroutines.delay(1500)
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


private data class VyoraIntroLayers(val v: Bitmap, val wave: Bitmap)

private fun makeVyoraIntroLayers(context: Context): VyoraIntroLayers {
    val source = BitmapFactory.decodeResource(context.resources, com.vyorasound.app.R.drawable.img_vyora_icon)
        .copy(Bitmap.Config.ARGB_8888, true)
    val width = source.width
    val height = source.height
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    val corner = pixels[0]
    val br = android.graphics.Color.red(corner).toFloat()
    val bg = android.graphics.Color.green(corner).toFloat()
    val bb = android.graphics.Color.blue(corner).toFloat()
    val polygon = listOf(
        67f to 149f, 78f to 148f, 91f to 146f, 101f to 139f,
        108f to 126f, 114f to 111f, 120f to 105f, 128f to 108f,
        134f to 119f, 141f to 139f, 149f to 161f, 155f to 177f,
        162f to 181f, 170f to 177f, 179f to 164f, 188f to 153f,
        198f to 148f, 211f to 149f, 232f to 151f, 215f to 154f,
        201f to 156f, 190f to 161f, 182f to 174f, 173f to 187f,
        163f to 193f, 154f to 192f, 146f to 185f, 139f to 170f,
        131f to 149f, 124f to 133f, 119f to 126f, 114f to 132f,
        108f to 144f, 99f to 151f, 87f to 154f, 75f to 153f
    )
    fun inside(px: Float, py: Float): Boolean {
        var hit = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val (xi, yi) = polygon[i]
            val (xj, yj) = polygon[j]
            if ((yi > py) != (yj > py) &&
                px < (xj - xi) * (py - yi) / ((yj - yi).takeIf { it != 0f } ?: 0.0001f) + xi
            ) hit = !hit
            j = i
        }
        return hit
    }
    val vPixels = IntArray(pixels.size)
    val wavePixels = IntArray(pixels.size)
    val sx = 300f / width
    val sy = 305f / height
    for (y in 0 until height) {
        for (x in 0 until width) {
            val index = y * width + x
            val color = pixels[index]
            val r = android.graphics.Color.red(color).toFloat()
            val g = android.graphics.Color.green(color).toFloat()
            val b = android.graphics.Color.blue(color).toFloat()
            val distance = kotlin.math.sqrt((r-br)*(r-br) + (g-bg)*(g-bg) + (b-bb)*(b-bb))
            val alpha = (((distance - 10f) / 38f).coerceIn(0f, 1f) * 255f).toInt()
            if (alpha > 0) {
                val clean = (color and 0x00FFFFFF) or (alpha shl 24)
                val lx = x * sx
                val ly = y * sy
                // Preserve the two original V rails when the ribbon crosses them.
                // This avoids the visibly chopped/jagged V produced by a broad crop.
                fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
                    val dx = bx - ax
                    val dy = by - ay
                    val t = (((px - ax) * dx + (py - ay) * dy) /
                        (dx * dx + dy * dy)).coerceIn(0f, 1f)
                    return kotlin.math.sqrt(
                        (px - (ax + t * dx)) * (px - (ax + t * dx)) +
                        (py - (ay + t * dy)) * (py - (ay + t * dy))
                    )
                }
                val onOriginalVRail =
                    distanceToSegment(lx, ly, 72f, 82f, 150f, 230f) < 8.5f ||
                    distanceToSegment(lx, ly, 228f, 82f, 150f, 230f) < 8.5f
                if (inside(lx, ly) && !onOriginalVRail) wavePixels[index] = clean
                else vPixels[index] = clean
            }
        }
    }
    return VyoraIntroLayers(
        Bitmap.createBitmap(vPixels, width, height, Bitmap.Config.ARGB_8888),
        Bitmap.createBitmap(wavePixels, width, height, Bitmap.Config.ARGB_8888)
    )
}

@Composable
private fun VyoraIntroOverlay(revealName: Boolean) {
    val context = LocalContext.current
    val layers = remember(context) { makeVyoraIntroLayers(context) }
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            animationSpec = tween(1750, easing = FastOutSlowInEasing)
        )
    }
    val p = progress.value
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
                val target = RectF(0f, 0f, size.width, size.height)
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    val paint = NativePaint(NativePaint.ANTI_ALIAS_FLAG or NativePaint.FILTER_BITMAP_FLAG)
                    native.drawBitmap(layers.v, null, target, paint)

                    // Organic travel: the extracted original ribbon bends, rocks and
                    // gently compresses as it threads through the stationary V.
                    val waveTravel = (1f - p) * -size.width * 0.42f
                    val rotation = (1f - p) * -12f + sin(p * PI.toFloat() * 2f) * 2.8f
                    val settle = sin(p * PI.toFloat()) 
                    val scaleX = 0.88f + 0.12f * p + settle * 0.045f
                    val scaleY = 0.94f + 0.06f * p - settle * 0.035f
                    native.save()
                    native.rotate(rotation, size.width / 2f, size.height / 2f)
                    native.scale(scaleX, scaleY, size.width / 2f, size.height / 2f)

                    // Draw narrow vertical slices with phase-shifted offsets. The
                    // different phases make the ribbon visibly ripple like a wave
                    // while it travels from left to right, rather than sliding as
                    // one rigid sticker.
                    val slices = 36
                    val sliceWidth = size.width / slices
                    for (slice in 0 until slices) {
                        val left = slice * sliceWidth
                        val right = if (slice == slices - 1) size.width else left + sliceWidth + 1f
                        val phase = slice.toFloat() / slices
                        val ripple = sin(phase * PI.toFloat() * 3.2f - p * PI.toFloat() * 5.5f)
                        val envelope = (1f - p * 0.72f).coerceIn(0.28f, 1f)
                        val vertical = ripple * size.height * 0.055f * envelope
                        val src = Rect(left.toInt(), 0, right.toInt().coerceAtLeast(left.toInt() + 1), size.height.toInt())
                        val dst = RectF(
                            left + waveTravel,
                            vertical,
                            right + waveTravel,
                            size.height + vertical
                        )
                        native.drawBitmap(layers.wave, src, dst, paint)
                    }
                    native.restore()
                }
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
