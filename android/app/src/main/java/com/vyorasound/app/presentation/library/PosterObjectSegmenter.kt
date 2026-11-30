package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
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
import kotlin.math.roundToInt

/**
 * MODNet photographic portrait matting.
 *
 * The pinned FP16 ONNX export stays below 15 MB and exposes float32 RGB input
 * and float32 alpha output. The output is used as a soft alpha matte directly;
 * it is deliberately not min/max-normalized.
 */
internal object PosterObjectSegmenter {
    private const val INPUT_SIZE = 512
    private const val MAX_MODEL_BYTES = 15L * 1024L * 1024L
    private const val MODEL_SHA256 = "25f165da9bfd30830a575f1f0490f1acd995975cb349bc02f3d79332e1fe5cf6"
    private const val MODEL_URL =
        "https://huggingface.co/Xenova/modnet/resolve/fa2fa546052fba4c08921230a26cc69a333fca12/onnx/model_fp16.onnx"

    suspend fun extractForeground(context: Context, bitmap: Bitmap): Bitmap? = try {
        val model = withContext(Dispatchers.IO) {
            ensureModel(context.applicationContext)
        }
        withContext(Dispatchers.Default) {
            runModel(model, bitmap)
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun ensureModel(context: Context): File {
        val directory = File(context.filesDir, "poster-models")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Cannot create MODNet model directory")
        }

        val model = File(directory, "modnet-fp16.onnx")
        if (model.exists() && model.length() in 1..MAX_MODEL_BYTES && sha256(model) == MODEL_SHA256) {
            File(directory, "u2netp.onnx").delete()
            return model
        }

        val temporary = File(directory, "modnet-fp16.onnx.part")
        temporary.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Vyora-Poster/1.0")
        }

        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("MODNet download HTTP " + connection.responseCode)
            }
            if (connection.contentLengthLong > MAX_MODEL_BYTES) {
                throw IllegalStateException("MODNet model exceeds the 15 MB limit")
            }
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_MODEL_BYTES) {
                            throw IllegalStateException("MODNet model exceeds the 15 MB limit")
                        }
                        output.write(buffer, 0, count)
                    }
                    if (total <= 0L) throw IllegalStateException("Empty MODNet model")
                }
            }
        } finally {
            connection.disconnect()
        }

        if (sha256(temporary) != MODEL_SHA256) {
            temporary.delete()
            throw IllegalStateException("MODNet SHA-256 verification failed")
        }

        if (model.exists()) model.delete()
        if (!temporary.renameTo(model)) {
            temporary.copyTo(model, overwrite = true)
            temporary.delete()
        }

        // Remove the obsolete U²-NetP cache only after MODNet is verified.
        File(directory, "u2netp.onnx").delete()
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
        // MODNet's photographic checkpoint expects a 512x512 RGB tensor normalized to [-1, 1].
        val resized = Bitmap.createScaledBitmap(source, INPUT_SIZE, INPUT_SIZE, true)
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        resized.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (resized !== source && !resized.isRecycled) resized.recycle()

        val input = ByteBuffer.allocateDirect(3 * INPUT_SIZE * INPUT_SIZE * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        for (channel in 0..2) {
            for (pixel in pixels) {
                val component = when (channel) {
                    0 -> (pixel ushr 16) and 0xFF
                    1 -> (pixel ushr 8) and 0xFF
                    else -> pixel and 0xFF
                }
                input.put(component / 127.5f - 1f)
            }
        }
        input.rewind()

        val environment = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        val session = try {
            environment.createSession(model.absolutePath, options)
        } finally {
            options.close()
        }

        val matte = try {
            val tensor = OnnxTensor.createTensor(
                environment,
                input,
                longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            )
            try {
                session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                    val outputTensor = result.get(0) as? OnnxTensor
                        ?: throw IllegalStateException("MODNet returned an invalid output")
                    val output = outputTensor.getFloatBuffer()
                    output.rewind()
                    if (output.remaining() < INPUT_SIZE * INPUT_SIZE) {
                        throw IllegalStateException("MODNet returned an incomplete alpha matte")
                    }
                    FloatArray(INPUT_SIZE * INPUT_SIZE).also { output.get(it) }
                }
            } finally {
                tensor.close()
            }
        } finally {
            session.close()
        }

        return applyMatte(source, matte)
    }

    private fun applyMatte(source: Bitmap, matte: FloatArray): Bitmap {
        val width = source.width
        val height = source.height
        val sourcePixels = IntArray(width * height)
        val outputPixels = IntArray(sourcePixels.size)
        source.getPixels(sourcePixels, 0, width, 0, 0, width, height)

        fun sample(x: Float, y: Float): Float {
            val px = x.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val py = y.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val x0 = px.toInt()
            val y0 = py.toInt()
            val x1 = (x0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val y1 = (y0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val fx = px - x0
            val fy = py - y0
            val a = matte[y0 * INPUT_SIZE + x0].coerceIn(0f, 1f)
            val b = matte[y0 * INPUT_SIZE + x1].coerceIn(0f, 1f)
            val c = matte[y1 * INPUT_SIZE + x0].coerceIn(0f, 1f)
            val d = matte[y1 * INPUT_SIZE + x1].coerceIn(0f, 1f)
            val top = a + (b - a) * fx
            val bottom = c + (d - c) * fx
            return top + (bottom - top) * fy
        }

        // Preserve MODNet's predicted soft alpha values; never stretch them with min/max.
        for (y in 0 until height) {
            val my = ((y + 0.5f) * INPUT_SIZE / height) - 0.5f
            for (x in 0 until width) {
                val mx = ((x + 0.5f) * INPUT_SIZE / width) - 0.5f
                val alpha = (sample(mx, my) * 255f).roundToInt().coerceIn(0, 255)
                val index = y * width + x
                outputPixels[index] = (sourcePixels[index] and 0x00FFFFFF) or (alpha shl 24)
            }
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(outputPixels, 0, width, 0, 0, width, height)
        }
    }
}
