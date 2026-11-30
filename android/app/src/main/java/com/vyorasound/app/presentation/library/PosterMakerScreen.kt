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
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
import kotlin.math.sqrt


private fun applyPosterBrush(
    source: Bitmap,
    mask: Bitmap,
    centerX: Float,
    centerY: Float,
    radius: Float,
    add: Boolean
): Bitmap {
    val output = if (mask.isMutable) mask else mask.copy(Bitmap.Config.ARGB_8888, true)
    val safeRadius = radius.coerceIn(18f, 180f)
    val left = (centerX - safeRadius).toInt().coerceAtLeast(0)
    val top = (centerY - safeRadius).toInt().coerceAtLeast(0)
    val right = (centerX + safeRadius).toInt().coerceAtMost(source.width - 1)
    val bottom = (centerY + safeRadius).toInt().coerceAtMost(source.height - 1)
    val regionWidth = (right - left + 1).coerceAtLeast(1)
    val regionHeight = (bottom - top + 1).coerceAtLeast(1)
    val sourcePixels = IntArray(regionWidth * regionHeight)
    val maskPixels = IntArray(regionWidth * regionHeight)
    source.getPixels(sourcePixels, 0, regionWidth, left, top, regionWidth, regionHeight)
    output.getPixels(maskPixels, 0, regionWidth, left, top, regionWidth, regionHeight)
    val hardRadius = safeRadius * 0.72f
    for (y in 0 until regionHeight) {
        val py = top + y + 0.5f
        for (x in 0 until regionWidth) {
            val px = left + x + 0.5f
            val dx = px - centerX
            val dy = py - centerY
            val distance = sqrt(dx * dx + dy * dy)
            if (distance > safeRadius) continue
            val fade = ((safeRadius - distance) / (safeRadius - hardRadius)).coerceIn(0f, 1f)
            val eased = fade * fade * (3f - 2f * fade)
            val requestedAlpha = (eased * 255f).toInt()
            val currentAlpha = (maskPixels[y * regionWidth + x] ushr 24) and 255
            val nextAlpha = if (add) maxOf(currentAlpha, requestedAlpha) else minOf(currentAlpha, 255 - requestedAlpha)
            maskPixels[y * regionWidth + x] =
                (sourcePixels[y * regionWidth + x] and 0x00FFFFFF) or (nextAlpha shl 24)
        }
    }
    output.setPixels(maskPixels, 0, regionWidth, left, top, regionWidth, regionHeight)
    return output
}

