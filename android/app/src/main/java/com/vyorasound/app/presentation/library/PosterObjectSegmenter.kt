package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlin.math.min
import kotlin.math.roundToInt

internal data class PosterModelDownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,
    val isComplete: Boolean = false
) {
    val percent: Int
        get() = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
}

/**
 * PP-MattingV1 (HRNet-W18) portrait matting.
 *
 * Input: RGB NCHW float32, normalized to [-1, 1].
 * The reference pipeline caps the short side at 512px and floors each side
 * to a multiple of 32. The output alpha matte is resized to the exact original
 * photo dimensions so the editor never changes the source aspect ratio.
 */
internal object PosterObjectSegmenter {
    private const val TAG = "VyoraPPMatting"
    private const val INPUT_MAX_SHORT_SIDE = 512
    private const val REFINEMENT_MAX_SHORT_SIDE = 768
    private const val DIMENSION_MULTIPLE = 32

    private const val MODEL_FILE_NAME = "ppmatting_v1.onnx"
    private const val MODEL_URL =
        "https://github.com/yakhyo/ppmatting/releases/download/weights/ppmatting_v1.onnx"
    private const val MODEL_SIZE_BYTES = 98_335_400L
    private const val MODEL_SHA256 =
        "24639937f579f1cc06d3b1206c5305f8bb93db6951de30da475f880d72e0a4f4"

