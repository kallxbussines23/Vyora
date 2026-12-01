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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vyorasound.app.player.OfflineDownloadProgress
import com.vyorasound.app.presentation.theme.GlassCard
import com.vyorasound.app.presentation.theme.NexaColors

@Composable
fun SettingsScreen(
    downloadCount: Int,
    onOpenProfile: () -> Unit,
    onOpenDownloads: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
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
            title = "Profil",
            subtitle = "Nama dan preferensi musik",
            onClick = onOpenProfile
        )
        Text("UNDUHAN", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
        SettingsRow(
            icon = { Icon(Icons.Rounded.Download, null, tint = NexaColors.Primary) },
            title = "Info unduhan",
            subtitle = if (downloadCount == 0) "Lihat status dan riwayat unduhan" else "$downloadCount aktivitas unduhan",
            onClick = onOpenDownloads
        )
    }
}

@Composable
fun DownloadInfoScreen(
    downloadProgress: List<OfflineDownloadProgress>,
    onDismissFailedDownload: (String) -> Unit,
    onClearFailedDownloadHistory: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp).clip(CircleShape).background(NexaColors.GlassStrong)) {
                Icon(Icons.Rounded.ArrowBack, "Kembali", tint = NexaColors.TextPrimary)
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Info unduhan", style = MaterialTheme.typography.headlineMedium, color = NexaColors.TextPrimary)
                Text("${downloadProgress.size} aktivitas", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
            if (downloadProgress.any { it.totalBytes == -2L }) {
                TextButton(onClick = onClearFailedDownloadHistory) {
                    Text("Bersihkan", color = NexaColors.Primary)
                }
            }
        }

        if (downloadProgress.isEmpty()) {
            GlassCard(shape = RoundedCornerShape(18.dp), backgroundAlpha = 0.4f) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Download, null, tint = NexaColors.TextSecondary, modifier = Modifier.size(30.dp))
                    Text("Belum ada aktivitas unduhan", color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text("Status unduhan akan muncul di sini.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            downloadProgress.forEach { task ->
                GlassCard(shape = RoundedCornerShape(16.dp), backgroundAlpha = 0.4f) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                TextButton(onClick = { onDismissFailedDownload(task.song.id) }) {
                                    Text("Hapus", color = NexaColors.TextSecondary)
                                }
                            }
                        }
                        if (task.totalBytes != -2L) {
                            LinearProgressIndicator(
                                progress = { task.progress },
                                modifier = Modifier.fillMaxWidth().height(5.dp),
                                color = NexaColors.Primary,
                                trackColor = NexaColors.GlassBorder
                            )
                        }
                    }
                }
            }
        }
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
