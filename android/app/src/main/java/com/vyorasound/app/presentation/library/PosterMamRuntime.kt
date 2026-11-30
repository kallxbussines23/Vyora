package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object PosterMamModelStore {
    private const val FORMAT = "vyora-mam-onnx-v1"
    private val requiredFiles = listOf("grounding_dino.onnx", "vocab.txt", "sam_encoder.onnx", "sam_box_decoder.onnx", "mam_m2m.onnx")
    private val minimumSizes = mapOf(
        "grounding_dino.onnx" to 300_000_000L,
        "vocab.txt" to 100_000L,
        "sam_encoder.onnx" to 250_000_000L,
        "sam_box_decoder.onnx" to 1_000_000L,
        "mam_m2m.onnx" to 1_000_000L
    )

    private fun directory(context: Context) =
        File(context.applicationContext.filesDir, "poster-models/mam-v1")

    fun isReady(context: Context): Boolean {
        val root = directory(context)
        return File(root, ".ready").isFile &&
            File(root, "manifest.json").isFile &&
            requiredFiles.all { name ->
                val file = File(root, name)
                file.isFile && file.length() >= (minimumSizes[name] ?: 1L)
            }
    }

    suspend fun importPack(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val parent = File(context.applicationContext.filesDir, "poster-models")
        if (!parent.exists() && !parent.mkdirs()) throw IllegalStateException("Folder model tidak dapat dibuat")
        val stage = File(parent, "mam-import-${System.currentTimeMillis()}")
        if (!stage.mkdirs()) throw IllegalStateException("Folder sementara tidak dapat dibuat")
        var totalBytes = 0L
        val maxEntry = 1_500_000_000L
        val maxTotal = 2_500_000_000L
        val seen = mutableSetOf<String>()
        try {
            val source = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("File paket tidak dapat dibuka")
            ZipInputStream(BufferedInputStream(source, 128 * 1024)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) { zip.closeEntry(); continue }
                    val name = entry.name
                    if (name !in requiredFiles && name != "manifest.json") {
                        throw IllegalStateException("Isi paket tidak dikenal: $name")
                    }
                    if (!seen.add(name)) throw IllegalStateException("File duplikat di paket: $name")
                    var entryBytes = 0L
                    BufferedOutputStream(FileOutputStream(File(stage, name)), 128 * 1024).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            entryBytes += count
                            totalBytes += count
                            if (entryBytes > maxEntry || totalBytes > maxTotal) {
                                throw IllegalStateException("Paket model melewati batas ukuran aman")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                    val minimum = minimumSizes[name]
                    if (minimum != null && entryBytes < minimum) throw IllegalStateException("$name tidak lengkap")
                    zip.closeEntry()
                }
            }
            val needed = requiredFiles + "manifest.json"
            if (!seen.containsAll(needed)) {
                val missing = needed.filterNot { seen.contains(it) }
                throw IllegalStateException("Paket tidak lengkap: ${missing.joinToString()}")
            }
            val manifest = JSONObject(File(stage, "manifest.json").readText())
            if (manifest.optString("format") != FORMAT) throw IllegalStateException("Format paket MAM tidak cocok")
            val hashes = manifest.optJSONObject("files") ?: throw IllegalStateException("Manifest SHA-256 tidak ditemukan")
            for (name in requiredFiles) {
                val expected = hashes.optString(name)
                if (!expected.matches(Regex("^[a-fA-F0-9]{64}$"))) throw IllegalStateException("Hash ${name} tidak valid")
                val actual = sha256(File(stage, name))
                if (!actual.equals(expected, ignoreCase = true)) throw IllegalStateException("Verifikasi SHA-256 ${name} gagal")
            }
            File(stage, ".ready").writeText(FORMAT)
            val destination = directory(context)
            if (destination.exists()) {
                val backup = File(parent, "mam-v1-backup-${System.currentTimeMillis()}")
                if (!destination.renameTo(backup)) throw IllegalStateException("Model lama gagal dipertahankan sebagai cadangan")
            }
            if (!stage.renameTo(destination)) throw IllegalStateException("Paket lolos verifikasi tetapi gagal dipasang")
        } catch (error: Exception) {
            stage.deleteRecursively()
            throw error
        }
    }

    fun createRuntime(context: Context): PosterMamTextPromptRuntime {
        if (!isReady(context)) throw IllegalStateException("Paket MAM belum dipasang")
        return PosterMamTextPromptRuntime(directory(context))
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).buffered().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

