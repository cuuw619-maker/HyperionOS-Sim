package com.hyperionos.engine

import android.view.MotionEvent
import kotlin.math.abs

/**
 * Жест «назад» от левого или правого края экрана.
 *
 * Касание у края сразу не захватывается: жест становится активным только
 * после того, как палец заметно ушёл от края преимущественно по горизонтали.
 * Поэтому обычное касание у края (кнопка, строка настроек) не крадётся,
 * а настоящий свайп назад всё равно распознаётся.
 */
class EdgeBackGesture(private val density: Density) {

    var progress: Float = 0f
        private set

    var isActive: Boolean = false
        private set

    var wasReleased: Boolean = false
        private set

    var startX: Float = 0f
        private set

    var startY: Float = 0f
        private set

    var fromLeft: Boolean = true
        private set

    private var armed = false

    fun onTouch(event: MotionEvent, viewWidth: Int): Boolean {
        wasReleased = false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val edge = density.dp(24f)
                if (event.x <= edge || event.x >= viewWidth - edge) {
                    fromLeft = event.x <= edge
                    startX = event.x
                    startY = event.y
                    progress = 0f
                    isActive = false
                    armed = true
                }
                // Не захватываем касание на DOWN: сцена может начать тап
                // или обычное перетаскивание, жест активируется по MOVE.
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!armed && !isActive) return false
                val dx = if (fromLeft) event.x - startX else startX - event.x
                if (!isActive) {
                    val dy = event.y - startY
                    if (dx <= density.dp(18f) || abs(dx) <= abs(dy) * 1.15f) return false
                    isActive = true
                }
                progress = (dx / (viewWidth * 0.45f)).coerceIn(0f, 1f)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                armed = false
                if (isActive) {
                    isActive = false
                    wasReleased = true
                    return true
                }
            }
        }
        return false
    }

    fun reset() {
        armed = false
        isActive = false
        wasReleased = false
        progress = 0f
    }
}
