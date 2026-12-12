package com.narezany.hyperion.engine

import android.view.Choreographer

/**
 * Кадровый цикл движка. Запускается только когда что-то анимируется,
 * и останавливается сам, когда кадры больше не нужны.
 */
class Ticker(
    private val onFrame: (dt: Float) -> Unit,
) : Choreographer.FrameCallback {

    var isRunning: Boolean = false
        private set

    private var lastFrameNanos = 0L

    fun start() {
        if (isRunning) return
        isRunning = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning) return
        val dt = if (lastFrameNanos == 0L) {
            0f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        }
        lastFrameNanos = frameTimeNanos
        onFrame(dt)
        if (isRunning) {
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
}
