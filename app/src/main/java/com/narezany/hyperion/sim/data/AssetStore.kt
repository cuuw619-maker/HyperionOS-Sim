package com.narezany.hyperion.sim.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.util.Log
import android.util.LruCache
import java.io.File

/**
 * Доступ к ресурсам симуляции.
 *
 * Ожидаемая структура:
 *
 * /storage/emulated/0/HyperionOS/
 *   wallpaper/<тема>/<картинка>   — обои
 *   App_Icon/<тема>/<slug>.png    — иконки
 *   phoneFrame/                   — задел под рамку
 *
 * Если файлов нет, движок рисует заглушки, приложение не падает.
 */
object AssetStore {

    private const val TAG = "HyperionAssets"
    private const val DEFAULT_ROOT = "/storage/emulated/0/HyperionOS"
    private val IMAGE_EXTENSIONS = setOf("png", "webp", "jpg", "jpeg")

    private val iconCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private var wallpaperBitmap: Bitmap? = null
    private var wallpaperLoaded = false

    val root: File
        get() {
            val primary = File(DEFAULT_ROOT)
            if (primary.isDirectory) return primary
            return File(Environment.getExternalStorageDirectory(), "HyperionOS")
        }

    fun canReadResources(): Boolean =
        runCatching { root.isDirectory && root.canRead() }.getOrDefault(false)

    /** Сбрасывает кэш, чтобы подхватить новые обои и иконки. */
    fun refresh() {
        iconCache.evictAll()
        wallpaperBitmap = null
        wallpaperLoaded = false
    }

    /** Обои: первая картинка из wallpaper/<тема>/ (тема с «hyper» в названии — в приоритете). */
    fun wallpaper(): Bitmap? {
        if (wallpaperLoaded) return wallpaperBitmap
        wallpaperLoaded = true
        val file = wallpaperFile()
        if (file == null) {
            Log.d(TAG, "wallpaper: картинок нет в ${root.absolutePath}/wallpaper")
            return null
        }
        wallpaperBitmap = decode(file, 1080)
        Log.d(TAG, "wallpaper: ${file.absolutePath}")
        return wallpaperBitmap
    }

    /** Иконка приложения по slug, либо null (движок нарисует заглушку). */
    fun icon(slug: String): Bitmap? {
        val key = slug.lowercase()
        iconCache.get(key)?.let { return it }
        val bitmap = iconFile(key)?.let { decode(it, 320) }
        if (bitmap != null) iconCache.put(key, bitmap)
        return bitmap
    }

    private fun iconFile(slug: String): File? {
        val iconRoot = File(root, "App_Icon")
        for (dir in themes(iconRoot)) {
            images(dir).firstOrNull { matches(it, slug) }?.let { return it }
        }
        return images(iconRoot).firstOrNull { matches(it, slug) }
    }

    private fun matches(file: File, slug: String): Boolean {
        val name = file.nameWithoutExtension.lowercase()
        return name == slug || name == "ic_$slug" || name == "${slug}_icon"
    }

    private fun wallpaperFile(): File? {
        val wallpaperRoot = File(root, "wallpaper")
        val dirs = directories(wallpaperRoot)
        val preferred = dirs.firstOrNull { it.name.lowercase().contains("hyper") }
        val ordered = buildList {
            if (preferred != null) add(preferred)
            addAll(dirs.filter { it != preferred })
        }
        for (dir in ordered) {
            images(dir).firstOrNull()?.let { return it }
        }
        return images(wallpaperRoot).firstOrNull()
    }

    private fun themes(iconRoot: File): List<File> =
        directories(iconRoot).sortedWith(
            compareBy<File> { if (it.name.lowercase().contains("hyper")) 0 else 1 }
                .thenBy { it.name.lowercase() },
        )

    private fun directories(dir: File): List<File> =
        runCatching { dir.listFiles() }.getOrNull()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    private fun images(dir: File): List<File> =
        runCatching { dir.listFiles() }.getOrNull()
            ?.filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() in IMAGE_EXTENSIONS }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    private fun decode(file: File, targetWidth: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= targetWidth) sampleSize *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        }
    } catch (error: Throwable) {
        Log.w(TAG, "не удалось прочитать ${file.name}: ${error.message}")
        null
    }
}
