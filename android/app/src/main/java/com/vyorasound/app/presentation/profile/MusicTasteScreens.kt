package com.vyorasound.app.presentation.profile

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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.presentation.components.NexaArtwork
import com.vyorasound.app.presentation.theme.NexaColors

/*
 * Design Read: Android music profile and first-run preference setup for everyday listeners,
 * in Vyora's quiet listening-room language. ENERGY 2 / RHYTHM 3 / MOTION 2.
 * Artwork and one listening-time figure carry the focus; graphite surfaces group related
 * information, while lavender is reserved for selections and the primary action.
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
    initialGenres: List<String>,
    initialArtists: List<String>,
    modifier: Modifier = Modifier,
    onSave: (List<String>, List<String>) -> Unit
) {
    var selectedGenres by remember(initialGenres) { mutableStateOf(initialGenres.toSet()) }
    var artistText by remember(initialArtists) { mutableStateOf(initialArtists.joinToString(", ")) }

    Column(
        modifier = modifier.fillMaxSize().background(NexaColors.Background)
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Vyora", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onSave(emptyList(), emptyList()) }) {
                Text("Lewati", color = NexaColors.TextSecondary)
            }
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mulai dari musik yang kamu suka.", style = MaterialTheme.typography.displaySmall, color = NexaColors.TextPrimary)
                Text(
                    "Pilih beberapa genre dan artis favorit. Beranda dan Jelajahi akan menyesuaikan pilihanmu, kamu tetap menentukan lagu yang diputar.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = NexaColors.TextSecondary
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Genre favorit", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                Text("Pilih semua yang cocok.", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                GenreChoices(selectedGenres) { genre ->
                    selectedGenres = if (genre in selectedGenres) selectedGenres - genre else selectedGenres + genre
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Artis favorit", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                Text("Pilih saran atau tulis nama artis sendiri.", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                ArtistChoices(artistText) { artistText = it }
                OutlinedTextField(
                    value = artistText,
                    onValueChange = { artistText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nama artis") },
                    placeholder = { Text("Contoh: Hindia, NIKI, Tulus") },
                    supportingText = { Text("Pisahkan beberapa nama dengan koma") },
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().background(NexaColors.Background)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Button(
                onClick = {
                    onSave(selectedGenres.toList(), artistText.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct())
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary, contentColor = NexaColors.OnPrimary),
                contentPadding = PaddingValues(horizontal = 20.dp)
            ) {
                Text("Simpan selera musik", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun ProfileScreen(
    totalListeningMs: Long,
    totalPlays: Int,
    preferredGenres: List<String>,
    preferredArtists: List<String>,
    recentlyPlayed: List<Song>,
    onBack: () -> Unit,
    onSaveMusicTaste: (List<String>, List<String>) -> Unit,
    onPlaySong: (Song, List<Song>?) -> Unit
) {
    var editingTaste by remember { mutableStateOf(false) }
    var selectedGenres by remember(preferredGenres) { mutableStateOf(preferredGenres.toSet()) }
    var artistText by remember(preferredArtists) { mutableStateOf(preferredArtists.joinToString(", ")) }

    val safeTime = totalListeningMs.coerceAtLeast(0L)
    val hours = safeTime / 3_600_000L
    val minutes = (safeTime % 3_600_000L) / 60_000L
    val listeningLabel = when {
        hours > 0L -> "${hours}j ${minutes}m"
        minutes > 0L -> "${minutes} menit"
        else -> "0 menit"
    }
    val mostCommonArtist = recentlyPlayed.map { it.artist.trim() }.filter { it.isNotBlank() }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    Column(
        modifier = Modifier.fillMaxSize().background(NexaColors.Background).statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = NexaColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Profil musik", style = MaterialTheme.typography.headlineSmall, color = NexaColors.TextPrimary)
                Text("Selera dan aktivitas mendengarkan", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
            Icon(Icons.Rounded.Person, contentDescription = null, tint = NexaColors.Primary, modifier = Modifier.size(25.dp))
            Spacer(Modifier.size(8.dp))
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ruang dengarmu.", style = MaterialTheme.typography.displaySmall, color = NexaColors.TextPrimary)
                Text("Statistik dan pilihan musik yang tersimpan di perangkat ini.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
            }

            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(NexaColors.Surface).border(1.dp, NexaColors.GlassBorderSubtle, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Total waktu mendengarkan", style = MaterialTheme.typography.titleSmall, color = NexaColors.TextSecondary)
                Text(listeningLabel, style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp, lineHeight = 44.sp), color = NexaColors.Primary)
                Text("Dihitung saat musik benar-benar sedang diputar.", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                Box(Modifier.fillMaxWidth().height(1.dp).background(NexaColors.GlassBorderSubtle))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(totalPlays.toString(), style = MaterialTheme.typography.headlineSmall, color = NexaColors.TextPrimary)
                        Text("Lagu diputar", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(recentlyPlayed.size.toString(), style = MaterialTheme.typography.headlineSmall, color = NexaColors.TextPrimary)
                        Text("Di riwayat terakhir", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Riwayat terakhir", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                if (recentlyPlayed.isEmpty()) {
                    Text("Belum ada lagu di riwayat. Putar musik untuk mulai mengisi profilmu.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
                } else {
                    if (mostCommonArtist != null) {
                        Text("Artis yang paling sering muncul: $mostCommonArtist", style = MaterialTheme.typography.bodySmall, color = NexaColors.Primary)
                    }
                    recentlyPlayed.take(5).forEach { song ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .clickable { onPlaySong(song, recentlyPlayed) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NexaArtwork(url = song.thumbnailUrl, contentDescription = song.title, modifier = Modifier.size(48.dp), shape = RoundedCornerShape(10.dp))
                            Spacer(Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(song.artist, style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Selera musik", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { editingTaste = !editingTaste }) {
                        Text(if (editingTaste) "Tutup edit" else "Ubah", color = NexaColors.Primary)
                    }
                }

                if (editingTaste) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(NexaColors.Surface).border(1.dp, NexaColors.GlassBorderSubtle, RoundedCornerShape(18.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Genre favorit", style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary)
                        GenreChoices(selectedGenres) { genre ->
                            selectedGenres = if (genre in selectedGenres) selectedGenres - genre else selectedGenres + genre
                        }
                        Text("Artis favorit", style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary)
                        ArtistChoices(artistText) { artistText = it }
                        OutlinedTextField(
                            value = artistText,
                            onValueChange = { artistText = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Nama artis") },
                            placeholder = { Text("Hindia, NIKI, Tulus") },
                            supportingText = { Text("Pisahkan nama dengan koma") },
                            minLines = 2,
                            shape = RoundedCornerShape(14.dp)
                        )
                        Button(
                            onClick = {
                                onSaveMusicTaste(selectedGenres.toList(), artistText.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct())
                                editingTaste = false
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary, contentColor = NexaColors.OnPrimary)
                        ) { Text("Simpan perubahan") }
                    }
                } else {
                    Text("Genre", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                    if (preferredGenres.isEmpty()) {
                        Text("Belum ada genre pilihan.", style = MaterialTheme.typography.bodyMedium, color = NexaColors.TextSecondary)
                    } else {
                        GenreSummary(preferredGenres)
                    }
                    Text("Artis", style = MaterialTheme.typography.labelMedium, color = NexaColors.TextSecondary)
                    Text(
                        preferredArtists.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Belum ada artis pilihan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (preferredArtists.isEmpty()) NexaColors.TextSecondary else NexaColors.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun GenreChoices(selected: Set<String>, onToggle: (String) -> Unit) {
    tasteGenres.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { genre ->
                FilterChip(selected = genre in selected, onClick = { onToggle(genre) }, label = { Text(genre) }, shape = RoundedCornerShape(12.dp))
            }
        }
    }
}

@Composable
private fun GenreSummary(genres: List<String>) {
    genres.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { genre ->
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(NexaColors.Primary.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(genre, style = MaterialTheme.typography.labelMedium, color = NexaColors.Primary)
                }
            }
        }
    }
}

@Composable
private fun ArtistChoices(artistText: String, onArtistTextChange: (String) -> Unit) {
    val selected = artistText.split(",").map { it.trim() }.filter { it.isNotBlank() }
    artistSuggestions.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { artist ->
                val isSelected = selected.any { it.equals(artist, ignoreCase = true) }
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val next = if (isSelected) selected.filterNot { it.equals(artist, ignoreCase = true) } else selected + artist
                        onArtistTextChange(next.distinct().joinToString(", "))
                    },
                    label = { Text(artist, maxLines = 1) },
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}