internal class PosterMamTextPromptRuntime(private val modelDirectory: File) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val groundingSession = createSession("grounding_dino.onnx")
    private val samEncoderSession = createSession("sam_encoder.onnx")
    private val samDecoderSession = createSession("sam_box_decoder.onnx")
    private val mamM2mSession = createSession("mam_m2m.onnx")
    private val vocabulary: Map<String, Int> by lazy {
        File(modelDirectory, "vocab.txt").readLines().mapIndexed { index, token -> token to index }.toMap()
    }
    private var closed = false

    private fun createSession(name: String): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        return try {
            environment.createSession(File(modelDirectory, name).absolutePath, options)
        } finally {
            options.close()
        }
    }

    fun extractForeground(source: Bitmap, prompt: String): Bitmap {
        check(!closed) { "Runtime MAM sudah ditutup" }
        require(prompt.isNotBlank()) { "Masukkan prompt objek terlebih dahulu" }
        val modelPrompt = translatePromptToEnglish(prompt.trim().take(350))
        val tokenIds = tokenize(modelPrompt)
        val box = detectTargetBox(source, tokenIds)
        val prepared = prepareSamImage(source)
        val inputImage = floatTensor(prepared.tensor, longArrayOf(1, 3, 1024, 1024))
        val embeddings = try {
            samEncoderSession.run(mapOf("image" to inputImage)).use { readFloats(it, "image_embeddings") }
        } finally { inputImage.close() }

        val samBox = floatArrayOf(
            box[0] * prepared.scaleX, box[1] * prepared.scaleY,
            box[2] * prepared.scaleX, box[3] * prepared.scaleY
        )
        val embeddingTensor = floatTensor(embeddings, longArrayOf(1, 256, 64, 64))
        val boxTensor = floatTensor(samBox, longArrayOf(1, 4))
        val decoded = try {
            samDecoderSession.run(mapOf("image_embeddings" to embeddingTensor, "boxes" to boxTensor)).use {
                readFloats(it, "masks") to readFloats(it, "iou_predictions")
            }
        } finally {
            embeddingTensor.close()
            boxTensor.close()
        }
        val masks = decoded.first
        val scores = decoded.second
        if (masks.size < 3 * 256 * 256 || scores.size < 3) throw IllegalStateException("Output decoder SAM tidak sesuai")
        var selected = 0
        for (i in 1..2) if (scores[i] > scores[selected]) selected = i
        val plane = 256 * 256
        val guide = FloatArray(plane)
        var selectedPixels = 0
        for (i in 0 until plane) {
            if (masks[selected * plane + i] > 0f) { guide[i] = 1f; selectedPixels++ }
        }
        if (selectedPixels < 12) throw IllegalStateException("Objek tidak ditemukan dengan cukup yakin")

        val featureTensor = floatTensor(embeddings, longArrayOf(1, 256, 64, 64))
        val mamImageTensor = floatTensor(prepared.tensor, longArrayOf(1, 3, 1024, 1024))
        val guideTensor = floatTensor(guide, longArrayOf(1, 1, 256, 256))
        val alphaScales = try {
            mamM2mSession.run(mapOf(
                "image_embeddings" to featureTensor,
                "image" to mamImageTensor,
                "mask" to guideTensor
            )).use {
                Triple(readFloats(it, "alpha_os1"), readFloats(it, "alpha_os4"), readFloats(it, "alpha_os8"))
            }
        } finally {
            featureTensor.close()
            mamImageTensor.close()
            guideTensor.close()
        }
        val total = 1024 * 1024
        require(alphaScales.first.size >= total && alphaScales.second.size >= total && alphaScales.third.size >= total) {
            "Output MAM tidak memiliki ukuran alpha 1024×1024"
        }
        val alpha = refineAlpha(alphaScales.third, alphaScales.second, alphaScales.first, guide)
        return applyAlpha(source, alpha, prepared.width, prepared.height)
    }

    private data class PreparedImage(
        val tensor: FloatArray, val width: Int, val height: Int,
        val scaleX: Float, val scaleY: Float
    )

    private fun prepareSamImage(source: Bitmap): PreparedImage {
        val scale = 1024f / max(source.width, source.height)
        val width = (source.width * scale).roundToInt().coerceIn(1, 1024)
        val height = (source.height * scale).roundToInt().coerceIn(1, 1024)
        val resized = Bitmap.createScaledBitmap(source, width, height, true)
        val pixels = IntArray(width * height)
        resized.getPixels(pixels, 0, width, 0, 0, width, height)
        if (resized !== source) resized.recycle()
        val plane = 1024 * 1024
        val tensor = FloatArray(3 * plane)
        for (y in 0 until height) for (x in 0 until width) {
            val color = pixels[y * width + x]
            val index = y * 1024 + x
            tensor[index] = (((color ushr 16) and 255) - 123.675f) / 58.395f
            tensor[plane + index] = (((color ushr 8) and 255) - 116.28f) / 57.12f
            tensor[2 * plane + index] = ((color and 255) - 103.53f) / 57.375f
        }
        return PreparedImage(tensor, width, height, width.toFloat() / source.width, height.toFloat() / source.height)
    }

    private fun detectTargetBox(source: Bitmap, ids: LongArray): FloatArray {
        val resized = Bitmap.createScaledBitmap(source, 800, 800, true)
        val pixels = IntArray(800 * 800)
        resized.getPixels(pixels, 0, 800, 0, 0, 800, 800)
        if (resized !== source) resized.recycle()
        val plane = 800 * 800
        val input = FloatArray(3 * plane)
        for (i in pixels.indices) {
            val color = pixels[i]
            input[i] = ((((color ushr 16) and 255) / 255f) - 0.485f) / 0.229f
            input[plane + i] = ((((color ushr 8) and 255) / 255f) - 0.456f) / 0.224f
            input[2 * plane + i] = (((color and 255) / 255f) - 0.406f) / 0.225f
        }
        val imageTensor = floatTensor(input, longArrayOf(1, 3, 800, 800))
        val maskTensor = longTensor(LongArray(plane) { 1L }, longArrayOf(1, 800, 800))
        val idsTensor = longTensor(ids, longArrayOf(1, ids.size.toLong()))
        val typeTensor = longTensor(LongArray(ids.size), longArrayOf(1, ids.size.toLong()))
        val attentionTensor = longTensor(LongArray(ids.size) { 1L }, longArrayOf(1, ids.size.toLong()))
        try {
            groundingSession.run(mapOf(
                "pixel_values" to imageTensor,
                "pixel_mask" to maskTensor,
                "input_ids" to idsTensor,
                "token_type_ids" to typeTensor,
                "attention_mask" to attentionTensor
            )).use { result ->
                val logits = readFloats(result, "logits")
                val boxes = readFloats(result, "pred_boxes")
                val tokenCount = ids.size.coerceAtMost(256)
                var bestScore = 0f
                var bestIndex = -1
                for (query in 0 until 900) {
                    val offset = query * 256
                    var score = 0f
                    for (token in 1 until tokenCount - 1) {
                        val value = logits[offset + token].coerceIn(-30f, 30f)
                        val probability = 1f / (1f + exp(-value))
                        if (probability > score) score = probability
                    }
                    if (score > bestScore) { bestScore = score; bestIndex = query }
                }
                if (bestIndex < 0 || bestScore < 0.25f) {
                    throw IllegalStateException("GroundingDINO belum menemukan objek. Coba prompt lebih spesifik.")
                }
                val offset = bestIndex * 4
                val cx = boxes[offset]
                val cy = boxes[offset + 1]
                val bw = boxes[offset + 2]
                val bh = boxes[offset + 3]
                val x1 = ((cx - bw / 2f) * source.width).coerceIn(0f, source.width.toFloat())
                val y1 = ((cy - bh / 2f) * source.height).coerceIn(0f, source.height.toFloat())
                val x2 = ((cx + bw / 2f) * source.width).coerceIn(0f, source.width.toFloat())
                val y2 = ((cy + bh / 2f) * source.height).coerceIn(0f, source.height.toFloat())
                if (x2 - x1 < 2f || y2 - y1 < 2f) throw IllegalStateException("Kotak objek tidak valid")
                return floatArrayOf(x1, y1, x2, y2)
            }
        } finally {
            imageTensor.close()
            maskTensor.close()
            idsTensor.close()
            typeTensor.close()
            attentionTensor.close()
        }
    }

    private fun translatePromptToEnglish(prompt: String): String {
        val words = mapOf(
            "orang" to "person",
            "manusia" to "person",
            "seseorang" to "person",
            "pria" to "man",
            "cowok" to "man",
            "laki" to "man",
            "wanita" to "woman",
            "perempuan" to "woman",
            "cewek" to "woman",
            "anak" to "child",
            "bayi" to "baby",
            "memegang" to "holding",
            "pegang" to "holding",
            "menggenggam" to "holding",
            "membawa" to "carrying",
            "membuat" to "making",
            "memakai" to "wearing",
            "mengenakan" to "wearing",
            "berdiri" to "standing",
            "duduk" to "sitting",
            "berjalan" to "walking",
            "berlari" to "running",
            "bermain" to "playing",
            "membaca" to "reading",
            "menulis" to "writing",
            "minum" to "drinking",
            "makan" to "eating",
            "tidur" to "sleeping",
            "handphone" to "cell phone",
            "ponsel" to "phone",
            "hp" to "phone",
            "telepon" to "phone",
            "kucing" to "cat",
            "anjing" to "dog",
            "burung" to "bird",
            "mobil" to "car",
            "motor" to "motorcycle",
            "sepeda" to "bicycle",
            "tas" to "bag",
            "topi" to "hat",
            "baju" to "shirt",
            "jaket" to "jacket",
            "celana" to "pants",
            "sepatu" to "shoes",
            "botol" to "bottle",
            "gelas" to "glass",
            "meja" to "table",
            "kursi" to "chair",
            "pohon" to "tree",
            "bunga" to "flower",
            "bola" to "ball",
            "laptop" to "laptop",
            "kamera" to "camera",
            "jam" to "watch",
            "kacamata" to "glasses",
            "payung" to "umbrella",
            "helm" to "helmet",
            "makanan" to "food",
            "buah" to "fruit",
            "sayur" to "vegetable",
            "yang" to "",
            "sedang" to "",
            "sebuah" to "",
            "seekor" to "",
            "seorang" to ""
        )
        val normalized = Normalizer.normalize(prompt.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        val tokens = Regex("[\\p{L}\\p{N}]+").findAll(normalized).map { it.value }
        return tokens.mapNotNull { token ->
            (words[token] ?: token).takeIf { it.isNotBlank() }
        }.joinToString(" ").ifBlank { prompt }
    }

    private fun tokenize(prompt: String): LongArray {
        val vocab = vocabulary
        fun id(token: String) = vocab[token] ?: vocab["[UNK]"] ?: 100
        val normalized = Normalizer.normalize(prompt.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").replace(Regex("\\s+"), " ").trim()
        val text = if (normalized.endsWith(".")) normalized else "$normalized."
        val basic = Regex("[\\p{L}\\p{N}]+|[^\\s\\p{L}\\p{N}]").findAll(text).map { it.value }.toList()
        val pieces = mutableListOf<Long>()
        for (word in basic) {
            if (pieces.size >= 252) break
            if (vocab.containsKey(word)) { pieces += id(word).toLong(); continue }
            if (word.length > 100) { pieces += id("[UNK]").toLong(); continue }
            var start = 0
            val foundPieces = mutableListOf<Int>()
            var failed = false
            while (start < word.length) {
                var end = word.length
                var found: Int? = null
                while (start < end) {
                    val candidate = (if (start == 0) "" else "##") + word.substring(start, end)
                    if (vocab.containsKey(candidate)) { found = vocab.getValue(candidate); break }
                    end--
                }
                if (found == null) { failed = true; break }
                foundPieces += found
                start = end
            }
            if (failed) pieces += id("[UNK]").toLong()
            else pieces.addAll(foundPieces.map { it.toLong() })
        }
        return (listOf(id("[CLS]").toLong()) + pieces.take(253) + id("[SEP]").toLong()).toLongArray()
    }

    private fun refineAlpha(os8: FloatArray, os4: FloatArray, os1: FloatArray, guide: FloatArray): FloatArray {
        val size = 1024
        val total = size * size
        val alpha = os8.copyOf(total)
        var minX = 256; var minY = 256; var maxX = -1; var maxY = -1
        for (y in 0 until 256) for (x in 0 until 256) if (guide[y * 256 + x] > 0f) {
            minX = min(minX, x); minY = min(minY, y)
            maxX = max(maxX, x); maxY = max(maxY, y)
        }
        if (maxX < minX || maxY < minY) throw IllegalStateException("Mask SAM kosong")
        val left = minX * 4; val top = minY * 4
        val right = min(1024, (maxX + 1) * 4); val bottom = min(1024, (maxY + 1) * 4)
        for (y in 0 until 1024) for (x in 0 until 1024) {
            val i = y * size + x
            alpha[i] = if (x < left || x >= right || y < top || y >= bottom) 0f else alpha[i].coerceIn(0f, 1f)
        }
        var unknown = unknownRegion(alpha, size, 1024, 10)
        for (i in 0 until total) if (unknown[i]) alpha[i] = os4[i].coerceIn(0f, 1f)
        unknown = unknownRegion(alpha, size, 1024, 5)
        for (i in 0 until total) if (unknown[i]) alpha[i] = os1[i].coerceIn(0f, 1f)
        return alpha
    }

    private fun unknownRegion(alpha: FloatArray, width: Int, height: Int, radius: Int): BooleanArray {
        val binary = BooleanArray(width * height) { alpha[it] >= (1f / 255f) }
        val expanded = dilate(binary, width, height, radius)
        return BooleanArray(expanded.size) { expanded[it] && alpha[it] < (1f - 1f / 255f) }
    }

    private fun dilate(source: BooleanArray, width: Int, height: Int, radius: Int): BooleanArray {
        val horizontal = BooleanArray(source.size)
        for (y in 0 until height) {
            val row = y * width
            var count = 0
            for (x in 0..min(width - 1, radius)) if (source[row + x]) count++
            for (x in 0 until width) {
                horizontal[row + x] = count > 0
                val remove = x - radius
                val add = x + radius + 1
                if (remove >= 0 && source[row + remove]) count--
                if (add < width && source[row + add]) count++
            }
        }
        val output = BooleanArray(source.size)
        for (x in 0 until width) {
            var count = 0
            for (y in 0..min(height - 1, radius)) if (horizontal[y * width + x]) count++
            for (y in 0 until height) {
                output[y * width + x] = count > 0
                val remove = y - radius
                val add = y + radius + 1
                if (remove >= 0 && horizontal[remove * width + x]) count--
                if (add < height && horizontal[add * width + x]) count++
            }
        }
        return output
    }

    private fun applyAlpha(source: Bitmap, alpha: FloatArray, width: Int, height: Int): Bitmap {
        val mattePixels = IntArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            val a = (alpha[y * 1024 + x].coerceIn(0f, 1f) * 255f).roundToInt()
            mattePixels[y * width + x] = (a shl 24) or 0x00FFFFFF
        }
        val matte = Bitmap.createBitmap(mattePixels, width, height, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createScaledBitmap(matte, source.width, source.height, true)
        if (scaled !== matte) matte.recycle()
        val sourcePixels = IntArray(source.width * source.height)
        val alphaPixels = IntArray(sourcePixels.size)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        scaled.getPixels(alphaPixels, 0, source.width, 0, 0, source.width, source.height)
        scaled.recycle()
        val output = IntArray(sourcePixels.size)
        for (i in output.indices) {
            val a = (alphaPixels[i] ushr 24) and 255
            output[i] = (sourcePixels[i] and 0x00FFFFFF) or (a shl 24)
        }
        return Bitmap.createBitmap(output, source.width, source.height, Bitmap.Config.ARGB_8888)
    }

    private fun floatTensor(values: FloatArray, shape: LongArray) =
        OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), shape)
    private fun longTensor(values: LongArray, shape: LongArray) =
        OnnxTensor.createTensor(environment, LongBuffer.wrap(values), shape)
    private fun readFloats(result: OrtSession.Result, name: String): FloatArray {
        val tensor = result.get(name).get() as OnnxTensor
        val buffer = tensor.floatBuffer
        buffer.rewind()
        val values = FloatArray(buffer.remaining())
        buffer.get(values)
        return values
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { mamM2mSession.close() }
        runCatching { samDecoderSession.close() }
        runCatching { samEncoderSession.close() }
        runCatching { groundingSession.close() }
    }
}
