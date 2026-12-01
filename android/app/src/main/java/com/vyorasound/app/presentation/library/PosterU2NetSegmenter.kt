package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * U²-Net general salient-object segmentation.
 * ONNX contract: input.1 [1,3,320,320], composite output 1959 [1,320,320].
 * Download is on demand; inference is fully offline after installation.
 */
internal object PosterU2NetSegmenter {
    private const val FILE_NAME = "u2net-onnx-fp32.onnx"
    private const val MODEL_URL =
        "https://huggingface.co/BritishWerewolf/U-2-Net/resolve/main/onnx/model.onnx"
    private const val MODEL_BYTES = 175_997_641L
    private const val MODEL_SHA256 =
        "8d10d2f3bb75ae3b6d527c77944fc5e7dcd94b29809d47a739a7a728a912b491"
    private const val INPUT_SIZE = 320

    private fun modelFile(context: Context) =
        File(context.applicationContext.filesDir, "poster-models/$FILE_NAME")

    fun isModelDownloaded(context: Context): Boolean {
        val file = modelFile(context)
        val marker = File(file.parentFile, "$FILE_NAME.sha256")
        return file.isFile && file.length() == MODEL_BYTES &&
            runCatching { marker.readText().trim().equals(MODEL_SHA256, true) }.getOrDefault(false)
    }

