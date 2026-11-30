package com.vyorasound.app.network

import android.content.Context
import com.vyorasound.app.domain.model.Song
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Persistent LRCLIB cache shared by the player, lyrics sheet and offline downloader.
 * Positive entries live for 30 days; not-found results live for 6 hours.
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

            val api = NetworkModule.lrclibApiService
            val duration = (song.durationMs / 1000L).takeIf { it > 0L }?.toInt()
            val exactResponse = api.getLyrics(
                trackName = song.title,
                artistName = song.artist,
                albumName = song.album?.takeIf { it.isNotBlank() },
                durationSeconds = duration
            )
            if (exactResponse.code() == 429 || exactResponse.code() >= 500) {
                throw IOException("LRCLIB sedang membatasi permintaan atau tidak tersedia.")
            }
            var result = exactResponse.body()
                ?.takeIf { exactResponse.isSuccessful }
                ?.takeIf { !it.plainLyrics.isNullOrBlank() || !it.syncedLyrics.isNullOrBlank() }

            if (result == null && (exactResponse.isSuccessful || exactResponse.code() == 404)) {
                val query = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")
                val response = api.searchLyrics(query)
                if (response.code() == 429 || response.code() >= 500) {
                    throw IOException("LRCLIB sedang membatasi permintaan atau tidak tersedia.")
                }
                if (response.isSuccessful) {
                    val candidates = response.body().orEmpty().filter {
                        !it.plainLyrics.isNullOrBlank() || !it.syncedLyrics.isNullOrBlank()
                    }
                    result = candidates.firstOrNull {
                        it.trackName.equals(song.title, ignoreCase = true) &&
                            it.artistName.equals(song.artist, ignoreCase = true)
                    } ?: candidates.firstOrNull()
                }
            }

            val edit = preferences.edit().putLong("time_$key", now)
            if (result != null) {
                edit.putString("data_$key", adapter.toJson(result)).putBoolean("miss_$key", false)
            } else {
                edit.remove("data_$key").putBoolean("miss_$key", true)
            }
            edit.apply()
            result
        }

    private fun cacheKey(song: Song): String {
        val raw = listOf(song.id, song.title, song.artist, song.album.orEmpty()).joinToString("|")
        val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
