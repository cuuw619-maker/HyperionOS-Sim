package com.narezany.hyperion.sim.scenes

import android.graphics.Bitmap
import android.graphics.RectF
import android.view.MotionEvent
import android.view.VelocityTracker
import com.narezany.hyperion.engine.Colors
import com.narezany.hyperion.engine.IconPainter
import com.narezany.hyperion.engine.Scene
import com.narezany.hyperion.engine.Spring
import com.narezany.hyperion.engine.StatusBar
import com.narezany.hyperion.engine.Surface
import com.narezany.hyperion.sim.data.Apps
import com.narezany.hyperion.sim.data.AssetStore
import com.narezany.hyperion.sim.data.SimApp
import com.narezany.hyperion.sim.data.SystemStatus
import com.narezany.hyperion.sim.ui.Backdrop
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Рабочий стол: обои, две страницы иконок, док, точки, полоса жестов.
 *
 * Жесты:
 *  - горизонтальный свайп по сетке — смена страницы;
 *  - свайп вверх от полосы жестов (или тап по ней) — шторка приложений;
 *  - тап по иконке — открыть приложение.
 */
class HomeScene(
    private val onRequestPermission: () -> Unit,
) : Scene() {

    private class Target(
        val app: SimApp,
        val cell: RectF,
        val icon: RectF,
    )

    private val pager = Spring(0f)
    private var wallpaper: Bitmap? = null
    private var storageGranted = true

    private lateinit var statusBar: StatusBar
    private lateinit var icons: IconPainter

    private val pageTargets = ArrayList<ArrayList<Target>>()
    private val dockTargets = ArrayList<Target>()
    private val permissionRect = RectF()

    private var downX = 0f
    private var downY = 0f
    private var pagerStart = 0f
    private var draggingPage = false
    private var drawerMode = false
    private var drawerDrag = 0f
    private var moved = false
    private var pendingTap: Target? = null
    private var pressed: Target? = null
    private var velocity: VelocityTracker? = null

    override fun onAttach() {
        statusBar = StatusBar(density)
        icons = IconPainter(density)
        wallpaper = AssetStore.wallpaper()
    }

    override fun onSizeChanged(width: Int, height: Int) {
        layoutPages(width)
        layoutDock(width, height)
        val dockTop = height - density.dp(62f) - density.dp(88f)
        permissionRect.set(
            density.dp(18f),
            dockTop - density.dp(68f),
            width - density.dp(18f),
            dockTop - density.dp(14f),
        )
    }

    /** Приложение сообщает, выдан ли доступ к общей памяти. */
    fun setStorageGranted(granted: Boolean) {
        if (storageGranted == granted) return
        storageGranted = granted
        refreshAssets()
    }

    /** Перечитать обои (после выдачи доступа или смены файлов). */
    fun refreshAssets() {
        wallpaper = AssetStore.wallpaper()
        requestFrame()
    }

    override fun update(dt: Float) {
        if (pager.update(dt)) requestFrame()
    }

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()

        Backdrop.draw(surface, wallpaper, w, h)
        Backdrop.topShade(surface, w, density.dp(170f))
        Backdrop.bottomShade(surface, w, h, density.dp(290f))

        SystemStatus.refresh(context)
        statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)

        drawPages(surface, w)
        drawDots(surface, w, h)
        drawDock(surface)
        drawGestureBar(surface, w, h)
        if (!storageGranted) drawPermissionCard(surface)
    }

    // --- Отрисовка ------------------------------------------------------

    private fun drawPages(surface: Surface, width: Float) {
        val canvas = surface.raw
        val save = canvas.save()
        canvas.translate(-pager.value * width, 0f)
        for ((index, targets) in pageTargets.withIndex()) {
            canvas.save()
            canvas.translate(index * width, 0f)
            for (target in targets) drawTarget(surface, target, 11f)
            canvas.restore()
        }
        canvas.restoreToCount(save)
    }

    private val pressedIcon = RectF()

    private fun drawTarget(surface: Surface, target: Target, labelSize: Float) {
        val icon = if (target === pressed) {
            pressedIcon.set(target.icon)
            pressedIcon.inset(target.icon.width() * 0.05f, target.icon.height() * 0.05f)
            pressedIcon
        } else {
            target.icon
        }
        icons.paint(
            surface,
            icon,
            target.app.label,
            AssetStore.icon(target.app.slug),
            target.app.colorTop,
            target.app.colorBottom,
        )
        val label = surface.ellipsize(
            target.app.label,
            target.cell.width() - density.dp(4f),
            density.sp(labelSize),
        )
        surface.textCentered(
            label,
            icon.centerX(),
            icon.bottom + density.dp(13f),
            density.sp(labelSize),
            0xFFFFFFFF.toInt(),
            shadow = 0xAA000000.toInt(),
        )
    }

    private fun drawDots(surface: Surface, width: Float, height: Float) {
        val count = pageTargets.size
        if (count <= 1) return
        val radius = density.dp(2.6f)
        val gap = density.dp(9f)
        val step = radius * 2f + gap
        val total = count * step - gap
        var x = width / 2f - total / 2f + radius
        val y = height - density.dp(163f)
        val active = pager.value.roundToInt().coerceIn(0, count - 1)
        for (index in 0 until count) {
            val color = if (index == active) 0xF2FFFFFF.toInt() else 0x59FFFFFF
            surface.circle(x, y, radius, color)
            x += step
        }
    }

    private fun drawDock(surface: Surface) {
        val rect = dockRect
        surface.roundRect(rect, density.dp(30f), 0x2BFFFFFF)
        surface.strokeRoundRect(rect, density.dp(30f), density.dp(1f), 0x24FFFFFF)
        for (target in dockTargets) drawTarget(surface, target, 10f)
    }

    private fun drawGestureBar(surface: Surface, width: Float, height: Float) {
        val grow = drawerDrag
        val barWidth = density.dp(128f) * (1f + grow * 0.3f)
        val barHeight = density.dp(4.5f)
        val centerY = height - density.dp(23f)
        val alpha = 0.86f + 0.14f * grow
        surface.roundRect(
            width / 2f - barWidth / 2f,
            centerY - barHeight / 2f,
            width / 2f + barWidth / 2f,
            centerY + barHeight / 2f,
            barHeight / 2f,
            Colors.withAlpha(0xFFFFFFFF.toInt(), alpha),
        )
    }

    private fun drawPermissionCard(surface: Surface) {
        val rect = permissionRect
        surface.roundRect(rect, density.dp(16f), 0xF214161C.toInt())
        surface.strokeRoundRect(rect, density.dp(16f), density.dp(1f), Colors.withAlpha(theme.accent, 0.45f))
        surface.text(
            "Нет доступа к ресурсам",
            rect.left + density.dp(16f),
            rect.top + density.dp(23f),
            density.sp(12.5f),
            theme.textPrimary,
            bold = true,
        )
        surface.text(
            "Нажмите, чтобы разрешить",
            rect.left + density.dp(16f),
            rect.top + density.dp(40f),
            density.sp(11f),
            theme.textSecondary,
        )
    }

    // --- Раскладка ------------------------------------------------------

    private val dockRect = RectF()

    private fun layoutPages(width: Int) {
        pageTargets.clear()
        val side = density.dp(8f)
        val top = density.dp(62f)
        val rowHeight = density.dp(94f)
        val iconSize = density.dp(56f)
        val cellWidth = (width - side * 2f) / 4f

        for (apps in Apps.pages) {
            val targets = ArrayList<Target>(apps.size)
            for ((index, app) in apps.withIndex()) {
                val column = index % 4
                val row = index / 4
                val cellLeft = side + column * cellWidth
                val cellTop = top + row * rowHeight
                val iconLeft = cellLeft + (cellWidth - iconSize) / 2f
                targets.add(
                    Target(
                        app,
                        RectF(cellLeft, cellTop, cellLeft + cellWidth, cellTop + density.dp(86f)),
                        RectF(iconLeft, cellTop + density.dp(3f), iconLeft + iconSize, cellTop + density.dp(3f) + iconSize),
                    ),
                )
            }
            pageTargets.add(targets)
        }
    }

    private fun layoutDock(width: Int, height: Int) {
        dockTargets.clear()
        val top = height - density.dp(62f) - density.dp(88f)
        dockRect.set(density.dp(20f), top, width - density.dp(20f), top + density.dp(88f))
        val cellWidth = dockRect.width() / Apps.dock.size
        val iconSize = density.dp(46f)
        for ((index, app) in Apps.dock.withIndex()) {
            val cellLeft = dockRect.left + cellWidth * index
            val iconLeft = cellLeft + (cellWidth - iconSize) / 2f
            dockTargets.add(
                Target(
                    app,
                    RectF(cellLeft, dockRect.top, cellLeft + cellWidth, dockRect.bottom),
                    RectF(iconLeft, dockRect.top + density.dp(9f), iconLeft + iconSize, dockRect.top + density.dp(9f) + iconSize),
                ),
            )
        }
    }

    // --- Жесты ----------------------------------------------------------

    override fun onTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                moved = false
                draggingPage = false
                drawerMode = event.y > height - density.dp(46f)
                drawerDrag = 0f
                pendingTap = if (drawerMode) null else findTap(event.x, event.y)
                pressed = pendingTap
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(event) }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(event)
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) > density.dp(6f) || abs(dy) > density.dp(6f)) {
                    moved = true
                    pressed = null
                    pendingTap = null
                }
                if (drawerMode) {
                    drawerDrag = (-dy / density.dp(220f)).coerceIn(0f, 1f)
                } else {
                    if (!draggingPage && abs(dx) > density.dp(8f) && abs(dx) > abs(dy)) {
                        draggingPage = true
                        pagerStart = pager.value
                    }
                    if (draggingPage) {
                        pager.snap(rubber(pagerStart - dx / width, (pageTargets.size - 1).toFloat()))
                    }
                }
                requestFrame()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val tracker = velocity
                var vx = 0f
                var vy = 0f
                if (tracker != null) {
                    tracker.addMovement(event)
                    tracker.computeCurrentVelocity(1000)
                    vx = tracker.xVelocity
                    vy = tracker.yVelocity
                    tracker.recycle()
                }
                velocity = null

                if (drawerMode) {
                    if (drawerDrag > 0.25f || vy < -700f) {
                        openDrawer(drawerDrag)
                    } else if (!moved) {
                        openDrawer(0f)
                    }
                    drawerMode = false
                    drawerDrag = 0f
                } else if (draggingPage) {
                    val maxPage = (pageTargets.size - 1).toFloat()
                    val target = when {
                        vx < -450f -> pager.value + 0.9f
                        vx > 450f -> pager.value - 0.9f
                        else -> pager.value.roundToInt().toFloat()
                    }.coerceIn(0f, maxPage)
                    pager.to(target, 340f, 34f)
                    draggingPage = false
                } else if (pendingTap != null) {
                    openApp(pendingTap!!.app)
                } else if (!moved && !storageGranted && permissionRect.contains(event.x, event.y)) {
                    onRequestPermission()
                }

                pendingTap = null
                pressed = null
                requestFrame()
                return true
            }
        }
        return false
    }

    private fun findTap(x: Float, y: Float): Target? {
        dockTargets.firstOrNull { it.cell.contains(x, y) }?.let { return it }
        val page = pager.value.roundToInt().coerceIn(0, pageTargets.size - 1)
        if (abs(pager.value - page) > 0.08f) return null
        val localX = x + (pager.value - page) * width
        return pageTargets[page].firstOrNull { it.cell.contains(localX, y) }
    }

    private fun rubber(value: Float, max: Float): Float = when {
        value < 0f -> value * 0.32f
        value > max -> max + (value - max) * 0.32f
        else -> value
    }

    private fun openApp(app: SimApp) {
        host.push(AppScene(app))
    }

    private fun openDrawer(progress: Float) {
        host.push(AppDrawerScene(progress.coerceIn(0f, 1f)))
    }
}
