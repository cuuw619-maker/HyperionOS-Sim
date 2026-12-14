package com.hyperionos.sim.ui

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import com.hyperionos.engine.Colors
import com.hyperionos.engine.Density
import com.hyperionos.engine.Ease
import com.hyperionos.engine.Surface
import com.hyperionos.engine.Theme
import com.hyperionos.sim.data.SystemStatus
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Содержимое экранов приложений: у каждого своё, настоящее и живое.
 *
 * Состояние хранится здесь и переживает закрытие приложения. Разметка одна
 * и та же для рисования и для попаданий пальцем; касание в [onTouch] меняет
 * состояние, [update] двигает все переходы — переключатели, вкладки, шторку
 * клавиатуры и страницу «О телефоне» — пружинно, а не рывком.
 */
object AppContent {

    private const val CARD = 0xFF171B23.toInt()
    private const val CARD_SOFT = 0xFF1B202A.toInt()
    private const val ROW = 0xFF1E2430.toInt()
    private const val ROW_ALT = 0xFF232A38.toInt()
    private const val MUTED = 0xFFAEB6C2.toInt()
    private const val DIVIDER = 0xFF262C37.toInt()

    private data class Chat(
        val name: String,
        val text: String,
        val time: String,
        val color: Int,
        val unread: Int,
    )

    private class Message(val text: String, val mine: Boolean, val time: String)

    private class Setting(
        val title: String,
        val value: String,
        val on: Boolean,
        val glyph: String,
        val switch: Boolean,
    )

    private class FileRow(val name: String, val meta: String, val color: Int, val glyph: String)

    private class Track(
        val title: String,
        val artist: String,
        val seconds: Int,
        val top: Int,
        val bottom: Int,
    )

    private val CHATS = listOf(
        Chat("Аня", "Привет! Как дела?", "12:04", 0xFF4ADE80.toInt(), 2),
        Chat("Максим", "Скинул файлы, посмотри", "11:32", 0xFF60A5FA.toInt(), 0),
        Chat("Работа", "Созвон в 15:00", "10:18", 0xFFC4B5FD.toInt(), 5),
        Chat("Мама", "Не забудь позвонить", "09:47", 0xFFFB7185.toInt(), 0),
        Chat("Курьер", "Заказ будет через час", "Вчера", 0xFFFBBF24.toInt(), 0),
        Chat("Друзья", "В субботу гуляем?", "Вчера", 0xFF5EEAD4.toInt(), 1),
    )

    private val CHAT_HISTORY = arrayOf(
        arrayOf(
            Message("Привет! Как дела?", false, "12:01"),
            Message("Привет! Всё отлично, а у тебя?", true, "12:03"),
            Message("Тоже хорошо. Может, встретимся вечером?", false, "12:04"),
        ),
        arrayOf(
            Message("Скинул файлы, посмотри", false, "11:29"),
            Message("Спасибо, уже открываю", true, "11:31"),
            Message("Если что-то не так — напиши", false, "11:32"),
        ),
        arrayOf(
            Message("Созвон в 15:00", false, "10:12"),
            Message("Понял, буду", true, "10:15"),
            Message("Подготовь, пожалуйста, отчёт", false, "10:18"),
        ),
        arrayOf(
            Message("Не забудь позвонить", false, "09:45"),
            Message("Обязательно позвоню вечером", true, "09:46"),
            Message("Хорошо, жду", false, "09:47"),
        ),
        arrayOf(
            Message("Заказ будет через час", false, "Вчера"),
            Message("Спасибо, жду", true, "Вчера"),
            Message("Курьер позвонит заранее", false, "Вчера"),
        ),
        arrayOf(
            Message("В субботу гуляем?", false, "Вчера"),
            Message("Давай! Во сколько?", true, "Вчера"),
            Message("В 18:00 у парка", false, "Вчера"),
        ),
    )

    private val conversations = Array(CHATS.size) { index ->
        ArrayList<Message>().apply { addAll(CHAT_HISTORY[index]) }
    }
    private val inputs = Array(CHATS.size) { StringBuilder() }
    private val unread = IntArray(CHATS.size) { CHATS[it].unread }
    private val lastTexts = Array(CHATS.size) { CHATS[it].text }
    private val lastTimes = Array(CHATS.size) { CHATS[it].time }

    private val SETTINGS = listOf(
        Setting("Wi-Fi", "Домашняя сеть", true, "wifi", true),
        Setting("Bluetooth", "Наушники", true, "bluetooth", true),
        Setting("Мобильная сеть", "5G", true, "cellular", true),
        Setting("Экран", "Авто-яркость", true, "display", true),
        Setting("Звук", "70%", true, "volume", true),
        Setting("Батарея", "87% · до вечера", true, "battery", true),
        Setting("О телефоне", "unknown", true, "info", false),
    )
    private val SETTING_SECTIONS = intArrayOf(0, 3, 6)
    private val SETTING_SECTION_TITLES = arrayOf("СЕТЬ", "СИСТЕМА", "УСТРОЙСТВО")

    private val FILES = listOf(
        FileRow("DCIM", "1 240 файлов · 8,4 ГБ", 0xFF2F6FB8.toInt(), "photo"),
        FileRow("Download", "316 файлов · 2,1 ГБ", 0xFF2E7D5A.toInt(), "download"),
        FileRow("Documents", "84 файла · 640 МБ", 0xFF9A7B2E.toInt(), "text"),
        FileRow("Music", "512 файлов · 3,8 ГБ", 0xFF6B4B9A.toInt(), "music"),
        FileRow("Pictures", "2 106 файлов · 12,7 ГБ", 0xFF9A3B55.toInt(), "album"),
    )

    private val FOLDER_FILES = arrayOf(
        listOf(
            "IMG_2041.jpg" to "4,2 МБ · 12 мая",
            "IMG_2042.jpg" to "3,8 МБ · 12 мая",
            "VID_0031.mp4" to "48 МБ · 11 мая",
            "IMG_2043.jpg" to "4,0 МБ · 10 мая",
            "Screenshot.png" to "820 КБ · 9 мая",
        ),
        listOf(
            "hyperion.apk" to "24 МБ · сегодня",
            "notes.txt" to "12 КБ · вчера",
            "backup.zip" to "310 МБ · 8 мая",
            "photo.jpg" to "2,9 МБ · 5 мая",
            "manual.pdf" to "6,1 МБ · 1 мая",
        ),
        listOf(
            "Договор.pdf" to "1,2 МБ · 12 мая",
            "Отчёт.docx" to "540 КБ · 10 мая",
            "Таблица.xlsx" to "210 КБ · 8 мая",
            "Скан.jpg" to "3,3 МБ · 4 мая",
            "Заметки.txt" to "8 КБ · 2 мая",
        ),
        listOf(
            "Ocean Drive.mp3" to "8,4 МБ · 4:12",
            "Night Runner.mp3" to "7,1 МБ · 3:15",
            "Soft Light.mp3" to "9,2 МБ · 4:14",
            "Afterglow.mp3" to "7,8 МБ · 3:31",
            "Playlist.m3u" to "2 КБ · вчера",
        ),
        listOf(
            "Закат.png" to "5,1 МБ · 12 мая",
            "Горы.jpg" to "4,7 МБ · 9 мая",
            "Город.jpg" to "3,9 МБ · 7 мая",
            "Море.jpg" to "4,4 МБ · 3 мая",
            "Аватар.png" to "640 КБ · 1 мая",
        ),
    )

    private val TRACKS = listOf(
        Track("Ocean Drive", "Hyperion Sound", 228, 0xFF2F6FB8.toInt(), 0xFF38265E.toInt()),
        Track("Night Runner", "Neon District", 195, 0xFF1E6F6A.toInt(), 0xFF1B2A45.toInt()),
        Track("Soft Light", "Aurora Line", 254, 0xFFB0558A.toInt(), 0xFF262145.toInt()),
        Track("Afterglow", "Hyperion Sound", 211, 0xFF3B5A7A.toInt(), 0xFF2A1D3D.toInt()),
    )

