package com.vyorasound.app.presentation.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vyorasound.app.domain.model.Playlist
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.presentation.components.NexaArtwork
import com.vyorasound.app.presentation.theme.NexaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private fun decodePosterPhoto(context: android.content.Context, uri: Uri): Bitmap? {
    return try {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
            android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val maxDimension = 2048
                val ratio = minOf(1f, maxDimension.toFloat() / maxOf(width, height))
                decoder.setTargetSize(
                    (width * ratio).toInt().coerceAtLeast(1),
                    (height * ratio).toInt().coerceAtLeast(1)
                )
                decoder.isMutableRequired = true
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            } ?: return null
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > 2048 || bounds.outHeight / sampleSize > 2048) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
        }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }
}

@Composable
fun PosterMakerScreen(
    playlists: List<Playlist>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var foreground by remember { mutableStateOf<Bitmap?>(null) }
    var isSegmenting by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    val selectedSongs = remember { mutableStateListOf<Song>() }
    val frontSongIds = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var coverScale by remember { mutableFloatStateOf(1f) }
    var posterRatio by remember { mutableFloatStateOf(9f / 14f) }
    var fitPhoto by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Bitmap?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var isLoadingPhoto by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            isLoadingPhoto = true
            photoError = null
            val decoded = withContext(Dispatchers.IO) {
                decodePosterPhoto(context, uri)
            }
            photo = decoded
            foreground = null
            photoError = if (decoded == null) "Foto tidak bisa dibaca. Coba pilih JPG atau PNG lain." else null
            isLoadingPhoto = false
            if (decoded != null) {
                isSegmenting = true
                foreground = withContext(Dispatchers.Default) { extractPersonForeground(context, decoded) }
                isSegmenting = false
            }
            panX = 0f
            panY = 0f
        }
    }
    val savePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri: Uri? ->
        val bitmap = pendingExport
        if (uri != null && bitmap != null) scope.launch {
            isSaving = true
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
            }
            isSaving = false
            pendingExport = null
        } else {
            pendingExport = null
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF08090D))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = NexaColors.TextPrimary)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Buat Poster", style = MaterialTheme.typography.titleLarge, color = NexaColors.TextPrimary)
                Text("Foto + lagu dari playlist", style = MaterialTheme.typography.bodySmall, color = NexaColors.TextSecondary)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, top = 8.dp, end = 18.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("1. Foto utama", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(NexaColors.SurfaceHigh)
                        .padding(14.dp)
                ) {
                    if (isLoadingPhoto) {
                        Column(
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = NexaColors.Primary)
                            Text("Memuat foto…", color = NexaColors.TextSecondary)
                        }
                    } else if (photo == null) {
                        Column(
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Image, null, tint = NexaColors.Primary, modifier = Modifier.size(30.dp))
                            Text("Pilih foto dari galeri", color = NexaColors.TextSecondary)
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().aspectRatio(posterRatio)
                                .clip(RoundedCornerShape(12.dp))
                                .pointerInput(photo) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        panX = (panX + drag.x / size.width * 2f).coerceIn(-1f, 1f)
                                        panY = (panY + drag.y / size.height * 2f).coerceIn(-1f, 1f)
                                    }
                                }
                        ) {
                            Image(
                                bitmap = photo!!.asImageBitmap(),
                                contentDescription = "Pratinjau foto poster",
                                contentScale = if (fitPhoto) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    translationX = panX * size.width * 0.18f
                                    translationY = panY * size.height * 0.18f
                                }
                            )
                            PosterPreviewOverlay(selectedSongs.toList(), coverScale, frontSongIds.toSet(), drawFront = false)
                            foreground?.let { cutout ->
                                Image(
                                    bitmap = cutout.asImageBitmap(),
                                    contentDescription = "Objek utama di lapisan depan",
                                    contentScale = if (fitPhoto) ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().graphicsLayer {
                                        translationX = panX * size.width * 0.18f
                                        translationY = panY * size.height * 0.18f
                                    }
                                )
                            }
                            PosterPreviewOverlay(selectedSongs.toList(), coverScale, frontSongIds.toSet(), drawFront = true, drawBrand = false)
                            Text(
                                if (isSegmenting) "Memisahkan objek dari background…" else if (foreground != null) "Layer kartu bisa diatur per lagu" else "Objek belum terdeteksi — semua kartu di atas foto",
                                color = androidx.compose.ui.graphics.Color.White,
                                fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Button(
                        onClick = { photoPicker.launch("image/*") },
                        modifier = Modifier.align(Alignment.BottomEnd),
                        colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary)
                    ) {
                        Icon(Icons.Rounded.Image, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (photo == null) "Pilih foto" else "Ganti foto")
                    }
                }
                if (photoError != null) {
                    Text(photoError!!, color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp))
                }
            }

            item {
                Text("2. Pilih playlist", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (playlists.isEmpty()) {
                    Text("Belum ada playlist di Archive.", color = NexaColors.TextSecondary)
                }
            }
            items(playlists, key = { "poster_playlist_${it.id}" }) { playlist ->
                val active = selectedPlaylist?.id == playlist.id
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (active) NexaColors.Primary.copy(alpha = 0.16f) else NexaColors.SurfaceHigh)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NexaArtwork(
                        url = playlist.thumbnailUrl.ifBlank { playlist.songs.firstOrNull()?.thumbnailUrl.orEmpty() },
                        contentDescription = playlist.title,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(46.dp)
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(playlist.title, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${playlist.songs.size} lagu tersedia", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = {
                        selectedPlaylist = playlist
                        selectedSongs.clear()
                    }) {
                        Icon(
                            if (active) Icons.Rounded.Check else Icons.Rounded.MusicNote,
                            contentDescription = "Pilih playlist",
                            tint = if (active) NexaColors.Primary else NexaColors.TextSecondary
                        )
                    }
                }
            }

            if (selectedPlaylist != null) {
                item {
                    Text("3. Pilih lagu · ${selectedSongs.size}/4", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Pilih hingga 4 lagu untuk kartu musik mengambang.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    if (selectedPlaylist!!.songs.isEmpty()) {
                        Text(
                            "Playlist ini belum menyediakan daftar lagu di Archive. Pilih playlist yang memiliki lagu tersimpan.",
                            color = NexaColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                items(selectedPlaylist!!.songs, key = { "poster_song_${it.id}" }) { song ->
                    val active = selectedSongs.any { it.id == song.id }
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (active) NexaColors.Primary.copy(alpha = 0.16f) else NexaColors.SurfaceHigh)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NexaArtwork(url = song.thumbnailUrl, contentDescription = song.title, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(44.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(song.title, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        IconButton(onClick = {
                            if (active) { selectedSongs.removeAll { it.id == song.id }; frontSongIds.remove(song.id) }
                            else if (selectedSongs.size < 4) selectedSongs.add(song)
                        }) {
                            Icon(
                                if (active) Icons.Rounded.Check else Icons.Rounded.MusicNote,
                                contentDescription = "Pilih lagu",
                                tint = if (active) NexaColors.Primary else NexaColors.TextSecondary
                            )
                        }
                    }
                }
            }

            item {
                if (selectedSongs.isNotEmpty()) {
                    Text("Urutan layer kartu", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Atur tiap kartu tampil di belakang atau di depan objek utama.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    selectedSongs.forEach { song ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(NexaColors.SurfaceHigh).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(song.title, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (song.id in frontSongIds) "Di depan objek" else "Di belakang objek", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { if (song.id in frontSongIds) frontSongIds.remove(song.id) else frontSongIds.add(song.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = if (song.id in frontSongIds) NexaColors.Primary else NexaColors.SurfaceHigh)
                            ) { Text(if (song.id in frontSongIds) "Depan" else "Belakang") }
                        }
                    }
                }
            }
            item {
                if (photo != null) {
                    Text("Ukuran cover", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Atur besar atau kecil semua kartu musik.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Slider(value = coverScale, onValueChange = { coverScale = it }, valueRange = 0.72f..1.08f)
                    Text("${(coverScale * 100).toInt()}%", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }
            item {
                if (photo != null) {
                    Text("Rasio poster", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("9:16" to (9f / 16f), "4:5" to (4f / 5f), "1:1" to 1f).forEach { (label, ratio) ->
                            Button(
                                onClick = { posterRatio = ratio },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (kotlin.math.abs(posterRatio - ratio) < 0.01f) NexaColors.Primary else NexaColors.SurfaceHigh
                                ),
                                modifier = Modifier.weight(1f)
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                val source = photo
                                posterRatio = if (source != null) {
                                    (source.width.toFloat() / source.height.coerceAtLeast(1)).coerceIn(0.5625f, 1f)
                                } else 9f / 14f
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NexaColors.SurfaceHigh),
                            modifier = Modifier.weight(1f)
                        ) { Text("Auto") }
                        Text(String.format(java.util.Locale.US, "%.2f", posterRatio), color = NexaColors.TextSecondary)
                    }
                    Text("Custom", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                    Slider(value = posterRatio, onValueChange = { posterRatio = it }, valueRange = 0.5625f..1f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { fitPhoto = false },
                            colors = ButtonDefaults.buttonColors(containerColor = if (!fitPhoto) NexaColors.Primary else NexaColors.SurfaceHigh),
                            modifier = Modifier.weight(1f)
                        ) { Text("Crop") }
                        Button(
                            onClick = { fitPhoto = true },
                            colors = ButtonDefaults.buttonColors(containerColor = if (fitPhoto) NexaColors.Primary else NexaColors.SurfaceHigh),
                            modifier = Modifier.weight(1f)
                        ) { Text("Fit") }
                    }
                }
            }
            item {
                if (photo != null) {
                    Text("Posisi foto", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Atur titik fokus horizontal dan vertikal.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Text("Horizontal", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                    Slider(value = panX, onValueChange = { panX = it }, valueRange = -1f..1f)
                    Text("Vertikal", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                    Slider(value = panY, onValueChange = { panY = it }, valueRange = -1f..1f)
                }
            }
            item {
                Button(
                    onClick = {
                        val source = photo
                        val songs = selectedSongs.toList()
                        if (source != null && songs.isNotEmpty()) {
                            scope.launch {
                                isSaving = true
                                val covers = withContext(Dispatchers.IO) { songs.associate { it.id to downloadPosterCover(it.thumbnailUrl) } }
                                val poster = withContext(Dispatchers.Default) { renderVyoraPoster(source, songs, panX, panY, covers, foreground, posterRatio, fitPhoto, coverScale, frontSongIds.toSet()) }
                                pendingExport = poster
                                isSaving = false
                                savePicker.launch("Vyora-Music-Poster.png")
                            }
                        }
                    },
                    enabled = photo != null && selectedSongs.isNotEmpty() && !isSaving,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary)
                ) {
                    if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), color = NexaColors.OnPrimary, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.SaveAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSaving) "Menyimpan…" else "Ekspor poster")
                }
            }
        }
    }
}

@Composable
private fun PosterPreviewOverlay(songs: List<Song>, coverScale: Float, frontSongIds: Set<String>, drawFront: Boolean, drawBrand: Boolean = true) {
    Box(
        Modifier.fillMaxSize().then(
            if (drawBrand) Modifier.background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(
                        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.03f),
                        androidx.compose.ui.graphics.Color.Transparent,
                        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.70f)
                    )
                )
            ) else Modifier
        )
    ) {
        // Four independent slots: two above and two below.
        val placements = listOf(
            Modifier.align(Alignment.TopStart).padding(start = 7.dp, top = 42.dp),
            Modifier.align(Alignment.TopEnd).padding(end = 7.dp, top = 42.dp),
            Modifier.align(Alignment.BottomStart).padding(start = 7.dp, bottom = 12.dp),
            Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 12.dp)
        )
        songs.take(4).forEachIndexed { index, song ->
            if ((song.id in frontSongIds) != drawFront) return@forEachIndexed
            Column(
                modifier = placements[index].fillMaxWidth(0.455f)
                    .graphicsLayer {
                        scaleX = coverScale
                        scaleY = coverScale
                        rotationX = when (index) { 0 -> 7f; 1 -> -6f; 2 -> -5f; else -> 6f }
                        rotationY = when (index) { 0 -> -9f; 1 -> 8f; 2 -> 7f; else -> -8f }
                        cameraDistance = 18f * density
                        rotationZ = when (index) { 0 -> -5f; 1 -> 4f; 2 -> 3f; else -> -4f }
                        shadowElevation = 22f
                    }
                    .clip(RoundedCornerShape(17.dp))
                    .background(androidx.compose.ui.graphics.Color(0xD9141720))
                    .padding(7.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().height(82.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(androidx.compose.ui.graphics.Color(0xFF303440))
                ) {
                    NexaArtwork(
                        url = song.thumbnailUrl,
                        contentDescription = song.title,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        "VYORA",
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                        fontSize = 6.sp,
                        letterSpacing = 1.5.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("♪ Vyora", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.52f), fontSize = 6.sp)
                        Text(song.title, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 9.sp)
                        Text(song.artist, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 7.sp)
                    }
                    Text("♡", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.82f), fontSize = 16.sp)
                }
                Box(
                    Modifier.fillMaxWidth().padding(top = 7.dp).height(2.dp)
                        .clip(CircleShape).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.24f))
                ) {
                    Box(Modifier.fillMaxWidth(0.38f).height(2.dp).background(androidx.compose.ui.graphics.Color.White))
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 1.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("−:−", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.55f), fontSize = 6.sp)
                    Text("◀   Ⅱ   ▶", color = androidx.compose.ui.graphics.Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Text("−:−", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.55f), fontSize = 6.sp)
                }
            }
        }
        if (drawBrand) Text(
            "VYORA",
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp
        )
    }
}

