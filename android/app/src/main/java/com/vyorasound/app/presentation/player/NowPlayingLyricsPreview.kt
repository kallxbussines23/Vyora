package com.vyorasound.app.presentation.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LyricsRepository

private data class PreviewLyricLine(val timeMs: Long, val text: String)

@Composable
fun NowPlayingLyricsPreview(song: Song, positionMs: Long, onClick: () -> Unit) {
    val songContext = LocalContext.current
    var lines by remember(song.id) { mutableStateOf<List<PreviewLyricLine>>(emptyList()) }

    LaunchedEffect(song.id) {
        lines = emptyList()
        val result = runCatching { LyricsRepository.getLyrics(songContext, song) }.getOrNull()
        val pattern = Regex("""\[(\d{2}):(\d{2})(?:[.:](\d{1,3}))?\](.*)""")
        lines = result?.syncedLyrics.orEmpty().lineSequence().mapNotNull { raw ->
            val match = pattern.matchEntire(raw.trim()) ?: return@mapNotNull null
            val minutes = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val seconds = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            val text = match.groupValues[4].trim()
            if (text.isBlank()) null else PreviewLyricLine(
                minutes * 60_000L + seconds * 1_000L + fraction,
                text
            )
        }.sortedBy { it.timeMs }.toList()
    }

    val activeIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)

    Box(
        modifier = Modifier.fillMaxWidth().height(112.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (lines.isEmpty()) {
            Text(
                text = "LIRIK",
                color = Color.White.copy(alpha = 0.24f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )
        } else {
            AnimatedContent(
                targetState = activeIndex,
                transitionSpec = {
                    (slideInVertically { height -> height / 3 } + fadeIn()) togetherWith
                        (slideOutVertically { height -> -height / 3 } + fadeOut())
                },
                label = "lyrics_line_slide"
            ) { currentIndex ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                (-1..1).forEach { offset ->
                    val index = currentIndex + offset
                    val active = offset == 0
                    val line = lines.getOrNull(index)
                    if (line != null) {
                        Text(
                            text = line.text,
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (active) 1f else 0.28f)
                                .graphicsLayer {
                                    scaleX = if (active) 1f else 0.91f
                                    scaleY = if (active) 1f else 0.88f
                                },
                            color = if (active) Color.Unspecified else Color.White.copy(alpha = 0.65f),
                            style = androidx.compose.ui.text.TextStyle(
                                brush = if (active) {
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF858585),
                                            Color.White,
                                            Color(0xFFBDBDBD),
                                            Color.White
                                        )
                                    )
                                } else {
                                    Brush.linearGradient(listOf(Color(0xFF777777), Color(0xFFB0B0B0)))
                                },
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = if (active) FontWeight.Black else FontWeight.Bold,
                                fontSize = if (active) 19.sp else 14.sp,
                                letterSpacing = if (active) 0.15.sp else 0.sp,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                }
            }
        }
    }
}
