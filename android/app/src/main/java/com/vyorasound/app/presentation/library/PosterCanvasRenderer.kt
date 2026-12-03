package com.vyorasound.app.presentation.library

import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.vyorasound.app.domain.model.Song
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Shared 1080px design-space renderer for identical preview and PNG output. */
internal object PosterCanvasRenderer {
    private const val DESIGN_WIDTH = 1080f
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    fun photoDestination(width: Float, height: Float, sourceWidth: Int, sourceHeight: Int,
        fitPhoto: Boolean, panX: Float, panY: Float): RectF {
        if (sourceWidth <= 0 || sourceHeight <= 0 || width <= 0f || height <= 0f) return RectF(0f, 0f, width, height)
        val scale = if (fitPhoto) min(width / sourceWidth, height / sourceHeight) else max(width / sourceWidth, height / sourceHeight)
        val drawWidth = sourceWidth * scale
        val drawHeight = sourceHeight * scale
        val horizontalSpace = width - drawWidth
        val verticalSpace = height - drawHeight
        val left = horizontalSpace / 2f + if (fitPhoto) panX.coerceIn(-1f, 1f) * max(0f, horizontalSpace) * 0.45f
            else -panX.coerceIn(-1f, 1f) * max(0f, -horizontalSpace) * 0.45f
        val top = verticalSpace / 2f + if (fitPhoto) panY.coerceIn(-1f, 1f) * max(0f, verticalSpace) * 0.45f
            else -panY.coerceIn(-1f, 1f) * max(0f, -verticalSpace) * 0.45f
        return RectF(left, top, left + drawWidth, top + drawHeight)
    }

