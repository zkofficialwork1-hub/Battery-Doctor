package com.batterydoctor.app.data

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.view.WindowManager
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

class BatteryRepository(context: Context) {
    private val app = context.applicationContext
    private val db = Room.databaseBuilder(app, UsageDatabase::class.java, "battery_doctor.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    private val preferences = app.getSharedPreferences("battery_doctor_preferences", Context.MODE_PRIVATE)
    val samples: Flow<List<BatterySample>> = db.samples().recent()

    fun batteryFlow(): Flow<BatterySnapshot> = callbackFlow {
        var screenOn = isScreenOn()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_CHANGED -> trySend(read(intent, screenOn))
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF -> {
                        screenOn = intent.action == Intent.ACTION_SCREEN_ON
                        trySend(read(null, screenOn))
                    }
                }
            }
        }
        val filter = IntentFilter().apply { addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION") app.registerReceiver(receiver, filter)
        }
        trySend(read(app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)), screenOn))
        awaitClose { runCatching { app.unregisterReceiver(receiver) } }
    }

    fun read(): BatterySnapshot = read(app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)), isScreenOn())

    private fun read(intent: Intent?, screenOn: Boolean): BatterySnapshot {
        val bm = app.getSystemService(BatteryManager::class.java)
        val battery = intent ?: app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = when (battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            else -> "Not charging"
        }
        val plugged = when (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC power"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val temperature = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.let { if (it == Int.MIN_VALUE) null else it / 10f }
        val voltage = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)?.takeIf { it > 0 }?.div(1000f)
        val counter = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).takeIf { it > 0 }?.div(1000.0)
        val current = propertyMilliamps(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val averageCurrent = propertyMilliamps(bm, BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val condition = when (battery?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over-voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unspecified"
        }
        // Android 13 has no public, universal design-capacity and full-charge-capacity pair.
        // The charge counter is remaining charge, not either capacity, so health stays unavailable.
        return BatterySnapshot(
            level = if (scale > 0) (level * 100 / scale).coerceIn(0, 100) else 0,
            temperatureC = temperature, voltageV = voltage, currentMa = current, currentAverageMa = averageCurrent, chargeCounterMah = counter,
            status = status, source = plugged, technology = battery?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Unavailable",
            deviceHealth = condition, screenOn = screenOn
        )
    }

    fun device(): DeviceSnapshot {
        val memory = ActivityManager.MemoryInfo().also { app.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val stat = StatFs(android.os.Environment.getDataDirectory().absolutePath)
        val total = stat.totalBytes; val free = stat.availableBytes
        val display = app.getSystemService(WindowManager::class.java).defaultDisplay
        val metrics = android.util.DisplayMetrics().also { display.getRealMetrics(it) }
        val network = app.getSystemService(ConnectivityManager::class.java).activeNetwork?.let { "Connected" } ?: "Offline"
        return DeviceSnapshot(Build.BRAND, Build.MANUFACTURER, Build.MODEL, "Android ${Build.VERSION.RELEASE}", Build.VERSION.SDK_INT, Build.SUPPORTED_ABIS.firstOrNull() ?: "Unavailable", format(memory.totalMem), format(memory.availMem), format(total), format(total - free), format(free), "${metrics.widthPixels} × ${metrics.heightPixels}", "${display.refreshRate.toInt()} Hz", formatUptime(), network)
    }

    suspend fun record(snapshot: BatterySnapshot) = db.samples().insert(
        BatterySample(
            timestamp = System.currentTimeMillis(),
            level = snapshot.level,
            temperatureC = snapshot.temperatureC,
            voltageV = snapshot.voltageV,
            currentNowMa = snapshot.currentMa,
            currentAverageMa = snapshot.currentAverageMa,
            chargeCounterMah = snapshot.chargeCounterMah,
            charging = snapshot.status == "Charging" || snapshot.status == "Full",
            screenOn = snapshot.screenOn
        )
    )

    suspend fun clearHistory() = db.samples().clear()

    fun userDesignCapacityMah(): Double? = preferences.getString(KEY_DESIGN_CAPACITY, null)?.toDoubleOrNull()?.takeIf { it > 0.0 }

    fun saveUserDesignCapacityMah(value: Double?) {
        preferences.edit().apply {
            if (value == null) remove(KEY_DESIGN_CAPACITY) else putString(KEY_DESIGN_CAPACITY, value.toString())
        }.apply()
    }

    fun hasUsageAccess(): Boolean {
        val ops = app.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), app.packageName) else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), app.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun mostUsedApps(): List<UsageApp> {
        if (!hasUsageAccess()) return emptyList()
        val now = System.currentTimeMillis(); val start = now - 24L * 60L * 60L * 1000L
        val usage = app.getSystemService(UsageStatsManager::class.java).queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now)
        return usage.orEmpty().asSequence().filter { it.totalTimeInForeground > 0 }.sortedByDescending { it.totalTimeInForeground }.take(8).mapNotNull {
            @Suppress("DEPRECATION") val label = runCatching { app.packageManager.getApplicationLabel(app.packageManager.getApplicationInfo(it.packageName, 0)).toString() }.getOrNull() ?: it.packageName
            UsageApp(it.packageName, label, TimeUnit.MILLISECONDS.toMinutes(it.totalTimeInForeground))
        }.toList()
    }

    private fun isScreenOn(): Boolean = app.getSystemService(PowerManager::class.java)?.isInteractive ?: false
    private fun propertyMilliamps(manager: BatteryManager, property: Int): Int? = manager.getLongProperty(property).takeIf { it != Long.MIN_VALUE && abs(it) > 0L }?.div(1000.0)?.roundToInt()
    private fun format(bytes: Long) = "%.1f GB".format(bytes / 1_000_000_000.0)
    private fun formatUptime(): String { val mins = TimeUnit.MILLISECONDS.toMinutes(SystemClock.elapsedRealtime()); return "${mins / 60}h ${mins % 60}m" }

    companion object {
        private const val KEY_DESIGN_CAPACITY = "user_design_capacity_mah"
        val MIGRATION_1_2 = object : Migration(1, 2) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE battery_samples ADD COLUMN screenOn INTEGER NOT NULL DEFAULT 0") } }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE battery_samples ADD COLUMN voltageV REAL")
                db.execSQL("ALTER TABLE battery_samples ADD COLUMN currentNowMa INTEGER")
                db.execSQL("ALTER TABLE battery_samples ADD COLUMN currentAverageMa INTEGER")
                db.execSQL("ALTER TABLE battery_samples ADD COLUMN chargeCounterMah REAL")
            }
        }
    }
}
