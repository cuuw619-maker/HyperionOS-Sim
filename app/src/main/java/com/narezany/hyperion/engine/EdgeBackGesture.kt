package com.narezany.hyperion.engine

import android.view.MotionEvent

/**
 * Жест «назад» от левого или правого края экрана.
 * Сцена сама решает, что делать при завершении жеста.
 */
class EdgeBackGesture(private val density: Density) {

    var progress: Float = 0f
        private set

    var isActive: Boolean = false
        private set

    var wasReleased: Boolean = false
        private set

    private var startX = 0f
    private var fromLeft = true

    fun onTouch(event: MotionEvent, viewWidth: Int): Boolean {
        wasReleased = false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val edge = density.dp(24f)
                if (event.x <= edge || event.x >= viewWidth - edge) {
                    fromLeft = event.x <= edge
                    startX = event.x
                    progress = 0f
                    isActive = true
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> if (isActive) {
                val dx = if (fromLeft) event.x - startX else startX - event.x
                progress = (dx / (viewWidth * 0.45f)).coerceIn(0f, 1f)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (isActive) {
                isActive = false
                wasReleased = true
                return true
            }
        }
        return false
    }

    fun reset() {
        isActive = false
        wasReleased = false
        progress = 0f
    }
}
