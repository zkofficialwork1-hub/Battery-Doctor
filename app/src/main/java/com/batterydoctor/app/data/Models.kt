package com.batterydoctor.app.data

data class BatterySnapshot(
    val level: Int = 0, val temperatureC: Float? = null, val voltageV: Float? = null,
    val currentMa: Int? = null, val chargeCounterMah: Int? = null, val status: String = "Unknown",
    val source: String = "Unknown", val technology: String = "Unavailable",
    val healthPercent: Int? = null,
    val healthLabel: String = "Health estimate unavailable on this device"
)
data class DeviceSnapshot(
    val brand: String = "—", val manufacturer: String = "—", val model: String = "—",
    val android: String = "—", val sdk: Int = 0, val cpu: String = "—", val ramTotal: String = "—",
    val ramAvailable: String = "—", val storageTotal: String = "—", val storageUsed: String = "—",
    val storageFree: String = "—", val resolution: String = "—", val refreshRate: String = "—",
    val uptime: String = "—", val network: String = "Unknown"
)
data class DiagnosticState(
    val battery: BatterySnapshot = BatterySnapshot(),
    val device: DeviceSnapshot = DeviceSnapshot(),
    val history: List<Int> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val lastUpdated: Long? = null
)
