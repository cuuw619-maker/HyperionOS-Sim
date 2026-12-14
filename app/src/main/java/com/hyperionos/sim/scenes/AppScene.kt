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
    private var grabStartProgress = 1f
    private var grabStartY = 0f
    private var velocity: VelocityTracker? = null

    private val originRect = RectF()
    private var hasOrigin = false

    private val windowRect = RectF()
    private val backButton = RectF()
    private val contentArea = RectF()
    private val barTouch = RectF()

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
        barTouch.set(w / 2f - density.dp(120f), h - density.dp(78f), w / 2f + density.dp(120f), h)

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
            return
        }
        if (ui <= 0.002f) return

        surface.layerAlpha(windowRect, (255f * ui).toInt()) {
            drawInterfaceClipped(surface, windowRect, corner)
        }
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
        drawGestureBar(surface, w, h)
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

    private fun drawGestureBar(surface: Surface, w: Float, h: Float) {
        val pull = (1f - windowProgress()).coerceIn(0f, 1f)
        val barWidth = density.dp(128f) * (1f + pull * 0.35f)
        val barHeight = density.dp(4.5f)
        val centerY = h - density.dp(20f)
        surface.roundRect(
            w / 2f - barWidth / 2f,
            centerY - barHeight / 2f,
            w / 2f + barWidth / 2f,
            centerY + barHeight / 2f,
            barHeight / 2f,
            0xE6FFFFFF.toInt(),
        )
    }

    // --- Жесты -----------------------------------------------------------

    /** Касание достаётся приложению только над его окном или над полосой. */
    override fun wantsTouch(x: Float, y: Float): Boolean {
        if (windowProgress() >= 0.999f) return true
        computeWindow(Ease.smooth(windowProgress()))
        return windowRect.contains(x, y) || barTouch.contains(x, y)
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
                if (backButton.contains(event.x, event.y)) {
                    buttonPressed = true
                } else {
                    startGrab(event)
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!grabbing) return true
                velocity?.addMovement(event)
                // Окно едет ровно за пальцем: на сколько палец ушёл вниз,
                // на столько же вниз ушёл низ окна.
                val travel = (height - originRect.bottom).coerceAtLeast(density.dp(90f))
                progress.snap((grabStartProgress + (event.y - grabStartY) / travel).coerceIn(0f, 1f))
                requestFrame()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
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
                        vy < -800f -> true
                        vy > 800f -> false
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

    private fun startGrab(event: MotionEvent) {
        grabbing = true
        grabStartY = event.y
        grabStartProgress = windowProgress()
        closing = false
        popped = false
        velocity?.recycle()
        velocity = VelocityTracker.obtain().also { it.addMovement(event) }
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
