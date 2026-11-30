package com.vyorasound.app.presentation.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LrclibTrackDto
import com.vyorasound.app.network.NetworkModule
import com.vyorasound.app.presentation.theme.NexaColors
import kotlinx.coroutines.delay

private data class TimedLyricLine(val timeMs: Long, val text: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsBottomSheet(song: Song, positionMs: Long, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var lyrics by remember(song.id) { mutableStateOf<LrclibTrackDto?>(null) }
    var loading by remember(song.id) { mutableStateOf(true) }
    var error by remember(song.id) { mutableStateOf(false) }
    var retryKey by remember(song.id) { mutableIntStateOf(0) }

    LaunchedEffect(song.id, retryKey) {
        loading = true
        error = false
        lyrics = null
        try {
            val api = NetworkModule.lrclibApiService
            val duration = (song.durationMs / 1000L).takeIf { it > 0L }?.toInt()
            var result = runCatching {
                api.getLyrics(
                    trackName = song.title,
                    artistName = song.artist,
                    albumName = song.album?.takeIf { it.isNotBlank() },
                    durationSeconds = duration
                )
            }.getOrNull()?.takeIf { it.isSuccessful }?.body()

            if (result == null || (result.plainLyrics.isNullOrBlank() && result.syncedLyrics.isNullOrBlank())) {
                delay(350)
                val search = api.searchLyrics("\${song.title} \${song.artist}".trim())
                if (search.isSuccessful) {
                    val candidates = search.body().orEmpty()
                    result = candidates.firstOrNull { candidate ->
                        candidate.trackName.equals(song.title, ignoreCase = true) &&
                            candidate.artistName.equals(song.artist, ignoreCase = true) &&
                            (!candidate.plainLyrics.isNullOrBlank() || !candidate.syncedLyrics.isNullOrBlank())
                    } ?: candidates.firstOrNull {
                        !it.plainLyrics.isNullOrBlank() || !it.syncedLyrics.isNullOrBlank()
                    }
                }
            }
            lyrics = result
            error = result == null
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
        }
    }

    val timedLines = remember(lyrics?.syncedLyrics) { parseTimedLyrics(lyrics?.syncedLyrics.orEmpty()) }
    val plainLines = remember(lyrics?.plainLyrics) {
        lyrics?.plainLyrics.orEmpty().lines().filter { it.isNotBlank() }
    }
    val activeIndex = remember(timedLines, positionMs) {
        timedLines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    }

    LaunchedEffect(activeIndex, timedLines.size) {
        if (timedLines.isNotEmpty()) listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NexaColors.Surface,
        contentColor = NexaColors.TextPrimary,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(NexaColors.Surface, NexaColors.Background)))
                .padding(horizontal = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape)
                        .background(NexaColors.Primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = NexaColors.Primary)
                }
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        "LIRIK LAGU",
                        style = MaterialTheme.typography.labelSmall,
                        color = NexaColors.Primary,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                    Text(song.title, style = MaterialTheme.typography.titleMedium, color = NexaColors.TextPrimary, maxLines = 1)
                    Text(song.artist, style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary, maxLines = 1)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup lirik", tint = NexaColors.TextSecondary)
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(NexaColors.GlassStrong))

            when {
                loading -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = NexaColors.Primary)
                        Spacer(Modifier.height(16.dp))
                        Text("Mencari lirik lagu…", color = NexaColors.TextSecondary)
                    }
                }
                error || (timedLines.isEmpty() && plainLines.isEmpty()) -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = NexaColors.TextSecondary, modifier = Modifier.size(42.dp))
                        Spacer(Modifier.height(14.dp))
                        Text("Lirik belum ditemukan", color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Coba cari lagi beberapa saat lagi. Tidak semua lagu tersedia di LRCLIB.",
                            color = NexaColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = { retryKey++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Text(" Coba lagi")
                        }
                    }
                }
                timedLines.isNotEmpty() -> {
                    Text(
                        "LIRIK SINKRON",
                        color = NexaColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 14.dp, bottom = 10.dp)
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 28.dp, bottom = 44.dp)
                    ) {
                        itemsIndexed(timedLines) { index, line ->
                            val active = index == activeIndex
                            Text(
                                text = line.text.ifBlank { "♪" },
                                color = if (active) NexaColors.TextPrimary else NexaColors.TextSecondary.copy(alpha = 0.58f),
                                fontSize = if (active) 25.sp else 20.sp,
                                lineHeight = if (active) 34.sp else 29.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        "LIRIK LENGKAP",
                        color = NexaColors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 14.dp, bottom = 8.dp)
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 42.dp)
                    ) {
                        itemsIndexed(plainLines) { _, line ->
                            Text(
                                text = line,
                                color = NexaColors.TextPrimary,
                                fontSize = 19.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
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
    }.sortedBy { it.timeMs }
}
