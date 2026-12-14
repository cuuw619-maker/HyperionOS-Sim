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
import com.hyperionos.sim.data.SimApp
import com.hyperionos.sim.data.SystemStatus
import com.hyperionos.sim.ui.AppContent
import kotlin.math.abs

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
    private var grabStartBottom = 0f
    private var barGrab = false
    private var barGrabOffset = 0f
    private var touchingContent = false
    private var velocity: VelocityTracker? = null

    private val originRect = RectF()
    private var hasOrigin = false

    private val windowRect = RectF()
    private val backButton = RectF()
    private val contentArea = RectF()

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
        if (closing && progress.isSettled() && !popped) {
            popped = true
            host.pop(this)
        }
    }

    // --- Геометрия -------------------------------------------------------

    /** Куда сейчас растянуто окно: от иконки до всего экрана. */
    private fun computeWindow(t: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        windowRect.set(
            lerp(originRect.left, 0f, t),
            lerp(originRect.top, 0f, t),
            lerp(originRect.right, w, t),
            lerp(originRect.bottom, h, t),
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
    }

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
                if (backButton.contains(event.x, event.y)) {
                    buttonPressed = true
                } else if (isOnBar(event.x, event.y)) {
                    startGrab(event, onBar = true)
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
                        startGrab(event, onBar = false)
                    }
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (touchingContent) return true
                if (!grabbing) return true
                velocity?.addMovement(event)
                // Низ окна едет ровно туда, куда тянет палец: без «процентов»
                // и без ускорения. Если тянут за полосу, окно держит ту же
                // точку под пальцем, поэтому полоса не отстаёт.
                val desiredBottom = if (barGrab) {
                    event.y + barGrabOffset
                } else {
                    grabStartBottom + (event.y - grabStartY)
                }
                val travel = (height - originRect.bottom).coerceAtLeast(density.dp(90f))
                val linear = ((desiredBottom - originRect.bottom) / travel).coerceIn(0f, 1f)
                progress.snap(inverseSmooth(linear))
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
                    // Решение по тому, где окно и куда летит палец, а не по
                    // тому, «открыто/закрыто»: отпустил ниже середины — окно
                    // уезжает в иконку, выше — доезжает до полного экрана.
                    val closeIt = when {
                        cancel -> value < 0.5f
                        vy > 800f -> true
                        vy < -800f -> false
                        else -> value < 0.5f
                    }
                    if (closeIt) close() else open()
                    return true
                }
                if (buttonPressed) {
                    buttonPressed = false
                    if (event.actionMasked == MotionEvent.ACTION_UP &&
                        backButton.contains(event.x, event.y)
                    ) {
                        close()
                    }
                    requestFrame()
                    return true
                }
            }
        }
        return true
    }

    private fun startGrab(event: MotionEvent, onBar: Boolean) {
        grabbing = true
        barGrab = onBar
        touchingContent = false
        computeWindow(Ease.smooth(windowProgress()))
        grabStartY = event.y
        grabStartBottom = windowRect.bottom
        barGrabOffset = windowRect.bottom - event.y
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
        close()
        return true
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
