package com.vyorasound.app.presentation.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.player.PlayerUiState
import com.vyorasound.app.presentation.components.NexaArtwork
import com.vyorasound.app.utils.TimeUtils
import com.vyorasound.app.network.LrclibTrackDto
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.presentation.theme.NexaColors

private data class TimedLyricLine(val timeMs: Long, val text: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsBottomSheet(song: Song, positionMs: Long, playerState: PlayerUiState, onTogglePlayPause: () -> Unit, onSkipNext: () -> Unit, onSkipPrevious: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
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
    val plainLines = remember(lyrics?.plainLyrics) {
        lyrics?.plainLyrics.orEmpty().lines().filter { it.isNotBlank() }
    }
    val activeIndex = remember(timedLines, positionMs) {
        timedLines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    }

    LaunchedEffect(activeIndex, timedLines.size) {
        if (timedLines.isNotEmpty()) {
            listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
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
                .heightIn(min = screenHeight * 0.94f, max = screenHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            NexaColors.Surface.copy(alpha = 0.98f),
                            NexaColors.Background.copy(alpha = 0.99f)
                        )
                    )
                )
                .padding(horizontal = 22.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp, bottom = 14.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(NexaColors.GlassBorder)
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "LIRIK DARI LRCLIB",
                        style = MaterialTheme.typography.labelSmall,
                        color = NexaColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.3.sp
                    )
                    Text(
                        song.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = NexaColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.titleSmall,
                        color = NexaColors.TextSecondary,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup lirik", tint = NexaColors.TextSecondary)
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(NexaColors.GlassStrong.copy(alpha = 0.7f)))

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
                        "SINKRON DENGAN PEMUTARAN",
                        color = NexaColors.TextSecondary.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.15.sp,
                        modifier = Modifier.padding(top = 14.dp, bottom = 8.dp)
                    )
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 22.dp, bottom = 36.dp)
                    ) {
                        itemsIndexed(timedLines) { index, line ->
                            val active = index == activeIndex
                            val distance = kotlin.math.abs(index - activeIndex)
                            val inactiveAlpha = when {
                                distance == 1 -> 0.52f
                                distance == 2 -> 0.34f
                                else -> 0.22f
                            }
                            if (active) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(15.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    NexaColors.Primary.copy(alpha = 0.16f),
                                                    NexaColors.Accent.copy(alpha = 0.07f),
                                                    NexaColors.Glass.copy(alpha = 0.02f)
                                                )
                                            )
                                        )
                                        .padding(horizontal = 13.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier
                                            .size(width = 3.dp, height = 34.dp)
                                            .clip(CircleShape)
                                            .background(NexaColors.Primary.copy(alpha = 0.9f))
                                    )
                                    Text(
                                        text = line.text.ifBlank { "♪" },
                                        color = NexaColors.TextPrimary,
                                        fontSize = 27.sp,
                                        lineHeight = 35.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(start = 12.dp).fillMaxWidth()
                                    )
                                }
                            } else {
                                Text(
                                    text = line.text.ifBlank { "♪" },
                                    color = NexaColors.TextSecondary.copy(alpha = inactiveAlpha),
                                    fontSize = 21.sp,
                                    lineHeight = 29.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 5.dp)
                                )
                            }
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
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 32.dp)
                    ) {
                        itemsIndexed(plainLines) { _, line ->
                            Text(
                                text = line,
                                color = NexaColors.TextPrimary,
                                fontSize = 19.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NexaArtwork(
                    url = song.thumbnailUrl,
                    contentDescription = song.title,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.size(46.dp)
                )
                Column(Modifier.weight(1f).padding(start = 11.dp)) {
                    Text(song.title, color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(song.artist, color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup lirik", tint = NexaColors.TextSecondary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onSkipPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = NexaColors.TextPrimary, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.padding(horizontal = 22.dp)) {
                    Icon(if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playerState.isPlaying) "Jeda" else "Putar", tint = NexaColors.TextPrimary, modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = onSkipNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = NexaColors.TextPrimary, modifier = Modifier.size(30.dp))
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
