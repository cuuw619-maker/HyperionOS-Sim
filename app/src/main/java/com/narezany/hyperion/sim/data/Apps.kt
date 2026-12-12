package com.narezany.hyperion.sim.data

/**
 * Приложение на симулированном рабочем столе.
 *
 * @param slug имя иконки в /storage/emulated/0/HyperionOS/App_Icon/<тема>/
 *             (ищутся `<slug>.png`, `ic_<slug>.png`, `<slug>_icon.png`).
 * @param colorTop / colorBottom цвета заглушки, пока PNG нет.
 */
data class SimApp(
    val label: String,
    val slug: String,
    val colorTop: Int,
    val colorBottom: Int,
)

object Apps {

    private fun app(label: String, slug: String, top: Long, bottom: Long) =
        SimApp(label, slug, top.toInt(), bottom.toInt())

    /** Иконки в нижнем доке. */
    val dock: List<SimApp> = listOf(
        app("Телефон", "phone", 0xFF4ADE80, 0xFF166534),
        app("Сообщения", "messages", 0xFF60A5FA, 0xFF1D4ED8),
        app("Камера", "camera", 0xFFA3ADBF, 0xFF1F2937),
        app("Браузер", "browser", 0xFF818CF8, 0xFF3730A3),
    )

    /** Первая страница рабочего стола (4×3). */
    val pageOne: List<SimApp> = listOf(
        app("Галерея", "gallery", 0xFFFB7185, 0xFF9F1239),
        app("Настройки", "settings", 0xFFCBD5E1, 0xFF475569),
        app("Часы", "clock", 0xFF94A3B8, 0xFF0F172A),
        app("Калькулятор", "calculator", 0xFFFBBF24, 0xFFB45309),
        app("Файлы", "files", 0xFFFCD34D, 0xFF92400E),
        app("Музыка", "music", 0xFFF87171, 0xFF9F1239),
        app("Заметки", "notes", 0xFFFDE68A, 0xFFB45309),
        app("Погода", "weather", 0xFF7DD3FC, 0xFF0369A1),
        app("Карты", "maps", 0xFF5EEAD4, 0xFF115E59),
        app("Почта", "mail", 0xFF93C5FD, 0xFF1E40AF),
        app("Магазин", "store", 0xFFC4B5FD, 0xFF5B21B6),
        app("Игры", "games", 0xFFD8B4FE, 0xFF6B21A8),
    )

    /** Вторая страница (4×2). */
    val pageTwo: List<SimApp> = listOf(
        app("Календарь", "calendar", 0xFFFDA4AF, 0xFF9F1239),
        app("Диктофон", "recorder", 0xFFFCA5A5, 0xFF7F1D1D),
        app("Компас", "compass", 0xFFA7F3D0, 0xFF065F46),
        app("Переводчик", "translate", 0xFF93C5FD, 0xFF1E3A8A),
        app("Книги", "books", 0xFFFDE68A, 0xFF78350F),
        app("Здоровье", "health", 0xFFFBCFE8, 0xFF9D174D),
        app("Кошелёк", "wallet", 0xFFC7D2FE, 0xFF3730A3),
        app("Подкасты", "podcasts", 0xFFE9D5FF, 0xFF6B21A8),
    )

    val pages: List<List<SimApp>> = listOf(pageOne, pageTwo)

    val all: List<SimApp> = dock + pageOne + pageTwo
}
