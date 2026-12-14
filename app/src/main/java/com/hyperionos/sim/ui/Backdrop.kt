package com.hyperionos.sim.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.hyperionos.engine.Surface
import kotlin.math.max

/**
 * Фон сцен: обои с телефона или градиент с подсветками, плюс затемнения
 * сверху и снизу.
 *
 * Фон статичен, поэтому он один раз рисуется в битмап, а в кадре остаётся
 * один `drawBitmap`. Именно из-за этого раньше и лагало: обои, два
 * радиальных градиента и две «шторки» пересоздавались каждый кадр.
 *
 * Битмап рисуется шире экрана на [OVERSCAN] с каждой стороны — поэтому его
 * можно сдвигать за пальцем при листании страниц (параллакс), не оставляя
 * пустых полос по краям.
 *
 * Отсюда же берётся размытая копия обоев для дока и шторки: сильно
 * уменьшенные обои, растянутые обратно, — это и есть блюр без RenderScript.
 */
object Backdrop {

    private const val OVERSCAN = 26f
    private const val BLUR_WIDTH = 36

    private var cache: Bitmap? = null
    private var cacheWidth = 0
    private var cacheHeight = 0
    private var cacheWallpaper: Bitmap? = null
    private var cacheHadWallpaper = false

    private var mini: Bitmap? = null
    private var miniSource: Bitmap? = null

    private val coverRect = RectF()

    /**
     * Рисует фон. [shift] — сдвиг обоев в пикселях (параллакс при листании
     * страниц), не больше [OVERSCAN] в любую сторону.
     */
    fun draw(
        surface: Surface,
        wallpaper: Bitmap?,
        width: Float,
        height: Float,
        shift: Float = 0f,
    ) {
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
        val overscan = surface.density.dp(OVERSCAN)
        val offset = shift.coerceIn(-overscan, overscan)
        cache?.let { surface.bitmapAt(it, -overscan + offset, 0f) }
    }

    /**
     * Размытые обои: маленькая копия, которую можно растянуть на экран.
     * Считается один раз на обои.
     */
    fun blurredWallpaper(wallpaper: Bitmap?): Bitmap? {
        if (wallpaper == null) return null
        if (miniSource === wallpaper) return mini
        val smallWidth = BLUR_WIDTH
        val smallHeight = (smallWidth.toFloat() * wallpaper.height / wallpaper.width)
            .toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(wallpaper, smallWidth, smallHeight, true)
        mini?.recycle()
        mini = small
        miniSource = wallpaper
        return small
    }

    /** Размытые обои на весь экран — фон шторки приложений. */
    fun drawBlurred(
        surface: Surface,
        wallpaper: Bitmap?,
        width: Float,
        height: Float,
        alpha: Int = 255,
    ) {
        val blur = blurredWallpaper(wallpaper) ?: return
        val scale = max(width / blur.width, height / blur.height)
        val drawWidth = blur.width * scale
        val drawHeight = blur.height * scale
        coverRect.set(
            (width - drawWidth) / 2f,
            (height - drawHeight) / 2f,
            (width + drawWidth) / 2f,
            (height + drawHeight) / 2f,
        )
        surface.bitmapInRect(blur, coverRect, alpha)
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
        val overscan = surface.density.dp(OVERSCAN).toInt()
        val bitmap = Bitmap.createBitmap(w + overscan * 2, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val real = surface.raw
        surface.begin(canvas)
        paint(surface, wallpaper, (w + overscan * 2).toFloat(), h.toFloat())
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

        // Мягкое свечение сверху: фон перестаёт быть плоской картинкой.
        surface.gradientRect(
            RectF(0f, 0f, width, height * 0.42f),
            0f, 0f, width * 0.6f, height * 0.42f,
            intArrayOf(0x1FFFFFFF, 0x00FFFFFF),
        )
    }
}
