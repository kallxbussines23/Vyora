package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class PosterPromptModel(
    val key: String,
    val title: String,
    val downloadSize: String,
    val description: String
) {
    MOBILE_SAM(
        "mobile_sam",
        "MobileSAM",
        "±44,7 MB",
        "Pilih objek dengan sentuhan. Lebih ringan untuk perangkat mobile."
    ),
    SAM_21_TINY(
        "sam2_1_hiera_tiny",
        "SAM 2.1 Hiera Tiny",
        "±126 MB",
        "Segmentasi promptable generasi lebih baru, mendukung beberapa titik koreksi."
    ),
    SAM_21_HIERA_LARGE(
        "sam2_1_hiera_large",
        "SAM 2.1 Hiera Large",
        "±868 MB",
        "Mode Ultra dengan encoder 224,4 juta parameter. Membutuhkan penyimpanan dan RAM besar."
    )
}

internal data class PosterPromptPoint(
    val x: Float,
    val y: Float,
    val positive: Boolean
)

internal interface PosterPromptRuntime : AutoCloseable {
    fun encode(bitmap: Bitmap)
    fun segment(points: List<PosterPromptPoint>): Bitmap
}

/**
 * Model storage and inference adapters for promptable segmentation.
 *
 * Models are downloaded only after an explicit user action. Every artifact is
 * checksum-verified before it becomes available to the runtime. Existing model
 * files are never replaced or deleted; a new file is stored under a unique name
 * when a previous file occupies the canonical path.
 */
internal object PosterPromptModelStore {
    private const val TAG = "VyoraPromptModels"
    private const val MODEL_REVISION = "fb8cc3d"
    private const val MODEL_REPOSITORY =
        "https://huggingface.co/nrl-ai/samexporter-onnx-models/resolve/$MODEL_REVISION"

    private data class ModelFileSpec(
        val name: String,
        val url: String,
        val sha256: String,
        val minimumBytes: Long
    )

    private data class ModelSpec(
        val model: PosterPromptModel,
        val files: List<ModelFileSpec>
    )

    private val specs = mapOf(
        PosterPromptModel.MOBILE_SAM to ModelSpec(
            PosterPromptModel.MOBILE_SAM,
            listOf(
                ModelFileSpec(
                    "mobile_sam.encoder.onnx",
                    "$MODEL_REPOSITORY/mobile_sam/mobile_sam.encoder.onnx",
                    "8c1494f7dc70b61b15bc7ab8e4291804d47294d881da137b099b04c1776535dd",
                    5_000_000L
                ),
                ModelFileSpec(
                    "mobile_sam.decoder.onnx",
                    "$MODEL_REPOSITORY/mobile_sam/mobile_sam.decoder.onnx",
                    "23c11087a0c1930d863ba37fdf0f2b0080f5a94269191f679ffd16b8415f0a38",
                    5_000_000L
                )
            )
        ),
        PosterPromptModel.SAM_21_TINY to ModelSpec(
            PosterPromptModel.SAM_21_TINY,
            listOf(
                ModelFileSpec(
                    "sam2.1_hiera_tiny.encoder.onnx",
                    "$MODEL_REPOSITORY/sam2_1_hiera_tiny/sam2.1_hiera_tiny.encoder.onnx",
                    "3d5ae796097a6afb1198ceea4187ecaa82736242d07f5658541829d6dfc3f871",
                    50_000_000L
                ),
                ModelFileSpec(
                    "sam2.1_hiera_tiny.decoder.onnx",
                    "$MODEL_REPOSITORY/sam2_1_hiera_tiny/sam2.1_hiera_tiny.decoder.onnx",
                    "197f1c7c8fd070aaf6f15ffc635f4c384422ba5eaa0f8c9e543e3d4b8e0e8e87",
                    5_000_000L
                )
            )
        ),
        PosterPromptModel.SAM_21_HIERA_LARGE to ModelSpec(
            PosterPromptModel.SAM_21_HIERA_LARGE,
            listOf(
                ModelFileSpec(
                    "sam2.1_hiera_large.encoder.onnx",
                    "https://huggingface.co/latolukasz/sam2.1-hiera-large-onnx/resolve/main/encoder.onnx",
                    "f18538735868c076b715d5abbdf1a9d5fb4b0939c00be9db42d6b3808cdd3251",
                    800_000_000L
                ),
                ModelFileSpec(
                    "sam2.1_hiera_large.decoder.onnx",
                    "https://huggingface.co/latolukasz/sam2.1-hiera-large-onnx/resolve/main/decoder.onnx",
                    "014ac31e9037238ee027d6399d932dafe80c15ae711aee564976b94383b4ffa1",
                    10_000_000L
                )
            )
        )
    )

