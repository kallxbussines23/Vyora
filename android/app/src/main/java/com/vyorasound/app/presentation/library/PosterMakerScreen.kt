package com.vyorasound.app.presentation.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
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
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var selectedSong by remember { mutableStateOf<Song?>(null) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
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
            photoError = if (decoded == null) "Foto tidak bisa dibaca. Coba pilih JPG atau PNG lain." else null
            isLoadingPhoto = false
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
                            modifier = Modifier.fillMaxWidth().aspectRatio(9f / 14f)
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
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    translationX = panX * size.width * 0.18f
                                    translationY = panY * size.height * 0.18f
                                }
                            )
                            PosterPreviewOverlay(selectedSong)
                            Text(
                                "Geser foto untuk mengatur posisi objek",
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
                        selectedSong = null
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
                    Text("3. Pilih lagu", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    if (selectedPlaylist!!.songs.isEmpty()) {
                        Text(
                            "Playlist ini belum menyediakan daftar lagu di Archive. Pilih playlist yang memiliki lagu tersimpan.",
                            color = NexaColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                items(selectedPlaylist!!.songs, key = { "poster_song_${it.id}" }) { song ->
                    val active = selectedSong?.id == song.id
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
                        IconButton(onClick = { selectedSong = song }) {
                            Icon(
                                if (active) Icons.Rounded.Check else Icons.Rounded.MusicNote,
                                contentDescription = "Pilih lagu",
                                tint = if (active) NexaColors.Primary else NexaColors.TextSecondary
                            )
                        }
                    }
                }
            }

            if (photo != null) {
                item {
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
                        val song = selectedSong
                        if (source != null && song != null) {
                            pendingExport = renderVyoraPoster(source, song, panX, panY)
                            savePicker.launch("Vyora-Poster-${song.title.replace(Regex("[^A-Za-z0-9_-]"), "_")}.png")
                        }
                    },
                    enabled = photo != null && selectedSong != null && !isSaving,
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
private fun PosterPreviewOverlay(song: Song?) {
    Box(Modifier.fillMaxSize().background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.04f),
                androidx.compose.ui.graphics.Color.Transparent,
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f)
            )
        )
    )) {
        if (song != null) {
            Row(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NexaArtwork(url = song.thumbnailUrl, contentDescription = song.title, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(48.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(song.title, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(song.artist, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
        }
        Text(
            "VYORA",
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp
        )
    }
}

private fun renderVyoraPoster(source: Bitmap, song: Song, panX: Float, panY: Float): Bitmap {
    val width = 1080
    val height = 1680
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(output)
    canvas.drawColor(AndroidColor.BLACK)

    val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
    val drawWidth = source.width * scale
    val drawHeight = source.height * scale
    val extraX = max(0f, drawWidth - width)
    val extraY = max(0f, drawHeight - height)
    val left = (width - drawWidth) / 2f - panX * extraX * 0.45f
    val top = (height - drawHeight) / 2f - panY * extraY * 0.45f
    val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, null, RectF(left, top, left + drawWidth, top + drawHeight), imagePaint)

    val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    shade.shader = android.graphics.LinearGradient(
        0f, height * 0.48f, 0f, height.toFloat(),
        intArrayOf(0x00000000, 0xB8000000.toInt(), 0xF0000000.toInt()),
        floatArrayOf(0f, 0.48f, 1f),
        android.graphics.Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shade)

    val card = RectF(64f, height - 390f, width - 64f, height - 110f)
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC11131B.toInt() }
    canvas.drawRoundRect(card, 34f, 34f, cardPaint)
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = 54f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD0C9E8.toInt()
        textSize = 38f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE4D8FF.toInt()
        textSize = 30f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    canvas.drawText("VYORA", 92f, 120f, brandPaint)
    canvas.drawText(song.title.take(30), 96f, height - 270f, titlePaint)
    canvas.drawText(song.artist.take(38), 96f, height - 205f, artistPaint)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); strokeWidth = 5f }
    canvas.drawLine(96f, height - 155f, width - 96f, height - 155f, line)
    val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE1D1FF.toInt(); strokeWidth = 7f; strokeCap = Paint.Cap.ROUND }
    canvas.drawLine(96f, height - 155f, width * 0.42f, height - 155f, progress)
    return output
}
