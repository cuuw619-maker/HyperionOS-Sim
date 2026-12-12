package com.narezany.hyperion.engine

import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Хост сцен: владеет кадровым циклом, стеком сцен, Surface-ом и раздаёт касания.
 * Никакой логики мобильной ОС здесь нет — только движок.
 */
class SceneHost @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    val density = Density(
        resources.displayMetrics.density,
        resources.displayMetrics.density * resources.configuration.fontScale,
    )

    var theme: Theme = Theme.dark

    val surface = Surface(density)

    private val stack = ArrayList<Scene>()
    private val ticker = Ticker(::onFrame)
    private var frameRequested = false

    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            invalidate()
            clockHandler.postDelayed(this, 15_000L)
        }
    }

    init {
        setBackgroundColor(theme.backdrop)
        isClickable = true
    }

    /** Запускает сцену как корневую, сбрасывая стек. */
    fun start(root: Scene) {
        for (scene in stack) scene.onDetach()
        stack.clear()
        attach(root)
    }

    fun push(scene: Scene) {
        attach(scene)
    }

    fun pop(scene: Scene? = null) {
        val target = scene ?: stack.lastOrNull() ?: return
        val index = stack.indexOf(target)
        if (index <= 0) return
        stack.removeAt(index)
        target.onDetach()
        requestFrame()
    }

    val sceneDepth: Int get() = stack.size

    fun back(): Boolean {
        val top = stack.lastOrNull() ?: return false
        if (top.onBackPressed()) return true
        if (stack.size > 1) {
            pop(top)
            return true
        }
        return false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)
    }

    override fun onDetachedFromWindow() {
        clockHandler.removeCallbacks(clockTick)
        ticker.stop()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        for (index in stack.indices) stack[index].onSizeChanged(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        surface.begin(canvas)
        // Сцены под непрозрачной верхней не рисуем: они всё равно не видны.
        var from = 0
        var index = stack.size - 1
        while (index >= 0) {
            if (stack[index].isOpaque) {
                from = index
                break
            }
            index--
        }
        var draw = from
        while (draw < stack.size) {
            stack[draw].draw(surface)
            draw++
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val top = stack.lastOrNull() ?: return false
        val consumed = top.onTouch(event)
        if (consumed) requestFrame()
        return consumed
    }

    fun requestFrame() {
        frameRequested = true
        if (!ticker.isRunning) ticker.start()
        invalidate()
    }

    private fun attach(scene: Scene) {
        scene.bind(this)
        stack.add(scene)
        if (width > 0 && height > 0) scene.onSizeChanged(width, height)
        requestFrame()
    }

    private fun onFrame(dt: Float) {
        frameRequested = false
        var index = 0
        while (index < stack.size) {
            stack[index].update(dt)
            index++
        }
        if (frameRequested) invalidate() else ticker.stop()
    }
}
