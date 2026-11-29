package com.vyorasound.app.player

import android.content.Context
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.NetworkModule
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

class OfflineMusicStore(context: Context) {
    private val appContext = context.applicationContext
    private val directory = File(appContext.filesDir, "offline_music").apply { mkdirs() }
    private val preferences = appContext.getSharedPreferences("vyora_offline_music", Context.MODE_PRIVATE)
    private val songAdapter = NetworkModule.moshi.adapter(Song::class.java)
    private val mutableTracks = MutableStateFlow(loadTracks())
    val tracks: StateFlow<List<OfflineTrack>> = mutableTracks.asStateFlow()

    suspend fun download(song: Song, url: String, mimeHint: String?, userAgent: String?): OfflineTrack =
        withContext(Dispatchers.IO) {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                requestMethod = "GET"
                userAgent?.takeIf { it.isNotBlank() }?.let { setRequestProperty("User-Agent", it) }
            }
            try {
                val status = connection.responseCode
                require(status in 200..299) { "Server unduhan merespons HTTP $status." }

                val responseMime = connection.contentType?.substringBefore(';')?.lowercase()
                val hintedMime = mimeHint?.substringBefore(';')?.lowercase()
                val audioMime = responseMime?.takeIf { it.startsWith("audio/") }
                    ?: hintedMime?.takeIf { it.startsWith("audio/") }
                require(
                    responseMime == null ||
                        responseMime.startsWith("audio/") ||
                        responseMime == "application/octet-stream" ||
                        audioMime != null
                ) { "Sumber yang diterima bukan file audio." }

                val extension = when (audioMime) {
                    "audio/mp4", "audio/x-m4a" -> ".m4a"
                    "audio/mpeg", "audio/mp3" -> ".mp3"
                    "audio/ogg" -> ".ogg"
                    "audio/webm" -> ".webm"
                    else -> ".m4a"
                }
                val key = songKey(song.id)
                val destination = File(directory, key + extension)
                val temporary = File(directory, key + extension + ".part")

                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                require(temporary.length() > 0L) { "File unduhan kosong." }
                directory.listFiles()
                    ?.filter { it.name.startsWith(key) && it != temporary }
                    ?.forEach { it.delete() }
                check(temporary.renameTo(destination)) { "Gagal menyimpan file ke penyimpanan Vyora." }

                preferences.edit()
                    .putString("song_" + key, songAdapter.toJson(song))
                    .putString("file_" + key, destination.name)
                    .apply()

                val track = OfflineTrack(song, destination.absolutePath)
                mutableTracks.value = loadTracks()
                track
            } finally {
                connection.disconnect()
            }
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