private fun renderVyoraPoster(
    source: Bitmap,
    songs: List<Song>,
    panX: Float,
    panY: Float,
    covers: Map<String, Bitmap?>,
    foreground: Bitmap?,
    posterRatio: Float,
    fitPhoto: Boolean,
    coverScale: Float,
    frontSongIds: Set<String>
): Bitmap {
    val width = 1080
    val height = (width / posterRatio.coerceIn(0.5625f, 1f)).toInt().coerceIn(1080, 1920)
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(output)
    canvas.drawColor(AndroidColor.BLACK)

    val scale = if (fitPhoto) min(width.toFloat() / source.width, height.toFloat() / source.height)
        else max(width.toFloat() / source.width, height.toFloat() / source.height)
    val drawWidth = source.width * scale
    val drawHeight = source.height * scale
    val extraX = max(0f, drawWidth - width)
    val extraY = max(0f, drawHeight - height)
    val left = (width - drawWidth) / 2f - panX * extraX * 0.45f
    val top = (height - drawHeight) / 2f - panY * extraY * 0.45f
    canvas.drawBitmap(source, null, RectF(left, top, left + drawWidth, top + drawHeight), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

    val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(
            0f, height * 0.42f, 0f, height.toFloat(),
            intArrayOf(0x08000000, 0x55000000, 0xC9000000.toInt()),
            floatArrayOf(0f, 0.48f, 1f), android.graphics.Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shade)

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE; textSize = 34f
        typeface = Typeface.create("sans-serif", Typeface.BOLD); letterSpacing = 5f
        setShadowLayer(10f, 0f, 3f, 0x99000000.toInt())
    }
    canvas.drawText("VYORA", 58f, 92f, brandPaint)

    // Tall floating player cards: large artwork first, then metadata and full controls.
    // Balanced 2x2 grid with a clear gutter; cards never collide.
    val layouts = listOf(
        RectF(48f, 270f, 510f, 790f),
        RectF(570f, 270f, 1032f, 790f),
        RectF(48f, 890f, 510f, 1410f),
        RectF(570f, 890f, 1032f, 1410f)
    )
    val white = AndroidColor.WHITE
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = white; textSize = 27f; typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD0D2DA.toInt(); textSize = 20f }
    val tinyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); textSize = 16f }
    val controlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF4F4F7.toInt(); textSize = 34f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    val cardCanvasScale = (height.toFloat() / 1680f) * coverScale
    listOf(false, true).forEach { drawFront ->
        if (drawFront && foreground != null) {
            canvas.drawBitmap(foreground, null, RectF(left, top, left + drawWidth, top + drawHeight), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        canvas.save()
        canvas.scale(cardCanvasScale, cardCanvasScale)
        songs.take(4).forEachIndexed { index, song ->
            if ((song.id in frontSongIds) == drawFront) {
                val r = layouts[index]
                canvas.save()
                val camera = android.graphics.Camera()
                val matrix = android.graphics.Matrix()
                camera.save()
                camera.rotateX(when (index) { 0 -> 7f; 1 -> -6f; 2 -> -5f; else -> 6f })
                camera.rotateY(when (index) { 0 -> -9f; 1 -> 8f; 2 -> 7f; else -> -8f })
                camera.getMatrix(matrix)
                camera.restore()
                matrix.preTranslate(-r.centerX(), -r.centerY())
                matrix.postTranslate(r.centerX(), r.centerY())
                canvas.concat(matrix)
                canvas.rotate(when (index) { 0 -> -4.5f; 1 -> 4f; 2 -> 3f; else -> -3.5f }, r.centerX(), r.centerY())

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xD9161922.toInt()
            setShadowLayer(32f, 0f, 18f, 0xB0000000.toInt())
        }
        canvas.drawRoundRect(r, 34f, 34f, cardPaint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x55FFFFFF; style = Paint.Style.STROKE; strokeWidth = 2f
        }
        canvas.drawRoundRect(r, 34f, 34f, borderPaint)

        val art = RectF(r.left + 16f, r.top + 16f, r.right - 16f, r.top + 292f)
        val cover = covers[song.id]
        val artPath = android.graphics.Path().apply { addRoundRect(art, 24f, 24f, android.graphics.Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(artPath)
        if (cover != null) {
            canvas.drawBitmap(cover, null, art, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(art.left, art.top, art.right, art.bottom, 0xFF69764A.toInt(), 0xFF222733.toInt(), android.graphics.Shader.TileMode.CLAMP)
            }
            canvas.drawRect(art, fallback)
            val note = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 112f; textAlign = Paint.Align.CENTER }
            canvas.drawText("♪", art.centerX(), art.centerY() + 38f, note)
        }
        val artShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, art.bottom - 100f, 0f, art.bottom, 0x00000000, 0x99000000.toInt(), android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawRect(art, artShade)
        val watermark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 16f; letterSpacing = 2f }
        canvas.drawText("VYORA", art.left + 18f, art.bottom - 18f, watermark)
        canvas.restore()

        val infoY = art.bottom + 38f
        canvas.drawText("♪  VYORA", r.left + 22f, infoY, tinyPaint)
        canvas.drawText(song.title.take(25), r.left + 22f, infoY + 43f, titlePaint)
        canvas.drawText(song.artist.take(32), r.left + 22f, infoY + 76f, artistPaint)
        val heart = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDFFFFFFF.toInt(); textSize = 43f }
        canvas.drawText("♡", r.right - 66f, infoY + 62f, heart)

        val progressY = r.bottom - 100f
        val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF; strokeWidth = 5f; strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(r.left + 24f, progressY, r.right - 24f, progressY, progressPaint)
        progressPaint.color = 0xFFE8E8ED.toInt()
        canvas.drawLine(r.left + 24f, progressY, r.left + 24f + (r.width() - 48f) * 0.42f, progressY, progressPaint)
        canvas.drawCircle(r.left + 24f + (r.width() - 48f) * 0.42f, progressY, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white })
        canvas.drawText("0:38", r.left + 24f, progressY + 28f, tinyPaint)
        canvas.drawText("−:−", r.right - 62f, progressY + 28f, tinyPaint)

        canvas.drawText("◀", r.left + 72f, r.bottom - 28f, controlPaint)
        canvas.drawText("Ⅱ", r.centerX() - 18f, r.bottom - 25f, Paint(controlPaint).apply { textSize = 42f })
        canvas.drawText("▶", r.right - 112f, r.bottom - 28f, controlPaint)
                canvas.restore()
            }
        }
        canvas.restore()
    }

    val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD90A0B10.toInt() }
    canvas.drawRect(0f, height - 58f, width.toFloat(), height.toFloat(), footer)
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = white; textSize = 31f; typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    canvas.drawText("◉  Vyora", 58f, height - 18f, footerPaint)
    return output
}