private fun applyPosterBrushStroke(
    source: Bitmap,
    mask: Bitmap,
    fromX: Float,
    fromY: Float,
    toX: Float,
    toY: Float,
    radius: Float,
    add: Boolean
): Bitmap {
    val dx = toX - fromX
    val dy = toY - fromY
    val distance = kotlin.math.sqrt(dx * dx + dy * dy)
    val steps = kotlin.math.ceil(distance / maxOf(4f, radius * 0.32f)).toInt().coerceIn(1, 512)
    var result = mask
    for (step in 0..steps) {
        val f = step.toFloat() / steps
        result = applyPosterBrush(source, result, fromX + dx * f, fromY + dy * f, radius, add)
    }
    return result
}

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
    var foregroundRevision by remember { mutableIntStateOf(0) }
    var brushMode by remember { mutableStateOf(false) }
    var brushAddMode by remember { mutableStateOf(true) }
    var brushSize by remember { mutableFloatStateOf(72f) }
    var usedFallbackSegmentation by remember { mutableStateOf(false) }
    val posterCovers = remember { mutableStateMapOf<String, Bitmap?>() }
    var isLoadingCovers by remember { mutableStateOf(false) }
    var isSegmenting by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    val selectedSongs = remember { mutableStateListOf<Song>() }
    val frontSongIds = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    LaunchedEffect(selectedSongs.map { it.id }) {
        frontSongIds.retainAll(selectedSongs.map { it.id }.toSet())
    }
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
            foreground = decoded?.let {
                Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888)
            }
            foregroundRevision++
            brushMode = false
            usedFallbackSegmentation = false
            photoError = if (decoded == null) "Foto tidak bisa dibaca. Coba pilih JPG atau PNG lain." else null
            isLoadingPhoto = false
            if (decoded != null) {
                isSegmenting = true
                try {
                    val objectCutout = PosterObjectSegmenter.extractForeground(context, decoded)
                    val fallbackCutout = if (objectCutout == null) {
                        usedFallbackSegmentation = true
                        withContext(Dispatchers.Default) { extractPersonForeground(context, decoded) }
                    } else null
                    foreground = objectCutout ?: fallbackCutout ?: Bitmap.createBitmap(
                        decoded.width, decoded.height, Bitmap.Config.ARGB_8888
                    )
                } finally {
                    isSegmenting = false
                    foregroundRevision++
                }
            }
            panX = 0f
            panY = 0f
        }
    }
    LaunchedEffect(selectedSongs.map { it.id to it.thumbnailUrl }) {
        val songsToLoad = selectedSongs.toList()
        posterCovers.clear()
        if (songsToLoad.isNotEmpty()) {
            isLoadingCovers = true
            val loaded = withContext(Dispatchers.IO) {
                songsToLoad.associate { song -> song.id to downloadPosterCover(song.thumbnailUrl) }
            }
            posterCovers.putAll(loaded)
            isLoadingCovers = false
        } else {
            isLoadingCovers = false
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
                                .pointerInput(photo, brushMode, brushAddMode, brushSize, fitPhoto, posterRatio) {
                                    var previousBrushPoint: androidx.compose.ui.geometry.Offset? = null
                                    detectDragGestures(
                                        onDragStart = { previousBrushPoint = it },
                                        onDragEnd = { previousBrushPoint = null },
                                        onDragCancel = { previousBrushPoint = null }
                                    ) { change, drag ->
                                        change.consume()
                                        val currentPhoto = photo
                                        if (brushMode && currentPhoto != null && foreground != null) {
                                            val imageRect = PosterCanvasRenderer.photoDestination(
                                                size.width.toFloat(), size.height.toFloat(),
                                                currentPhoto.width, currentPhoto.height, fitPhoto, panX, panY
                                            )
                                            val point = change.position
                                            if (imageRect.contains(point.x, point.y)) {
                                                val sourceX = ((point.x - imageRect.left) / imageRect.width())
                                                    .coerceIn(0f, 1f) * (currentPhoto.width - 1)
                                                val sourceY = ((point.y - imageRect.top) / imageRect.height())
                                                    .coerceIn(0f, 1f) * (currentPhoto.height - 1)
                                                val previous = previousBrushPoint ?: point
                                                val fromX = ((previous.x - imageRect.left) / imageRect.width())
                                                    .coerceIn(0f, 1f) * (currentPhoto.width - 1)
                                                val fromY = ((previous.y - imageRect.top) / imageRect.height())
                                                    .coerceIn(0f, 1f) * (currentPhoto.height - 1)
                                                foreground = applyPosterBrushStroke(
                                                    currentPhoto, foreground!!, fromX, fromY,
                                                    sourceX, sourceY, brushSize, brushAddMode
                                                )
                                                foregroundRevision++
                                            }
                                            previousBrushPoint = point
                                        } else if (!brushMode) {
                                            panX = (panX + drag.x / size.width * 2f).coerceIn(-1f, 1f)
                                            panY = (panY + drag.y / size.height * 2f).coerceIn(-1f, 1f)
                                        }
                                    }
                                }
                        ) {
                            PosterPreviewCanvas(
                                source = photo,
                                songs = selectedSongs.toList(),
                                covers = posterCovers.toMap(),
                                foreground = foreground,
                                panX = panX,
                                panY = panY,
                                posterRatio = posterRatio,
                                fitPhoto = fitPhoto,
                                coverScale = coverScale,
                                frontSongIds = frontSongIds.toSet(),
                                foregroundRevision = foregroundRevision,
                                modifier = Modifier.fillMaxSize()
                            )
                            Text(
                                if (isSegmenting) "Menyiapkan pemotongan objek…" else if (brushMode) "Kuas aktif" else if (foreground != null && usedFallbackSegmentation) "Mode cadangan manusia aktif · model objek belum tersedia" else if (foreground != null) "Objek terpisah · layer kartu bisa diatur" else "Objek belum terdeteksi — semua kartu di atas foto",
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
                                .background(NexaColors.SurfaceHigh).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NexaArtwork(
                                url = song.thumbnailUrl,
                                contentDescription = song.title,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.size(42.dp)
                            )
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(song.title, color = NexaColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (song.id in frontSongIds) "Layer depan · melewati objek" else "Layer belakang · tertutup objek",
                                    color = NexaColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    if (song.id in frontSongIds) frontSongIds.remove(song.id)
                                    else frontSongIds.add(song.id)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (song.id in frontSongIds) NexaColors.Primary else NexaColors.SurfaceHigh
                                )
                            ) { Text(if (song.id in frontSongIds) "Depan" else "Belakang") }
                        }
                    }
                }
            }
            item {
                if (photo != null && foreground != null) {
                    Text("Perbaiki potongan objek", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Kuas bekerja langsung pada foto asli. Tambahkan objek yang terlewat atau hapus bagian background. Tetap bisa dipakai saat AI belum berhasil memisahkan objek.", color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { brushMode = !brushMode },
                            colors = ButtonDefaults.buttonColors(containerColor = if (brushMode) NexaColors.Primary else NexaColors.SurfaceHigh),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (brushMode) "Kuas aktif" else "Aktifkan kuas") }
                        Button(
                            onClick = {
                                scope.launch {
                                    isSegmenting = true
                                    val currentPhoto = photo
                                    if (currentPhoto != null) {
                                        val reset = PosterObjectSegmenter.extractForeground(context, currentPhoto)
                                            ?: withContext(Dispatchers.Default) { extractPersonForeground(context, currentPhoto) }
                                        foreground = reset
                                        foregroundRevision++
                                    }
                                    brushMode = false
                                    isSegmenting = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NexaColors.SurfaceHigh)
                        ) { Text("Ulangi AI") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { brushAddMode = true },
                            colors = ButtonDefaults.buttonColors(containerColor = if (brushAddMode) NexaColors.Primary else NexaColors.SurfaceHigh),
                            modifier = Modifier.weight(1f)
                        ) { Text("Tambah") }
                        Button(
                            onClick = { brushAddMode = false },
                            colors = ButtonDefaults.buttonColors(containerColor = if (!brushAddMode) NexaColors.Primary else NexaColors.SurfaceHigh),
                            modifier = Modifier.weight(1f)
                        ) { Text("Hapus") }
                    }
                    Text("Ukuran kuas · ${brushSize.toInt()} px", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                    Slider(value = brushSize, onValueChange = { brushSize = it }, valueRange = 18f..180f)
                    Text(
                        if (brushMode) "Seret jari pada objek di pratinjau untuk mengoreksi mask." else "Aktifkan kuas untuk mengedit mask tanpa menggeser foto.",
                        color = NexaColors.TextSecondary, style = MaterialTheme.typography.bodySmall
                    )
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
                                val poster = withContext(Dispatchers.Default) {
                                    PosterCanvasRenderer.render(source, songs, panX, panY, posterCovers.toMap(), foreground, posterRatio, fitPhoto, coverScale, frontSongIds.toSet())
                                }
                                pendingExport = poster
                                isSaving = false
                                savePicker.launch("Vyora-Music-Poster.png")
                            }
                        }
                    },
                    enabled = photo != null && selectedSongs.isNotEmpty() && !isSaving && !isLoadingCovers,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary)
                ) {
                    if (isSaving) CircularProgressIndicator(Modifier.size(18.dp), color = NexaColors.OnPrimary, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.SaveAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSaving) "Menyimpan…" else if (isLoadingCovers) "Memuat cover…" else "Ekspor poster")
                }
            }
        }
    }
}


@Composable
private fun PosterPreviewCanvas(
    source: Bitmap?,
    songs: List<Song>,
    covers: Map<String, Bitmap?>,
    foreground: Bitmap?,
    panX: Float,
    panY: Float,
    posterRatio: Float,
    fitPhoto: Boolean,
    coverScale: Float,
    frontSongIds: Set<String>,
    foregroundRevision: Int,
    modifier: Modifier = Modifier
) {
    if (foregroundRevision < 0) return
    Canvas(modifier = modifier) {
        drawIntoCanvas { composeCanvas ->
            PosterCanvasRenderer.draw(
                composeCanvas.nativeCanvas, size.width, size.height, source, songs, covers,
                foreground, panX, panY, posterRatio, fitPhoto, coverScale, frontSongIds
            )
        }
    }
}


private fun downloadPosterCover(url: String): Bitmap? {
    if (url.isBlank()) return null
    return try {
        val connection = java.net.URL(url).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }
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