    fun isDownloaded(context: Context, model: PosterPromptModel): Boolean {
        val spec = specs.getValue(model)
        return spec.files.all { findMarkedFile(context, it) != null }
    }

    suspend fun download(
        context: Context,
        model: PosterPromptModel,
        onFileChanged: (String) -> Unit = {},
        onProgress: (PosterModelDownloadProgress) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val directory = File(appContext.filesDir, "poster-models/segmentation")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Folder model segmentasi tidak dapat dibuat")
        }

        val spec = specs.getValue(model)
        spec.files.forEach { fileSpec ->
            if (findVerifiedFile(appContext, fileSpec) != null) return@forEach
            onFileChanged(fileSpec.name)
            downloadOne(directory, fileSpec, onProgress)
        }
        isDownloaded(appContext, model)
    }

    fun createRuntime(context: Context, model: PosterPromptModel): PosterPromptRuntime {
        val spec = specs.getValue(model)
        val files = spec.files.associate { it.name to (findVerifiedFile(context.applicationContext, it)
            ?: throw IllegalStateException("Model ${it.name} belum diunduh atau gagal diverifikasi")) }
        return when (model) {
            PosterPromptModel.MOBILE_SAM -> MobileSamOnnxRuntime(
                files.getValue("mobile_sam.encoder.onnx"),
                files.getValue("mobile_sam.decoder.onnx")
            )
            PosterPromptModel.SAM_21_TINY -> Sam21OnnxRuntime(
                files.getValue("sam2.1_hiera_tiny.encoder.onnx"),
                files.getValue("sam2.1_hiera_tiny.decoder.onnx")
            )
            PosterPromptModel.SAM_21_HIERA_LARGE -> Sam21OnnxRuntime(
                files.getValue("sam2.1_hiera_large.encoder.onnx"),
                files.getValue("sam2.1_hiera_large.decoder.onnx")
            )
        }
    }

    private fun findMarkedFile(context: Context, spec: ModelFileSpec): File? {
        val directory = File(context.filesDir, "poster-models/segmentation")
        return directory.listFiles()
            ?.firstOrNull { file ->
                file.isFile &&
                    file.name.startsWith(spec.name.removeSuffix(".onnx")) &&
                    file.name.endsWith(".onnx") &&
                    file.length() >= spec.minimumBytes &&
                    runCatching { File(file.parentFile, file.name + ".sha256").readText().trim() }
                        .getOrNull() == spec.sha256
            }
    }

    private fun findVerifiedFile(context: Context, spec: ModelFileSpec): File? {
        val candidate = findMarkedFile(context, spec) ?: return null
        val actual = runCatching { sha256(candidate) }.getOrNull() ?: return null
        return candidate.takeIf { actual.equals(spec.sha256, ignoreCase = true) }
    }

    private fun downloadOne(
        directory: File,
        spec: ModelFileSpec,
        onProgress: (PosterModelDownloadProgress) -> Unit
    ) {
        val canonical = File(directory, spec.name)
        var destination = canonical
        if (destination.exists() || File(destination.parentFile, destination.name + ".sha256").exists()) {
            destination = File(
                directory,
                spec.name.removeSuffix(".onnx") + "-" + spec.sha256.take(10) + ".onnx"
            )
        }
        var suffix = 2
        while (destination.exists() || File(destination.parentFile, destination.name + ".sha256").exists()) {
            if (runCatching { sha256(destination) == spec.sha256 }.getOrDefault(false)) {
                File(destination.parentFile, destination.name + ".sha256").writeText(spec.sha256)
                return
            }
            destination = File(
                directory,
                spec.name.removeSuffix(".onnx") + "-" + spec.sha256.take(10) + "-$suffix.onnx"
            )
            suffix++
        }

        val temporary = File(destination.parentFile, destination.name + ".part")
        val marker = File(destination.parentFile, destination.name + ".sha256")
        val markerTemporary = File(destination.parentFile, destination.name + ".sha256.part")
        temporary.delete()
        markerTemporary.delete()

        val connection = (URL(spec.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 25_000
            readTimeout = 240_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Vyora-Poster/4.0")
            setRequestProperty("Accept-Encoding", "identity")
        }

        var success = false
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Unduhan ${spec.name} gagal (HTTP ${connection.responseCode})")
            }
            val responseLength = connection.contentLengthLong
            if (responseLength > 0L && responseLength < spec.minimumBytes) {
                throw IllegalStateException("Ukuran ${spec.name} terlalu kecil")
            }

            val total = responseLength.takeIf { it > 0L } ?: spec.minimumBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastBytes = 0L
            var lastTime = android.os.SystemClock.elapsedRealtime()
            val startTime = lastTime

            onProgress(PosterModelDownloadProgress(0L, total, 0L))
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        downloaded += count

                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastTime >= 250L) {
                            val speed = (downloaded - lastBytes) * 1_000L /
                                (now - lastTime).coerceAtLeast(1L)
                            onProgress(PosterModelDownloadProgress(downloaded, total, speed))
                            lastBytes = downloaded
                            lastTime = now
                        }
                    }
                }
            }

            if (downloaded < spec.minimumBytes || (responseLength > 0L && downloaded != responseLength)) {
                throw IllegalStateException("Unduhan ${spec.name} tidak lengkap")
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
                throw IllegalStateException("Verifikasi SHA-256 ${spec.name} gagal")
            }

            if (!temporary.renameTo(destination)) {
                temporary.copyTo(destination, overwrite = false)
                temporary.delete()
            }
            markerTemporary.writeText(spec.sha256)
            if (!markerTemporary.renameTo(marker)) {
                markerTemporary.copyTo(marker, overwrite = false)
                markerTemporary.delete()
            }
            if (sha256(destination) != spec.sha256) {
                throw IllegalStateException("File ${spec.name} gagal diverifikasi setelah disimpan")
            }

            val elapsed = (android.os.SystemClock.elapsedRealtime() - startTime).coerceAtLeast(1L)
            onProgress(
                PosterModelDownloadProgress(
                    downloaded,
                    total.coerceAtLeast(downloaded),
                    downloaded * 1_000L / elapsed,
                    isComplete = true
                )
            )
            success = true
        } finally {
            connection.disconnect()
            if (!success) {
                temporary.delete()
                markerTemporary.delete()
                // Complete previously-installed models are never removed here.
            }
        }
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
}

