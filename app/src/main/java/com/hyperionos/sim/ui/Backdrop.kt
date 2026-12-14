package com.hyperionos.sim.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.hyperionos.engine.Surface

/**
 * Фон сцен: обои с телефона или градиент с подсветками, плюс затемнения
 * сверху и снизу.
 *
 * Фон статичен, поэтому он один раз рисуется в битмап, а в кадре остаётся
 * один `drawBitmap`. Именно из-за этого раньше и лагало: обои, два
 * радиальных градиента и две «шторки» пересоздавались каждый кадр.
 *
 * Отсюда же берётся размытая копия обоев для дока: сильно уменьшенные обои,
 * растянутые обратно, — это и есть блюр без RenderScript и без тяжёлых
 * проходов в кадре.
 */
object Backdrop {

    private var cache: Bitmap? = null
    private var cacheWidth = 0
    private var cacheHeight = 0
    private var cacheWallpaper: Bitmap? = null
    private var cacheHadWallpaper = false

    private var mini: Bitmap? = null
    private var miniSource: Bitmap? = null

    fun draw(surface: Surface, wallpaper: Bitmap?, width: Float, height: Float) {
        val w = width.toInt()
        val h = height.toInt()
        if (w <= 0 || h <= 0) return

        val current = cache
        val sameWallpaper = if (wallpaper == null) {
            cacheHadWallpaper.not()
        } else {
            cacheHadWallpaper && cacheWallpaper === wallpaper
        }
        if (current == null || cacheWidth != w || cacheHeight != h || !sameWallpaper) {
            cache = build(surface, wallpaper, w, h).also {
                cacheWidth = w
                cacheHeight = h
                cacheWallpaper = wallpaper
                cacheHadWallpaper = wallpaper != null
            }
        }
        cache?.let { surface.bitmapAt(it, 0f, 0f) }
    }

    /**
     * Размытые обои: маленькая копия, которую можно растянуть на экран.
     * Считается один раз на обои.
     */
    fun blurredWallpaper(wallpaper: Bitmap?): Bitmap? {
        if (wallpaper == null) return null
        if (miniSource === wallpaper) return mini
        val smallWidth = 36
        val smallHeight = (smallWidth.toFloat() * wallpaper.height / wallpaper.width)
            .toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(wallpaper, smallWidth, smallHeight, true)
        mini?.recycle()
        mini = small
        miniSource = wallpaper
        return small
    }

    /** Сбрасывает кэш (сменились обои или размер экрана). */
    fun invalidate() {
        cache = null
        cacheWallpaper = null
        cacheHadWallpaper = false
        mini?.recycle()
        mini = null
        miniSource = null
    }

    private fun build(surface: Surface, wallpaper: Bitmap?, w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val real = surface.raw
        surface.begin(canvas)
        paint(surface, wallpaper, w.toFloat(), h.toFloat())
        surface.begin(real)
        return bitmap
    }

    private fun paint(surface: Surface, wallpaper: Bitmap?, width: Float, height: Float) {
        if (wallpaper != null) {
            surface.imageCover(wallpaper, width, height)
        } else {
            val rect = RectF(0f, 0f, width, height)
            surface.gradientRect(
                rect,
                0f, 0f, width * 0.3f, height,
                intArrayOf(0xFF24325C.toInt(), 0xFF1A1836.toInt(), 0xFF07080D.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
            )
            surface.radialRect(
                rect,
                width * 0.85f, height * 0.16f, width * 0.8f,
                0x66E2559B.toInt(), 0x00E2559B,
            )
            surface.radialRect(
                rect,
                width * 0.05f, height * 0.72f, width * 0.75f,
                0x553B82F6.toInt(), 0x003B82F6,
            )
        }

        // Затемнения, чтобы статус-бар и док читались на любых обоях.
        surface.gradientRect(
            RectF(0f, 0f, width, height),
            0f, 0f, 0f, height * 0.24f,
            intArrayOf(0x8C000000.toInt(), 0x00000000),
        )
        surface.gradientRect(
            RectF(0f, height * 0.62f, width, height),
            0f, height * 0.62f, 0f, height,
            intArrayOf(0x00000000, 0x7A000000.toInt()),
        )
    }
}