    fun isModelDownloaded(context: Context): Boolean {
        val directory = File(context.applicationContext.filesDir, "poster-models")
        val candidates = directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith("ppmatting_v1") && it.name.endsWith(".onnx") }
            .orEmpty()
        return candidates.any { candidate ->
            isVerifiedCache(candidate, File(candidate.parentFile, candidate.name + ".verified"))
        }
    }

    suspend fun downloadModel(
        context: Context,
        onDownloadProgress: (PosterModelDownloadProgress) -> Unit = {}
    ): Boolean = try {
        withContext(Dispatchers.IO) {
            ensureModel(context.applicationContext, onDownloadProgress)
        }
        true
    } catch (error: Exception) {
        Log.e(TAG, "Unduhan PP-MattingV1 gagal", error)
        false
    }

    suspend fun extractForeground(
        context: Context,
        bitmap: Bitmap,
        onDownloadProgress: (PosterModelDownloadProgress) -> Unit = {}
    ): Bitmap? = try {
        val model = withContext(Dispatchers.IO) {
            ensureModel(context.applicationContext, onDownloadProgress)
        }
        withContext(Dispatchers.Default) {
            runModel(model, bitmap)
        }
    } catch (error: OutOfMemoryError) {
        Log.e(TAG, "Memori tidak cukup untuk menjalankan PP-MattingV1", error)
        null
    } catch (error: Exception) {
        Log.e(TAG, "PP-MattingV1 gagal dijalankan", error)
        null
    }

    suspend fun refineForeground(
        context: Context,
        bitmap: Bitmap,
        currentForeground: Bitmap,
        onDownloadProgress: (PosterModelDownloadProgress) -> Unit = {}
    ): Bitmap? = try {
        val model = withContext(Dispatchers.IO) {
            ensureModel(context.applicationContext, onDownloadProgress)
        }
        withContext(Dispatchers.Default) {
            // Re-evaluate at a higher input resolution, then reconcile with the current mask.
            // The existing cutout is never discarded: uncertain edges retain more of its alpha,
            // while confident model predictions are allowed to correct missing/excess regions.
            val refreshed = runModel(model, bitmap, REFINEMENT_MAX_SHORT_SIDE)
            try {
                mergeRefinedAlpha(bitmap, currentForeground, refreshed)
            } finally {
                if (!refreshed.isRecycled) refreshed.recycle()
            }
        }
    } catch (error: OutOfMemoryError) {
        Log.e(TAG, "Memori tidak cukup untuk menyempurnakan potongan", error)
        null
    } catch (error: Exception) {
        Log.e(TAG, "Penyempurnaan PP-MattingV1 gagal", error)
        null
    }

    private fun mergeRefinedAlpha(
        source: Bitmap,
        previous: Bitmap,
        refreshed: Bitmap
    ): Bitmap {
        require(previous.width == source.width && previous.height == source.height)
        require(refreshed.width == source.width && refreshed.height == source.height)
        val count = source.width * source.height
        val sourcePixels = IntArray(count)
        val previousPixels = IntArray(count)
        val refreshedPixels = IntArray(count)
        val output = IntArray(count)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        previous.getPixels(previousPixels, 0, source.width, 0, 0, source.width, source.height)
        refreshed.getPixels(refreshedPixels, 0, source.width, 0, 0, source.width, source.height)
        for (i in 0 until count) {
            val oldAlpha = (previousPixels[i] ushr 24) and 0xFF
            val modelAlpha = (refreshedPixels[i] ushr 24) and 0xFF
            val confidence = kotlin.math.abs(modelAlpha - 127.5f) / 127.5f
            val modelWeight = 0.30f + 0.50f * confidence
            val mergedAlpha = (oldAlpha * (1f - modelWeight) + modelAlpha * modelWeight)
                .roundToInt().coerceIn(0, 255)
            output[i] = (sourcePixels[i] and 0x00FFFFFF) or (mergedAlpha shl 24)
        }
        return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, source.width, 0, 0, source.width, source.height)
        }
    }

    private fun ensureModel(
        context: Context,
        onProgress: (PosterModelDownloadProgress) -> Unit
    ): File {
        val directory = File(context.filesDir, "poster-models")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Tidak bisa membuat folder model poster")
        }

        // Reuse any verified PP-MattingV1 version already on this device.
        // Never remove or overwrite an existing model file: an invalid/old cache is
        // left untouched and a fresh version is stored under a new filename.
        val existingModels = directory.listFiles()
            ?.filter { it.isFile && it.name.startsWith("ppmatting_v1") && it.name.endsWith(".onnx") }
            .orEmpty()
        existingModels.forEach { candidate ->
            val candidateMarker = File(candidate.parentFile, candidate.name + ".verified")
            if (isVerifiedCache(candidate, candidateMarker)) return candidate
        }

        var version = 1
        var model = File(directory, MODEL_FILE_NAME)
        var marker = File(directory, MODEL_FILE_NAME + ".verified")
        while (model.exists() || marker.exists()) {
            version++
            model = File(directory, "ppmatting_v1-v$version.onnx")
            marker = File(directory, model.name + ".verified")
        }

        val temporary = File(directory, model.name + ".part")
        val markerTemporary = File(directory, model.name + ".verified.part")
        temporary.delete()
        markerTemporary.delete()

        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 25_000
            readTimeout = 180_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Vyora-Poster/3.0")
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("Accept-Encoding", "identity")
        }

        var completed = false
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException(
                    "Unduhan PP-MattingV1 gagal (HTTP " + connection.responseCode + ")"
                )
            }

            val responseLength = connection.contentLengthLong
            if (responseLength > 0L && responseLength != MODEL_SIZE_BYTES) {
                throw IllegalStateException("Ukuran model PP-MattingV1 tidak sesuai dengan rilis resmi")
            }

            val progressTotal = if (responseLength > 0L) responseLength else MODEL_SIZE_BYTES
            safelyReport(onProgress, PosterModelDownloadProgress(0L, progressTotal, 0L))

            var downloaded = 0L
            var lastReportedBytes = 0L
            var lastReportedAt = SystemClock.elapsedRealtime()
            val downloadStartedAt = lastReportedAt

            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        downloaded += count
                        if (downloaded > MODEL_SIZE_BYTES) {
                            throw IllegalStateException("File model PP-MattingV1 melebihi ukuran rilis resmi")
                        }
                        output.write(buffer, 0, count)

                        val now = SystemClock.elapsedRealtime()
                        val interval = now - lastReportedAt
                        if (interval >= 250L) {
                            val speed = ((downloaded - lastReportedBytes) * 1_000L / interval)
                                .coerceAtLeast(0L)
                            safelyReport(
                                onProgress,
                                PosterModelDownloadProgress(downloaded, progressTotal, speed)
                            )
                            lastReportedBytes = downloaded
                            lastReportedAt = now
                        }
                    }
                }
            }

            if (downloaded != MODEL_SIZE_BYTES) {
                throw IllegalStateException(
                    "Unduhan model tidak lengkap (" + downloaded + " dari " +
                        MODEL_SIZE_BYTES + " byte)"
                )
            }

            val elapsed = (SystemClock.elapsedRealtime() - downloadStartedAt).coerceAtLeast(1L)
            val finalSpeed = downloaded * 1_000L / elapsed
            safelyReport(
                onProgress,
                PosterModelDownloadProgress(downloaded, progressTotal, finalSpeed, isComplete = true)
            )

            val actualSha256 = sha256(temporary)
            if (!actualSha256.equals(MODEL_SHA256, ignoreCase = true)) {
                throw IllegalStateException("Verifikasi SHA-256 PP-MattingV1 gagal")
            }

            if (!temporary.renameTo(model)) {
                temporary.copyTo(model, overwrite = true)
                temporary.delete()
            }
            markerTemporary.writeText(MODEL_SHA256)
            if (!markerTemporary.renameTo(marker)) {
                markerTemporary.copyTo(marker, overwrite = true)
                markerTemporary.delete()
            }
            if (!isVerifiedCache(model, marker)) {
                model.delete()
                marker.delete()
                throw IllegalStateException("Cache PP-MattingV1 gagal diverifikasi")
            }

            completed = true
            return model
        } finally {
            connection.disconnect()
            if (!completed) {
                temporary.delete()
                markerTemporary.delete()
            }
        }
    }

    private fun safelyReport(
        callback: (PosterModelDownloadProgress) -> Unit,
        progress: PosterModelDownloadProgress
    ) {
        runCatching { callback(progress) }
    }

    private fun isVerifiedCache(model: File, marker: File): Boolean {
        if (!model.isFile || model.length() != MODEL_SIZE_BYTES) return false
        val recordedHash = runCatching { marker.readText().trim() }.getOrNull() ?: return false
        return recordedHash.equals(MODEL_SHA256, ignoreCase = true)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private data class PreparedInput(
        val bitmap: Bitmap,
        val width: Int,
        val height: Int
    )

    private fun prepareInput(source: Bitmap, maxShortSide: Int = INPUT_MAX_SHORT_SIDE): PreparedInput {
        val originalWidth = source.width
        val originalHeight = source.height
        if (originalWidth < DIMENSION_MULTIPLE || originalHeight < DIMENSION_MULTIPLE) {
            throw IllegalArgumentException("Foto minimal berukuran 32 × 32 piksel")
        }

        val shortSide = min(originalWidth, originalHeight)
        val scale = if (shortSide > maxShortSide) {
            maxShortSide.toFloat() / shortSide.toFloat()
        } else {
            1f
        }

        val scaledWidth = (originalWidth * scale).roundToInt().coerceAtLeast(DIMENSION_MULTIPLE)
        val scaledHeight = (originalHeight * scale).roundToInt().coerceAtLeast(DIMENSION_MULTIPLE)
        val inputWidth = ((scaledWidth / DIMENSION_MULTIPLE) * DIMENSION_MULTIPLE)
            .coerceAtLeast(DIMENSION_MULTIPLE)
        val inputHeight = ((scaledHeight / DIMENSION_MULTIPLE) * DIMENSION_MULTIPLE)
            .coerceAtLeast(DIMENSION_MULTIPLE)

        val resized = Bitmap.createScaledBitmap(source, inputWidth, inputHeight, true)
        return PreparedInput(resized, inputWidth, inputHeight)
    }

    private fun runModel(
        model: File,
        source: Bitmap,
        maxShortSide: Int = INPUT_MAX_SHORT_SIDE
    ): Bitmap {
        val prepared = prepareInput(source, maxShortSide)
        val pixelCount = prepared.width * prepared.height
        val pixels = try {
            IntArray(pixelCount).also {
                prepared.bitmap.getPixels(
                    it, 0, prepared.width, 0, 0, prepared.width, prepared.height
                )
            }
        } finally {
            if (prepared.bitmap !== source && !prepared.bitmap.isRecycled) {
                prepared.bitmap.recycle()
            }
        }

        val input = ByteBuffer.allocateDirect(3 * pixelCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        // PP-MattingV1 expects RGB channel order and (pixel / 127.5) - 1 normalization.
        for (channel in 0..2) {
            for (pixel in pixels) {
                val component = when (channel) {
                    0 -> (pixel ushr 16) and 0xFF
                    1 -> (pixel ushr 8) and 0xFF
                    else -> pixel and 0xFF
                }
                input.put((component / 127.5f) - 1f)
            }
        }
        input.rewind()

        val environment = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        val session = try {
            // CPU is the compatibility baseline for this dynamic-shape HRNet model.
            // This avoids failures on devices whose NNAPI driver cannot claim its operators.
            environment.createSession(model.absolutePath, options)
        } finally {
            options.close()
        }

        val matte = try {
            val inputTensor = OnnxTensor.createTensor(
                environment,
                input,
                longArrayOf(1L, 3L, prepared.height.toLong(), prepared.width.toLong())
            )
            try {
                session.run(mapOf(session.inputNames.first() to inputTensor)).use { result ->
                    val outputTensor = result.get(0) as? OnnxTensor
                        ?: throw IllegalStateException("PP-MattingV1 mengembalikan output yang tidak valid")
                    val output = outputTensor.floatBuffer
                    output.rewind()
                    if (output.remaining() < pixelCount) {
                        throw IllegalStateException("Output alpha matte PP-MattingV1 tidak lengkap")
                    }
                    FloatArray(pixelCount).also { output.get(it) }
                }
            } finally {
                inputTensor.close()
            }
        } finally {
            session.close()
        }

        val foreground = applyMatte(source, matte, prepared.width, prepared.height)

        // Keep every other downloaded model untouched.
        return foreground
    }

    private fun applyMatte(
        source: Bitmap,
        matte: FloatArray,
        matteWidth: Int,
        matteHeight: Int
    ): Bitmap {
        val width = source.width
        val height = source.height
        val sourcePixels = IntArray(width * height)
        val outputPixels = IntArray(sourcePixels.size)
        source.getPixels(sourcePixels, 0, width, 0, 0, width, height)

        fun sampleAlpha(x: Float, y: Float): Float {
            val px = x.coerceIn(0f, (matteWidth - 1).toFloat())
            val py = y.coerceIn(0f, (matteHeight - 1).toFloat())
            val x0 = px.toInt()
            val y0 = py.toInt()
            val x1 = (x0 + 1).coerceAtMost(matteWidth - 1)
            val y1 = (y0 + 1).coerceAtMost(matteHeight - 1)
            val fx = px - x0
            val fy = py - y0
            val a = matte[y0 * matteWidth + x0]
            val b = matte[y0 * matteWidth + x1]
            val c = matte[y1 * matteWidth + x0]
            val d = matte[y1 * matteWidth + x1]
            val top = a + (b - a) * fx
            val bottom = c + (d - c) * fx
            return (top + (bottom - top) * fy).takeIf { it.isFinite() }
                ?.coerceIn(0f, 1f) ?: 0f
        }

        for (y in 0 until height) {
            val modelY = ((y + 0.5f) * matteHeight / height) - 0.5f
            for (x in 0 until width) {
                val modelX = ((x + 0.5f) * matteWidth / width) - 0.5f
                val alpha = (sampleAlpha(modelX, modelY) * 255f).roundToInt().coerceIn(0, 255)
                val index = y * width + x
                outputPixels[index] = (sourcePixels[index] and 0x00FFFFFF) or (alpha shl 24)
            }
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(outputPixels, 0, width, 0, 0, width, height)
        }
    }
}
