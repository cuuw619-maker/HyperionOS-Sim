package com.hyperionos.sim.ui

import android.graphics.Path
import android.graphics.RectF
import com.hyperionos.engine.Surface
import kotlin.math.cos
import kotlin.math.sin

/**
 * Векторные иконки движка: те же пути, что были бы в SVG, только сразу
 * на Canvas. Один Path на всё приложение, поэтому кадр не создаёт мусора.
 *
 * Все иконки рисуются в сетке 24×24 и масштабируются в нужный размер.
 */
object Glyphs {

    private val path = Path()
    private val arcRect = RectF()

    fun draw(
        surface: Surface,
        name: String,
        cx: Float,
        cy: Float,
        size: Float,
        color: Int,
    ) {
        val scale = size / 24f
        val canvas = surface.raw
        val save = canvas.save()
        canvas.translate(cx - size / 2f, cy - size / 2f)
        canvas.scale(scale, scale)
        path.reset()

        when (name) {
            "wifi" -> {
                path.moveTo(3.2f, 8.6f)
                path.quadTo(12f, 1.4f, 20.8f, 8.6f)
                path.moveTo(6.2f, 12.1f)
                path.quadTo(12f, 6.9f, 17.8f, 12.1f)
                path.moveTo(9.2f, 15.5f)
                path.quadTo(12f, 12.9f, 14.8f, 15.5f)
                surface.strokePath(path, 1.8f, color)
                // Точка — в сеточных координатах: холст уже сдвинут и масштабирован.
                surface.circle(12f, 18.7f, 1.5f, color)
            }
            "bluetooth" -> {
                path.moveTo(12f, 2.4f)
                path.lineTo(12f, 21.6f)
                path.lineTo(18.2f, 16.4f)
                path.lineTo(5.8f, 7.6f)
                path.moveTo(12f, 2.4f)
                path.lineTo(18.2f, 7.6f)
                path.lineTo(5.8f, 16.4f)
                surface.strokePath(path, 1.8f, color)
            }
            "cellular" -> {
                path.addRect(3f, 16f, 6.2f, 21f, Path.Direction.CW)
                path.addRect(8.4f, 12f, 11.6f, 21f, Path.Direction.CW)
                path.addRect(13.8f, 8f, 17f, 21f, Path.Direction.CW)
                path.addRect(19.2f, 3.5f, 22.4f, 21f, Path.Direction.CW)
                surface.drawPath(path, color)
            }
            "display" -> {
                path.addRoundRect(RectF(3f, 4f, 21f, 16.5f), 2.6f, 2.6f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(9f, 20.5f)
                path.lineTo(15f, 20.5f)
                surface.strokePath(path, 1.7f, color)
            }
            "volume" -> {
                path.moveTo(3.6f, 9f)
                path.lineTo(7.6f, 9f)
                path.lineTo(12.6f, 4.2f)
                path.lineTo(12.6f, 19.8f)
                path.lineTo(7.6f, 15f)
                path.lineTo(3.6f, 15f)
                path.close()
                surface.drawPath(path, color)
                path.reset()
                path.moveTo(15.6f, 8.4f)
                path.quadTo(18.4f, 12f, 15.6f, 15.6f)
                path.moveTo(18.2f, 5.4f)
                path.quadTo(23f, 12f, 18.2f, 18.6f)
                surface.strokePath(path, 1.6f, color)
            }
            "battery" -> {
                path.addRoundRect(RectF(2.6f, 7f, 18.4f, 17f), 2.4f, 2.4f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.addRoundRect(RectF(19.6f, 10.2f, 21.6f, 13.8f), 0.9f, 0.9f, Path.Direction.CW)
                path.addRect(5f, 9.2f, 14.5f, 14.8f, Path.Direction.CW)
                surface.drawPath(path, color)
            }
            "info" -> {
                path.addCircle(12f, 12f, 8.8f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                surface.circle(12f, 7.6f, 1.15f, color)
                path.reset()
                path.moveTo(12f, 10.8f)
                path.lineTo(12f, 16.8f)
                surface.strokePath(path, 1.7f, color)
            }
            "chat" -> {
                path.addRoundRect(RectF(3f, 4f, 21f, 16.4f), 4f, 4f, Path.Direction.CW)
                path.moveTo(7f, 16.4f)
                path.lineTo(7f, 20.6f)
                path.lineTo(11.6f, 16.4f)
                surface.strokePath(path, 1.7f, color)
            }
            "folder" -> {
                path.moveTo(3f, 7.2f)
                path.lineTo(3f, 19f)
                path.lineTo(21f, 19f)
                path.lineTo(21f, 8.4f)
                path.lineTo(11.4f, 8.4f)
                path.lineTo(9.2f, 5.6f)
                path.lineTo(4.2f, 5.6f)
                path.quadTo(3f, 5.6f, 3f, 7.2f)
                path.close()
                surface.strokePath(path, 1.7f, color)
            }
            "music" -> {
                path.addCircle(8f, 17.2f, 3.1f, Path.Direction.CW)
                path.addCircle(18.4f, 15.4f, 2.7f, Path.Direction.CW)
                surface.drawPath(path, color)
                path.reset()
                path.moveTo(11.1f, 17.2f)
                path.lineTo(11.1f, 5.2f)
                path.lineTo(21.1f, 3.4f)
                path.lineTo(21.1f, 15.4f)
                path.moveTo(11.1f, 8.2f)
                path.lineTo(21.1f, 6.4f)
                surface.strokePath(path, 1.7f, color)
            }
            "photo" -> {
                path.addRoundRect(RectF(3f, 4.2f, 21f, 19.8f), 3f, 3f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                surface.circle(8.4f, 8.8f, 1.7f, color)
                path.reset()
                path.moveTo(4.4f, 17.2f)
                path.lineTo(9.4f, 12f)
                path.lineTo(13.2f, 16f)
                path.lineTo(16f, 13.2f)
                path.lineTo(19.8f, 17.4f)
                surface.strokePath(path, 1.7f, color)
            }
            "calendar" -> {
                path.addRoundRect(RectF(3f, 5f, 21f, 20.6f), 3f, 3f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(3.6f, 9.6f)
                path.lineTo(20.4f, 9.6f)
                path.moveTo(7.4f, 3.2f)
                path.lineTo(7.4f, 6.6f)
                path.moveTo(16.6f, 3.2f)
                path.lineTo(16.6f, 6.6f)
                surface.strokePath(path, 1.7f, color)
                surface.circle(7.6f, 14.2f, 1.1f, color)
                surface.circle(12f, 14.2f, 1.1f, color)
                surface.circle(16.4f, 14.2f, 1.1f, color)
            }
            "compass" -> {
                path.addCircle(12f, 12f, 9f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(12f, 4.4f)
                path.lineTo(15.4f, 15.4f)
                path.lineTo(12f, 13f)
                path.lineTo(8.6f, 15.4f)
                path.close()
                surface.drawPath(path, color)
            }
            "clock" -> {
                path.addCircle(12f, 12f, 8.8f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(12f, 6.6f)
                path.lineTo(12f, 12.2f)
                path.lineTo(16.2f, 14.6f)
                surface.strokePath(path, 1.8f, color)
            }
            "calculator" -> {
                path.addRoundRect(RectF(4.6f, 2.4f, 19.4f, 21.6f), 2.6f, 2.6f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.addRect(7f, 5f, 17f, 7.6f, Path.Direction.CW)
                surface.drawPath(path, color)
                path.reset()
                path.addCircle(8.4f, 11.4f, 1.05f, Path.Direction.CW)
                path.addCircle(12f, 11.4f, 1.05f, Path.Direction.CW)
                path.addCircle(15.6f, 11.4f, 1.05f, Path.Direction.CW)
                path.addCircle(8.4f, 15f, 1.05f, Path.Direction.CW)
                path.addCircle(12f, 15f, 1.05f, Path.Direction.CW)
                path.addCircle(15.6f, 15f, 1.05f, Path.Direction.CW)
                path.addCircle(8.4f, 18.6f, 1.05f, Path.Direction.CW)
                path.addCircle(12f, 18.6f, 1.05f, Path.Direction.CW)
                path.addCircle(15.6f, 18.6f, 1.05f, Path.Direction.CW)
                surface.drawPath(path, color)
            }
            "phone" -> {
                path.moveTo(7.2f, 3.4f)
                path.quadTo(5.4f, 3.4f, 4.4f, 5.2f)
                path.quadTo(2.6f, 11.4f, 8.2f, 16.6f)
                path.quadTo(13.4f, 22f, 19.6f, 20.2f)
                path.quadTo(21.4f, 19.6f, 21.4f, 17.6f)
                path.lineTo(21.4f, 15.6f)
                path.lineTo(16.4f, 13.6f)
                path.lineTo(14.4f, 16f)
                path.quadTo(10.2f, 13.6f, 8.4f, 9.8f)
                path.lineTo(11f, 7.8f)
                path.lineTo(9.4f, 3.4f)
                path.close()
                surface.strokePath(path, 1.7f, color)
            }
            "tune" -> {
                path.moveTo(3.5f, 7f)
                path.lineTo(20.5f, 7f)
                path.moveTo(3.5f, 12f)
                path.lineTo(20.5f, 12f)
                path.moveTo(3.5f, 17f)
                path.lineTo(20.5f, 17f)
                surface.strokePath(path, 1.6f, color)
                surface.circle(13.6f, 7f, 2.2f, color)
                surface.circle(7.6f, 12f, 2.2f, color)
                surface.circle(16.4f, 17f, 2.2f, color)
            }
            "refresh" -> {
                arcRect.set(4.5f, 4.5f, 19.5f, 19.5f)
                path.addArc(arcRect, 35f, 285f)
                surface.strokePath(path, 1.8f, color)
                path.reset()
                path.moveTo(19.4f, 3f)
                path.lineTo(20.6f, 8.4f)
                path.lineTo(15.2f, 7.4f)
                path.close()
                surface.drawPath(path, color)
            }
            "close" -> {
                path.moveTo(6f, 6f)
                path.lineTo(18f, 18f)
                path.moveTo(18f, 6f)
                path.lineTo(6f, 18f)
                surface.strokePath(path, 1.8f, color)
            }
            "chip" -> {
                path.addRoundRect(RectF(6f, 6f, 18f, 18f), 2f, 2f, Path.Direction.CW)
                path.addRoundRect(RectF(9.5f, 9.5f, 14.5f, 14.5f), 1.2f, 1.2f, Path.Direction.CW)
                surface.strokePath(path, 1.6f, color)
                path.reset()
                for (i in 0..3) {
                    val p = 8f + i * 2.7f
                    path.moveTo(p, 2.8f); path.lineTo(p, 6f)
                    path.moveTo(p, 18f); path.lineTo(p, 21.2f)
                    path.moveTo(2.8f, p); path.lineTo(6f, p)
                    path.moveTo(18f, p); path.lineTo(21.2f, p)
                }
                surface.strokePath(path, 1.3f, color)
            }
            "memory" -> {
                path.moveTo(4f, 4f)
                path.lineTo(14f, 4f)
                path.lineTo(20f, 10f)
                path.lineTo(20f, 20f)
                path.lineTo(4f, 20f)
                path.close()
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.addRect(15f, 7f, 17f, 12f, Path.Direction.CW)
                surface.drawPath(path, color)
            }
            "download" -> {
                path.moveTo(12f, 3.4f)
                path.lineTo(12f, 14.6f)
                path.moveTo(7.4f, 10.4f)
                path.lineTo(12f, 15f)
                path.lineTo(16.6f, 10.4f)
                path.moveTo(4.4f, 16f)
                path.lineTo(4.4f, 20f)
                path.lineTo(19.6f, 20f)
                path.lineTo(19.6f, 16f)
                surface.strokePath(path, 1.7f, color)
            }
            "text" -> {
                path.moveTo(6f, 2.8f)
                path.lineTo(14.4f, 2.8f)
                path.lineTo(19f, 7.4f)
                path.lineTo(19f, 21.2f)
                path.lineTo(6f, 21.2f)
                path.close()
                surface.strokePath(path, 1.6f, color)
                path.reset()
                path.moveTo(8.8f, 11f)
                path.lineTo(16.2f, 11f)
                path.moveTo(8.8f, 14.4f)
                path.lineTo(16.2f, 14.4f)
                path.moveTo(8.8f, 17.8f)
                path.lineTo(13.4f, 17.8f)
                surface.strokePath(path, 1.4f, color)
            }
            "settings" -> {
                path.addCircle(12f, 12f, 3.1f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    val x1 = 12 + cos(a).toFloat() * 5.2f
                    val y1 = 12 + sin(a).toFloat() * 5.2f
                    val x2 = 12 + cos(a).toFloat() * 8.4f
                    val y2 = 12 + sin(a).toFloat() * 8.4f
                    path.moveTo(x1, y1)
                    path.lineTo(x2, y2)
                }
                surface.strokePath(path, 1.7f, color)
            }
            "search" -> {
                path.addCircle(10.6f, 10.6f, 6.4f, Path.Direction.CW)
                surface.strokePath(path, 1.8f, color)
                path.reset()
                path.moveTo(15.2f, 15.2f)
                path.lineTo(20.6f, 20.6f)
                surface.strokePath(path, 1.9f, color)
            }
            "send" -> {
                path.moveTo(3f, 11f)
                path.lineTo(21f, 3.4f)
                path.lineTo(13.6f, 21f)
                path.lineTo(11f, 13.4f)
                path.close()
                surface.drawPath(path, color)
            }
            "device" -> {
                path.addRoundRect(RectF(6.5f, 2.4f, 17.5f, 21.6f), 2.6f, 2.6f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(10.4f, 18.4f)
                path.lineTo(13.6f, 18.4f)
                surface.strokePath(path, 1.4f, color)
            }
            "mic" -> {
                path.addRoundRect(RectF(9.3f, 2.8f, 14.7f, 13.5f), 2.7f, 2.7f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(5.6f, 10.8f)
                path.quadTo(5.6f, 17.5f, 12f, 17.5f)
                path.quadTo(18.4f, 17.5f, 18.4f, 10.8f)
                path.moveTo(12f, 17.5f)
                path.lineTo(12f, 21f)
                path.moveTo(8.8f, 21f)
                path.lineTo(15.2f, 21f)
                surface.strokePath(path, 1.6f, color)
            }
            "speaker" -> {
                path.addRoundRect(RectF(3.2f, 8.2f, 9.5f, 15.8f), 1.2f, 1.2f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(13f, 9.8f)
                path.quadTo(15.2f, 12f, 13f, 14.2f)
                path.moveTo(15.6f, 7.4f)
                path.quadTo(19.6f, 12f, 15.6f, 16.6f)
                surface.strokePath(path, 1.6f, color)
            }
            "erase" -> {
                path.moveTo(9f, 4.8f)
                path.lineTo(20.4f, 4.8f)
                path.lineTo(20.4f, 19.2f)
                path.lineTo(9f, 19.2f)
                path.lineTo(3.6f, 12f)
                path.close()
                surface.strokePath(path, 1.6f, color)
                path.reset()
                path.moveTo(10.8f, 9.2f)
                path.lineTo(16.4f, 14.8f)
                path.moveTo(16.4f, 9.2f)
                path.lineTo(10.8f, 14.8f)
                surface.strokePath(path, 1.5f, color)
            }
            "album" -> {
                path.addRoundRect(RectF(3f, 4.2f, 21f, 19.8f), 3f, 3f, Path.Direction.CW)
                surface.strokePath(path, 1.7f, color)
                path.reset()
                path.moveTo(3.6f, 16.8f)
                path.lineTo(8.8f, 11.4f)
                path.lineTo(12.6f, 15.2f)
                path.lineTo(15.4f, 12.4f)
                path.lineTo(20.4f, 17.2f)
                surface.strokePath(path, 1.7f, color)
            }
        }
        canvas.restoreToCount(save)
    }
}
