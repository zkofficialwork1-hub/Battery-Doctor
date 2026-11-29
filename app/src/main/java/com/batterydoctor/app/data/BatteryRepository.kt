package com.batterydoctor.app.data

import android.app.*
import android.content.*
import android.net.*
import android.os.*
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.WindowManager
import androidx.room.Room
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.util.concurrent.TimeUnit

class BatteryRepository(context: Context) {
    private val app = context.applicationContext
    private val db = Room.databaseBuilder(app, UsageDatabase::class.java, "battery_doctor.db").build()
    val samples: Flow<List<BatterySample>> = db.samples().recent()

    fun read(): BatterySnapshot {
        val bm = app.getSystemService(BatteryManager::class.java)
        val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) { BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"; BatteryManager.BATTERY_STATUS_FULL -> "Full"; BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"; else -> "Not charging" }
        val plugged = when (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) { BatteryManager.BATTERY_PLUGGED_AC -> "AC power"; BatteryManager.BATTERY_PLUGGED_USB -> "USB"; BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"; else -> "Battery" }
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.let { if (it == Int.MIN_VALUE) null else it / 10f }
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.takeIf { it > 0 }?.div(1000f)
        val counter = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).takeIf { it > 0 }?.toInt()?.div(1000)
        val current = if (Build.VERSION.SDK_INT >= 21) bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).takeIf { it != Int.MIN_VALUE }?.div(1000) else null
        return BatterySnapshot(if (scale > 0) level * 100 / scale else 0, temp, voltage, current, counter, status, plugged, intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Unavailable", null)
    }

    fun device(): DeviceSnapshot {
        val mem = ActivityManager.MemoryInfo().also { app.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val stat = android.os.StatFs(app.filesDir.absolutePath)
        val total = stat.totalBytes; val free = stat.availableBytes
        val display = app.getSystemService(WindowManager::class.java).defaultDisplay
        val metrics = android.util.DisplayMetrics().also { display.getRealMetrics(it) }
        val net = app.getSystemService(ConnectivityManager::class.java).activeNetwork?.let { "Connected" } ?: "Offline"
        return DeviceSnapshot(Build.BRAND, Build.MANUFACTURER, Build.MODEL, "Android ${Build.VERSION.RELEASE}", Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS.firstOrNull() ?: "Unavailable", format(mem.totalMem), format(mem.availMem), format(total), format(total - free), format(free), "${metrics.widthPixels} × ${metrics.heightPixels}", "${display.refreshRate.toInt()} Hz", formatUptime(), net)
    }
    suspend fun record(snapshot: BatterySnapshot) = db.samples().insert(BatterySample(timestamp = System.currentTimeMillis(), level = snapshot.level, temperatureC = snapshot.temperatureC, charging = snapshot.status == "Charging" || snapshot.status == "Full"))
    private fun format(bytes: Long) = "%.1f GB".format(bytes / 1_000_000_000.0)
    private fun formatUptime(): String { val mins = TimeUnit.MILLISECONDS.toMinutes(SystemClock.elapsedRealtime()); return "${mins / 60}h ${mins % 60}m" }
}
