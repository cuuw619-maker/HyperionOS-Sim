package com.narezany.hyperion.sim.ui

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.narezany.hyperion.engine.Density
import com.narezany.hyperion.engine.Surface
import com.narezany.hyperion.engine.Theme
import com.narezany.hyperion.sim.data.SystemStatus
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Содержимое экранов приложений: у каждого своё, настоящее, а не «скоро».
 *
 * Всё рисуется движком на однотонном непрозрачном фоне: калькулятор —
 * с клавиатурой, часы — с циферблатом, галерея — с сеткой, компас —
 * со стрелкой, и так у всех десяти.
 *
 * Готовые прямоугольники переиспользуются, строки-данные лежат в константах,
 * так что кадр анимации не создаёт мусора.
 */
object AppContent {

    private const val CARD = 0xFF171B23.toInt()
    private const val ROW = 0xFF1E2430.toInt()
    private const val ROW_ALT = 0xFF232A38.toInt()
    private const val MUTED = 0xFFAEB6C2.toInt()

    private data class Chat(
        val name: String,
        val text: String,
        val time: String,
        val color: Int,
        val unread: Int,
    )

    private class Setting(val title: String, val value: String, val on: Boolean)

    private class FileRow(val name: String, val meta: String, val color: Int)

    private val CHATS = listOf(
        Chat("Аня", "Привет! Как дела?", "12:04", 0xFF4ADE80.toInt(), 2),
        Chat("Максим", "Скинул файлы, посмотри", "11:32", 0xFF60A5FA.toInt(), 0),
        Chat("Работа", "Созвон в 15:00", "10:18", 0xFFC4B5FD.toInt(), 5),
        Chat("Мама", "Не забудь позвонить", "09:47", 0xFFFB7185.toInt(), 0),
        Chat("Курьер", "Заказ будет через час", "Вчера", 0xFFFBBF24.toInt(), 0),
        Chat("Друзья", "В субботу гуляем?", "Вчера", 0xFF5EEAD4.toInt(), 1),
    )

    private val SETTINGS = listOf(
        Setting("Wi-Fi", "hyperion_5G", true),
        Setting("Bluetooth", "Наушники", true),
        Setting("Мобильная сеть", "5G", true),
        Setting("Экран", "Авто-яркость", true),
        Setting("Звук", "70%", false),
        Setting("Батарея", "87%, хватает на день", false),
        Setting("О системе", "HyperionOS 1.0", false),
    )

    private val FILES = listOf(
        FileRow("DCIM", "1 240 файлов · 8,4 ГБ", 0xFF60A5FA.toInt()),
        FileRow("Download", "316 файлов · 2,1 ГБ", 0xFF4ADE80.toInt()),
        FileRow("Documents", "84 файла · 640 МБ", 0xFFFBBF24.toInt()),
        FileRow("Music", "512 файлов · 3,8 ГБ", 0xFFC4B5FD.toInt()),
        FileRow("Pictures", "2 106 файлов · 12,7 ГБ", 0xFFFB7185.toInt()),
    )

