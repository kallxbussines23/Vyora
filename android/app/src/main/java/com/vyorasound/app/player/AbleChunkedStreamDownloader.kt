package com.vyorasound.app.player

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * AbleMusicPlayer-inspired progressive audio transport.
 * Uses independent HTTP Range requests for HTTP 403/404/410 recovery.
 */
object AbleChunkedStreamDownloader {
    private const val CHUNK_SIZE = 256L * 1024L
    private const val MAX_RETRIES = 3

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .writeTimeout(30, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun download(url: String, userAgent: String, outputFile: File) {
        val totalBytes = contentLength(url, userAgent)
        outputFile.parentFile?.mkdirs()
        if (totalBytes <= 0L) {
            downloadSingle(url, userAgent, outputFile)
            return
        }

        var downloaded = 0L
        outputFile.outputStream().buffered().use { output ->
            while (downloaded < totalBytes) {
                val end = minOf(downloaded + CHUNK_SIZE - 1L, totalBytes - 1L)
                var chunkComplete = false
                var lastError: Exception? = null

                for (attempt in 1..MAX_RETRIES) {
                    try {
                        val request = Request.Builder()
                            .url(url)
                            .header("User-Agent", userAgent)
                            .header("Range", "bytes=$downloaded-$end")
                            .header("Connection", "close")
                            .get()
                            .build()
                        client.newCall(request).execute().use { response ->
                            if (response.code == 200 && downloaded == 0L) {
                                val body = response.body ?: throw IOException("Body stream kosong.")
                                body.byteStream().use { input -> input.copyTo(output) }
                                downloaded = totalBytes
                                chunkComplete = true
                            } else {
                                if (response.code != 206) {
                                    throw IOException("HTTP ${response.code} saat mengambil byte range.")
                                }
                                val body = response.body ?: throw IOException("Body range kosong.")
                                val expected = end - downloaded + 1L
                                var received = 0L
                                body.byteStream().use { input ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val count = input.read(buffer)
                                        if (count < 0) break
                                        output.write(buffer, 0, count)
                                        received += count
                                    }
                                }
                                if (received != expected) {
                                    throw IOException("Range tidak lengkap: diterima $received dari $expected byte.")
                                }
                                downloaded += received
                                chunkComplete = true
                            }
                        }
                        if (chunkComplete) break
                    } catch (error: Exception) {
                        lastError = error
                    }
                }
                if (!chunkComplete) {
                    throw IOException("Gagal mengunduh potongan audio setelah $MAX_RETRIES percobaan.", lastError)
                }
            }
        }
        if (!outputFile.isFile || outputFile.length() <= 0L) {
            throw IOException("Hasil unduhan audio kosong.")
        }
    }

    private fun contentLength(url: String, userAgent: String): Long =
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .head()
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.header("Content-Length")?.toLongOrNull() ?: -1L
                else -1L
            }
        }.getOrDefault(-1L)

    private fun downloadSingle(url: String, userAgent: String, outputFile: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} saat mengunduh audio.")
            }
            val body = response.body ?: throw IOException("Body audio kosong.")
            outputFile.outputStream().buffered().use { output ->
                body.byteStream().use { input -> input.copyTo(output) }
            }
        }
        if (!outputFile.isFile || outputFile.length() <= 0L) {
            throw IOException("Hasil unduhan audio kosong.")
        }
    }
}