private data class PosterFloatTensor(
    val values: FloatArray,
    val shape: LongArray
)

private abstract class BasePosterPromptRuntime : PosterPromptRuntime {
    protected val environment: OrtEnvironment = OrtEnvironment.getEnvironment()

    protected fun readTensor(result: OrtSession.Result, index: Int): PosterFloatTensor {
        val tensor = result.get(index) as? OnnxTensor
            ?: throw IllegalStateException("Model mengembalikan output non-tensor")
        val buffer = tensor.floatBuffer
        buffer.rewind()
        val values = FloatArray(buffer.remaining())
        buffer.get(values)
        return PosterFloatTensor(values, tensor.info.shape)
    }

    protected fun createForeground(
        source: Bitmap,
        mask: PosterFloatTensor,
        maskIndex: Int = 0
    ): Bitmap {
        val width = mask.shape.last().toInt()
        val height = mask.shape[mask.shape.size - 2].toInt()
        val planeSize = width * height
        val offset = maskIndex * planeSize
        require(width > 0 && height > 0 && offset + planeSize <= mask.values.size) {
            "Dimensi mask dari model tidak valid"
        }

        val maskPixels = IntArray(planeSize)
        for (i in 0 until planeSize) {
            val logit = mask.values[offset + i].coerceIn(-16f, 16f)
            val alpha = (255f / (1f + exp(-logit))).roundToInt().coerceIn(0, 255)
            maskPixels[i] = (alpha shl 24) or 0x00FFFFFF
        }
        val maskBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        maskBitmap.setPixels(maskPixels, 0, width, 0, 0, width, height)
        val scaledMask = if (width != source.width || height != source.height) {
            Bitmap.createScaledBitmap(maskBitmap, source.width, source.height, true)
        } else {
            maskBitmap
        }

        val sourcePixels = IntArray(source.width * source.height)
        val alphaPixels = IntArray(sourcePixels.size)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        scaledMask.getPixels(alphaPixels, 0, source.width, 0, 0, source.width, source.height)
        val output = IntArray(sourcePixels.size)
        for (i in sourcePixels.indices) {
            val alpha = (alphaPixels[i] ushr 24) and 0xFF
            output[i] = (sourcePixels[i] and 0x00FFFFFF) or (alpha shl 24)
        }

        if (scaledMask !== maskBitmap && !maskBitmap.isRecycled) maskBitmap.recycle()
        if (!scaledMask.isRecycled) scaledMask.recycle()
        return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, source.width, 0, 0, source.width, source.height)
        }
    }

    protected fun createFloatTensor(values: FloatArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), shape)

    protected fun options(): OrtSession.SessionOptions =
        OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
}

