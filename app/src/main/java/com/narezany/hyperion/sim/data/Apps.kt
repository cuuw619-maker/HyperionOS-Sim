package com.narezany.hyperion.sim.data

/**
 * Приложение на симулированном рабочем столе.
 *
 * Список приложений не захардкожен: он строится из того, что реально лежит
 * в /storage/emulated/0/HyperionOS/App_Icon/<тема>/. Нет иконки — нет и
 * приложения, поэтому на столе не бывает «пустых» клеток.
 *
 * @param slug имя иконки (по нему же ищется картинка и подпись)
 * @param colorTop / colorBottom цвета заглушки, если PNG не прочитался
 */
data class SimApp(
    val label: String,
    val slug: String,
    val colorTop: Int,
    val colorBottom: Int,
)

object Apps {

    /** Сколько приложений в нижнем доке. */
    const val DOCK_SIZE = 4

    private val PALETTE = listOf(
        intArrayOf(0xFF4ADE80.toInt(), 0xFF166534.toInt()),
        intArrayOf(0xFF60A5FA.toInt(), 0xFF1D4ED8.toInt()),
        intArrayOf(0xFFA3ADBF.toInt(), 0xFF1F2937.toInt()),
        intArrayOf(0xFF818CF8.toInt(), 0xFF3730A3.toInt()),
        intArrayOf(0xFFFB7185.toInt(), 0xFF9F1239.toInt()),
        intArrayOf(0xFFCBD5E1.toInt(), 0xFF475569.toInt()),
        intArrayOf(0xFFFBBF24.toInt(), 0xFFB45309.toInt()),
        intArrayOf(0xFFF87171.toInt(), 0xFF9F1239.toInt()),
        intArrayOf(0xFF5EEAD4.toInt(), 0xFF115E59.toInt()),
        intArrayOf(0xFFC4B5FD.toInt(), 0xFF5B21B6.toInt()),
    )

    /** Что установлено прямо сейчас. */
    fun installed(): List<SimApp> =
        AssetStore.iconSlugs().mapIndexed { index, slug ->
            val colors = PALETTE[index % PALETTE.size]
            SimApp(
                label = AssetStore.label(slug),
                slug = slug,
                colorTop = colors[0],
                colorBottom = colors[1],
            )
        }
}
