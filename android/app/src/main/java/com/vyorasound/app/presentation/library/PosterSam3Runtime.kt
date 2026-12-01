package com.vyorasound.app.presentation.library

import android.content.Context
import android.graphics.Bitmap
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.exp
import kotlin.math.roundToInt

internal object PosterSam3ModelStore {
    private const val BASE_URL = "https://huggingface.co/danilobukvic/sam3-text-onnx/resolve/main"

    private data class Artifact(val name: String, val minimumBytes: Long) {
        val url: String get() = BASE_URL + "/" + name
    }

    private val artifacts = listOf(
        Artifact("vision_encoder_int4.onnx", 4_000_000L),
        Artifact("vision_encoder_int4.onnx.data", 270_000_000L),
        Artifact("text_encoder_int4.onnx", 2_000_000L),
        Artifact("text_encoder_int4.onnx.data", 330_000_000L),
        Artifact("decoder_int4.onnx", 15_000_000L),
        Artifact("tokenizer.json", 3_000_000L)
    )

    private fun directory(context: Context) =
        File(context.applicationContext.filesDir, "poster-models/sam3-text-int4")

    fun isReady(context: Context): Boolean {
        val root = directory(context)
        return File(root, ".ready").isFile && artifacts.all { artifact ->
            val file = File(root, artifact.name)
            file.isFile && file.length() >= artifact.minimumBytes
        }
    }

    suspend fun download(
        context: Context,
        onProgress: (PosterModelDownloadProgress) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val root = directory(context)
        if (!root.exists() && !root.mkdirs()) {
            throw IllegalStateException("Folder model SAM 3 tidak dapat dibuat")
        }
        val totalMinimum = artifacts.sumOf { it.minimumBytes }
        var completed = 0L
        artifacts.forEach { artifact ->
            val destination = File(root, artifact.name)
            if (destination.isFile && destination.length() >= artifact.minimumBytes) {
                completed += destination.length()
                return@forEach
            }
            File(root, ".ready").delete()
            if (destination.exists()) destination.delete()
            val temporary = File(root, artifact.name + ".part")
            temporary.delete()
            val connection = (URL(artifact.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 300_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Vyora-Poster/5.0")
                setRequestProperty("Accept-Encoding", "identity")
            }
            var success = false
            try {
                connection.connect()
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Unduhan " + artifact.name + " gagal (HTTP " + connection.responseCode + ")")
                }
                val responseLength = connection.contentLengthLong
                if (responseLength > 0L && responseLength < artifact.minimumBytes) {
                    throw IllegalStateException("File " + artifact.name + " terlalu kecil")
                }
                var downloaded = 0L
                var lastBytes = 0L
                var lastTime = android.os.SystemClock.elapsedRealtime()
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered(128 * 1024).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastTime >= 250L) {
                                val speed = (downloaded - lastBytes) * 1_000L / (now - lastTime).coerceAtLeast(1L)
                                onProgress(
                                    PosterModelDownloadProgress(
                                        completed + downloaded,
                                        totalMinimum.coerceAtLeast(completed + (responseLength.takeIf { it > 0L } ?: artifact.minimumBytes)),
                                        speed
                                    )
                                )
                                lastBytes = downloaded
                                lastTime = now
                            }
                        }
                    }
                }
                if (downloaded < artifact.minimumBytes || (responseLength > 0L && downloaded != responseLength)) {
                    throw IllegalStateException("Unduhan " + artifact.name + " belum lengkap")
                }
                if (!temporary.renameTo(destination)) {
                    temporary.copyTo(destination, overwrite = false)
                    temporary.delete()
                }
                completed += downloaded
                success = true
            } finally {
                connection.disconnect()
                if (!success) temporary.delete()
            }
        }
        Sam3ClipTokenizer(File(root, "tokenizer.json")).validate()
        File(root, ".ready").writeText("sam3-text-int4-v1")
        onProgress(PosterModelDownloadProgress(completed, completed, 0L, true))
        true
    }

    fun createRuntime(context: Context): PosterSam3TextPromptRuntime {
        if (!isReady(context)) throw IllegalStateException("Model SAM 3 belum diunduh lengkap")
        return PosterSam3TextPromptRuntime(directory(context))
    }
}

