package com.vyorasound.app.network

import android.content.Context
import com.vyorasound.app.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Multi-source lyrics chain with persistent cache.
 * Synchronized sources are preferred; YouTube Music plain lyrics remain a fallback.
 */
object LyricsRepository {
    private const val PREFS = "vyora_lyrics_cache"
    private const val POSITIVE_TTL = 30L * 24L * 60L * 60L * 1000L
    private const val NEGATIVE_TTL = 6L * 60L * 60L * 1000L
    private val mutex = Mutex()

    suspend fun getLyrics(context: Context, song: Song, forceRefresh: Boolean = false): LrclibTrackDto? =
        mutex.withLock {
            val preferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val key = cacheKey(song)
            val adapter = NetworkModule.moshi.adapter(LrclibTrackDto::class.java)
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                val cachedAt = preferences.getLong("time_$key", 0L)
                val cachedJson = preferences.getString("data_$key", null)
                val cachedMiss = preferences.getBoolean("miss_$key", false)
                val ttl = if (cachedMiss) NEGATIVE_TTL else POSITIVE_TTL
                if (cachedAt > 0L && now - cachedAt < ttl) {
                    if (cachedMiss) return null
                    cachedJson?.let { json -> adapter.fromJson(json)?.let { return it } }
                }
            }

            val candidates = coroutineScope {
                listOf(
                    async { safeProvider { withContext(Dispatchers.IO) { ExternalLyricsProviders.fetchBetterLyricsTtml(song) } } },
                    async { safeProvider { withContext(Dispatchers.IO) { ExternalLyricsProviders.fetchBetterLyricsKugou(song) } } },
                    async { safeProvider { withContext(Dispatchers.IO) { ExternalLyricsProviders.fetchLyricsPlus(song) } } },
                    async { safeProvider { fetchLrclib(song) } },
                    async { safeProvider { withContext(Dispatchers.IO) { ExternalLyricsProviders.fetchPaxsenixYoutube(song) } } },
                    async { safeProvider { withContext(Dispatchers.IO) { ExternalLyricsProviders.fetchYouTubeMusic(song) } } }
                ).awaitAll().filterNotNull()
            }

            // A synced result is more useful for the live player. If no source has
            // timing data, keep the first validated plain-text result as fallback.
            val result = candidates.firstOrNull { !it.syncedLyrics.isNullOrBlank() }
                ?: candidates.firstOrNull { it.provider == "YouTube Music" && !it.plainLyrics.isNullOrBlank() }
                ?: candidates.firstOrNull { !it.plainLyrics.isNullOrBlank() }

            val edit = preferences.edit().putLong("time_$key", now)
            if (result != null) {
                edit.putString("data_$key", adapter.toJson(result)).putBoolean("miss_$key", false)
            } else {
                edit.remove("data_$key").putBoolean("miss_$key", true)
            }
            edit.apply()
            result
        }

    private suspend fun safeProvider(block: suspend () -> LrclibTrackDto?): LrclibTrackDto? =
        try {
            block()?.takeIf { !it.plainLyrics.isNullOrBlank() || !it.syncedLyrics.isNullOrBlank() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private suspend fun fetchLrclib(song: Song): LrclibTrackDto? {
        val api = NetworkModule.lrclibApiService
        val duration = (song.durationMs / 1000L).takeIf { it > 0L }?.toInt()
        val exactResponse = api.getLyrics(
            trackName = song.title,
            artistName = song.artist,
            albumName = song.album?.takeIf { it.isNotBlank() },
            durationSeconds = duration
        )
        var result = exactResponse.body()
            ?.takeIf { exactResponse.isSuccessful }
            ?.takeIf { !it.plainLyrics.isNullOrBlank() || !it.syncedLyrics.isNullOrBlank() }
        if (result == null && (exactResponse.isSuccessful || exactResponse.code() == 404)) {
            val query = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")
            val response = api.searchLyrics(query)
            if (response.isSuccessful) {
                val candidates = response.body().orEmpty().filter {
                    !it.plainLyrics.isNullOrBlank() || !it.syncedLyrics.isNullOrBlank()
                }
                result = candidates.firstOrNull {
                    it.trackName.equals(song.title, ignoreCase = true) &&
                        it.artistName.equals(song.artist, ignoreCase = true)
                }
            }
        }
        return result?.copy(provider = "LRCLIB")
    }

    private fun cacheKey(song: Song): String {
        val raw = listOf(song.id, song.title, song.artist, song.album.orEmpty()).joinToString("|")
        val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
