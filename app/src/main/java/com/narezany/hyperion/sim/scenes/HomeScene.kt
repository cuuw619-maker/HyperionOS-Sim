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
 * Рабочий стол: обои, страницы иконок, док, точки, полоса жестов.
 *
 * Жесты:
 *  - горизонтальный свайп по сетке — смена страницы;
 *  - свайп вверх от полосы жестов (или тап по ней) — шторка приложений;
 *  - тап по иконке — открыть приложение.
 *
 * В кадре нет ни одного обращения к файлам: иконки кэшированы, фон
 * нарисован в битмап один раз, подписи обрезаны заранее.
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

    private val pages = ArrayList<ArrayList<Target>>()
    private val dockTargets = ArrayList<Target>()
    private val permissionRect = RectF()
    private val dockRect = RectF()

    private val labelCache = HashMap<String, String>()
    private val pressedIcon = RectF()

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
        wallpaper = AssetStore.wallpaper()
        rebuild()
    }

    override fun onSizeChanged(width: Int, height: Int) {
        layoutAll(width, height)
    }

    /** Приложение сообщает, выдан ли доступ к общей памяти. */
    fun setStorageGranted(granted: Boolean) {
        if (storageGranted == granted) return
        storageGranted = granted
        refreshAssets()
    }

    /** Перечитать обои и иконки (после доступа или смены файлов в HyperionOS). */
    fun refreshAssets() {
        AssetStore.refresh()
        IconPainter.clear()
        Backdrop.invalidate()
        labelCache.clear()
        wallpaper = AssetStore.wallpaper()
        rebuild()
        requestFrame()
    }

    private fun rebuild() {
        if (width > 0 && height > 0) layoutAll(width, height)
    }

    override fun update(dt: Float) {
        if (pager.update(dt)) requestFrame()
    }

    override fun draw(surface: Surface) {
        val w = width.toFloat()
        val h = height.toFloat()

        Backdrop.draw(surface, wallpaper, w, h)

        SystemStatus.refresh(context)
        statusBar.draw(surface, w, density.dp(46f), SystemStatus.state)

        drawPages(surface, w)
        drawDots(surface, w, h)
        drawDock(surface)
        drawGestureBar(surface, w, h)
        if (!storageGranted) drawPermissionCard(surface)
        if (storageGranted && pages.isEmpty()) drawEmptyState(surface, w, h)
    }

    // --- Отрисовка ------------------------------------------------------

    private fun drawPages(surface: Surface, width: Float) {
        val canvas = surface.raw
        for ((index, targets) in pages.withIndex()) {
            val offset = (index - pager.value) * width
            if (offset <= -width || offset >= width) continue
            val save = canvas.save()
            canvas.translate(offset, 0f)
            for (target in targets) drawTarget(surface, target, 11f)
            canvas.restoreToCount(save)
        }
    }

    private fun drawTarget(surface: Surface, target: Target, labelSize: Float) {
        val icon = if (target === pressed) {
            pressedIcon.set(target.icon)
            pressedIcon.inset(target.icon.width() * 0.05f, target.icon.height() * 0.05f)
            pressedIcon
        } else {
            target.icon
        }
        IconPainter.paint(
            surface,
            icon,
            target.app.slug,
            target.app.label,
            AssetStore.icon(target.app.slug),
            target.app.colorTop,
            target.app.colorBottom,
        )
        val size = density.sp(labelSize)
        val maxWidth = target.cell.width() - density.dp(4f)
        val key = "${target.app.slug}|${maxWidth.toInt()}"
        val label = labelCache.getOrPut(key) {
            surface.ellipsize(target.app.label, maxWidth, size)
        }
        surface.textCentered(
            label,
            icon.centerX(),
            icon.bottom + density.dp(13f),
            size,
            0xFFFFFFFF.toInt(),
            shadow = 0xAA000000.toInt(),
        )
    }

    private fun drawDots(surface: Surface, width: Float, height: Float) {
        val count = pages.size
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
        if (dockTargets.isEmpty()) return
        surface.roundRect(dockRect, density.dp(30f), 0x2BFFFFFF)
        surface.strokeRoundRect(dockRect, density.dp(30f), density.dp(1f), 0x24FFFFFF)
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
        surface.roundRect(rect, density.dp(18f), 0xE614161C.toInt())
        surface.strokeRoundRect(rect, density.dp(18f), density.dp(1f), Colors.withAlpha(theme.accent, 0.45f))
        surface.text(
            "Нет доступа к иконкам и обоям",
            rect.left + density.dp(16f),
            rect.top + density.dp(24f),
            density.sp(12.5f),
            theme.textPrimary,
            bold = true,
        )
        surface.text(
            "Нажмите, чтобы разрешить",
            rect.left + density.dp(16f),
            rect.top + density.dp(42f),
            density.sp(11f),
            theme.textSecondary,
        )
    }

    private fun drawEmptyState(surface: Surface, width: Float, height: Float) {
        val centerY = height * 0.45f
        surface.textCentered(
            "Иконок нет",
            width / 2f,
            centerY,
            density.sp(17f),
            theme.textPrimary,
            bold = true,
        )
        surface.textCentered(
            "HyperionOS/App_Icon/<тема>/",
            width / 2f,
            centerY + density.dp(24f),
            density.sp(11.5f),
            theme.textSecondary,
        )
        surface.textCentered(
            "положи PNG — появятся приложения",
            width / 2f,
            centerY + density.dp(42f),
            density.sp(11.5f),
            theme.textSecondary,
        )
    }

    // --- Раскладка ------------------------------------------------------

    private fun layoutAll(width: Int, height: Int) {
        layoutPages(width)
        layoutDock(width, height)
        val dockTop = height - density.dp(62f) - density.dp(88f)
        permissionRect.set(
            density.dp(18f),
            dockTop - density.dp(72f),
            width - density.dp(18f),
            dockTop - density.dp(16f),
        )
    }

    private fun layoutPages(width: Int) {
        val side = density.dp(8f)
        val top = density.dp(64f)
        val rowHeight = density.dp(96f)
        val iconSize = density.dp(58f)
        val cellWidth = (width - side * 2f) / 4f
        val installed = Apps.installed()

        pages.clear()
        installed.chunked(PAGE_CAPACITY).forEach { chunk ->
            val targets = ArrayList<Target>(chunk.size)
            for ((index, app) in chunk.withIndex()) {
                val column = index % 4
                val row = index / 4
                val cellLeft = side + column * cellWidth
                val cellTop = top + row * rowHeight
                val iconLeft = cellLeft + (cellWidth - iconSize) / 2f
                targets.add(
                    Target(
                        app,
                        RectF(cellLeft, cellTop, cellLeft + cellWidth, cellTop + density.dp(88f)),
                        RectF(
                            iconLeft,
                            cellTop + density.dp(3f),
                            iconLeft + iconSize,
                            cellTop + density.dp(3f) + iconSize,
                        ),
                    ),
                )
            }
            pages.add(targets)
        }
        if (pager.value > (pages.size - 1).coerceAtLeast(0).toFloat()) {
            pager.snap((pages.size - 1).coerceAtLeast(0).toFloat())
        }
    }

    private fun layoutDock(width: Int, height: Int) {
        dockTargets.clear()
        val top = height - density.dp(62f) - density.dp(88f)
        dockRect.set(density.dp(20f), top, width - density.dp(20f), top + density.dp(88f))

        val installed = Apps.installed().take(Apps.DOCK_SIZE)
        if (installed.isEmpty()) return

        val cellWidth = dockRect.width() / installed.size
        val iconSize = density.dp(46f)
        for ((index, app) in installed.withIndex()) {
            val cellLeft = dockRect.left + cellWidth * index
            val iconLeft = cellLeft + (cellWidth - iconSize) / 2f
            dockTargets.add(
                Target(
                    app,
                    RectF(cellLeft, dockRect.top, cellLeft + cellWidth, dockRect.bottom),
                    RectF(
                        iconLeft,
                        dockRect.top + density.dp(9f),
                        iconLeft + iconSize,
                        dockRect.top + density.dp(9f) + iconSize,
                    ),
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
                    if (!draggingPage && pages.size > 1 && abs(dx) > density.dp(8f) && abs(dx) > abs(dy)) {
                        draggingPage = true
                        pagerStart = pager.value
                    }
                    if (draggingPage) {
                        pager.snap(rubber(pagerStart - dx / width, (pages.size - 1).toFloat()))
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
                    if (drawerDrag > 0.25f || vy < -700f || !moved) {
                        openDrawer(if (!moved) 0f else drawerDrag)
                    }
                    drawerMode = false
                    drawerDrag = 0f
                } else if (draggingPage) {
                    val maxPage = (pages.size - 1).coerceAtLeast(0).toFloat()
                    val target = when {
                        vx < -450f -> pager.value + 0.9f
                        vx > 450f -> pager.value - 0.9f
                        else -> pager.value.roundToInt().toFloat()
                    }.coerceIn(0f, maxPage)
                    pager.to(target, 340f, 34f)
                    draggingPage = false
                } else if (pendingTap != null) {
                    openApp(pendingTap!!)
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
        if (pages.isEmpty()) return null
        val page = pager.value.roundToInt().coerceIn(0, pages.size - 1)
        if (abs(pager.value - page) > 0.08f) return null
        val localX = x + (pager.value - page) * width
        return pages[page].firstOrNull { it.cell.contains(localX, y) }
    }

    private fun rubber(value: Float, max: Float): Float = when {
        value < 0f -> value * 0.32f
        value > max -> max + (value - max) * 0.32f
        else -> value
    }

    private fun openApp(target: Target) {
        // Передаём место иконки: приложение «вырастает» именно из него.
        host.push(AppScene(target.app, RectF(target.icon)))
    }

    private fun openDrawer(progress: Float) {
        host.push(AppDrawerScene(progress.coerceIn(0f, 1f)))
    }

    private companion object {
        const val PAGE_CAPACITY = 12
    }
}
