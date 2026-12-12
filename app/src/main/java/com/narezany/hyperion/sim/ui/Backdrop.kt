package com.narezany.hyperion.sim.ui

import android.graphics.Bitmap
import android.graphics.RectF
import com.narezany.hyperion.engine.Surface

/**
 * Фон сцен: обои с телефона с обрезкой по центру,
 * а если картинки нет — глубокий градиент с цветными подсветками.
 */
object Backdrop {

    fun draw(surface: Surface, bitmap: Bitmap?, width: Float, height: Float) {
        if (bitmap != null) {
            surface.imageCover(bitmap, width, height)
            return
        }

        val rect = RectF(0f, 0f, width, height)
        surface.gradientRect(
            rect,
            0f, 0f, width * 0.3f, height,
            intArrayOf(0xFF24325C.toInt(), 0xFF1A1836.toInt(), 0xFF07080D.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
        )
        surface.radialRect(
            rect,
            width * 0.85f, height * 0.16f, width * 0.8f,
            0x66E2559B.toInt(), 0x00E2559B,
        )
        surface.radialRect(
            rect,
            width * 0.05f, height * 0.72f, width * 0.75f,
            0x553B82F6.toInt(), 0x003B82F6,
        )
    }

    /** Затемнение от верхнего края вниз. */
    fun topShade(surface: Surface, width: Float, height: Float) {
        val rect = RectF(0f, 0f, width, height)
        surface.gradientRect(rect, 0f, 0f, 0f, height, intArrayOf(0x70000000, 0x00000000))
    }

    /** Затемнение от нижнего края вверх. */
    fun bottomShade(surface: Surface, width: Float, screenHeight: Float, height: Float) {
        val top = screenHeight - height
        val rect = RectF(0f, top, width, screenHeight)
        surface.gradientRect(rect, 0f, top, 0f, screenHeight, intArrayOf(0x00000000, 0x5C000000))
    }
}
