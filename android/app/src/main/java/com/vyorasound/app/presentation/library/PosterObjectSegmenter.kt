package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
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

/**
 * U²-NetP salient-object segmentation: identifies the main visual subject from image context.
 * Apache-2.0 model, pinned ONNX mirror, downloaded once and SHA-256 verified before inference.
 */
internal object PosterObjectSegmenter {
    private const val MODEL_SIZE = 4_574_861L
    private const val MODEL_SHA256 = "309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8"
    private const val MODEL_URL = "https://huggingface.co/edgetools/u2netp/resolve/25dee37/u2netp.onnx"
    private const val INPUT_SIZE = 320

    suspend fun extractForeground(context: Context, bitmap: Bitmap): Bitmap? = try {
        withContext(Dispatchers.IO) {
            runModel(ensureModel(context.applicationContext), bitmap)
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun ensureModel(context: Context): File {
        val directory = File(context.filesDir, "poster-models")
        if (!directory.exists() && !directory.mkdirs()) throw IllegalStateException("Cannot create model directory")
        val model = File(directory, "u2netp.onnx")
        if (model.exists() && model.length() == MODEL_SIZE && sha256(model) == MODEL_SHA256) return model
        val temporary = File(directory, "u2netp.onnx.part")
        if (temporary.exists()) temporary.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 25_000; instanceFollowRedirects = true
            requestMethod = "GET"; setRequestProperty("User-Agent", "Vyora-Poster/1.0")
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) throw IllegalStateException("Model HTTP " + connection.responseCode)
            val advertised = connection.contentLengthLong
            if (advertised > 0 && advertised != MODEL_SIZE) throw IllegalStateException("Unexpected model size")
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MODEL_SIZE) throw IllegalStateException("Model is too large")
                        output.write(buffer, 0, count)
                    }
                    if (total != MODEL_SIZE) throw IllegalStateException("Incomplete model download")
                }
            }
        } finally {
            connection.disconnect()
        }
        if (sha256(temporary) != MODEL_SHA256) {
            temporary.delete()
            throw IllegalStateException("Model SHA-256 verification failed")
        }
        if (model.exists()) model.delete()
        if (!temporary.renameTo(model)) {
            temporary.copyTo(model, overwrite = true)
            temporary.delete()
        }
        return model
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun runModel(model: File, source: Bitmap): Bitmap {
        // Preserve the source aspect ratio; padding prevents the model from seeing a distorted body/object.
        val scale = min(
            INPUT_SIZE.toFloat() / source.width.coerceAtLeast(1),
            INPUT_SIZE.toFloat() / source.height.coerceAtLeast(1)
        )
        val resizedWidth = (source.width * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val resizedHeight = (source.height * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val offsetX = (INPUT_SIZE - resizedWidth) / 2
        val offsetY = (INPUT_SIZE - resizedHeight) / 2
        val resized = Bitmap.createScaledBitmap(source, resizedWidth, resizedHeight, true)
        val inputBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        Canvas(inputBitmap).apply {
            drawColor(Color.rgb(127, 127, 127))
            drawBitmap(resized, offsetX.toFloat(), offsetY.toFloat(),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        if (resized !== source && !resized.isRecycled) resized.recycle()

        val input = ByteBuffer.allocateDirect(3 * INPUT_SIZE * INPUT_SIZE * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        inputBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        inputBitmap.recycle()
        val means = floatArrayOf(0.485f, 0.456f, 0.406f)
        val deviations = floatArrayOf(0.229f, 0.224f, 0.225f)
        for (channel in 0..2) for (index in pixels.indices) {
            val color = pixels[index]
            val component = when (channel) {
                0 -> Color.red(color)
                1 -> Color.green(color)
                else -> Color.blue(color)
            } / 255f
            input.put((component - means[channel]) / deviations[channel])
        }
        input.rewind()

        val environment = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        val session = try { environment.createSession(model.absolutePath, options) }
            finally { options.close() }
        try {
            val tensor = OnnxTensor.createTensor(
                environment, input, longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            )
            val mask = try {
                session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                    val values = FloatArray(INPUT_SIZE * INPUT_SIZE)
                    val out = (result.get(0) as OnnxTensor).getFloatBuffer()
                    out.rewind()
                    if (out.remaining() < values.size) throw IllegalStateException("Invalid model output tensor")
                    out.get(values)
                    values
                }
            } finally {
                tensor.close()
            }
            return makeForeground(source, mask, resizedWidth, resizedHeight, offsetX, offsetY)
        } finally {
            session.close()
        }
    }

    private fun makeForeground(
        source: Bitmap,
        raw: FloatArray,
        resizedWidth: Int,
        resizedHeight: Int,
        offsetX: Int,
        offsetY: Int
    ): Bitmap {
        var low = Float.POSITIVE_INFINITY
        var high = Float.NEGATIVE_INFINITY
        raw.forEach { value ->
            if (value.isFinite()) {
                low = min(low, value)
                high = max(high, value)
            }
        }
        if (!low.isFinite() || !high.isFinite() || high - low < 0.00001f) {
            throw IllegalStateException("Empty object mask")
        }
        val width = source.width
        val height = source.height
        val sourcePixels = IntArray(width * height)
        source.getPixels(sourcePixels, 0, width, 0, 0, width, height)
        val outputPixels = IntArray(sourcePixels.size)

        fun normalized(value: Float): Float =
            if (!value.isFinite()) 0f else ((value - low) / (high - low)).coerceIn(0f, 1f)
        fun sample(x: Float, y: Float): Float {
            val px = x.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val py = y.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val x0 = px.toInt()
            val y0 = py.toInt()
            val x1 = (x0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val y1 = (y0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val fx = px - x0
            val fy = py - y0
            val a = normalized(raw[y0 * INPUT_SIZE + x0])
            val b = normalized(raw[y0 * INPUT_SIZE + x1])
            val c = normalized(raw[y1 * INPUT_SIZE + x0])
            val d = normalized(raw[y1 * INPUT_SIZE + x1])
            val top = a + (b - a) * fx
            val bottom = c + (d - c) * fx
            return top + (bottom - top) * fy
        }

        // Map the matte coordinates back through the non-padded letterbox window.
        val scaleX = resizedWidth.toFloat() / width.coerceAtLeast(1)
        val scaleY = resizedHeight.toFloat() / height.coerceAtLeast(1)
        for (y in 0 until height) {
            val my = offsetY + (y + 0.5f) * scaleY - 0.5f
            for (x in 0 until width) {
                val mx = offsetX + (x + 0.5f) * scaleX - 0.5f
                val confidence = sample(mx, my)
                val t = ((confidence - 0.11f) / 0.76f).coerceIn(0f, 1f)
                val alpha = (t * t * (3f - 2f * t) * 255f).toInt().coerceIn(0, 255)
                outputPixels[y * width + x] =
                    (sourcePixels[y * width + x] and 0x00FFFFFF) or (alpha shl 24)
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(outputPixels, 0, width, 0, 0, width, height)
        }
    }
}

    private fun makeForeground(source: Bitmap, raw: FloatArray): Bitmap {
        var low = Float.POSITIVE_INFINITY
        var high = Float.NEGATIVE_INFINITY
        raw.forEach { value ->
            if (value.isFinite()) {
                low = min(low, value)
                high = max(high, value)
            }
        }
        if (!low.isFinite() || !high.isFinite() || high - low < 0.00001f) {
            throw IllegalStateException("Empty object mask")
        }
        val width = source.width
        val height = source.height
        val sourcePixels = IntArray(width * height)
        source.getPixels(sourcePixels, 0, width, 0, 0, width, height)
        val output = IntArray(sourcePixels.size)

        fun normalized(value: Float): Float =
            if (!value.isFinite()) 0f else ((value - low) / (high - low)).coerceIn(0f, 1f)
        fun sample(x: Float, y: Float): Float {
            val px = x.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val py = y.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val x0 = px.toInt()
            val y0 = py.toInt()
            val x1 = (x0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val y1 = (y0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val fx = px - x0
            val fy = py - y0
            val a = normalized(raw[y0 * INPUT_SIZE + x0])
            val b = normalized(raw[y0 * INPUT_SIZE + x1])
            val c = normalized(raw[y1 * INPUT_SIZE + x0])
            val d = normalized(raw[y1 * INPUT_SIZE + x1])
            val top = a + (b - a) * fx
            val bottom = c + (d - c) * fx
            return top + (bottom - top) * fy
        }

        for (y in 0 until height) {
            val my = (y + 0.5f) * INPUT_SIZE / height - 0.5f
            for (x in 0 until width) {
                val mx = (x + 0.5f) * INPUT_SIZE / width - 0.5f
                val confidence = sample(mx, my).coerceIn(0f, 1f)
                val t = ((confidence - 0.09f) / 0.78f).coerceIn(0f, 1f)
                val alpha = (t * t * (3f - 2f * t) * 255f).toInt().coerceIn(0, 255)
                output[y * width + x] = (sourcePixels[y * width + x] and 0x00FFFFFF) or (alpha shl 24)
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, width, 0, 0, width, height)
        }
    }
}
