package com.narezany.hyperion.sim.data

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.util.Log
import android.util.LruCache
import java.io.InputStream

/**
 * Ресурсы симуляции, собранные внутри APK:
 *
 *   assets/icons/<имя>.png   — иконки; из них же строится список приложений
 *   assets/wallpaper.jpg     — обои рабочего стола
 *   assets/frame.png         — корпус телефона
 *
 * Ничего не читается с телефона и не нужно разрешений: всё лежит в APK,
 * поэтому приложение одинаково выглядит на любом устройстве.
 */
object AssetStore {

    private const val TAG = "HyperionAssets"
    private const val ICON_DIR = "icons"
    private const val WALLPAPER = "wallpaper.jpg"
    private const val FRAME = "frame.png"

    /**
     * Область экрана внутри frame.png в долях картинки: найдена по самой
     * картинке, чтобы корпус не приходилось угадывать на каждом запуске.
     */
    private val FRAME_SCREEN = RectF(0.0204f, 0.0107f, 0.9722f, 0.9902f)

    /** Порядок, в котором приложения попадают на рабочий стол. */
    private val PREFERRED = listOf(
        "phone", "messages", "gallery", "settings", "clock", "calculator",
        "files", "music", "calendar", "compass",
    )

    private val LABELS = mapOf(
        "phone" to "Телефон",
        "messages" to "Сообщения",
        "gallery" to "Галерея",
        "settings" to "Настройки",
        "clock" to "Часы",
        "calculator" to "Калькулятор",
        "files" to "Файлы",
        "music" to "Музыка",
        "calendar" to "Календарь",
        "compass" to "Компас",
    )

    private val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private var assets: AssetManager? = null
    private var iconIndex: List<String>? = null
    private var wallpaperBitmap: Bitmap? = null
    private var wallpaperLoaded = false
    private var frameBitmap: Bitmap? = null
    private var frameLoaded = false

    /** Вызывается один раз на старте: дальше ресурсы берутся из APK. */
    fun init(context: Context) {
        if (assets == null) assets = context.applicationContext.assets
    }

    fun refresh() {
        iconCache.evictAll()
        iconIndex = null
        wallpaperBitmap = null
        wallpaperLoaded = false
        frameBitmap = null
        frameLoaded = false
    }

    // --- Приложения -----------------------------------------------------

    /** Все приложения, для которых есть иконка, в порядке [PREFERRED]. */
    fun iconSlugs(): List<String> {
        val index = index()
        if (index.isEmpty()) return emptyList()
        val ordered = ArrayList<String>(index.size)
        for (slug in PREFERRED) if (index.contains(slug)) ordered.add(slug)
        for (slug in index) if (!ordered.contains(slug)) ordered.add(slug)
        return ordered
    }

    fun label(slug: String): String =
        LABELS[slug] ?: slug.replaceFirstChar { it.uppercaseChar() }

    fun icon(slug: String): Bitmap? {
        val key = slug.lowercase()
        iconCache.get(key)?.let { return it }
        val name = "$ICON_DIR/$key.png"
        val bitmap = decode(name, 320) ?: return null
        iconCache.put(key, bitmap)
        return bitmap
    }

    private fun index(): List<String> {
        iconIndex?.let { return it }
        val manager = assets ?: return emptyList()
        val names = runCatching { manager.list(ICON_DIR) }.getOrNull() ?: emptyArray()
        val result = names
            .filter { it.endsWith(".png", ignoreCase = true) }
            .map { it.substringBeforeLast('.').lowercase() }
            .sorted()
        iconIndex = result
        Log.d(TAG, "иконок в APK: ${result.size} (${result.joinToString()})")
        return result
    }

    // --- Обои -----------------------------------------------------------

    fun wallpaper(): Bitmap? {
        if (wallpaperLoaded) return wallpaperBitmap
        wallpaperLoaded = true
        wallpaperBitmap = decode(WALLPAPER, 1080)
        return wallpaperBitmap
    }

    // --- Корпус ---------------------------------------------------------

    fun phoneFrame(): Bitmap? {
        if (frameLoaded) return frameBitmap
        frameLoaded = true
        frameBitmap = decode(FRAME, 1400)
        return frameBitmap
    }

    /** Где на frame.png находится экран: в долях картинки. */
    fun frameScreenRect(): RectF = RectF(FRAME_SCREEN)

    // --- Чтение из APK --------------------------------------------------

    private fun decode(name: String, targetWidth: Int): Bitmap? {
        val manager = assets ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            stream(manager, name)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= targetWidth) sampleSize *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            stream(manager, name)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (error: Throwable) {
            Log.w(TAG, "не удалось прочитать $name: ${error.message}")
            null
        }
    }

    private fun stream(manager: AssetManager, name: String): InputStream? =
        runCatching { manager.open(name) }.getOrNull()
}
