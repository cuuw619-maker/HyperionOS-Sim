package com.narezany.hyperion.engine

import android.graphics.Bitmap
import android.graphics.RectF

/**
 * Ищет «дырку» экрана на картинке корпуса телефона (phoneFrame/<имя>.png).
 *
 * В готовых PNG-рамках экран — тёмная область почти на всю картинку,
 * а вокруг светлый корпус. Метод возвращает границы экрана в долях
 * картинки (0..1) или null, если картинка не похожа на рамку
 * (например, это просто фото телефона или картинка без экрана).
 */
object FrameGeometry {

    private const val DARK = 70

    fun screenRect(bitmap: Bitmap): RectF? = try {
        detect(bitmap)
    } catch (_: Throwable) {
        null
    }

    private fun detect(bitmap: Bitmap): RectF? {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 64 || h < 64) return null

        // По горизонтали смотрим середину, по вертикали — четверть ширины,
        // чтобы не наткнуться на камеру по центру сверху.
        val rowY = h / 2
        val columnX = (w * 0.25f).toInt()

        val x0 = scanHorizontal(bitmap, 0, w / 2 - 1, rowY) ?: return null
        val x1 = scanHorizontal(bitmap, w - 1, w / 2, rowY) ?: return null
        val y0 = scanVertical(bitmap, 0, h / 2 - 1, columnX) ?: return null
        val y1 = scanVertical(bitmap, h - 1, h / 2, columnX) ?: return null

        val width = (x1 - x0).toFloat() / w
        val height = (y1 - y0).toFloat() / h

        // Экран должен занимать почти всю рамку.
        if (width < 0.8f || height < 0.8f) return null
        if (x0 > w * 0.12f || x1 < w * 0.88f) return null
        if (y0 > h * 0.1f || y1 < h * 0.9f) return null

        // И быть тёмным по всем четырём углам — иначе это не экран.
        val insetX = ((x1 - x0) * 0.08f).toInt().coerceAtLeast(4)
        val insetY = ((y1 - y0) * 0.04f).toInt().coerceAtLeast(4)
        val corners = intArrayOf(
            bitmap.getPixel(x0 + insetX, y0 + insetY),
            bitmap.getPixel(x1 - insetX, y0 + insetY),
            bitmap.getPixel(x0 + insetX, y1 - insetY),
            bitmap.getPixel(x1 - insetX, y1 - insetY),
        )
        if (corners.any { luma(it) > DARK + 25 }) return null

        val left = (x0 + 1) / w.toFloat()
        val top = (y0 + 1) / h.toFloat()
        val right = (x1 - 1) / w.toFloat()
        val bottom = (y1 - 1) / h.toFloat()
        if (right - left < 0.75f || bottom - top < 0.8f) return null
        return RectF(left, top, right, bottom)
    }

    /** Первый тёмный пиксель по строке: от [from] к [to] включительно. */
    private fun scanHorizontal(bitmap: Bitmap, from: Int, to: Int, y: Int): Int? {
        val step = if (from <= to) 1 else -1
        var x = from
        while (true) {
            if (luma(bitmap.getPixel(x, y)) < DARK) return x
            if (x == to) return null
            x += step
        }
    }

    /** Первый тёмный пиксель по столбцу: от [from] к [to] включительно. */
    private fun scanVertical(bitmap: Bitmap, from: Int, to: Int, x: Int): Int? {
        val step = if (from <= to) 1 else -1
        var y = from
        while (true) {
            if (luma(bitmap.getPixel(x, y)) < DARK) return y
            if (y == to) return null
            y += step
        }
    }

    private fun luma(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
