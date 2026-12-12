package com.narezany.hyperion.sim.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.util.Log
import android.util.LruCache
import com.narezany.hyperion.engine.FrameGeometry
import java.io.File

/**
 * Ресурсы симуляции из /storage/emulated/0/HyperionOS:
 *
 *   wallpaper/<тема>/<имя>.jpg      — обои (берётся случайная из темы)
 *   App_Icon/<тема>/<имя>.png       — иконки; из них же строится список приложений
 *   phoneFrame/<имя>.png           — готовый корпус телефона (если подходит)
 *
 * Каталоги индексируются один раз: в кадре не должно быть ни одного
 * обращения к файловой системе. Если файлов нет — возвращается null,
 * движок рисует заглушки.
 */
object AssetStore {

    private const val TAG = "HyperionAssets"
    private const val DEFAULT_ROOT = "/storage/emulated/0/HyperionOS"
    private val IMAGE_EXTENSIONS = setOf("png", "webp", "jpg", "jpeg")

    /** Порядок, в котором приложения попадают на рабочий стол. */
    private val PREFERRED = listOf(
        "phone", "messages", "camera", "browser", "gallery", "settings",
        "clock", "calculator", "files", "music", "notes", "calendar",
        "weather", "maps", "mail", "store", "games", "compass",
        "recorder", "translate", "books", "health", "wallet", "podcasts",
    )

    private val LABELS = mapOf(
        "phone" to "Телефон",
        "messages" to "Сообщения",
        "camera" to "Камера",
        "browser" to "Браузер",
        "gallery" to "Галерея",
        "settings" to "Настройки",
        "clock" to "Часы",
        "calculator" to "Калькулятор",
        "files" to "Файлы",
        "music" to "Музыка",
        "notes" to "Заметки",
        "calendar" to "Календарь",
        "weather" to "Погода",
        "maps" to "Карты",
        "mail" to "Почта",
        "store" to "Магазин",
        "games" to "Игры",
        "compass" to "Компас",
        "recorder" to "Диктофон",
        "translate" to "Переводчик",
        "books" to "Книги",
        "health" to "Здоровье",
        "wallet" to "Кошелёк",
        "podcasts" to "Подкасты",
    )

    private val iconCache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private var iconIndex: Map<String, File>? = null
    private var wallpaperBitmap: Bitmap? = null
    private var wallpaperLoaded = false
    private var frameBitmap: Bitmap? = null
    private var frameLoaded = false

    val root: File
        get() {
            val primary = File(DEFAULT_ROOT)
            if (primary.isDirectory) return primary
            return File(Environment.getExternalStorageDirectory(), "HyperionOS")
        }

    fun canReadResources(): Boolean =
        runCatching { root.isDirectory && root.canRead() }.getOrDefault(false)

    /** Сбрасывает кэши, чтобы подхватить новые иконки, обои и рамку. */
    fun refresh() {
        iconCache.evictAll()
        iconIndex = null
        wallpaperBitmap = null
        wallpaperLoaded = false
        frameBitmap = null
        frameLoaded = false
    }

    // --- Приложения -----------------------------------------------------

    /** Все приложения, для которых нашлась иконка, в порядке [PREFERRED]. */
    fun iconSlugs(): List<String> {
        val index = index()
        if (index.isEmpty()) return emptyList()
        val ordered = ArrayList<String>(index.size)
        for (slug in PREFERRED) if (index.containsKey(slug)) ordered.add(slug)
        for (slug in index.keys) if (!ordered.contains(slug)) ordered.add(slug)
        return ordered
    }

    fun label(slug: String): String =
        LABELS[slug] ?: slug.replaceFirstChar { it.uppercaseChar() }

    fun icon(slug: String): Bitmap? {
        val key = slug.lowercase()
        iconCache.get(key)?.let { return it }
        val file = index()[key] ?: return null
        val bitmap = decode(file, 320) ?: return null
        iconCache.put(key, bitmap)
        return bitmap
    }

    private fun index(): Map<String, File> {
        iconIndex?.let { return it }
        val iconRoot = File(root, "App_Icon")
        val result = LinkedHashMap<String, File>()
        for (dir in themes(iconRoot)) {
            for (file in images(dir)) {
                val slug = slugOf(file)
                if (slug.isNotEmpty() && !result.containsKey(slug)) result[slug] = file
            }
        }
        iconIndex = result
        Log.d(TAG, "иконок найдено: ${result.size} (${result.keys.joinToString()})")
        return result
    }

    // --- Обои -----------------------------------------------------------

    fun wallpaper(): Bitmap? {
        if (wallpaperLoaded) return wallpaperBitmap
        wallpaperLoaded = true
        val wallpaperRoot = File(root, "wallpaper")
        val dirs = directories(wallpaperRoot)
        val preferred = dirs.firstOrNull { it.name.lowercase().contains("hyper") }
        val ordered = buildList {
            if (preferred != null) add(preferred)
            addAll(dirs.filter { it != preferred })
        }
        val candidates = ArrayList<File>()
        for (dir in ordered) candidates.addAll(images(dir))
        candidates.addAll(images(wallpaperRoot))
        if (candidates.isEmpty()) {
            Log.d(TAG, "обоев нет в ${wallpaperRoot.absolutePath}")
            return null
        }
        val file = candidates.random()
        wallpaperBitmap = decode(file, 1080)
        Log.d(TAG, "обои: ${file.absolutePath}")
        return wallpaperBitmap
    }

    // --- Корпус ---------------------------------------------------------

    /**
     * Картинка корпуса из phoneFrame/, у которой внутри есть тёмный экран.
     * Картинки без экрана (логотипы, камера) пропускаются.
     */
    fun phoneFrame(): Bitmap? {
        if (frameLoaded) return frameBitmap
        frameLoaded = true
        val dir = File(root, "phoneFrame")
        val files = images(dir).sortedWith(
            compareBy<File> { frameRank(it.name) }.thenBy { it.name.lowercase() },
        )
        for (file in files) {
            val bitmap = decode(file, 1400) ?: continue
            if (FrameGeometry.screenRect(bitmap) != null) {
                frameBitmap = bitmap
                Log.d(TAG, "корпус: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
                return bitmap
            }
            Log.d(TAG, "корпус ${file.name} не подошёл: экран не найден")
        }
        return null
    }

    private fun frameRank(name: String): Int = when {
        name.contains("frame", ignoreCase = true) -> 0
        name.contains("cam", ignoreCase = true) -> 9
        else -> 1
    }

    // --- Файлы ----------------------------------------------------------

    fun slugOf(file: File): String {
        var name = file.nameWithoutExtension.lowercase()
        if (name.startsWith("ic_")) name = name.substring(3)
        if (name.endsWith("_icon")) name = name.dropLast(5)
        if (name.endsWith("_ic")) name = name.dropLast(3)
        return name.trim()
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
