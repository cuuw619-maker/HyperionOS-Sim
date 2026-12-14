package com.hyperionos.sim.scenes

import android.graphics.Bitmap
import android.graphics.RectF
import android.view.MotionEvent
import android.view.VelocityTracker
import com.hyperionos.engine.Colors
import com.hyperionos.engine.EdgeBackGesture
import com.hyperionos.engine.IconPainter
import com.hyperionos.engine.Scene
import com.hyperionos.engine.Spring
import com.hyperionos.engine.StatusBar
import com.hyperionos.engine.Surface
import com.hyperionos.sim.data.Apps
import com.hyperionos.sim.data.AssetStore
import com.hyperionos.sim.data.SimApp
import com.hyperionos.sim.data.SystemStatus
import com.hyperionos.sim.ui.Backdrop
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * Шторка со всеми приложениями. Выезжает снизу (в том числе продолжает
 * жест с рабочего стола), закрывается свайпом вниз или жестом от края.
 *
 * Список и раскладка считаются один раз на открытие; в кадре — только
 * `drawBitmap` из кэша иконок.
 */
class AppDrawerScene(startProgress: Float) : Scene() {

    private class Target(
        val app: SimApp,
        val cell: RectF,
        val icon: RectF,
    )

    private val panel = Spring(startProgress.coerceIn(0f, 1f))
    private lateinit var statusBar: StatusBar
    private lateinit var edgeBack: EdgeBackGesture

    private val targets = ArrayList<Target>()
    private val panelRect = RectF()
    private val edgeRect = RectF()
    private val iconRect = RectF()
    private val labelCache = HashMap<String, String>()

    private var dismissing = false
    private var popped = false
    private var dragging = false
    private var pressed: Target? = null
    private var appCount = 0
    private var wallpaper: Bitmap? = null
    private var downX = 0f
    private var downY = 0f
    private var panelStart = 1f
    private var velocity: VelocityTracker? = null

    override fun onAttach() {
        statusBar = StatusBar(density)
        edgeBack = EdgeBackGesture(density)
        wallpaper = AssetStore.wallpaper()
        panel.to(1f, 380f, 36f)
        requestFrame()
    }

    override fun update(dt: Float) {
        if (panel.update(dt)) requestFrame()
        if (dismissing && panel.isSettled() && !popped) {
            popped = true
            host.pop(this)
        }
    }

    override fun onSizeChanged(width: Int, height: Int) {
        layoutGrid(width, height)
    }

    private fun panelTop(): Float =
        height + density.dp(40f) - panel.value * (height + density.dp(40f) - density.dp(8f))

    private fun layoutGrid(width: Int, height: Int) {
        targets.clear()
        val apps = Apps.installed()
        appCount = apps.size
        if (apps.isEmpty()) return

        val side = density.dp(14f)
        val cellWidth = (width - side * 2f) / 4f
        val gridTop = density.dp(96f)
        val available = height - gridTop - density.dp(36f)
        val rows = ceil(apps.size / 4f).toInt().coerceAtLeast(1)
        val cellHeight = min(density.dp(92f), available / rows)
        val iconSize = min(density.dp(52f), cellHeight - density.dp(30f)).coerceAtLeast(density.dp(30f))

        for ((index, app) in apps.withIndex()) {
            val column = index % 4
            val row = index / 4
            val cellLeft = side + column * cellWidth
            val cellTop = gridTop + row * cellHeight
            val iconLeft = cellLeft + (cellWidth - iconSize) / 2f
            targets.add(
                Target(
                    app,
                    RectF(cellLeft, cellTop, cellLeft + cellWidth, cellTop + cellHeight),
                    RectF(
                        iconLeft,
                        cellTop + density.dp(2f),
                        iconLeft + iconSize,
                        cellTop + density.dp(2f) + iconSize,
                    ),
                ),
            )
        }
    }

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()
        val progress = panel.value
        val top = panelTop()

        // Стол за шторкой не просто темнеет: он размывается, как в настоящей ОС.
        if (progress > 0.005f) {
            Backdrop.drawBlurred(
                surface,
                wallpaper,
                w,
                h,
                (205 * progress).toInt().coerceIn(0, 255),
            )
            surface.fillRect(0f, 0f, w, h, Colors.withAlpha(0xFF000000.toInt(), 0.45f * progress))
        }

        panelRect.set(0f, top, w, h + density.dp(40f))
        surface.roundRect(panelRect, density.dp(32f), 0xF2101218.toInt())
        surface.strokeRoundRect(panelRect, density.dp(32f), density.dp(1f), 0x1FFFFFFF)

