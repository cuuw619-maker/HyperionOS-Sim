package com.narezany.hyperion.engine

import android.graphics.Color

/**
 * Дизайн-токены симуляции. Сцены не хардкодят цвета напрямую, а берут их отсюда,
 * поэтому тему можно поменять в одном месте.
 */
class Theme(
    val backdrop: Int = 0xFF08090C.toInt(),
    val surface: Int = 0xFF101218.toInt(),
    val surfaceElevated: Int = 0xF213161D.toInt(),
    val surfaceSoft: Int = 0x2BFFFFFF,
    val stroke: Int = 0x2EFFFFFF,
    val textPrimary: Int = 0xFFF2F5FA.toInt(),
    val textSecondary: Int = 0xFFAEB6C2.toInt(),
    val accent: Int = 0xFF8AB4FF.toInt(),
    val onAccent: Int = 0xFF0B0F17.toInt(),
) {
    companion object {
        val dark = Theme()
    }
}

object Colors {

    fun withAlpha(color: Int, alpha: Float): Int {
        val value = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return Color.argb(value, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun mix(from: Int, to: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t).toInt(),
            (Color.red(from) + (Color.red(to) - Color.red(from)) * t).toInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * t).toInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).toInt(),
        )
    }
}
