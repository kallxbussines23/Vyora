package com.vyorasound.app.service

import android.app.Service
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.vyorasound.app.VyoraApplication
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.network.NetworkModule
import com.squareup.moshi.Moshi
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.max

/**
 * Lightweight, system-wide Vyora playback island.
 * Playback remains owned by MediaSession/PlaybackService; this service only mirrors its state.
 */
class DynamicIslandService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var island: LinearLayout? = null
    private var expanded = false
    private var songId: String? = null
    private var accent = Color.rgb(132, 91, 220)
    private var lyricsLines: List<Pair<Long, String>> = emptyList()
    private var currentLyrics = ""
    private lateinit var artwork: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var lyric: TextView
    private lateinit var controls: LinearLayout
    private lateinit var playPause: TextView
    private lateinit var root: LinearLayout

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        buildIsland()
        val controller = (application as VyoraApplication).container.playerController
        serviceScope.launch {
            controller.uiState.collect { state ->
                val song = state.currentSong
                if (song == null) {
                    removeIsland()
                    return@collect
                }
                if (songId != song.id) {
                    songId = song.id
                    loadArtwork(song)
                    loadLyrics(song)
                }
                title.text = song.title
                artist.text = song.artist
                playPause.text = if (state.isPlaying) "Ⅱ" else "▶"
                updateLyrics(state.positionMs)
                if (island?.parent == null && android.provider.Settings.canDrawOverlays(this@DynamicIslandService)) {
                    showIsland()
                }
            }
        }
    }

    private fun buildIsland() {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(19, 18, 24), Color.rgb(8, 8, 11))
            ).apply { cornerRadius = dp(30).toFloat(); setStroke(dp(1), 0x44FFFFFF) }
            elevation = dp(12).toFloat()
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        artwork = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { cornerRadius = dp(9).toFloat(); setColor(0xFF34313D.toInt()) }
            clipToOutline = true
        }
        top.addView(artwork, LinearLayout.LayoutParams(dp(34), dp(34)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }
        title = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 12f; setTypeface(typeface, android.graphics.Typeface.BLACK)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        artist = TextView(this).apply {
            setTextColor(0xFFB9B4C5.toInt()); textSize = 10f; maxLines = 1
        }
        labels.addView(title)
        labels.addView(artist)
        top.addView(labels, LinearLayout.LayoutParams(0, dp(38), 1f))
        val equalizer = TextView(this).apply {
            text = "▂▅▃▇"; textSize = 12f; setTextColor(0xFFCEB9FF.toInt())
        }
        top.addView(equalizer)
        root.addView(top, LinearLayout.LayoutParams(-1, dp(38)))

        lyric = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BLACK)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        root.addView(lyric, LinearLayout.LayoutParams(-1, dp(25)).apply { topMargin = dp(5) })

        controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        val previous = controlButton("‹") { (application as VyoraApplication).container.playerController.skipToPrevious() }
        playPause = controlButton("Ⅱ") { (application as VyoraApplication).container.playerController.togglePlayPause() }
        val next = controlButton("›") { (application as VyoraApplication).container.playerController.skipToNext() }
        controls.addView(previous, LinearLayout.LayoutParams(dp(52), dp(34)))
        controls.addView(playPause, LinearLayout.LayoutParams(dp(52), dp(34)))
        controls.addView(next, LinearLayout.LayoutParams(dp(52), dp(34)))
        root.addView(controls, LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(3) })

        root.setOnClickListener { setExpanded(!expanded) }
        root.setOnLongClickListener { setExpanded(!expanded); true }
    }

    private fun controlButton(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label; textSize = 19f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setTypeface(typeface, android.graphics.Typeface.BLACK)
            setOnClickListener { action() }
        }

    private fun setExpanded(value: Boolean) {
        expanded = value
        controls.visibility = if (expanded) View.VISIBLE else View.GONE
        lyric.visibility = if (expanded && lyricsLines.isNotEmpty()) View.VISIBLE else View.GONE
        val params = island?.layoutParams as? WindowManager.LayoutParams ?: return
        params.width = if (expanded) (resources.displayMetrics.widthPixels * 0.88f).toInt() else (resources.displayMetrics.widthPixels * 0.56f).toInt()
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        runCatching { windowManager?.updateViewLayout(island, params) }
    }

    private fun showIsland() {
        val view = island ?: root.also { island = it }
        val type = if (android.os.Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.56f).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (resources.displayMetrics.density * 7).toInt()
        }
        runCatching { windowManager?.addView(view, params) }
    }

    private fun removeIsland() {
        island?.let { view -> runCatching { windowManager?.removeView(view) } }
        island = null
    }

    private fun loadArtwork(song: Song) {
        serviceScope.launch(Dispatchers.IO) {
            val bitmap = runCatching {
                URL(song.thumbnailUrl).openStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (bitmap != null) {
                val swatch = runCatching {
                    val palette = Palette.from(bitmap).generate()
                    palette.vibrantSwatch?.rgb ?: palette.darkVibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb ?: palette.dominantSwatch?.rgb
                }.getOrNull()
                withContext(Dispatchers.Main) {
                    artwork.setImageBitmap(bitmap)
                    accent = swatch ?: Color.rgb(132, 91, 220)
                    (root.background as? GradientDrawable)?.colors =
                        intArrayOf(darken(accent, 0.50f), Color.rgb(8, 8, 11))
                    root.background = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(darken(accent, 0.52f), Color.rgb(8, 8, 11))
                    ).apply {
                        cornerRadius = 30f * resources.displayMetrics.density
                        setStroke((resources.displayMetrics.density).toInt().coerceAtLeast(1), 0x55FFFFFF)
                    }
                    lyric.setTextColor(Color.WHITE)
                }
            }
        }
    }

    private fun darken(color: Int, factor: Float): Int = Color.rgb(
        max(0, (Color.red(color) * factor).toInt()),
        max(0, (Color.green(color) * factor).toInt()),
        max(0, (Color.blue(color) * factor).toInt())
    )

    private fun loadLyrics(song: Song) {
        serviceScope.launch {
            val result = runCatching { LyricsRepository.getLyrics(this@DynamicIslandService, song) }.getOrNull()
            val synced = result?.syncedLyrics.orEmpty()
            val regex = Regex("""\[(\d{2}):(\d{2})(?:[.:](\d{1,3}))?\](.*)""")
            lyricsLines = synced.lineSequence().mapNotNull { raw ->
                val match = regex.matchEntire(raw.trim()) ?: return@mapNotNull null
                val mins = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val secs = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val ms = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                val text = match.groupValues[4].trim()
                if (text.isBlank()) null else (mins * 60_000L + secs * 1_000L + ms) to text
            }.sortedBy { it.first }.toList()
            if (lyricsLines.isEmpty()) {
                val plain = result?.plainLyrics.orEmpty().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                lyricsLines = if (plain.isBlank()) emptyList() else listOf(0L to plain)
            }
            lyric.visibility = if (expanded && lyricsLines.isNotEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun updateLyrics(positionMs: Long) {
        val line = lyricsLines.lastOrNull { it.first <= positionMs }?.second
            ?: lyricsLines.firstOrNull()?.second.orEmpty()
        if (line != currentLyrics) {
            currentLyrics = line
            lyric.animate().cancel()
            lyric.animate().translationY(5f).alpha(0f).setDuration(90).withEndAction {
                lyric.text = line
                lyric.animate().translationY(0f).alpha(1f).setDuration(160).start()
            }.start()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        removeIsland()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
