package com.hyperionos.sim

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import com.hyperionos.engine.DeviceFrame
import com.hyperionos.engine.SceneHost
import com.hyperionos.engine.Theme
import com.hyperionos.sim.data.AssetStore
import com.hyperionos.sim.scenes.HomeScene

/**
 * Точка входа: полноэкранный режим, «корпус телефона» по центру
 * и движок сцен внутри него.
 *
 * Иконки и обои лежат в APK, корпус рисуется движком, поэтому никаких
 * разрешений и чтения файлов телефона здесь нет.
 */
class MainActivity : Activity() {

    private lateinit var host: SceneHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        AssetStore.init(this)

        val density = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(Theme.dark.backdrop)
            clipChildren = false
            setPadding(
                (8f * density).toInt(),
                (12f * density).toInt(),
                (8f * density).toInt(),
                (12f * density).toInt(),
            )
        }

        host = SceneHost(this).apply { theme = Theme.dark }
        // Корпус рисуется сам (рамка, кнопки, камера) — картинка не нужна,
        // и рамку видно на любом размере экрана.
        val frame = DeviceFrame(this)
        frame.addView(
            host,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        root.addView(
            frame,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )

        host.start(HomeScene())

        setContentView(root)
        // Скрывать системные панели можно только после setContentView: до него
        // у Window ещё нет DecorView, и getInsetsController() падает с NPE.
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    @Deprecated("Стандартный onBackPressed для API 26..35")
    override fun onBackPressed() {
        if (!host.back()) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun hideSystemBars() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false)
                val controller: WindowInsetsController? = window.insetsController
                if (controller != null) {
                    controller.hide(WindowInsets.Type.systemBars())
                    controller.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    return
                }
            }
            legacyFullscreen()
        } catch (_: Throwable) {
            // На некоторых прошивках (MIUI и подобных) путь через insetsController
            // падает — тогда остаётся старый добрый systemUiVisibility.
            legacyFullscreen()
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyFullscreen() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
}
