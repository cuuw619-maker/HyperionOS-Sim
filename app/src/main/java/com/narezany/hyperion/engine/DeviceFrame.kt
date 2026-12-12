package com.narezany.hyperion.engine

import android.content.Context
import android.graphics.Bitmap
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
 * Умеет два режима:
 *  - готовая картинка из phoneFrame/ (тогда экран вырезается по её тёмной
 *    области, найденной [FrameGeometry]);
 *  - нарисованный корпус — металлическая рамка, кнопки, камера.
 *
 * Содержимое (обычно [SceneHost]) всегда лежит ровно в области экрана
 * и обрезается по её скруглению. Корпус рисуется один раз в битмап,
 * поэтому в кадре это один `drawBitmap`.
 */
class DeviceFrame @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = Density(
        resources.displayMetrics.density,
        resources.displayMetrics.density * resources.configuration.fontScale,
    )
    private val bezel = density.dp(11f)
    private val outerRadius = density.dp(54f)

    private val surface = Surface(density)
    private val bodyPath = Path()
    private val screenPath = Path()
    private val screenRect = RectF()
    private val bodyRect = RectF()
    private val screenOutline = Path()

    private var frameImage: Bitmap? = null
    private var screenRatios: RectF? = null
    private var chrome: Bitmap? = null
    private var chromeWidth = 0
    private var chromeHeight = 0

    private fun bodyGradient(w: Int, h: Int): Shader = LinearGradient(
        0f, 0f, w.toFloat(), h.toFloat(),
        intArrayOf(0xFF41464E.toInt(), 0xFF17191D.toInt(), 0xFF2E323A.toInt(), 0xFF0A0B0D.toInt()),
        floatArrayOf(0f, 0.42f, 0.74f, 1f),
        Shader.TileMode.CLAMP,
    )

    init {
        clipChildren = true
        clipToPadding = false
        elevation = density.dp(18f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, outerRadius)
            }
        }
    }

    /** Готовый корпус; null — рисовать корпус самим. [screen] — область экрана в долях картинки. */
    fun setFrameImage(bitmap: Bitmap?, screen: RectF? = null) {
        if (frameImage === bitmap && screenRatios == screen) return
        frameImage = bitmap
        screenRatios = if (screen == null) null else RectF(screen)
        chrome = null
        screenPath.reset()
        requestLayout()
        invalidate()
    }

    private fun aspect(): Float {
        val image = frameImage ?: return 9f / 19.5f
        if (image.width <= 0) return 9f / 19.5f
        return image.width.toFloat() / image.height
    }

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

    /**
     * Считает прямоугольник экрана в координатах вида. Для картинки — по её
     * тёмной области, для нарисованного корпуса — по толщине рамки.
     */
    private fun updateScreenRect(width: Float, height: Float) {
        val image = frameImage
        if (image != null) {
            val ratios = screenRatios ?: FrameGeometry.screenRect(image)
            if (ratios != null) {
                screenRect.set(
                    ratios.left * width,
                    ratios.top * height,
                    ratios.right * width,
                    ratios.bottom * height,
                )
                buildScreenPath(screenRect.width() * 0.085f)
                return
            }
        }
        screenRect.set(bezel, bezel, width - bezel, height - bezel)
        buildScreenPath(density.dp(40f))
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

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        surface.begin(canvas)

        val image = frameImage
        if (image != null) {
            // Картинка корпуса растягивается на весь вид и обрезается
            // по его скруглению — так её прозрачные углы не мешают.
            val save = canvas.save()
            canvas.clipPath(bodyPath)
            surface.bitmapInRect(image, bodyRect)
            canvas.restoreToCount(save)
            return
        }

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

    /** Корпус без экрана: рамка, кнопки, блик. Рисуется один раз на размер. */
    private fun buildChrome(w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val real = surface.raw
        surface.begin(canvas)


        surface.drawPath(bodyPath, bodyGradient(w, h))
        surface.strokePath(bodyPath, density.dp(1.2f), 0x3DFFFFFF)

        drawSideButtons(surface, w.toFloat(), h.toFloat())

        // Тёмная подложка экрана — чтобы под содержимым не просвечивало.
        surface.drawPath(screenOutline, 0xFF05060A.toInt())
        surface.strokePath(screenOutline, density.dp(0.9f), 0x26FFFFFF)

        surface.begin(real)
        return bitmap
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        val save = canvas.save()
        canvas.clipPath(screenPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)

        surface.begin(canvas)
        surface.strokePath(screenPath, density.dp(0.8f), 0x1FFFFFFF)
        // На картинке корпуса камера уже нарисована — свою не рисуем.
        if (frameImage == null) drawFrontCamera(surface)
    }

    private fun drawSideButtons(surface: Surface, w: Float, h: Float) {
        val buttonWidth = density.dp(2.8f)
        val radius = buttonWidth / 2f
        val buttonColor = 0xFF101215.toInt()

        // Громкость слева.
        surface.roundRect(0f, h * 0.165f, buttonWidth, h * 0.235f, radius, buttonColor)
        surface.roundRect(0f, h * 0.25f, buttonWidth, h * 0.325f, radius, buttonColor)
        // Питание справа.
        surface.roundRect(w - buttonWidth, h * 0.205f, w, h * 0.295f, radius, buttonColor)
    }

    private fun drawFrontCamera(surface: Surface) {
        val cx = screenRect.centerX()
        val cy = screenRect.top + density.dp(17f)
        if (cy > screenRect.bottom - density.dp(8f)) return
        val radius = density.dp(4.9f)

        surface.circle(cx, cy, radius, 0xFF05060A.toInt())
        surface.circleShader(
            cx, cy, radius * 0.62f,
            RadialGradient(
                cx - density.dp(1.2f), cy - density.dp(1.2f), radius * 0.9f,
                intArrayOf(0xFF203047.toInt(), 0xFF05070B.toInt()),
                null,
                Shader.TileMode.CLAMP,
            ),
        )
        surface.strokePath(
            Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) },
            density.dp(0.7f),
            0x26FFFFFF,
        )
    }

}
