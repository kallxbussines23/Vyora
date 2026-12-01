package com.vyorasound.app.network

import com.vyorasound.app.data.dto.BrowseRequestDto
import com.vyorasound.app.data.dto.NextRequestDto
import com.vyorasound.app.data.dto.toContextDto
import com.vyorasound.app.data.parser.InnerTubeJsonParser
import com.vyorasound.app.domain.model.Song
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Best-effort adapters. A failed source is skipped without stopping the chain. */
internal object ExternalLyricsProviders {
    private val client get() = NetworkModule.apiOkHttpClient

    fun fetchBetterLyricsTtml(song: Song): LrclibTrackDto? {
        val url = "https://api.betterlyrics.org/getLyrics".toHttpUrl().newBuilder()
            .addQueryParameter("s", song.title)
            .addQueryParameter("a", song.artist)
            .addQueryParameter("al", song.album.orEmpty())
            .addQueryParameter("d", (song.durationMs / 1000L).coerceAtLeast(0L).toString())
            .addQueryParameter("videoId", song.id)
            .build()
        val json = getJson(url.toString()) ?: return null
        val ttml = json.optString("ttml").takeIf { it.isNotBlank() } ?: return null
        val lrc = ttmlToLrc(ttml)
        return lrcResult(song, "Better Lyrics · TTML", lrc)
    }

    fun fetchBetterLyricsKugou(song: Song): LrclibTrackDto? {
        val url = "https://api.betterlyrics.org/kugou/getLyrics".toHttpUrl().newBuilder()
            .addQueryParameter("s", song.title)
            .addQueryParameter("a", song.artist)
            .addQueryParameter("al", song.album.orEmpty())
            .addQueryParameter("d", (song.durationMs / 1000L).coerceAtLeast(0L).toString())
            .build()
        val json = getJson(url.toString()) ?: return null
        val raw = json.optString("lyrics").takeIf { it.isNotBlank() }
            ?: json.optString("ttml").takeIf { it.isNotBlank() }
            ?: return null
        val lrc = if (raw.trimStart().startsWith("<")) ttmlToLrc(raw) else raw
        return lrcResult(song, "Better Lyrics · KuGou", lrc)
    }

    fun fetchLyricsPlus(song: Song): LrclibTrackDto? {
        val bases = listOf(
            "https://lyrics-api.binimum.org",
            "https://lyricsplus.binimum.org",
            "https://lyricsplus-seven.vercel.app",
            "https://lyricsplus.prjktla.workers.dev"
        )
        for (base in bases) {
            val url = (base + "/v2/lyrics/get").toHttpUrl().newBuilder()
                .addQueryParameter("title", song.title)
                .addQueryParameter("artist", song.artist)
                .addQueryParameter("album", song.album.orEmpty())
                .addQueryParameter("duration", (song.durationMs / 1000.0).toString())
                .build()
            val json = getJson(url.toString()) ?: continue
            val synced = findLyricsString(json, listOf("syncedLyrics", "lyrics", "lrc", "content"))
            if (!synced.isNullOrBlank()) {
                val normalized = if (synced.trimStart().startsWith("<")) ttmlToLrc(synced) else synced
                lrcResult(song, "LyricsPlus", normalized)?.let { return it }
            }
            val plain = findLyricsString(json, listOf("plainLyrics", "text"))
            if (!plain.isNullOrBlank()) {
                return LrclibTrackDto(
                    trackName = song.title, artistName = song.artist,
                    plainLyrics = plain, provider = "LyricsPlus"
                )
            }
        }
        return null
    }

    fun fetchPaxsenixYoutube(song: Song): LrclibTrackDto? {
        val url = "https://lyrics.paxsenix.org/youtube/lyrics".toHttpUrl().newBuilder()
            .addQueryParameter("videoId", song.id)
            .build()
        val json = getJson(url.toString()) ?: return null
        val synced = findLyricsString(json, listOf("syncedLyrics", "lyrics", "lrc", "content"))
        if (!synced.isNullOrBlank()) {
            return lrcResult(song, "Paxsenix · YouTube", synced)
                ?: LrclibTrackDto(trackName = song.title, artistName = song.artist, plainLyrics = synced, provider = "Paxsenix")
        }
        val plain = findLyricsString(json, listOf("plainLyrics", "text"))
        return plain?.takeIf { it.isNotBlank() }?.let {
            LrclibTrackDto(trackName = song.title, artistName = song.artist, plainLyrics = it, provider = "Paxsenix")
        }
    }