        // Ручка и заголовок.
        surface.roundRect(
            w / 2f - density.dp(19f), top + density.dp(14f),
            w / 2f + density.dp(19f), top + density.dp(18.5f),
            density.dp(2.25f), 0x66FFFFFF,
        )
        surface.text(
            "Все приложения",
            density.dp(24f),
            top + density.dp(56f),
            density.sp(21f),
            theme.textPrimary,
            bold = true,
        )
        surface.text(
            appCount.toString(),
            w - density.dp(24f),
            top + density.dp(55f),
            density.sp(13f),
            theme.textSecondary,
            align = android.graphics.Paint.Align.RIGHT,
        )

        SystemStatus.refresh(context)
        statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)

        // Сетка приложений.
        for (target in targets) {
            iconRect.set(target.icon)
            iconRect.offset(0f, top)
            IconPainter.paint(
                surface,
                iconRect,
                target.app.slug,
                target.app.label,
                AssetStore.icon(target.app.slug),
                target.app.colorTop,
                target.app.colorBottom,
            )
            val size = density.sp(10.5f)
            val maxWidth = target.cell.width() - density.dp(4f)
            val key = "${target.app.slug}|${maxWidth.toInt()}"
            val label = labelCache.getOrPut(key) {
                surface.ellipsize(target.app.label, maxWidth, size)
            }
            surface.textCentered(
                label,
                iconRect.centerX(),
                iconRect.bottom + density.dp(12f),
                size,
                0xFFFFFFFF.toInt(),
            )
        }

        if (targets.isEmpty()) {
            surface.textCentered(
                "Иконок нет",
                w / 2f,
                top + density.dp(200f),
                density.sp(15f),
                theme.textSecondary,
            )
        }

        // Подсветка жеста «назад» от края.
        if (edgeBack.progress > 0f) {
            edgeRect.set(0f, 0f, density.dp(34f) * edgeBack.progress, h)
            surface.gradientRect(
                edgeRect,
                edgeRect.left, 0f, edgeRect.right, 0f,
                intArrayOf(0x66000000, 0x00000000),
            )
        }
    }

    override fun onTouch(event: MotionEvent): Boolean {
        if (dismissing) return true

        if (edgeBack.onTouch(event, width)) {
            if (edgeBack.wasReleased) {
                val commit = edgeBack.progress > 0.32f
                edgeBack.reset()
                velocity?.recycle()
                velocity = null
                pressed = null
                dragging = false
                if (commit) dismiss() else panel.to(1f, 380f, 36f)
            } else if (edgeBack.isActive) {
                pressed = null
                dragging = false
            }
            requestFrame()
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Открытие шторки можно перехватить пальцем.
                panel.stop()
                downX = event.x
                downY = event.y
                panelStart = panel.value
                dragging = false
                pressed = hitTest(event.x, event.y)
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(event) }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(event)
                val dy = event.y - downY
                if (!dragging && dy > density.dp(10f) && dy > abs(event.x - downX)) {
                    dragging = true
                    pressed = null
                }
                if (dragging) {
                    // Панель отстаёт от пальца пружиной и при отпускании
                    // уезжает с её скоростью, а не телепортируется в цель.
                    panel.to(
                        (panelStart - dy / (height * 0.55f)).coerceIn(0f, 1f),
                        520f, 46f,
                    )
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tracker = velocity
                var vy = 0f
                if (tracker != null) {
                    tracker.addMovement(event)
                    tracker.computeCurrentVelocity(1000)
                    vy = tracker.yVelocity
                    tracker.recycle()
                }
                velocity = null

                if (dragging) {
                    if (panel.value < 0.8f || vy > 700f) {
                        dismiss()
                    } else {
                        panel.to(1f, 380f, 36f)
                    }
                    dragging = false
                } else if (pressed != null) {
                    val target = pressed!!
                    val origin = RectF(target.icon)
                    origin.offset(0f, panelTop())
                    host.push(AppScene(target.app, origin))
                }

                pressed = null
                requestFrame()
                return true
            }
        }
        return true
    }

    /** Пока шторка уезжает, касания достаются столу: можно открыть другое приложение. */
    override fun wantsTouch(x: Float, y: Float): Boolean = !dismissing

    override fun onBackPressed(): Boolean {
        dismiss()
        return true
    }

    /** Сверху открылось приложение — шторка уезжает вниз, а не висит под ним. */
    override fun onCovered() {
        dismiss()
    }

    private fun dismiss() {
        if (dismissing) return
        dismissing = true
        panel.to(0f, 340f, 34f)
        requestFrame()
    }

    private fun hitTest(x: Float, y: Float): Target? {
        if (panel.value < 0.9f) return null
        val localY = y - panelTop()
        return targets.firstOrNull { it.cell.contains(x, localY) }
    }
}