    suspend fun downloadModel(
        context: Context,
        onProgress: (PosterModelDownloadProgress) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val destination = modelFile(context)
        val directory = destination.parentFile ?: return@withContext false
        if (!directory.exists() && !directory.mkdirs()) return@withContext false
        if (isModelDownloaded(context)) return@withContext true

        val temporary = File(directory, "$FILE_NAME.part")
        val marker = File(directory, "$FILE_NAME.sha256")
        val markerTemporary = File(directory, "$FILE_NAME.sha256.part")
        temporary.delete()
        markerTemporary.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 25_000
            readTimeout = 240_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Vyora-Poster/5.0")
            setRequestProperty("Accept-Encoding", "identity")
        }
        var complete = false
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Unduhan U²-Net gagal (HTTP ${connection.responseCode})")
            }
            val responseLength = connection.contentLengthLong
            if (responseLength > 0L && responseLength != MODEL_BYTES) {
                throw IllegalStateException("Ukuran file U²-Net tidak sesuai")
            }

            var downloaded = 0L
            var lastBytes = 0L
            var lastAt = SystemClock.elapsedRealtime()
            val startedAt = lastAt
            val digest = MessageDigest.getInstance("SHA-256")
            runCatching { onProgress(PosterModelDownloadProgress(0L, MODEL_BYTES, 0L)) }
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        downloaded += count
                        if (downloaded > MODEL_BYTES) {
                            throw IllegalStateException("File U²-Net melebihi ukuran resmi")
                        }
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastAt >= 250L) {
                            val speed = (downloaded - lastBytes) * 1_000L /
                                (now - lastAt).coerceAtLeast(1L)
                            runCatching {
                                onProgress(PosterModelDownloadProgress(downloaded, MODEL_BYTES, speed))
                            }
                            lastBytes = downloaded
                            lastAt = now
                        }
                    }
                }
            }

            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (downloaded != MODEL_BYTES || !actualHash.equals(MODEL_SHA256, true)) {
                throw IllegalStateException("Unduhan U²-Net tidak lengkap atau SHA-256 tidak cocok")
            }
            if (!temporary.renameTo(destination)) {
                temporary.copyTo(destination, overwrite = true)
                temporary.delete()
            }
            markerTemporary.writeText(MODEL_SHA256)
            if (!markerTemporary.renameTo(marker)) {
                markerTemporary.copyTo(marker, overwrite = true)
                markerTemporary.delete()
            }
            complete = isModelDownloaded(context)
            if (!complete) throw IllegalStateException("Model U²-Net gagal diverifikasi setelah disimpan")

            val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L)
            runCatching {
                onProgress(
                    PosterModelDownloadProgress(
                        downloaded, MODEL_BYTES, downloaded * 1_000L / elapsed, isComplete = true
                    )
                )
            }
            true
        } finally {
            connection.disconnect()
            if (!complete) {
                temporary.delete()
                markerTemporary.delete()
            }
        }
    }

    suspend fun extractForeground(context: Context, source: Bitmap): Bitmap =
        withContext(Dispatchers.Default) {
            check(isModelDownloaded(context)) { "Unduh U²-Net terlebih dahulu" }
            runModel(modelFile(context), source)
        }

    private fun runModel(model: File, source: Bitmap): Bitmap {
        val scale = min(INPUT_SIZE.toFloat() / source.width, INPUT_SIZE.toFloat() / source.height)
        val resizedWidth = (source.width * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val resizedHeight = (source.height * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val offsetX = (INPUT_SIZE - resizedWidth) / 2
        val offsetY = (INPUT_SIZE - resizedHeight) / 2
        val resized = Bitmap.createScaledBitmap(source, resizedWidth, resizedHeight, true)
        val inputBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        try {
            Canvas(inputBitmap).apply {
                drawColor(Color.BLACK)
                drawBitmap(resized, offsetX.toFloat(), offsetY.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
            }
        } finally {
            if (resized !== source && !resized.isRecycled) resized.recycle()
        }

        val plane = INPUT_SIZE * INPUT_SIZE
        val pixels = IntArray(plane)
        inputBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        inputBitmap.recycle()

        val input = ByteBuffer.allocateDirect(3 * plane * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        val means = floatArrayOf(0.485f, 0.456f, 0.406f)
        val stds = floatArrayOf(0.229f, 0.224f, 0.225f)
        for (channel in 0..2) {
            for (pixel in pixels) {
                val component = when (channel) {
                    0 -> (pixel ushr 16) and 255
                    1 -> (pixel ushr 8) and 255
                    else -> pixel and 255
                }
                val normalized = (component / 255f - means[channel]) / stds[channel]
                input.put(normalized)
            }
        }
        input.rewind()

        val environment = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        val session = try {
            environment.createSession(model.absolutePath, options)
        } finally {
            options.close()
        }

        val prediction = try {
            val tensor = OnnxTensor.createTensor(
                environment,
                input,
                longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            )
            try {
                session.run(mapOf("input.1" to tensor)).use { result ->
                    val output = result.get(0) as? OnnxTensor
                        ?: throw IllegalStateException("Output U²-Net tidak valid")
                    val buffer = output.floatBuffer
                    buffer.rewind()
                    require(buffer.remaining() >= plane) { "Output mask U²-Net tidak lengkap" }
                    FloatArray(plane).also { buffer.get(it) }
                }
            } finally {
                tensor.close()
            }
        } finally {
            session.close()
        }

        var minValue = Float.POSITIVE_INFINITY
        var maxValue = Float.NEGATIVE_INFINITY
        for (value in prediction) {
            if (value.isFinite()) {
                minValue = min(minValue, value)
                maxValue = max(maxValue, value)
            }
        }
        require(minValue.isFinite() && maxValue.isFinite()) { "Prediksi U²-Net tidak valid" }
        val range = (maxValue - minValue).coerceAtLeast(1e-6f)
        val maskPixels = IntArray(plane)
        for (index in prediction.indices) {
            val normalized = ((prediction[index] - minValue) / range).coerceIn(0f, 1f)
            val alpha = (normalized * 255f).roundToInt()
            maskPixels[index] = (alpha shl 24) or 0x00FFFFFF
        }

        val fullMask = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        fullMask.setPixels(maskPixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val croppedMask = Bitmap.createBitmap(fullMask, offsetX, offsetY, resizedWidth, resizedHeight)
        fullMask.recycle()
        val scaledMask = Bitmap.createScaledBitmap(croppedMask, source.width, source.height, true)
        croppedMask.recycle()

        val pixelCount = source.width * source.height
        val sourcePixels = IntArray(pixelCount)
        val alphaPixels = IntArray(pixelCount)
        val outputPixels = IntArray(pixelCount)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        scaledMask.getPixels(alphaPixels, 0, source.width, 0, 0, source.width, source.height)
        scaledMask.recycle()
        for (index in 0 until pixelCount) {
            val alpha = (alphaPixels[index] ushr 24) and 255
            outputPixels[index] = (sourcePixels[index] and 0x00FFFFFF) or (alpha shl 24)
        }
        prediction.fill(0f)
        return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(outputPixels, 0, source.width, 0, 0, source.width, source.height)
        }
    }
}
