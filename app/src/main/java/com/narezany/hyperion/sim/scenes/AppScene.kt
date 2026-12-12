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
 * Экран приложения-заглушки: большая иконка, название и кнопка «Назад».
 * Закрывается кнопкой, системным «назад» или жестом от края.
 */
class AppScene(private val app: SimApp) : Scene() {

    private val enter = Spring(0f)
    private val back = Spring(0f)
    private lateinit var statusBar: StatusBar
    private lateinit var icons: IconPainter
    private lateinit var edgeBack: EdgeBackGesture

    private var wallpaper: Bitmap? = null
    private var closing = false
    private var popped = false
    private var buttonPressed = false

    private val card = RectF()
    private val iconRect = RectF()
    private val buttonRect = RectF()
    private val edgeRect = RectF()

    override fun onAttach() {
        statusBar = StatusBar(density)
        icons = IconPainter(density)
        edgeBack = EdgeBackGesture(density)
        wallpaper = AssetStore.wallpaper()
        enter.to(1f, 360f, 34f)
        requestFrame()
    }

    override fun onSizeChanged(width: Int, height: Int) {
        val w = width.toFloat()
        val h = height.toFloat()

        val cardWidth = min(w - density.dp(48f), density.dp(340f))
        val cardHeight = density.dp(330f)
        val left = (w - cardWidth) / 2f
        val top = (h - cardHeight) / 2f - density.dp(8f)
        card.set(left, top, left + cardWidth, top + cardHeight)

        val iconSize = density.dp(84f)
        iconRect.set(
            card.centerX() - iconSize / 2f,
            card.top + density.dp(34f),
            card.centerX() + iconSize / 2f,
            card.top + density.dp(34f) + iconSize,
        )

        val buttonWidth = density.dp(118f)
        val buttonHeight = density.dp(42f)
        buttonRect.set(
            card.centerX() - buttonWidth / 2f,
            card.bottom - density.dp(28f) - buttonHeight,
            card.centerX() + buttonWidth / 2f,
            card.bottom - density.dp(28f),
        )
    }

    override fun update(dt: Float) {
        if (enter.update(dt)) requestFrame()
        if (back.update(dt)) requestFrame()
        if (closing && enter.isSettled() && !popped) {
            popped = true
            close()
        }
    }

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()

        Backdrop.draw(surface, wallpaper, w, h)
        surface.fillRect(0f, 0f, w, h, 0xA6101218.toInt())

        SystemStatus.refresh(context)
        statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)

        val progress = enter.value.coerceIn(0f, 1f)
        val alpha = (255 * progress).toInt().coerceIn(0, 255)
        if (alpha <= 0) return

        val canvas = surface.raw
        val layer = canvas.saveLayerAlpha(0f, 0f, w, h, alpha)
        canvas.translate(back.value * density.dp(18f), 0f)

        surface.roundRect(card, density.dp(28f), theme.surfaceElevated)
        surface.strokeRoundRect(card, density.dp(28f), density.dp(1f), 0x1FFFFFFF)

        icons.paint(surface, iconRect, app.label, AssetStore.icon(app.slug), app.colorTop, app.colorBottom)
        surface.textCentered(
            app.label,
            card.centerX(),
            iconRect.bottom + density.dp(26f),
            density.sp(22f),
            theme.textPrimary,
            bold = true,
        )
        surface.textCentered(
            "Это симуляция HyperionOS.",
            card.centerX(),
            iconRect.bottom + density.dp(54f),
            density.sp(12.5f),
            theme.textSecondary,
        )
        surface.textCentered(
            "Приложение появится позже.",
            card.centerX(),
            iconRect.bottom + density.dp(72f),
            density.sp(12.5f),
            theme.textSecondary,
        )

        val buttonColor = if (buttonPressed) Colors.mix(theme.accent, 0xFF000000.toInt(), 0.12f) else theme.accent
        surface.roundRect(buttonRect, buttonRect.height() / 2f, buttonColor)
        surface.textCentered(
            "Назад",
            buttonRect.centerX(),
            buttonRect.centerY(),
            density.sp(14f),
            theme.onAccent,
            bold = true,
        )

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

    override fun onTouch(event: MotionEvent): Boolean {
        if (closing) return true

        if (edgeBack.onTouch(event, width)) {
            if (edgeBack.wasReleased) {
                val commit = edgeBack.progress > 0.32f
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
                if (buttonRect.contains(event.x, event.y)) {
                    buttonPressed = true
                    requestFrame()
                    return true
                }
            }

            MotionEvent.ACTION_UP -> {
                if (buttonPressed) {
                    buttonPressed = false
                    if (buttonRect.contains(event.x, event.y)) close()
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
        return false
    }

    override fun onBackPressed(): Boolean {
        close()
        return true
    }

    private fun close() {
        if (closing) return
        closing = true
        enter.to(0f, 320f, 32f)
        back.to(0f)
        requestFrame()
    }
}
