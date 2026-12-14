package com.hyperionos.sim.scenes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.VelocityTracker
import com.hyperionos.engine.Ease
import com.hyperionos.engine.EdgeBackGesture
import com.hyperionos.engine.IconPainter
import com.hyperionos.engine.Scene
import com.hyperionos.engine.Spring
import com.hyperionos.engine.StatusBar
import com.hyperionos.engine.Surface
import com.hyperionos.sim.data.AssetStore
import com.hyperionos.sim.data.Apps
import com.hyperionos.sim.data.SimApp
import com.hyperionos.sim.data.SystemStatus
import com.hyperionos.sim.ui.AppContent
import com.hyperionos.sim.ui.Glyphs
import kotlin.math.abs
import kotlin.math.min

/**
 * Экран приложения.
 *
 * Геометрия окна — две физические величины, а не заготовленная анимация:
 * раскрытие `open` (0 — иконка, 1 — полный экран) и сдвиг карточки
 * `offX/offY` в пикселях. Пока палец на экране, обе величины выводятся
 * из его положения: точка, за которую взяли окно, остаётся под пальцем
 * (с маленькой задержкой пружины `dragLag*`), а окно при этом раскрывается
 * или сжимается к иконке ровно настолько, насколько его тянут. Отпустили —
 * пружины продолжают движение с той скоростью, с которой двигалась рука,
 * и доводят окно до иконки или обратно до полного экрана.
 *
 * Раскрытие из иконки не растягивает её картинку: из прямоугольника иконки
 * расцветает поверхность из её же краевых цветов, сама иконка остаётся
 * чёткой, слегка увеличивается и растворяется в поверхности.
 *
 * Если во время закрытия нажать другую иконку, она откроется параллельно:
 * старое окно доедет до своей иконки, новое вырастет из своей.
 */
