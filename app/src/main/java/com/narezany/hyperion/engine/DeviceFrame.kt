package com.narezany.hyperion.engine

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

/**
 * Корпус телефона: металлическая рамка, кнопки, фронтальная камера.
 * Содержимое (обычно [SceneHost]) обрезается по форме экрана.
 */
class DeviceFrame @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val density = Density(
        resources.displayMetrics.density,
        resources.displayMetrics.density * resources.configuration.fontScale,
    )
    private val bezel = density.dpInt(10f)
    private val outerRadius = density.dp(52f)
    private val screenRadius = density.dp(40f)

    private val surface = Surface(density)
    private val bodyPath = Path()
    private val screenPath = Path()
    private val screenRect = RectF()
    private val bodyGradient: Shader
        get() = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF3C4148.toInt(), 0xFF15171B.toInt(), 0xFF2C3037.toInt(), 0xFF0A0B0D.toInt()),
            floatArrayOf(0f, 0.42f, 0.74f, 1f),
            Shader.TileMode.CLAMP,
        )

    init {
        setPadding(bezel, bezel, bezel, bezel)
        clipChildren = true
        clipToPadding = false
        elevation = density.dp(16f)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, outerRadius)
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availableWidth = MeasureSpec.getSize(widthMeasureSpec)
        val availableHeight = MeasureSpec.getSize(heightMeasureSpec)

        var width = availableWidth.toFloat()
        var height = width / ASPECT
        if (height > availableHeight && availableHeight > 0) {
            height = availableHeight.toFloat()
            width = height * ASPECT
        }

        super.onMeasure(
            MeasureSpec.makeMeasureSpec(width.toInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height.toInt().coerceAtLeast(1), MeasureSpec.EXACTLY),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bodyPath.reset()
        bodyPath.addRoundRect(
            RectF(0f, 0f, w.toFloat(), h.toFloat()),
            outerRadius, outerRadius, Path.Direction.CW,
        )
        screenRect.set(
            paddingLeft.toFloat(),
            paddingTop.toFloat(),
            (w - paddingRight).toFloat(),
            (h - paddingBottom).toFloat(),
        )
        screenPath.reset()
        screenPath.addRoundRect(screenRect, screenRadius, screenRadius, Path.Direction.CW)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        surface.begin(canvas)

        surface.drawPath(bodyPath, bodyGradient)
        surface.strokePath(bodyPath, density.dp(1.1f), 0x3DFFFFFF)
        drawSideButtons(surface)
        surface.drawPath(screenPath, 0xFF000000.toInt())
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        val save = canvas.save()
        canvas.clipPath(screenPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)

        surface.begin(canvas)
        surface.strokePath(screenPath, density.dp(0.8f), 0x1FFFFFFF)
        drawFrontCamera(surface)
    }

    private fun drawSideButtons(surface: Surface) {
        val h = height.toFloat()
        val buttonWidth = density.dp(2.6f)
        val radius = buttonWidth / 2f
        val buttonColor = 0xFF101215.toInt()

        // Громкость слева.
        surface.roundRect(0f, h * 0.165f, buttonWidth, h * 0.235f, radius, buttonColor)
        surface.roundRect(0f, h * 0.25f, buttonWidth, h * 0.325f, radius, buttonColor)
        // Питание справа.
        surface.roundRect(
            width - buttonWidth, h * 0.205f,
            width.toFloat(), h * 0.295f, radius, buttonColor,
        )
    }

    private fun drawFrontCamera(surface: Surface) {
        val cx = width / 2f
        val cy = paddingTop + density.dp(21f)
        val radius = density.dp(4.8f)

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

    private companion object {
        const val ASPECT = 9f / 19.5f
    }
}
