package com.narezany.hyperion.engine

import android.graphics.Bitmap
import android.graphics.RectF
import kotlin.math.min

/**
 * Рисует иконку приложения: картинку из ресурсов или цветную заглушку с буквой.
 * Форма — «скруглённый квадрат», как в современных мобильных ОС.
 */
class IconPainter(private val density: Density) {

    /** @param rect квадрат под иконку; подпись сцена рисует сама. */
    fun paint(
        surface: Surface,
        rect: RectF,
        label: String,
        bitmap: Bitmap?,
        colorTop: Int,
        colorBottom: Int,
    ) {
        val radius = min(rect.width(), rect.height()) * 0.26f

        if (bitmap != null) {
            surface.imageInRect(bitmap, rect, radius)
        } else {
            surface.clipRound(rect, radius) {
                surface.verticalGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(colorTop, colorBottom),
                )
                surface.textCentered(
                    label.take(1).uppercase(),
                    rect.centerX(),
                    rect.centerY(),
                    rect.height() * 0.44f,
                    0xFFFFFFFF.toInt(),
                    bold = true,
                    shadow = 0x55000000,
                )
            }
        }

        surface.strokeRoundRect(rect, radius, density.dp(0.7f), 0x33FFFFFF)
    }
}
