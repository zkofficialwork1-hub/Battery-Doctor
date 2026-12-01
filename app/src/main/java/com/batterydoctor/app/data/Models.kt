package com.batterydoctor.app.data

data class BatterySnapshot(
    val level: Int = 0, val temperatureC: Float? = null, val voltageV: Float? = null,
    val currentMa: Int? = null, val currentAverageMa: Int? = null, val chargeCounterMah: Double? = null, val status: String = "Unknown",
    val source: String = "Unknown", val technology: String = "Unavailable",
    val deviceHealth: String = "Unavailable",
    val healthPercent: Int? = null,
    val healthLabel: String = "Battery health percentage unavailable on this device.",
    val screenOn: Boolean = false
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
    val history: List<BatterySample> = emptyList(),
    val screenOnMinutes: Long = 0,
    val screenOnDrainPerHour: Double? = null,
    val usageAccessGranted: Boolean = false,
    val mostUsedApps: List<UsageApp> = emptyList(),
    val capacity: CapacityAnalysis = CapacityAnalysis(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val lastUpdated: Long? = null
)

data class UsageApp(val packageName: String, val label: String, val foregroundMinutes: Long)

data class CapacitySegment(
    val startLevel: Int,
    val endLevel: Int,
    val durationMinutes: Long,
    val energyMah: Double,
    val rateMahPerHour: Double,
    val averageTemperatureC: Double?,
    val charging: Boolean
)

data class CapacityPoint(val timestamp: Long, val estimatedCapacityMah: Double)

data class CapacityAnalysis(
    val estimatedUsableCapacityMah: Double? = null,
    val estimatedFullChargeCapacityMah: Double? = null,
    val designCapacityMah: Double? = null,
    val designCapacitySource: String = "Unavailable — Android does not expose a universal design capacity API",
    val healthPercent: Int? = null,
    val degradationPercent: Int? = null,
    val remainingCapacityMah: Double? = null,
    val confidence: String = "Low",
    val confidenceMessage: String = "Collecting battery measurements. Continue normal phone usage.",
    val confidenceRequirements: String = "Valid charge-counter measurements from separate charging and discharging sessions are required.",
    val validMeasurementCount: Int = 0,
    val observationMinutes: Long = 0,
    val chargingSessionCount: Int = 0,
    val dischargingSessionCount: Int = 0,
    val counterReliability: String = "Unavailable",
    val consistencyPercent: Double? = null,
    val isPreliminary: Boolean = false,
    val minimumObservationMinutes: Long = 3 * 60,
    val targetObservationMinutes: Long = 18 * 60,
    val collectionPeriod: String = "Not enough valid measurements",
    val chargingSegments: List<CapacitySegment> = emptyList(),
    val dischargingSegments: List<CapacitySegment> = emptyList(),
    val capacityTrend: List<CapacityPoint> = emptyList(),
    val userDesignCapacityMah: Double? = null
)