private class Sam3ClipTokenizer(file: File) {
    private val vocab = HashMap<String, Int>(50_000)
    private val mergeRanks = HashMap<String, Int>(50_000)
    private val byteAlphabet = Array(256) { "" }
    private val pattern = Pattern.compile(
        "<\\|startoftext\\|>|<\\|endoftext\\|>|'s|'t|'re|'ve|'m|'ll|'d|[\\p{L}]+|[\\p{N}]|[^\\s\\p{L}\\p{N}]+",
        Pattern.UNICODE_CHARACTER_CLASS
    )
    private var startId = 49406
    private var endId = 49407

    init {
        require(file.isFile) { "tokenizer.json SAM 3 tidak ditemukan" }
        val root = JSONObject(file.readText())
        val model = root.getJSONObject("model")
        val vocabJson = model.getJSONObject("vocab")
        val keys = vocabJson.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            vocab[key] = vocabJson.getInt(key)
        }
        val merges = model.getJSONArray("merges")
        for (i in 0 until merges.length()) {
            val item = merges.get(i)
            val pair = if (item is org.json.JSONArray) {
                item.optString(0) + " " + item.optString(1)
            } else item.toString()
            mergeRanks[pair] = i
        }
        val added = root.optJSONArray("added_tokens")
        if (added != null) {
            for (i in 0 until added.length()) {
                val token = added.getJSONObject(i)
                when (token.optString("content")) {
                    "<|startoftext|>" -> startId = token.optInt("id", startId)
                    "<|endoftext|>" -> endId = token.optInt("id", endId)
                }
            }
        }
        buildByteAlphabet()
    }

    fun validate() {
        require(vocab.isNotEmpty() && mergeRanks.isNotEmpty()) { "Tokenizer SAM 3 tidak lengkap" }
        require(vocab["<|startoftext|>"] == startId && vocab["<|endoftext|>"] == endId) {
            "Token khusus SAM 3 tidak cocok"
        }
    }

    fun encode(prompt: String): Pair<LongArray, LongArray> {
        val normalized = Normalizer.normalize(prompt, Normalizer.Form.NFC)
            .lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
        require(normalized.isNotBlank()) { "Prompt tidak boleh kosong" }
        val tokens = ArrayList<Long>(30)
        val matcher = pattern.matcher(normalized)
        while (matcher.find() && tokens.size < 30) {
            val bytes = matcher.group().toByteArray(Charsets.UTF_8)
            val symbols = bytes.mapIndexed { index, byte ->
                byteAlphabet[byte.toInt() and 255] + if (index == bytes.lastIndex) "</w>" else ""
            }.toMutableList()
            while (symbols.size > 1) {
                var bestRank = Int.MAX_VALUE
                var bestIndex = -1
                for (i in 0 until symbols.lastIndex) {
                    val rank = mergeRanks[symbols[i] + " " + symbols[i + 1]] ?: Int.MAX_VALUE
                    if (rank < bestRank) {
                        bestRank = rank
                        bestIndex = i
                    }
                }
                if (bestIndex < 0) break
                symbols[bestIndex] = symbols[bestIndex] + symbols[bestIndex + 1]
                symbols.removeAt(bestIndex + 1)
            }
            symbols.forEach { tokens += (vocab[it] ?: endId).toLong() }
        }
        val ids = LongArray(32) { endId.toLong() }
        val attention = LongArray(32)
        ids[0] = startId.toLong()
        attention[0] = 1L
        var cursor = 1
        for (token in tokens.take(30)) {
            if (cursor >= 31) break
            ids[cursor] = token
            attention[cursor] = 1L
            cursor++
        }
        ids[cursor] = endId.toLong()
        attention[cursor] = 1L
        return ids to attention
    }

    private fun buildByteAlphabet() {
        val visible = ArrayList<Int>(256)
        for (i in 33..126) visible += i
        for (i in 161..172) visible += i
        for (i in 174..255) visible += i
        val codePoints = visible.toMutableList()
        var extra = 0
        for (byte in 0..255) {
            if (!visible.contains(byte)) {
                codePoints += 256 + extra
                extra++
            }
        }
        for (i in visible.indices) byteAlphabet[visible[i]] = String(Character.toChars(codePoints[i]))
        var cursor = visible.size
        for (byte in 0..255) {
            if (!visible.contains(byte)) {
                byteAlphabet[byte] = String(Character.toChars(codePoints[cursor]))
                cursor++
            }
        }
    }
}

