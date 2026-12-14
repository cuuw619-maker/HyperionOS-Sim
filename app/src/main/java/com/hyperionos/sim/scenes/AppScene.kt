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

    /**
     * Сдвиг окна за пальцем в пикселях. Это отдельная пружина, а не
     * «мгновенная» координата: окно тянется за рукой с маленькой живой
     * задержкой, поэтому движение не выглядит прибитым гвоздями.
     */
    private val shift = Spring(0f)

    private lateinit var statusBar: StatusBar
    private lateinit var edgeBack: EdgeBackGesture

    private var iconBitmap: Bitmap? = null
    private var closing = false
    private var popped = false
    private var buttonPressed = false

    private var grabbing = false
    private var grabStartY = 0f
    private var grabStartTop = 0f
    private var grabStartShift = 0f
    private var grabOnBar = false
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

    /** Пока приложение открыто и окно закрывает экран, стол под ним не рисуется. */
    override val isOpaque: Boolean
        get() = progress.value >= 0.999f && !closing && !grabbing && abs(shift.value) < 0.5f

    override fun onAttach() {
        statusBar = StatusBar(density)
        edgeBack = EdgeBackGesture(density)
        // Окно уже стоит на 1, если его создали без исходной иконки.
        progress.snap(if (hasOrigin) 0f else 1f)
        progress.to(1f, 300f, 33f)
        shift.snap(0f)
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
        // Сдвиг живёт своей пружиной: пока тянут — догоняет палец, после
        // отпускания — возвращается на место с той скоростью, с которой
        // двигалась рука, поэтому движение не обрывается в точке.
        if (shift.update(dt)) requestFrame()
        if (closing && progress.isSettled() && !popped && abs(shift.value) < 0.6f) {
            popped = true
            host.pop(this)
        }
    }

    // --- Геометрия -------------------------------------------------------

    /**
     * Куда сейчас растянуто окно: от иконки до всего экрана.
     *
     * [shift] — сдвиг всей карточки за пальцем: окно не только растёт
     * из иконки, но и едет вместе с рукой, поэтому при перетаскивании
     * оно не «прыгает в точку», а именно следует.
     */
    private fun computeWindow(t: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val dy = shift.value
        windowRect.set(
            lerp(originRect.left, 0f, t),
            lerp(originRect.top, 0f, t) + dy,
            lerp(originRect.right, w, t),
            lerp(originRect.bottom, h, t) + dy,
        )
    }

    private fun windowProgress(): Float = progress.value.coerceIn(0f, 1f)

    private fun windowCorner(t: Float): Float = originRect.width() * 0.26f * (1f - t)

    // --- Рисование -------------------------------------------------------

    override fun draw(surface: Surface) {
        val t = Ease.smooth(windowProgress())
        computeWindow(t)

        if (windowRect.width() < 1f || windowRect.height() < 1f) return
        val corner = windowCorner(t)
        val icon = iconBitmap
        val ui = Ease.smooth(((t - 0.16f) / 0.5f).coerceIn(0f, 1f))

        // Раскрытие — не растянутая иконка, а цветная поверхность, которая
        // выезжает из её краёв: цвета берутся у самого приложения, поэтому
        // окно «расцветает» из иконки, а сама иконка остаётся чёткой.
        if (ui < 0.999f) {
            surface.clipRound(windowRect, corner) {
                surface.gradientRect(
                    windowRect,
                    windowRect.left, windowRect.top,
                    windowRect.right, windowRect.bottom,
                    intArrayOf(app.colorTop, app.colorBottom),
                )
                // Мягкий блик сверху — как подсветка у системных окон.
                surface.gradientRect(
                    windowRect,
                    windowRect.left, windowRect.top,
                    windowRect.right, windowRect.top + windowRect.height() * 0.55f,
                    intArrayOf(0x26FFFFFF, 0x00FFFFFF),
                )
            }
        }

        // Сама иконка не растягивается: она стоит на своём месте и
        // растворяется в раскрывающейся поверхности.
        if (icon != null && ui < 0.999f) {
            val fade = (1f - t / 0.42f).coerceIn(0f, 1f)
            if (fade > 0.01f) {
                val grow = 1f + 0.18f * (1f - fade)
                val halfW = originRect.width() / 2f * grow
                val halfH = originRect.height() / 2f * grow
                val cx = originRect.centerX()
                val cy = originRect.centerY() + shift.value * 0.6f
                val iconRect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                surface.layerAlpha(iconRect, (255f * fade * (1f - ui * 0.6f)).toInt()) {
                    surface.imageInRect(icon, iconRect, originRect.width() * 0.26f * grow)
                }
            }
        }

        // Интерфейс проявляется поверх раскрывшейся поверхности и уходит
        // раньше, чем окно схлопнется обратно в иконку.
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
                // Окно не «ставится в точку»: его цель — ровно дельта
                // пальца, а пружина догоняет её с живой задержкой. Поэтому
                // карточка следует за рукой, а не повторяет мою траекторию.
                val dragged = event.y - grabStartY
                val target = (grabStartShift + dragged)
                    .coerceIn(-grabStartTop, height.toFloat())
                shift.to(target, 900f, 62f)
                requestFrame()
                return true;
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
                    val dragged = event.y - grabStartY
                    val offset = shift.value
                    // Отпустили — решает и то, насколько далеко протянули,
                    // и скорость руки. Окно не телепортируется: сдвиг
                    // продолжается с этой скоростью и гаснет, а окно
                    // доезжает в иконку (или обратно в полный экран).
                    val closeIt = when {
                        cancel -> offset > density.dp(24f)
                        vy > 650f -> true
                        vy < -650f -> false
                        grabOnBar -> offset > density.dp(10f)
                        dragged > density.dp(120f) -> true
                        else -> offset > density.dp(56f)
                    }
                    closing = closeIt
                    popped = false
                    shift.to(0f, 460f, 44f)
                    if (closeIt) {
                        progress.to(0f, 330f, 34f)
                    } else {
                        progress.to(1f, 320f, 34f)
                    }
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

    private fun startGrab(event: MotionEvent, onBar: Boolean = false) {
        grabbing = true
        grabOnBar = onBar
        touchingContent = false
        computeWindow(Ease.smooth(windowProgress()))
        // На время касания окно перестаёт «доезжать»: оно просто висит
        // там, где его взяли, и дальше двигается только рукой.
        progress.stop()
        shift.stop()
        grabStartY = event.y
        grabStartTop = windowRect.top
        grabStartShift = shift.value
        closing = false
        popped = false
        velocity?.recycle()
        velocity = VelocityTracker.obtain().also { it.addMovement(event) }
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
