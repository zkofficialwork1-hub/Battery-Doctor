package com.batterydoctor.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapacityAnalyzerTest {
    @Test
    fun zeroSamplesStayLowAndUnavailable() {
        val result = CapacityAnalyzer.analyze(emptyList())
        assertEquals("Low", result.confidence)
        assertEquals(0, result.validMeasurementCount)
        assertNull(result.healthPercent)
    }

    @Test
    fun oneIncompleteSessionEstimatesCapacityButCannotRaiseConfidence() {
        val result = CapacityAnalyzer.analyze(listOf(
            sample(0, 40, 1600.0, true), sample(60, 50, 2000.0, true), sample(120, 60, 2400.0, true)
        ))
        assertEquals(4000.0, result.estimatedUsableCapacityMah ?: 0.0, 0.01)
        assertEquals("Low", result.confidence)
        assertNull(result.healthPercent)
    }

    @Test
    fun sufficientEvidenceAtThreeHoursProducesPreliminaryEstimate() {
        val result = CapacityAnalyzer.analyze(listOf(
            sample(0, 70, 2800.0, false), sample(60, 60, 2400.0, false),
            sample(120, 60, 2400.0, true), sample(180, 70, 2800.0, true),
            sample(240, 80, 3200.0, true), sample(300, 90, 3600.0, true),
            sample(360, 100, 4000.0, true), sample(420, 90, 3600.0, false)
        ), 4000.0)
        assertEquals("Medium", result.confidence)
        assertTrue(result.isPreliminary)
        assertEquals(4000.0, result.estimatedUsableCapacityMah ?: 0.0, 0.01)
        assertEquals(80, result.healthPercent)
    }

    @Test
    fun eighteenHoursWithInsufficientEvidenceRemainsLow() {
        val result = CapacityAnalyzer.analyze(listOf(
            sample(0, 70, 2800.0, false), sample(1080, 60, 2400.0, false)
        ), 4000.0)
        assertEquals("Low", result.confidence)
        assertNull(result.healthPercent)
        assertTrue(result.confidenceRequirements.contains("3 hours"))
    }

    @Test
    fun invalidCounterOrSuddenPercentageJumpIsRejected() {
        val result = CapacityAnalyzer.analyze(listOf(
            sample(0, 40, 1600.0, true), sample(60, 70, 2000.0, true), sample(120, 71, null, true)
        ))
        assertEquals(0, result.validMeasurementCount)
        assertNull(result.estimatedUsableCapacityMah)
    }

    @Test
    fun multipleConsistentSessionsRaiseConfidenceAndAllowHealthEstimate() {
        val readings = listOf(
            0 to false, 70 to false, 60 to false,
            70 to true, 80 to true, 90 to true, 95 to true, 100 to true,
            90 to false, 80 to false, 70 to false,
            80 to true, 90 to true, 95 to true, 100 to true,
            90 to false, 80 to false, 70 to false,
            80 to true, 90 to true, 95 to true, 100 to true,
            90 to false, 80 to false, 70 to false,
            80 to true, 90 to true, 95 to true, 100 to true
        )
        val samples = readings.mapIndexed { index, (level, charging) ->
            sample(index * 120L, level, level * 40.0, charging)
        }
        val result = CapacityAnalyzer.analyze(samples, 5000.0)
        assertEquals("High", result.confidence)
        assertTrue(result.validMeasurementCount >= 8)
        assertTrue(result.chargingSessionCount >= 3)
        assertTrue(result.dischargingSessionCount >= 3)
        assertEquals(80, result.healthPercent)
    }

    private fun sample(minutes: Long, level: Int, counterMah: Double?, charging: Boolean) = BatterySample(
        timestamp = minutes * 60_000L, level = level, temperatureC = 25f,
        chargeCounterMah = counterMah, charging = charging
    )
}
