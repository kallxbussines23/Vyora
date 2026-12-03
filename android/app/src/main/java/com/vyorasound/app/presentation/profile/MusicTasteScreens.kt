package com.vyorasound.app.presentation.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.database.ListeningStatEntry
import com.vyorasound.app.domain.model.Artist
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.domain.model.SearchFilter
import com.vyorasound.app.domain.repository.MusicRepository
import com.vyorasound.app.presentation.components.NexaArtwork
import com.vyorasound.app.presentation.theme.NexaColors

/*
 * Design Read: a calm, editorial music identity flow and listening dashboard.
 * ENERGY 2 / RHYTHM 3 / MOTION 2. Charcoal surfaces, lavender as the single accent,
 * image-led artist choices, restrained transitions, clear hierarchy and no decorative glass.
 */
private val tasteGenres = listOf(
    "Pop", "Indie", "R&B", "Hip-hop", "Rock", "Jazz",
    "Electronic", "Dangdut", "K-pop", "Akustik", "Klasik", "Alternative"
)
private val artistSuggestions = listOf(
    "Hindia", "Tulus", "NIKI", "Bernadya", "Mahalini", "Juicy Luicy",
    "Pamungkas", "Fourtwnty", "Sal Priadi", "Nadin Amizah", "Sheila On 7", "Dewa 19"
)

