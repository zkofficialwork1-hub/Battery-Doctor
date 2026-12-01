package com.batterydoctor.app.data

import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Evidence-based capacity analysis. Battery percentage alone is never converted to mAh. */
object CapacityAnalyzer {
    private const val MAX_GAP_MINUTES = 6L * 60L
    const val MINIMUM_OBSERVATION_MINUTES = 3L * 60L
    const val TARGET_OBSERVATION_MINUTES = 18L * 60L

    private data class Candidate(
        val timestamp: Long, val startLevel: Int, val endLevel: Int,
        val durationMinutes: Long, val energyMah: Double, val fullCapacityMah: Double,
        val averageTemperatureC: Double?, val charging: Boolean, val sessionIndex: Int
    )

    fun analyze(samples: List<BatterySample>, userDesignCapacityMah: Double? = null): CapacityAnalysis {
        val ordered = samples.sortedBy { it.timestamp }
        val rawCandidates = buildCandidates(ordered)
        val rawCapacities = rawCandidates.map { it.fullCapacityMah }
        val acceptedCapacities = robustFilter(rawCapacities)
        val accepted = rawCandidates.filter { it.fullCapacityMah in robustBounds(acceptedCapacities) }
        val usable = acceptedCapacities.takeIf { it.isNotEmpty() }?.median()
        val charging = accepted.filter { it.charging }
        val discharging = accepted.filter { !it.charging }
        val highLevel = ordered.filter { it.chargeCounterMah != null && it.level >= 95 }
        val fullCharge = highLevel.mapNotNull { sample -> sample.chargeCounterMah?.let { it / (sample.level / 100.0) } }
            .filter { it.isFinite() && it > 0.0 }.let { robustFilter(it).takeIf { values -> values.isNotEmpty() }?.median() }
        val observationMinutes = if (ordered.size >= 2) TimeUnit.MILLISECONDS.toMinutes(
            ordered.last().timestamp - ordered.first().timestamp).coerceAtLeast(0) else 0
        val counterCoverage = ordered.count { sample -> sample.chargeCounterMah?.let { it.isFinite() && it > 0.0 } == true }
            .toDouble() / ordered.size.coerceAtLeast(1)
        val counterReliability = when {
            counterCoverage >= 0.8 && accepted.isNotEmpty() -> "High"
            counterCoverage >= 0.5 && accepted.isNotEmpty() -> "Medium"
            counterCoverage > 0.0 -> "Low"
            else -> "Unavailable"
        }
        val consistencyPercent = acceptedCapacities.takeIf { it.isNotEmpty() }?.let { values ->
            val median = values.median()
            if (median <= 0.0) null else values.maxOf { abs(it - median) } / median * 100.0
        }
        val chargingSessions = charging.map { it.sessionIndex }.distinct().size
        val dischargingSessions = discharging.map { it.sessionIndex }.distinct().size
        val confidence = confidenceFor(accepted.size, observationMinutes, chargingSessions,
            dischargingSessions, counterReliability, consistencyPercent)
        val design = userDesignCapacityMah?.takeIf { it.isFinite() && it > 0.0 }
        val health = if (confidence != "Low" && design != null && fullCharge != null) {
            (fullCharge / design * 100.0).roundToInt().coerceIn(0, 100)
        } else null
        val first = ordered.firstOrNull()?.timestamp
        val last = ordered.lastOrNull()?.timestamp
        return CapacityAnalysis(
            estimatedUsableCapacityMah = usable, estimatedFullChargeCapacityMah = fullCharge,
            designCapacityMah = design,
            designCapacitySource = if (design != null) "User-provided estimate" else "Unavailable — Android does not expose a universal design capacity API",
            healthPercent = health, degradationPercent = health?.let { (100 - it).coerceIn(0, 100) },
            remainingCapacityMah = ordered.lastOrNull()?.chargeCounterMah, confidence = confidence,
            confidenceMessage = messageFor(confidence),
            confidenceRequirements = requirementsFor(confidence, accepted.size, observationMinutes, charging, discharging, counterReliability, consistencyPercent),
            validMeasurementCount = accepted.size, observationMinutes = observationMinutes,
            chargingSessionCount = chargingSessions, dischargingSessionCount = dischargingSessions,
            counterReliability = counterReliability, consistencyPercent = consistencyPercent,
            isPreliminary = confidence == "Medium" && observationMinutes < TARGET_OBSERVATION_MINUTES,
            minimumObservationMinutes = MINIMUM_OBSERVATION_MINUTES,
            targetObservationMinutes = TARGET_OBSERVATION_MINUTES,
            collectionPeriod = if (first != null && last != null && last >= first) formatPeriod(last - first) else "Not enough valid measurements",
            chargingSegments = charging.map { it.toSegment() }, dischargingSegments = discharging.map { it.toSegment() },
            capacityTrend = accepted.map { CapacityPoint(it.timestamp, it.fullCapacityMah) }, userDesignCapacityMah = userDesignCapacityMah
        )
    }

