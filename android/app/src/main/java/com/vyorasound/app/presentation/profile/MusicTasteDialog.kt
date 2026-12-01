package com.vyorasound.app.presentation.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.presentation.theme.NexaColors

private val tasteGenres = listOf(
    "Pop", "Indie", "R&B", "Hip-hop", "Rock", "Jazz",
    "Electronic", "Dangdut", "K-pop", " akustik", "Klasik", "Alternative"
)

@Composable
fun MusicTasteDialog(
    isOnboarding: Boolean,
    initialGenres: List<String>,
    initialArtists: List<String>,
    totalListeningMs: Long,
    totalPlays: Int,
    recentlyPlayed: List<Song>,
    onSave: (List<String>, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGenres by remember(initialGenres) { mutableStateOf(initialGenres.toSet()) }
    var artistText by remember(initialArtists) { mutableStateOf(initialArtists.joinToString(", ")) }
    val hours = totalListeningMs / 3_600_000L
    val minutes = (totalListeningMs % 3_600_000L) / 60_000L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexaColors.SurfaceHigh,
        title = {
            Text(
                if (isOnboarding) "Kenali selera musikmu" else "Profil musik",
                color = NexaColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isOnboarding) {
                    Text("Pilih genre dan artis favorit. Vyora akan menyesuaikan rekomendasi Beranda dan Jelajahi, tanpa memutar lagu secara otomatis.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Aktivitas mendengarkan", color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatValue("$hours jam $minutes mnt", "Total waktu")
                        StatValue(totalPlays.toString(), "Lagu diputar")
                    }
                    val topArtist = recentlyPlayed.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key
                    Text("Terakhir diputar", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Text(recentlyPlayed.firstOrNull()?.title ?: "Belum ada lagu", color = NexaColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Text("Artis yang sering muncul", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Text(topArtist ?: "Belum ada data", color = NexaColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Atur selera musik", color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                }
                Text("Genre favorit", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                tasteGenres.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.forEach { genre ->
                            val normalized = genre.trim()
                            FilterChip(
                                selected = normalized in selectedGenres,
                                onClick = {
                                    selectedGenres = if (normalized in selectedGenres) selectedGenres - normalized else selectedGenres + normalized
                                },
                                label = { Text(normalized) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = artistText,
                    onValueChange = { artistText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Artis favorit") },
                    placeholder = { Text("Contoh: Hindia, NIKI, Tulus") },
                    supportingText = { Text("Pisahkan nama artis dengan koma") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(selectedGenres.toList(), artistText.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct())
            }) {
                Text("Simpan", color = NexaColors.Primary)
            }
        },
        dismissButton = {
            if (!isOnboarding) TextButton(onClick = onDismiss) { Text("Tutup", color = NexaColors.TextSecondary) }
        }
    )
}

@Composable
private fun StatValue(value: String, label: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(value, color = NexaColors.Primary, style = MaterialTheme.typography.titleMedium)
        Text(label, color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
    }
}
