package com.vyorasound.app.presentation.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.presentation.theme.NexaColors

private data class PreviewLyricLine(val timeMs: Long, val text: String)

@Composable
fun NowPlayingLyricsPreview(song: Song, positionMs: Long) {
    val context = LocalContext.current
    var lines by remember(song.id) { mutableStateOf<List<PreviewLyricLine>>(emptyList()) }

    LaunchedEffect(song.id) {
        lines = emptyList()
        val result = runCatching { LyricsRepository.getLyrics(context, song) }.getOrNull()
        val pattern = Regex("""\\[(\\d{2}):(\\d{2})(?:[.:](\\d{1,3}))?\\](.*)""")
        lines = result?.syncedLyrics.orEmpty().lineSequence().mapNotNull { raw ->
            val match = pattern.matchEntire(raw.trim()) ?: return@mapNotNull null
            val minutes = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val seconds = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            val text = match.groupValues[4].trim()
            if (text.isBlank()) null else PreviewLyricLine(minutes * 60_000L + seconds * 1_000L + fraction, text)
        }.sortedBy { it.timeMs }.toList()
    }

    if (lines.isNotEmpty()) {
        val activeIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
        val line = lines[activeIndex]
        val nextTime = lines.getOrNull(activeIndex + 1)?.timeMs ?: line.timeMs + 4_000L
        val duration = (nextTime - line.timeMs).coerceAtLeast(1L)
        val progress = if (activeIndex == lines.lastIndex && positionMs >= line.timeMs + duration) 1f
            else ((positionMs - line.timeMs).toFloat() / duration).coerceIn(0f, 1f)
        val smoothProgress by animateFloatAsState(
            targetValue = progress,
            animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
            label = "lyric_sweep_progress"
        )
        val sweepStart = (smoothProgress - 0.045f).coerceAtLeast(0f)
        val boundary = (smoothProgress + 0.045f).coerceAtMost(1f)
        val muted = NexaColors.TextSecondary.copy(alpha = 0.82f)
        val lyricBrush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0f to NexaColors.Primary,
                sweepStart to NexaColors.Primary,
                smoothProgress to NexaColors.Primary.copy(alpha = 0.88f),
                boundary to muted,
                1f to muted
            )
        )
        AnimatedContent(
            targetState = activeIndex,
            transitionSpec = {
                (slideInVertically(animationSpec = tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                    (slideOutVertically(animationSpec = tween(200)) { -it / 4 } + fadeOut(tween(160)))
            },
            label = "lyric_preview_slide_fade"
        ) { index ->
            val current = lines.getOrNull(index)?.text.orEmpty()
            Text(
                text = current,
                modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp).padding(top = 4.dp),
                style = androidx.compose.ui.text.TextStyle(
                    brush = if (index == activeIndex) lyricBrush else Brush.horizontalGradient(listOf(muted, muted)),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Start
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
