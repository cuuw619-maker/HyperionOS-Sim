package com.narezany.hyperion.sim.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.narezany.hyperion.engine.StatusState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Часы и настоящая батарея для статус-бара.
 * Системный broadcast читается не чаще раза в 15 секунд.
 */
object SystemStatus {

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private var lastRefresh = 0L
    private var batteryPercent = 87
    private var charging = false

    var state: StatusState = StatusState("--:--", 87, false)
        private set

    fun refresh(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastRefresh < 15_000L) return
        lastRefresh = now
        readBattery(context)
        state = StatusState(
            time = timeFormat.format(Date(now)),
            batteryPercent = batteryPercent,
            charging = charging,
        )
    }

    private fun readBattery(context: Context) {
        try {
            val intent: Intent? = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            )
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                batteryPercent = (level * 100f / scale).toInt().coerceIn(0, 100)
            }
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        } catch (_: Throwable) {
            // Батарею не отдали — остаётся прошлое значение.
        }
    }
}
