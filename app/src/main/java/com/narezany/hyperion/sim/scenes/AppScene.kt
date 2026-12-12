package com.narezany.hyperion.sim.scenes

import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.VelocityTracker
import com.narezany.hyperion.engine.Colors
import com.narezany.hyperion.engine.Ease
import com.narezany.hyperion.engine.EdgeBackGesture
import com.narezany.hyperion.engine.IconPainter
import com.narezany.hyperion.engine.Scene
import com.narezany.hyperion.engine.Spring
import com.narezany.hyperion.engine.StatusBar
import com.narezany.hyperion.engine.Surface
import com.narezany.hyperion.sim.data.AssetStore
import com.narezany.hyperion.sim.data.SimApp
import com.narezany.hyperion.sim.data.SystemStatus
import com.narezany.hyperion.sim.ui.AppContent

/**
 * Экран приложения.
 *
 * Переход один и непрерывный: окно приложения растёт прямо из иконки,
 * по которой нажали, — иконка на мгновение остаётся сверху, а под ней
 * разворачивается интерфейс. Назад всё сжимается обратно в иконку.
 *
 * Содержимое у каждого приложения своё ([AppContent]), фон — один цвет,
 * без обоев и без прозрачности.
 */
class AppScene(
    private val app: SimApp,
    origin: RectF? = null,
) : Scene() {

    private val progress = Spring(0f)
    private val back = Spring(0f)
    private lateinit var statusBar: StatusBar
    private lateinit var edgeBack: EdgeBackGesture

    private var iconBitmap: Bitmap? = null
    private var closing = false
    private var popped = false
    private var buttonPressed = false

    private var barDragging = false
    private var barDrag = 0f
    private var downY = 0f
    private var barVelocity: VelocityTracker? = null

    private val originRect = RectF()
    private var hasOrigin = false

    private val windowRect = RectF()
    private val backButton = RectF()
    private val contentArea = RectF()
    private val barTouch = RectF()
    private val edgeRect = RectF()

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
        barTouch.set(w / 2f - density.dp(95f), h - density.dp(62f), w / 2f + density.dp(95f), h)

        // Иконка рисуется один раз крупно и дальше только масштабируется:
        // в кадре анимации ни одного нового битмапа.
        iconBitmap = IconPainter.iconBitmap(
            density,
            density.dp(140f).toInt(),
            app.slug,
            app.label,
            AssetStore.icon(app.slug),
            app.colorTop,
            app.colorBottom,
        )
    }

    override fun update(dt: Float) {
        var needsFrame = false
        if (progress.update(dt)) needsFrame = true
        if (back.update(dt)) needsFrame = true
        if (needsFrame) requestFrame()
        if (closing && progress.isSettled() && !popped) {
            popped = true
            host.pop(this)
        }
    }

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = Ease.smooth(progress.value.coerceIn(0f, 1f))

        // Окно приложения: от прямоугольника иконки до всего экрана.
        windowRect.set(
            lerp(originRect.left, 0f, t),
            lerp(originRect.top, 0f, t),
            lerp(originRect.right, w, t),
            lerp(originRect.bottom, h, t),
        )
        val corner = lerp(originRect.width() * 0.26f, 0f, t)

        if (windowRect.width() < 1f || windowRect.height() < 1f) return

        surface.clipRound(windowRect, corner) {
            val canvas = surface.raw
            val save = canvas.save()
            canvas.translate(windowRect.left, windowRect.top)
            canvas.scale(windowRect.width() / w, windowRect.height() / h)
            drawInterface(surface, w, h)
            canvas.restoreToCount(save)
        }

        // Иконка остаётся сверху, пока окно маленькое: получается,
        // что она и растягивается в интерфейс.
        val icon = iconBitmap
        val iconAlpha = (1f - t * 2.4f).coerceIn(0f, 1f)
        if (icon != null && iconAlpha > 0.01f) {
            surface.bitmapInRect(icon, windowRect, (255 * iconAlpha).toInt())
        }
    }

    /** Интерфейс в координатах полного экрана; при анимации он просто масштабируется. */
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

    /** Полоса жестов: растёт под пальцем, вверх по ней — закрыть приложение. */
    private fun drawGestureBar(surface: Surface, w: Float, h: Float) {
        val grow = barDrag.coerceIn(0f, 1f)
        val barWidth = density.dp(128f) * (1f + grow * 0.5f)
        val barHeight = density.dp(4.5f) * (1f + grow * 0.4f)
        val centerY = h - density.dp(20f)
        surface.roundRect(
            w / 2f - barWidth / 2f,
            centerY - barHeight / 2f,
            w / 2f + barWidth / 2f,
            centerY + barHeight / 2f,
            barHeight / 2f,
            Colors.withAlpha(0xFFFFFFFF.toInt(), 0.88f + 0.12f * grow),
        )
    }

    override fun onTouch(event: MotionEvent): Boolean {
        if (closing) return true

        if (edgeBack.onTouch(event, width)) {
            if (edgeBack.wasReleased) {
                val commit = edgeBack.progress > 0.3f
                edgeBack.reset()
                if (commit) close() else back.to(0f)
            } else {
                back.snap(edgeBack.progress)
            }
            requestFrame()
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (barTouch.contains(event.x, event.y)) {
                    barDragging = true
                    downY = event.y
                    barDrag = 0f
                    barVelocity?.recycle()
                    barVelocity = VelocityTracker.obtain().also { it.addMovement(event) }
                    requestFrame()
                    return true
                }
                if (backButton.contains(event.x, event.y)) {
                    buttonPressed = true
                    requestFrame()
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (barDragging) {
                    barVelocity?.addMovement(event)
                    barDrag = ((downY - event.y) / density.dp(140f)).coerceIn(0f, 1f)
                    requestFrame()
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (barDragging) {
                    barDragging = false
                    var vy = 0f
                    barVelocity?.let { tracker ->
                        tracker.addMovement(event)
                        tracker.computeCurrentVelocity(1000)
                        vy = tracker.yVelocity
                        tracker.recycle()
                    }
                    barVelocity = null
                    val cancel = event.actionMasked == MotionEvent.ACTION_CANCEL
                    if (!cancel && (barDrag > 0.25f || vy < -700f)) {
                        close()
                    } else {
                        barDrag = 0f
                        requestFrame()
                    }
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

    override fun onBackPressed(): Boolean {
        close()
        return true
    }

    private fun close() {
        if (closing) return
        closing = true
        barDragging = false
        progress.to(0f, 320f, 34f)
        back.to(0f)
        requestFrame()
    }

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
}
