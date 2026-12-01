package com.vyorasound.app.presentation.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.presentation.theme.NexaColors

private data class PreviewLyricLine(val timeMs: Long, val text: String)

@Composable
fun NowPlayingLyricsPreview(song: Song, positionMs: Long) {
    val songContext = LocalContext.current
    var lines by remember(song.id) { mutableStateOf<List<PreviewLyricLine>>(emptyList()) }
    var expanded by remember(song.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()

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

    LaunchedEffect(activeIndex, expanded, lines.size) {
        if (expanded && lines.isNotEmpty()) {
            listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        NexaColors.Glass.copy(alpha = 0.46f),
                        NexaColors.Surface.copy(alpha = 0.30f)
                    )
                )
            )
            .clickable { expanded = !expanded }
            .padding(horizontal = 14.dp, vertical = if (expanded) 12.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (expanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "LIRIK SINKRON",
                        color = NexaColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "LRCLIB · highlight baris & kata",
                        color = NexaColors.TextSecondary.copy(alpha = 0.72f),
                        fontSize = 10.sp
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Tutup lirik",
                    tint = NexaColors.TextSecondary
                )
            }
            if (lines.isEmpty()) {
                Text(
                    text = "Lirik tersinkron belum tersedia",
                    color = NexaColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 18.dp)
                ) {
                    itemsIndexed(lines) { index, line ->
                        val active = index == activeIndex
                        val nextLineTime = lines.getOrNull(index + 1)?.timeMs
                            ?: (line.timeMs + 4_000L)
                        val lineDuration = (nextLineTime - line.timeMs).coerceAtLeast(1L)
                        val elapsed = (positionMs - line.timeMs).coerceIn(0L, lineDuration)
                        val wordIndex = estimatedWordIndex(line.text, elapsed, lineDuration)
                        val annotatedLine = remember(line.text, active, wordIndex) {
                            buildAnnotatedString {
                                val wordRegex = Regex("\\S+")
                                var cursor = 0
                                val words = wordRegex.findAll(line.text).toList()
                                words.forEachIndexed { wordNumber, match ->
                                    if (match.range.first > cursor) {
                                        withStyle(SpanStyle(color = if (active) NexaColors.TextPrimary else NexaColors.TextSecondary)) {
                                            append(line.text.substring(cursor, match.range.first))
                                        }
                                    }
                                    val wordColor = when {
                                        !active -> NexaColors.TextSecondary
                                        wordNumber < wordIndex -> NexaColors.Primary.copy(alpha = 0.72f)
                                        wordNumber == wordIndex -> NexaColors.Primary
                                        else -> NexaColors.TextPrimary.copy(alpha = 0.72f)
                                    }
                                    withStyle(
                                        SpanStyle(
                                            color = wordColor,
                                            fontWeight = if (active && wordNumber == wordIndex) FontWeight.Black else if (active) FontWeight.Bold else FontWeight.SemiBold
                                        )
                                    ) {
                                        append(match.value)
                                    }
                                    cursor = match.range.last + 1
                                }
                                if (cursor < line.text.length) {
                                    withStyle(SpanStyle(color = if (active) NexaColors.TextPrimary else NexaColors.TextSecondary)) {
                                        append(line.text.substring(cursor))
                                    }
                                }
                            }
                        }
                        Text(
                            text = annotatedLine,
                            modifier = Modifier.fillMaxWidth().alpha(
                                when {
                                    active -> 1f
                                    kotlin.math.abs(index - activeIndex) == 1 -> 0.58f
                                    else -> 0.30f
                                }
                            ),
                            fontSize = if (active) 21.sp else 17.sp,
                            lineHeight = if (active) 28.sp else 23.sp,
                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.weight(1f).heightIn(min = 72.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (lines.isEmpty()) {
                        Text(
                            text = "KETUK UNTUK MELIHAT LIRIK",
                            color = NexaColors.TextSecondary.copy(alpha = 0.55f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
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
                            Text(
                                text = lines.getOrNull(currentIndex)?.text.orEmpty(),
                                modifier = Modifier.fillMaxWidth(),
                                color = NexaColors.TextPrimary,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Buka lirik",
                    tint = NexaColors.TextSecondary.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * LRCLIB only provides line timestamps. Word highlighting is therefore estimated
 * by distributing each line's time across its words, weighted by word length and
 * punctuation pauses. It is visual guidance, not true phoneme-level karaoke timing.
 */
private fun estimatedWordIndex(text: String, elapsedMs: Long, durationMs: Long): Int {
    val words = Regex("\\S+").findAll(text).map { it.value }.toList()
    if (words.isEmpty()) return 0
    val weights = words.map { word ->
        word.count { it.isLetterOrDigit() }.coerceAtLeast(1).toFloat() +
            (if (word.endsWith(",") || word.endsWith(";")) 0.8f else 0f) +
            (if (word.endsWith(".") || word.endsWith("!") || word.endsWith("?")) 1.8f else 0f)
    }
    val totalWeight = weights.sum().coerceAtLeast(1f)
    val progress = (elapsedMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val target = progress * totalWeight
    var accumulated = 0f
    weights.forEachIndexed { index, weight ->
        accumulated += weight
        if (target < accumulated) return index
    }
    return words.lastIndex
}