    fun render(source: Bitmap, songs: List<Song>, panX: Float, panY: Float, covers: Map<String, Bitmap?>,
        foreground: Bitmap?, posterRatio: Float, fitPhoto: Boolean, coverScale: Float,
        frontSongIds: Set<String>, coverOffsets: Map<String, Pair<Float, Float>> = emptyMap()): Bitmap {
        val ratio = posterRatio.coerceIn(0.5625f, 1f)
        val width = 1080
        val height = (width / ratio).roundToInt()
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(output), width.toFloat(), height.toFloat(), source, songs, covers, foreground,
            panX, panY, ratio, fitPhoto, coverScale, frontSongIds, coverOffsets)
        return output
    }

    fun draw(destination: Canvas, viewWidth: Float, viewHeight: Float, source: Bitmap?, songs: List<Song>,
        covers: Map<String, Bitmap?>, foreground: Bitmap?, panX: Float, panY: Float, posterRatio: Float,
        fitPhoto: Boolean, coverScale: Float, frontSongIds: Set<String>, coverOffsets: Map<String, Pair<Float, Float>> = emptyMap()) {
        if (viewWidth <= 0f || viewHeight <= 0f) return
        val ratio = posterRatio.coerceIn(0.5625f, 1f)
        val referenceHeight = DESIGN_WIDTH / ratio
        destination.save()
        destination.scale(viewWidth / DESIGN_WIDTH, viewHeight / referenceHeight)
        destination.clipRect(0f, 0f, DESIGN_WIDTH, referenceHeight)
        destination.drawColor(0xFF08090D.toInt())

        if (source != null) {
            val photoRect = photoDestination(DESIGN_WIDTH, referenceHeight, source.width, source.height, fitPhoto, panX, panY)
            destination.drawBitmap(source, null, photoRect, bitmapPaint)
        }
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, referenceHeight * 0.34f, 0f, referenceHeight,
                intArrayOf(0x08000000, 0x00000000, 0xB8000000.toInt()),
                floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP)
        }
        destination.drawRect(0f, 0f, DESIGN_WIDTH, referenceHeight, shade)
        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 34f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 5f; setShadowLayer(10f, 0f, 3f, 0x99000000.toInt())
        }
        destination.drawText("VYORA", 58f, 92f, brand)

        drawCardLayer(destination, songs, covers, referenceHeight, coverScale, frontSongIds, coverOffsets, false)
        if (foreground != null) {
            val foregroundRect = source?.let {
                photoDestination(DESIGN_WIDTH, referenceHeight, it.width, it.height, fitPhoto, panX, panY)
            } ?: RectF(0f, 0f, DESIGN_WIDTH, referenceHeight)
            destination.drawBitmap(foreground, null, foregroundRect, bitmapPaint)
        }
        drawCardLayer(destination, songs, covers, referenceHeight, coverScale, frontSongIds, coverOffsets, true)

        destination.drawRect(0f, referenceHeight - 58f, DESIGN_WIDTH, referenceHeight,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD90A0B10.toInt() })
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 31f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        destination.drawText("◉  Vyora", 58f, referenceHeight - 18f, footer)
        destination.restore()
    }

    private data class CardPlacement(
        val rect: RectF,
        val tiltX: Float,
        val tiltY: Float,
        val rotation: Float
    )

    /**
     * Album cards use a consistent tall player-card proportion: square artwork
     * first, then readable metadata and playback controls below it.
     *
     * 1: one balanced right-side card.
     * 2: separated diagonal pair, avoiding a cramped side-by-side strip.
     * 3: triangular perimeter arrangement, leaving the central subject area open.
     * 4: compact 2x2 arrangement.
     */
    private fun cardPlacements(count: Int, posterHeight: Float): List<CardPlacement> {
        val height = posterHeight.coerceAtLeast(900f)
        val rects = when (count.coerceIn(0, 4)) {
            1 -> {
                val w = 420f
                val h = w * 1.72f
                val left = 1080f - w - 72f
                val top = (height * 0.46f - h * 0.5f).coerceIn(112f, height - h - 100f)
                listOf(RectF(left, top, left + w, top + h))
            }
            2 -> {
                val w = 340f
                val h = w * 1.72f
                val left = 92f
                val right = 1080f - left - w
                val firstTop = (height * 0.28f - h * 0.5f).coerceIn(104f, height - h - 96f)
                val secondTop = (height * 0.66f - h * 0.5f).coerceIn(104f, height - h - 96f)
                listOf(
                    RectF(left, firstTop, left + w, firstTop + h),
                    RectF(right, secondTop, right + w, secondTop + h)
                )
            }
            3 -> {
                val w = 250f
                val h = w * 1.72f
                val left = 38f
                val right = 1080f - left - w
                val center = (1080f - w) * 0.5f
                val topLeft = (height * 0.24f - h * 0.5f).coerceIn(92f, height - h - 92f)
                val topRight = (height * 0.43f - h * 0.5f).coerceIn(92f, height - h - 92f)
                val bottomCenter = (height * 0.69f - h * 0.5f).coerceIn(92f, height - h - 92f)
                listOf(
                    RectF(left, topLeft, left + w, topLeft + h),
                    RectF(right, topRight, right + w, topRight + h),
                    RectF(center, bottomCenter, center + w, bottomCenter + h)
                )
            }
            4 -> {
                val w = 220f
                val h = w * 1.72f
                val left = 105f
                val right = 1080f - left - w
                val top = (height * 0.29f - h * 0.5f).coerceIn(92f, height - h * 2f - 120f)
                val bottom = (height * 0.71f - h * 0.5f).coerceIn(top + h + 80f, height - h - 92f)
                listOf(
                    RectF(left, top, left + w, top + h),
                    RectF(right, top, right + w, top + h),
                    RectF(left, bottom, left + w, bottom + h),
                    RectF(right, bottom, right + w, bottom + h)
                )
            }
            else -> emptyList()
        }
        // Smaller, calmer perspective keeps the cards looking like physical album players.
        val xs = floatArrayOf(7f, -6f, -5f, 6f)
        val ys = floatArrayOf(-7f, 6f, 5f, -6f)
        val rz = floatArrayOf(-2.4f, 2.1f, 1.9f, -2.2f)
        return rects.mapIndexed { index, rect ->
            CardPlacement(rect, xs[index], ys[index], rz[index])
        }
    }

    private fun drawCardLayer(
        canvas: Canvas,
        songs: List<Song>,
        covers: Map<String, Bitmap?>,
        posterHeight: Float,
        coverScale: Float,
        frontSongIds: Set<String>,
        coverOffsets: Map<String, Pair<Float, Float>>,
        drawFront: Boolean
    ) {
        // Resolve slots before layer sorting so songs 3 and 4 keep their own positions.
        val slots = cardPlacements(songs.size.coerceAtMost(4), posterHeight)
        songs.take(4).forEachIndexed { index, song ->
            if ((song.id in frontSongIds) != drawFront) return@forEachIndexed
            val placement = slots.getOrNull(index) ?: return@forEachIndexed
            coverOffsets[song.id]?.let { offset ->
                placement.rect.offset(offset.first * DESIGN_WIDTH, offset.second * posterHeight)
            }
            drawCard(canvas, placement, song, covers[song.id], coverScale)
        }
    }

    private fun drawCard(
        canvas: Canvas,
        placement: CardPlacement,
        song: Song,
        cover: Bitmap?,
        coverScale: Float
    ) {
        val rect = placement.rect
        val cx = rect.centerX()
        val cy = rect.centerY()
        canvas.save()
        canvas.translate(cx, cy)
        val scale = coverScale.coerceIn(0.5f, 2f)
        canvas.scale(scale, scale)
        canvas.translate(-cx, -cy)

        // Tilted perspective, raised shell and specular rim make the 3D effect visible.
        val camera = Camera()
        val matrix = android.graphics.Matrix()
        camera.save()
        camera.rotateX(placement.tiltX)
        camera.rotateY(placement.tiltY)
        camera.getMatrix(matrix)
        camera.restore()
        matrix.preTranslate(-cx, -cy)
        matrix.postTranslate(cx, cy)
        canvas.concat(matrix)
        canvas.rotate(placement.rotation, cx, cy)

        canvas.drawRoundRect(
            rect, 31f, 31f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xAA05070B.toInt()
                setShadowLayer(34f, 0f, 22f, 0xD9000000.toInt())
            }
        )
        canvas.drawRoundRect(
            RectF(rect).apply { offset(0f, 13f) }, 31f, 31f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom + 13f,
                    intArrayOf(0xFF151A23.toInt(), 0xFF05070B.toInt()),
                    null, Shader.TileMode.CLAMP
                )
            }
        )
        canvas.drawRoundRect(
            rect, 31f, 31f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(0xE8AEB8C4.toInt(), 0xD36D7888.toInt(), 0xE3A2ADBA.toInt()),
                    floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
                )
            }
        )
        canvas.drawRoundRect(
            rect, 31f, 31f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.top + 145f,
                    intArrayOf(0xA8FFFFFF.toInt(), 0x36FFFFFF, 0x08FFFFFF),
                    null, Shader.TileMode.CLAMP
                )
            }
        )

        // Square album artwork, cropped proportionally and never squashed.
        val art = RectF(
            rect.left + 14f, rect.top + 14f,
            rect.right - 14f, rect.top + 14f + rect.width() - 28f
        )
        canvas.save()
        canvas.clipPath(Path().apply {
            addRoundRect(art, 23f, 23f, Path.Direction.CW)
        })
        if (cover != null && !cover.isRecycled && cover.width > 0 && cover.height > 0) {
            drawCenterCrop(canvas, cover, art)
        } else {
            canvas.drawRect(
                art,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        art.left, art.top, art.right, art.bottom,
                        0xFF69764A.toInt(), 0xFF222733.toInt(), Shader.TileMode.CLAMP
                    )
                }
            )
            canvas.drawText(
                "♪", art.centerX(), art.centerY() + 38f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xCCFFFFFF.toInt()
                    textSize = 112f
                    textAlign = Paint.Align.CENTER
                }
            )
        }
        // Light sheen is kept subtle so album artwork remains clear.
        canvas.drawRect(
            art,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    art.left, art.top, art.right, art.bottom,
                    intArrayOf(0x20FFFFFF, 0x00FFFFFF, 0x12000000),
                    floatArrayOf(0f, 0.54f, 1f), Shader.TileMode.CLAMP
                )
            }
        )
        val sheen = Path().apply {
            moveTo(art.left, art.top)
            lineTo(art.left + art.width() * 0.66f, art.top)
            lineTo(art.left + art.width() * 0.24f, art.bottom)
            lineTo(art.left, art.bottom)
            close()
        }
        canvas.drawPath(sheen, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x12FFFFFF })
        canvas.drawRoundRect(
            art, 23f, 23f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x99FFFFFF.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 1.7f
            }
        )
        canvas.restore()

        val tiny = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xBFFFFFFF.toInt()
            textSize = max(12f, rect.width() * 0.047f)
            letterSpacing = 1.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = rect.width() * 0.083f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setShadowLayer(4f, 0f, 1f, 0x88000000.toInt())
        }
        val artist = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD0D5DF.toInt()
            textSize = rect.width() * 0.064f
        }
        val infoY = art.bottom + rect.width() * 0.095f
        canvas.drawText("♪  VYORA", rect.left + 21f, infoY, tiny)
        val maxTitle = rect.width() - 98f
        drawEllipsized(canvas, song.title, rect.left + 21f, infoY + rect.width() * 0.13f, maxTitle, title)
        drawEllipsized(canvas, song.artist, rect.left + 21f, infoY + rect.width() * 0.215f, maxTitle, artist)
        canvas.drawText(
            "♡", rect.right - 62f, infoY + rect.width() * 0.18f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xEFFFFFFF.toInt()
                textSize = rect.width() * 0.14f
                setShadowLayer(5f, 0f, 1f, 0x77000000)
            }
        )

        val progressY = rect.bottom - rect.width() * 0.235f
        val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x66FFFFFF
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(rect.left + 22f, progressY, rect.right - 22f, progressY, progress)
        progress.color = 0xFFE8E8ED.toInt()
        val progressEnd = rect.left + 22f + (rect.width() - 44f) * 0.42f
        canvas.drawLine(rect.left + 22f, progressY, progressEnd, progressY, progress)
        canvas.drawCircle(
            progressEnd, progressY, 7f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        )
        canvas.drawText("0:38", rect.left + 22f, progressY + 24f, tiny)
        tiny.textAlign = Paint.Align.RIGHT
        canvas.drawText("−:−", rect.right - 22f, progressY + 24f, tiny)
        tiny.textAlign = Paint.Align.LEFT

        val controls = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF4F4F7.toInt()
            textSize = rect.width() * 0.105f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(4f, 0f, 1f, 0x77000000)
        }
        val controlY = rect.bottom - 22f
        canvas.drawText("◀", rect.left + 55f, controlY, controls)
        canvas.drawText("Ⅱ", rect.centerX() - 15f, controlY - 1f, Paint(controls).apply {
            textSize = rect.width() * 0.13f
        })
        canvas.drawText("▶", rect.right - 93f, controlY, controls)

        canvas.drawRoundRect(
            rect, 31f, 31f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xBFFFFFFF.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
            }
        )
        canvas.drawLine(
            rect.left + 42f, rect.top + 3f, rect.right - 42f, rect.top + 3f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xAFFFFFFF.toInt()
                strokeWidth = 2.4f
                strokeCap = Paint.Cap.ROUND
            }
        )
        canvas.restore()
    }

        private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, target: RectF) {
        val sourceWidth = bitmap.width
        val sourceHeight = bitmap.height
        val targetRatio = target.width() / target.height().coerceAtLeast(1f)
        val sourceRatio = sourceWidth.toFloat() / sourceHeight.coerceAtLeast(1)
        val sourceRect = if (sourceRatio > targetRatio) {
            val cropWidth = (sourceHeight * targetRatio).roundToInt().coerceIn(1, sourceWidth)
            val left = (sourceWidth - cropWidth) / 2
            Rect(left, 0, left + cropWidth, sourceHeight)
        } else {
            val cropHeight = (sourceWidth / targetRatio).roundToInt().coerceIn(1, sourceHeight)
            val top = (sourceHeight - cropHeight) / 2
            Rect(0, top, sourceWidth, top + cropHeight)
        }
        canvas.drawBitmap(bitmap, sourceRect, target, bitmapPaint)
    }

    private fun drawEllipsized(canvas: Canvas, value: String, x: Float, baseline: Float,
        maxWidth: Float, paint: Paint) {
        if (value.isBlank()) return
        var text = value
        if (paint.measureText(text) > maxWidth) {
            while (text.isNotEmpty() && paint.measureText(text + "…") > maxWidth) text = text.dropLast(1)
            text += "…"
        }
        canvas.drawText(text, x, baseline, paint)
    }
}
