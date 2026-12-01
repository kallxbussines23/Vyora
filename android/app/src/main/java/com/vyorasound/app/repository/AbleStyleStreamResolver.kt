package com.vyorasound.app.repository

import com.vyorasound.app.domain.model.PlaybackStream
import com.vyorasound.app.player.PlaybackDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NewPipeRequest
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * NewPipeExtractor playback adapter inspired by AbleMusicPlayer's extraction path.
 * VYORA passes the selected progressive audio URL to its existing Media3 player.
 */
class AbleStyleStreamResolver {
    suspend fun resolve(videoId: String): PlaybackStream = withContext(Dispatchers.IO) {
        require(videoId.matches(Regex("^[A-Za-z0-9_-]{11}$"))) {
            "Invalid YouTube video ID"
        }
        NewPipeRuntime.initialize()
        PlaybackDiagnostics.i("AbleStyleResolveStart | videoId=$videoId")

        val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$videoId")
        val stream = info.audioStreams
            .asSequence()
            .filter { audio ->
                audio.isUrl &&
                    audio.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                    audio.content.startsWith("https://")
            }
            .maxByOrNull { it.averageBitrate.coerceAtLeast(0) }
            ?: throw IOException("NewPipe tidak menemukan audio progressive yang dapat diputar")

        val streamUrl = stream.content
        val parsedUrl = runCatching { URI(streamUrl) }.getOrNull()
        if (parsedUrl == null || parsedUrl.scheme != "https" || parsedUrl.host.isNullOrBlank()) {
            throw IOException("NewPipe mengembalikan URL audio yang tidak valid")
        }

        val mimeType = stream.format?.mimeType?.takeIf { it.startsWith("audio/") }
            ?: when (stream.format?.suffix?.lowercase()) {
                "m4a", "mp4" -> "audio/mp4"
                "webm", "opus" -> "audio/webm"
                "mp3" -> "audio/mpeg"
                "ogg" -> "audio/ogg"
                else -> "application/octet-stream"
            }
        val expirySeconds = parsedUrl.rawQuery
            ?.split("&")
            ?.firstOrNull { it.startsWith("expire=") }
            ?.substringAfter("=")
            ?.toLongOrNull()
        val expiresAt = expirySeconds?.times(1000L)
            ?: (System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(10))

        PlaybackDiagnostics.i(
            "AbleStyleResolveSuccess | videoId=$videoId | itag=${stream.itag} | " +
                "bitrate=${stream.averageBitrate} | mime=$mimeType | host=${parsedUrl.host}"
        )

        PlaybackStream(
            videoId = videoId,
            streamUrl = streamUrl,
            mimeType = mimeType,
            bitrate = stream.averageBitrate.coerceAtLeast(0),
            userAgent = NewPipeRuntime.USER_AGENT,
            expiresAtMs = expiresAt,
            isHls = false,
            itag = stream.itag,
            codecs = stream.codec,
            audioQuality = stream.quality,
            contentLength = null,
            clientName = "newpipe-extractor"
        )
    }
}

object NewPipeRuntime {
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"

    private val initMutex = Mutex()
    @Volatile private var initialized = false

    suspend fun initialize() {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            NewPipe.init(NewPipeOkHttpDownloader())
            initialized = true
            PlaybackDiagnostics.i("NewPipeExtractorInitialized")
        }
    }
}

private class NewPipeOkHttpDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: NewPipeRequest): NewPipeResponse {
        val method = request.httpMethod()
        val url = request.url()
        var body: RequestBody? = request.dataToSend()?.toRequestBody(null, 0)
        if (method.equals("GET", ignoreCase = true) || method.equals("HEAD", ignoreCase = true)) {
            body = null
        }

        val builder = okhttp3.Request.Builder()
            .url(url)
            .method(method, body)
            .header("User-Agent", NewPipeRuntime.USER_AGENT)
        request.headers().forEach { (name, values) ->
            if (values.isNotEmpty()) {
                builder.removeHeader(name)
                values.filterNotNull().forEach { value -> builder.addHeader(name, value) }
            }
        }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("YouTube requested a reCAPTCHA challenge", url)
            }
            return NewPipeResponse(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string().orEmpty(),
                response.request.url.toString()
            )
        }
    }
}




internal object VideoNewPipeBridge {
    const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36"
    suspend fun initialize() {
        NewPipeRuntime.initialize()
    }
}
