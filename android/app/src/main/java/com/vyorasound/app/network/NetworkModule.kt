package com.vyorasound.app.network

import com.vyorasound.app.player.PlaybackDiagnostics
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {
    private const val BASE_URL = "https://music.youtube.com/"
    private const val LRCLIB_BASE_URL = "https://lrclib.net/"
    private const val LRCLIB_APP_ID = "1KOH3uJqxNMrMEb0c5KAq_6cl1oxT_UTLvnKVC03vuc"

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val apiOkHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor { message ->
            PlaybackDiagnostics.d("InnerTubeHTTP | $message")
        }.apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    // Dedicated LRCLIB client. Kept separate so lyrics identification never changes
    // YouTube metadata requests or the existing audio streaming pipeline.
    val lyricsOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(2, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Lrclib-App-Id", LRCLIB_APP_ID)
                    .header("User-Agent", "Vyora/1.0 (Android music player)")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    val lrclibApiService: LrclibApiService by lazy {
        Retrofit.Builder()
            .baseUrl(LRCLIB_BASE_URL)
            .client(lyricsOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(LrclibApiService::class.java)
    }

    val streamOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                val response = chain.proceed(request)
                val range = request.header("Range") ?: "-"
                PlaybackDiagnostics.d(
                    "StreamNetIO | code=${response.code} | range=$range | " +
                        "mime=${response.header("Content-Type") ?: "-"} | " +
                        "len=${response.header("Content-Length") ?: "-"} | " +
                        "url=${PlaybackDiagnostics.redactStreamUrl(request.url.toString())}"
                )
                response
            }
            .build()
    }

    val innerTubeApiService: InnerTubeApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(apiOkHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(InnerTubeApiService::class.java)
    }
}
