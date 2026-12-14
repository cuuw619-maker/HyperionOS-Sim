package com.hyperionos.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max

/**
 * Обёртка над Canvas: все примитивы движка (плашки, текст, иконки, клипы)
 * в одном месте. Один экземпляр живёт в [SceneHost], сцены только рисуют.
 */
class Surface(val density: Density) {

    private lateinit var canvas: Canvas

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }
    private val clipPath = Path()
    private val imageRect = RectF()
    private val tmpRect = RectF()

    val raw: Canvas get() = canvas

    fun begin(target: Canvas) {
        canvas = target
        fill.style = Paint.Style.FILL
        fill.alpha = 255
        fill.shader = null
        stroke.style = Paint.Style.STROKE
        stroke.alpha = 255
    }

    // --- Плашки ---------------------------------------------------------

    fun fillRect(left: Float, top: Float, right: Float, bottom: Float, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        fill.shader = null
        canvas.drawRect(left, top, right, bottom, fill)
    }

    fun fillRect(rect: RectF, color: Int) =
        fillRect(rect.left, rect.top, rect.right, rect.bottom, color)

    fun roundRect(left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        fill.shader = null
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, fill)
    }

    fun roundRect(rect: RectF, radius: Float, color: Int) =
        roundRect(rect.left, rect.top, rect.right, rect.bottom, radius, color)

    fun strokeRoundRect(rect: RectF, radius: Float, width: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = width
        stroke.shader = null
        canvas.drawRoundRect(rect, radius, radius, stroke)
    }

    fun circle(cx: Float, cy: Float, radius: Float, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        fill.shader = null
        canvas.drawCircle(cx, cy, radius, fill)
    }

    fun arc(rect: RectF, startAngle: Float, sweepAngle: Float, width: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = width
        stroke.shader = null
        canvas.drawArc(rect, startAngle, sweepAngle, false, stroke)
    }

    fun drawPath(path: Path, color: Int) {
        fill.color = color
        fill.style = Paint.Style.FILL
        fill.shader = null
        canvas.drawPath(path, fill)
    }

    fun drawPath(path: Path, shader: Shader) {
        fill.shader = shader
        fill.style = Paint.Style.FILL
        canvas.drawPath(path, fill)
        fill.shader = null
    }

    fun strokePath(path: Path, width: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = width
        stroke.shader = null
        canvas.drawPath(path, stroke)
    }

    // --- Градиенты ------------------------------------------------------

    fun gradientRect(
        rect: RectF,
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        colors: IntArray,
        positions: FloatArray? = null,
    ) {
        fill.shader = LinearGradient(x0, y0, x1, y1, colors, positions, Shader.TileMode.CLAMP)
        fill.style = Paint.Style.FILL
        fill.alpha = 255
        canvas.drawRect(rect, fill)
        fill.shader = null
    }

    fun verticalGradient(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        colors: IntArray,
    ) {
        tmpRect.set(left, top, right, bottom)
        gradientRect(tmpRect, 0f, top, 0f, bottom, colors)
    }

    fun radialRect(rect: RectF, cx: Float, cy: Float, radius: Float, inner: Int, outer: Int) {
        fill.shader = RadialGradient(cx, cy, radius, inner, outer, Shader.TileMode.CLAMP)
        fill.style = Paint.Style.FILL
        canvas.drawRect(rect, fill)
        fill.shader = null
    }

    fun circleShader(cx: Float, cy: Float, radius: Float, shader: Shader) {
        fill.shader = shader
        fill.style = Paint.Style.FILL
        fill.alpha = 255
        canvas.drawCircle(cx, cy, radius, fill)
        fill.shader = null
    }

    // --- Клипы ----------------------------------------------------------

    fun clipRound(rect: RectF, radius: Float, block: () -> Unit) {
        val save = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        block()
        canvas.restoreToCount(save)
    }

    /**
     * Рисует всё из [block] в отдельный слой с общей прозрачностью.
     * Нужно переходам: интерфейс проявляется поверх растущей иконки
     * целиком, а не отдельными элементами.
     */
    fun layerAlpha(rect: RectF, alpha: Int, block: () -> Unit) {
        if (alpha >= 255) {
            block()
            return
        }
        if (alpha <= 0) return
        val save = canvas.saveLayerAlpha(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            alpha,
        )
        block()
        canvas.restoreToCount(save)
    }

    // --- Картинки -------------------------------------------------------

    fun imageCover(bitmap: Bitmap, width: Float, height: Float) {
        val scale = max(width / bitmap.width, height / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        val left = (width - drawWidth) / 2f
        val top = (height - drawHeight) / 2f
        imageRect.set(left, top, left + drawWidth, top + drawHeight)
        fill.alpha = 255
        canvas.drawBitmap(bitmap, null, imageRect, fill)
    }

    fun imageInRect(bitmap: Bitmap, dst: RectF, radius: Float, alpha: Int = 255) {
        val save = canvas.save()
        clipPath.reset()
        if (radius > 0f) {
            clipPath.addRoundRect(dst, radius, radius, Path.Direction.CW)
        } else {
            clipPath.addRect(dst, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val scale = max(dst.width() / bitmap.width, dst.height() / bitmap.height)
        val width = bitmap.width * scale
        val height = bitmap.height * scale
        val left = dst.left + (dst.width() - width) / 2f
        val top = dst.top + (dst.height() - height) / 2f
        imageRect.set(left, top, left + width, top + height)

        fill.alpha = alpha
        canvas.drawBitmap(bitmap, null, imageRect, fill)
        fill.alpha = 255
        canvas.restoreToCount(save)
    }

    // --- Готовые растры --------------------------------------------------

    /** Кладёт битмап как есть, без масштабирования: для вещей, которые уже нарисованы под нужный размер. */
    fun bitmapAt(bitmap: Bitmap, left: Float, top: Float, alpha: Int = 255) {
        fill.alpha = alpha
        fill.style = Paint.Style.FILL
        fill.shader = null
        canvas.drawBitmap(bitmap, left, top, fill)
        fill.alpha = 255
    }

    /**
     * Растягивает готовый битмап в [dst]. Нужен анимациям вроде «иконка
     * вырастает в экран»: рисуется один битмап максимального размера,
     * а не десятки версий под каждый промежуточный кадр.
     */
    fun bitmapInRect(bitmap: Bitmap, dst: RectF, alpha: Int = 255) {
        fill.alpha = alpha
        fill.style = Paint.Style.FILL
        fill.shader = null
        canvas.drawBitmap(bitmap, null, dst, fill)
        fill.alpha = 255
    }

    // --- Текст ----------------------------------------------------------

    fun text(
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        color: Int,
        align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = false,
        shadow: Int = 0,
    ) {
        prepareText(size, color, align, bold, shadow)
        canvas.drawText(value, x, baseline, textPaint)
    }

    fun textCentered(
        value: String,
        centerX: Float,
        centerY: Float,
        size: Float,
        color: Int,
        bold: Boolean = false,
        shadow: Int = 0,
    ) {
        prepareText(size, color, Paint.Align.CENTER, bold, shadow)
        val metrics = textPaint.fontMetrics
        canvas.drawText(value, centerX, centerY - (metrics.ascent + metrics.descent) / 2f, textPaint)
    }

    fun textWidth(value: String, size: Float, bold: Boolean = false): Float {
        prepareText(size, Color.WHITE, Paint.Align.LEFT, bold, 0)
        return textPaint.measureText(value)
    }

    fun ellipsize(value: String, maxWidth: Float, size: Float, bold: Boolean = false): String {
        prepareText(size, Color.WHITE, Paint.Align.LEFT, bold, 0)
        if (textPaint.measureText(value) <= maxWidth) return value
        var end = value.length
        while (end > 1 && textPaint.measureText(value.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return value.substring(0, end) + "…"
    }

    private fun prepareText(size: Float, color: Int, align: Paint.Align, bold: Boolean, shadow: Int) {
        textPaint.textSize = size
        textPaint.color = color
        textPaint.textAlign = align
        textPaint.typeface = if (bold) TYPE_MEDIUM else TYPE_REGULAR
        if (shadow != 0) {
            textPaint.setShadowLayer(size * 0.28f, 0f, size * 0.07f, shadow)
        } else {
            textPaint.clearShadowLayer()
        }
    }

    private companion object {
        val TYPE_REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        val TYPE_MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}