private class MobileSamOnnxRuntime(
    encoderFile: File,
    decoderFile: File
) : BasePosterPromptRuntime() {
    private val encoder: OrtSession
    private val decoder: OrtSession
    private val encoderInputName: String
    private val encoderShape: LongArray
    private var sourceBitmap: Bitmap? = null
    private var resizedWidth = 0
    private var resizedHeight = 0
    private var imageEmbedding: PosterFloatTensor? = null

    init {
        val encoderOptions = options()
        encoder = try {
            environment.createSession(encoderFile.absolutePath, encoderOptions)
        } finally {
            encoderOptions.close()
        }
        val decoderOptions = options()
        decoder = try {
            environment.createSession(decoderFile.absolutePath, decoderOptions)
        } finally {
            decoderOptions.close()
        }
        encoderInputName = encoder.inputNames.first()
        encoderShape = (encoder.inputInfo[encoderInputName]?.info as? TensorInfo)?.shape
            ?: throw IllegalStateException("Input MobileSAM encoder tidak dikenali")
    }

    override fun encode(bitmap: Bitmap) {
        sourceBitmap = bitmap
        val targetHeight: Int
        val targetWidth: Int
        if (encoderShape.size == 4 && encoderShape[1] == 3L) {
            targetHeight = encoderShape[2].toInt().takeIf { it > 0 } ?: 1024
            targetWidth = encoderShape[3].toInt().takeIf { it > 0 } ?: 1024
        } else if (encoderShape.size == 3) {
            targetHeight = encoderShape[0].toInt().takeIf { it > 0 } ?: 1024
            targetWidth = encoderShape[1].toInt().takeIf { it > 0 } ?: 1024
        } else {
            throw IllegalStateException("Bentuk input MobileSAM tidak didukung: ${encoderShape.contentToString()}")
        }

        val scale = minOf(
            targetWidth.toFloat() / bitmap.width.coerceAtLeast(1),
            targetHeight.toFloat() / bitmap.height.coerceAtLeast(1)
        )
        resizedWidth = (bitmap.width * scale).roundToInt().coerceIn(1, targetWidth)
        resizedHeight = (bitmap.height * scale).roundToInt().coerceIn(1, targetHeight)
        val resized = Bitmap.createScaledBitmap(bitmap, resizedWidth, resizedHeight, true)
        val pixels = IntArray(resizedWidth * resizedHeight)
        resized.getPixels(pixels, 0, resizedWidth, 0, 0, resizedWidth, resizedHeight)
        if (resized !== bitmap && !resized.isRecycled) resized.recycle()

        val inputValues: FloatArray
        val inputShape: LongArray
        if (encoderShape.size == 3) {
            // samexporter HWC export performs SAM normalization and padding inside the graph.
            inputValues = FloatArray(pixels.size * 3)
            for (i in pixels.indices) {
                inputValues[i * 3] = ((pixels[i] ushr 16) and 0xFF).toFloat()
                inputValues[i * 3 + 1] = ((pixels[i] ushr 8) and 0xFF).toFloat()
                inputValues[i * 3 + 2] = (pixels[i] and 0xFF).toFloat()
            }
            inputShape = longArrayOf(resizedHeight.toLong(), resizedWidth.toLong(), 3L)
        } else {
            val mean = floatArrayOf(123.675f, 116.28f, 103.53f)
            val std = floatArrayOf(58.395f, 57.12f, 57.375f)
            val planeSize = targetWidth * targetHeight
            inputValues = FloatArray(3 * planeSize)
            for (y in 0 until resizedHeight) {
                for (x in 0 until resizedWidth) {
                    val pixel = pixels[y * resizedWidth + x]
                    val index = y * targetWidth + x
                    inputValues[index] = ((((pixel ushr 16) and 0xFF).toFloat()) - mean[0]) / std[0]
                    inputValues[planeSize + index] = ((((pixel ushr 8) and 0xFF).toFloat()) - mean[1]) / std[1]
                    inputValues[2 * planeSize + index] = (((pixel and 0xFF).toFloat()) - mean[2]) / std[2]
                }
            }
            inputShape = longArrayOf(1L, 3L, targetHeight.toLong(), targetWidth.toLong())
        }

        val tensor = createFloatTensor(inputValues, inputShape)
        try {
            encoder.run(mapOf(encoderInputName to tensor)).use { result ->
                imageEmbedding = readTensor(result, 0)
            }
        } finally {
            tensor.close()
        }
    }

    override fun segment(points: List<PosterPromptPoint>): Bitmap {
        val source = sourceBitmap ?: throw IllegalStateException("Foto belum dienkode oleh MobileSAM")
        val embedding = imageEmbedding ?: throw IllegalStateException("Embedding MobileSAM belum tersedia")
        val positives = points.filter { it.positive }
        require(positives.isNotEmpty()) { "Tambahkan minimal satu titik positif pada objek" }
        val negative = points.firstOrNull { !it.positive }
        val chosen = listOf(positives.last(), negative).filterNotNull()
        val targetHeight = if (encoderShape.size == 4) encoderShape[2].toInt() else 1024
        val targetWidth = if (encoderShape.size == 4) encoderShape[3].toInt() else 1024
        val coords = FloatArray(4)
        val labels = floatArrayOf(-1f, -1f)
        chosen.forEachIndexed { index, point ->
            coords[index * 2] = point.x * resizedWidth / source.width.toFloat()
            coords[index * 2 + 1] = point.y * resizedHeight / source.height.toFloat()
            labels[index] = if (point.positive) 1f else 0f
        }

        val decoderInputs = linkedMapOf<String, OnnxTensor>()
        try {
            decoderInputs["image_embeddings"] = createFloatTensor(
                embedding.values, embedding.shape
            )
            decoderInputs["point_coords"] = createFloatTensor(
                coords, longArrayOf(1L, 2L, 2L)
            )
            decoderInputs["point_labels"] = createFloatTensor(
                labels, longArrayOf(1L, 2L)
            )
            decoderInputs["mask_input"] = createFloatTensor(
                FloatArray(256 * 256), longArrayOf(1L, 1L, 256L, 256L)
            )
            decoderInputs["has_mask_input"] = createFloatTensor(
                floatArrayOf(0f), longArrayOf(1L)
            )
            decoderInputs["orig_im_size"] = createFloatTensor(
                floatArrayOf(source.height.toFloat(), source.width.toFloat()),
                longArrayOf(2L)
            )

            decoder.run(decoderInputs).use { result ->
                val masks = readTensor(result, 0)
                val scores = if (decoder.outputNames.size > 1) readTensor(result, 1).values else floatArrayOf(1f)
                val count = if (masks.shape.size >= 4) masks.shape[1].toInt() else 1
                val best = (0 until count).maxByOrNull { scores.getOrElse(it) { 0f } } ?: 0
                return createForeground(source, masks, best)
            }
        } finally {
            decoderInputs.values.forEach { it.close() }
        }
    }

    override fun close() {
        runCatching { encoder.close() }
        runCatching { decoder.close() }
    }
}

