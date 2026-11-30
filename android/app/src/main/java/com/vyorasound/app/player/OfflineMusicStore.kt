package com.vyorasound.app.player

import android.content.Context
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.NetworkModule
import com.vyorasound.app.network.LyricsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class OfflineTrack(
    val song: Song,
    val filePath: String
)

data class OfflineDownloadProgress(
    val song: Song,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

class OfflineMusicStore(context: Context) {
    private val appContext = context.applicationContext
    private val directory = File(appContext.filesDir, "offline_music").apply { mkdirs() }
    private val preferences = appContext.getSharedPreferences("vyora_offline_music", Context.MODE_PRIVATE)
    private val songAdapter = NetworkModule.moshi.adapter(Song::class.java)
    private val mutableTracks = MutableStateFlow(loadTracks())
    val tracks: StateFlow<List<OfflineTrack>> = mutableTracks.asStateFlow()

    suspend fun download(
        song: Song,
        url: String,
        mimeHint: String?,
        userAgent: String?,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): OfflineTrack = withContext(Dispatchers.IO) {
        val key = songKey(song.id)
        val extension = when (mimeHint?.substringBefore(';')?.lowercase()) {
            "audio/mp4", "audio/x-m4a" -> ".m4a"
            "audio/mpeg", "audio/mp3" -> ".mp3"
            "audio/ogg" -> ".ogg"
            "audio/webm" -> ".webm"
            else -> ".m4a"
        }
        val temporary = File(directory, key + extension + ".part")
        var expectedTotal = -1L
        var lastError: Exception? = null

        for (attempt in 0 until 5) {
            var connection: HttpURLConnection? = null
            try {
                val offset = if (temporary.exists()) temporary.length() else 0L
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 25000
                    readTimeout = 90000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                    userAgent?.takeIf { it.isNotBlank() }?.let { setRequestProperty("User-Agent", it) }
                    if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
                    setRequestProperty("Accept-Encoding", "identity")
                    setRequestProperty("Connection", "keep-alive")
                }

                val status = connection.responseCode
                if (status == HttpURLConnection.HTTP_REQUESTED_RANGE_NOT_SATISFIABLE) {
                    val range = connection.getHeaderField("Content-Range").orEmpty()
                    val total = range.substringAfterLast('/', "").toLongOrNull() ?: -1L
                    if (offset > 0L && total == offset) {
                        expectedTotal = total
                        break
                    }
                    throw java.io.IOException("Server menolak melanjutkan unduhan (HTTP 416).")
                }
                if (status !in 200..299) {
                    val retryable = status == 408 || status == 429 || status >= 500
                    if (!retryable) throw IllegalStateException("Server unduhan merespons HTTP $status.")
                    throw java.io.IOException("Koneksi unduhan sementara gagal (HTTP $status).")
                }

                val responseMime = connection.contentType?.substringBefore(';')?.lowercase()
                val hintedMime = mimeHint?.substringBefore(';')?.lowercase()
                val audioMime = responseMime?.takeIf { it.startsWith("audio/") }
                    ?: hintedMime?.takeIf { it.startsWith("audio/") }
                require(
                    responseMime == null || responseMime.startsWith("audio/") ||
                        responseMime == "application/octet-stream" || audioMime != null
                ) { "Sumber yang diterima bukan file audio." }

                val append = offset > 0L && status == HttpURLConnection.HTTP_PARTIAL
                if (offset > 0L && !append) temporary.delete()
                val contentRange = connection.getHeaderField("Content-Range").orEmpty()
                val rangeTotal = contentRange.substringAfterLast('/', "").toLongOrNull() ?: -1L
                val responseLength = connection.contentLengthLong
                expectedTotal = when {
                    rangeTotal > 0L -> rangeTotal
                    responseLength > 0L -> (if (append) temporary.length() else 0L) + responseLength
                    else -> -1L
                }

                var downloadedBytes = if (append) temporary.length() else 0L
                onProgress(downloadedBytes, expectedTotal)
                connection.inputStream.use { input ->
                    java.io.BufferedOutputStream(
                        java.io.FileOutputStream(temporary, append), 64 * 1024
                    ).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var count: Int
                        while (input.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                            downloadedBytes += count
                            onProgress(downloadedBytes, expectedTotal)
                        }
                    }
                }
                if (expectedTotal > 0L && temporary.length() < expectedTotal) {
                    throw java.io.IOException("Unduhan belum lengkap; melanjutkan dari " + temporary.length() + " byte.")
                }
                if (expectedTotal > 0L && temporary.length() > expectedTotal) {
                    throw java.io.IOException("Ukuran unduhan melebihi ukuran file yang dilaporkan server.")
                }
                if (temporary.length() > 0L) break
                throw java.io.IOException("File unduhan kosong.")
            } catch (error: Exception) {
                lastError = error
                val completeDespiteReset = expectedTotal > 0L && temporary.length() == expectedTotal
                if (completeDespiteReset) break
                if (error !is java.io.IOException || attempt == 4) throw error
                kotlinx.coroutines.delay(700L * (attempt + 1))
            } finally {
                connection?.disconnect()
            }
        }

        check(temporary.isFile && temporary.length() > 0L) {
            lastError?.message ?: "Unduhan tidak menghasilkan file."
        }
        if (expectedTotal > 0L) {
            check(temporary.length() == expectedTotal) {
                "File belum lengkap (" + temporary.length() + " / " + expectedTotal + " byte)."
            }
        }

        val finalDestination = File(directory, key + extension)
        directory.listFiles()?.filter { it.name.startsWith(key) && it != temporary }?.forEach { it.delete() }
        check(temporary.renameTo(finalDestination)) { "Gagal menyimpan file ke penyimpanan Vyora." }

        runCatching { LyricsRepository.getLyrics(appContext, song) }
        preferences.edit()
            .putString("song_" + key, songAdapter.toJson(song))
            .putString("file_" + key, finalDestination.name)
            .apply()
        val track = OfflineTrack(song, finalDestination.absolutePath)
        mutableTracks.value = loadTracks()
        track
    }

    fun delete(songId: String) {
        val key = songKey(songId)
        preferences.getString("file_" + key, null)?.let { File(directory, it).delete() }
        preferences.edit().remove("file_" + key).remove("song_" + key).apply()
        mutableTracks.value = loadTracks()
    }

    private fun loadTracks(): List<OfflineTrack> {
        return preferences.all.keys
            .filter { it.startsWith("song_") }
            .mapNotNull { preferenceKey ->
                runCatching {
                    val key = preferenceKey.removePrefix("song_")
                    val filename = preferences.getString("file_" + key, null) ?: return@runCatching null
                    val json = preferences.getString(preferenceKey, null) ?: return@runCatching null
                    val file = File(directory, filename)
                    if (!file.isFile || file.length() <= 0L) return@runCatching null
                    val song = songAdapter.fromJson(json) ?: return@runCatching null
                    OfflineTrack(song, file.absolutePath)
                }.getOrNull()
            }
            .sortedBy { it.song.title.lowercase() }
    }

    private fun songKey(id: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
