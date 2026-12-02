package com.vyorasound.app.presentation.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LrclibTrackDto
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.presentation.theme.NexaColors

private data class TimedLyricLine(val timeMs: Long, val text: String)

@Composable
fun LyricsInlineContent(song: Song, positionMs: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var lyrics by remember(song.id) { mutableStateOf<LrclibTrackDto?>(null) }
    var loading by remember(song.id) { mutableStateOf(true) }
    var error by remember(song.id) { mutableStateOf(false) }
    var retryKey by remember(song.id) { mutableIntStateOf(0) }

    LaunchedEffect(song.id, retryKey) {
        loading = true
        error = false
        try {
            lyrics = LyricsRepository.getLyrics(context, song, forceRefresh = retryKey > 0)
            error = lyrics == null
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
        }
    }

    val timedLines = remember(lyrics?.syncedLyrics) { parseTimedLyrics(lyrics?.syncedLyrics.orEmpty()) }
    val plainLines = remember(lyrics?.plainLyrics) { lyrics?.plainLyrics.orEmpty().lines().filter { it.isNotBlank() } }
    val activeIndex = remember(timedLines, positionMs) {
        timedLines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(430.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        NexaColors.Surface.copy(alpha = 0.38f),
                        NexaColors.Background.copy(alpha = 0.10f)
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text(
            "LIRIK",
            color = NexaColors.TextSecondary,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
        when {
            loading -> {
                Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NexaColors.Primary)
                }
            }
            error || (timedLines.isEmpty() && plainLines.isEmpty()) -> {
                Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = NexaColors.TextSecondary)
                        Spacer(Modifier.height(12.dp))
                        Text("Lirik belum ditemukan", color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Text("Lagu ini mungkin belum tersedia di LRCLIB.", color = NexaColors.TextSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { retryKey++ }) {
                            androidx.compose.material3.Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Text(" Coba lagi")
                        }
                    }
                }
            }
            timedLines.isNotEmpty() -> {
                val start = (activeIndex - 2).coerceAtLeast(0)
                val end = (activeIndex + 5).coerceAtMost(timedLines.lastIndex)
                for (index in start..end) {
                    val line = timedLines[index]
                    val distance = kotlin.math.abs(index - activeIndex)
                    val active = index == activeIndex
                    Text(
                        text = line.text.ifBlank { "♪" },
                        color = if (active) NexaColors.TextPrimary else NexaColors.TextSecondary.copy(alpha = when (distance) { 1 -> 0.58f; 2 -> 0.38f; else -> 0.24f }),
                        fontSize = if (active) 29.sp else 24.sp,
                        lineHeight = if (active) 37.sp else 32.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (active) Modifier.clip(RoundedCornerShape(12.dp)).background(NexaColors.Primary.copy(alpha = 0.09f)).padding(horizontal = 12.dp, vertical = 9.dp) else Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                    )
                }
            }
            else -> {
                for (line in plainLines) {
                    Text(line, color = NexaColors.TextPrimary, fontSize = 23.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun parseTimedLyrics(raw: String): List<TimedLyricLine> {
    val pattern = Regex("""\[(\d{2}):(\d{2})(?:[.:](\d{1,3}))?\](.*)""")
    return raw.lineSequence().mapNotNull { line ->
        val match = pattern.matchEntire(line.trim()) ?: return@mapNotNull null
        val minutes = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
        val seconds = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
        val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        TimedLyricLine(minutes * 60_000L + seconds * 1_000L + fraction, match.groupValues[4].trim())
    }.sortedBy { it.timeMs }.toList()
}
