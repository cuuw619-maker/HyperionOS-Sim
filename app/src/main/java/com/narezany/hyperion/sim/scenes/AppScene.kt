package com.narezany.hyperion.sim.scenes

import android.graphics.Bitmap
import android.graphics.RectF
import android.view.MotionEvent
import com.narezany.hyperion.engine.Colors
import com.narezany.hyperion.engine.EdgeBackGesture
import com.narezany.hyperion.engine.IconPainter
import com.narezany.hyperion.engine.Scene
import com.narezany.hyperion.engine.Spring
import com.narezany.hyperion.engine.StatusBar
import com.narezany.hyperion.engine.Surface
import com.narezany.hyperion.sim.data.AssetStore
import com.narezany.hyperion.sim.data.SimApp
import com.narezany.hyperion.sim.data.SystemStatus
import com.narezany.hyperion.sim.ui.Backdrop
import kotlin.math.min

/**
 * Экран приложения-заглушки — на весь экран, как настоящее приложение:
 * статус-бар, шапка с «назад», иконка, название и карточки-заготовки.
 *
 * Закрывается кнопкой, системным «назад» или свайпом от края; при свайпе
 * содержимое едет за пальцем.
 */
class AppScene(private val app: SimApp) : Scene() {

    private val enter = Spring(0f)
    private val back = Spring(0f)
    private lateinit var statusBar: StatusBar
    private lateinit var edgeBack: EdgeBackGesture

    private var wallpaper: Bitmap? = null
    private var closing = false
    private var popped = false
    private var buttonPressed = false

    private val backButton = RectF()
    private val iconRect = RectF()
    private val cardRect = RectF()
    private val rowRect = RectF()
    private val edgeRect = RectF()

    override fun onAttach() {
        statusBar = StatusBar(density)
        edgeBack = EdgeBackGesture(density)
        wallpaper = AssetStore.wallpaper()
        enter.to(1f, 320f, 34f)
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

        val cardTop = h * 0.55f
        cardRect.set(
            density.dp(20f),
            cardTop,
            w - density.dp(20f),
            h - density.dp(86f),
        )
    }

    override fun update(dt: Float) {
        if (enter.update(dt)) requestFrame()
        if (back.update(dt)) requestFrame()
        if (closing && enter.isSettled() && !popped) {
            popped = true
            host.pop(this)
        }
    }

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()

        Backdrop.draw(surface, wallpaper, w, h)
        surface.fillRect(0f, 0f, w, h, 0xD90A0C12.toInt())

        // Фирменный оттенок приложения сверху.
        surface.gradientRect(
            RectF(0f, 0f, w, h * 0.5f),
            0f, 0f, 0f, h * 0.5f,
            intArrayOf(Colors.withAlpha(app.colorTop, 0.45f), Colors.withAlpha(app.colorTop, 0f)),
        )

        val progress = enter.value.coerceIn(0f, 1f)
        if (progress <= 0.01f) return
        val alpha = (255 * progress).toInt()

        SystemStatus.refresh(context)
        statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)

        val canvas = surface.raw
        val layer = if (alpha < 255) canvas.saveLayerAlpha(0f, 0f, w, h, alpha) else canvas.save()
        canvas.translate(back.value * density.dp(26f), (1f - progress) * density.dp(26f))

        drawHeader(surface)
        drawContent(surface, w, h)

        canvas.restoreToCount(layer)

        if (back.value > 0f) {
            edgeRect.set(0f, 0f, density.dp(34f) * back.value, h)
            surface.gradientRect(
                edgeRect,
                edgeRect.left, 0f, edgeRect.right, 0f,
                intArrayOf(0x66000000, 0x00000000),
            )
        }
    }

    private fun drawHeader(surface: Surface) {
        val centerY = backButton.centerY()
        surface.circle(
            backButton.centerX(),
            centerY,
            backButton.width() / 2f,
            if (buttonPressed) 0x40FFFFFF else 0x1FFFFFFF,
        )
        // Стрелка «назад».
        val cx = backButton.centerX()
        val chevron = android.graphics.Path().apply {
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

    private fun drawContent(surface: Surface, w: Float, h: Float) {
        IconPainter.paint(
            surface,
            iconRect,
            app.slug,
            app.label,
            AssetStore.icon(app.slug),
            app.colorTop,
            app.colorBottom,
        )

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

        surface.roundRect(cardRect, density.dp(24f), 0x33101419)
        surface.strokeRoundRect(cardRect, density.dp(24f), density.dp(1f), 0x1FFFFFFF)

        val rows = listOf(
            "Приложение появится позже" to "Сейчас здесь только оболочка системы",
            "Жесты работают" to "Свайп от края или «Назад» закроет экран",
            "Иконки из HyperionOS" to "App_Icon/<тема>/${app.slug}.png",
        )
        val rowHeight = density.dp(66f)
        var top = cardRect.top + density.dp(14f)
        for ((index, row) in rows.withIndex()) {
            rowRect.set(
                cardRect.left + density.dp(14f),
                top,
                cardRect.right - density.dp(14f),
                top + rowHeight,
            )
            surface.roundRect(rowRect, density.dp(16f), 0x14FFFFFF)
            surface.circle(
                rowRect.left + density.dp(18f),
                rowRect.centerY(),
                density.dp(4f),
                Colors.withAlpha(app.colorTop, 0.9f),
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

        // Полоса жестов, как на рабочем столе.
        val barWidth = density.dp(128f)
        val barHeight = density.dp(4.5f)
        val barY = h - density.dp(23f)
        surface.roundRect(
            w / 2f - barWidth / 2f,
            barY - barHeight / 2f,
            w / 2f + barWidth / 2f,
            barY + barHeight / 2f,
            barHeight / 2f,
            0xDBFFFFFF.toInt(),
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
                if (backButton.contains(event.x, event.y)) {
                    buttonPressed = true
                    requestFrame()
                    return true
                }
            }

            MotionEvent.ACTION_UP -> {
                if (buttonPressed) {
                    buttonPressed = false
                    if (backButton.contains(event.x, event.y)) close()
                    requestFrame()
                    return true
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (buttonPressed) {
                    buttonPressed = false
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
        enter.to(0f, 300f, 34f)
        back.to(0f)
        requestFrame()
    }
}