@Composable
fun MusicTasteOnboardingScreen(
    name: String,
    initialGenres: List<String>,
    initialArtists: List<String>,
    musicRepository: MusicRepository,
    modifier: Modifier = Modifier,
    onSave: (String, List<String>, List<String>) -> Unit
) {
    var page by remember { mutableStateOf(0) }
    var displayName by remember(name) { mutableStateOf(name) }
    var selectedGenres by remember(initialGenres) { mutableStateOf(initialGenres.toSet()) }
    var selectedArtistNames by remember(initialArtists) { mutableStateOf(initialArtists.toSet()) }
    var artistProfiles by remember { mutableStateOf<List<Artist>>(emptyList()) }

    LaunchedEffect(selectedArtistNames, page) {
        if (page != 2 || selectedArtistNames.isEmpty()) return@LaunchedEffect
        val loaded = selectedArtistNames.take(10).mapNotNull { artistName ->
            musicRepository.search(artistName, SearchFilter.ARTISTS).getOrNull()?.artists?.firstOrNull()
        }
        artistProfiles = loaded.distinctBy { it.browseId }
    }

    Column(
        modifier = modifier.fillMaxSize().background(NexaColors.Background)
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("VYORA", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 2.sp), color = NexaColors.TextPrimary)
            Spacer(Modifier.weight(1f))
            Text("${page + 1} / 3", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Box(
                    Modifier.weight(1f).height(3.dp).clip(CircleShape)
                        .background(if (index <= page) NexaColors.Primary else NexaColors.GlassBorderSubtle)
                )
            }
        }

        AnimatedContent(
            targetState = page,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (initialState == 0 && targetState == 1) {
                    fadeIn(tween(360)) togetherWith fadeOut(tween(220))
                } else {
                    slideInVertically(initialOffsetY = { it / 5 }, animationSpec = tween(360)) + fadeIn(tween(360)) togetherWith fadeOut(tween(200))
                }
            },
            label = "taste-onboarding-pages"
        ) { currentPage ->
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp).padding(top = 30.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                when (currentPage) {
                    0 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("BIAR KAMI MENYAPA KAMU", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp), color = NexaColors.Primary)
                            Text("Nama kamu siapa?", style = MaterialTheme.typography.displaySmall, color = NexaColors.TextPrimary)
                            Text("Kami gunakan nama ini untuk menyambutmu di Vyora.", style = MaterialTheme.typography.bodyLarge, color = NexaColors.TextSecondary)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it.take(40) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Nama panggilan") },
                            placeholder = { Text("Tulis nama kamu") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("SELERA MUSIK", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp), color = NexaColors.Primary)
                            Text("Apa genre favoritmu?", style = MaterialTheme.typography.displaySmall, color = NexaColors.TextPrimary)
                            Text("Pilih beberapa yang paling sering kamu dengarkan. Nanti kami sesuaikan rekomendasi Beranda dan Jelajahi.", style = MaterialTheme.typography.bodyLarge, color = NexaColors.TextSecondary)
                        }
                        GenreChoices(selectedGenres) { genre ->
                            selectedGenres = if (genre in selectedGenres) selectedGenres - genre else selectedGenres + genre
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("ARTIS PILIHAN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.6.sp), color = NexaColors.Primary)
                            Text("Siapa artis favoritmu?", style = MaterialTheme.typography.displaySmall, color = NexaColors.TextPrimary)
                            Text("Pilih wajah dan nama yang kamu kenal. Kamu bisa memilih lebih dari satu.", style = MaterialTheme.typography.bodyLarge, color = NexaColors.TextSecondary)
                        }
                        ArtistSearchPicker(
                            selected = selectedArtistNames,
                            selectedProfiles = artistProfiles,
                            musicRepository = musicRepository,
                            onToggle = { artist ->
                                selectedArtistNames = if (artist in selectedArtistNames) selectedArtistNames - artist else if (selectedArtistNames.size < 10) selectedArtistNames + artist else selectedArtistNames
                            }
                        )
                        Text("Pilih minimal 3 dan maksimal 10 artis · ${selectedArtistNames.size}/10", style = MaterialTheme.typography.labelMedium, color = if (selectedArtistNames.size >= 3) NexaColors.Primary else NexaColors.TextSecondary)
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    when (page) {
                        0 -> if (displayName.isNotBlank()) page = 1
                        1 -> page = 2
                        else -> if (selectedArtistNames.size in 3..10) onSave(displayName.trim(), selectedGenres.toList(), selectedArtistNames.toList())
                    }
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary, contentColor = NexaColors.OnPrimary),
                contentPadding = PaddingValues(horizontal = 20.dp),
                enabled = page != 2 || selectedArtistNames.size in 3..10
            ) {
                Text(if (page == 2) "Selesai" else "Lanjutkan", style = MaterialTheme.typography.titleMedium)
            }
            if (page > 0) {
                TextButton(onClick = { page-- }, modifier = Modifier.fillMaxWidth()) {
                    Text("Kembali", color = NexaColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    name: String,
    totalListeningMs: Long,
    totalPlays: Int,
    listeningStats: List<ListeningStatEntry>,
    preferredGenres: List<String>,
    preferredArtists: List<String>,
    artistProfiles: List<Artist>,
    recentlyPlayed: List<Song>,
    musicRepository: MusicRepository,
    onBack: () -> Unit,
    onSaveMusicTaste: (String, List<String>, List<String>) -> Unit,
    onPlaySong: (Song, List<Song>?) -> Unit
) {
    var editingTaste by remember { mutableStateOf(false) }
    var displayName by remember(name) { mutableStateOf(name) }
    var selectedGenres by remember(preferredGenres) { mutableStateOf(preferredGenres.toSet()) }
    var selectedArtists by remember(preferredArtists) { mutableStateOf(preferredArtists.toSet()) }
    var resolvedArtists by remember(artistProfiles) { mutableStateOf(artistProfiles) }

    LaunchedEffect(selectedArtists, editingTaste) {
        if (!editingTaste || selectedArtists.isEmpty()) return@LaunchedEffect
        resolvedArtists = selectedArtists.take(10).mapNotNull { artistName ->
            musicRepository.search(artistName, SearchFilter.ARTISTS).getOrNull()?.artists?.firstOrNull()
        }.distinctBy { it.browseId }
    }

    val totalMs = totalListeningMs.coerceAtLeast(0L)
    val hours = totalMs / 3_600_000L
    val minutes = (totalMs % 3_600_000L) / 60_000L
    val listeningLabel = if (hours > 0) "${hours}j ${minutes}m" else "${minutes} menit"
    val currentMonthKey = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date())
    val monthLabel = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale("id", "ID")).format(java.util.Date())
    val monthStats = listeningStats.filter { it.monthKey == currentMonthKey }
    val monthListeningMs = monthStats.sumOf { it.listeningMs }
    val monthHours = monthListeningMs / 3_600_000L
    val monthMinutes = (monthListeningMs % 3_600_000L) / 60_000L
    val monthListeningLabel = if (monthHours > 0) "${monthHours}j ${monthMinutes}m" else "${monthMinutes} menit"
    val monthPlays = monthStats.sumOf { it.playCount }
    val artistCounts = monthStats.filter { it.artist.isNotBlank() }.groupBy { it.artist.trim() }
        .mapValues { (_, entries) -> entries.sumOf { it.playCount } }
        .entries.sortedByDescending { it.value }.take(5)
    val topMonthTrack = monthStats.filter { it.playCount > 0 }.maxByOrNull { it.playCount }
    val maxCount = artistCounts.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1

    Column(Modifier.fillMaxSize().background(NexaColors.Background).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = NexaColors.TextPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text("Profil musik", style = MaterialTheme.typography.headlineSmall, color = NexaColors.TextPrimary)
                Text("Ruang dengarmu", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
            Icon(Icons.Rounded.Person, contentDescription = null, tint = NexaColors.Primary, modifier = Modifier.size(25.dp))
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 28.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Halo, ${name.ifBlank { "pendengar" }}.", style = MaterialTheme.typography.displaySmall, color = NexaColors.TextPrimary)
                Text("Inilah ringkasan perjalanan musikmu.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
            }

            Column(
                Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(NexaColors.Surface)
                    .border(1.dp, NexaColors.GlassBorderSubtle, RoundedCornerShape(22.dp)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("TOTAL WAKTU MENDENGARKAN", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp), color = NexaColors.TextSecondary)
                Text(listeningLabel, style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, lineHeight = 44.sp), color = NexaColors.Primary)
                Box(Modifier.fillMaxWidth().height(1.dp).background(NexaColors.GlassBorderSubtle))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    StatValue(totalPlays.toString(), "Total pemutaran", Modifier.weight(1f))
                    StatValue(recentlyPlayed.size.toString(), "Riwayat tersimpan", Modifier.weight(1f))
                    StatValue(artistCounts.size.toString(), "Artis bulan ini", Modifier.weight(1f))
                }
            }

            Column(
                Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))
                    .background(NexaColors.Surface)
                    .border(1.dp, NexaColors.GlassBorderSubtle, RoundedCornerShape(24.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("VYORA WRAPPED", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp), color = NexaColors.Primary)
                Text(monthLabel, style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                Text(monthListeningLabel, style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp, lineHeight = 40.sp), color = NexaColors.Primary)
                Text("total waktu mendengarkan bulan ini", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                Box(Modifier.fillMaxWidth().height(1.dp).background(NexaColors.GlassBorderSubtle))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    StatValue(monthPlays.toString(), "Pemutaran", Modifier.weight(1f))
                    StatValue(artistCounts.size.toString(), "Artis", Modifier.weight(1f))
                    StatValue(monthStats.count { it.listeningMs > 0L }.toString(), "Lagu", Modifier.weight(1f))
                }
                if (artistCounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("ARTIS TERATAS", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
                        Text(artistCounts.first().key, style = MaterialTheme.typography.titleMedium, color = NexaColors.TextPrimary)
                    }
                }
                if (topMonthTrack != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("LAGU TERATAS", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
                        Text(topMonthTrack.title, style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(topMonthTrack.artist, style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (monthPlays == 0 && monthListeningMs == 0L) {
                    Text("Mulai dengarkan musik untuk mengisi Wrapped bulan ini.", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Artis yang sering diputar", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                        Text("Berdasarkan pemutaran bulan ini", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                    }
                    Text("${monthPlays} pemutaran", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
                }
                if (artistCounts.isEmpty()) {
                    Text("Grafik artis bulan ini akan muncul setelah kamu mulai mendengarkan musik.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
                } else {
                    Column(
                        Modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(NexaColors.Surface).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        artistCounts.forEach { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.key, style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${entry.value} lagu", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
                                }
                                Canvas(Modifier.fillMaxWidth().height(7.dp)) {
                                    drawRoundRect(color = NexaColors.GlassBorderSubtle, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                                    drawRoundRect(color = NexaColors.Primary, size = androidx.compose.ui.geometry.Size(size.width * entry.value / maxCount, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Baru didengarkan", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                if (recentlyPlayed.isEmpty()) {
                    Text("Belum ada riwayat lagu.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
                } else recentlyPlayed.take(5).forEach { song ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPlaySong(song, recentlyPlayed) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexaArtwork(song.thumbnailUrl, song.title, Modifier.size(48.dp), RoundedCornerShape(10.dp))
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Selera musik", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { editingTaste = !editingTaste }) { Text(if (editingTaste) "Tutup" else "Ubah", color = NexaColors.Primary) }
                }
                if (editingTaste) {
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it.take(40) }, modifier = Modifier.fillMaxWidth(), label = { Text("Nama panggilan") }, singleLine = true)
                    Text("Genre favorit", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                    GenreChoices(selectedGenres) { genre -> selectedGenres = if (genre in selectedGenres) selectedGenres - genre else selectedGenres + genre }
                    Text("Artis favorit", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                    ArtistSearchPicker(
                        selected = selectedArtists,
                        selectedProfiles = resolvedArtists,
                        musicRepository = musicRepository,
                        onToggle = { artist -> selectedArtists = if (artist in selectedArtists) selectedArtists - artist else if (selectedArtists.size < 10) selectedArtists + artist else selectedArtists }
                    )
                    Text("Pilih 3–10 artis · ${selectedArtists.size}/10", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
                    Button(
                        onClick = {
                            onSaveMusicTaste(displayName.trim(), selectedGenres.toList(), selectedArtists.toList())
                            editingTaste = false
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        enabled = selectedArtists.size in 3..10,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary, contentColor = NexaColors.OnPrimary)
                    ) { Text("Simpan perubahan") }
                } else {
                    Text("Genre", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                    if (preferredGenres.isEmpty()) Text("Belum ada pilihan genre.", color = NexaColors.TextSecondary)
                    else GenreSummary(preferredGenres)
                    Text("Artis favorit", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                    ArtistPortraits(artistProfiles)
                }
            }
        }
    }
}

@Composable
private fun StatValue(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = NexaColors.TextPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary, maxLines = 2)
    }
}

@Composable
private fun GenreChoices(selected: Set<String>, onToggle: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tasteGenres.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                row.forEach { genre ->
                    FilterChip(selected = genre in selected, onClick = { onToggle(genre) }, label = { Text(genre) }, shape = RoundedCornerShape(12.dp))
                }
            }
        }
    }
}

@Composable
private fun GenreSummary(genres: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        genres.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                row.forEach { genre ->
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(NexaColors.Primary.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(genre, style = MaterialTheme.typography.labelMedium, color = NexaColors.Primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistSearchPicker(
    selected: Set<String>,
    selectedProfiles: List<Artist>,
    musicRepository: MusicRepository,
    onToggle: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val term = query.trim()
        if (term.length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        results = musicRepository.search(term, SearchFilter.ARTISTS).getOrNull()?.artists.orEmpty()
            .distinctBy { it.browseId }.take(12)
        searching = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(15.dp),
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = NexaColors.TextSecondary) },
            placeholder = { Text("Cari nama artis...") },
            supportingText = { Text("Cari artis lalu pilih dari hasil pencarian") }
        )
        if (selected.isNotEmpty()) {
            Text("Pilihanmu", style = MaterialTheme.typography.labelLarge, color = NexaColors.TextPrimary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                selected.take(5).forEach { name ->
                    val profile = selectedProfiles.firstOrNull { it.name.equals(name, true) }
                    Column(modifier = Modifier.weight(1f).clickable { onToggle(name) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box {
                            if (!profile?.thumbnailUrl.isNullOrBlank()) {
                                NexaArtwork(profile!!.thumbnailUrl, name, Modifier.size(52.dp).clip(CircleShape), CircleShape)
                            } else {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(NexaColors.Surface), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = NexaColors.TextSecondary)
                                }
                            }
                            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(NexaColors.Primary), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus $name", tint = NexaColors.OnPrimary, modifier = Modifier.size(12.dp))
                            }
                        }
                        Text(name, style = MaterialTheme.typography.labelSmall, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        when {
            searching -> Text("Mencari artis...", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            query.trim().length >= 2 && results.isEmpty() -> Text("Artis tidak ditemukan. Coba kata kunci lain.", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            results.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                results.forEach { artist ->
                    val chosen = artist.name in selected
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (chosen) NexaColors.Primary.copy(alpha = 0.10f) else NexaColors.Surface)
                            .clickable(enabled = chosen || selected.size < 10) { onToggle(artist.name) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NexaArtwork(artist.thumbnailUrl, artist.name, Modifier.size(48.dp).clip(CircleShape), CircleShape)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(artist.name, style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary, maxLines = 1)
                            Text("Artis", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
                        }
                        Text(if (chosen) "Dipilih" else if (selected.size >= 10) "Maksimum" else "Tambah", style = MaterialTheme.typography.labelSmall, color = if (chosen) NexaColors.Primary else NexaColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistChoices(selected: Set<String>, profiles: List<Artist>, onToggle: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        artistSuggestions.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { artistName ->
                    val artist = profiles.firstOrNull { it.name.equals(artistName, ignoreCase = true) }
                    val isSelected = artistName in selected
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) NexaColors.Primary.copy(alpha = 0.12f) else NexaColors.Surface)
                            .border(1.dp, if (isSelected) NexaColors.Primary else NexaColors.GlassBorderSubtle, RoundedCornerShape(16.dp))
                            .clickable { onToggle(artistName) }.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (artist?.thumbnailUrl?.isNotBlank() == true) {
                            NexaArtwork(artist.thumbnailUrl, artist.name, Modifier.size(76.dp).clip(CircleShape), CircleShape)
                        } else {
                            Box(Modifier.size(76.dp).clip(CircleShape).background(NexaColors.Background), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = NexaColors.TextSecondary, modifier = Modifier.size(30.dp))
                            }
                        }
                        Text(artistName, style = MaterialTheme.typography.labelLarge, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (isSelected) "Dipilih" else "Pilih artis", style = MaterialTheme.typography.labelSmall, color = if (isSelected) NexaColors.Primary else NexaColors.TextSecondary)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ArtistPortraits(artists: List<Artist>) {
    if (artists.isEmpty()) {
        Text("Pilih artis favorit untuk menampilkan koleksinya.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            artists.take(5).forEach { artist ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexaArtwork(artist.thumbnailUrl, artist.name, Modifier.size(54.dp).clip(CircleShape), CircleShape)
                    Text(artist.name, style = MaterialTheme.typography.labelSmall, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
