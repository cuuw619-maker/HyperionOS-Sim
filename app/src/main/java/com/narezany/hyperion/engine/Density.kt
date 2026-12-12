package com.narezany.hyperion.engine

/**
 * Плотность экрана: единственное место, где dp и sp превращаются в пиксели.
 */
class Density(
    private val density: Float,
    private val scaledDensity: Float,
) {
    fun dp(value: Float): Float = value * density

    fun dpInt(value: Float): Int = (value * density + 0.5f).toInt()

    fun sp(value: Float): Float = value * scaledDensity
}
