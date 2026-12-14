package com.hyperionos.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

/**
 * Корпус телефона.
 *
 * Рисуется сам, без картинки: металлическая рамка вокруг экрана, кнопки
 * на боках, скругления и камера. Толщина рамки — [bezel], поэтому корпус
 * видно всегда и на любом размере экрана.
 *
 * Содержимое (обычно [SceneHost]) лежит ровно в области экрана и обрезается
 * по её скруглению. Корпус один раз рисуется в битмап, поэтому в кадре это
 * один `drawBitmap`.
 */
class DeviceFrame @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = Density(
        resources.displayMetrics.density,
        resources.displayMetrics.density * resources.configuration.fontScale,
    )
    private val bezel = density.dp(13f)
    private val outerRadius = density.dp(52f)

    private val surface = Surface(density)
    private val bodyPath = Path()
    private val screenPath = Path()
    private val screenRect = RectF()
    private val bodyRect = RectF()
    private val screenOutline = Path()
    private val cameraPath = Path()

    private var chrome: Bitmap? = null
    private var chromeWidth = 0
    private var chromeHeight = 0

    init {
        // FrameLayout по умолчанию не вызывает onDraw: без флага корпус
        // вообще не рисовался бы и рамки было бы не видно.
        setWillNotDraw(false)
        clipChildren = true
        clipToPadding = false
        elevation = density.dp(24f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, outerRadius)
            }
        }
    }

    private fun aspect(): Float = 9f / 19.5f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
        val availableHeight = MeasureSpec.getSize(heightMeasureSpec)
        val ratio = aspect()

        var width = availableWidth.toFloat()
        var height = width / ratio
        if (height > availableHeight && availableHeight > 0) {
            height = availableHeight.toFloat()
            width = height * ratio
        }
        width = width.coerceAtLeast(1f)
        height = height.coerceAtLeast(1f)

        updateScreenRect(width, height)
        val child = getChildAt(0)
        if (child != null) {
            child.measure(
                MeasureSpec.makeMeasureSpec(screenRect.width().toInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(screenRect.height().toInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(width.toInt(), height.toInt())
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val child = getChildAt(0) ?: return
        child.layout(
            screenRect.left.toInt(),
            screenRect.top.toInt(),
            screenRect.right.toInt(),
            screenRect.bottom.toInt(),
        )
    }

    /** Прямоугольник экрана в координатах вида: внутри рамки со всех сторон. */
    private fun updateScreenRect(width: Float, height: Float) {
        screenRect.set(bezel, bezel, width - bezel, height - bezel)
        buildScreenPath((screenRect.width() * 0.095f).coerceAtMost(density.dp(38f)))
    }

    private fun buildScreenPath(radius: Float) {
        val r = radius.coerceAtLeast(1f)
        screenPath.reset()
        screenPath.addRoundRect(screenRect, r, r, Path.Direction.CW)
        screenOutline.reset()
        screenOutline.addRoundRect(screenRect, r, r, Path.Direction.CW)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bodyRect.set(0f, 0f, w.toFloat(), h.toFloat())
        bodyPath.reset()
        bodyPath.addRoundRect(bodyRect, outerRadius, outerRadius, Path.Direction.CW)
        chrome = null
        updateScreenRect(w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        surface.begin(canvas)

        val cached = chrome
        if (cached == null || chromeWidth != width || chromeHeight != height) {
            val built = buildChrome(width, height)
            chrome = built
            chromeWidth = width
            chromeHeight = height
            surface.bitmapAt(built, 0f, 0f)
        } else {
            surface.bitmapAt(cached, 0f, 0f)
        }
    }

    /**
     * Корпус без экрана: рамка, кнопки, камера, блик. Рисуется один раз
     * на размер — дальше это один битмап в кадре.
     */
    private fun buildChrome(w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val real = surface.raw
        surface.begin(canvas)

        val width = w.toFloat()
        val height = h.toFloat()

        // Металл корпуса: светлее фона, чтобы рамка читалась.
        surface.drawPath(
            bodyPath,
            LinearGradient(
                width * 0.15f, 0f, width * 0.85f, height,
                intArrayOf(
                    0xFF5A6068.toInt(),
                    0xFF2B3037.toInt(),
                    0xFF1A1E24.toInt(),
                    0xFF343A42.toInt(),
                    0xFF101317.toInt(),
                ),
                floatArrayOf(0f, 0.22f, 0.55f, 0.82f, 1f),
                Shader.TileMode.CLAMP,
            ),
        )

        // Блик по верхней кромке и тонкая светлая линия по контуру.
        surface.strokePath(bodyPath, density.dp(1.4f), 0x59FFFFFF)
        surface.strokePath(bodyPath, density.dp(5f), 0x0EFFFFFF)

        // Гнездо экрана: тёмная фаска под стеклом.
        val gasket = RectF(
            screenRect.left - density.dp(1.8f),
            screenRect.top - density.dp(1.8f),
            screenRect.right + density.dp(1.8f),
            screenRect.bottom + density.dp(1.8f),
        )
        surface.roundRect(
            gasket,
            screenRect.width() * 0.095f + density.dp(1.8f),
            0xFF07090C.toInt(),
        )
        // Светлая кромка по краю стекла: рамка читается и на тёмном фоне.
        surface.strokeRoundRect(
            gasket,
            screenRect.width() * 0.095f + density.dp(1.8f),
            density.dp(1.1f),
            0x33FFFFFF,
        )

        drawSideButtons(surface, width, height)

        // Тёмная подложка под содержимым, чтобы не просвечивало.
        surface.drawPath(screenOutline, 0xFF05060A.toInt())
        surface.strokePath(screenOutline, density.dp(1f), 0x33000000)

        surface.begin(real)
        return bitmap
    }

    override fun dispatchDraw(canvas: Canvas) {
        val save = canvas.save()
        canvas.clipPath(screenPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)

        surface.begin(canvas)
        surface.strokePath(screenPath, density.dp(0.9f), 0x22FFFFFF)
        drawFrontCamera(surface)
    }

    private fun drawSideButtons(surface: Surface, w: Float, h: Float) {
        val buttonWidth = density.dp(3.4f)
        val radius = buttonWidth / 2f
        val buttonColor = 0xFF3E444C.toInt()

        // Громкость слева, питание справа: выходят из-под корпуса.
        surface.roundRect(0f, h * 0.155f, buttonWidth, h * 0.235f, radius, buttonColor)
        surface.roundRect(0f, h * 0.248f, buttonWidth, h * 0.328f, radius, buttonColor)
        surface.roundRect(w - buttonWidth, h * 0.205f, w, h * 0.298f, radius, buttonColor)
    }

    private fun drawFrontCamera(surface: Surface) {
        val cx = screenRect.centerX()
        val cy = screenRect.top + density.dp(19f)
        if (cy > screenRect.bottom - density.dp(8f)) return
        val radius = density.dp(5.2f)

        surface.circle(cx, cy, radius + density.dp(0.9f), 0xFF05070A.toInt())
        surface.circleShader(
            cx, cy, radius * 0.92f,
            RadialGradient(
                cx - density.dp(1.4f), cy - density.dp(1.4f), radius,
                intArrayOf(0xFF2B3F5C.toInt(), 0xFF0A0F18.toInt(), 0xFF04060A.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            ),
        )
        cameraPath.reset()
        cameraPath.addCircle(cx, cy, radius, Path.Direction.CW)
        surface.strokePath(cameraPath, density.dp(0.7f), 0x30FFFFFF)
    }
}