private fun downloadPosterCover(url: String): Bitmap? {
    if (url.isBlank()) return null
    return try {
        val connection = java.net.URL(url).openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }
        connection.getInputStream().use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }
}


private suspend fun extractPersonForeground(context: android.content.Context, bitmap: Bitmap): Bitmap? =
    suspendCancellableCoroutine { continuation ->
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        val task = segmenter.process(InputImage.fromBitmap(bitmap, 0))
        task.addOnSuccessListener { mask ->
            try {
                val confidence = mask.buffer.asFloatBuffer()
                val maskWidth = mask.width
                val maskHeight = mask.height
                val sourcePixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(sourcePixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val output = IntArray(sourcePixels.size)

                // Bilinear mask sampling avoids blocky nearest-neighbour edges.
                // Smoothstep feathers the alpha transition around hair and clothing.
                fun sampleMask(x: Float, y: Float): Float {
                    val px = x.coerceIn(0f, (maskWidth - 1).toFloat())
                    val py = y.coerceIn(0f, (maskHeight - 1).toFloat())
                    val x0 = px.toInt()
                    val y0 = py.toInt()
                    val x1 = (x0 + 1).coerceAtMost(maskWidth - 1)
                    val y1 = (y0 + 1).coerceAtMost(maskHeight - 1)
                    val fx = px - x0
                    val fy = py - y0
                    val a = confidence.get(y0 * maskWidth + x0)
                    val b = confidence.get(y0 * maskWidth + x1)
                    val c = confidence.get(y1 * maskWidth + x0)
                    val d = confidence.get(y1 * maskWidth + x1)
                    val top = a + (b - a) * fx
                    val bottom = c + (d - c) * fx
                    return (top + (bottom - top) * fy).coerceIn(0f, 1f)
                }

                for (y in 0 until bitmap.height) {
                    val my = (y.toFloat() * maskHeight / bitmap.height) - 0.5f
                    for (x in 0 until bitmap.width) {
                        val mx = (x.toFloat() * maskWidth / bitmap.width) - 0.5f
                        val index = y * bitmap.width + x
                        val score = sampleMask(mx, my)
                        // Confidence bands remove weak background leakage while keeping a soft hair/clothing edge.
                        val t = ((score - 0.20f) / 0.62f).coerceIn(0f, 1f)
                        var alpha = (t * t * (3f - 2f * t) * 255f).toInt()
                        if (score < 0.16f) alpha = 0
                        if (score > 0.88f) alpha = 255

                        var color = sourcePixels[index] and 0x00FFFFFF
                        // Decontaminate edge pixels using the nearest confident foreground colour.
                        // This reduces the bright/dark fringe left by the original background.
                        if (alpha in 18..242) {
                            var bestDistance = Int.MAX_VALUE
                            var bestColor = color
                            for (dy in -2..2) {
                                val ny = y + dy
                                if (ny !in 0 until bitmap.height) continue
                                for (dx in -2..2) {
                                    if (dx == 0 && dy == 0) continue
                                    val nx = x + dx
                                    if (nx !in 0 until bitmap.width) continue
                                    val neighbourIndex = ny * bitmap.width + nx
                                    val neighbourScore = sampleMask(
                                        (nx.toFloat() * maskWidth / bitmap.width) - 0.5f,
                                        (ny.toFloat() * maskHeight / bitmap.height) - 0.5f
                                    )
                                    if (neighbourScore >= 0.84f) {
                                        val distance = dx * dx + dy * dy
                                        if (distance < bestDistance) {
                                            bestDistance = distance
                                            bestColor = sourcePixels[neighbourIndex] and 0x00FFFFFF
                                        }
                                    }
                                }
                            }
                            if (bestDistance != Int.MAX_VALUE) {
                                val blend = ((1f - alpha / 255f) * 0.58f).coerceIn(0f, 0.58f)
                                val sr = (color shr 16) and 255
                                val sg = (color shr 8) and 255
                                val sb = color and 255
                                val fr = (bestColor shr 16) and 255
                                val fg = (bestColor shr 8) and 255
                                val fb = bestColor and 255
                                val rr = (sr + (fr - sr) * blend).toInt().coerceIn(0, 255)
                                val rg = (sg + (fg - sg) * blend).toInt().coerceIn(0, 255)
                                val rb = (sb + (fb - sb) * blend).toInt().coerceIn(0, 255)
                                color = (rr shl 16) or (rg shl 8) or rb
                            }
                        }
                        output[index] = (color and 0x00FFFFFF) or (alpha shl 24)
                    }
                }
                val cutout = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                cutout.setPixels(output, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                if (continuation.isActive) continuation.resume(cutout)
            } catch (_: Exception) {
                if (continuation.isActive) continuation.resume(null)
            } finally {
                segmenter.close()
            }
        }.addOnFailureListener {
            segmenter.close()
            if (continuation.isActive) continuation.resume(null)
        }.addOnCanceledListener {
            segmenter.close()
            if (continuation.isActive) continuation.resume(null)
        }
        continuation.invokeOnCancellation { segmenter.close() }
    }