class AppScene(
    private val app: SimApp,
    origin: RectF? = null,
) : Scene() {

    /** Раскрытие окна: 0 — иконка, 1 — полный экран. Геометрия линейна по нему. */
    private val open = Spring(1f)

    /** Сдвиг карточки в пикселях (от пальца / от пружины при отпускании). */
    private val offX = Spring(0f)
    private val offY = Spring(0f)

    /** Пружины отставания пальца: их значение — запаздывающее смещение пальца. */
    private val dragLagX = Spring(0f)
    private val dragLagY = Spring(0f)

    private lateinit var statusBar: StatusBar
    private lateinit var edgeBack: EdgeBackGesture

    private var iconBitmap: Bitmap? = null
    private var expandedBitmap: Bitmap? = null
    private var closing = false
    private var popped = false
    private var buttonPressed = false

    private var grabbing = false
    private var edgeDragging = false
    private var edgeFromLeft = true
    private var grabOnBar = false
    private var grabFingerX = 0f
    private var grabFingerY = 0f
    private var grabOpen = 1f
    private var grabRelX = 0.5f
    private var grabRelY = 0.5f

    /** Касание по контенту ещё не превратилось в перетаскивание: это тап на UP. */
    private var contentCandidate = false
    private var candidateX = 0f
    private var candidateY = 0f
    private var pendingBack = false
    private var velocity: VelocityTracker? = null

    private val originRect = RectF()
    private var hasOrigin = false

    private val windowRect = RectF()
    private val backButton = RectF()
    private val contentArea = RectF()
    private val menuButton = RectF()
    private val menuCard = RectF()

    private var menuOpen = false
    private var menuAnim = 0f

    init {
        val start = origin
        if (start != null && start.width() > 1f && start.height() > 1f) {
            originRect.set(start)
            hasOrigin = true
        }
    }

    /** Пока приложение открыто и окно закрывает экран, стол под ним не рисуется. */
    override val isOpaque: Boolean
        get() = open.value >= 0.999f && !closing && !grabbing &&
            abs(offX.value) < 0.8f && abs(offY.value) < 0.8f

    override fun onAttach() {
        statusBar = StatusBar(density)
        edgeBack = EdgeBackGesture(density)
        // Окно уже стоит на 1, если его создали без исходной иконки.
        // Открытие — пружина с лёгким перелётом: окно чуть перерастает
        // полный экран и «оседает» обратно, как системные переходы.
        open.snap(if (hasOrigin) 0f else 1f)
        open.to(1f, 320f, 27f)
        offX.snap(0f)
        offY.snap(0f)
        dragLagX.snap(0f)
        dragLagY.snap(0f)
        requestFrame()
    }

    override fun onSizeChanged(width: Int, height: Int) {
        val w = width.toFloat()
        val h = height.toFloat()

        val buttonSize = density.dp(40f)
        backButton.set(
            density.dp(16f),
            density.dp(56f),
            density.dp(16f) + buttonSize,
            density.dp(56f) + buttonSize,
        )
        menuButton.set(
            w - density.dp(16f) - buttonSize,
            density.dp(56f),
            w - density.dp(16f),
            density.dp(56f) + buttonSize,
        )

        if (!hasOrigin) {
            originRect.set(
                w / 2f - density.dp(24f),
                h - density.dp(96f),
                w / 2f + density.dp(24f),
                h - density.dp(48f),
            )
        }

        contentArea.set(
            density.dp(12f),
            density.dp(104f),
            w - density.dp(12f),
            h - density.dp(36f),
        )

        // Иконка рисуется один раз крупно и дальше только масштабируется:
        // в кадре анимации ни одного нового битмапа.
        if (iconBitmap == null) {
            iconBitmap = IconPainter.iconBitmap(
                density,
                density.dp(220f).toInt(),
                app.slug,
                app.label,
                AssetStore.icon(app.slug),
                app.colorTop,
                app.colorBottom,
            )
            expandedBitmap = expandedFor(app.slug, iconBitmap!!)
        }
    }

    override fun update(dt: Float) {
        if (grabbing) {
            // Окно выводится из запаздывающего положения пальца: пружины
            // отставания догоняют руку, геометрия следует за ними.
            val ax = dragLagX.update(dt)
            val ay = dragLagY.update(dt)
            applyDragGeometry()
            if (ax || ay) requestFrame()
        } else {
            if (open.update(dt)) requestFrame()
            if (offX.update(dt)) requestFrame()
            if (offY.update(dt)) requestFrame()
        }
        if (AppContent.update(dt)) requestFrame()
        val menuTarget = if (menuOpen) 1f else 0f
        if (abs(menuAnim - menuTarget) > 0.001f) {
            menuAnim += (menuTarget - menuAnim) * min(1f, dt * 16f)
            if (abs(menuAnim - menuTarget) < 0.001f) menuAnim = menuTarget
            requestFrame()
        }
        if (!grabbing && closing && open.isSettled() && !popped &&
            abs(offX.value) < 0.8f && abs(offY.value) < 0.8f
        ) {
            popped = true
            host.pop(this)
        }
    }

    // --- Геометрия -------------------------------------------------------

    /**
     * Куда сейчас растянуто окно: от иконки до всего экрана, плюс сдвиг.
     * Интерполяция линейна по [open]: пружина уже даёт кривую движения,
     * дополнительная функция поверх неё только ломала следование за пальцем.
     */
    private fun computeWindow(t: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        windowRect.set(
            lerp(originRect.left, 0f, t) + offX.value,
            lerp(originRect.top, 0f, t) + offY.value,
            lerp(originRect.right, w, t) + offX.value,
            lerp(originRect.bottom, h, t) + offY.value,
        )
    }

    private fun windowProgress(): Float = open.value.coerceIn(0f, 1f)

    private fun windowCorner(t: Float): Float =
        (originRect.width() * 0.26f * (1f - t)).coerceAtLeast(0f)

    private fun travelY(): Float = (height * 0.62f).coerceAtLeast(density.dp(240f))
    private fun travelX(): Float = (width * 0.85f).coerceAtLeast(density.dp(240f))

    private fun isFullWindow(): Boolean =
        open.value >= 0.995f && abs(offX.value) < density.dp(3f) && abs(offY.value) < density.dp(3f)

    /** Раскрытие, которое окно имело бы без сдвига при текущем отставании пальца. */
    private fun dragFraction(): Float {
        return if (edgeDragging) {
            val inward = if (edgeFromLeft) dragLagX.value else -dragLagX.value
            (grabOpen - inward / travelX()).coerceIn(0f, 1f)
        } else {
            (grabOpen - dragLagY.value / travelY()).coerceIn(0f, 1f)
        }
    }

    /**
     * Геометрия перетаскивания: раскрытие — от запаздывающего смещения
     * пальца, сдвиг — такой, чтобы взятая точка окна осталась под пальцем.
     */
    private fun applyDragGeometry() {
        val f = dragFraction()
        val w = width.toFloat()
        val h = height.toFloat()
        val baseLeft = lerp(originRect.left, 0f, f)
        val baseTop = lerp(originRect.top, 0f, f)
        val baseW = lerp(originRect.width(), w, f)
        val baseH = lerp(originRect.height(), h, f)
        val px = grabFingerX + dragLagX.value
        val py = grabFingerY + dragLagY.value
        open.snap(f)
        offX.snap(px - (baseLeft + grabRelX * baseW))
        offY.snap(py - (baseTop + grabRelY * baseH))
    }

    /**
     * Поверхность раскрытия из краёв самой иконки: градиент её верхних и
     * нижних цветов, растянутая размытая копия и блик сверху. Собирается
     * один раз на приложение и кэшируется — в кадре только drawBitmap.
     */
    private fun expandedFor(slug: String, source: Bitmap): Bitmap {
        EXPANDED_CACHE[slug]?.let { return it }
        val outW = 216
        val outH = 384
        val topColor = averageBand(source, 0f, 0.3f)
        val midColor = averageBand(source, 0.35f, 0.65f)
        val bottomColor = averageBand(source, 0.7f, 1f)
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        paint.shader = LinearGradient(
            0f, 0f, outW.toFloat(), outH.toFloat(),
            intArrayOf(topColor, midColor, bottomColor),
            null, Shader.TileMode.CLAMP,
        )
        paint.alpha = 255
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)

        // Размазанный край иконки: её картинка на весь прямоугольник окна,
        // приглушённая собственным средним цветом. Центральную же иконку
        // в кадре рисуем отдельно и чёткой — растягивается только краска по краям.
        paint.shader = null
        paint.alpha = 115
        val dst = RectF(0f, 0f, outW.toFloat(), outH.toFloat())
        canvas.drawBitmap(source, null, dst, paint)
        paint.alpha = 70
        paint.color = midColor
        canvas.drawRect(dst, paint)

        paint.shader = LinearGradient(
            0f, 0f, 0f, outH * 0.55f,
            intArrayOf(0x33FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP,
        )
        paint.alpha = 255
        canvas.drawRect(dst, paint)
        paint.shader = LinearGradient(
            0f, outH * 0.62f, 0f, outH.toFloat(),
            intArrayOf(0x00000000, 0x55000000), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(dst, paint)
        paint.shader = null

        EXPANDED_CACHE[slug] = bitmap
        return bitmap
    }

    private fun averageBand(source: Bitmap, from: Float, to: Float): Int {
        val y0 = (source.height * from).toInt().coerceIn(0, source.height - 1)
        val y1 = (source.height * to).toInt().coerceIn(y0 + 1, source.height)
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0L
        var y = y0
        while (y < y1) {
            var x = 0
            while (x < source.width) {
                val pixel = source.getPixel(x, y)
                val alpha = pixel ushr 24
                if (alpha > 32) {
                    r += (pixel shr 16) and 0xFF
                    g += (pixel shr 8) and 0xFF
                    b += pixel and 0xFF
                    count++
                }
                x += 5
            }
            y += 5
        }
        if (count == 0L) return app.colorTop
        return (-0x1000000 or
            ((r / count).toInt() shl 16) or
            ((g / count).toInt() shl 8) or
            (b / count).toInt())
    }

    // --- Рисование -------------------------------------------------------

    override fun draw(surface: Surface) {
        val t = open.value
        val f = t.coerceIn(0f, 1f)
        computeWindow(t)

        if (windowRect.width() < 1f || windowRect.height() < 1f) return
        val corner = windowCorner(f)
        val icon = iconBitmap
        // Прозрачность интерфейса по раскрытию; сама геометрия при этом линейна.
        val ui = Ease.smooth(((f - 0.16f) / 0.48f).coerceIn(0f, 1f))

        // Поверхность раскрытия из краевых цветов иконки, а не растянутая иконка.
        val expanded = expandedBitmap
        if (expanded != null && f < 0.999f) {
            surface.clipRound(windowRect, corner) {
                surface.bitmapInRect(expanded, windowRect, (255f * (1f - ui * 0.35f)).toInt())
            }
        } else if (f < 0.999f) {
            surface.clipRound(windowRect, corner) {
                surface.gradientRect(
                    windowRect,
                    windowRect.left, windowRect.top,
                    windowRect.right, windowRect.bottom,
                    intArrayOf(app.colorTop, app.colorBottom),
                )
            }
        }

        // Сама иконка не растягивается: стоит у своего места (со сдвигом
        // окна при перетаскивании), слегка растёт и растворяется в поверхности.
        if (icon != null && f < 0.45f) {
            val fade = 1f - Ease.smooth(((f - 0.10f) / 0.30f).coerceIn(0f, 1f))
            if (fade > 0.01f) {
                val grow = 1f + 0.22f * (f.coerceIn(0f, 0.4f) / 0.4f)
                val shiftScale = 1f - f * 0.55f
                val cx = originRect.centerX() + offX.value * shiftScale
                val cy = originRect.centerY() + offY.value * shiftScale
                val halfW = originRect.width() / 2f * grow
                val halfH = originRect.height() / 2f * grow
                val iconRect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                surface.layerAlpha(iconRect, (255f * fade).toInt()) {
                    surface.imageInRect(icon, iconRect, originRect.width() * 0.26f * grow)
                }
            }
        }

        // Интерфейс проявляется поверх раскрывшейся поверхности и уходит
        // раньше, чем окно схлопнется обратно в иконку.
        if (ui >= 0.999f) {
            drawInterfaceClipped(surface, windowRect, corner)
        } else if (ui > 0.002f) {
            surface.layerAlpha(windowRect, (255f * ui).toInt()) {
                drawInterfaceClipped(surface, windowRect, corner)
            }
        }

        // Полоса жестов приклеена к низу окна и едет вместе с ним; пока окно
        // тянут, она обязана быть видна под пальцем, а не гаснуть.
        val barAlpha = when {
            grabbing -> 1f
            f <= 0.02f -> 0f
            else -> maxOf(ui, 0.65f)
        }
        drawGestureBar(surface, windowRect, barAlpha)
    }

    private fun drawInterfaceClipped(surface: Surface, window: RectF, corner: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        surface.clipRound(window, corner) {
            val canvas = surface.raw
            val save = canvas.save()
            canvas.translate(window.left, window.top)
            canvas.scale(window.width() / w, window.height() / h)
            drawInterface(surface, w, h)
            canvas.restoreToCount(save)
        }
    }

    private fun drawInterface(surface: Surface, w: Float, h: Float) {
        // Однотонный непрозрачный фон — без обоев и без цвета приложения.
        surface.fillRect(0f, 0f, w, h, theme.surface)

        SystemStatus.refresh(context)
        statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)

        drawHeader(surface)
        AppContent.draw(surface, density, theme, app.slug, contentArea)
        drawMenu(surface, w, h)
    }

    private fun drawHeader(surface: Surface) {
        val centerY = backButton.centerY()
        surface.circle(
            backButton.centerX(),
            centerY,
            backButton.width() / 2f,
            if (buttonPressed) 0x40FFFFFF else 0x1FFFFFFF,
        )
        val cx = backButton.centerX()
        val chevron = Path().apply {
            moveTo(cx + density.dp(2.5f), centerY - density.dp(6f))
            lineTo(cx - density.dp(3.5f), centerY)
            lineTo(cx + density.dp(2.5f), centerY + density.dp(6f))
        }
        surface.strokePath(chevron, density.dp(2f), 0xFFFFFFFF.toInt())

        surface.text(
            app.label,
            backButton.right + density.dp(12f),
            centerY + density.sp(7f),
            density.sp(17f),
            theme.textPrimary,
            bold = true,
        )

        // Три точки: выпадающее меню приложения.
        val menuCx = menuButton.centerX()
        for (index in -1..1) {
            surface.circle(
                menuCx + index * density.dp(5f),
                menuButton.centerY(),
                density.dp(1.8f),
                if (menuOpen) theme.accent else 0xCCFFFFFF.toInt(),
            )
        }
    }

    private fun menuItemRect(index: Int, out: RectF): RectF {
        val top = density.dp(104f) + density.dp(6f) + index * density.dp(46f)
        out.set(
            width - density.dp(16f) - density.dp(206f),
            top,
            width - density.dp(16f),
            top + density.dp(46f),
        )
        return out
    }

    private fun drawMenu(surface: Surface, w: Float, h: Float) {
        if (menuAnim <= 0.002f) return
        val fullHeight = density.dp(6f) * 2f + density.dp(46f) * 3f
        menuCard.set(
            w - density.dp(16f) - density.dp(206f),
            density.dp(100f),
            w - density.dp(16f),
            density.dp(100f) + fullHeight * menuAnim,
        )
        surface.clipRound(menuCard, density.dp(16f)) {
            surface.fillRect(menuCard, 0xF21A1E26.toInt())
            surface.strokeRoundRect(menuCard, density.dp(16f), density.dp(1f), 0x33FFFFFF)
            val items = arrayOf(
                Triple("Обновить", "refresh", 0),
                Triple("Настройки", "settings", 1),
                Triple("Закрыть", "close", 2),
            )
            for ((index, item) in items.withIndex()) {
                val rect = menuItemRect(index, RectF())
                if (rect.top > menuCard.bottom) break
                val alpha = ((menuAnim * 255f).toInt()).coerceIn(0, 255)
                surface.circle(
                    rect.left + density.dp(22f), rect.centerY(), density.dp(15f),
                    (0x1FFFFFFF and 0x00FFFFFF) or (alpha shl 24),
                )
                Glyphs.draw(
                    surface,
                    item.second,
                    rect.left + density.dp(22f),
                    rect.centerY(),
                    density.dp(17f),
                    colorWithAlpha(theme.textPrimary, alpha),
                )
                surface.text(
                    item.first,
                    rect.left + density.dp(44f),
                    rect.centerY() + density.sp(4.5f),
                    density.sp(13f),
                    colorWithAlpha(theme.textPrimary, alpha),
                )
            }
        }
    }

    private fun colorWithAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun drawGestureBar(surface: Surface, window: RectF, alpha: Float) {
        if (alpha <= 0.05f) return
        val w = width.toFloat()
        if (w <= 0f) return
        val scale = (window.width() / w).coerceIn(0.28f, 1f)
        val barWidth = density.dp(128f) * scale
        val barHeight = density.dp(4.5f)
        val centerX = window.centerX()
        val centerY = window.bottom - density.dp(16f) * scale
        val color = (0xE6 * alpha).toInt().coerceIn(0, 230).let { (it shl 24) or 0xFFFFFF }
        surface.roundRect(
            centerX - barWidth / 2f,
            centerY - barHeight / 2f,
            centerX + barWidth / 2f,
            centerY + barHeight / 2f,
            barHeight / 2f,
            color,
        )
    }

    // --- Жесты -----------------------------------------------------------

    /** Касание достаётся приложению только над его окном или над полосой. */
    override fun wantsTouch(x: Float, y: Float): Boolean {
        if (isFullWindow()) return true
        computeWindow(open.value)
        return windowRect.contains(x, y) || isOnBar(x, y)
    }

    private fun isOnBar(x: Float, y: Float): Boolean {
        val w = width.toFloat()
        if (w <= 0f) return false
        val half = density.dp(120f) * (windowRect.width() / w).coerceAtLeast(0.3f)
        val bottom = windowRect.bottom
        return x >= windowRect.centerX() - half && x <= windowRect.centerX() + half &&
            y >= bottom - density.dp(42f) && y <= bottom + density.dp(10f)
    }

    override fun onTouch(event: MotionEvent): Boolean {
        // Жест «назад» от края перехватывается только после порога движения;
        // до этого сцена успевает начать тап или перетаскивание.
        if (edgeBack.onTouch(event, width)) {
            if (edgeBack.wasReleased) {
                edgeBack.reset()
                if (grabbing && edgeDragging) {
                    settleFromDrag(event, event.actionMasked == MotionEvent.ACTION_CANCEL)
                }
            } else if (edgeBack.isActive) {
                if (!grabbing) {
                    beginGrab(edgeBack.startX, edgeBack.startY, onBar = false, edge = true)
                }
                if (grabbing) handleGrabMove(event)
            }
            requestFrame()
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                computeWindow(open.value)
                val full = isFullWindow()
                if (full && menuAnim > 0.02f) {
                    if (menuOpen && menuCard.contains(event.x, event.y)) {
                        for (index in 0..2) {
                            val rect = menuItemRect(index, RectF())
                            if (rect.contains(event.x, event.y)) {
                                menuOpen = false
                                when (index) {
                                    0 -> AppContent.reset(app.slug)
                                    1 -> openSettings()
                                    2 -> close()
                                }
                                requestFrame()
                                return true
                            }
                        }
                    }
                    if (menuAnim > 0.2f) {
                        menuOpen = false
                        requestFrame()
                        return true
                    }
                }
                if (full && menuButton.contains(event.x, event.y)) {
                    menuOpen = !menuOpen
                    requestFrame()
                    return true
                }

                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(event) }

                when {
                    full && backButton.contains(event.x, event.y) -> {
                        pendingBack = true
                        buttonPressed = true
                        candidateX = event.x
                        candidateY = event.y
                    }
                    isOnBar(event.x, event.y) -> beginGrab(event.x, event.y, onBar = true, edge = false)
                    full && contentArea.contains(event.x, event.y) -> {
                        // Тап по контенту выполняется на отпускании: если палец
                        // ушёл вниз, это перетаскивание окна, а не нажатие кнопки.
                        contentCandidate = true
                        candidateX = event.x
                        candidateY = event.y
                    }
                    else -> beginGrab(event.x, event.y, onBar = false, edge = false)
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (grabbing) {
                    handleGrabMove(event)
                    return true
                }
                if (contentCandidate || pendingBack) {
                    val dx = event.x - candidateX
                    val dy = event.y - candidateY
                    val slop = density.dp(14f)
                    if (abs(dy) > slop && abs(dy) > abs(dx) * 1.15f) {
                        // Тап превратился в перетаскивание: окно берётся
                        // из той же точки и с того же места, где коснулись.
                        beginGrab(candidateX, candidateY, onBar = false, edge = false)
                        handleGrabMove(event)
                    }
                    requestFrame()
                    return true
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
                if (grabbing) {
                    settleFromDrag(event, cancelled)
                    return true
                }
                if (contentCandidate) {
                    contentCandidate = false
                    recycleVelocity()
                    if (!cancelled) {
                        AppContent.onTouch(
                            app.slug,
                            MotionEvent.ACTION_DOWN,
                            candidateX,
                            candidateY,
                            contentArea,
                            density,
                            theme,
                        )
                    }
                    requestFrame()
                    return true
                }
                if (pendingBack) {
                    pendingBack = false
                    buttonPressed = false
                    recycleVelocity()
                    if (!cancelled && backButton.contains(event.x, event.y)) {
                        onBackPressedInApp()
                    }
                    requestFrame()
                    return true
                }
                buttonPressed = false
                recycleVelocity()
                requestFrame()
                return true
            }
        }
        return true
    }

    /**
     * Взятие окна пальцем: запоминается раскрытие и относительная точка
     * захвата внутри окна. Дальше окно выводится из положения пальца,
     * а не едет само по себе.
     */
    private fun beginGrab(fingerX: Float, fingerY: Float, onBar: Boolean, edge: Boolean) {
        computeWindow(open.value)
        grabbing = true
        edgeDragging = edge
        edgeFromLeft = edgeBack.fromLeft
        grabOnBar = onBar
        grabFingerX = fingerX
        grabFingerY = fingerY
        grabOpen = open.value.coerceIn(0f, 1f)
        grabRelX = if (windowRect.width() > 1f) {
            ((fingerX - windowRect.left) / windowRect.width()).coerceIn(0f, 1f)
        } else 0.5f
        grabRelY = if (windowRect.height() > 1f) {
            ((fingerY - windowRect.top) / windowRect.height()).coerceIn(0f, 1f)
        } else 0.5f
        dragLagX.snap(0f)
        dragLagY.snap(0f)
        open.stop()
        offX.stop()
        offY.stop()
        contentCandidate = false
        pendingBack = false
        buttonPressed = false
        closing = false
        popped = false
        menuOpen = false
        applyDragGeometry()
    }

    private fun handleGrabMove(event: MotionEvent) {
        if (velocity == null) {
            velocity = VelocityTracker.obtain()
        }
        velocity?.addMovement(event)
        // Цель пружин отставания — живое смещение пальца; само окно
        // пересчитывается из отставания в update(), поэтому не дёргается
        // от каждого события MOVE и не отстаёт на полпути.
        val maxX = width * 0.45f
        val maxY = height * 0.85f
        dragLagX.to((event.x - grabFingerX).coerceIn(-maxX, maxX), 430f, 37f)
        dragLagY.to((event.y - grabFingerY).coerceIn(-maxY, maxY), 430f, 37f)
        requestFrame()
    }

    /**
     * Отпускание после перетаскивания. Скорости окна и сдвига выводятся
     * из скорости отстающего пальца в момент отпускания — движение
     * продолжается из-под пальца, а не начинается заново в точке.
     */
    private fun settleFromDrag(event: MotionEvent, cancelled: Boolean) {
        applyDragGeometry()

        var vx = 0f
        var vy = 0f
        velocity?.let { tracker ->
            tracker.addMovement(event)
            tracker.computeCurrentVelocity(1000)
            vx = tracker.xVelocity
            vy = tracker.yVelocity
            tracker.recycle()
        }
        velocity = null

        val fraction = open.value.coerceIn(0f, 1f)
        val dyLag = dragLagY.value
        val inward = if (edgeFromLeft) dragLagX.value else -dragLagX.value
        val inwardVel = if (edgeFromLeft) vx else -vx

        var closeIt = when {
            cancelled -> fraction < 0.86f
            edgeDragging -> inward > width * 0.16f || inwardVel > 520f || fraction < 0.80f
            grabOnBar -> dyLag < -density.dp(34f) || vy < -520f || vy > 850f || fraction < 0.84f
            vy > 620f -> true
            vy < -620f -> false
            else -> fraction < 0.84f
        }
        if (closeIt && edgeDragging) {
            // «Назад» от края сначала закрывает вложенные экраны приложения.
            if (menuOpen) {
                menuOpen = false
                closeIt = false
            } else if (AppContent.onBack(app.slug)) {
                closeIt = false
            }
        }

        val lagVelX = dragLagX.velocity
        val lagVelY = dragLagY.velocity
        val dfdt = if (edgeDragging) {
            val inwardLagVel = if (edgeFromLeft) lagVelX else -lagVelX
            -inwardLagVel / travelX()
        } else {
            -lagVelY / travelY()
        }.coerceIn(-6f, 6f)
        val dBaseX = (0f - originRect.left) + grabRelX * (width - originRect.width())
        val dBaseY = (0f - originRect.top) + grabRelY * (height - originRect.height())
        val offVelX = (lagVelX - dBaseX * dfdt).coerceIn(-4200f, 4200f)
        val offVelY = (lagVelY - dBaseY * dfdt).coerceIn(-4200f, 4200f)

        closing = closeIt
        popped = false
        grabbing = false
        edgeDragging = false
        grabOnBar = false
        contentCandidate = false
        pendingBack = false
        buttonPressed = false

        open.fling(
            if (closeIt) 0f else 1f,
            dfdt,
            if (closeIt) 360f else 400f,
            if (closeIt) 36f else 29f,
        )
        offX.fling(0f, offVelX, 430f, 34f)
        offY.fling(0f, offVelY, 430f, 34f)
        requestFrame()
    }

    private fun recycleVelocity() {
        velocity?.recycle()
        velocity = null
    }

    override fun onBackPressed(): Boolean {
        if (menuOpen) {
            menuOpen = false
            requestFrame()
            return true
        }
        if (AppContent.onBack(app.slug)) {
            requestFrame()
            return true
        }
        close()
        return true
    }

    private fun onBackPressedInApp() {
        if (menuOpen) {
            menuOpen = false
            requestFrame()
            return
        }
        if (AppContent.onBack(app.slug)) {
            requestFrame()
            return
        }
        close()
    }

    private fun openSettings() {
        if (app.slug == "settings") return
        val target = Apps.installed().firstOrNull { it.slug == "settings" } ?: return
        host.push(AppScene(target))
    }

    /** Новое приложение открылось сверху — старое уезжает в свою иконку. */
    override fun onCovered() {
        close()
    }

    private fun open() {
        closing = false
        grabbedCancel()
        open.to(1f, 400f, 29f)
        offX.to(0f, 430f, 34f)
        offY.to(0f, 430f, 34f)
        requestFrame()
    }

    private fun close() {
        closing = true
        grabbedCancel()
        open.to(0f, 360f, 36f)
        offX.to(0f, 430f, 36f)
        offY.to(0f, 430f, 36f)
        recycleVelocity()
        requestFrame()
    }

    private fun grabbedCancel() {
        grabbing = false
        edgeDragging = false
        grabOnBar = false
        contentCandidate = false
        pendingBack = false
        buttonPressed = false
    }

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

    private companion object {
        val EXPANDED_CACHE = mutableMapOf<String, Bitmap>()
    }
}