    suspend fun fetchYouTubeMusic(song: Song): LrclibTrackDto? {
        val profile = InnerTubeClientConfig.webRemix
        val nextResponse = NetworkModule.innerTubeApiService.next(
            profile.buildHeaders(),
            NextRequestDto(context = profile.toContextDto(), videoId = song.id)
        )
        if (!nextResponse.isSuccessful) return null
        val nextJson = nextResponse.body()?.string().orEmpty()
        if (nextJson.isBlank()) return null
        val lyricsBrowseId = InnerTubeJsonParser.parseWatchNext(nextJson).lyricsBrowseId ?: return null
        val lyricsResponse = NetworkModule.innerTubeApiService.browse(
            profile.buildHeaders(),
            BrowseRequestDto(context = profile.toContextDto(), browseId = lyricsBrowseId)
        )
        if (!lyricsResponse.isSuccessful) return null
        val lyricsJson = lyricsResponse.body()?.string().orEmpty()
        val lyrics = InnerTubeJsonParser.parseLyrics(lyricsJson)?.takeIf { it.isNotBlank() } ?: return null
        return LrclibTrackDto(
            trackName = song.title, artistName = song.artist,
            plainLyrics = lyrics, provider = "YouTube Music"
        )
    }

    private fun getJson(url: String): JSONObject? = runCatching {
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Vyora/1.0 (Android)")
            .get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            JSONObject(response.body?.string().orEmpty())
        }
    }.getOrNull()

    private fun findLyricsString(json: JSONObject, keys: List<String>): String? {
        for (key in keys) {
            val value = json.opt(key)
            if (value is String && value.isNotBlank()) return value
            if (value is JSONObject) {
                val nested = findLyricsString(value, keys + listOf("text", "value", "body"))
                if (!nested.isNullOrBlank()) return nested
            }
            if (value is JSONArray) {
                val lines = buildList {
                    for (i in 0 until value.length()) {
                        val item = value.optJSONObject(i) ?: continue
                        val text = item.optString("text").ifBlank { item.optString("line") }
                        if (text.isNotBlank()) add(text)
                    }
                }
                if (lines.isNotEmpty()) return lines.joinToString("\n")
            }
        }
        val data = json.optJSONObject("data")
        return if (data != null) findLyricsString(data, keys) else null
    }

    private fun lrcResult(song: Song, provider: String, raw: String): LrclibTrackDto? {
        val clean = raw.trim().takeIf { it.isNotBlank() } ?: return null
        val hasTimestamp = Regex("""(?m)^\[\d{2}:\d{2}(?:[.:]\d{1,3})?]""").containsMatchIn(clean)
        return if (hasTimestamp) {
            LrclibTrackDto(trackName = song.title, artistName = song.artist, syncedLyrics = clean, provider = provider)
        } else {
            LrclibTrackDto(trackName = song.title, artistName = song.artist, plainLyrics = clean, provider = provider)
        }
    }

    private fun ttmlToLrc(ttml: String): String {
        val paragraph = Regex("""<p\b([^>]*)>(.*?)</p>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val begin = Regex("""begin\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        return paragraph.findAll(ttml).mapNotNull { match ->
            val timestamp = begin.find(match.groupValues[1])?.groupValues?.getOrNull(1) ?: return@mapNotNull null
            val millis = parseTtmlTime(timestamp) ?: return@mapNotNull null
            val text = match.groupValues[2]
                .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""<[^>]+>"""), "")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .trim()
            if (text.isBlank()) null else {
                val stamp = "[" + String.format(Locale.US, "%02d:%02d.%02d", millis / 60000, (millis / 1000) % 60, (millis % 1000) / 10) + "]"
                stamp + text
            }
        }.toList().joinToString("\n")
    }

    private fun parseTtmlTime(value: String): Long? = runCatching {
        val parts = value.split(":")
        when (parts.size) {
            3 -> {
                val seconds = parts[2].toDouble()
                ((parts[0].toLong() * 3600 + parts[1].toLong() * 60) * 1000L) + (seconds * 1000).toLong()
            }
            1 -> (parts[0].removeSuffix("s").toDouble() * 1000).toLong()
            else -> null
        }
    }.getOrNull()
}
