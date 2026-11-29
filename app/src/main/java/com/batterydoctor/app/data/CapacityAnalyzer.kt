package com.batterydoctor.app.data

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import java.util.concurrent.TimeUnit

/**
 * Estimates capacity only from charge-counter changes paired with a real level change.
 * A percentage alone is never converted into mAh.
 */
object CapacityAnalyzer {
    private data class Candidate(
        val timestamp: Long,
        val startLevel: Int,
        val endLevel: Int,
        val durationMinutes: Long,
        val energyMah: Double,
        val fullCapacityMah: Double,
        val averageTemperatureC: Double?,
        val charging: Boolean
    )

    fun analyze(samples: List<BatterySample>, userDesignCapacityMah: Double? = null): CapacityAnalysis {
        val ordered = samples.sortedBy { it.timestamp }
        val candidates = ordered.zipWithNext().mapNotNull { (a, b) -> candidate(a, b) }
        val validCapacities = candidates.map { it.fullCapacityMah }.filter { it.isFinite() && it > 0.0 }
        val filtered = robustFilter(validCapacities)
        val usable = filtered.takeIf { it.isNotEmpty() }?.median()
        val charging = candidates.filter { it.charging }
        val discharging = candidates.filter { !it.charging }
        val highLevel = ordered.filter { it.chargeCounterMah != null && it.level >= 95 }
        val fullCharge = highLevel.mapNotNull { sample ->
            sample.chargeCounterMah?.let { it / (sample.level / 100.0) }
        }.filter { it.isFinite() && it > 0.0 }.let { values ->
            robustFilter(values).takeIf { it.isNotEmpty() }?.median()
        }
        val design = userDesignCapacityMah
        val health = if (design != null && design > 0.0 && fullCharge != null) {
            (fullCharge / design * 100.0).roundToInt().coerceIn(0, 100)
        } else null
        val degradation = health?.let { (100 - it).coerceIn(0, 100) }
        val latest = ordered.lastOrNull()?.chargeCounterMah
        val first = ordered.firstOrNull()?.timestamp
        val last = ordered.lastOrNull()?.timestamp
        val count = filtered.size
        val confidence = when {
            count >= 8 -> "High"
            count >= 3 -> "Medium"
            count >= 1 -> "Low"
            else -> "Low"
        }
        val trend = candidates.filter { it.fullCapacityMah in robustBounds(validCapacities) }
            .map { CapacityPoint(it.timestamp, it.fullCapacityMah) }
        return CapacityAnalysis(
            estimatedUsableCapacityMah = usable,
            estimatedFullChargeCapacityMah = fullCharge,
            designCapacityMah = design,
            designCapacitySource = if (design != null) "User-provided estimate" else "Unavailable — Android does not expose a universal design capacity API",
            healthPercent = health,
            degradationPercent = degradation,
            remainingCapacityMah = latest,
            confidence = confidence,
            validMeasurementCount = count,
            collectionPeriod = if (first != null && last != null && last >= first) formatPeriod(last - first) else "Not enough valid measurements",
            chargingSegments = charging.map { it.toSegment() },
            dischargingSegments = discharging.map { it.toSegment() },
            capacityTrend = trend,
            userDesignCapacityMah = userDesignCapacityMah
        )
    }

    private fun candidate(a: BatterySample, b: BatterySample): Candidate? {
        val firstCounter = a.chargeCounterMah ?: return null
        val secondCounter = b.chargeCounterMah ?: return null
        val duration = TimeUnit.MILLISECONDS.toMinutes(b.timestamp - a.timestamp)
        if (duration <= 0 || duration > 6 * 60) return null
        val levelDelta = b.level - a.level
        val counterDelta = secondCounter - firstCounter
        val charging = b.charging
        if (abs(levelDelta) !in 1..25) return null
        if (charging && (levelDelta <= 0 || counterDelta <= 0.0)) return null
        if (!charging && (levelDelta >= 0 || counterDelta >= 0.0)) return null
        val energy = abs(counterDelta)
        val fullCapacity = energy / (abs(levelDelta) / 100.0)
        if (!fullCapacity.isFinite() || fullCapacity <= 0.0) return null
        val temperatures = listOfNotNull(a.temperatureC?.toDouble(), b.temperatureC?.toDouble())
        return Candidate(
            timestamp = b.timestamp,
            startLevel = a.level,
            endLevel = b.level,
            durationMinutes = duration,
            energyMah = energy,
            fullCapacityMah = fullCapacity,
            averageTemperatureC = temperatures.takeIf { it.isNotEmpty() }?.average(),
            charging = charging
        )
    }

    private fun robustFilter(values: List<Double>): List<Double> {
        if (values.size < 3) return values
        val median = values.median()
        val deviations = values.map { abs(it - median) }
        val mad = deviations.median()
        val threshold = maxOf(median * 0.35, mad * 4.0, 1.0)
        return values.filter { abs(it - median) <= threshold }
    }

    private fun robustBounds(values: List<Double>): ClosedFloatingPointRange<Double> {
        if (values.isEmpty()) return 0.0..Double.MAX_VALUE
        val median = values.median()
        val deviations = values.map { abs(it - median) }
        val threshold = maxOf(median * 0.35, deviations.median() * 4.0, 1.0)
        return (median - threshold)..(median + threshold)
    }

    private fun List<Double>.median(): Double = sorted()[size / 2].let { middle ->
        if (size % 2 == 0) (middle + sorted()[size / 2 - 1]) / 2.0 else middle
    }

    private fun Candidate.toSegment() = CapacitySegment(startLevel, endLevel, durationMinutes, energyMah, energyMah * 60.0 / durationMinutes, averageTemperatureC, charging)

    private fun formatPeriod(millis: Long): String {
        val hours = TimeUnit.MILLISECONDS.toHours(millis)
        return if (hours < 24) "${hours}h" else "${hours / 24}d ${hours % 24}h"
    }
}