    private fun buildCandidates(ordered: List<BatterySample>): List<Candidate> {
        var session = 0
        var previousState: Boolean? = null
        var previousTimestamp: Long? = null
        return ordered.zipWithNext().mapNotNull { (a, b) ->
            val state = b.charging
            if (previousState != null && state != previousState) session++
            if (previousTimestamp != null && b.timestamp - previousTimestamp!! > TimeUnit.MINUTES.toMillis(MAX_GAP_MINUTES)) session++
            previousState = state
            previousTimestamp = b.timestamp
            candidate(a, b, session)
        }
    }

    private fun candidate(a: BatterySample, b: BatterySample, session: Int): Candidate? {
        val firstCounter = a.chargeCounterMah ?: return null
        val secondCounter = b.chargeCounterMah ?: return null
        val duration = TimeUnit.MILLISECONDS.toMinutes(b.timestamp - a.timestamp)
        if (duration <= 0 || duration > MAX_GAP_MINUTES) return null
        val levelDelta = b.level - a.level
        val counterDelta = secondCounter - firstCounter
        if (abs(levelDelta) !in 1..25) return null
        if (b.charging && (levelDelta <= 0 || counterDelta <= 0.0)) return null
        if (!b.charging && (levelDelta >= 0 || counterDelta >= 0.0)) return null
        val energy = abs(counterDelta)
        val fullCapacity = energy / (abs(levelDelta) / 100.0)
        if (!fullCapacity.isFinite() || fullCapacity <= 0.0) return null
        val temperatures = listOfNotNull(a.temperatureC?.toDouble(), b.temperatureC?.toDouble())
        return Candidate(b.timestamp, a.level, b.level, duration, energy, fullCapacity,
            temperatures.takeIf { it.isNotEmpty() }?.average(), b.charging, session)
    }

    private fun confidenceFor(valid: Int, minutes: Long, charging: Int, discharging: Int,
                              reliability: String, consistency: Double?): String = when {
        valid >= 8 && minutes >= TARGET_OBSERVATION_MINUTES && charging >= 2 && discharging >= 2 && reliability == "High" && (consistency ?: 100.0) <= 15.0 -> "High"
        valid >= 4 && minutes >= MINIMUM_OBSERVATION_MINUTES && charging >= 1 && discharging >= 1 && reliability in setOf("High", "Medium") && (consistency ?: 100.0) <= 25.0 -> "Medium"
        else -> "Low"
    }

    private fun messageFor(confidence: String) = when (confidence) {
        "High" -> "Multiple consistent measurements collected. Estimate confidence is high."
        "Medium" -> "More valid battery measurements are available. Accuracy is improving."
        else -> "Collecting battery measurements. Continue normal phone usage."
    }

    private fun requirementsFor(confidence: String, valid: Int, minutes: Long, charging: List<Candidate>,
                                discharging: List<Candidate>, reliability: String, consistency: Double?) = when (confidence) {
        "High" -> "High confidence requires at least 8 valid segments, 2 charging and 2 discharging sessions, 18 hours, reliable counters and consistency within 15%."
        "Medium" -> "Preliminary confidence requires at least 4 valid segments, 1 charging and 1 discharging session, 3 hours, counter data and consistency within 25%. Current: $valid segments, ${minutes}m, ${charging.map { it.sessionIndex }.distinct().size} charging sessions, ${discharging.map { it.sessionIndex }.distinct().size} discharging sessions, $reliability counters, ${consistency?.let { "%.1f".format(it) } ?: "unknown"}% variation."
        else -> "Need valid charge-counter changes across separate charging and discharging sessions. The first target is 3 hours; collection continues toward 18 hours. Percentage alone is not enough; incomplete, duplicate or sudden-jump readings are rejected."
    }

    private fun robustFilter(values: List<Double>): List<Double> {
        if (values.size < 3) return values
        val median = values.median()
        val mad = values.map { abs(it - median) }.median()
        val threshold = maxOf(median * 0.35, mad * 4.0, 1.0)
        return values.filter { abs(it - median) <= threshold }
    }

    private fun robustBounds(values: List<Double>): ClosedFloatingPointRange<Double> {
        if (values.isEmpty()) return 0.0..Double.MAX_VALUE
        val median = values.median()
        val mad = values.map { abs(it - median) }.median()
        val threshold = maxOf(median * 0.35, mad * 4.0, 1.0)
        return (median - threshold)..(median + threshold)
    }

    private fun List<Double>.median(): Double {
        val sorted = sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[middle] + sorted[middle - 1]) / 2.0 else sorted[middle]
    }

    private fun Candidate.toSegment() = CapacitySegment(startLevel, endLevel, durationMinutes, energyMah,
        energyMah * 60.0 / durationMinutes, averageTemperatureC, charging)

    private fun formatPeriod(millis: Long): String {
        val hours = TimeUnit.MILLISECONDS.toHours(millis)
        return if (hours < 24) "${hours}h" else "${hours / 24}d ${hours % 24}h"
    }
}