private class Sam21OnnxRuntime(
    encoderFile: File,
    decoderFile: File
) : BasePosterPromptRuntime() {
    private val encoder: OrtSession
    private val decoder: OrtSession
    private var sourceBitmap: Bitmap? = null
    private var highResolutionFeature0: PosterFloatTensor? = null
    private var highResolutionFeature1: PosterFloatTensor? = null
    private var imageEmbedding: PosterFloatTensor? = null
    private var inputHeight = 1024
    private var inputWidth = 1024

    init {
        val encoderOptions = options()
        encoder = try {
            environment.createSession(encoderFile.absolutePath, encoderOptions)
        } finally {
            encoderOptions.close()
        }
        val decoderOptions = options()
        decoder = try {
            environment.createSession(decoderFile.absolutePath, decoderOptions)
        } finally {
            decoderOptions.close()
        }
        val inputName = encoder.inputNames.first()
        val shape = (encoder.inputInfo[inputName]?.info as? TensorInfo)?.shape
        if (shape != null && shape.size == 4) {
            inputHeight = shape[2].toInt().takeIf { it > 0 } ?: 1024
            inputWidth = shape[3].toInt().takeIf { it > 0 } ?: 1024
        }
    }

    override fun encode(bitmap: Bitmap) {
        sourceBitmap = bitmap
        val resized = Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
        val pixels = IntArray(inputWidth * inputHeight)
        resized.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)
        if (resized !== bitmap && !resized.isRecycled) resized.recycle()

        val means = floatArrayOf(0.485f, 0.456f, 0.406f)
        val stds = floatArrayOf(0.229f, 0.224f, 0.225f)
        val planeSize = inputWidth * inputHeight
        val values = FloatArray(3 * planeSize)
        for (i in pixels.indices) {
            values[i] = ((((pixels[i] ushr 16) and 0xFF).toFloat() / 255f) - means[0]) / stds[0]
            values[planeSize + i] = ((((pixels[i] ushr 8) and 0xFF).toFloat() / 255f) - means[1]) / stds[1]
            values[2 * planeSize + i] = (((pixels[i] and 0xFF).toFloat() / 255f) - means[2]) / stds[2]
        }

        val tensor = createFloatTensor(
            values,
            longArrayOf(1L, 3L, inputHeight.toLong(), inputWidth.toLong())
        )
        try {
            encoder.run(mapOf(encoder.inputNames.first() to tensor)).use { result ->
                highResolutionFeature0 = readTensor(result, 0)
                highResolutionFeature1 = readTensor(result, 1)
                imageEmbedding = readTensor(result, 2)
            }
        } finally {
            tensor.close()
        }
    }

    override fun segment(points: List<PosterPromptPoint>): Bitmap {
        val source = sourceBitmap ?: throw IllegalStateException("Foto belum dienkode oleh SAM 2.1")
        val high0 = highResolutionFeature0 ?: throw IllegalStateException("Fitur SAM 2.1 belum tersedia")
        val high1 = highResolutionFeature1 ?: throw IllegalStateException("Fitur SAM 2.1 belum tersedia")
        val embedding = imageEmbedding ?: throw IllegalStateException("Embedding SAM 2.1 belum tersedia")
        require(points.any { it.positive }) { "Tambahkan minimal satu titik positif pada objek" }

        val coordinates = FloatArray(points.size * 2)
        val labels = FloatArray(points.size)
        points.forEachIndexed { index, point ->
            coordinates[index * 2] = point.x * inputWidth / source.width.toFloat()
            coordinates[index * 2 + 1] = point.y * inputHeight / source.height.toFloat()
            labels[index] = if (point.positive) 1f else 0f
        }

        val decoderInputs = linkedMapOf<String, OnnxTensor>()
        try {
            decoderInputs["image_embed"] = createFloatTensor(embedding.values, embedding.shape)
            decoderInputs["high_res_feats_0"] = createFloatTensor(high0.values, high0.shape)
            decoderInputs["high_res_feats_1"] = createFloatTensor(high1.values, high1.shape)
            decoderInputs["point_coords"] = createFloatTensor(
                coordinates, longArrayOf(1L, points.size.toLong(), 2L)
            )
            decoderInputs["point_labels"] = createFloatTensor(
                labels, longArrayOf(1L, points.size.toLong())
            )
            decoderInputs["mask_input"] = createFloatTensor(
                FloatArray(256 * 256), longArrayOf(1L, 1L, 256L, 256L)
            )
            decoderInputs["has_mask_input"] = createFloatTensor(floatArrayOf(0f), longArrayOf(1L))

            decoder.run(decoderInputs).use { result ->
                val masks = readTensor(result, 0)
                val scores = readTensor(result, 1).values
                val count = if (masks.shape.size >= 4) masks.shape[1].toInt() else 1
                val best = (0 until count).maxByOrNull { scores.getOrElse(it) { 0f } } ?: 0
                return createForeground(source, masks, best)
            }
        } finally {
            decoderInputs.values.forEach { it.close() }
        }
    }

    override fun close() {
        runCatching { encoder.close() }
        runCatching { decoder.close() }
    }
}
