package com.vyorasound.app.service

import android.app.Service
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.vyorasound.app.VyoraApplication
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.presentation.theme.THEME_LIQUID_GLASS
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.max

/**
 * System-wide Vyora island. Playback remains owned by MediaSession/PlaybackService.
 * This overlay only presents artwork and synchronized lyrics.
 */
class DynamicIslandService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var island: LinearLayout? = null
    private var songId: String? = null
    private var accent = Color.rgb(132, 91, 220)
    private var selectedThemeId = "default"
    private var skipPreviousAction: (() -> Unit)? = null
    private var togglePlaybackAction: (() -> Unit)? = null
    private var skipNextAction: (() -> Unit)? = null
    private var lyricsLines: List<Pair<Long, String>> = emptyList()
    private var currentLyrics = ""
    private var expanded = false
    private lateinit var artwork: ImageView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var lyric: TextView
    private lateinit var visibilityButton: TextView
    private lateinit var root: LinearLayout

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        buildIsland()
        serviceScope.launch {
            (application as VyoraApplication).container.dataStore.selectedThemeFlow.collect { theme ->
                selectedThemeId = theme
                root.background = islandBackground()
                val foreground = if (theme == THEME_LIQUID_GLASS) Color.rgb(48, 58, 39) else Color.WHITE
                val secondary = if (theme == THEME_LIQUID_GLASS) Color.rgb(92, 105, 75) else Color.rgb(200, 192, 213)
                title.setTextColor(foreground)
                artist.setTextColor(secondary)
                lyric.setTextColor(foreground)
                visibilityButton.setTextColor(foreground)
            }
        }
        val controller = (application as VyoraApplication).container.playerController
        skipPreviousAction = controller::skipToPrevious
        togglePlaybackAction = controller::togglePlayPause
        skipNextAction = controller::skipToNext
        serviceScope.launch {
            controller.uiState.collect { state ->
                val song = state.currentSong
                if (song == null) {
                    removeIsland()
                    return@collect
                }
                if (songId != song.id) {
                    songId = song.id
                    currentLyrics = ""
                    artwork.setImageDrawable(null)
                    loadArtwork(song)
                    loadLyrics(song)
                }
                title.text = song.title
                artist.text = song.artist
                updateLyrics(state.positionMs)
                if (island?.parent == null &&
                    android.provider.Settings.canDrawOverlays(this@DynamicIslandService)
                ) showIsland()
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildIsland() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(13), dp(6))
            background = islandBackground()
            elevation = dp(18).toFloat()
        }

        artwork = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                cornerRadius = dp(19).toFloat()
                setColor(0xFF292532.toInt())
            }
            clipToOutline = true
            contentDescription = "Cover lagu"
        }
        root.addView(artwork, LinearLayout.LayoutParams(dp(34), dp(34)))

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(2), 0, dp(2))
        }

        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val trackInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        title = TextView(this).apply {
            setTextColor(0xFFF8F5FF.toInt())
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        artist = TextView(this).apply {
            setTextColor(0xFFC8C0D5.toInt())
            textSize = 10f
            typeface = Typeface.DEFAULT
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        trackInfo.addView(title)
        trackInfo.addView(artist)
        heading.addView(trackInfo, LinearLayout.LayoutParams(0, -2, 1f))

        visibilityButton = TextView(this).apply {
            text = "◎"
            textSize = 21f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFE9DFFF.toInt())
            contentDescription = "Perbesar atau perkecil Dynamic Island"
            setPadding(dp(6), dp(2), dp(2), dp(2))
            setOnClickListener { setExpanded(!expanded) }
        }
        heading.addView(visibilityButton, LinearLayout.LayoutParams(dp(36), dp(36)))
        details.addView(heading, LinearLayout.LayoutParams(-1, dp(34)))

        lyric = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            alpha = 1f
        }
        details.addView(
            lyric,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(5)
            }
        )
        root.addView(details, LinearLayout.LayoutParams(0, dp(34), 1f))

        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun transportButton(symbol: String, description: String, action: () -> Unit, size: Int) =
            TextView(this).apply {
                text = symbol
                contentDescription = description
                gravity = Gravity.CENTER
                textSize = if (symbol == "Ⅱ" || symbol == "▶") 17f else 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (selectedThemeId == THEME_LIQUID_GLASS) 0xFF303A27.toInt() else Color.WHITE)
                setOnClickListener { action() }
            }.also { transport.addView(it, LinearLayout.LayoutParams(dp(size), dp(38))) }

        transportButton("◀", "Lagu sebelumnya", { skipPreviousAction?.invoke() }, 30)
        transportButton("Ⅱ", "Putar atau jeda", { togglePlaybackAction?.invoke() }, 34)
        transportButton("▶", "Lagu berikutnya", { skipNextAction?.invoke() }, 30)
        root.addView(transport, LinearLayout.LayoutParams(dp(94), dp(38)))
        root.setOnClickListener { setExpanded(!expanded) }
        setExpanded(false)
    }

    private fun setExpanded(value: Boolean) {
        expanded = value
        val artworkSize = if (expanded) dp(104) else dp(34)
        (artwork.layoutParams as LinearLayout.LayoutParams).also {
            it.width = artworkSize
            it.height = artworkSize
            artwork.layoutParams = it
        }
        root.setPadding(dp(6), dp(5), dp(10), dp(5))
        (root.getChildAt(1).layoutParams as LinearLayout.LayoutParams).also {
            it.height = if (expanded) dp(104) else dp(32)
            it.marginStart = if (expanded) dp(8) else dp(3)
            root.getChildAt(1).layoutParams = it
        }
        artist.visibility = if (expanded) View.VISIBLE else View.GONE
        lyric.visibility = if (expanded && lyricsLines.isNotEmpty()) View.VISIBLE else View.GONE
        root.minimumHeight = if (expanded) dp(116) else dp(42)
        root.requestLayout()
        visibilityButton.text = if (expanded) "◉" else "◎"
        visibilityButton.contentDescription = if (expanded) "Sembunyikan lirik dan perkecil island" else "Tampilkan lirik dan perbesar island"

        val params = island?.layoutParams as? WindowManager.LayoutParams
        if (params != null) {
            params.width = (resources.displayMetrics.widthPixels * (if (expanded) 0.94f else 0.16f)).toInt()
            params.height = if (expanded) dp(116) else dp(42)
            runCatching {
                island?.requestLayout()
                windowManager?.updateViewLayout(island, params)
            }
        }
    }

    private fun islandBackground() = if (selectedThemeId == THEME_LIQUID_GLASS) {
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFF8FBEF.toInt(), 0xFFE2EBD5.toInt(), 0xFFD1DFC0.toInt())
        ).apply {
            cornerRadius = dp(25).toFloat()
            setStroke(dp(1), 0xCCFFFFFF.toInt())
        }
    } else {
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(darken(accent, 0.58f), Color.rgb(10, 9, 14), Color.rgb(6, 6, 9))
        ).apply {
            cornerRadius = dp(25).toFloat()
            setStroke(dp(1), 0x66FFFFFF)
        }
    }

    private fun showIsland() {
        val view = island ?: root.also { island = it }
        val type = if (android.os.Build.VERSION.SDK_INT >= 26) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * (if (expanded) 0.94f else 0.16f)).toInt(),
            if (expanded) dp(116) else dp(42),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(7)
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
                URL(song.thumbnailUrl).openConnection().apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }.getInputStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (bitmap != null) {
                val swatch = runCatching {
                    val palette = Palette.from(bitmap).generate()
                    palette.vibrantSwatch?.rgb ?: palette.darkVibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb ?: palette.dominantSwatch?.rgb
                }.getOrNull()
                withContext(Dispatchers.Main) {
                    if (songId != song.id) return@withContext
                    artwork.setImageBitmap(bitmap)
                    accent = swatch ?: Color.rgb(132, 91, 220)
                    root.background = islandBackground()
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
            val result = runCatching {
                LyricsRepository.getLyrics(this@DynamicIslandService, song)
            }.getOrNull()
            if (songId != song.id) return@launch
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
                val plain = result?.plainLyrics.orEmpty().lineSequence()
                    .firstOrNull { it.isNotBlank() }.orEmpty()
                lyricsLines = if (plain.isBlank()) emptyList() else listOf(0L to plain)
            }
            lyric.visibility = if (expanded && lyricsLines.isNotEmpty()) View.VISIBLE else View.GONE
            if (lyricsLines.isEmpty()) lyric.text = "Lirik tidak tersedia"
        }
    }

    private fun updateLyrics(positionMs: Long) {
        val line = lyricsLines.lastOrNull { it.first <= positionMs }?.second
            ?: lyricsLines.firstOrNull()?.second.orEmpty()
        if (line.isNotBlank() && line != currentLyrics) {
            currentLyrics = line
            lyric.animate().cancel()
            lyric.animate()
                .translationY(dp(7).toFloat())
                .alpha(0f)
                .setDuration(110)
                .withEndAction {
                    lyric.text = line
                    lyric.animate()
                        .translationY(0f)
                        .alpha(1f)
                        .setDuration(210)
                        .start()
                }
                .start()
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
