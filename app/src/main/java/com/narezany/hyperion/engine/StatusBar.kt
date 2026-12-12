package com.narezany.hyperion.engine

import android.graphics.Path
import android.graphics.RectF

/** Состояние статус-бара, которое ему передаёт приложение. */
data class StatusState(
    val time: String = "--:--",
    val batteryPercent: Int = 87,
    val charging: Boolean = false,
)

/**
 * Симулированный статус-бар: часы, сетка, Wi-Fi, батарея.
 */
class StatusBar(private val density: Density) {

    private val wifiArc = RectF()
    private val batteryRect = RectF()
    private val batteryFill = RectF()
    private val batteryCap = RectF()
    private val barsRect = RectF()
    private val bolt = Path()

    private val wifiRadii = floatArrayOf(density.dp(4f), density.dp(7.4f), density.dp(10.8f))
    private val barHeights = floatArrayOf(3.5f, 5.5f, 7.5f, 9.5f)

    fun draw(surface: Surface, width: Float, height: Float, state: StatusState) {
        val padding = density.dp(22f)
        val centerY = height / 2f
        val timeSize = density.sp(13.5f)

        surface.text(
            state.time,
            padding,
            centerY + timeSize * 0.36f,
            timeSize,
            0xFFFFFFFF.toInt(),
            bold = true,
            shadow = 0x66000000,
        )

        val batteryWidth = density.dp(23f)
        val batteryHeight = density.dp(11f)
        val batteryRight = width - padding
        val batteryLeft = batteryRight - batteryWidth
        val batteryTop = centerY - batteryHeight / 2f
        batteryRect.set(batteryLeft, batteryTop, batteryRight, batteryTop + batteryHeight)

        surface.strokeRoundRect(batteryRect, density.dp(3.4f), density.dp(1.4f), 0xFFFFFFFF.toInt())

        batteryCap.set(
            batteryRight + density.dp(1.1f),
            batteryTop + batteryHeight * 0.32f,
            batteryRight + density.dp(2.7f),
            batteryTop + batteryHeight * 0.68f,
        )
        surface.roundRect(batteryCap, density.dp(0.9f), 0xFFFFFFFF.toInt())

        val inset = density.dp(2f)
        val fillWidth = (batteryWidth - inset * 2f) * (state.batteryPercent / 100f)
        if (fillWidth > 0f) {
            batteryFill.set(
                batteryLeft + inset,
                batteryTop + inset,
                batteryLeft + inset + fillWidth,
                batteryTop + batteryHeight - inset,
            )
            val color = if (state.batteryPercent <= 15) 0xFFFF6B6B.toInt() else 0xFFFFFFFF.toInt()
            surface.roundRect(batteryFill, density.dp(1.6f), color)
        }

        if (state.charging) {
            drawBolt(surface, batteryRect.centerX(), batteryRect.centerY())
        }

        val wifiRadius = density.dp(10f)
        val wifiCenterX = batteryLeft - density.dp(8f) - wifiRadius
        val wifiBaseY = centerY + density.dp(4f)
        for (radius in wifiRadii) {
            wifiArc.set(wifiCenterX - radius, wifiBaseY - radius, wifiCenterX + radius, wifiBaseY + radius)
            surface.arc(wifiArc, 225f, 90f, density.dp(1.5f), 0xFFFFFFFF.toInt())
        }
        surface.circle(wifiCenterX, wifiBaseY, density.dp(1.5f), 0xFFFFFFFF.toInt())

        val barWidth = density.dp(2.6f)
        val barGap = density.dp(2.4f)
        val barsRight = wifiCenterX - density.dp(10.8f) - density.dp(7f)
        val barsBottom = centerY + density.dp(6.5f)
        val heights = barHeights
        var barLeft = barsRight - (barWidth * heights.size + barGap * (heights.size - 1))
        for (barHeight in heights) {
            barsRect.set(
                barLeft,
                barsBottom - density.dp(barHeight + 1f),
                barLeft + barWidth,
                barsBottom,
            )
            surface.roundRect(barsRect, barWidth / 2f, 0xFFFFFFFF.toInt())
            barLeft += barWidth + barGap
        }
    }

    private fun drawBolt(surface: Surface, cx: Float, cy: Float) {
        bolt.reset()
        bolt.moveTo(cx + density.dp(1.6f), cy - density.dp(3.6f))
        bolt.lineTo(cx - density.dp(2f), cy + density.dp(0.4f))
        bolt.lineTo(cx - density.dp(0.2f), cy + density.dp(0.4f))
        bolt.lineTo(cx - density.dp(1.6f), cy + density.dp(3.6f))
        bolt.lineTo(cx + density.dp(2f), cy - density.dp(0.6f))
        bolt.lineTo(cx + density.dp(0.2f), cy - density.dp(0.6f))
        bolt.close()
        surface.drawPath(bolt, 0xFF0B0F17.toInt())
    }
}