    private val MONTHS = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    private val MONTHS_NOM = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )
    private val WEEKDAYS = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    private val KEYPAD = arrayOf(
        arrayOf("1", "2", "3"), arrayOf("4", "5", "6"),
        arrayOf("7", "8", "9"), arrayOf("*", "0", "#"),
    )
    private val CALC_KEYS = arrayOf(
        arrayOf("C", "±", "%", "÷"), arrayOf("7", "8", "9", "×"),
        arrayOf("4", "5", "6", "−"), arrayOf("1", "2", "3", "+"),
        arrayOf("0", ".", "="),
    )

    private val box = RectF()
    private val cell = RectF()
    private val line = Path()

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
        surface.textCentered(
            "0",
            cx, area.top + density.dp(74f), density.sp(40f), theme.textPrimary, bold = true,
        )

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
        surface.circle(cx, callY, density.dp(30f), theme.accent)
        // Трубка: спинка и «динамик».
        box.set(cx - density.dp(11f), callY - density.dp(6f), cx + density.dp(11f), callY + density.dp(7f))
        surface.strokeRoundRect(box, density.dp(7f), density.dp(3.5f), theme.onAccent)
        surface.roundRect(
            cx - density.dp(4f), callY - density.dp(11f),
            cx + density.dp(4f), callY - density.dp(8f),
            density.dp(1.5f), theme.onAccent,
        )
    }

    // --- Сообщения -------------------------------------------------------

    private fun drawMessages(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val rowHeight = density.dp(66f)
        var top = area.top + density.dp(4f)
        for ((index, chat) in CHATS.withIndex()) {
            if (top + rowHeight > area.bottom) break
            if (index == 0) {
                box.set(area.left, top, area.right, top + rowHeight)
                surface.roundRect(box, density.dp(18f), CARD)
            }
            val avatar = density.dp(22f)
            val avatarCx = area.left + density.dp(16f) + avatar
            val avatarCy = top + rowHeight / 2f
            surface.circle(avatarCx, avatarCy, avatar, chat.color)
            surface.textCentered(
                chat.name.take(1),
                avatarCx, avatarCy, density.sp(16f), 0xFF10131A.toInt(), bold = true,
            )

            val textLeft = avatarCx + avatar + density.dp(12f)
            surface.text(
                chat.name, textLeft, top + density.dp(26f),
                density.sp(14f), theme.textPrimary, bold = true,
            )
            surface.text(
                chat.text, textLeft, top + density.dp(46f),
                density.sp(11.5f), MUTED,
            )
            surface.text(
                chat.time, area.right - density.dp(16f), top + density.dp(24f),
                density.sp(10.5f), MUTED, align = Paint.Align.RIGHT,
            )

            if (chat.unread > 0) {
                val bx = area.right - density.dp(16f) - density.dp(9f)
                val by = top + density.dp(44f)
                surface.circle(bx, by, density.dp(9f), theme.accent)
                surface.textCentered(
                    chat.unread.toString(), bx, by, density.sp(10f), theme.onAccent, bold = true,
                )
            }

            if (index < CHATS.size - 1) {
                surface.fillRect(
                    textLeft, top + rowHeight - density.dp(1f),
                    area.right - density.dp(16f), top + rowHeight,
                    0xFF232833.toInt(),
                )
            }
            top += rowHeight
        }
    }

    // --- Галерея ---------------------------------------------------------

    private fun drawGallery(surface: Surface, density: Density, theme: Theme, area: RectF) {
        surface.text(
            "Недавние", area.left + density.dp(4f), area.top + density.dp(18f),
            density.sp(13f), theme.textPrimary, bold = true,
        )
        surface.text(
            "16 фото", area.right - density.dp(4f), area.top + density.dp(18f),
            density.sp(11.5f), MUTED, align = Paint.Align.RIGHT,
        )

        val gap = density.dp(6f)
        val side = density.dp(2f)
        val size = (area.width() - side * 2f - gap * 2f) / 3f
        val top = area.top + density.dp(34f)
        val palette = intArrayOf(
            0xFF1F3A5F.toInt(), 0xFF3B2B52.toInt(), 0xFF2B4A3F.toInt(),
            0xFF52392B.toInt(), 0xFF2C3550.toInt(), 0xFF4A2B3B.toInt(),
            0xFF243C4A.toInt(), 0xFF3A4A24.toInt(), 0xFF3F2F4A.toInt(),
        )
        var index = 0
        for (row in 0..2) {
            for (column in 0..2) {
                val left = area.left + side + column * (size + gap)
                val tileTop = top + row * (size + gap)
                if (tileTop + size > area.bottom) return
                cell.set(left, tileTop, left + size, tileTop + size)
                surface.roundRect(cell, density.dp(12f), palette[index % palette.size])
                // Светлая «гора» внутри плитки, чтобы это не выглядело пустым квадратом.
                surface.circle(
                    left + size * 0.28f, tileTop + size * 0.3f,
                    size * 0.1f, 0x55FFFFFF,
                )
                line.reset()
                line.moveTo(left, tileTop + size)
                line.lineTo(left + size * 0.45f, tileTop + size * 0.55f)
                line.lineTo(left + size, tileTop + size * 0.85f)
                line.lineTo(left + size, tileTop + size)
                line.close()
                surface.drawPath(line, 0x22000000)
                index++
            }
        }
    }

    // --- Настройки -------------------------------------------------------

    private fun drawSettings(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val rowHeight = density.dp(60f)
        var top = area.top + density.dp(2f)
        for (setting in SETTINGS) {
            if (top + rowHeight > area.bottom) break
            box.set(area.left, top, area.right, top + rowHeight)
            surface.roundRect(box, density.dp(16f), CARD)

            val iconSize = density.dp(30f)
            val iconLeft = area.left + density.dp(12f)
            val iconTop = top + (rowHeight - iconSize) / 2f
            surface.roundRect(
                iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize,
                density.dp(9f), ROW_ALT,
            )
            surface.circle(
                iconLeft + iconSize / 2f, iconTop + iconSize / 2f,
                density.dp(5f), if (setting.on) theme.accent else MUTED,
            )

            val textLeft = iconLeft + iconSize + density.dp(12f)
            surface.text(
                setting.title, textLeft, top + density.dp(26f),
                density.sp(13.5f), theme.textPrimary, bold = true,
            )
            surface.text(
                setting.value, textLeft, top + density.dp(44f),
                density.sp(11f), MUTED,
            )

            // Переключатель или стрелка.
            if (setting.title == "Wi-Fi" || setting.title == "Bluetooth") {
                val trackWidth = density.dp(42f)
                val trackHeight = density.dp(24f)
                val trackLeft = area.right - density.dp(14f) - trackWidth
                val trackTop = top + (rowHeight - trackHeight) / 2f
                cell.set(trackLeft, trackTop, trackLeft + trackWidth, trackTop + trackHeight)
                surface.roundRect(cell, trackHeight / 2f, if (setting.on) theme.accent else ROW_ALT)
                val knob = trackHeight / 2f - density.dp(3f)
                val knobCx = if (setting.on) {
                    trackLeft + trackWidth - trackHeight / 2f
                } else {
                    trackLeft + trackHeight / 2f
                }
                surface.circle(knobCx, trackTop + trackHeight / 2f, knob, 0xFFF2F5FA.toInt())
            } else {
                val cx = area.right - density.dp(18f)
                val cy = top + rowHeight / 2f
                line.reset()
                line.moveTo(cx - density.dp(3f), cy - density.dp(5f))
                line.lineTo(cx + density.dp(2f), cy)
                line.lineTo(cx - density.dp(3f), cy + density.dp(5f))
                surface.strokePath(line, density.dp(1.6f), MUTED)
            }
            top += rowHeight + density.dp(8f)
        }
    }

    // --- Часы ------------------------------------------------------------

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

        val radius = min(area.width() * 0.36f, density.dp(112f))
        val cy = area.top + density.dp(120f) + radius
        surface.circle(cx, cy, radius, CARD)
        surface.circle(cx, cy, radius - density.dp(1.5f), 0xFF141821.toInt())

        // Деления.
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

        surface.text(
            "Будильник 07:00", area.left + density.dp(4f), area.bottom - density.dp(10f),
            density.sp(11.5f), MUTED,
        )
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

    // --- Калькулятор -----------------------------------------------------

    private fun drawCalculator(surface: Surface, density: Density, theme: Theme, area: RectF) {
        surface.text(
            "1 024", area.right - density.dp(8f), area.top + density.dp(58f),
            density.sp(48f), theme.textPrimary, align = Paint.Align.RIGHT, bold = true,
        )
        surface.text(
            "128 × 8", area.right - density.dp(10f), area.top + density.dp(80f),
            density.sp(12f), MUTED, align = Paint.Align.RIGHT,
        )

        val side = density.dp(8f)
        val keypadTop = area.top + density.dp(104f)
        val gap = density.dp(8f)
        val cellWidth = (area.width() - side * 2f - gap * 3f) / 4f
        val cellHeight = min(density.dp(58f), (area.bottom - keypadTop - gap * 4f) / 5f)
        val diameter = min(cellWidth, cellHeight)

        for (row in CALC_KEYS.indices) {
            val keys = CALC_KEYS[row]
            val isLast = row == CALC_KEYS.size - 1
            for ((column, key) in keys.withIndex()) {
                val wide = isLast && key == "0"
                val left = area.left + side + column * (cellWidth + gap)
                val top = keypadTop + row * (cellHeight + gap)
                val right = if (wide) left + cellWidth * 2f + gap else left + cellWidth
                cell.set(left, top, right, top + cellHeight)
                val operator = key in setOf("÷", "×", "−", "+", "=")
                val background = when {
                    key == "=" -> theme.accent
                    operator -> ROW_ALT
                    else -> ROW
                }
                surface.roundRect(cell, diameter / 2f, background)
                surface.textCentered(
                    key,
                    cell.centerX(), cell.centerY(),
                    density.sp(if (key == "C" || key == "%") 16f else 20f),
                    if (key == "=") theme.onAccent else theme.textPrimary,
                    bold = operator,
                )
            }
        }
    }

    // --- Файлы -----------------------------------------------------------

    private fun drawFiles(surface: Surface, density: Density, theme: Theme, area: RectF) {
        box.set(area.left, area.top, area.right, area.top + density.dp(92f))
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
            area.right - density.dp(16f), area.top + density.dp(50f),
        )
        surface.roundRect(cell, density.dp(4f), ROW)
        cell.right = cell.left + cell.width() * 0.61f
        surface.roundRect(cell, density.dp(4f), theme.accent)
        surface.text(
            "Свободно 50 ГБ", area.left + density.dp(16f), area.top + density.dp(72f),
            density.sp(11f), MUTED,
        )

        val rowHeight = density.dp(56f)
        var top = area.top + density.dp(106f)
        for (file in FILES) {
            if (top + rowHeight > area.bottom) break
            val iconSize = density.dp(32f)
            val iconTop = top + (rowHeight - iconSize) / 2f
            surface.roundRect(
                area.left, iconTop, area.left + iconSize, iconTop + iconSize,
                density.dp(9f), file.color,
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
                    area.left, top - density.dp(1f), area.right, top,
                    0xFF232833.toInt(),
                )
            }
        }
    }

    // --- Музыка ----------------------------------------------------------

    private fun drawMusic(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val artSize = min(area.width() * 0.7f, density.dp(200f))
        val artLeft = area.centerX() - artSize / 2f
        val artTop = area.top + density.dp(10f)
        box.set(artLeft, artTop, artLeft + artSize, artTop + artSize)
        surface.clipRound(box, density.dp(26f)) {
            surface.roundRect(box, density.dp(26f), 0xFF1B2740.toInt())
            surface.gradientRect(
                box,
                box.left, box.top, box.right, box.bottom,
                intArrayOf(0xFF2F6FB8.toInt(), 0xFF1B2740.toInt(), 0xFF38265E.toInt()),
            )
            surface.circle(
                box.left + artSize * 0.38f, box.top + artSize * 0.42f,
                artSize * 0.18f, 0x33FFFFFF,
            )
            surface.circle(
                box.left + artSize * 0.62f, box.top + artSize * 0.62f,
                artSize * 0.26f, 0x22FFFFFF,
            )
        }

        val titleY = box.bottom + density.dp(30f)
        surface.textCentered(
            "Ocean Drive", area.centerX(), titleY,
            density.sp(20f), theme.textPrimary, bold = true,
        )
        surface.textCentered(
            "Hyperion Sound", area.centerX(), titleY + density.dp(20f),
            density.sp(12f), MUTED,
        )

        val barLeft = area.left + density.dp(10f)
        val barRight = area.right - density.dp(10f)
        val barY = titleY + density.dp(50f)
        cell.set(barLeft, barY, barRight, barY + density.dp(4f))
        surface.roundRect(cell, density.dp(2f), ROW)
        cell.right = cell.left + cell.width() * 0.37f
        surface.roundRect(cell, density.dp(2f), theme.accent)
        surface.circle(cell.right, barY + density.dp(2f), density.dp(4.5f), 0xFFF2F5FA.toInt())
        surface.text(
            "1:24", barLeft, barY + density.dp(20f), density.sp(10.5f), MUTED,
        )
        surface.text(
            "3:48", barRight, barY + density.dp(20f), density.sp(10.5f), MUTED,
            align = Paint.Align.RIGHT,
        )

        val controlsY = min(barY + density.dp(78f), area.bottom - density.dp(25f))
        val cx = area.centerX()
        // Предыдущий / следующий трек.
        for (direction in intArrayOf(-1, 1)) {
            val offset = density.dp(78f) * direction
            line.reset()
            line.moveTo(cx + offset - density.dp(5f) * direction, controlsY - density.dp(6f))
            line.lineTo(cx + offset + density.dp(4f) * direction, controlsY)
            line.lineTo(cx + offset - density.dp(5f) * direction, controlsY + density.dp(6f))
            surface.strokePath(line, density.dp(2f), MUTED)
        }
        surface.circle(cx, controlsY, density.dp(28f), theme.accent)
        // Треугольник «play».
        line.reset()
        line.moveTo(cx - density.dp(7f), controlsY - density.dp(10f))
        line.lineTo(cx + density.dp(11f), controlsY)
        line.lineTo(cx - density.dp(7f), controlsY + density.dp(10f))
        line.close()
        surface.drawPath(line, theme.onAccent)
    }

    // --- Календарь -------------------------------------------------------

    private fun drawCalendar(surface: Surface, density: Density, theme: Theme, area: RectF) {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val today = calendar.get(Calendar.DAY_OF_MONTH)

        surface.text(
            MONTHS_NOM[month], area.left + density.dp(4f), area.top + density.dp(20f),
            density.sp(18f), theme.textPrimary, bold = true,
        )
        surface.text(
            year.toString(), area.right - density.dp(4f), area.top + density.dp(20f),
            density.sp(12.5f), MUTED, align = Paint.Align.RIGHT,
        )

        val side = density.dp(2f)
        val cellWidth = (area.width() - side * 2f) / 7f
        val headerTop = area.top + density.dp(46f)
        for (index in WEEKDAYS.indices) {
            surface.textCentered(
                WEEKDAYS[index],
                area.left + side + cellWidth * index + cellWidth / 2f,
                headerTop,
                density.sp(10.5f), MUTED,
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

        for (day in 1..days) {
            val index = offset + day - 1
            val column = index % 7
            val row = index / 7
            val cx = area.left + side + cellWidth * column + cellWidth / 2f
            val cy = gridTop + rowHeight * row + rowHeight / 2f
            if (day == today) {
                surface.circle(cx, cy, min(cellWidth, rowHeight) * 0.44f, theme.accent)
                surface.textCentered(
                    day.toString(), cx, cy, density.sp(13f), theme.onAccent, bold = true,
                )
            } else {
                surface.textCentered(
                    day.toString(), cx, cy, density.sp(12.5f), theme.textPrimary,
                )
            }
        }

        val eventTop = area.bottom - density.dp(58f)
        if (eventTop > gridTop + rowHeight * 6) {
            surface.text("Сегодня", area.left + density.dp(4f), eventTop, density.sp(11f), MUTED)
        }
    }

    // --- Компас ----------------------------------------------------------

    private fun drawCompass(surface: Surface, density: Density, theme: Theme, area: RectF) {
        surface.textCentered(
            "С-В 42°", area.centerX(), area.top + density.dp(26f),
            density.sp(22f), theme.textPrimary, bold = true,
        )
        surface.textCentered(
            "Точность высокая", area.centerX(), area.top + density.dp(48f),
            density.sp(11f), MUTED,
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

        // Стрелка: красная половина на север, светлая на юг.
        val heading = Math.toRadians(42.0 - 90.0)
        val tipLength = radius * 0.66f
        val sideLength = radius * 0.2f
        val tipX = cx + (cos(heading) * tipLength).toFloat()
        val tipY = cy + (sin(heading) * tipLength).toFloat()
        val backX = cx - (cos(heading) * tipLength * 0.7f).toFloat()
        val backY = cy - (sin(heading) * tipLength * 0.7f).toFloat()
        val perpX = cos(heading + Math.PI / 2) * sideLength
        val perpY = sin(heading + Math.PI / 2) * sideLength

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
            "Склонение −3°", area.centerX(), min(cy + radius + density.dp(28f), area.bottom - density.dp(6f)),
            density.sp(11f), MUTED,
        )
    }

    // --- Прочее ----------------------------------------------------------
}