internal class PosterSam3TextPromptRuntime(directory: File) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val visionSession: OrtSession
    private val textSession: OrtSession
    private val decoderSession: OrtSession
    private val tokenizer by lazy { Sam3ClipTokenizer(File(directory, "tokenizer.json")) }
    private var closed = false

    init {
        val opened = mutableListOf<OrtSession>()
        try {
            visionSession = createSession(File(directory, "vision_encoder_int4.onnx")).also { opened += it }
            textSession = createSession(File(directory, "text_encoder_int4.onnx")).also { opened += it }
            decoderSession = createSession(File(directory, "decoder_int4.onnx")).also { opened += it }
        } catch (error: Throwable) {
            opened.asReversed().forEach { runCatching { it.close() } }
            throw error
        }
    }

    private fun createSession(file: File): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(4)
            setInterOpNumThreads(1)
        }
        return try {
            environment.createSession(file.absolutePath, options)
        } finally {
            options.close()
        }
    }

    fun extractForeground(source: Bitmap, prompt: String): Bitmap {
        check(!closed) { "Runtime SAM 3 sudah ditutup" }
        val translated = translatePrompt(prompt.trim().take(240))
        val encoded = tokenizer.encode(translated)
        val inputIds = encoded.first
        val attentionMask = encoded.second

        val resized = Bitmap.createScaledBitmap(source, 1008, 1008, true)
        val pixels = IntArray(1008 * 1008)
        resized.getPixels(pixels, 0, 1008, 0, 0, 1008, 1008)
        if (resized !== source) resized.recycle()
        val plane = 1008 * 1008
        val imageValues = FloatArray(3 * plane)
        for (i in pixels.indices) {
            val color = pixels[i]
            imageValues[i] = (((color ushr 16) and 255) / 255f - 0.5f) / 0.5f
            imageValues[plane + i] = (((color ushr 8) and 255) / 255f - 0.5f) / 0.5f
            imageValues[2 * plane + i] = ((color and 255) / 255f - 0.5f) / 0.5f
        }

        val imageTensor = floatTensor(imageValues, longArrayOf(1, 3, 1008, 1008))
        val imageFeatures = try {
            visionSession.run(mapOf("pixel_values" to imageTensor)).use { result ->
                arrayOf(
                    readFloats(result, "fpn_hidden_state_0"),
                    readFloats(result, "fpn_hidden_state_1"),
                    readFloats(result, "fpn_hidden_state_2"),
                    readFloats(result, "fpn_position_encoding_2")
                )
            }
        } finally {
            imageTensor.close()
        }

        val idsTensor = longTensor(inputIds, longArrayOf(1, 32))
        val attentionTensor = longTensor(attentionMask, longArrayOf(1, 32))
        val textFeatures = try {
            textSession.run(mapOf("input_ids" to idsTensor, "attention_mask" to attentionTensor)).use { result ->
                readFloats(result, "text_features")
            }
        } finally {
            idsTensor.close()
            attentionTensor.close()
        }

        val inputs = linkedMapOf<String, OnnxTensor>()
        try {
            inputs["fpn_hidden_state_0"] = floatTensor(imageFeatures[0], longArrayOf(1, 256, 288, 288))
            inputs["fpn_hidden_state_1"] = floatTensor(imageFeatures[1], longArrayOf(1, 256, 144, 144))
            inputs["fpn_hidden_state_2"] = floatTensor(imageFeatures[2], longArrayOf(1, 256, 72, 72))
            inputs["fpn_position_encoding_2"] = floatTensor(imageFeatures[3], longArrayOf(1, 256, 72, 72))
            inputs["text_features"] = floatTensor(textFeatures, longArrayOf(1, 32, 256))
            inputs["attention_mask"] = longTensor(attentionMask, longArrayOf(1, 32))

            decoderSession.run(inputs).use { result ->
                val masks = readFloats(result, "pred_masks")
                val scores = readFloats(result, "pred_logits")
                val maskPlane = 288 * 288
                require(masks.size >= 200 * maskPlane && scores.size >= 200) {
                    "Output SAM 3 tidak sesuai dengan kontrak model"
                }
                var best = -1
                var bestScore = 0f
                for (i in 0 until 200) {
                    val score = sigmoid(scores[i])
                    if (score > bestScore) {
                        bestScore = score
                        best = i
                    }
                }
                if (best < 0 || bestScore < 0.25f) {
                    throw IllegalStateException("SAM 3 belum menemukan objek yang cocok. Coba prompt lebih spesifik.")
                }
                return createForeground(source, masks, best * maskPlane)
            }
        } finally {
            inputs.values.forEach { it.close() }
            imageFeatures.forEach { it.fill(0f) }
            textFeatures.fill(0f)
        }
    }

    private fun createForeground(source: Bitmap, masks: FloatArray, offset: Int): Bitmap {
        val pixels = IntArray(288 * 288)
        for (i in pixels.indices) {
            val alpha = (sigmoid(masks[offset + i]) * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = (alpha shl 24) or 0x00FFFFFF
        }
        val mask = Bitmap.createBitmap(pixels, 288, 288, Bitmap.Config.ARGB_8888)
        val scaled = Bitmap.createScaledBitmap(mask, source.width, source.height, true)
        if (scaled !== mask) mask.recycle()
        val sourcePixels = IntArray(source.width * source.height)
        val alphaPixels = IntArray(sourcePixels.size)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        scaled.getPixels(alphaPixels, 0, source.width, 0, 0, source.width, source.height)
        scaled.recycle()
        val output = IntArray(sourcePixels.size)
        for (i in output.indices) {
            val alpha = (alphaPixels[i] ushr 24) and 255
            output[i] = (sourcePixels[i] and 0x00FFFFFF) or (alpha shl 24)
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
        return FloatArray(buffer.remaining()).also { buffer.get(it) }
    }

    private fun sigmoid(value: Float): Float {
        val safe = value.coerceIn(-16f, 16f)
        return (1f / (1f + exp(-safe))).coerceIn(0f, 1f)
    }

    private fun translatePrompt(prompt: String): String {
        val dictionary = mapOf(
            "orang" to "person", "manusia" to "person", "seseorang" to "person",
            "pria" to "man", "cowok" to "man", "wanita" to "woman",
            "perempuan" to "woman", "cewek" to "woman", "anak" to "child",
            "memegang" to "holding", "pegang" to "holding", "menggenggam" to "holding",
            "membawa" to "carrying", "memakai" to "wearing", "mengenakan" to "wearing",
            "berdiri" to "standing", "duduk" to "sitting", "berjalan" to "walking",
            "berlari" to "running", "bermain" to "playing", "membaca" to "reading",
            "menulis" to "writing", "minum" to "drinking", "makan" to "eating",
            "handphone" to "cell phone", "ponsel" to "phone", "hp" to "phone",
            "telepon" to "phone", "kucing" to "cat", "anjing" to "dog",
            "burung" to "bird", "mobil" to "car", "motor" to "motorcycle",
            "sepeda" to "bicycle", "tas" to "bag", "topi" to "hat",
            "baju" to "shirt", "jaket" to "jacket", "sepatu" to "shoes",
            "botol" to "bottle", "gelas" to "glass", "meja" to "table",
            "kursi" to "chair", "pohon" to "tree", "bunga" to "flower",
            "bola" to "ball", "laptop" to "laptop", "kamera" to "camera",
            "kacamata" to "glasses", "payung" to "umbrella", "helm" to "helmet",
            "yang" to "", "sedang" to "", "sebuah" to "", "seorang" to ""
        )
        val normalized = Normalizer.normalize(prompt.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return Regex("[\\p{L}\\p{N}]+|[^\\s\\p{L}\\p{N}]+")
            .findAll(normalized)
            .map { dictionary[it.value] ?: it.value }
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { prompt }
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { decoderSession.close() }
        runCatching { textSession.close() }
        runCatching { visionSession.close() }
    }
}
