package com.vyorasound.app.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.vyorasound.app.player.OfflineDownloadProgress
import com.vyorasound.app.presentation.theme.GlassCard
import com.vyorasound.app.presentation.theme.NexaColors
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@Composable
fun SettingsScreen(
    downloadProgress: List<OfflineDownloadProgress>,
    onOpenProfile: () -> Unit,
    onDismissFailedDownload: (String) -> Unit,
    onClearFailedDownloadHistory: () -> Unit,
    onBack: () -> Unit
) {
    var showDownloads by remember { mutableStateOf(false) }

    if (showDownloads) {
        AlertDialog(
            onDismissRequest = { showDownloads = false },
            containerColor = NexaColors.SurfaceHigh,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Download, null, tint = NexaColors.Primary)
                    Spacer(Modifier.size(10.dp))
                    Text("Info unduhan", color = NexaColors.TextPrimary)
                    Spacer(Modifier.weight(1f))
                    if (downloadProgress.any { it.totalBytes == -2L }) {
                        TextButton(onClick = onClearFailedDownloadHistory) {
                            Text("Bersihkan", color = NexaColors.Primary)
                        }
                    }
                }
            },
            text = {
                if (downloadProgress.isEmpty()) {
                    Text("Belum ada aktivitas unduhan.", color = NexaColors.TextSecondary)
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        downloadProgress.forEach { task ->
                            GlassCard(shape = RoundedCornerShape(14.dp), backgroundAlpha = 0.4f) {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(task.song.title, style = MaterialTheme.typography.titleSmall,
                                                color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                when {
                                                    task.totalBytes == -2L -> "Unduhan gagal"
                                                    task.totalBytes > 0L -> "${(task.progress * 100).toInt()}% • ${formatSize(task.downloadedBytes)} / ${formatSize(task.totalBytes)}"
                                                    task.downloadedBytes > 0L -> "${formatSize(task.downloadedBytes)} • Mengunduh"
                                                    else -> "Menyiapkan unduhan…"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = NexaColors.TextSecondary
                                            )
                                        }
                                        if (task.totalBytes == -2L) {
                                            IconButton(onClick = { onDismissFailedDownload(task.song.id) }, modifier = Modifier.size(36.dp)) {
                                                Text("×", color = NexaColors.TextSecondary)
                                            }
                                        }
                                    }
                                    if (task.totalBytes != -2L) {
                                        LinearProgressIndicator(
                                            progress = { task.progress },
                                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(5.dp),
                                            color = NexaColors.Primary,
                                            trackColor = NexaColors.GlassBorder
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDownloads = false }) { Text("Tutup", color = NexaColors.Primary) } }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp).clip(CircleShape).background(NexaColors.GlassStrong)) {
                Icon(Icons.Rounded.ArrowBack, "Kembali", tint = NexaColors.TextPrimary)
            }
            Spacer(Modifier.size(12.dp))
            Text("Pengaturan", style = MaterialTheme.typography.headlineMedium, color = NexaColors.TextPrimary)
        }
        Text("AKUN", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
        SettingsRow(
            icon = { Icon(Icons.Rounded.Person, null, tint = NexaColors.Primary) },
            title = "Profil & preferensi musik",
            subtitle = "Ubah nama, genre, dan artis favorit",
            onClick = onOpenProfile
        )
        Text("AKTIVITAS", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
        SettingsRow(
            icon = { Icon(Icons.Rounded.Download, null, tint = NexaColors.Primary) },
            title = "Info unduhan",
            subtitle = if (downloadProgress.isEmpty()) "Riwayat dan status unduhan" else "${downloadProgress.size} aktivitas unduhan",
            onClick = { showDownloads = true }
        )
    }
}

@Composable
private fun SettingsRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .background(NexaColors.SurfaceHigh).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(NexaColors.GlassStrong),
            contentAlignment = Alignment.Center
        ) { icon() }
        Spacer(Modifier.size(13.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = NexaColors.TextSecondary)
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024L) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${"%.1f".format(kb)} KB"
    return "${"%.1f".format(kb / 1024.0)} MB"
}