    private val MONTHS_NOM = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )
    private val WEEKDAYS = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    private val DIRECTIONS = arrayOf("С", "С-В", "В", "Ю-В", "Ю", "Ю-З", "З", "С-З")

    private val KEYPAD = arrayOf(
        arrayOf("1", "2", "3"), arrayOf("4", "5", "6"),
        arrayOf("7", "8", "9"), arrayOf("*", "0", "#"),
    )
    private val CALC_KEYS = arrayOf(
        arrayOf("C", "±", "%", "÷"), arrayOf("7", "8", "9", "×"),
        arrayOf("4", "5", "6", "−"), arrayOf("1", "2", "3", "+"),
        arrayOf("0", ".", "="),
    )
    private val OPERATORS = setOf("÷", "×", "−", "+", "=")

    private val KB_ROWS = arrayOf(
        "йцукенгшщзхъ",
        "фывапролджэ",
        "ячсмитьбю",
    )

    // "О телефоне" — значения не привязаны к конкретному устройству:
    // как в системе, где железо может быть неизвестно, стоит "unknown".
    private val ABOUT_ROWS = arrayOf(
        "unknown" to "Название устройства",
        "unknown" to "Процессор",
        "?? ГГц · ?? ядер" to "Частота",
        "?? %" to "Загрузка",
        "??/?? ГБ" to "ОЗУ",
        "??/?? ГБ" to "Память телефона",
        "?? %" to "Сжатие памяти",
        "unknown" to "Чип и батарея",
    )

    private val PHOTO_COLORS = intArrayOf(
        0xFF1F3A5F.toInt(), 0xFF3B2B52.toInt(), 0xFF2B4A3F.toInt(),
        0xFF52392B.toInt(), 0xFF2C3550.toInt(), 0xFF4A2B3B.toInt(),
        0xFF243C4A.toInt(), 0xFF3A4A24.toInt(), 0xFF3F2F4A.toInt(),
    )

    private val ALBUM_NAMES = arrayOf("Камера", "Скриншоты", "Загрузки", "Избранное")
    private val ALBUM_COUNTS = arrayOf("428 фото", "126 фото", "64 фото", "18 фото")
    private val ALBUM_COLORS = arrayOf(
        0xFF35507A.toInt(), 0xFF53406B.toInt(), 0xFF2F5A4B.toInt(), 0xFF6A4436.toInt(),
    )

    private val box = RectF()
    private val cell = RectF()
    private val line = Path()

    // --- Состояние -------------------------------------------------------

    private val phoneDigits = StringBuilder()
    private var calling = false
    private var callSeconds = 0f
    private var callAnim = 0f
    private var callMuted = false
    private var callSpeaker = false

    private var calcValue = "0"
    private var calcAcc = 0.0
    private var calcOp: Char? = null
    private var calcFresh = true
    private var calcExpr = ""
    private var calcPressed: String? = null
    private var calcPressAnim = 0f
    private var lastOp: Char? = null
    private var lastRight: Double? = null

    private var messagesTab = 0
    private var messagesTabAnim = 0f
    private var openChat = -1
    private var keyboardOpen = false
    private var keyboardAnim = 0f

    private var galleryTab = 0
    private var galleryTabAnim = 0f
    private var openPhoto = -1

    private var settingsPage = 0
    private var aboutAnim = 0f
    private val switchAnim = FloatArray(SETTINGS.size) { if (SETTINGS[it].on) 1f else 0f }

    private var alarmOn = true

    private var openFolder = -1
    private var selectedFile = -1

    private var playing = false
    private var track = 0
    private var position = 0.37f

    private var monthShift = 0
    private var selectedDay = -1

    private var heading = 42f
    private var targetHeading = 42f

    // --- Ввод ------------------------------------------------------------

    fun onTouch(
        slug: String,
        action: Int,
        x: Float,
        y: Float,
        area: RectF,
        density: Density,
        theme: Theme,
    ): Boolean {
        if (action != MotionEvent.ACTION_DOWN) return false
        return when (slug) {
            "phone" -> touchPhone(x, y, area, density, theme)
            "messages" -> touchMessages(x, y, area, density, theme)
            "gallery" -> touchGallery(x, y, area, density)
            "settings" -> touchSettings(x, y, area, density)
            "clock" -> touchClock(x, y, area, density)
            "calculator" -> touchCalculator(x, y, area, density)
            "files" -> touchFiles(x, y, area, density)
            "music" -> touchMusic(x, y, area, density)
            "calendar" -> touchCalendar(x, y, area, density)
            "compass" -> touchCompass(x, y, area, density)
            else -> false
        }
    }

    /** Кадровая анимация: пружины переключателей, вкладок, клавиатуры. */
    fun update(dt: Float): Boolean {
        var active = false
        val step = min(1f, dt * 15f)

        for (index in SETTINGS.indices) {
            val target = if (settingOnTarget(index)) 1f else 0f
            val diff = target - switchAnim[index]
            if (abs(diff) > 0.002f) {
                switchAnim[index] += diff * step
                active = true
            } else if (switchAnim[index] != target) {
                switchAnim[index] = target
            }
        }
        active = animate(messagesTab.toFloat(), messagesTabAnim, step) { messagesTabAnim = it } || active
        active = animate(galleryTab.toFloat(), galleryTabAnim, step) { galleryTabAnim = it } || active
        active = animate(if (keyboardOpen) 1f else 0f, keyboardAnim, step) { keyboardAnim = it } || active
        active = animate(if (settingsPage == 1) 1f else 0f, aboutAnim, step) { aboutAnim = it } || active
        active = animate(if (calling) 1f else 0f, callAnim, step) { callAnim = it } || active
        if (calcPressAnim > 0.001f) {
            calcPressAnim = (calcPressAnim - dt * 5f).coerceAtLeast(0f)
            active = true
        }

        if (playing) {
            val duration = TRACKS[track].seconds.toFloat()
            position += dt / duration
            if (position >= 1f) {
                position = 0f
                track = (track + 1) % TRACKS.size
            }
            active = true
        }
        if (calling) {
            callSeconds += dt
            active = true
        }
        val diff = angleDelta(heading, targetHeading)
        if (abs(diff) > 0.25f) {
            heading = (heading + diff * min(1f, dt * 9f) + 360f) % 360f
            active = true
        } else if (heading != targetHeading) {
            heading = targetHeading
            active = true
        }
        return active
    }

    private inline fun animate(target: Float, value: Float, step: Float, set: (Float) -> Unit): Boolean {
        val diff = target - value
        return if (abs(diff) > 0.002f) {
            set(value + diff * step)
            true
        } else {
            if (value != target) set(target)
            false
        }
    }

    private var settingsOn = BooleanArray(SETTINGS.size) { SETTINGS[it].on }

    private fun settingOnTarget(index: Int): Boolean = settingsOn[index]

    /** Системная кнопка «назад»: сначала закрывает вложенные экраны. */
    fun onBack(slug: String): Boolean {
        return when (slug) {
            "settings" -> if (settingsPage != 0) {
                settingsPage = 0
                true
            } else false
            "messages" -> when {
                keyboardOpen -> {
                    keyboardOpen = false
                    true
                }
                openChat >= 0 -> {
                    openChat = -1
                    true
                }
                else -> false
            }
            "gallery" -> when {
                openPhoto >= 0 -> {
                    openPhoto = -1
                    true
                }
                galleryTab != 0 -> {
                    galleryTab = 0
                    true
                }
                else -> false
            }
            "files" -> if (openFolder >= 0) {
                openFolder = -1
                selectedFile = -1
                true
            } else false
            "phone" -> if (calling) {
                calling = false
                callSeconds = 0f
                true
            } else false
            else -> false
        }
    }

    /** Сброс приложения из выпадающего меню. */
    fun reset(slug: String) {
        when (slug) {
            "phone" -> {
                phoneDigits.setLength(0)
                calling = false
                callSeconds = 0f
                callAnim = 0f
                callMuted = false
                callSpeaker = false
            }
            "calculator" -> {
                calcValue = "0"
                calcAcc = 0.0
                calcOp = null
                calcFresh = true
                calcExpr = ""
                calcPressed = null
                calcPressAnim = 0f
                lastOp = null
                lastRight = null
            }
            "messages" -> {
                openChat = -1
                keyboardOpen = false
                for (input in inputs) input.setLength(0)
                for (index in unread.indices) unread[index] = CHATS[index].unread
            }
            "gallery" -> {
                openPhoto = -1
                galleryTab = 0
            }
            "settings" -> {
                settingsPage = 0
                for (index in settingsOn.indices) settingsOn[index] = SETTINGS[index].on
                for (index in switchAnim.indices) switchAnim[index] = if (SETTINGS[index].on) 1f else 0f
            }
            "clock" -> alarmOn = true
            "files" -> {
                openFolder = -1
                selectedFile = -1
            }
            "music" -> {
                playing = false
                track = 0
                position = 0f
            }
            "calendar" -> {
                monthShift = 0
                selectedDay = -1
            }
            "compass" -> {
                heading = 42f
                targetHeading = 42f
            }
        }
    }

    // --- Рисование -------------------------------------------------------

    fun draw(
        surface: Surface,
        density: Density,
        theme: Theme,
        slug: String,
        area: RectF,
    ) {
        when (slug) {
            "phone" -> drawPhone(surface, density, theme, area)
            "messages" -> drawMessages(surface, density, theme, area)
            "gallery" -> drawGallery(surface, density, theme, area)
            "settings" -> drawSettings(surface, density, theme, area)
            "clock" -> drawClock(surface, density, theme, area)
            "calculator" -> drawCalculator(surface, density, theme, area)
            "files" -> drawFiles(surface, density, theme, area)
            "music" -> drawMusic(surface, density, theme, area)
            "calendar" -> drawCalendar(surface, density, theme, area)
            "compass" -> drawCompass(surface, density, theme, area)
            else -> drawMusic(surface, density, theme, area)
        }
    }

    // --- Телефон ---------------------------------------------------------

    private fun drawPhone(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val cx = area.centerX()
        surface.textCentered(
            "Наберите номер",
            cx, area.top + density.dp(18f), density.sp(12f), MUTED,
        )
        val number = phoneDigits.toString()
        val shown = if (number.isEmpty()) "0" else formatDial(number)
        val numberSize = fitTextSize(
            surface, shown, area.width() - density.dp(76f),
            density.sp(if (number.length > 10) 26f else 38f), density.sp(19f),
            bold = true,
        )
        surface.textCentered(
            shown,
            cx, area.top + density.dp(66f),
            numberSize,
            if (number.isEmpty()) MUTED else theme.textPrimary,
            bold = true,
        )
        if (calling) {
            surface.textCentered(
                "Вызов · ${clockTime(callSeconds.toInt())}",
                cx, area.top + density.dp(94f), density.sp(11.5f), theme.accent, bold = true,
            )
        } else if (number.isNotEmpty()) {
            val back = backspaceRect(area, density)
            Glyphs.draw(surface, "erase", back.centerX(), back.centerY(), density.dp(19f), MUTED)
        }

        val side = density.dp(18f)
        val keypadTop = area.top + density.dp(112f)
        val cellWidth = (area.width() - side * 2f) / 3f
        val cellHeight = min(density.dp(64f), (area.bottom - keypadTop - density.dp(96f)) / 4f)
        val diameter = min(cellWidth, cellHeight) - density.dp(10f)

        for (row in KEYPAD.indices) {
            for (column in 0..2) {
                val cx2 = area.left + side + cellWidth * column + cellWidth / 2f
                val cy2 = keypadTop + cellHeight * row + cellHeight / 2f
                surface.circle(cx2, cy2, diameter / 2f, ROW)
                surface.textCentered(
                    KEYPAD[row][column],
                    cx2, cy2, density.sp(22f), theme.textPrimary,
                )
            }
        }

        val callY = area.bottom - density.dp(34f)
        surface.circle(cx, callY, density.dp(30f), if (calling) 0xFFEF4444.toInt() else theme.accent)
        Glyphs.draw(
            surface,
            if (calling) "close" else "phone",
            cx, callY, density.dp(24f), theme.onAccent,
        )

        // Новый экран вызова, а не просто перекрашенная кнопка: он
        // выезжает снизу и растворяется обратно при завершении.
        if (callAnim > 0.002f) drawCallScreen(surface, density, theme, area)
    }

    /** Полноэкранный вызов: номер, состояние, таймер и кнопки. */
    private fun drawCallScreen(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val e = Ease.outCubic(callAnim.coerceIn(0f, 1f))
        val alpha = (e * 255f).toInt().coerceIn(0, 255)
        val screen = RectF(
            area.left + density.dp(2f),
            area.top + density.dp(4f),
            area.right - density.dp(2f),
            area.bottom - density.dp(4f),
        )
        surface.layerAlpha(screen, alpha) {
            val save = surface.raw.save()
            surface.raw.translate(0f, (1f - e) * density.dp(44f))
            surface.clipRound(screen, density.dp(24f)) {
                surface.gradientRect(
                    screen,
                    screen.left, screen.top, screen.right, screen.bottom,
                    intArrayOf(0xFF1B2433.toInt(), 0xFF0D1119.toInt(), 0xFF090C12.toInt()),
                )
                // Мягкое сияние сверху, как у системного экрана звонка.
                surface.radialRect(
                    RectF(
                        screen.left, screen.top - density.dp(30f),
                        screen.right, screen.top + screen.height() * 0.55f,
                    ),
                    screen.centerX(), screen.top,
                    screen.width() * 0.8f,
                    0x334A7BD5, 0x00000000,
                )

                // Контент в верхней трети, кнопки — внизу: середина не пустая.
                val avatarCy = screen.top + screen.height() * 0.30f
                val connecting = callSeconds < 2.4f
                if (connecting) {
                    for (ring in 0..1) {
                        val phase = ((callSeconds * 0.7f + ring * 0.5f) % 1f)
                        val radius = density.dp(38f) + phase * density.dp(34f)
                        val ringAlpha = ((1f - phase) * 0.5f).coerceIn(0f, 0.5f)
                        surface.strokeRoundRect(
                            RectF(
                                screen.centerX() - radius, avatarCy - radius,
                                screen.centerX() + radius, avatarCy + radius,
                            ),
                            radius, density.dp(1.5f),
                            Colors.withAlpha(theme.accent, ringAlpha),
                        )
                    }
                }
                surface.circle(screen.centerX(), avatarCy, density.dp(35f), 0xFF243044.toInt())
                Glyphs.draw(
                    surface, "phone",
                    screen.centerX(), avatarCy, density.dp(30f), theme.accent,
                )

                val number = phoneDigits.toString()
                val shown = if (number.isEmpty()) "Неизвестный" else formatDial(number)
                val numberSize = fitTextSize(
                    surface, shown, screen.width() - density.dp(48f),
                    density.sp(25f), density.sp(17f), bold = true,
                )
                surface.textCentered(
                    shown,
                    screen.centerX(), avatarCy + density.dp(66f),
                    numberSize,
                    0xFFF2F5FA.toInt(), bold = true,
                )
                val dots = ".".repeat(1 + ((callSeconds * 2f).toInt() % 3))
                val status = if (connecting) {
                    "Вызов$dots"
                } else {
                    "Соединение · ${clockTime(callSeconds.toInt() - 2)}"
                }
                surface.textCentered(
                    status,
                    screen.centerX(), avatarCy + density.dp(92f),
                    density.sp(12f),
                    if (connecting) 0xFF9FB0C8.toInt() else 0xFF8DF0B0.toInt(),
                )

                // Ряд кнопок: микрофон, динамик и завершение.
                val buttonY = screen.bottom - density.dp(104f)
                val step = density.dp(84f)
                val actions = arrayOf(
                    Triple("Микрофон", "mic", callMuted),
                    Triple("Динамик", "speaker", callSpeaker),
                )
                for ((index, action) in actions.withIndex()) {
                    val bx = screen.centerX() + (index * 2 - 1) * step
                    surface.circle(
                        bx, buttonY, density.dp(28f),
                        if (action.third) theme.accent else 0x22FFFFFF,
                    )
                    Glyphs.draw(
                        surface, action.second,
                        bx, buttonY, density.dp(22f),
                        if (action.third) theme.onAccent else 0xFFCBD5E1.toInt(),
                    )
                    surface.textCentered(
                        action.first, bx, buttonY + density.dp(42f),
                        density.sp(10.5f), 0x99FFFFFF.toInt(),
                    )
                }

                val endY = screen.bottom - density.dp(32f)
                surface.circle(screen.centerX(), endY, density.dp(28f), 0xFFEF4444.toInt())
                // Трубка перевёрнута, как на системных экранах завершения звонка.
                val endSave = surface.raw.save()
                surface.raw.translate(screen.centerX(), endY)
                surface.raw.rotate(135f)
                surface.raw.translate(-screen.centerX(), -endY)
                Glyphs.draw(
                    surface, "phone",
                    screen.centerX(), endY, density.dp(22f), 0xFFFFFFFF.toInt(),
                )
                surface.raw.restoreToCount(endSave)
            }
            surface.raw.restoreToCount(save)
        }
    }

    private fun backspaceRect(area: RectF, density: Density): RectF {
        box.set(area.right - density.dp(54f), area.top, area.right, area.top + density.dp(40f))
        return box
    }

    private fun touchPhone(
        x: Float,
        y: Float,
        area: RectF,
        density: Density,
        theme: Theme,
    ): Boolean {
        val cx = area.centerX()

        // Пока открыт экран вызова, касания принадлежат ему.
        if (callAnim > 0.4f) {
            val buttonY = area.bottom - density.dp(4f) - density.dp(104f)
            val endY = area.bottom - density.dp(4f) - density.dp(32f)
            val step = density.dp(84f)
            if (dist(x, y, cx, endY) <= density.dp(44f)) {
                calling = false
                callSeconds = 0f
                return true
            }
            for (index in 0..1) {
                val bx = cx + (index * 2 - 1) * step
                if (dist(x, y, bx, buttonY) <= density.dp(40f)) {
                    if (index == 0) callMuted = !callMuted else callSpeaker = !callSpeaker
                    return true
                }
            }
            return true
        }

        val callY = area.bottom - density.dp(34f)
        val dx = x - cx
        val dy = y - callY
        if (dx * dx + dy * dy <= density.dp(36f) * density.dp(36f)) {
            if (calling) {
                calling = false
                callSeconds = 0f
            } else if (phoneDigits.isNotEmpty()) {
                calling = true
                callSeconds = 0f
            }
            return true
        }
        if (calling) return true

        val back = backspaceRect(area, density)
        if (phoneDigits.isNotEmpty() && inRect(back, x, y)) {
            phoneDigits.setLength(phoneDigits.length - 1)
            return true
        }

        val side = density.dp(18f)
        val keypadTop = area.top + density.dp(112f)
        val cellWidth = (area.width() - side * 2f) / 3f
        val cellHeight = min(density.dp(64f), (area.bottom - keypadTop - density.dp(96f)) / 4f)
        if (y < keypadTop || y > keypadTop + cellHeight * 4f) return false
        if (x < area.left + side || x >= area.left + side + cellWidth * 3f) return false
        val column = ((x - area.left - side) / cellWidth).toInt()
        val row = ((y - keypadTop) / cellHeight).toInt()
        if (column !in 0..2 || row !in 0..3) return false
        if (phoneDigits.length < 14) phoneDigits.append(KEYPAD[row][column])
        return true
    }

    // --- Сообщения -------------------------------------------------------

    private fun drawMessages(surface: Surface, density: Density, theme: Theme, area: RectF) {
        if (openChat in CHATS.indices) {
            drawChat(surface, density, theme, area)
            return
        }
        drawTabs(
            surface, density, theme, area,
            arrayOf("Все", "Непрочитанные"), messagesTabAnim,
        )
        val rowHeight = density.dp(64f)
        val listTop = area.top + density.dp(46f)
        val filtered = ArrayList<Int>()
        for (index in CHATS.indices) {
            if (messagesTab == 0 || unread[index] > 0) filtered.add(index)
        }
        if (filtered.isEmpty()) {
            Glyphs.draw(
                surface, "chat", area.centerX(), area.centerY() - density.dp(16f),
                density.dp(42f), 0x55FFFFFF,
            )
            surface.textCentered(
                "Нет непрочитанных сообщений",
                area.centerX(), area.centerY() + density.dp(24f),
                density.sp(12.5f), MUTED,
            )
            return
        }
        var top = listTop
        for (index in filtered) {
            if (top + rowHeight > area.bottom) break
            val chat = CHATS[index]
            val avatar = density.dp(22f)
            val avatarCx = area.left + density.dp(16f) + avatar
            val avatarCy = top + rowHeight / 2f
            surface.circle(avatarCx, avatarCy, avatar, chat.color)
            surface.textCentered(
                chat.name.take(1), avatarCx, avatarCy, density.sp(16f), 0xFF10131A.toInt(), bold = true,
            )

            val textLeft = avatarCx + avatar + density.dp(12f)
            surface.text(
                chat.name, textLeft, top + density.dp(25f),
                density.sp(14f), theme.textPrimary, bold = true,
            )
            surface.text(
                surface.ellipsize(lastTexts[index], area.width() * 0.62f, density.sp(11.5f)),
                textLeft, top + density.dp(44f), density.sp(11.5f), MUTED,
            )
            surface.text(
                lastTimes[index], area.right - density.dp(16f), top + density.dp(23f),
                density.sp(10.5f), MUTED, align = Paint.Align.RIGHT,
            )

            val badge = unread[index]
            if (badge > 0) {
                val bx = area.right - density.dp(16f) - density.dp(9f)
                val by = top + density.dp(42f)
                surface.circle(bx, by, density.dp(9f), theme.accent)
                surface.textCentered(
                    badge.toString(), bx, by, density.sp(10f), theme.onAccent, bold = true,
                )
            }
            if (index != filtered.last()) {
                surface.fillRect(
                    textLeft, top + rowHeight - density.dp(1f),
                    area.right - density.dp(16f), top + rowHeight, DIVIDER,
                )
            }
            top += rowHeight
        }
    }

    private fun drawChat(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val chat = CHATS[openChat]
        val back = RectF(
            area.left, area.top,
            area.left + density.dp(40f), area.top + density.dp(36f),
        )
        surface.circle(back.centerX(), back.centerY(), density.dp(16f), 0x1FFFFFFF)
        line.reset()
        line.moveTo(back.centerX() + density.dp(2.5f), back.centerY() - density.dp(5f))
        line.lineTo(back.centerX() - density.dp(2.5f), back.centerY())
        line.lineTo(back.centerX() + density.dp(2.5f), back.centerY() + density.dp(5f))
        surface.strokePath(line, density.dp(1.8f), 0xFFFFFFFF.toInt())
        surface.text(
            chat.name, area.left + density.dp(48f), area.top + density.dp(21f),
            density.sp(15f), theme.textPrimary, bold = true,
        )
        surface.text(
            if (keyboardOpen) "печатает…" else "в сети",
            area.right - density.dp(4f), area.top + density.dp(21f),
            density.sp(10.5f), MUTED, align = Paint.Align.RIGHT,
        )

        val kb = keyboardAnim * density.dp(198f)
        val inputTop = area.bottom - kb - density.dp(46f)
        val inputBottom = area.bottom - kb - density.dp(6f)
        val listTop = area.top + density.dp(44f)
        val listBottom = inputTop - density.dp(8f)
        drawChatMessages(surface, density, theme, area, listTop, listBottom)

        // Поле ввода.
        box.set(area.left + density.dp(2f), inputTop, area.right - density.dp(2f), inputBottom)
        surface.roundRect(box, density.dp(19f), ROW)
        val typed = inputs[openChat].toString()
        surface.text(
            if (typed.isEmpty()) {
                if (keyboardOpen) "Введите сообщение" else "Написать сообщение…"
            } else {
                surface.ellipsize(typed, box.width() - density.dp(70f), density.sp(12f))
            },
            box.left + density.dp(16f), box.centerY() + density.sp(4f),
            density.sp(12f),
            if (typed.isEmpty()) MUTED else theme.textPrimary,
        )
        val sendCx = box.right - density.dp(19f)
        surface.circle(sendCx, box.centerY(), density.dp(15f), theme.accent)
        Glyphs.draw(surface, "send", sendCx, box.centerY(), density.dp(14f), theme.onAccent)

        if (keyboardAnim > 0.01f) drawKeyboard(surface, density, theme, area)
    }

    private fun drawChatMessages(
        surface: Surface,
        density: Density,
        theme: Theme,
        area: RectF,
        topLimit: Float,
        bottomLimit: Float,
    ) {
        val size = density.sp(12.5f)
        val lineHeight = density.dp(17f)
        val padH = density.dp(11f)
        val padV = density.dp(10f)
        val maxTextWidth = area.width() * 0.62f
        val gap = density.dp(8f)
        val messages = conversations[openChat]
        if (messages.isEmpty()) {
            surface.textCentered(
                "Начните переписку", area.centerX(), (topLimit + bottomLimit) / 2f,
                density.sp(12f), MUTED,
            )
            return
        }

        val drawn = ArrayList<Message>()
        val heights = ArrayList<Float>()
        var total = 0f
        for (index in messages.indices.reversed()) {
            val message = messages[index]
            val lines = wrapText(surface, message.text, maxTextWidth, size)
            // Запас снизу под время сообщения, чтобы оно не лезло на текст.
            val height = lines.size * lineHeight + padV * 2f + density.dp(6f)
            if (total + height + gap > bottomLimit - topLimit && drawn.isNotEmpty()) break
            drawn.add(0, message)
            heights.add(0, height)
            total += height + gap
        }
        var y = (bottomLimit - total + gap).coerceAtLeast(topLimit)
        for ((index, message) in drawn.withIndex()) {
            val lines = wrapText(surface, message.text, maxTextWidth, size)
            var textWidth = 0f
            for (row in lines) textWidth = maxOf(textWidth, surface.textWidth(row, size))
            val bubbleWidth = textWidth + padH * 2f
            val bubbleHeight = heights[index]
            val left = if (message.mine) {
                area.right - density.dp(4f) - bubbleWidth
            } else {
                area.left + density.dp(4f)
            }
            box.set(left, y, left + bubbleWidth, y + bubbleHeight)
            surface.roundRect(box, density.dp(14f), if (message.mine) theme.accent else ROW)
            val color = if (message.mine) theme.onAccent else theme.textPrimary
            for ((rowIndex, rowText) in lines.withIndex()) {
                surface.text(
                    rowText, left + padH,
                    y + padV + lineHeight * rowIndex + size * 0.82f,
                    size, color,
                )
            }
            surface.text(
                message.time,
                box.right - density.dp(6f),
                y + bubbleHeight - density.dp(5f),
                density.sp(8f),
                if (message.mine) Colors.withAlpha(theme.onAccent, 0.55f) else 0x66FFFFFF,
                align = Paint.Align.RIGHT,
            )
            y += bubbleHeight + gap
        }
    }

    private fun drawKeyboard(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val kb = keyboardAnim * density.dp(198f)
        val top = area.bottom - kb
        surface.fillRect(area.left, top, area.right, area.bottom, 0xF20B0E14.toInt())
        surface.fillRect(area.left, top, area.right, top + density.dp(1f), 0x1FFFFFFF)

        val side = density.dp(6f)
        val gap = density.dp(5f)
        val rowHeight = density.dp(38f)
        val startTop = top + density.dp(8f)
        val usable = area.width() - side * 2f

        for (rowIndex in KB_ROWS.indices) {
            val text = KB_ROWS[rowIndex]
            val keyWidth = (usable - gap * (text.length - 1)) / text.length
            val rowTop = startTop + (rowHeight + gap) * rowIndex
            for (column in text.indices) {
                val left = area.left + side + column * (keyWidth + gap)
                cell.set(left, rowTop, left + keyWidth, rowTop + rowHeight)
                surface.roundRect(cell, density.dp(7f), ROW)
                surface.textCentered(
                    text[column].toString(), cell.centerX(), cell.centerY(),
                    density.sp(14f), theme.textPrimary,
                )
            }
        }

        val rowTop = startTop + (rowHeight + gap) * 3
        val spaceWidth = usable * 0.55f
        val backWidth = usable * 0.18f
        val sendWidth = usable - spaceWidth - backWidth - gap * 2f
        cell.set(area.left + side, rowTop, area.left + side + spaceWidth, rowTop + rowHeight)
        surface.roundRect(cell, density.dp(7f), ROW)
        surface.textCentered("пробел", cell.centerX(), cell.centerY(), density.sp(11f), MUTED)

        val backLeft = cell.right + gap
        cell.set(backLeft, rowTop, backLeft + backWidth, rowTop + rowHeight)
        surface.roundRect(cell, density.dp(7f), ROW)
        Glyphs.draw(surface, "close", cell.centerX(), cell.centerY(), density.dp(15f), theme.textPrimary)

        val sendLeft = cell.right + gap
        cell.set(sendLeft, rowTop, sendLeft + sendWidth, rowTop + rowHeight)
        surface.roundRect(cell, density.dp(7f), theme.accent)
        Glyphs.draw(surface, "send", cell.centerX(), cell.centerY(), density.dp(15f), theme.onAccent)
    }

    private fun touchMessages(
        x: Float,
        y: Float,
        area: RectF,
        density: Density,
        theme: Theme,
    ): Boolean {
        if (openChat in CHATS.indices) {
            if (keyboardAnim > 0.5f) {
                val kbTop = area.bottom - keyboardAnim * density.dp(198f)
                if (y >= kbTop) {
                    handleKeyboardTouch(x, y, area, density)
                    return true
                }
            }
            val back = RectF(
                area.left, area.top,
                area.left + density.dp(40f), area.top + density.dp(36f),
            )
            if (inRect(back, x, y)) {
                if (keyboardOpen) keyboardOpen = false else openChat = -1
                return true
            }
            val kb = keyboardAnim * density.dp(198f)
            val inputTop = area.bottom - kb - density.dp(46f)
            val inputBottom = area.bottom - kb - density.dp(6f)
            if (inRect(area.left, inputTop, area.right, inputBottom, x, y)) {
                val sendCx = area.right - density.dp(2f) - density.dp(19f)
                if (abs(x - sendCx) <= density.dp(22f)) {
                    sendMessage()
                } else {
                    keyboardOpen = true
                }
                return true
            }
            return false
        }
        if (y <= area.top + density.dp(38f)) {
            messagesTab = if (x < area.centerX()) 0 else 1
            return true
        }
        val rowHeight = density.dp(64f)
        val listTop = area.top + density.dp(46f)
        val filtered = ArrayList<Int>()
        for (index in CHATS.indices) {
            if (messagesTab == 0 || unread[index] > 0) filtered.add(index)
        }
        var top = listTop
        for (index in filtered) {
            if (top + rowHeight > area.bottom) break
            if (inRect(area.left, top, area.right, top + rowHeight, x, y)) {
                openChat = index
                unread[index] = 0
                keyboardOpen = false
                return true
            }
            top += rowHeight
        }
        return false
    }

    private fun handleKeyboardTouch(x: Float, y: Float, area: RectF, density: Density) {
        if (openChat !in CHATS.indices) return
        val input = inputs[openChat]
        val side = density.dp(6f)
        val gap = density.dp(5f)
        val rowHeight = density.dp(38f)
        val top = area.bottom - keyboardAnim * density.dp(198f) + density.dp(8f)
        val usable = area.width() - side * 2f

        val rowIndex = ((y - top) / (rowHeight + gap)).toInt()
        if (rowIndex in 0..2) {
            val text = KB_ROWS[rowIndex]
            val keyWidth = (usable - gap * (text.length - 1)) / text.length
            val column = ((x - area.left - side) / (keyWidth + gap)).toInt()
            if (column in text.indices) input.append(text[column])
            return
        }
        if (y < top + (rowHeight + gap) * 3 || y > top + (rowHeight + gap) * 3 + rowHeight) return

        val spaceWidth = usable * 0.55f
        val backWidth = usable * 0.18f
        val spaceLeft = area.left + side
        val backLeft = spaceLeft + spaceWidth + gap
        val sendLeft = backLeft + backWidth + gap
        when {
            x < spaceLeft + spaceWidth -> input.append(' ')
            x < sendLeft -> if (input.isNotEmpty()) input.setLength(input.length - 1)
            x <= area.right - side -> sendMessage()
        }
    }

    private fun sendMessage() {
        if (openChat !in CHATS.indices) return
        val text = inputs[openChat].toString().trim()
        if (text.isEmpty()) return
        val now = Calendar.getInstance()
        val time = String.format(
            "%02d:%02d",
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
        )
        conversations[openChat].add(Message(text, true, time))
        inputs[openChat].setLength(0)
        lastTexts[openChat] = text
        lastTimes[openChat] = time
        unread[openChat] = 0
    }

    private fun wrapText(surface: Surface, text: String, maxWidth: Float, size: Float): List<String> {
        val words = text.split(' ')
        val lines = ArrayList<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (current.isNotEmpty() && surface.textWidth(candidate, size) > maxWidth) {
                lines.add(current.toString())
                current = StringBuilder(word)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    // --- Галерея ---------------------------------------------------------

    private fun galleryTile(index: Int, area: RectF, density: Density, out: RectF): RectF {
        val gap = density.dp(6f)
        val side = density.dp(2f)
        val size = (area.width() - side * 2f - gap * 2f) / 3f
        val top = area.top + density.dp(58f)
        val column = index % 3
        val row = index / 3
        out.set(
            area.left + side + column * (size + gap),
            top + row * (size + gap),
            area.left + side + column * (size + gap) + size,
            top + row * (size + gap) + size,
        )
        return out
    }

    private fun drawGallery(surface: Surface, density: Density, theme: Theme, area: RectF) {
        if (openPhoto in 0 until 9) {
            drawPhotoPreview(surface, density, theme, area)
            return
        }
        drawTabs(
            surface, density, theme, area,
            arrayOf("Фото", "Альбомы"), galleryTabAnim,
        )
        if (galleryTab == 0) {
            surface.text(
                "Недавние", area.left + density.dp(4f), area.top + density.dp(50f),
                density.sp(12.5f), theme.textPrimary, bold = true,
            )
            surface.text(
                "16 фото", area.right - density.dp(4f), area.top + density.dp(50f),
                density.sp(11f), MUTED, align = Paint.Align.RIGHT,
            )
            for (index in 0 until 9) {
                val tile = galleryTile(index, area, density, cell)
                if (tile.bottom > area.bottom) return
                surface.roundRect(tile, density.dp(12f), PHOTO_COLORS[index % PHOTO_COLORS.size])
                surface.circle(
                    tile.left + tile.width() * 0.28f,
                    tile.top + tile.height() * 0.3f,
                    tile.width() * 0.1f, 0x55FFFFFF,
                )
                line.reset()
                line.moveTo(tile.left, tile.bottom)
                line.lineTo(tile.left + tile.width() * 0.45f, tile.top + tile.height() * 0.55f)
                line.lineTo(tile.right, tile.top + tile.height() * 0.85f)
                line.lineTo(tile.right, tile.bottom)
                line.close()
                surface.drawPath(line, 0x22000000)
            }
        } else {
            val gap = density.dp(10f)
            val columnWidth = (area.width() - gap) / 2f
            val top = area.top + density.dp(54f)
            val cardHeight = min(density.dp(132f), (area.bottom - top - gap) / 2f)
            for (index in 0 until 4) {
                val column = index % 2
                val row = index / 2
                val left = area.left + column * (columnWidth + gap)
                val cardTop = top + row * (cardHeight + gap)
                if (cardTop + cardHeight > area.bottom) break
                cell.set(left, cardTop, left + columnWidth, cardTop + cardHeight)
                surface.roundRect(cell, density.dp(16f), ALBUM_COLORS[index])
                surface.gradientRect(
                    cell, cell.left, cell.top, cell.right, cell.bottom,
                    intArrayOf(0x33FFFFFF, 0x00000000, 0x55000000),
                    floatArrayOf(0f, 0.55f, 1f),
                )
                Glyphs.draw(
                    surface, "album", cell.centerX(), cell.centerY() - density.dp(12f),
                    density.dp(34f), 0xCCFFFFFF.toInt(),
                )
                surface.textCentered(
                    ALBUM_NAMES[index], cell.centerX(), cell.bottom - density.dp(28f),
                    density.sp(13f), theme.textPrimary, bold = true,
                )
                surface.textCentered(
                    ALBUM_COUNTS[index], cell.centerX(), cell.bottom - density.dp(12f),
                    density.sp(10f), 0x99FFFFFF.toInt(),
                )
            }
        }
    }

    private fun drawPhotoPreview(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val color = PHOTO_COLORS[openPhoto % PHOTO_COLORS.size]
        val frame = RectF(
            area.left + density.dp(2f), area.top + density.dp(40f),
            area.right - density.dp(2f), area.bottom - density.dp(6f),
        )
        surface.clipRound(frame, density.dp(22f)) {
            surface.fillRect(frame, color)
            surface.gradientRect(
                frame,
                frame.left, frame.top, frame.right, frame.bottom,
                intArrayOf(0xFF0B1220.toInt() or (color and 0x00FFFFFF), color, 0xFF070A10.toInt()),
            )
            surface.circle(
                frame.left + frame.width() * 0.3f, frame.top + frame.height() * 0.26f,
                frame.width() * 0.09f, 0xCCFFF3C4.toInt(),
            )
            line.reset()
            line.moveTo(frame.left, frame.bottom)
            line.lineTo(frame.left + frame.width() * 0.22f, frame.top + frame.height() * 0.66f)
            line.lineTo(frame.left + frame.width() * 0.46f, frame.top + frame.height() * 0.82f)
            line.lineTo(frame.left + frame.width() * 0.68f, frame.top + frame.height() * 0.58f)
            line.lineTo(frame.right, frame.top + frame.height() * 0.88f)
            line.lineTo(frame.right, frame.bottom)
            line.close()
            surface.drawPath(line, 0x66000000)
            line.reset()
            line.moveTo(frame.left, frame.bottom)
            line.lineTo(frame.left + frame.width() * 0.18f, frame.top + frame.height() * 0.82f)
            line.lineTo(frame.left + frame.width() * 0.42f, frame.top + frame.height() * 0.92f)
            line.lineTo(frame.left + frame.width() * 0.72f, frame.top + frame.height() * 0.78f)
            line.lineTo(frame.right, frame.bottom)
            line.close()
            surface.drawPath(line, 0x88000000.toInt())
        }
        val backX = area.left + density.dp(22f)
        val backY = area.top + density.dp(18f)
        surface.circle(backX, backY, density.dp(16f), 0x66000000)
        line.reset()
        line.moveTo(backX + density.dp(2.5f), backY - density.dp(5f))
        line.lineTo(backX - density.dp(2.5f), backY)
        line.lineTo(backX + density.dp(2.5f), backY + density.dp(5f))
        surface.strokePath(line, density.dp(1.8f), 0xFFFFFFFF.toInt())
        surface.text(
            "Фото ${openPhoto + 1} из 9", area.left + density.dp(20f),
            area.bottom - density.dp(22f), density.sp(13f), 0xE6FFFFFF.toInt(), bold = true,
            shadow = 0x88000000.toInt(),
        )
        surface.text(
            "Нажмите, чтобы закрыть", area.right - density.dp(20f),
            area.bottom - density.dp(22f), density.sp(10.5f), 0xCCFFFFFF.toInt(),
            align = Paint.Align.RIGHT, shadow = 0x88000000.toInt(),
        )
    }

    private fun touchGallery(x: Float, y: Float, area: RectF, density: Density): Boolean {
        if (openPhoto in 0 until 9) {
            if (inRect(area.left, area.top, area.right, area.bottom, x, y)) {
                openPhoto = -1
                return true
            }
            return false
        }
        if (y <= area.top + density.dp(38f)) {
            galleryTab = if (x < area.centerX()) 0 else 1
            return true
        }
        if (galleryTab == 0) {
            for (index in 0 until 9) {
                val tile = galleryTile(index, area, density, box)
                if (tile.bottom > area.bottom) break
                if (inRect(tile, x, y)) {
                    openPhoto = index
                    return true
                }
            }
        } else {
            val gap = density.dp(10f)
            val columnWidth = (area.width() - gap) / 2f
            val top = area.top + density.dp(54f)
            val cardHeight = min(density.dp(132f), (area.bottom - top - gap) / 2f)
            for (index in 0 until 4) {
                val column = index % 2
                val row = index / 2
                val left = area.left + column * (columnWidth + gap)
                val cardTop = top + row * (cardHeight + gap)
                if (cardTop + cardHeight > area.bottom) break
                if (inRect(left, cardTop, left + columnWidth, cardTop + cardHeight, x, y)) {
                    galleryTab = 0
                    return true
                }
            }
        }
        return false
    }

    // --- Настройки -------------------------------------------------------

    private fun drawSettings(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val t = Ease.smooth(aboutAnim)
        if (aboutAnim < 0.999f) {
            val save = surface.raw.save()
            surface.raw.translate(-area.width() * 0.18f * t, 0f)
            surface.layerAlpha(area, (255f * (1f - t)).toInt()) {
                drawSettingsMain(surface, density, theme, area)
            }
            surface.raw.restoreToCount(save)
        }
        if (t > 0.001f) {
            val save = surface.raw.save()
            surface.raw.translate(area.width() * 0.18f * (1f - t), 0f)
            surface.layerAlpha(area, (255f * t).toInt()) {
                drawAbout(surface, density, theme, area)
            }
            surface.raw.restoreToCount(save)
        }
    }

    private fun settingRowTop(index: Int, area: RectF, density: Density): Float {
        var top = area.top
        for (i in 0..index) {
            if (i in SETTING_SECTIONS) top += density.dp(22f)
            if (i == index) return top
            top += density.dp(56f) + density.dp(7f)
        }
        return top
    }

    private fun drawSettingsMain(surface: Surface, density: Density, theme: Theme, area: RectF) {
        for ((index, setting) in SETTINGS.withIndex()) {
            val sectionIndex = SETTING_SECTIONS.indexOf(index)
            if (sectionIndex >= 0) {
                surface.text(
                    SETTING_SECTION_TITLES[sectionIndex],
                    area.left + density.dp(6f),
                    settingRowTop(index, area, density) - density.dp(8f),
                    density.sp(9.5f), MUTED, bold = true,
                )
            }
            val top = settingRowTop(index, area, density)
            val rowHeight = density.dp(56f)
            if (top + rowHeight > area.bottom) break
            val row = RectF(area.left, top, area.right, top + rowHeight)
            surface.roundRect(row, density.dp(15f), CARD)

            val iconSize = density.dp(30f)
            val iconLeft = area.left + density.dp(13f)
            val iconCenterY = top + rowHeight / 2f
            val fraction = switchAnim[index]
            surface.roundRect(
                iconLeft, iconCenterY - iconSize / 2f,
                iconLeft + iconSize, iconCenterY + iconSize / 2f,
                density.dp(9f), CARD_SOFT,
            )
            Glyphs.draw(
                surface, setting.glyph,
                iconLeft + iconSize / 2f, iconCenterY,
                density.dp(18f),
                if (fraction > 0.55f) theme.accent else MUTED,
            )

            val textLeft = iconLeft + iconSize + density.dp(12f)
            surface.text(
                setting.title, textLeft, top + density.dp(24f),
                density.sp(13.5f), theme.textPrimary, bold = true,
            )
            val valueText = if (setting.switch && fraction < 0.55f) {
                "Выключено"
            } else {
                setting.value
            }
            surface.text(
                valueText, textLeft, top + density.dp(42f),
                density.sp(11f), MUTED,
            )

            if (setting.switch) {
                drawSwitch(
                    surface, density, theme,
                    area.right - density.dp(14f), iconCenterY, fraction,
                )
            } else {
                val cx = area.right - density.dp(18f)
                line.reset()
                line.moveTo(cx - density.dp(3f), iconCenterY - density.dp(5f))
                line.lineTo(cx + density.dp(2f), iconCenterY)
                line.lineTo(cx - density.dp(3f), iconCenterY + density.dp(5f))
                surface.strokePath(line, density.dp(1.6f), MUTED)
            }
        }
    }

    private fun drawSwitch(
        surface: Surface,
        density: Density,
        theme: Theme,
        right: Float,
        centerY: Float,
        fraction: Float,
    ) {
        val f = fraction.coerceIn(0f, 1f)
        val trackWidth = density.dp(42f)
        val trackHeight = density.dp(24f)
        val trackLeft = right - trackWidth
        val trackTop = centerY - trackHeight / 2f
        cell.set(trackLeft, trackTop, trackLeft + trackWidth, trackTop + trackHeight)
        surface.roundRect(cell, trackHeight / 2f, Colors.mix(ROW_ALT, theme.accent, f))
        val knob = trackHeight / 2f - density.dp(3f)
        val knobCx = trackLeft + trackHeight / 2f + (trackWidth - trackHeight) * f
        surface.circle(knobCx, centerY, knob, 0xFFF2F5FA.toInt())
    }

    private fun drawAbout(surface: Surface, density: Density, theme: Theme, area: RectF) {
        // Своя строка «назад» и заголовок, как в настоящих настройках.
        val backCx = area.left + density.dp(16f)
        val backCy = area.top + density.dp(14f)
        line.reset()
        line.moveTo(backCx + density.dp(2.5f), backCy - density.dp(6f))
        line.lineTo(backCx - density.dp(3.5f), backCy)
        line.lineTo(backCx + density.dp(2.5f), backCy + density.dp(6f))
        surface.strokePath(line, density.dp(2f), theme.textPrimary)
        surface.text(
            "О телефоне", area.left + density.dp(34f),
            area.top + density.dp(20f), density.sp(16f), theme.textPrimary, bold = true,
        )

        val bannerTop = area.top + density.dp(40f)
        val bannerHeight = min(
            density.dp(176f),
            area.width() * 0.56f,
        )
        val banner = RectF(
            area.left + density.dp(2f), bannerTop,
            area.right - density.dp(2f), bannerTop + bannerHeight,
        )
        surface.clipRound(banner, density.dp(14f)) {
            surface.gradientRect(
                banner,
                banner.left, banner.top, banner.right, banner.bottom,
                intArrayOf(0xFFF2A24A.toInt(), 0xFFE96F45.toInt(), 0xFFD34B87.toInt(), 0xFF4D3C8F.toInt()),
                floatArrayOf(0f, 0.42f, 0.72f, 1f),
            )
            // Волны, как на обложке системы.
            line.reset()
            line.moveTo(banner.left, banner.top + bannerHeight * 0.18f)
            line.cubicTo(
                banner.left + banner.width() * 0.32f, banner.top + bannerHeight * 0.02f,
                banner.left + banner.width() * 0.55f, banner.top + bannerHeight * 0.55f,
                banner.right, banner.top + bannerHeight * 0.24f,
            )
            line.lineTo(banner.right, banner.top)
            line.lineTo(banner.left, banner.top)
            line.close()
            surface.drawPath(line, 0x33FFFFFF)

            line.reset()
            line.moveTo(banner.left, banner.top + bannerHeight * 0.62f)
            line.cubicTo(
                banner.left + banner.width() * 0.3f, banner.top + bannerHeight * 0.35f,
                banner.left + banner.width() * 0.62f, banner.top + bannerHeight * 0.9f,
                banner.right, banner.top + bannerHeight * 0.55f,
            )
            line.lineTo(banner.right, banner.bottom)
            line.lineTo(banner.left, banner.bottom)
            line.close()
            surface.drawPath(line, 0x22FFFFFF)

            line.reset()
            line.moveTo(banner.left, banner.bottom - bannerHeight * 0.08f)
            line.cubicTo(
                banner.left + banner.width() * 0.45f, banner.top + bannerHeight * 0.55f,
                banner.left + banner.width() * 0.62f, banner.top + bannerHeight * 0.92f,
                banner.right, banner.top + bannerHeight * 0.72f,
            )
            line.lineTo(banner.right, banner.bottom)
            line.close()
            surface.drawPath(line, 0x22000000)

            val nameSize = density.sp(25f)
            val nameY = banner.centerY() - density.dp(2f)
            surface.textCentered("originOS 6", banner.centerX(), nameY, nameSize, 0xFFFFFFFF.toInt(), bold = true)
            surface.circle(
                banner.centerX() - density.dp(6f),
                nameY + density.dp(20f),
                density.dp(5f),
                0xFFE23A54.toInt(),
            )
        }

        var top = banner.bottom + density.dp(26f)
        surface.textCentered(
            "unknown", area.centerX(), top,
            density.sp(23f), theme.textPrimary, bold = true,
        )
        top += density.dp(22f)
        surface.fillRect(
            area.left + density.dp(16f), top,
            area.right - density.dp(16f), top + density.dp(1f), DIVIDER,
        )

        top += density.dp(8f)
        val available = area.bottom - top - density.dp(4f)
        val rowHeight = (available / ABOUT_ROWS.size).coerceIn(density.dp(28f), density.dp(42f))
        for ((index, row) in ABOUT_ROWS.withIndex()) {
            val rowTop = top + index * rowHeight
            if (rowTop + rowHeight > area.bottom) break
            val centerY = rowTop + rowHeight / 2f
            val valueSize = density.sp(if (index == 0) 13f else 14f)
            surface.text(
                row.first,
                area.left + density.dp(24f), centerY + density.sp(5f),
                valueSize, theme.textPrimary, bold = true,
            )
            surface.text(
                row.second,
                area.right - density.dp(16f), centerY + density.sp(4f),
                density.sp(10.5f), MUTED, align = Paint.Align.RIGHT,
            )
            if (index < ABOUT_ROWS.size - 1) {
                surface.fillRect(
                    area.left + density.dp(16f), rowTop + rowHeight - density.dp(1f),
                    area.right - density.dp(16f), rowTop + rowHeight,
                    0x1AFFFFFF,
                )
            }
        }
    }

    private fun touchSettings(x: Float, y: Float, area: RectF, density: Density): Boolean {
        if (settingsPage == 1) {
            if (y <= area.top + density.dp(40f) && x <= area.left + density.dp(120f)) {
                settingsPage = 0
                return true
            }
            return false
        }
        for (index in SETTINGS.indices) {
            val top = settingRowTop(index, area, density)
            val rowHeight = density.dp(56f)
            if (top + rowHeight > area.bottom) break
            if (inRect(area.left, top, area.right, top + rowHeight, x, y)) {
                if (index == SETTINGS.size - 1) {
                    settingsPage = 1
                } else {
                    settingsOn[index] = !settingsOn[index]
                }
                return true
            }
        }
        return false
    }

    // --- Часы ------------------------------------------------------------

    private fun clockAlarmRect(area: RectF, density: Density): RectF {
        box.set(area.left, area.bottom - density.dp(52f), area.right, area.bottom - density.dp(8f))
        return box
    }

    private fun drawClock(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val cx = area.centerX()
        val time = SystemStatus.state.time
        surface.textCentered(
            time, cx, area.top + density.dp(52f), density.sp(52f),
            theme.textPrimary, bold = true,
        )
        surface.textCentered(
            SystemStatus.dateLabel, cx, area.top + density.dp(84f),
            density.sp(12.5f), MUTED,
        )

        val radius = min(area.width() * 0.34f, density.dp(108f))
        val cy = area.top + density.dp(120f) + radius
        surface.circle(cx, cy, radius, CARD)
        surface.circle(cx, cy, radius - density.dp(1.5f), 0xFF141821.toInt())

        for (tick in 0 until 12) {
            val angle = Math.toRadians(tick * 30.0 - 90.0)
            val outer = radius - density.dp(6f)
            val inner = outer - if (tick % 3 == 0) density.dp(9f) else density.dp(5f)
            line.reset()
            line.moveTo(
                cx + (cos(angle) * outer).toFloat(),
                cy + (sin(angle) * outer).toFloat(),
            )
            line.lineTo(
                cx + (cos(angle) * inner).toFloat(),
                cy + (sin(angle) * inner).toFloat(),
            )
            surface.strokePath(
                line,
                if (tick % 3 == 0) density.dp(2f) else density.dp(1.2f),
                if (tick % 3 == 0) 0xCCFFFFFF.toInt() else 0x55FFFFFF,
            )
        }

        val minutes = SystemStatus.minute
        val hours = SystemStatus.hour
        drawHand(surface, density, cx, cy, (hours % 12 + minutes / 60f) * 30f - 90f, radius * 0.5f, density.dp(4f), 0xFFF2F5FA.toInt())
        drawHand(surface, density, cx, cy, minutes * 6f - 90f, radius * 0.72f, density.dp(2.6f), 0xFFF2F5FA.toInt())
        val seconds = Calendar.getInstance().get(Calendar.SECOND)
        drawHand(surface, density, cx, cy, seconds * 6f - 90f, radius * 0.8f, density.dp(1.4f), theme.accent)
        surface.circle(cx, cy, density.dp(4f), theme.accent)
        surface.circle(cx, cy, density.dp(1.8f), 0xFF10131A.toInt())

        val alarm = clockAlarmRect(area, density)
        surface.roundRect(alarm, density.dp(16f), CARD)
        surface.text(
            if (alarmOn) "Будильник 07:00" else "Будильник выключен",
            alarm.left + density.dp(16f), alarm.centerY() + density.sp(4f),
            density.sp(12.5f), if (alarmOn) theme.textPrimary else MUTED,
            bold = alarmOn,
        )
        drawSwitch(surface, density, theme, alarm.right - density.dp(14f), alarm.centerY(), if (alarmOn) 1f else 0f)
    }

    private fun drawHand(
        surface: Surface,
        density: Density,
        cx: Float,
        cy: Float,
        degrees: Float,
        length: Float,
        width: Float,
        color: Int,
    ) {
        val angle = Math.toRadians(degrees.toDouble())
        line.reset()
        line.moveTo(cx, cy)
        line.lineTo(cx + (cos(angle) * length).toFloat(), cy + (sin(angle) * length).toFloat())
        surface.strokePath(line, width, color)
    }

    private fun touchClock(x: Float, y: Float, area: RectF, density: Density): Boolean {
        val alarm = clockAlarmRect(area, density)
        if (inRect(alarm, x, y)) {
            alarmOn = !alarmOn
            return true
        }
        return false
    }

    // --- Калькулятор -----------------------------------------------------

    private fun drawCalculator(surface: Surface, density: Density, theme: Theme, area: RectF) {
        // Строка выражения — то, что набрано: «1 200 + 34».
        val expression = when {
            calcOp != null -> buildString {
                append(groupDigits(formatNumber(calcAcc)))
                append(' ')
                append(calcOp)
                if (!calcFresh) {
                    append(' ')
                    append(groupDigits(calcValue))
                }
            }
            else -> calcExpr
        }
        surface.text(
            surface.ellipsize(expression, area.width() - density.dp(20f), density.sp(13f)),
            area.right - density.dp(10f), area.top + density.dp(26f),
            density.sp(13f), MUTED, align = Paint.Align.RIGHT,
        )

        // Результат крупно и всегда целиком: размер подбирается по ширине.
        val shown = groupDigits(calcValue)
        val resultSize = fitTextSize(
            surface, shown, area.width() - density.dp(20f),
            density.sp(50f), density.sp(20f), bold = true,
        )
        surface.text(
            shown,
            area.right - density.dp(10f), area.top + density.dp(82f),
            resultSize,
            if (calcValue == "0") MUTED else theme.textPrimary,
            align = Paint.Align.RIGHT, bold = true,
        )
        surface.fillRect(
            area.left + density.dp(10f), area.top + density.dp(98f),
            area.right - density.dp(10f), area.top + density.dp(99f),
            0x1FFFFFFF,
        )

        val side = density.dp(8f)
        val keypadTop = area.top + density.dp(112f)
        val gap = density.dp(9f)
        val cellWidth = (area.width() - side * 2f - gap * 3f) / 4f
        val cellHeight = min(density.dp(60f), (area.bottom - keypadTop - gap * 4f) / 5f)
        val radius = min(cellWidth, cellHeight) * 0.32f

        for (row in CALC_KEYS.indices) {
            val keys = CALC_KEYS[row]
            val isLast = row == CALC_KEYS.size - 1
            for ((column, key) in keys.withIndex()) {
                val wide = isLast && key == "0"
                val left = area.left + side + column * (cellWidth + gap)
                val top = keypadTop + row * (cellHeight + gap)
                val right = if (wide) left + cellWidth * 2f + gap else left + cellWidth
                cell.set(left, top, right, top + cellHeight)
                val operator = key in OPERATORS
                val base = when {
                    key == "=" -> theme.accent
                    operator -> ROW_ALT
                    key == "C" || key == "±" || key == "%" -> CARD_SOFT
                    else -> ROW
                }
                // Нажатая клавиша чуть светлеет и сжимается — живой отклик.
                val press = if (key == calcPressed) calcPressAnim else 0f
                if (press > 0.01f) {
                    cell.inset(density.dp(2f) * press, density.dp(2f) * press)
                }
                surface.roundRect(
                    cell, radius,
                    if (press > 0.01f) Colors.mix(base, 0xFFFFFFFF.toInt(), 0.18f * press) else base,
                )
                surface.textCentered(
                    key,
                    cell.centerX(), cell.centerY(),
                    density.sp(if (key == "C" || key == "%" || key == "±") 17f else 21f),
                    if (key == "=") theme.onAccent else theme.textPrimary,
                    bold = operator,
                )
            }
        }
    }

    private fun calcKeyAt(x: Float, y: Float, area: RectF, density: Density): String? {
        val side = density.dp(8f)
        val keypadTop = area.top + density.dp(112f)
        val gap = density.dp(9f)
        val cellWidth = (area.width() - side * 2f - gap * 3f) / 4f
        val cellHeight = min(density.dp(60f), (area.bottom - keypadTop - gap * 4f) / 5f)
        for (row in CALC_KEYS.indices) {
            val keys = CALC_KEYS[row]
            val isLast = row == CALC_KEYS.size - 1
            for ((column, key) in keys.withIndex()) {
                val wide = isLast && key == "0"
                val left = area.left + side + column * (cellWidth + gap)
                val top = keypadTop + row * (cellHeight + gap)
                val right = if (wide) left + cellWidth * 2f + gap else left + cellWidth
                if (inRect(left, top, right, top + cellHeight, x, y)) return key
            }
        }
        return null
    }

    private fun touchCalculator(x: Float, y: Float, area: RectF, density: Density): Boolean {
        val key = calcKeyAt(x, y, area, density) ?: return false
        pressCalc(key)
        return true
    }

    private fun pressCalc(key: String) {
        calcPressed = key
        calcPressAnim = 1f
        when (key) {
            "C" -> {
                calcValue = "0"
                calcAcc = 0.0
                calcOp = null
                calcFresh = true
                calcExpr = ""
                lastOp = null
                lastRight = null
            }
            "±" -> {
                if (calcValue != "0" && calcValue != "Ошибка") {
                    calcValue = if (calcValue.startsWith("-")) {
                        calcValue.substring(1)
                    } else {
                        "-$calcValue"
                    }
                }
            }
            "%" -> {
                val v = calcValue.toDoubleOrNull()
                if (v != null) calcValue = formatNumber(v / 100.0)
            }
            "=" -> applyCalc()
            "+", "−", "×", "÷" -> setCalcOp(key[0])
            "." -> {
                if (calcValue == "Ошибка") {
                    calcValue = "0"
                    calcFresh = true
                }
                if (!calcValue.contains('.')) {
                    calcValue = if (calcFresh) "0." else "$calcValue."
                    calcFresh = false
                }
            }
            else -> {
                if (calcValue == "Ошибка" || calcFresh) {
                    calcValue = key
                    calcFresh = false
                } else if (calcValue.replace("-", "").replace(".", "").length < 12) {
                    calcValue = if (calcValue == "0") key else calcValue + key
                }
            }
        }
    }

    private fun setCalcOp(op: Char) {
        val current = calcValue.toDoubleOrNull() ?: return
        val pending = calcOp
        if (pending != null && !calcFresh) {
            val result = compute(calcAcc, current, pending)
            calcAcc = result
            calcValue = formatNumber(result)
        } else {
            calcAcc = if (pending == null) current else calcAcc
        }
        calcOp = op
        calcFresh = true
        calcExpr = "${groupDigits(formatNumber(calcAcc))} $op"
    }

    private fun applyCalc() {
        val current = calcValue.toDoubleOrNull() ?: return
        val op = calcOp
        if (op == null) {
            // «1 + =»: повтор последней операции, как в системном калькуляторе.
            val repeat = lastOp ?: return
            val right = lastRight ?: return
            val result = compute(current, right, repeat)
            calcExpr = "${groupDigits(formatNumber(current))} $repeat ${groupDigits(formatNumber(right))} ="
            calcValue = formatNumber(result)
            calcAcc = result
            calcFresh = true
            return
        }
        val result = compute(calcAcc, current, op)
        calcExpr = "${groupDigits(formatNumber(calcAcc))} $op ${groupDigits(formatNumber(current))} ="
        calcValue = formatNumber(result)
        calcAcc = result
        lastOp = op
        lastRight = current
        calcOp = null
        calcFresh = true
    }

    private fun compute(a: Double, b: Double, op: Char): Double = when (op) {
        '+' -> a + b
        '−' -> a - b
        '×' -> a * b
        '÷' -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    private fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "Ошибка"
        val rounded = round(value * 1e8) / 1e8
        if (rounded == 0.0) return "0"
        if (rounded == floor(rounded) && abs(rounded) < 1e15) {
            return rounded.toLong().toString()
        }
        // Без экспоненты и без хвостов вида 0.30000000000000004.
        val text = String.format(java.util.Locale.US, "%.8f", rounded)
            .trimEnd('0')
            .trimEnd('.')
        return if (text == "-0" || text.isEmpty()) "0" else text
    }

    private fun groupDigits(value: String): String {
        if (value == "Ошибка" || value.length < 4) return value
        val negative = value.startsWith("-")
        val body = if (negative) value.substring(1) else value
        val dot = body.indexOf('.')
        val intPart = if (dot >= 0) body.substring(0, dot) else body
        val frac = if (dot >= 0) body.substring(dot) else ""
        val grouped = StringBuilder()
        for ((i, ch) in intPart.withIndex()) {
            if (i > 0 && (intPart.length - i) % 3 == 0) grouped.append(' ')
            grouped.append(ch)
        }
        return (if (negative) "-" else "") + grouped + frac
    }

    // --- Файлы -----------------------------------------------------------

    private fun drawFiles(surface: Surface, density: Density, theme: Theme, area: RectF) {
        if (openFolder in FILES.indices) {
            drawFolder(surface, density, theme, area)
            return
        }
        box.set(area.left, area.top, area.right, area.top + density.dp(88f))
        surface.roundRect(box, density.dp(20f), CARD)
        surface.text(
            "Внутренняя память", area.left + density.dp(16f), area.top + density.dp(26f),
            density.sp(13.5f), theme.textPrimary, bold = true,
        )
        surface.text(
            "78 ГБ из 128 ГБ", area.right - density.dp(16f), area.top + density.dp(26f),
            density.sp(11.5f), MUTED, align = Paint.Align.RIGHT,
        )
        cell.set(
            area.left + density.dp(16f), area.top + density.dp(42f),
            area.right - density.dp(16f), area.top + density.dp(48f),
        )
        surface.roundRect(cell, density.dp(3f), ROW)
        cell.right = cell.left + cell.width() * 0.61f
        surface.roundRect(cell, density.dp(3f), theme.accent)
        surface.text(
            "Свободно 50 ГБ", area.left + density.dp(16f), area.top + density.dp(68f),
            density.sp(11f), MUTED,
        )

        val rowHeight = density.dp(56f)
        var top = area.top + density.dp(100f)
        for (file in FILES) {
            if (top + rowHeight > area.bottom) break
            val iconSize = density.dp(32f)
            val iconTop = top + (rowHeight - iconSize) / 2f
            surface.roundRect(
                area.left, iconTop, area.left + iconSize, iconTop + iconSize,
                density.dp(9f), file.color,
            )
            Glyphs.draw(
                surface, file.glyph,
                area.left + iconSize / 2f, iconTop + iconSize / 2f,
                density.dp(18f), 0xDDFFFFFF.toInt(),
            )
            surface.text(
                file.name, area.left + iconSize + density.dp(12f), top + density.dp(24f),
                density.sp(13f), theme.textPrimary, bold = true,
            )
            surface.text(
                file.meta, area.left + iconSize + density.dp(12f), top + density.dp(41f),
                density.sp(11f), MUTED,
            )
            top += rowHeight
            if (top + rowHeight <= area.bottom) {
                surface.fillRect(
                    area.left, top - density.dp(1f), area.right, top, DIVIDER,
                )
            }
        }
    }

    private fun drawFolder(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val folder = FILES[openFolder]
        val backCx = area.left + density.dp(18f)
        val backCy = area.top + density.dp(20f)
        surface.circle(backCx, backCy, density.dp(17f), ROW)
        line.reset()
        line.moveTo(backCx + density.dp(2.5f), backCy - density.dp(5f))
        line.lineTo(backCx - density.dp(2.5f), backCy)
        line.lineTo(backCx + density.dp(2.5f), backCy + density.dp(5f))
        surface.strokePath(line, density.dp(1.8f), theme.textPrimary)
        surface.text(
            folder.name, area.left + density.dp(46f), area.top + density.dp(18f),
            density.sp(16f), theme.textPrimary, bold = true,
        )
        surface.text(
            folder.meta, area.left + density.dp(46f), area.top + density.dp(35f),
            density.sp(11f), MUTED,
        )

        val entries = FOLDER_FILES[openFolder % FOLDER_FILES.size]
        val rowHeight = density.dp(54f)
        var top = area.top + density.dp(62f)
        for ((index, entry) in entries.withIndex()) {
            if (top + rowHeight > area.bottom) break
            val selected = index == selectedFile
            if (selected) {
                box.set(area.left, top, area.right, top + rowHeight)
                surface.roundRect(box, density.dp(14f), CARD)
            }
            val iconSize = density.dp(30f)
            val iconTop = top + (rowHeight - iconSize) / 2f
            surface.roundRect(
                area.left + density.dp(8f), iconTop,
                area.left + density.dp(8f) + iconSize, iconTop + iconSize,
                density.dp(8f), folder.color,
            )
            Glyphs.draw(
                surface, "text",
                area.left + density.dp(8f) + iconSize / 2f, iconTop + iconSize / 2f,
                density.dp(16f), 0xDDFFFFFF.toInt(),
            )
            surface.text(
                entry.first, area.left + density.dp(8f) + iconSize + density.dp(12f),
                top + density.dp(24f), density.sp(12.5f), theme.textPrimary,
                bold = selected,
            )
            surface.text(
                entry.second, area.left + density.dp(8f) + iconSize + density.dp(12f),
                top + density.dp(40f), density.sp(10.5f), MUTED,
            )
            top += rowHeight
        }
        surface.text(
            if (selectedFile in entries.indices) {
                "Выбрано: ${entries[selectedFile].first}"
            } else {
                "Нажмите на файл"
            },
            area.left + density.dp(4f), area.bottom - density.dp(6f),
            density.sp(10.5f), MUTED,
        )
    }

    private fun touchFiles(x: Float, y: Float, area: RectF, density: Density): Boolean {
        if (openFolder in FILES.indices) {
            if (inRect(area.left, area.top, area.left + density.dp(150f), area.top + density.dp(44f), x, y)) {
                openFolder = -1
                selectedFile = -1
                return true
            }
            val entries = FOLDER_FILES[openFolder % FOLDER_FILES.size]
            val rowHeight = density.dp(54f)
            var top = area.top + density.dp(62f)
            for (index in entries.indices) {
                if (top + rowHeight > area.bottom) break
                if (inRect(area.left, top, area.right, top + rowHeight, x, y)) {
                    selectedFile = if (selectedFile == index) -1 else index
                    return true
                }
                top += rowHeight
            }
            return false
        }
        val rowHeight = density.dp(56f)
        var top = area.top + density.dp(100f)
        for (index in FILES.indices) {
            if (top + rowHeight > area.bottom) break
            if (inRect(area.left, top, area.right, top + rowHeight, x, y)) {
                openFolder = index
                selectedFile = -1
                return true
            }
            top += rowHeight
        }
        return false
    }

    // --- Музыка ----------------------------------------------------------

    private fun drawMusic(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val current = TRACKS[track]
        val artSize = min(area.width() * 0.7f, density.dp(200f))
        val artLeft = area.centerX() - artSize / 2f
        val artTop = area.top + density.dp(10f)
        box.set(artLeft, artTop, artLeft + artSize, artTop + artSize)
        surface.clipRound(box, density.dp(26f)) {
            surface.roundRect(box, density.dp(26f), current.bottom)
            surface.gradientRect(
                box,
                box.left, box.top, box.right, box.bottom,
                intArrayOf(current.top, current.bottom),
            )
            surface.circle(
                box.left + artSize * 0.38f, box.top + artSize * 0.42f,
                artSize * 0.18f, 0x33FFFFFF,
            )
            surface.circle(
                box.left + artSize * 0.62f, box.top + artSize * 0.62f,
                artSize * 0.26f, 0x22FFFFFF,
            )
            Glyphs.draw(
                surface, "music", box.centerX(), box.centerY(),
                artSize * 0.34f, 0x33FFFFFF,
            )
        }

        val titleY = box.bottom + density.dp(30f)
        surface.textCentered(
            current.title, area.centerX(), titleY,
            density.sp(20f), theme.textPrimary, bold = true,
        )
        surface.textCentered(
            current.artist, area.centerX(), titleY + density.dp(20f),
            density.sp(12f), MUTED,
        )

        val barLeft = area.left + density.dp(10f)
        val barRight = area.right - density.dp(10f)
        val barY = titleY + density.dp(50f)
        cell.set(barLeft, barY, barRight, barY + density.dp(4f))
        surface.roundRect(cell, density.dp(2f), ROW)
        cell.right = cell.left + cell.width() * position.coerceIn(0f, 1f)
        surface.roundRect(cell, density.dp(2f), theme.accent)
        surface.circle(cell.right, barY + density.dp(2f), density.dp(4.5f), 0xFFF2F5FA.toInt())
        surface.text(
            clockTime((current.seconds * position).toInt()), barLeft, barY + density.dp(20f),
            density.sp(10.5f), MUTED,
        )
        surface.text(
            clockTime(current.seconds), barRight, barY + density.dp(20f), density.sp(10.5f), MUTED,
            align = Paint.Align.RIGHT,
        )

        val controlsY = min(barY + density.dp(78f), area.bottom - density.dp(25f))
        val cx = area.centerX()
        for (direction in intArrayOf(-1, 1)) {
            val offset = density.dp(78f) * direction
            line.reset()
            line.moveTo(cx + offset - density.dp(5f) * direction, controlsY - density.dp(6f))
            line.lineTo(cx + offset + density.dp(4f) * direction, controlsY)
            line.lineTo(cx + offset - density.dp(5f) * direction, controlsY + density.dp(6f))
            surface.strokePath(line, density.dp(2f), MUTED)
        }
        surface.circle(cx, controlsY, density.dp(28f), theme.accent)
        if (playing) {
            val barWidth = density.dp(4.5f)
            val barHeight = density.dp(18f)
            surface.roundRect(
                cx - density.dp(7f) - barWidth / 2f, controlsY - barHeight / 2f,
                cx - density.dp(7f) + barWidth / 2f, controlsY + barHeight / 2f,
                barWidth / 2f, theme.onAccent,
            )
            surface.roundRect(
                cx + density.dp(7f) - barWidth / 2f, controlsY - barHeight / 2f,
                cx + density.dp(7f) + barWidth / 2f, controlsY + barHeight / 2f,
                barWidth / 2f, theme.onAccent,
            )
        } else {
            line.reset()
            line.moveTo(cx - density.dp(7f), controlsY - density.dp(10f))
            line.lineTo(cx + density.dp(11f), controlsY)
            line.lineTo(cx - density.dp(7f), controlsY + density.dp(10f))
            line.close()
            surface.drawPath(line, theme.onAccent)
        }
    }

    private fun touchMusic(x: Float, y: Float, area: RectF, density: Density): Boolean {
        val artSize = min(area.width() * 0.7f, density.dp(200f))
        val artTop = area.top + density.dp(10f)
        val titleY = artTop + artSize + density.dp(30f)
        val barLeft = area.left + density.dp(10f)
        val barRight = area.right - density.dp(10f)
        val barY = titleY + density.dp(50f)
        val controlsY = min(barY + density.dp(78f), area.bottom - density.dp(25f))
        val cx = area.centerX()

        if (inRect(barLeft, barY - density.dp(14f), barRight, barY + density.dp(20f), x, y)) {
            position = ((x - barLeft) / (barRight - barLeft)).coerceIn(0f, 1f)
            return true
        }
        val centerDx = x - cx
        val centerDy = y - controlsY
        if (centerDx * centerDx + centerDy * centerDy <= density.dp(34f) * density.dp(34f)) {
            playing = !playing
            return true
        }
        if (abs(centerDy) <= density.dp(26f)) {
            if (abs(centerDx + density.dp(78f)) <= density.dp(30f)) {
                track = (track - 1 + TRACKS.size) % TRACKS.size
                position = 0f
                return true
            }
            if (abs(centerDx - density.dp(78f)) <= density.dp(30f)) {
                track = (track + 1) % TRACKS.size
                position = 0f
                return true
            }
        }
        return false
    }

    // --- Календарь -------------------------------------------------------

    private fun drawCalendar(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val now = Calendar.getInstance()
        val base = Calendar.getInstance().apply { add(Calendar.MONTH, monthShift) }
        val year = base.get(Calendar.YEAR)
        val month = base.get(Calendar.MONTH)
        val today = now.get(Calendar.DAY_OF_MONTH)

        val headerY = area.top + density.dp(18f)
        val leftCx = area.left + density.dp(14f)
        val rightCx = area.right - density.dp(14f)
        line.reset()
        line.moveTo(leftCx + density.dp(3f), headerY - density.dp(6f))
        line.lineTo(leftCx - density.dp(4f), headerY)
        line.lineTo(leftCx + density.dp(3f), headerY + density.dp(6f))
        surface.strokePath(line, density.dp(2f), theme.textPrimary)
        line.reset()
        line.moveTo(rightCx - density.dp(3f), headerY - density.dp(6f))
        line.lineTo(rightCx + density.dp(4f), headerY)
        line.lineTo(rightCx - density.dp(3f), headerY + density.dp(6f))
        surface.strokePath(line, density.dp(2f), theme.textPrimary)

        surface.text(
            MONTHS_NOM[month], area.left + density.dp(34f), area.top + density.dp(24f),
            density.sp(18f), theme.textPrimary, bold = true,
        )
        surface.text(
            year.toString(), area.right - density.dp(34f), area.top + density.dp(24f),
            density.sp(12.5f), MUTED, align = Paint.Align.RIGHT,
        )

        val side = density.dp(2f)
        val cellWidth = (area.width() - side * 2f) / 7f
        val headerTop = area.top + density.dp(46f)
        for (index in WEEKDAYS.indices) {
            surface.textCentered(
                WEEKDAYS[index],
                area.left + side + cellWidth * index + cellWidth / 2f,
                headerTop, density.sp(10.5f), MUTED,
            )
        }

        val first = Calendar.getInstance().apply {
            clear()
            set(year, month, 1)
        }
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val gridTop = headerTop + density.dp(24f)
        val rowHeight = min(density.dp(38f), (area.bottom - gridTop - density.dp(8f)) / 6f)
        val radius = min(cellWidth, rowHeight) * 0.44f
        val isCurrentMonth = monthShift == 0

        for (day in 1..days) {
            val index = offset + day - 1
            val column = index % 7
            val row = index / 7
            val cx = area.left + side + cellWidth * column + cellWidth / 2f
            val cy = gridTop + rowHeight * row + rowHeight / 2f
            val selected = day == selectedDay
            val todayCell = isCurrentMonth && day == today
            when {
                selected -> {
                    surface.circle(cx, cy, radius, theme.accent)
                    surface.textCentered(day.toString(), cx, cy, density.sp(13f), theme.onAccent, bold = true)
                }
                todayCell -> {
                    surface.circle(cx, cy, radius, 0x223B82F6)
                    surface.strokeRoundRect(
                        RectF(cx - radius, cy - radius, cx + radius, cy + radius),
                        radius, density.dp(1.4f), theme.accent,
                    )
                    surface.textCentered(day.toString(), cx, cy, density.sp(12.5f), theme.textPrimary, bold = true)
                }
                else -> surface.textCentered(day.toString(), cx, cy, density.sp(12.5f), theme.textPrimary)
            }
        }

        val eventTop = area.bottom - density.dp(44f)
        if (eventTop > gridTop + rowHeight * 6) {
            surface.text(
                if (selectedDay > 0) "Выбран день: $selectedDay" else "Событий нет · выберите день",
                area.left + density.dp(4f), eventTop, density.sp(11f), MUTED,
            )
        }
    }

    private fun touchCalendar(x: Float, y: Float, area: RectF, density: Density): Boolean {
        val headerTop = area.top
        if (inRect(area.left, headerTop, area.left + density.dp(34f), headerTop + density.dp(36f), x, y)) {
            monthShift = (monthShift - 1).coerceIn(-24, 24)
            selectedDay = -1
            return true
        }
        if (inRect(area.right - density.dp(34f), headerTop, area.right, headerTop + density.dp(36f), x, y)) {
            monthShift = (monthShift + 1).coerceIn(-24, 24)
            selectedDay = -1
            return true
        }
        if (inRect(area.left + density.dp(34f), headerTop, area.right - density.dp(34f), headerTop + density.dp(36f), x, y)) {
            monthShift = 0
            selectedDay = -1
            return true
        }

        val base = Calendar.getInstance().apply { add(Calendar.MONTH, monthShift) }
        val year = base.get(Calendar.YEAR)
        val month = base.get(Calendar.MONTH)
        val first = Calendar.getInstance().apply {
            clear()
            set(year, month, 1)
        }
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val side = density.dp(2f)
        val cellWidth = (area.width() - side * 2f) / 7f
        val headerTopY = area.top + density.dp(46f)
        val gridTop = headerTopY + density.dp(24f)
        val rowHeight = min(density.dp(38f), (area.bottom - gridTop - density.dp(8f)) / 6f)
        if (y < gridTop) return false
        for (day in 1..days) {
            val index = offset + day - 1
            val column = index % 7
            val row = index / 7
            val cellLeft = area.left + side + cellWidth * column
            val cellTop = gridTop + rowHeight * row
            if (inRect(cellLeft, cellTop, cellLeft + cellWidth, cellTop + rowHeight, x, y)) {
                selectedDay = if (selectedDay == day) -1 else day
                return true
            }
        }
        return false
    }

    // --- Компас ----------------------------------------------------------

    private fun drawCompass(surface: Surface, density: Density, theme: Theme, area: RectF) {
        surface.textCentered(
            "${directionName(heading)} ${heading.roundToInt()}°",
            area.centerX(), area.top + density.dp(26f),
            density.sp(22f), theme.textPrimary, bold = true,
        )
        surface.textCentered(
            "Нажмите на компас, чтобы повернуть",
            area.centerX(), area.top + density.dp(48f),
            density.sp(10.5f), MUTED,
        )

        val radius = min(area.width() * 0.42f, density.dp(130f))
        val cx = area.centerX()
        val cy = area.top + density.dp(70f) + radius
        surface.circle(cx, cy, radius, CARD)
        surface.strokeRoundRect(
            RectF(cx - radius, cy - radius, cx + radius, cy + radius),
            radius, density.dp(1f), 0x22FFFFFF,
        )

        val letters = arrayOf("С" to 0, "В" to 90, "Ю" to 180, "З" to 270)
        for ((letter, degrees) in letters) {
            val angle = Math.toRadians(degrees.toDouble() - 90.0)
            surface.textCentered(
                letter,
                cx + (cos(angle) * (radius - density.dp(18f))).toFloat(),
                cy + (sin(angle) * (radius - density.dp(18f))).toFloat(),
                density.sp(13f),
                if (letter == "С") theme.accent else MUTED,
                bold = true,
            )
        }

        for (tick in 0 until 24) {
            val angle = Math.toRadians(tick * 15.0 - 90.0)
            val outer = radius - density.dp(4f)
            val inner = outer - if (tick % 6 == 0) density.dp(9f) else density.dp(4f)
            line.reset()
            line.moveTo(cx + (cos(angle) * outer).toFloat(), cy + (sin(angle) * outer).toFloat())
            line.lineTo(cx + (cos(angle) * inner).toFloat(), cy + (sin(angle) * inner).toFloat())
            surface.strokePath(line, density.dp(1f), 0x33FFFFFF)
        }

        val arrow = Math.toRadians(heading - 90.0)
        val tipLength = radius * 0.66f
        val sideLength = radius * 0.2f
        val tipX = cx + (cos(arrow) * tipLength).toFloat()
        val tipY = cy + (sin(arrow) * tipLength).toFloat()
        val backX = cx - (cos(arrow) * tipLength * 0.7f).toFloat()
        val backY = cy - (sin(arrow) * tipLength * 0.7f).toFloat()
        val perpX = cos(arrow + Math.PI / 2) * sideLength
        val perpY = sin(arrow + Math.PI / 2) * sideLength

        line.reset()
        line.moveTo(tipX, tipY)
        line.lineTo(cx + perpX.toFloat(), cy + perpY.toFloat())
        line.lineTo(cx - perpX.toFloat(), cy - perpY.toFloat())
        line.close()
        surface.drawPath(line, 0xFFF87171.toInt())

        line.reset()
        line.moveTo(backX, backY)
        line.lineTo(cx + perpX.toFloat(), cy + perpY.toFloat())
        line.lineTo(cx - perpX.toFloat(), cy - perpY.toFloat())
        line.close()
        surface.drawPath(line, 0xFFB9C2CF.toInt())

        surface.circle(cx, cy, density.dp(6f), 0xFF10131A.toInt())
        surface.strokeRoundRect(
            RectF(cx - density.dp(6f), cy - density.dp(6f), cx + density.dp(6f), cy + density.dp(6f)),
            density.dp(6f), density.dp(2f), 0xFFF2F5FA.toInt(),
        )

        surface.textCentered(
            "Склонение −3°",
            area.centerX(),
            min(cy + radius + density.dp(28f), area.bottom - density.dp(6f)),
            density.sp(11f), MUTED,
        )
    }

    private fun touchCompass(x: Float, y: Float, area: RectF, density: Density): Boolean {
        val radius = min(area.width() * 0.42f, density.dp(130f))
        val cx = area.centerX()
        val cy = area.top + density.dp(70f) + radius
        val dx = x - cx
        val dy = y - cy
        if (dx * dx + dy * dy > (radius * 1.1f) * (radius * 1.1f)) return false
        if (dx * dx + dy * dy < density.dp(8f) * density.dp(8f)) return true
        val degrees = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
        targetHeading = ((degrees % 360f) + 360f) % 360f
        return true
    }

    private fun directionName(value: Float): String {
        val index = (((value + 22.5f) / 45f).toInt()) % 8
        return DIRECTIONS[if (index < 0) index + 8 else index]
    }

    private fun angleDelta(from: Float, to: Float): Float {
        return ((to - from + 540f) % 360f) - 180f
    }

    // --- Общее -----------------------------------------------------------

    private fun drawTabs(
        surface: Surface,
        density: Density,
        theme: Theme,
        area: RectF,
        labels: Array<String>,
        anim: Float,
    ) {
        val top = area.top
        val columnWidth = area.width() / labels.size
        val textY = top + density.dp(18f)
        for (index in labels.indices) {
            val cx = area.left + columnWidth * index + columnWidth / 2f
            val selected = abs(anim - index) < 0.5f
            surface.textCentered(
                labels[index], cx, textY, density.sp(13f),
                if (selected) theme.textPrimary else MUTED, bold = selected,
            )
        }
        val indicatorX = area.left + columnWidth * (anim + 0.5f)
        surface.roundRect(
            indicatorX - density.dp(14f), top + density.dp(33f),
            indicatorX + density.dp(14f), top + density.dp(35.5f),
            density.dp(1.25f), theme.accent,
        )
    }

    /** Размер текста, при котором строка целиком влезает в [maxWidth]. */
    private fun fitTextSize(
        surface: Surface,
        value: String,
        maxWidth: Float,
        startPx: Float,
        minPx: Float,
        bold: Boolean = false,
    ): Float {
        var size = startPx
        val step = (startPx * 0.05f).coerceAtLeast(1f)
        while (size > minPx && surface.textWidth(value, size, bold) > maxWidth) {
            size -= step
        }
        return size.coerceAtLeast(minPx)
    }

    private fun formatDial(value: String): String {
        if (value.any { it == '*' || it == '#' }) return value
        return groupDigits(value)
    }

    private fun clockTime(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
    }

    private fun inRect(r: RectF, x: Float, y: Float): Boolean =
        x >= r.left && x <= r.right && y >= r.top && y <= r.bottom

    private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x1 - x2
        val dy = y1 - y2
        return sqrt(dx * dx + dy * dy)
    }

    private fun inRect(left: Float, top: Float, right: Float, bottom: Float, x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom
}
