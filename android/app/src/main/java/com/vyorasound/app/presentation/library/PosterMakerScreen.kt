package com.vyorasound.app.presentation.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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


private fun formatPosterTransferBytes(bytes: Long): String =
    String.format(java.util.Locale.US, "%.1f MB", bytes.coerceAtLeast(0L) / 1_000_000.0)

private fun formatPosterTransferSpeed(bytesPerSecond: Long): String {
    val value = String.format(
        java.util.Locale.US,
        "%.2f",
        bytesPerSecond.coerceAtLeast(0L) / 1_000_000.0
    )
    return value + " MB/s"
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
    var segmentationMessage by remember { mutableStateOf<String?>(null) }
    val posterCovers = remember { mutableStateMapOf<String, Bitmap?>() }
    var isLoadingCovers by remember { mutableStateOf(false) }
    var isSegmenting by remember { mutableStateOf(false) }
    var modelDownloadProgress by remember { mutableStateOf<PosterModelDownloadProgress?>(null) }
    var ppModelDownloaded by remember { mutableStateOf(PosterObjectSegmenter.isModelDownloaded(context)) }
    var isDownloadingModel by remember { mutableStateOf(false) }
    var modelDownloadTitle by remember { mutableStateOf("Mengunduh model AI") }
    var selectedPromptModel by remember { mutableStateOf<PosterPromptModel?>(null) }
    var mamModeSelected by remember { mutableStateOf(false) }
    var mamPromptText by remember { mutableStateOf("") }
    var mamModelReady by remember { mutableStateOf(PosterMamModelStore.isReady(context)) }
    val mamRuntimeHolder = remember { arrayOfNulls<PosterMamTextPromptRuntime>(1) }
    var sam3ModeSelected by remember { mutableStateOf(false) }
    var sam3PromptText by remember { mutableStateOf("") }
    var sam3ModelReady by remember { mutableStateOf(PosterSam3ModelStore.isReady(context)) }
    val sam3RuntimeHolder = remember { arrayOfNulls<PosterSam3TextPromptRuntime>(1) }
    var mobileSamDownloaded by remember { mutableStateOf(PosterPromptModelStore.isDownloaded(context, PosterPromptModel.MOBILE_SAM)) }
    var sam21TinyDownloaded by remember { mutableStateOf(PosterPromptModelStore.isDownloaded(context, PosterPromptModel.SAM_21_TINY)) }
    var sam21LargeDownloaded by remember { mutableStateOf(PosterPromptModelStore.isDownloaded(context, PosterPromptModel.SAM_21_HIERA_LARGE)) }
    var promptAddMode by remember { mutableStateOf(true) }
    val promptPoints = remember { mutableStateListOf<PosterPromptPoint>() }
    var activePromptRuntimeModel by remember { mutableStateOf<PosterPromptModel?>(null) }
    var encodedPromptPhoto by remember { mutableStateOf<Bitmap?>(null) }
    val promptRuntimeHolder = remember { arrayOfNulls<PosterPromptRuntime>(1) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { promptRuntimeHolder[0]?.close() }
            promptRuntimeHolder[0] = null
            runCatching { mamRuntimeHolder[0]?.close() }
            mamRuntimeHolder[0] = null
            runCatching { sam3RuntimeHolder[0]?.close() }
            sam3RuntimeHolder[0] = null
        }
    }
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

    fun clearPromptRuntime() {
        runCatching { promptRuntimeHolder[0]?.close() }
        promptRuntimeHolder[0] = null
        activePromptRuntimeModel = null
        encodedPromptPhoto = null
    }

    fun selectPromptModel(model: PosterPromptModel?) {
        clearPromptRuntime()
        selectedPromptModel = model
        mamModeSelected = false
        sam3ModeSelected = false
        runCatching { mamRuntimeHolder[0]?.close() }
        mamRuntimeHolder[0] = null
        runCatching { sam3RuntimeHolder[0]?.close() }
        sam3RuntimeHolder[0] = null
        promptPoints.clear()
        promptAddMode = true
        brushMode = false
        photo?.let { current ->
            foreground = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
            foregroundRevision++
        }
        segmentationMessage = when (model) {
            null -> "PP-MattingV1 dipilih. Gunakan Ulangi AI atau Perbaiki Potongan."
            else -> "${model.title} dipilih. Sentuh objek pada foto untuk membuat seleksi."
        }
    }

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
            segmentationMessage = null
            photoError = if (decoded == null) "Foto tidak bisa dibaca. Coba pilih JPG atau PNG lain." else null
            isLoadingPhoto = false
            clearPromptRuntime()
            promptPoints.clear()
            if (decoded != null && selectedPromptModel == null && !mamModeSelected && !sam3ModeSelected) {
                if (ppModelDownloaded || PosterObjectSegmenter.isModelDownloaded(context)) {
                    ppModelDownloaded = true
                    isSegmenting = true
                    try {
                        val portraitCutout = PosterObjectSegmenter.extractForeground(context, decoded)
                        if (portraitCutout != null) {
                            foreground = portraitCutout
                            segmentationMessage = "PP-MattingV1 berhasil membuat alpha matte manusia."
                        } else {
                            segmentationMessage = "PP-MattingV1 gagal memproses foto ini. Coba foto lain atau koreksi dengan kuas."
                        }
                    } finally {
                        isSegmenting = false
                        foregroundRevision++
                    }
                } else {
                    segmentationMessage = "Pilih model AI dan unduh dulu sebelum memotong foto."
                }
            } else if (decoded != null && selectedPromptModel != null) {
                segmentationMessage = "Sentuh objek pada foto untuk memilihnya menggunakan ${selectedPromptModel!!.title}."
            } else if (decoded != null && mamModeSelected) {
                segmentationMessage = "Foto siap. Masukkan prompt teks, lalu proses dengan MAM secara lokal."
            } else if (decoded != null && sam3ModeSelected) {
                segmentationMessage = "Foto siap. Masukkan prompt teks, lalu proses dengan SAM 3 secara lokal."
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

    val mamPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            isDownloadingModel = true
            modelDownloadTitle = "Memasang paket Matting-Anything"
            segmentationMessage = "Memverifikasi dan memasang paket model MAM…"
            try {
                withContext(Dispatchers.IO) {
                    mamRuntimeHolder[0]?.close()
                    mamRuntimeHolder[0] = null
                    PosterMamModelStore.importPack(context, uri)
                }
                mamModelReady = PosterMamModelStore.isReady(context)
                segmentationMessage = if (mamModelReady) {
                    "Paket MAM terpasang dan semua file lolos verifikasi SHA-256."
                } else {
                    "Paket MAM belum lengkap setelah pemasangan."
                }
            } catch (error: Exception) {
                segmentationMessage = "Impor paket MAM gagal: ${error.message ?: "file tidak valid"}"
            } finally {
                isDownloadingModel = false
                modelDownloadProgress = null
            }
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
                                .pointerInput(
                                    photo, selectedPromptModel, promptAddMode, brushMode,
                                    isSegmenting, fitPhoto, posterRatio, panX, panY
                                ) {
                                    detectTapGestures { tap ->
                                        val currentPhoto = photo
                                        val model = selectedPromptModel
                                        if (model != null && currentPhoto != null && !brushMode && !isSegmenting) {
                                            val imageRect = PosterCanvasRenderer.photoDestination(
                                                size.width.toFloat(), size.height.toFloat(),
                                                currentPhoto.width, currentPhoto.height, fitPhoto, panX, panY
                                            )
                                            if (imageRect.contains(tap.x, tap.y)) {
                                                val x = ((tap.x - imageRect.left) / imageRect.width())
                                                    .coerceIn(0f, 1f) * (currentPhoto.width - 1)
                                                val y = ((tap.y - imageRect.top) / imageRect.height())
                                                    .coerceIn(0f, 1f) * (currentPhoto.height - 1)
                                                val point = PosterPromptPoint(x, y, promptAddMode)
                                                val nextPoints = (promptPoints.toList() + point).takeLast(12)
                                                if (nextPoints.none { it.positive }) {
                                                    segmentationMessage = "Tambahkan titik positif pada objek terlebih dahulu."
                                                } else {
                                                    scope.launch {
                                                        isSegmenting = true
                                                        val modelBeforeTap = activePromptRuntimeModel
                                                        val photoBeforeTap = encodedPromptPhoto
                                                        try {
                                                            val result = withContext(Dispatchers.Default) {
                                                                var runtime = promptRuntimeHolder[0]
                                                                if (runtime == null || modelBeforeTap != model) {
                                                                    runCatching { runtime?.close() }
                                                                    runtime = PosterPromptModelStore.createRuntime(context, model)
                                                                    promptRuntimeHolder[0] = runtime
                                                                }
                                                                if (photoBeforeTap !== currentPhoto || modelBeforeTap != model) {
                                                                    runtime!!.encode(currentPhoto)
                                                                }
                                                                runtime!!.segment(nextPoints)
                                                            }
                                                            promptPoints.clear()
                                                            promptPoints.addAll(nextPoints)
                                                            encodedPromptPhoto = currentPhoto
                                                            activePromptRuntimeModel = model
                                                            foreground = result
                                                            foregroundRevision++
                                                            segmentationMessage =
                                                                "${model.title} · ${nextPoints.size} titik · " +
                                                                    if (promptAddMode) "objek ditambahkan" else "area latar dikurangi"
                                                        } catch (error: OutOfMemoryError) {
                                                            clearPromptRuntime()
                                                            segmentationMessage =
                                                                "Memori tidak cukup untuk model ini. Coba SAM 2.1 Tiny atau MobileSAM."
                                                        } catch (error: Exception) {
                                                            segmentationMessage =
                                                                "Seleksi gagal: ${error.message ?: "model tidak dapat dijalankan"}"
                                                        } finally {
                                                            isSegmenting = false
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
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
                                if (isSegmenting) "Menyiapkan pemotongan manusia dengan PP-MattingV1…" else if (brushMode) "Kuas aktif" else segmentationMessage ?: "PP-MattingV1 siap",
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
                        enabled = !isSegmenting && !isLoadingPhoto && !isDownloadingModel,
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

                modelDownloadProgress?.let { progress ->
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NexaColors.SurfaceHigh)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (progress.isComplete) "Model selesai diunduh" else modelDownloadTitle,
                                color = NexaColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                progress.percent.toString() + "%",
                                color = NexaColors.Primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(7.dp)
                                .clip(CircleShape).background(NexaColors.Surface)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(
                                    (progress.downloadedBytes.toFloat() /
                                        progress.totalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                ).height(7.dp).background(NexaColors.Primary)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                formatPosterTransferBytes(progress.downloadedBytes) + " / " +
                                    formatPosterTransferBytes(progress.totalBytes),
                                color = NexaColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (progress.isComplete) "Menyiapkan…" else
                                    formatPosterTransferSpeed(progress.bytesPerSecond),
                                color = NexaColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            item {
                Text("Model AI pemotongan", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    "Pilih model secara terpisah. Model lain tidak akan ikut diunduh otomatis.",
                    color = NexaColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(NexaColors.SurfaceHigh).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("PP-MattingV1", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (ppModelDownloaded) "Sudah diunduh · 98,3 MB · berjalan lokal"
                                else "Belum diunduh · 98,3 MB · berjalan lokal",
                                color = NexaColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            enabled = !isDownloadingModel && !isSegmenting &&
                                !(ppModelDownloaded && selectedPromptModel == null),
                            onClick = {
                                if (ppModelDownloaded) {
                                    selectPromptModel(null)
                                    val currentPhoto = photo
                                    if (currentPhoto != null) {
                                        scope.launch {
                                            isSegmenting = true
                                            try {
                                                val cutout = PosterObjectSegmenter.extractForeground(context, currentPhoto)
                                                if (cutout != null) foreground = cutout
                                                segmentationMessage = if (cutout != null) "PP-MattingV1 selesai memotong manusia." else "PP-MattingV1 gagal memproses foto ini."
                                            } finally {
                                                isSegmenting = false
                                                foregroundRevision++
                                            }
                                        }
                                    }
                                } else {
                                    scope.launch {
                                        isDownloadingModel = true
                                        modelDownloadProgress = null
                                        modelDownloadTitle = "Mengunduh PP-MattingV1"
                                        val success = PosterObjectSegmenter.downloadModel(context) { progress ->
                                            scope.launch(Dispatchers.Main.immediate) {
                                                modelDownloadProgress = progress
                                            }
                                        }
                                        ppModelDownloaded = success || PosterObjectSegmenter.isModelDownloaded(context)
                                        if (ppModelDownloaded) {
                                            selectPromptModel(null)
                                            segmentationMessage = "PP-MattingV1 siap digunakan. Model lain tetap tersimpan dan tidak dihapus."
                                            val currentPhoto = photo
                                            if (currentPhoto != null) {
                                                isSegmenting = true
                                                val cutout = PosterObjectSegmenter.extractForeground(context, currentPhoto)
                                                if (cutout != null) foreground = cutout
                                                segmentationMessage = if (cutout != null) {
                                                    "PP-MattingV1 selesai memotong objek."
                                                } else {
                                                    "Model sudah terunduh, tetapi pemrosesan foto gagal. Kuas manual tetap tersedia."
                                                }
                                                isSegmenting = false
                                                foregroundRevision++
                                            }
                                        } else {
                                            segmentationMessage = "Unduhan PP-MattingV1 gagal. File model yang sudah ada tidak dihapus."
                                        }
                                        isDownloadingModel = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (ppModelDownloaded) NexaColors.Surface else NexaColors.Primary
                            )
                        ) {
                            Text(
                                when {
                                    isDownloadingModel -> "Mengunduh…"
                                    ppModelDownloaded && selectedPromptModel == null -> "Terpilih"
                                    ppModelDownloaded -> "Pilih"
                                    else -> "Unduh"
                                }
                            )
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(color = NexaColors.Surface)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Matting Anything (MAM)", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (mamModelReady) "Paket lengkap · ONNX lokal · siap digunakan"
                                    else "Paket belum dipasang · estimasi 1–2 GB",
                                    color = NexaColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Button(
                                enabled = !isDownloadingModel && !isSegmenting,
                                onClick = { mamPackPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (mamModelReady) NexaColors.Surface else NexaColors.Primary
                                )
                            ) {
                                Text(if (isDownloadingModel) "Memasang…" else if (mamModelReady) "Ganti paket" else "Import paket MAM")
                            }
                        }
                        Text(
                            "GroundingDINO memahami prompt, SAM ViT-B menemukan objek, lalu MAM M2M membuat alpha matte. Semua inferensi berjalan di perangkat.",
                            color = NexaColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = mamPromptText,
                            onValueChange = { mamPromptText = it.take(350) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isSegmenting,
                            singleLine = false,
                            minLines = 1,
                            maxLines = 3,
                            placeholder = { Text("Contoh: orang yang memegang handphone") },
                            label = { Text("Prompt objek") }
                        )
                        Text(
                            "Istilah Bahasa Indonesia umum diterjemahkan secara lokal sebelum pencarian objek. Deskripsi khusus paling akurat dalam Bahasa Inggris.",
                            color = NexaColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !isDownloadingModel && !isSegmenting,
                                onClick = {
                                    clearPromptRuntime()
                                    selectedPromptModel = null
                                    mamModeSelected = true
                                    sam3ModeSelected = false
                                    runCatching { sam3RuntimeHolder[0]?.close() }
                                    sam3RuntimeHolder[0] = null
                                    promptPoints.clear()
                                    brushMode = false
                                    segmentationMessage = if (photo == null) {
                                        "MAM dipilih. Pilih foto, masukkan prompt, lalu proses."
                                    } else {
                                        "MAM dipilih. Masukkan prompt teks, lalu proses fotonya."
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (mamModeSelected) NexaColors.Surface else NexaColors.Primary
                                ),
                                modifier = Modifier.weight(1f)
                            ) { Text(if (mamModeSelected) "MAM terpilih" else "Pilih MAM") }
                            Button(
                                enabled = mamModelReady && photo != null && mamPromptText.isNotBlank() &&
                                    !isDownloadingModel && !isSegmenting,
                                onClick = {
                                    val currentPhoto = photo ?: return@Button
                                    mamModeSelected = true
                                    selectedPromptModel = null
                                    scope.launch {
                                        isSegmenting = true
                                        segmentationMessage = "GroundingDINO mencari objek dari prompt…"
                                        try {
                                            val result = withContext(Dispatchers.IO) {
                                                val runtime = mamRuntimeHolder[0]
                                                    ?: PosterMamModelStore.createRuntime(context).also {
                                                        mamRuntimeHolder[0] = it
                                                    }
                                                runtime.extractForeground(currentPhoto, mamPromptText)
                                            }
                                            foreground = result
                                            foregroundRevision++
                                            segmentationMessage = "MAM selesai: prompt diproses secara lokal menjadi alpha matte."
                                        } catch (error: OutOfMemoryError) {
                                            runCatching { mamRuntimeHolder[0]?.close() }
                                            mamRuntimeHolder[0] = null
                                            segmentationMessage = "RAM tidak cukup untuk memuat pipeline MAM. Tutup aplikasi lain lalu coba lagi."
                                        } catch (error: Exception) {
                                            segmentationMessage = "Pemrosesan MAM gagal: ${error.message ?: "model tidak dapat dijalankan"}"
                                        } finally {
                                            isSegmenting = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isSegmenting) "Memproses…" else "Potong dengan MAM")
                            }
                        }
                        if (!mamModelReady) {
                            Text(
                                "Paket dibuat lewat Actions → Export Matting-Anything model pack. Unduh artefak vyora-mam-onnx-v1, ekstrak ZIP-nya, lalu impor file ZIP di sini. Sisakan beberapa GB ruang kosong selama impor.",
                                color = NexaColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("SAM 3 · Text Prompt", color = NexaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (sam3ModelReady) "ONNX int4 · lokal · siap digunakan"
                                else "Paket ONNX int4 · estimasi unduhan ±690 MB",
                                color = NexaColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Button(
                            enabled = !isDownloadingModel && !isSegmenting,
                            onClick = {
                                if (sam3ModelReady) {
                                    segmentationMessage = "SAM 3 sudah tersedia di penyimpanan lokal."
                                } else {
                                    scope.launch {
                                        isDownloadingModel = true
                                        modelDownloadTitle = "Mengunduh SAM 3 ONNX int4"
                                        modelDownloadProgress = null
                                        try {
                                            val installed = PosterSam3ModelStore.download(context) { progress ->
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    modelDownloadProgress = progress
                                                }
                                            }
                                            sam3ModelReady = installed
                                            segmentationMessage = if (installed) {
                                                "SAM 3 berhasil diunduh. Model dan tokenizer siap digunakan secara lokal."
                                            } else {
                                                "Paket SAM 3 belum lengkap."
                                            }
                                        } catch (error: Exception) {
                                            segmentationMessage = "Unduhan SAM 3 gagal: " + (error.message ?: "koneksi atau file model bermasalah")
                                        } finally {
                                            isDownloadingModel = false
                                            modelDownloadProgress = null
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sam3ModelReady) NexaColors.Surface else NexaColors.Primary
                            )
                        ) {
                            Text(if (isDownloadingModel) "Mengunduh…" else if (sam3ModelReady) "Siap" else "Unduh")
                        }
                    }
                    Text(
                        "SAM 3 menyeleksi objek berdasarkan deskripsi teks. Paket int4 sekitar 690 MB diunduh terpisah dari APK. Inferensi sepenuhnya lokal, tetapi dapat memerlukan waktu dan RAM besar pada ponsel.",
                        color = NexaColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = sam3PromptText,
                        onValueChange = { sam3PromptText = it.take(240) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSegmenting,
                        singleLine = false,
                        minLines = 1,
                        maxLines = 3,
                        placeholder = { Text("Contoh: orang yang memegang handphone") },
                        label = { Text("Prompt SAM 3") }
                    )
                    Text(
                        "Prompt Indonesia umum diterjemahkan secara lokal. Untuk istilah yang lebih khusus, gunakan Bahasa Inggris.",
                        color = NexaColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isDownloadingModel && !isSegmenting,
                            onClick = {
                                clearPromptRuntime()
                                runCatching { mamRuntimeHolder[0]?.close() }
                                mamRuntimeHolder[0] = null
                                runCatching { sam3RuntimeHolder[0]?.close() }
                                sam3RuntimeHolder[0] = null
                                selectedPromptModel = null
                                mamModeSelected = false
                                sam3ModeSelected = true
                                promptPoints.clear()
                                brushMode = false
                                photo?.let { current ->
                                    foreground = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
                                    foregroundRevision++
                                }
                                segmentationMessage = if (photo == null) {
                                    "SAM 3 dipilih. Pilih foto, masukkan prompt, lalu proses."
                                } else {
                                    "SAM 3 dipilih. Masukkan prompt teks, lalu proses fotonya."
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sam3ModeSelected) NexaColors.Surface else NexaColors.Primary
                            ),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (sam3ModeSelected) "SAM 3 terpilih" else "Pilih SAM 3") }
                        Button(
                            enabled = sam3ModelReady && photo != null && sam3PromptText.isNotBlank() &&
                                !isDownloadingModel && !isSegmenting,
                            onClick = {
                                val currentPhoto = photo ?: return@Button
                                runCatching { sam3RuntimeHolder[0]?.close() }
                                sam3RuntimeHolder[0] = null
                                sam3ModeSelected = true
                                mamModeSelected = false
                                selectedPromptModel = null
                                runCatching { mamRuntimeHolder[0]?.close() }
                                mamRuntimeHolder[0] = null
                                scope.launch {
                                    isSegmenting = true
                                    segmentationMessage = "SAM 3 memproses gambar dan prompt teks secara lokal…"
                                    try {
                                        val result = withContext(Dispatchers.IO) {
                                            val runtime = PosterSam3ModelStore.createRuntime(context)
                                            sam3RuntimeHolder[0] = runtime
                                            runtime.extractForeground(currentPhoto, sam3PromptText)
                                        }
                                        foreground = result
                                        foregroundRevision++
                                        segmentationMessage = "SAM 3 berhasil menyeleksi objek berdasarkan prompt teks."
                                    } catch (error: OutOfMemoryError) {
                                        runCatching { sam3RuntimeHolder[0]?.close() }
                                        sam3RuntimeHolder[0] = null
                                        segmentationMessage = "RAM tidak cukup untuk menjalankan SAM 3. Tutup aplikasi lain lalu coba lagi."
                                    } catch (error: Exception) {
                                        runCatching { sam3RuntimeHolder[0]?.close() }
                                        sam3RuntimeHolder[0] = null
                                        segmentationMessage = "Pemrosesan SAM 3 gagal: " + (error.message ?: "model tidak dapat dijalankan")
                                    } finally {
                                        isSegmenting = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (isSegmenting) "Memproses…" else "Potong dengan SAM 3") }
                    }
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
                                    try {
                                        if (currentPhoto != null) {
                                            modelDownloadProgress = null
                                            val reset = PosterObjectSegmenter.extractForeground(context, currentPhoto) { progress ->
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    modelDownloadProgress = progress
                                                }
                                            }
                                            foreground = reset ?: Bitmap.createBitmap(
                                                currentPhoto.width, currentPhoto.height, Bitmap.Config.ARGB_8888
                                            )
                                            segmentationMessage = if (reset != null) {
                                                "Potongan PP-MattingV1 diperbarui."
                                            } else {
                                                "PP-MattingV1 gagal memproses foto. Coba foto lain; kuas manual tetap tersedia."
                                            }
                                        }
                                    } finally {
                                        brushMode = false
                                        isSegmenting = false
                                        modelDownloadProgress = null
                                        foregroundRevision++
                                    }
                                }
                            },
                            enabled = selectedPromptModel == null && ppModelDownloaded && !isSegmenting,
                            colors = ButtonDefaults.buttonColors(containerColor = NexaColors.SurfaceHigh)
                        ) { Text("Ulangi AI") }
                    }
                    Button(
                        onClick = {
                            val currentPhoto = photo
                            val currentMask = foreground
                            val promptModel = selectedPromptModel
                            val points = promptPoints.toList()
                            val modelBeforeRefine = activePromptRuntimeModel
                            val photoBeforeRefine = encodedPromptPhoto
                            if (currentPhoto != null && currentMask != null && !isSegmenting) {
                                scope.launch {
                                    isSegmenting = true
                                    brushMode = false
                                    modelDownloadProgress = null
                                    try {
                                        if (promptModel != null && points.any { it.positive }) {
                                            val refined = withContext(Dispatchers.Default) {
                                                var runtime = promptRuntimeHolder[0]
                                                if (runtime == null || modelBeforeRefine != promptModel) {
                                                    runCatching { runtime?.close() }
                                                    runtime = PosterPromptModelStore.createRuntime(context, promptModel)
                                                    promptRuntimeHolder[0] = runtime
                                                }
                                                if (photoBeforeRefine !== currentPhoto || modelBeforeRefine != promptModel) {
                                                    runtime!!.encode(currentPhoto)
                                                }
                                                runtime!!.segment(points)
                                            }
                                            foreground = refined
                                            encodedPromptPhoto = currentPhoto
                                            activePromptRuntimeModel = promptModel
                                            segmentationMessage = "${promptModel.title} memperbarui seleksi dari semua titik koreksi."
                                        } else if (promptModel == null && ppModelDownloaded) {
                                            val refined = PosterObjectSegmenter.refineForeground(
                                                context, currentPhoto, currentMask
                                            ) { progress ->
                                                scope.launch(Dispatchers.Main.immediate) {
                                                    modelDownloadProgress = progress
                                                }
                                            }
                                            if (refined != null) {
                                                foreground = refined
                                                segmentationMessage = "Potongan disempurnakan. Area yang kurang dan berlebih sudah dievaluasi ulang."
                                            } else {
                                                segmentationMessage = "Penyempurnaan gagal. Potongan sebelumnya tetap dipertahankan."
                                            }
                                        } else {
                                            segmentationMessage = "Pilih dan unduh model pemotongan terlebih dahulu."
                                        }
                                    } finally {
                                        isSegmenting = false
                                        modelDownloadProgress = null
                                        foregroundRevision++
                                    }
                                }
                            }
                        },
                        enabled = !isSegmenting && (
                            (selectedPromptModel != null && promptPoints.any { it.positive }) ||
                                (selectedPromptModel == null && ppModelDownloaded)
                            ),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NexaColors.Primary)
                    ) {
                        Text(
                            when {
                                isSegmenting -> "Menyempurnakan potongan…"
                                selectedPromptModel != null -> "Perbarui Seleksi AI"
                                else -> "Perbaiki & Sempurnakan Potongan"
                            }
                        )
                    }
                    Text(
                        if (selectedPromptModel != null) {
                            "Setiap titik positif/negatif dikirim kembali ke model agar batas objek diperbarui berdasarkan koreksi lu."
                        } else {
                            "AI mengevaluasi ulang mask yang sekarang pada resolusi lebih tinggi. Hasil lama digabungkan dengan prediksi baru agar koreksi yang sudah ada tidak langsung dibuang."
                        },
                        color = NexaColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (selectedPromptModel != null) {
                        Text(
                            "Seleksi ${selectedPromptModel!!.title} · ${promptPoints.size} titik",
                            color = NexaColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Sentuh bagian objek untuk menambah area. Ubah ke Hapus area lalu sentuh background yang ikut terseleksi.",
                            color = NexaColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { promptAddMode = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (promptAddMode) NexaColors.Primary else NexaColors.SurfaceHigh
                                ),
                                modifier = Modifier.weight(1f)
                            ) { Text("Tambah objek") }
                            Button(
                                onClick = { promptAddMode = false },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (!promptAddMode) NexaColors.Primary else NexaColors.SurfaceHigh
                                ),
                                modifier = Modifier.weight(1f)
                            ) { Text("Hapus area") }
                            Button(
                                onClick = {
                                    promptPoints.clear()
                                    foreground = photo?.let {
                                        Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888)
                                    }
                                    foregroundRevision++
                                    segmentationMessage = "Titik seleksi direset."
                                },
                                enabled = promptPoints.isNotEmpty() && !isSegmenting,
                                colors = ButtonDefaults.buttonColors(containerColor = NexaColors.SurfaceHigh)
                            ) { Text("Reset") }
                        }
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
                    Slider(value = coverScale, onValueChange = { coverScale = it }, valueRange = 0.5f..2f)
                    Text("${(coverScale * 100).toInt()}% · 50–200%", color = NexaColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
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
