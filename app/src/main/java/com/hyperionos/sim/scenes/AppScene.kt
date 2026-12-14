package com.hyperionos.sim.scenes

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.RectF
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
 * Переход один и непрерывный: окно растёт прямо из иконки, по которой
 * нажали, а интерфейс проявляется поверх неё. Иконка всё время лежит
 * под интерфейсом и занимает окно целиком — поэтому за ней никогда
 * не видно «фон приложения», из какого бы кадра ни закрывали.
 *
 * Пока идёт открытие или закрытие, окно можно поймать пальцем в любом
 * месте: оно едет за пальцем, а не переключается по «если/иначе».
 * Полоса жестов делает то же самое — окно тянется туда, куда тянут палец.
 *
 * Если во время закрытия нажать другую иконку, она откроется параллельно:
 * старое окно доедет до своей иконки, новое вырастет из своей.
 */
class AppScene(
    private val app: SimApp,
    origin: RectF? = null,
) : Scene() {

    private val progress = Spring(1f)
    private lateinit var statusBar: StatusBar
    private lateinit var edgeBack: EdgeBackGesture

    private var iconBitmap: Bitmap? = null
    private var closing = false
    private var popped = false
    private var buttonPressed = false

    private var grabbing = false
    private var grabStartY = 0f
    private var grabStartTop = 0f
    private var shiftAtGrab = 0f
    private var lastMoveTime = 0L
    private var lastProgress = 1f
    private var progressVelocity = 0f
    private var dragShift = 0f
    private var touchingContent = false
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

    /** Пока приложение открыто, рабочий стол под ним не рисуется. */
    override val isOpaque: Boolean get() = progress.value >= 0.999f && !closing

    override fun onAttach() {
        statusBar = StatusBar(density)
        edgeBack = EdgeBackGesture(density)
        // Окно уже стоит на 1, если его создали без исходной иконки.
        progress.snap(if (hasOrigin) 0f else 1f)
        progress.to(1f, 300f, 33f)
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
        }
    }

    override fun update(dt: Float) {
        val animated = progress.update(dt)
        if (animated) requestFrame()
        if (AppContent.update(dt)) requestFrame()
        val menuTarget = if (menuOpen) 1f else 0f
        if (abs(menuAnim - menuTarget) > 0.001f) {
            menuAnim += (menuTarget - menuAnim) * min(1f, dt * 16f)
            if (abs(menuAnim - menuTarget) < 0.001f) menuAnim = menuTarget
            requestFrame()
        }
        // Сдвиг от пальца живёт только пока окно тянут: отпустили — окно
        // доезжает до иконки (или до полного экрана) и сдвиг гаснет.
        if (!grabbing && dragShift != 0f) {
            val next = dragShift * (1f - min(1f, dt * 12f))
            dragShift = if (abs(next) < 0.4f) 0f else next
            requestFrame()
        }
        if (closing && progress.isSettled() && !popped && abs(dragShift) < 0.4f) {
            popped = true
            host.pop(this)
        }
    }

    // --- Геометрия -------------------------------------------------------

    /**
     * Куда сейчас растянуто окно: от иконки до всего экрана.
     *
     * [dragShift] — дополнительный сдвиг вниз от пальца: окно не только
     * сжимается к иконке, но и едет за рукой, поэтому в любой момент
     * верхняя кромка находится ровно под пальцем, а не «примерно там».
     */
    private fun computeWindow(t: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        windowRect.set(
            lerp(originRect.left, 0f, t),
            lerp(originRect.top, 0f, t) + dragShift,
            lerp(originRect.right, w, t),
            lerp(originRect.bottom, h, t) + dragShift,
        )
    }

    private fun windowProgress(): Float = progress.value.coerceIn(0f, 1f)

    private fun windowCorner(t: Float): Float = originRect.width() * 0.26f * (1f - t)

    // --- Рисование -------------------------------------------------------

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = Ease.smooth(windowProgress())
        computeWindow(t)

        if (windowRect.width() < 1f || windowRect.height() < 1f) return
        val corner = windowCorner(t)
        val icon = iconBitmap
        val ui = Ease.smooth(((t - 0.1f) / 0.52f).coerceIn(0f, 1f))

        // Иконка первой и на всё окно: под интерфейсом всегда она, а не
        // цветная плашка приложения. Поэтому после закрытия иконка сразу
        // выглядит иконкой, без «фона приложения» вокруг.
        if (icon != null && ui < 0.999f) surface.imageInRect(icon, windowRect, corner)

        // Интерфейс проявляется поверх растущей иконки и уходит раньше,
        // чем окно схлопнется в иконку.
        if (ui >= 0.999f) {
            drawInterfaceClipped(surface, windowRect, corner)
        } else if (ui > 0.002f) {
            surface.layerAlpha(windowRect, (255f * ui).toInt()) {
                drawInterfaceClipped(surface, windowRect, corner)
            }
        }

        // Полоса жестов живёт в экранных координатах и приклеена к низу
        // окна: куда палец тянет окно, туда едет и она.
        drawGestureBar(surface, windowRect, ui)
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
        if (windowProgress() >= 0.999f) return true
        computeWindow(Ease.smooth(windowProgress()))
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
        if (edgeBack.onTouch(event, width)) {
            if (edgeBack.wasReleased) {
                val commit = edgeBack.progress > 0.32f
                edgeBack.reset()
                if (commit) close() else open()
            }
            requestFrame()
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                computeWindow(Ease.smooth(windowProgress()))
                if (menuAnim > 0.02f) {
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
                if (menuButton.contains(event.x, event.y)) {
                    menuOpen = !menuOpen
                    requestFrame()
                    return true
                }
                if (backButton.contains(event.x, event.y)) {
                    buttonPressed = true
                } else if (isOnBar(event.x, event.y)) {
                    startGrab(event)
                } else {
                    val full = windowProgress() >= 0.995f
                    val handled = full && contentArea.contains(event.x, event.y) &&
                        AppContent.onTouch(
                            app.slug,
                            MotionEvent.ACTION_DOWN,
                            event.x,
                            event.y,
                            contentArea,
                            density,
                            theme,
                        )
                    if (handled) {
                        touchingContent = true
                    } else {
                        startGrab(event)
                    }
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (touchingContent) return true
                if (!grabbing) return true
                velocity?.addMovement(event)
                // Окно едет за пальцем целиком: верхняя кромка ставится
                // ровно в точку пальца, а сжатие к иконке идёт отдельно
                // (dragShift), поэтому на любой скорости движения картинка
                // под рукой не отстаёт и не прыгает.
                val dragged = (event.y - grabStartY).coerceAtLeast(-grabStartTop)
                val top = grabStartTop + dragged
                val originTop = originRect.top.coerceAtLeast(1f)
                val originRatio = (originRect.top / height).coerceIn(0f, 0.98f)
                dragShift = shiftAtGrab + dragged * (1f - originRatio)
                val local = ((top - dragShift) / originTop).coerceIn(0f, 1f)
                progress.snap(inverseSmooth(1f - local))

                val now = event.eventTime
                if (now > lastMoveTime) {
                    val instant = (progress.value - lastProgress) /
                        ((now - lastMoveTime) / 1000f).coerceAtLeast(0.008f)
                    progressVelocity = progressVelocity * 0.55f + instant * 0.45f
                    lastProgress = progress.value
                    lastMoveTime = now
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (touchingContent) {
                    touchingContent = false
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        AppContent.onTouch(
                            app.slug,
                            MotionEvent.ACTION_UP,
                            event.x,
                            event.y,
                            contentArea,
                            density,
                            theme,
                        )
                    }
                    requestFrame()
                    return true
                }
                if (grabbing) {
                    grabbing = false
                    var vy = 0f
                    velocity?.let { tracker ->
                        tracker.addMovement(event)
                        tracker.computeCurrentVelocity(1000)
                        vy = tracker.yVelocity
                        tracker.recycle()
                    }
                    velocity = null
                    val cancel = event.actionMasked == MotionEvent.ACTION_CANCEL
                    val value = windowProgress()
                    val dragged = event.y - grabStartY
                    // Отпустили — решает и положение, и скорость, с которой
                    // летит палец, и то, насколько далеко его протянули.
                    // Пружина подхватывает скорость, поэтому после пальца
                    // движение продолжается, а не начинается заново.
                    val closeIt = when {
                        cancel -> value < 0.5f
                        vy > 700f -> true
                        vy < -700f -> false
                        dragged > density.dp(140f) -> true
                        else -> value < 0.55f
                    }
                    val target = if (closeIt) 0f else 1f
                    val pushed = if (closeIt) {
                        -abs(progressVelocity).coerceIn(0.25f, 7f)
                    } else {
                        abs(progressVelocity).coerceIn(0.25f, 7f)
                    }
                    closing = closeIt
                    progress.fling(target, pushed, 330f, 34f)
                    requestFrame()
                    return true
                }
                if (buttonPressed) {
                    buttonPressed = false
                    if (event.actionMasked == MotionEvent.ACTION_UP &&
                        backButton.contains(event.x, event.y)
                    ) {
                        onBackPressedInApp()
                    }
                    requestFrame()
                    return true
                }
            }
        }
        return true
    }

    private fun startGrab(event: MotionEvent) {
        grabbing = true
        touchingContent = false
        computeWindow(Ease.smooth(windowProgress()))
        grabStartY = event.y
        grabStartTop = windowRect.top
        shiftAtGrab = dragShift
        lastMoveTime = event.eventTime
        lastProgress = progress.value
        progressVelocity = 0f
        closing = false
        popped = false
        velocity?.recycle()
        velocity = VelocityTracker.obtain().also { it.addMovement(event) }
    }

    /** Обратная функция к Ease.smooth: из положения окна в прогресс пружины. */
    private fun inverseSmooth(value: Float): Float {
        var low = 0f
        var high = 1f
        val target = value.coerceIn(0f, 1f)
        for (i in 0 until 16) {
            val mid = (low + high) / 2f
            if (Ease.smooth(mid) < target) low = mid else high = mid
        }
        return (low + high) / 2f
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
        progress.to(1f, 300f, 33f)
        requestFrame()
    }

    private fun close() {
        closing = true
        grabbing = false
        progress.to(0f, 320f, 34f)
        requestFrame()
    }

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
}
