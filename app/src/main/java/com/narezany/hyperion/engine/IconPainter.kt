package com.narezany.hyperion.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.util.LruCache
import kotlin.math.min

/**
 * Рисует иконку приложения: картинку из ресурсов или цветную заглушку
 * с буквой. Готовая иконка кэшируется в битмап, поэтому в кадре это
 * просто один `drawBitmap`, а не градиент + клип + текст.
 */
object IconPainter {

    private val cache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private var offscreen: Surface? = null
    private var offscreenDensity: Density? = null
    private val rect = RectF()

    /** Сбрасывает кэш: вызывается после смены иконок в HyperionOS. */
    fun clear() {
        cache.evictAll()
    }

    fun paint(
        surface: Surface,
        target: RectF,
        slug: String,
        label: String,
        bitmap: Bitmap?,
        colorTop: Int,
        colorBottom: Int,
    ) {
        if (target.width() < 1f || target.height() < 1f) return
        val size = target.width().toInt().coerceAtLeast(1)
        val key = "$slug|$size"
        var icon = cache.get(key)
        if (icon == null) {
            icon = render(surface.density, size, label, bitmap, colorTop, colorBottom)
            cache.put(key, icon)
        }
        surface.bitmapAt(icon, target.left, target.top)
    }

    /**
     * Готовая иконка нужного размера как битмап: её можно растягивать
     * в анимации через [Surface.bitmapInRect], не плодя кэш на каждый кадр.
     */
    fun iconBitmap(
        density: Density,
        size: Int,
        slug: String,
        label: String,
        bitmap: Bitmap?,
        colorTop: Int,
        colorBottom: Int,
    ): Bitmap {
        val edge = size.coerceAtLeast(1)
        val key = "$slug|$edge"
        cache.get(key)?.let { return it }
        val icon = render(density, edge, label, bitmap, colorTop, colorBottom)
        cache.put(key, icon)
        return icon
    }

    private fun render(
        density: Density,
        size: Int,
        label: String,
        bitmap: Bitmap?,
        colorTop: Int,
        colorBottom: Int,
    ): Bitmap {
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val painter = offscreenFor(density)
        painter.begin(canvas)

        rect.set(0f, 0f, size.toFloat(), size.toFloat())
        val radius = size * 0.26f

        if (bitmap != null) {
            painter.imageInRect(bitmap, rect, radius)
        } else {
            painter.clipRound(rect, radius) {
                painter.verticalGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(colorTop, colorBottom),
                )
                painter.textCentered(
                    label.take(1).uppercase(),
                    rect.centerX(),
                    rect.centerY(),
                    size * 0.44f,
                    0xFFFFFFFF.toInt(),
                    bold = true,
                )
            }
        }

        painter.strokeRoundRect(rect, radius, min(density.dp(0.7f), size * 0.02f), 0x33FFFFFF)
        return result
    }

    private fun offscreenFor(density: Density): Surface {
        val current = offscreen
        if (current != null && offscreenDensity === density) return current
        return Surface(density).also {
            offscreen = it
            offscreenDensity = density
        }
    }
}
