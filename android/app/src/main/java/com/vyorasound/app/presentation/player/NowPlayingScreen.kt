package com.vyorasound.app.presentation.player

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.content.Intent
import android.webkit.URLUtil
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.vyorasound.app.R
import com.vyorasound.app.service.DynamicIslandService
import com.vyorasound.app.domain.model.Artist
import com.vyorasound.app.domain.model.RepeatMode
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.player.PlayerUiState
import com.vyorasound.app.presentation.components.NexaArtwork
import com.vyorasound.app.presentation.theme.GlassCard
import com.vyorasound.app.presentation.theme.GlassPill
import com.vyorasound.app.presentation.theme.NexaColors
import com.vyorasound.app.utils.TimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    playerState: PlayerUiState,
    isLiked: Boolean,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onRetry: () -> Unit,
    onSignInYouTube: (() -> Unit)? = null,
    onDownloadSong: (Song) -> Unit = {}
) {
    BackHandler(onBack = onClose)

    val song = playerState.currentSong
    val context = LocalContext.current
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showDownloadInfo by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var islandEnabled by remember { mutableStateOf(false) }
    val islandPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(context)) {
            context.startService(Intent(context, DynamicIslandService::class.java))
            islandEnabled = true
        }
    }

    val artScale by animateFloatAsState(
        targetValue = if (playerState.isPlaying) 1f else 0.93f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "art_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NexaColors.Background)
            .testTag("now_playing_screen")
    ) {
        // Blurred Background Artwork
        if (song != null && song.thumbnailUrl.isNotBlank()) {
            val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(64.dp)
            } else {
                Modifier
            }
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                placeholder = painterResource(R.drawable.img_vyora_ambient_hero),
                error = painterResource(R.drawable.img_vyora_ambient_hero),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurMod)
                    .alpha(0.42f)
            )
        }

        // Rich Obsidian Glass Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            NexaColors.Background.copy(alpha = 0.58f),
                            NexaColors.Background.copy(alpha = 0.84f),
                            NexaColors.Background.copy(alpha = 0.97f)
                        )
                    )
                )
        )

        if (song == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Belum ada lagu yang diputar",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NexaColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onClose) {
                    Text("Kembali ke Musik")
                }
            }
            return@Box
        }

        var isVideoMode by remember(song.id) { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sedang diputar",
                        style = MaterialTheme.typography.titleMedium,
                        color = NexaColors.TextPrimary
                    )
                    Text(
                        text = song.album?.takeIf { it.isNotBlank() } ?: "Vyora Player",
                        style = MaterialTheme.typography.headlineSmall,
                        color = NexaColors.TextPrimary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(NexaColors.Glass)
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize player", tint = NexaColors.TextPrimary)
                }
                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(NexaColors.Glass)
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Opsi lainnya", tint = NexaColors.TextPrimary)
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(text = { Text("Lirik") }, leadingIcon = { Icon(Icons.Rounded.Lyrics, contentDescription = null) }, onClick = { showMoreMenu = false; showLyricsSheet = true })
                        DropdownMenuItem(text = { Text("Antrean lagu · " + playerState.queue.size) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) }, onClick = { showMoreMenu = false; showQueueSheet = true })
                        DropdownMenuItem(text = { Text("Tambahkan ke playlist") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) }, onClick = { showMoreMenu = false; onAddToPlaylist(song) })
                        DropdownMenuItem(text = { Text("Download") }, leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) }, onClick = { showMoreMenu = false; onDownloadSong(song) })
                        DropdownMenuItem(text = { Text(if (islandEnabled) "Matikan Dynamic Island" else "Aktifkan Dynamic Island") }, leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) }, onClick = {
                            showMoreMenu = false
                            if (islandEnabled) {
                                context.stopService(Intent(context, DynamicIslandService::class.java))
                                islandEnabled = false
                            } else if (Settings.canDrawOverlays(context)) {
                                context.startService(Intent(context, DynamicIslandService::class.java))
                                islandEnabled = true
                            } else {
                                islandPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
                            }
                        })
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(410.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                if (!isVideoMode) {
                    NexaArtwork(
                        url = song.thumbnailUrl,
                        contentDescription = song.title,
                        shape = RectangleShape,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().background(NexaColors.Surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NexaColors.TextSecondary, modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("Video musik belum tersedia", color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Text("Pemutaran audio tetap berjalan", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth().height(190.dp).background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, NexaColors.Background.copy(alpha = 0.72f), NexaColors.Background)
                        )
                    )
                )
                Row(
                    modifier = Modifier.padding(bottom = 12.dp).clip(RoundedCornerShape(30.dp))
                        .background(NexaColors.GlassStrong.copy(alpha = 0.82f))
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Audio", "Video").forEachIndexed { index, label ->
                        val selected = isVideoMode == (index == 1)
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(26.dp))
                                .background(if (selected) NexaColors.SurfaceHigh else Color.Transparent)
                                .clickable { isVideoMode = index == 1 }
                                .padding(horizontal = 30.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (selected) NexaColors.TextPrimary else NexaColors.TextSecondary, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.headlineSmall, color = NexaColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = NexaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(enabled = !song.artistId.isNullOrBlank()) {
                            song.artistId?.let { id -> onClose(); onOpenArtist(Artist(id = id, name = song.artist)) }
                        }
                    )
                }
                IconButton(onClick = { onToggleLike(song) }, modifier = Modifier.size(52.dp).clip(CircleShape).background(NexaColors.Glass)) {
                    Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, contentDescription = "Sukai lagu", tint = if (isLiked) NexaColors.Primary else NexaColors.TextPrimary, modifier = Modifier.size(25.dp))
                }
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(52.dp).clip(CircleShape).background(NexaColors.Glass)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Opsi lagu", tint = NexaColors.TextPrimary)
                }
            }

            Text(
                "Saran lain untuk didengar",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                color = NexaColors.TextSecondary
            )

            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                NowPlayingLyricsPreview(song = song, positionMs = playerState.positionMs)
            }

            val durationMs = playerState.durationMs.coerceAtLeast(1L)
            var isDragging by remember { mutableStateOf(false) }
            var dragFraction by remember { mutableFloatStateOf(0f) }
            val liveFraction = (playerState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val sliderValue = if (isDragging) dragFraction else liveFraction

            Slider(
                value = sliderValue,
                onValueChange = { fraction -> isDragging = true; dragFraction = fraction },
                onValueChangeFinished = {
                    onSeekTo((dragFraction * durationMs).toLong())
                    isDragging = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = NexaColors.TextPrimary,
                    activeTrackColor = NexaColors.TextPrimary,
                    inactiveTrackColor = NexaColors.GlassStrong
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag("now_playing_seekbar")
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val shown = if (isDragging) (dragFraction * durationMs).toLong() else playerState.positionMs
                Text(TimeUtils.formatDuration(shown), style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                Text("-${TimeUtils.formatDuration((playerState.durationMs - shown).coerceAtLeast(0L))}", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
            }

            if (playerState.errorMessage != null) {
                Spacer(Modifier.height(10.dp))
                GlassCard(shape = RoundedCornerShape(16.dp), backgroundAlpha = 0.65f, onClick = if (playerState.requiresOptionalLogin && onSignInYouTube != null) null else onRetry, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(playerState.errorMessage, color = NexaColors.Error, style = MaterialTheme.typography.bodySmall)
                        if (playerState.requiresOptionalLogin && onSignInYouTube != null) {
                            Button(onClick = onSignInYouTube, modifier = Modifier.fillMaxWidth()) { Text("Masuk YouTube") }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.testTag("now_playing_shuffle")) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "Acak", tint = if (playerState.shuffleEnabled) NexaColors.Primary else NexaColors.TextSecondary, modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(56.dp).testTag("now_playing_prev")) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = NexaColors.TextPrimary, modifier = Modifier.size(40.dp))
                }
                Box(
                    modifier = Modifier.size(76.dp).clip(CircleShape).background(NexaColors.TextPrimary)
                        .clickable(onClick = onTogglePlayPause).testTag("now_playing_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    if (playerState.isBuffering && !playerState.isPlaying) {
                        CircularProgressIndicator(color = NexaColors.Background, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                    } else {
                        Icon(if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playerState.isPlaying) "Jeda" else "Putar", tint = NexaColors.Background, modifier = Modifier.size(42.dp))
                    }
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(56.dp).testTag("now_playing_next")) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = NexaColors.TextPrimary, modifier = Modifier.size(40.dp))
                }
                IconButton(onClick = onCycleRepeat, modifier = Modifier.testTag("now_playing_repeat")) {
                    Icon(
                        if (playerState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Ulangi",
                        tint = if (playerState.repeatMode != RepeatMode.OFF) NexaColors.Primary else NexaColors.TextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 42.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showLyricsSheet = true }) {
                    Icon(Icons.Rounded.Lyrics, contentDescription = "Lirik", tint = NexaColors.TextSecondary, modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = { showQueueSheet = true }) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "Antrean", tint = NexaColors.TextSecondary, modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${song.title} — ${song.artist}")
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Bagikan lagu"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Bagikan", tint = NexaColors.TextSecondary, modifier = Modifier.size(26.dp))
                }
            }
        }

    }

    if (showDownloadInfo) {
        AlertDialog(
            onDismissRequest = { showDownloadInfo = false },
            containerColor = NexaColors.SurfaceHigh,
            title = {
                Text("Unduhan belum tersedia", color = NexaColors.TextPrimary)
            },
            text = {
                Text(
                    "Sumber lagu ini belum menyediakan tautan unduhan resmi. Lagu yang hanya tersedia untuk streaming tidak bisa disimpan sebagai file offline.",
                    color = NexaColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showDownloadInfo = false }) {
                    Text("Mengerti", color = NexaColors.Primary)
                }
            }
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = NexaColors.Surface,
            contentColor = NexaColors.TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Antrean Pemutaran",
                        style = MaterialTheme.typography.headlineSmall,
                        color = NexaColors.TextPrimary
                    )
                    Text(
                        text = "${playerState.queue.size} lagu",
                        style = MaterialTheme.typography.labelLarge,
                        color = NexaColors.Primary
                    )
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(
                        items = playerState.queue,
                        key = { idx, item -> "q_${idx}_${item.id}" }
                    ) { index, item ->
                        val isActive = index == playerState.currentIndex
                        GlassCard(
                            shape = RoundedCornerShape(16.dp),
                            backgroundAlpha = if (isActive) 0.78f else 0.4f,
                            onClick = { onJumpToQueueIndex(index) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                NexaArtwork(
                                    url = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isActive) NexaColors.Primary else NexaColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NexaColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (index > 0) {
                                    IconButton(
                                        onClick = { onMoveQueueItem(index, index - 1) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = NexaColors.TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (index < playerState.queue.lastIndex) {
                                    IconButton(
                                        onClick = { onMoveQueueItem(index, index + 1) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDownward,
                                            contentDescription = "Move down",
                                            tint = NexaColors.TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (!isActive) {
                                    IconButton(
                                        onClick = { onRemoveFromQueue(index) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove from queue",
                                            tint = NexaColors.TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLyricsSheet && song != null) {
        LyricsBottomSheet(
            song = song,
            positionMs = playerState.positionMs,
            onDismiss = { showLyricsSheet = false }
        )
    }
}
