package com.vyorasound.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.vyorasound.app.VyoraApplication
import com.vyorasound.app.domain.model.Song
import com.vyorasound.app.network.LyricsRepository
import com.vyorasound.app.presentation.theme.THEME_LIQUID_GLASS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A deliberately small lock-screen companion.
 * It never replaces Keyguard, requests credentials, or covers the bottom unlock-gesture area.
 */
class VyoraLockScreenAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var wm: WindowManager
    private lateinit var keyguard: KeyguardManager
    private var overlay: LinearLayout? = null
    private var songId: String? = null
    private var lyrics: List<Pair<Long, String>> = emptyList()
    private var currentLine = ""
    private var themeId = "default"
    private var accent = 0xFF8872C8.toInt()
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var lyric: TextView
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var cover: ImageView
    private lateinit var card: LinearLayout
    private var positionMs = 0L
    private var expanded = true
    private var windowParams: WindowManager.LayoutParams? = null
    private lateinit var lockMark: TextView
    private lateinit var hideButton: TextView
    private lateinit var expandButton: TextView
    private lateinit var spacer: android.view.View

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        buildOverlay()
        val app = application as VyoraApplication
        val controller = app.container.playerController

        scope.launch {
            app.container.dataStore.selectedThemeFlow.collect { theme ->
                themeId = theme
                applyTheme()
            }
        }
        scope.launch {
            controller.uiState.collect { state ->
                val song = state.currentSong
                positionMs = state.positionMs
                if (song == null) {
                    removeOverlay()
                    return@collect
                }
                if (songId != song.id) {
                    songId = song.id
                    currentLine = ""
                    lyrics = emptyList()
                    title.text = song.title
                    artist.text = song.artist
                    loadCover(song)
                    loadLyrics(song)
                }
                updateLyric(positionMs)
                refreshVisibility()
            }
        }
        scope.launch {
            while (isActive) {
                clock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                date.text = SimpleDateFormat("EEEE, d MMMM", Locale("id", "ID")).format(Date())
                refreshVisibility()
                delay(1000)
            }
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildOverlay() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(10), dp(18), dp(8))
            // Intentionally no full-screen background and no click listener.
            clipChildren = false
            clipToPadding = false
        }
        hideButton = TextView(this).apply {
            text = "⌄  Sembunyikan player"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0x66000000)
                setStroke(dp(1), 0x66FFFFFF)
            }
            setTextColor(Color.WHITE)
            contentDescription = "Sembunyikan player menjadi mini"
            setOnClickListener { setExpanded(false) }
        }
        root.addView(hideButton, LinearLayout.LayoutParams(-2, dp(38)).apply { gravity = Gravity.END })
        expandButton = TextView(this).apply {
            text = "⌃  Buka player lengkap"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(0xDD20251C.toInt())
                setStroke(dp(1), 0x88FFFFFF.toInt())
            }
            setTextColor(Color.WHITE)
            contentDescription = "Tampilkan player lengkap"
            setOnClickListener { setExpanded(true) }
            visibility = android.view.View.GONE
        }
        root.addView(expandButton, LinearLayout.LayoutParams(-2, dp(44)).apply { gravity = Gravity.CENTER })
        lockMark = TextView(this).apply {
            text = "⌑"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(lockMark, LinearLayout.LayoutParams(-1, dp(18)))
        date = TextView(this).apply {
            text = "Hari ini"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        root.addView(date, LinearLayout.LayoutParams(-1, dp(24)))
        clock = TextView(this).apply {
            text = "00:00"
            textSize = 56f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            includeFontPadding = false
        }
        root.addView(clock, LinearLayout.LayoutParams(-1, dp(76)))
        lyric = TextView(this).apply {
            text = "Putar musik untuk menampilkan lirik"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            textAlignment = TextView.TEXT_ALIGNMENT_CENTER
            setTextColor(Color.WHITE)
            maxLines = 4
            includeFontPadding = false
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        root.addView(lyric, LinearLayout.LayoutParams(-1, dp(132)))
        spacer = android.view.View(this)
        root.addView(spacer, LinearLayout.LayoutParams(-1, 0, 1f))

        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = cardBackground()
            elevation = dp(10).toFloat()
        }
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0xFF555555.toInt())
            }
            clipToOutline = true
            contentDescription = "Cover lagu"
        }
        info.addView(cover, LinearLayout.LayoutParams(dp(48), dp(48)))
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        title = label(13f, true)
        artist = label(11f, false)
        labels.addView(title)
        labels.addView(artist)
        info.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(info)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        }
        val controller = (application as VyoraApplication).container.playerController
        controls.addView(control("⏮", "Lagu sebelumnya") { controller.skipToPrevious() }, LinearLayout.LayoutParams(dp(64), dp(42)))
        controls.addView(control("Ⅱ", "Putar atau jeda") { controller.togglePlayPause() }, LinearLayout.LayoutParams(dp(64), dp(42)))
        controls.addView(control("⏭", "Lagu berikutnya") { controller.skipToNext() }, LinearLayout.LayoutParams(dp(64), dp(42)))
        card.addView(controls)
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
            marginStart = dp(2)
            marginEnd = dp(2)
        })
        overlay = root
        applyTheme()
        setExpanded(true)
    }

    private fun label(size: Float, bold: Boolean) = TextView(this).apply {
        textSize = size
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun control(symbol: String, description: String, action: () -> Unit) =
        TextView(this).apply {
            text = symbol
            contentDescription = description
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (themeId == THEME_LIQUID_GLASS) 0xFF303A27.toInt() else Color.WHITE)
            setOnClickListener { action() }
        }

    private fun cardBackground() = if (themeId == THEME_LIQUID_GLASS) {
        GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFF8FBEF.toInt(), 0xFFE2EBD5.toInt(), 0xFFD1DFC0.toInt())
        ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0xCCFFFFFF.toInt()) }
    } else {
        GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(darken(accent, .62f), 0xF20A0A0D.toInt())
        ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0x66FFFFFF) }
    }

    private fun applyTheme() {
        if (!::card.isInitialized) return
        card.background = cardBackground()
        val fg = if (themeId == THEME_LIQUID_GLASS) 0xFF303A27.toInt() else Color.WHITE
        title.setTextColor(fg)
        artist.setTextColor(if (themeId == THEME_LIQUID_GLASS) 0xFF59654A.toInt() else 0xFFD0CAD8.toInt())
        (card.getChildAt(1) as? LinearLayout)?.let { row ->
            for (i in 0 until row.childCount) (row.getChildAt(i) as? TextView)?.setTextColor(fg)
        }
    }

    private fun refreshVisibility() {
        if (!::wm.isInitialized || overlay == null) return
        val shouldShow = keyguard.isKeyguardLocked && songId != null
        if (shouldShow && overlay?.parent == null) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                if (expanded) resources.displayMetrics.heightPixels - dp(112) else dp(190),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 0
            }
            windowParams = params
            runCatching { wm.addView(overlay, params) }.onFailure { removeOverlay() }
        } else if (!shouldShow) {
            removeOverlay()
        }
    }

    private fun setExpanded(value: Boolean) {
        expanded = value
        if (!::hideButton.isInitialized || !::expandButton.isInitialized) return
        hideButton.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        expandButton.visibility = if (expanded) android.view.View.GONE else android.view.View.VISIBLE
        lockMark.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        date.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        clock.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        lyric.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        spacer.visibility = if (expanded) android.view.View.VISIBLE else android.view.View.GONE
        val params = windowParams
        if (params != null && overlay?.parent != null) {
            params.height = if (expanded) resources.displayMetrics.heightPixels - dp(112) else dp(190)
            runCatching { wm.updateViewLayout(overlay, params) }.onFailure { removeOverlay() }
        }
    }

    private fun removeOverlay() {
        overlay?.let { view ->
            if (view.parent != null) runCatching { wm.removeView(view) }
        }
    }

    private fun loadCover(song: Song) {
        scope.launch(Dispatchers.IO) {
            val bitmap = runCatching {
                URL(song.thumbnailUrl).openConnection().apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                }.getInputStream().use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (bitmap != null) withContext(Dispatchers.Main) {
                if (songId == song.id) cover.setImageBitmap(bitmap)
            }
        }
    }

    private fun loadLyrics(song: Song) {
        scope.launch {
            val result = runCatching { LyricsRepository.getLyrics(this@VyoraLockScreenAccessibilityService, song) }.getOrNull()
            if (songId != song.id) return@launch
            val regex = Regex("""\[(\d{2}):(\d{2})(?:[.:](\d{1,3}))?\](.*)""")
            lyrics = result?.syncedLyrics.orEmpty().lineSequence().mapNotNull { raw ->
                val m = regex.matchEntire(raw.trim()) ?: return@mapNotNull null
                val min = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val sec = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val ms = m.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                val text = m.groupValues[4].trim()
                if (text.isBlank()) null else (min * 60000L + sec * 1000L + ms) to text
            }.sortedBy { it.first }.toList()
            if (lyrics.isEmpty()) {
                val plain = result?.plainLyrics.orEmpty().lineSequence().filter { it.isNotBlank() }.take(4).joinToString("\n")
                if (plain.isNotBlank()) lyrics = listOf(0L to plain)
            }
            updateLyric(positionMs)
        }
    }

    private fun updateLyric(position: Long) {
        val line = lyrics.lastOrNull { it.first <= position }?.second
            ?: lyrics.firstOrNull()?.second.orEmpty()
        if (line.isNotBlank() && line != currentLine) {
            currentLine = line
            lyric.animate().cancel()
            lyric.animate().alpha(0f).setDuration(100).withEndAction {
                lyric.text = line
                lyric.animate().alpha(1f).setDuration(180).start()
            }.start()
        }
    }

    private fun darken(color: Int, factor: Float) = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Only react to keyguard/window transitions; never inspect window text or node contents.
        refreshVisibility()
    }

    override fun onInterrupt() {
        removeOverlay()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        removeOverlay()
        scope.cancel()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeOverlay()
        scope.cancel()
        super.onDestroy()
    }
}
