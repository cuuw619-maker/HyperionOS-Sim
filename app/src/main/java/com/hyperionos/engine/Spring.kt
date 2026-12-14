package com.hyperionos.engine

import kotlin.math.abs
import kotlin.math.min

/**
 * Пружинная анимация скалярной величины. Держит значение, цель и скорость,
 * интегрируется мелкими шагами, чтобы не «взрываться» на длинном кадре.
 */
class Spring(value: Float = 0f) {

    var value: Float = value
        private set

    var target: Float = value
        private set

    /** Текущая скорость (единиц в секунду) — нужна при передаче броска от пальца. */
    var velocity: Float = 0f
        private set

    var stiffness: Float = 380f
    var damping: Float = 36f

    fun to(
        newTarget: Float,
        stiffness: Float = this.stiffness,
        damping: Float = this.damping,
    ) {
        target = newTarget
        this.stiffness = stiffness
        this.damping = damping
    }

    /** Мгновенно поставить значение (для перетаскивания пальцем). */
    fun snap(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
    }

    /** Остановить движение, оставив окно там, где оно есть. */
    fun stop() {
        target = value
        velocity = 0f
    }

    /**
     * Продолжить движение с заданной скоростью (единиц в секунду) —
     * бросок после пальца: анимация не начинается с нуля, а подхватывает
     * то, с какой скоростью и куда отпустили.
     */
    fun fling(
        newTarget: Float,
        initialVelocity: Float,
        stiffness: Float = this.stiffness,
        damping: Float = this.damping,
    ) {
        target = newTarget
        velocity = initialVelocity
        this.stiffness = stiffness
        this.damping = damping
    }

    fun isSettled(): Boolean =
        abs(target - value) < 0.0008f && abs(velocity) < 0.02f

    /** Возвращает true, пока анимация идёт. */
    fun update(dt: Float): Boolean {
        if (isSettled()) {
            value = target
            velocity = 0f
            return false
        }

        var remaining = dt.coerceIn(0f, 0.05f)
        val step = 1f / 240f
        while (remaining > 0f) {
            val h = min(remaining, step)
            val acceleration = stiffness * (target - value) - damping * velocity
            velocity += acceleration * h
            value += velocity * h
            remaining -= h
        }

        if (isSettled()) {
            value = target
            velocity = 0f
            return false
        }
        return true
    }
}

object Ease {

    fun outCubic(value: Float): Float {
        val t = 1f - value.coerceIn(0f, 1f)
        return 1f - t * t * t
    }

    fun smooth(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
