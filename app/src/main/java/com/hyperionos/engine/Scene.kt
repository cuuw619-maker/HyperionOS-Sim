package com.hyperionos.engine

import android.content.Context
import android.view.MotionEvent

/**
 * Базовая сцена движка: рисует в общий [Surface], обновляется кадрами,
 * получает касания и системный «назад».
 *
 * Сцена может жить до `bind` (её создают в Activity и настраивают до
 * показа), поэтому все обращения к хосту безопасны: до привязки размеры
 * нулевые, а `requestFrame` ничего не делает.
 */
abstract class Scene {

    lateinit var host: SceneHost
        internal set

    val isAttached: Boolean get() = ::host.isInitialized

    val density: Density get() = host.density
    val theme: Theme get() = host.theme
    val context: Context get() = host.context
    val width: Int get() = if (isAttached) host.width else 0
    val height: Int get() = if (isAttached) host.height else 0

    /**
     * true — сцена закрыла собой весь экран, и всё, что под ней, можно
     * не рисовать. Экономит кадр, когда приложение открыто.
     */
    open val isOpaque: Boolean get() = false

    open fun onAttach() = Unit

    open fun onDetach() = Unit

    open fun onSizeChanged(width: Int, height: Int) = Unit

    /**
     * Берёт ли сцена касание в этой точке. Нужна, чтобы во время анимации
     * закрытия приложения тапы по иконкам рабочего стола проходили мимо
     * уменьшающегося окна — и следующее приложение открывалось параллельно.
     */
    open fun wantsTouch(x: Float, y: Float): Boolean = true

    /**
     * Сверху положили новую сцену. Приложение на это закрывается, чтобы
     * два экрана не открывались друг под другом.
     */
    open fun onCovered() = Unit

    abstract fun draw(surface: Surface)

    open fun update(dt: Float) = Unit

    open fun onTouch(event: MotionEvent): Boolean = false

    /** true, если сцена сама обработала «назад» (например, запустила анимацию закрытия). */
    open fun onBackPressed(): Boolean = false

    /** Просит у хоста ещё один кадр. Вызывается каждой анимацией, пока она идёт. */
    fun requestFrame() {
        if (isAttached) host.requestFrame()
    }

    internal fun bind(newHost: SceneHost) {
        host = newHost
        onAttach()
    }
}
