package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.EnumSet
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Portrait alpha matting using ZhengPeng7's BiRefNet_lite-matting checkpoint.
 *
 * The 768px ONNX export uses FP16 weights with float32 input/output. NNAPI is
 * enabled with FP16 support; ONNX Runtime's CPU provider remains the fallback
 * for operators the device's NNAPI driver cannot claim.
 *
 * Preprocessing keeps the source aspect ratio and pads with ImageNet-mean RGB,
 * which becomes zero after normalization. The padding is removed when sampling
 * the predicted logits back onto the original source dimensions.
 */
internal object PosterObjectSegmenter {
    private const val TAG = "VyoraBiRefNet"
    private const val INPUT_SIZE = 768
    private const val MIN_MODEL_BYTES = 40L * 1024L * 1024L
    private const val MAX_MODEL_BYTES = 180L * 1024L * 1024L

    private const val MODEL_FILE_NAME = "birefnet-lite-matting-768-fp16.onnx"
    private const val MODEL_URL =
        "https://huggingface.co/FixedSeed/lattice-vision/resolve/main/birefnet-lite-matting-768-fp16.onnx"

    private val imageNetMean = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val imageNetStd = floatArrayOf(0.229f, 0.224f, 0.225f)

    suspend fun extractForeground(context: Context, bitmap: Bitmap): Bitmap? = try {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            throw IllegalStateException("BiRefNet FP16 membutuhkan Android 8.1 atau lebih baru")
        }
        val model = withContext(Dispatchers.IO) {
            ensureModel(context.applicationContext)
        }
        withContext(Dispatchers.Default) {
            runModel(model, bitmap)
        }
    } catch (error: OutOfMemoryError) {
        Log.e(TAG, "Memori tidak cukup untuk menjalankan BiRefNet Lite-Matting", error)
        null
    } catch (error: Exception) {
        Log.e(TAG, "BiRefNet Lite-Matting gagal dijalankan", error)
        null
    }

    private fun ensureModel(context: Context): File {
        val directory = File(context.filesDir, "poster-models")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Tidak bisa membuat folder model poster")
        }

        val model = File(directory, MODEL_FILE_NAME)
        val checksumFile = File(directory, "$MODEL_FILE_NAME.sha256")
        if (isVerifiedCache(model, checksumFile)) return model

        val temporary = File(directory, "$MODEL_FILE_NAME.part")
        val checksumTemporary = File(directory, "$MODEL_FILE_NAME.sha256.part")
        temporary.delete()
        checksumTemporary.delete()

        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 25_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Vyora-Poster/2.0")
            setRequestProperty("Accept", "application/octet-stream")
        }

        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Unduhan model gagal (HTTP ${connection.responseCode})")
            }
            val expectedLength = connection.contentLengthLong
            if (expectedLength > MAX_MODEL_BYTES) {
                throw IllegalStateException("File model melebihi batas 180 MB")
            }

            var total = 0L
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_MODEL_BYTES) {
                            throw IllegalStateException("File model melebihi batas 180 MB")
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (total < MIN_MODEL_BYTES) {
                throw IllegalStateException("File model terlalu kecil atau unduhannya tidak lengkap")
            }
            if (expectedLength > 0L && total != expectedLength) {
                throw IllegalStateException("Ukuran model tidak cocok dengan respons server")
            }
        } finally {
            connection.disconnect()
        }

        val downloadedSha256 = sha256(temporary)
        checksumTemporary.writeText(downloadedSha256)
        if (model.exists() && !model.delete()) {
            temporary.delete()
            checksumTemporary.delete()
            throw IllegalStateException("Tidak bisa mengganti cache model lama")
        }
        if (!temporary.renameTo(model)) {
            temporary.copyTo(model, overwrite = true)
            temporary.delete()
        }
        if (checksumFile.exists()) checksumFile.delete()
        if (!checksumTemporary.renameTo(checksumFile)) {
            checksumTemporary.copyTo(checksumFile, overwrite = true)
            checksumTemporary.delete()
        }
        if (!isVerifiedCache(model, checksumFile)) {
            model.delete()
            checksumFile.delete()
            throw IllegalStateException("Verifikasi integritas cache model gagal")
        }
        return model
    }

    private fun isVerifiedCache(model: File, checksumFile: File): Boolean {
        if (!model.isFile || model.length() !in MIN_MODEL_BYTES..MAX_MODEL_BYTES) return false
        if (!checksumFile.isFile) return false
        val expected = runCatching { checksumFile.readText().trim() }.getOrNull() ?: return false
        if (!expected.matches(Regex("[a-f0-9]{64}"))) return false
        return runCatching { sha256(model) == expected }.getOrDefault(false)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private data class Letterbox(
        val bitmap: Bitmap,
        val resizedWidth: Int,
        val resizedHeight: Int,
        val offsetX: Int,
        val offsetY: Int
    )

    private fun createLetterboxedInput(source: Bitmap): Letterbox {
        val scale = min(
            INPUT_SIZE.toFloat() / source.width.coerceAtLeast(1),
            INPUT_SIZE.toFloat() / source.height.coerceAtLeast(1)
        )
        val resizedWidth = (source.width * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val resizedHeight = (source.height * scale).roundToInt().coerceIn(1, INPUT_SIZE)
        val offsetX = (INPUT_SIZE - resizedWidth) / 2
        val offsetY = (INPUT_SIZE - resizedHeight) / 2

        val resized = Bitmap.createScaledBitmap(source, resizedWidth, resizedHeight, true)
        val padded = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
        try {
            // ImageNet mean color normalizes to zero, so padding is neutral to the model.
            val padding = Color.rgb(
                (imageNetMean[0] * 255f).roundToInt(),
                (imageNetMean[1] * 255f).roundToInt(),
                (imageNetMean[2] * 255f).roundToInt()
            )
            val canvas = Canvas(padded)
            canvas.drawColor(padding)
            canvas.drawBitmap(
                resized,
                offsetX.toFloat(),
                offsetY.toFloat(),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            )
        } finally {
            if (resized !== source && !resized.isRecycled) resized.recycle()
        }
        return Letterbox(padded, resizedWidth, resizedHeight, offsetX, offsetY)
    }

    private fun runModel(model: File, source: Bitmap): Bitmap {
        val prepared = createLetterboxedInput(source)
        val pixels = try {
            IntArray(INPUT_SIZE * INPUT_SIZE).also {
                prepared.bitmap.getPixels(it, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            }
        } finally {
            prepared.bitmap.recycle()
        }

        val input = ByteBuffer.allocateDirect(3 * INPUT_SIZE * INPUT_SIZE * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        for (channel in 0..2) {
            val mean = imageNetMean[channel]
            val std = imageNetStd[channel]
            for (pixel in pixels) {
                val component = when (channel) {
                    0 -> (pixel ushr 16) and 0xFF
                    1 -> (pixel ushr 8) and 0xFF
                    else -> pixel and 0xFF
                }
                input.put(((component / 255f) - mean) / std)
            }
        }
        input.rewind()

        val environment = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
        }
        val session = try {
            environment.createSession(model.absolutePath, options)
        } finally {
            options.close()
        }

        val logits = try {
            val tensor = OnnxTensor.createTensor(
                environment,
                input,
                longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
            )
            try {
                session.run(mapOf("input_image" to tensor)).use { result ->
                    val outputTensor = result.get(0) as? OnnxTensor
                        ?: throw IllegalStateException("BiRefNet mengembalikan output yang tidak valid")
                    val output = outputTensor.floatBuffer
                    output.rewind()
                    if (output.remaining() < INPUT_SIZE * INPUT_SIZE) {
                        throw IllegalStateException("Output alpha matte BiRefNet tidak lengkap")
                    }
                    FloatArray(INPUT_SIZE * INPUT_SIZE).also { output.get(it) }
                }
            } finally {
                tensor.close()
            }
        } finally {
            session.close()
        }

        val foreground = applyMatte(source, logits, prepared)
        // Keep the previous model cache until the new model has completed one inference.
        val modelDirectory = model.parentFile
        File(modelDirectory, "modnet-fp16.onnx").delete()
        File(modelDirectory, "u2netp.onnx").delete()
        return foreground
    }

    private fun applyMatte(source: Bitmap, logits: FloatArray, letterbox: Letterbox): Bitmap {
        val width = source.width
        val height = source.height
        val sourcePixels = IntArray(width * height)
        val outputPixels = IntArray(sourcePixels.size)
        source.getPixels(sourcePixels, 0, width, 0, 0, width, height)

        fun sampleLogit(x: Float, y: Float): Float {
            val px = x.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val py = y.coerceIn(0f, (INPUT_SIZE - 1).toFloat())
            val x0 = px.toInt()
            val y0 = py.toInt()
            val x1 = (x0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val y1 = (y0 + 1).coerceAtMost(INPUT_SIZE - 1)
            val fx = px - x0
            val fy = py - y0
            val a = logits[y0 * INPUT_SIZE + x0]
            val b = logits[y0 * INPUT_SIZE + x1]
            val c = logits[y1 * INPUT_SIZE + x0]
            val d = logits[y1 * INPUT_SIZE + x1]
            if (!a.isFinite() || !b.isFinite() || !c.isFinite() || !d.isFinite()) return -16f
            val top = a + (b - a) * fx
            val bottom = c + (d - c) * fx
            return top + (bottom - top) * fy
        }

        // Preserve soft logits, apply sigmoid, and never min/max-stretch the predicted matte.
        for (y in 0 until height) {
            val modelY = letterbox.offsetY +
                ((y + 0.5f) * letterbox.resizedHeight / height) - 0.5f
            for (x in 0 until width) {
                val modelX = letterbox.offsetX +
                    ((x + 0.5f) * letterbox.resizedWidth / width) - 0.5f
                val logit = sampleLogit(modelX, modelY)
                val alpha = if (logit >= 0f) {
                    1f / (1f + exp(-logit))
                } else {
                    val exponential = exp(logit)
                    exponential / (1f + exponential)
                }
                val alphaByte = (alpha * 255f).roundToInt().coerceIn(0, 255)
                val index = y * width + x
                outputPixels[index] = (sourcePixels[index] and 0x00FFFFFF) or (alphaByte shl 24)
            }
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(outputPixels, 0, width, 0, 0, width, height)
        }
    }
}
