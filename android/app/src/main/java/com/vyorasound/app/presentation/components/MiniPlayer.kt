package com.vyorasound.app.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vyorasound.app.player.PlayerUiState
import com.vyorasound.app.presentation.theme.NexaColors

@Composable
fun MiniPlayer(
    playerState: PlayerUiState,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val song = playerState.currentSong
    AnimatedVisibility(
        visible = song != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        if (song != null) {
            val progress = if (playerState.durationMs > 0L) {
                (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val shape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(shape)
                    .background(if (NexaColors.IsPureGlass) Color.Transparent else NexaColors.SurfaceHigh)
                    .then(if (NexaColors.IsPureGlass) Modifier else Modifier.border(1.dp, NexaColors.GlassBorderSubtle, shape))
                    .clickable(onClick = onOpenNowPlaying)
                    .testTag("mini_player")
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NexaArtwork(
                        song.thumbnailUrl,
                        song.title,
                        shape = RoundedCornerShape(11.dp),
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = NexaColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            playerState.errorMessage ?: song.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (playerState.errorMessage != null) NexaColors.Error else NexaColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (playerState.errorMessage != null) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(40.dp).testTag("mini_player_retry")) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Coba putar ulang", tint = NexaColors.Error)
                        }
                    } else {
                        IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(40.dp).testTag("mini_player_play_pause")) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(NexaColors.Primary), contentAlignment = Alignment.Center) {
                                if (playerState.isBuffering && !playerState.isPlaying) {
                                    CircularProgressIndicator(color = NexaColors.OnPrimary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(
                                        if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playerState.isPlaying) "Jeda" else "Putar",
                                        tint = NexaColors.OnPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = onSkipNext, modifier = Modifier.size(40.dp).testTag("mini_player_next")) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Lagu berikutnya", tint = NexaColors.TextPrimary)
                    }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (NexaColors.IsPureGlass) Color.White.copy(alpha = 0.12f) else NexaColors.BackgroundElevated)) {
                    Box(Modifier.fillMaxWidth(progress).height(2.dp).background(NexaColors.Primary))
                }
            }
        }
    }
}
