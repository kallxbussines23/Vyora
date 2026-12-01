package com.vyorasound.app.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.net.URI

data class ResolvedVideoStream(
    val videoId: String,
    val url: String,
    val mimeType: String,
    val userAgent: String,
    val resolution: String
)

/** Resolves a progressive video stream that includes its own audio track.
 * The in-app surface mutes this stream while the existing music player supplies audio,
 * keeping the existing queue/session controls authoritative.
 */
class AbleStyleVideoResolver {
    suspend fun resolve(videoId: String, title: String = "", artist: String = ""): ResolvedVideoStream =
        withContext(Dispatchers.IO) {
            NewPipeRuntime.initialize()
            val direct = runCatching { resolveVideoId(videoId) }.getOrNull()
            if (direct != null) return@withContext direct

            if (title.isBlank()) throw IOException("Video musik tidak tersedia untuk lagu ini")
            val query = listOf(title, artist, "official music video")
                .filter { it.isNotBlank() }
                .joinToString(" ")
            val service = NewPipe.getServiceById(ServiceList.YouTube.serviceId)
            val handler = service.searchQHFactory.fromQuery(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                null
            )
            val search = SearchInfo.getInfo(service, handler)
            val candidates = search.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { item ->
                    val candidateId = Regex("(?:v=|youtu\\.be/)([A-Za-z0-9_-]{11})")
                        .find(item.url)?.groupValues?.getOrNull(1)
                    candidateId?.let { id ->
                        Triple(id, tokenMatchScore(title, item.name), tokenMatchScore(artist, item.name + " " + item.uploaderName))
                    }
                }
                .filter { (_, titleScore, artistScore) ->
                    titleScore >= 0.55f && (artist.isBlank() || artistScore >= 0.20f)
                }
                .sortedByDescending { (_, titleScore, artistScore) -> titleScore * 0.75f + artistScore * 0.25f }

            for ((candidateId, _, _) in candidates.take(8)) {
                val resolved = runCatching { resolveVideoId(candidateId) }.getOrNull()
                if (resolved != null) return@withContext resolved
            }
            throw IOException("Tidak ditemukan video musik yang cocok untuk lagu ini")
        }

    private suspend fun resolveVideoId(videoId: String): ResolvedVideoStream = withContext(Dispatchers.IO) {
        require(videoId.matches(Regex("^[A-Za-z0-9_-]{11}$"))) {
            "ID video YouTube tidak valid"
        }
        NewPipeRuntime.initialize()
        val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$videoId")
        val stream = info.videoStreams.asSequence()
            .filter { video ->
                video.isUrl &&
                    video.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                    !video.isVideoOnly &&
                    video.content.startsWith("https://")
            }
            .maxByOrNull { video ->
                val height = Regex("(\\d+)p").find(video.resolution)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                height * 1_000_000L + video.bitrate.coerceAtLeast(0)
            }
            ?: throw IOException("Video musik tidak tersedia untuk lagu ini")

        val parsed = runCatching { URI(stream.content) }.getOrNull()
        if (parsed?.scheme != "https" || parsed.host.isNullOrBlank()) {
            throw IOException("URL video yang diterima tidak valid")
        }
        val mime = stream.format?.mimeType?.takeIf { it.startsWith("video/") }
            ?: when (stream.format?.suffix?.lowercase()) {
                "webm" -> "video/webm"
                else -> "video/mp4"
            }
        ResolvedVideoStream(
            videoId = videoId,
            url = stream.content,
            mimeType = mime,
            userAgent = NewPipeRuntime.USER_AGENT,
            resolution = stream.resolution
        )
    }

    private fun tokenMatchScore(expected: String, candidate: String): Float {
        val ignored = setOf("official", "music", "video", "audio", "lyrics", "lyric", "hd", "4k", "mv")
        fun tokens(value: String) = value.lowercase()
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 1 && it !in ignored }
            .toSet()
        val wanted = tokens(expected)
        if (wanted.isEmpty()) return 0f
        return wanted.intersect(tokens(candidate)).size.toFloat() / wanted.size
    }
}
