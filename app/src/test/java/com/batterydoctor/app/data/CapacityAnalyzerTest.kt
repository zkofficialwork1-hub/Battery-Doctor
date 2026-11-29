package com.batterydoctor.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapacityAnalyzerTest {
    @Test
    fun chargingCounterDeltaEstimatesCapacityWithoutUsingLevelAsCapacity() {
        val samples = listOf(
            sample(0, 40, 1600.0, charging = true),
            sample(60, 50, 2000.0, charging = true),
            sample(120, 60, 2400.0, charging = true)
        )
        val result = CapacityAnalyzer.analyze(samples)
        assertEquals(4000.0, result.estimatedUsableCapacityMah ?: 0.0, 0.01)
        assertNull(result.healthPercent)
    }

    @Test
    fun healthRequiresExplicitDesignCapacity() {
        val samples = listOf(
            sample(0, 95, 3800.0, charging = true),
            sample(60, 100, 4000.0, charging = true)
        )
        assertNull(CapacityAnalyzer.analyze(samples).healthPercent)
        assertEquals(80, CapacityAnalyzer.analyze(samples, 5000.0).healthPercent)
    }

    @Test
    fun invalidCounterOrPercentageJumpIsIgnored() {
        val samples = listOf(
            sample(0, 40, 1600.0, charging = true),
            sample(60, 70, 2000.0, charging = true),
            sample(120, 71, null, charging = true)
        )
        val result = CapacityAnalyzer.analyze(samples)
        assertTrue(result.validMeasurementCount == 0)
        assertNull(result.estimatedUsableCapacityMah)
    }

    private fun sample(minutes: Long, level: Int, counterMah: Double?, charging: Boolean) = BatterySample(
        timestamp = minutes * 60_000L,
        level = level,
        temperatureC = 25f,
        chargeCounterMah = counterMah,
        charging = charging
    )
}
