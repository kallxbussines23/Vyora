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
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    val selectedSongs = remember { mutableStateListOf<Song>() }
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
                            PosterPreviewOverlay(selectedSongs.toList())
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
                            if (active) selectedSongs.removeAll { it.id == song.id }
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
                        val songs = selectedSongs.toList()
                        if (source != null && songs.isNotEmpty()) {
                            scope.launch {
                                isSaving = true
                                val covers = withContext(Dispatchers.IO) { songs.associate { it.id to downloadPosterCover(it.thumbnailUrl) } }
                                val poster = withContext(Dispatchers.Default) { renderVyoraPoster(source, songs, panX, panY, covers) }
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
private fun PosterPreviewOverlay(songs: List<Song>) {
    Box(Modifier.fillMaxSize().background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.04f),
                androidx.compose.ui.graphics.Color.Transparent,
                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f)
            )
        )
    )) {
        val placements = listOf(
            Modifier.align(Alignment.CenterStart).padding(start = 8.dp, top = 20.dp),
            Modifier.align(Alignment.CenterEnd).padding(end = 8.dp, top = 110.dp),
            Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 70.dp),
            Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 190.dp)
        )
        songs.take(4).forEachIndexed { index, song ->
            Row(
                modifier = placements[index].width(174.dp)
                    .graphicsLayer { rotationZ = if (index % 2 == 0) -5f else 5f; shadowElevation = 18f }
                    .clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Color(0xDD171923))
                    .padding(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NexaArtwork(url = song.thumbnailUrl, contentDescription = song.title, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(42.dp))
                Column(Modifier.weight(1f).padding(start = 7.dp)) {
                    Text(song.title, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 10.sp)
                    Text(song.artist, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.72f), maxLines = 1, fontSize = 8.sp)
                    Text("Ⅱ  ···", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), fontSize = 9.sp)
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

private fun renderVyoraPoster(source: Bitmap, songs: List<Song>, panX: Float, panY: Float, covers: Map<String, Bitmap?>): Bitmap {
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

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE; textSize = 38f
        typeface = Typeface.create("sans-serif", Typeface.BOLD); letterSpacing = 5f
        setShadowLayer(10f, 0f, 3f, 0x99000000.toInt())
    }
    canvas.drawText("VYORA", 72f, 112f, brandPaint)
    val layouts = listOf(
        RectF(54f, 610f, 520f, 900f), RectF(555f, 760f, 1026f, 1050f),
        RectF(45f, 1050f, 500f, 1335f), RectF(570f, 1190f, 1035f, 1475f)
    )
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE; textSize = 34f; typeface = Typeface.create("sans-serif", Typeface.BOLD) }
    val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD9D5E6.toInt(); textSize = 25f }
    val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 19f }
    songs.take(4).forEachIndexed { index, song ->
        val r = layouts[index]
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD91B1D27.toInt(); setShadowLayer(28f, 0f, 14f, 0x99000000.toInt()) }
        canvas.save()
        canvas.rotate(if (index % 2 == 0) -4f else 4f, r.centerX(), r.centerY())
        canvas.drawRoundRect(r, 30f, 30f, cardPaint)
        val coverRect = RectF(r.left + 18f, r.top + 18f, r.left + 170f, r.top + 170f)
        val cover = covers[song.id]
        if (cover != null) {
            canvas.save(); canvas.clipRect(coverRect); canvas.drawBitmap(cover, null, coverRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)); canvas.restore()
        } else {
            val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.LinearGradient(coverRect.left, coverRect.top, coverRect.right, coverRect.bottom, 0xFF6D5A9E.toInt(), 0xFF252B40.toInt(), android.graphics.Shader.TileMode.CLAMP) }
            canvas.drawRoundRect(coverRect, 18f, 18f, coverPaint)
            canvas.drawText("♪", coverRect.left + 52f, coverRect.top + 105f, titlePaint)
        }
        canvas.drawText(song.title.take(22), r.left + 190f, r.top + 62f, titlePaint)
        canvas.drawText(song.artist.take(25), r.left + 190f, r.top + 105f, artistPaint)
        canvas.drawText("NOW PLAYING", r.left + 190f, r.top + 145f, smallPaint)
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF; strokeWidth = 3f }
        canvas.drawLine(r.left + 22f, r.top + 198f, r.right - 22f, r.top + 198f, divider)
        canvas.drawText("◀    Ⅱ    ▶", r.left + 28f, r.top + 250f, titlePaint)
        canvas.drawText("♡", r.right - 65f, r.top + 250f, titlePaint)
        canvas.restore()
    }
    val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF20A0B10.toInt() }
    canvas.drawRect(0f, height - 76f, width.toFloat(), height.toFloat(), footer)
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE; textSize = 38f; typeface = Typeface.create("sans-serif", Typeface.BOLD) }
    canvas.drawText("◉  Vyora", 70f, height - 25f, footerPaint)
    return output
}


private fun downloadPosterCover(url: String): Bitmap? {
    if (url.isBlank()) return null
    return try {
        val connection = java.net.URL(url).openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }
        connection.getInputStream().use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }
}
