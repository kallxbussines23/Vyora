package com.vyorasound.app.repository

import android.content.Context
import android.net.Uri
import com.vyorasound.app.domain.model.PlaybackStream
import com.vyorasound.app.player.PlaybackDiagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NewPipeRequest
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * NewPipeExtractor-based resolver adapted from AbleMusicPlayer's playback extraction path.
 * VYORA keeps its own UI and passes a direct progressive URL to Media3.
 */
class AbleStyleStreamResolver(
    context: Context,
    private val fallbackResolver: AudioStreamResolver = YtDlpStreamResolver(context)
) : AudioStreamResolver {
    private val newPipeResolver = NewPipeAudioStreamResolver()

    override suspend fun resolve(videoId: String, visitorData: String): PlaybackStream {
        try {
            return newPipeResolver.resolve(videoId, visitorData)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (newPipeError: Exception) {
            PlaybackDiagnostics.w(
                "AbleStyleResolverFallback | videoId=$videoId | " +
                    "reason=${newPipeError.message ?: newPipeError.javaClass.simpleName}"
            )
            return fallbackResolver.resolve(videoId, visitorData)
        }
    }
}

private class NewPipeAudioStreamResolver : AudioStreamResolver {
    override suspend fun resolve(videoId: String, visitorData: String): PlaybackStream =
        withContext(Dispatchers.IO) {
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
            val parsedUrl = Uri.parse(streamUrl)
            if (parsedUrl.scheme != "https" || parsedUrl.host.isNullOrBlank()) {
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

            val expiresAt = parsedUrl.getQueryParameter("expire")
                ?.toLongOrNull()
                ?.times(1000L)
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
                clientName = "newpipe-extractor",
                originHeader = null,
                httpHeaders = mapOf("User-Agent" to NewPipeRuntime.USER_AGENT)
            )
        }
}

private object NewPipeRuntime {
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

        val builder = okhttp3.Request.Builder().url(url).method(method, body)
        builder.header("User-Agent", NewPipeRuntime.USER_AGENT)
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
