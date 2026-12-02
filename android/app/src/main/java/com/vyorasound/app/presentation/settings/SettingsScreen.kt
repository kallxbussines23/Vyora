package com.vyorasound.app.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.MusicNote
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
import com.vyorasound.app.player.OfflineTrack
import com.vyorasound.app.presentation.theme.GlassCard
import com.vyorasound.app.presentation.theme.NexaColors

@Composable
fun SettingsScreen(
    downloadCount: Int,
    onOpenProfile: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAppearance: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp).clip(CircleShape).background(NexaColors.GlassStrong)
            ) {
                Icon(Icons.Rounded.ArrowBack, "Kembali", tint = NexaColors.TextPrimary)
            }
            Spacer(Modifier.size(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Pengaturan", style = MaterialTheme.typography.headlineMedium, color = NexaColors.TextPrimary)
                Text("Atur pengalaman Vyora", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionLabel("AKUN")
            SettingsRow(
                icon = { Icon(Icons.Rounded.Person, null, tint = NexaColors.TextPrimary) },
                title = "Profil",
                subtitle = "Nama dan preferensi musik",
                onClick = onOpenProfile
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsSectionLabel("PENYIMPANAN")
            SettingsRow(
                icon = { Icon(Icons.Rounded.Download, null, tint = NexaColors.TextPrimary) },
                title = "Info unduhan",
                subtitle = if (downloadCount == 0) "Kelola unduhan dan riwayat musik offline" else "$downloadCount aktivitas sedang diproses",
                onClick = onOpenDownloads
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsSectionLabel("TAMPILAN")
            SettingsRow(
                icon = { Icon(Icons.Rounded.Palette, null, tint = NexaColors.TextPrimary) },
                title = "Tema & tampilan",
                subtitle = "Personalisasi tampilan Vyora",
                onClick = onOpenAppearance
            )
        }
    }
}

@Composable
fun DownloadInfoScreen(
    downloadProgress: List<OfflineDownloadProgress>,
    offlineSongs: List<OfflineTrack>,
    onDeleteOfflineSong: (String) -> Unit,
    onDismissFailedDownload: (String) -> Unit,
    onBack: () -> Unit
) {
    var showHistory by remember { mutableStateOf(false) }
    val failedDownloads = downloadProgress.filter { it.totalBytes == -2L }
    val activeDownloads = downloadProgress.filter { it.totalBytes != -2L }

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
                Text("${offlineSongs.size} tersimpan • ${activeDownloads.size} aktif", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
            TextButton(onClick = { showHistory = true }) {
                Icon(Icons.Rounded.History, null, tint = NexaColors.Primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(5.dp))
                Text("Riwayat", color = NexaColors.Primary)
            }
        }

        Text("SEDANG DIUNDUH", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
        if (activeDownloads.isEmpty()) {
            EmptyDownloadCard(
                title = "Tidak ada unduhan aktif",
                subtitle = "Lagu yang sedang diunduh akan muncul di sini."
            )
        } else {
            activeDownloads.forEach { task ->
                GlassCard(shape = RoundedCornerShape(16.dp), backgroundAlpha = 0.4f) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(task.song.title, style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                task.totalBytes > 0L -> "${(task.progress * 100).toInt()}% • ${formatSize(task.downloadedBytes)} / ${formatSize(task.totalBytes)}"
                                task.downloadedBytes > 0L -> "${formatSize(task.downloadedBytes)} • Mengunduh"
                                else -> "Menyiapkan unduhan…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NexaColors.TextSecondary
                        )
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

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MUSIK OFFLINE", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary, modifier = Modifier.weight(1f))
            Text("${offlineSongs.size} lagu", style = MaterialTheme.typography.labelSmall, color = NexaColors.TextSecondary)
        }
        if (offlineSongs.isEmpty()) {
            EmptyDownloadCard(
                title = "Belum ada musik offline",
                subtitle = "Lagu yang berhasil diunduh akan tersimpan dan bisa dikelola di sini."
            )
        } else {
            offlineSongs.forEach { track ->
                GlassCard(shape = RoundedCornerShape(16.dp), backgroundAlpha = 0.4f) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(NexaColors.GlassStrong),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.MusicNote, null, tint = NexaColors.Primary) }
                        Spacer(Modifier.size(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.song.title, style = MaterialTheme.typography.titleSmall, color = NexaColors.TextPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.song.artist, style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onDeleteOfflineSong(track.song.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Hapus unduhan", tint = NexaColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Riwayat unduhan", color = NexaColors.TextPrimary)
                    Text("${offlineSongs.size + failedDownloads.size} aktivitas tercatat", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
                }
            },
            text = {
                if (offlineSongs.isEmpty() && failedDownloads.isEmpty()) {
                    Text("Belum ada riwayat unduhan.", color = NexaColors.TextSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(offlineSongs, key = { "saved_${it.song.id}" }) { track ->
                            HistoryRow(
                                title = track.song.title,
                                subtitle = "${track.song.artist} • Selesai",
                                onDelete = { onDeleteOfflineSong(track.song.id) }
                            )
                        }
                        items(failedDownloads, key = { "failed_${it.song.id}" }) { task ->
                            HistoryRow(
                                title = task.song.title,
                                subtitle = "Unduhan gagal",
                                onDelete = { onDismissFailedDownload(task.song.id) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) {
                    Text("Selesai", color = NexaColors.Primary)
                }
            },
            containerColor = NexaColors.SurfaceHigh,
            titleContentColor = NexaColors.TextPrimary,
            textContentColor = NexaColors.TextSecondary
        )
    }
}

@Composable
private fun HistoryRow(title: String, subtitle: String, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(NexaColors.GlassStrong).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = NexaColors.TextPrimary, style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.DeleteOutline, "Hapus dari riwayat", tint = NexaColors.TextSecondary)
        }
    }
}

@Composable
private fun EmptyDownloadCard(title: String, subtitle: String) {
    GlassCard(shape = RoundedCornerShape(18.dp), backgroundAlpha = 0.4f) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(Icons.Rounded.Download, null, tint = NexaColors.TextSecondary, modifier = Modifier.size(28.dp))
            Text(title, color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SettingsSectionLabel(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = NexaColors.TextSecondary
    )
}

@Composable
private fun SettingsRow(icon: @Composable () -> Unit, title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        backgroundAlpha = 0.42f,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                    .background(NexaColors.Glass.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) { icon() }
            Spacer(Modifier.size(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = NexaColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    color = NexaColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = NexaColors.TextSecondary)
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024L) return "${bytes} B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${"%.1f".format(kb)} KB"
    return "${"%.1f".format(kb / 1024.0)} MB"
}
