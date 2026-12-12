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
import kotlin.math.min

/**
 * Экран приложения — на весь экран и на однотонном непрозрачном фоне.
 *
 * Открытие: иконка, по которой нажали, растягивается со своего места
 * на рабочем столе в большую иконку на экране приложения, фон проявляется
 * следом. Закрытие — то же самое в обратную сторону, иконка уезжает
 * обратно на рабочий стол.
 *
 * Закрыть можно кнопкой, системным «назад», свайпом от края и полосой
 * жестов внизу: тянешь её вверх — приложение закрывается.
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

    private val backButton = RectF()
    private val iconRect = RectF()
    private val morphRect = RectF()
    private val cardRect = RectF()
    private val rowRect = RectF()
    private val edgeRect = RectF()
    private val barTouch = RectF()

    init {
        val start = origin
        if (start != null && start.width() > 1f && start.height() > 1f) {
            originRect.set(start)
            hasOrigin = true
        }
    }

    /** Пока экран полностью перекрыт приложением, рабочий стол под ним не рисуем. */
    override val isOpaque: Boolean get() = progress.value >= 0.995f && !closing

    override fun onAttach() {
        statusBar = StatusBar(density)
        edgeBack = EdgeBackGesture(density)
        progress.to(1f, 300f, 27f)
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

        val iconSize = min(w * 0.26f, density.dp(104f))
        val iconTop = h * 0.22f
        iconRect.set(w / 2f - iconSize / 2f, iconTop, w / 2f + iconSize / 2f, iconTop + iconSize)

        if (!hasOrigin) {
            // Запасной старт, если сцену открыли не с рабочего стола:
            // иконка вырастает снизу по центру.
            originRect.set(
                w / 2f - density.dp(24f),
                h - density.dp(96f),
                w / 2f + density.dp(24f),
                h - density.dp(48f),
            )
        }

        val cardTop = h * 0.55f
        cardRect.set(
            density.dp(20f),
            cardTop,
            w - density.dp(20f),
            h - density.dp(86f),
        )

        barTouch.set(w / 2f - density.dp(90f), h - density.dp(58f), w / 2f + density.dp(90f), h)

        // Иконка рисуется один раз в максимальном размере, а в анимации
        // просто растягивается — никаких новых битмапов на каждый кадр.
        iconBitmap = IconPainter.iconBitmap(
            density,
            iconRect.width().toInt(),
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
        val p = progress.value.coerceIn(0f, 1f)

        // Фон: один цвет, без обоев и без оттенка приложения. Проявляется
        // вместе с ростом иконки и к концу открытия полностью непрозрачен.
        val background = Ease.smooth(((p - 0.06f) / 0.40f).coerceIn(0f, 1f))
        if (background > 0.002f) {
            surface.fillRect(0f, 0f, w, h, Colors.withAlpha(theme.surface, background))
        }

        SystemStatus.refresh(context)

        val canvas = surface.raw
        if (background > 0.01f) {
            val save = canvas.saveLayerAlpha(
                0f, 0f, w, density.dp(52f),
                (255 * background).toInt(),
            )
            statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)
            canvas.restoreToCount(save)
        }

        val content = Ease.smooth(((p - 0.40f) / 0.42f).coerceIn(0f, 1f))
        if (content > 0.002f) {
            val alpha = (255 * content * (1f - 0.12f * barDrag)).toInt().coerceIn(0, 255)
            val save = if (alpha >= 255) {
                canvas.save()
            } else {
                canvas.saveLayerAlpha(0f, 0f, w, h, alpha)
            }
            canvas.translate(0f, (1f - content) * density.dp(14f) - barDrag * density.dp(12f))

            drawHeader(surface)
            drawTexts(surface, w)
            drawCard(surface)
            canvas.restoreToCount(save)
        }

        drawMorphingIcon(surface, p)
        drawGestureBar(surface, w, h)

        if (back.value > 0f) {
            edgeRect.set(0f, 0f, density.dp(34f) * back.value, h)
            surface.gradientRect(
                edgeRect,
                edgeRect.left, 0f, edgeRect.right, 0f,
                intArrayOf(0x66000000, 0x00000000),
            )
        }
    }

    /** Иконка едет из точки нажатия в свою позицию на экране (и обратно). */
    private fun drawMorphingIcon(surface: Surface, progressValue: Float) {
        val icon = iconBitmap ?: return
        val t = Ease.smooth(progressValue)
        morphRect.set(
            lerp(originRect.left, iconRect.left, t),
            lerp(originRect.top, iconRect.top, t),
            lerp(originRect.right, iconRect.right, t),
            lerp(originRect.bottom, iconRect.bottom, t),
        )
        if (morphRect.width() < 1f) return
        surface.bitmapInRect(icon, morphRect)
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

    private fun drawTexts(surface: Surface, w: Float) {
        surface.textCentered(
            app.label,
            w / 2f,
            iconRect.bottom + density.dp(34f),
            density.sp(24f),
            theme.textPrimary,
            bold = true,
        )
        surface.textCentered(
            "HyperionOS · симуляция",
            w / 2f,
            iconRect.bottom + density.dp(58f),
            density.sp(12.5f),
            theme.textSecondary,
        )
    }

    private fun drawCard(surface: Surface) {
        // Всё непрозрачное: карточки не просвечивают фоном рабочего стола.
        surface.roundRect(cardRect, density.dp(24f), 0xFF161A22.toInt())
        surface.strokeRoundRect(cardRect, density.dp(24f), density.dp(1f), 0x1FFFFFFF)

        val rows = listOf(
            "Приложение появится позже" to "Сейчас здесь только оболочка системы",
            "Жесты работают" to "Полоса внизу, свайп от края или «Назад»",
            "Иконки из HyperionOS" to "App_Icon/<тема>/${app.slug}.png",
        )
        val rowHeight = density.dp(66f)
        var top = cardRect.top + density.dp(14f)
        for (row in rows) {
            rowRect.set(
                cardRect.left + density.dp(14f),
                top,
                cardRect.right - density.dp(14f),
                top + rowHeight,
            )
            surface.roundRect(rowRect, density.dp(16f), 0xFF1E2330.toInt())
            surface.circle(
                rowRect.left + density.dp(18f),
                rowRect.centerY(),
                density.dp(4f),
                theme.accent,
            )
            surface.text(
                row.first,
                rowRect.left + density.dp(34f),
                rowRect.top + density.dp(27f),
                density.sp(13f),
                theme.textPrimary,
                bold = true,
            )
            surface.text(
                row.second,
                rowRect.left + density.dp(34f),
                rowRect.top + density.dp(45f),
                density.sp(11f),
                theme.textSecondary,
            )
            top += rowHeight + density.dp(8f)
            if (top > cardRect.bottom - density.dp(10f)) break
        }
    }

    /** Полоса жестов: растёт под пальцем, вверх по ней — закрыть приложение. */
    private fun drawGestureBar(surface: Surface, w: Float, h: Float) {
        val grow = barDrag.coerceIn(0f, 1f)
        val barWidth = density.dp(128f) * (1f + grow * 0.5f)
        val barHeight = density.dp(4.5f) * (1f + grow * 0.4f)
        val centerY = h - density.dp(23f)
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
        progress.to(0f, 280f, 30f)
        back.to(0f)
        requestFrame()
    }

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
}
