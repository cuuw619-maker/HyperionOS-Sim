package com.narezany.hyperion.sim.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.narezany.hyperion.engine.StatusState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Часы, дата и настоящая батарея для статус-бара и экранов.
 * Системный broadcast читается не чаще раза в 15 секунд.
 */
object SystemStatus {

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("EEEE, d MMMM", Locale("ru"))
    private var lastRefresh = 0L
    private var batteryPercent = 87
    private var charging = false

    var state: StatusState = StatusState("--:--", 87, false)
        private set

    /** Час и минута — для стрелок часов и календаря. */
    var hour: Int = 0
        private set
    var minute: Int = 0
        private set

    /** Подпись даты, например «суббота, 12 декабря». */
    var dateLabel: String = ""
        private set

    fun refresh(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastRefresh < 15_000L) return
        lastRefresh = now
        readBattery(context)

        val date = Date(now)
        val calendar = Calendar.getInstance().apply { time = date }
        hour = calendar.get(Calendar.HOUR_OF_DAY)
        minute = calendar.get(Calendar.MINUTE)
        dateLabel = dateFormat.format(date)

        state = StatusState(
            time = timeFormat.format(date),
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
