package com.narezany.hyperion.sim

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import com.narezany.hyperion.engine.DeviceFrame
import com.narezany.hyperion.engine.SceneHost
import com.narezany.hyperion.engine.Theme
import com.narezany.hyperion.sim.data.AssetStore
import com.narezany.hyperion.sim.scenes.HomeScene

/**
 * Точка входа: полноэкранный режим, «корпус телефона» по центру
 * и движок сцен внутри него.
 */
class MainActivity : Activity() {

    private lateinit var host: SceneHost
    private lateinit var frame: DeviceFrame
    private var home: HomeScene? = null
    private var requestedStoragePermission = false
    private var lastAccess = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val density = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(Theme.dark.backdrop)
            clipChildren = false
            setPadding(
                (12f * density).toInt(),
                (18f * density).toInt(),
                (12f * density).toInt(),
                (18f * density).toInt(),
            )
        }

        host = SceneHost(this).apply { theme = Theme.dark }
        frame = DeviceFrame(this)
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

        val homeScene = HomeScene { openStorageSettings() }
        home = homeScene
        frame.setFrameImage(AssetStore.phoneFrame())
        // Сначала старт: он привязывает сцену к хосту и грузит ресурсы.
        // Только после этого сцене можно сообщать про доступ — до привязки
        // её ширина и высота ещё неизвестны.
        host.start(homeScene)
        lastAccess = hasResourceAccess()
        homeScene.setStorageGranted(lastAccess)

        setContentView(root)
        // Скрывать системные панели можно только после setContentView: до него
        // у Window ещё нет DecorView, и getInsetsController() падает с NPE.
        hideSystemBars()
        requestLegacyPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()

        val access = hasResourceAccess()
        if (access != lastAccess) {
            lastAccess = access
            AssetStore.refresh()
            frame.setFrameImage(AssetStore.phoneFrame())
            home?.refreshAssets()
        }
        home?.setStorageGranted(access)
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

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_STORAGE) {
            AssetStore.refresh()
            frame.setFrameImage(AssetStore.phoneFrame())
            home?.refreshAssets()
            home?.setStorageGranted(hasResourceAccess())
        }
    }

    private fun hasResourceAccess(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        else -> checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestLegacyPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            !hasResourceAccess() &&
            !requestedStoragePermission
        ) {
            requestedStoragePermission = true
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQUEST_STORAGE)
        }
    }

    private fun openStorageSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appSettings = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:$packageName"),
            )
            try {
                startActivity(appSettings)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQUEST_STORAGE)
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false)
                val controller = window.insetsController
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

    private companion object {
        const val REQUEST_STORAGE = 1001
    }
}
