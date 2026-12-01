package com.vyorasound.app.presentation.player

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.vyorasound.app.repository.AbleStyleVideoResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val VIDEO_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36"

@OptIn(UnstableApi::class)
@Composable
fun YouTubeVideoSurface(
    videoId: String,
    title: String,
    artist: String,
    positionMs: Long,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(context) {
        val dataSource = DefaultHttpDataSource.Factory()
            .setUserAgent(VIDEO_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSource))
            .build()
            .apply {
                // The primary music session remains the audio source and owns playback controls.
                volume = 0f
            }
    }
    var loading by remember(videoId) { mutableStateOf(true) }
    var error by remember(videoId) { mutableStateOf<String?>(null) }
    var resolvedId by remember(videoId) { mutableStateOf<String?>(null) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) loading = false
            }

            override fun onPlayerError(playbackError: PlaybackException) {
                loading = false
                error = "Video gagal dimuat. Coba kembali ke mode Audio."
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(videoId) {
        loading = true
        error = null
        resolvedId = null
        val result = withContext(Dispatchers.IO) {
            runCatching { AbleStyleVideoResolver().resolve(videoId, title, artist) }
        }
        result.onSuccess { stream ->
            player.setMediaItem(
                MediaItem.Builder()
                    .setMediaId(videoId)
                    .setUri(stream.url)
                    .setMimeType(stream.mimeType)
                    .build(),
                positionMs.coerceAtLeast(0L)
            )
            player.prepare()
            resolvedId = videoId
            if (isPlaying) player.play() else player.pause()
        }.onFailure { failure ->
            loading = false
            error = failure.message ?: "Video untuk lagu ini tidak tersedia."
        }
    }

    LaunchedEffect(isPlaying, resolvedId) {
        if (resolvedId == videoId) {
            if (isPlaying) player.play() else player.pause()
        }
    }

    LaunchedEffect(positionMs, resolvedId) {
        if (resolvedId == videoId && player.playbackState == Player.STATE_READY) {
            val drift = abs(player.currentPosition - positionMs)
            if (drift > 1800L) player.seekTo(positionMs.coerceAtLeast(0L))
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    useController = false
                    this.player = player
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view -> view.player = player }
        )
        if (loading && error == null) {
            CircularProgressIndicator(color = Color.White)
        }
        if (error != null) {
            Text(
                text = error ?: "",
                color = Color.White
            )
        }
    }
}
