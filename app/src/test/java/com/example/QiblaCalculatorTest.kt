package com.example

import com.example.qibla.QiblaCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaCalculatorTest {

    @Test
    fun portSaidBearingAndDistanceAreAccurate() {
        val bearing = QiblaCalculator.bearingToKaabaDegrees(31.2653, 32.3019)
        val distanceKm = QiblaCalculator.distanceToKaabaKm(31.2653, 32.3019)
        // Port Said to Kaaba (21.422487, 39.826206): ~143.8 deg (SSE), ~1320 km
        assertEquals(143.8, bearing, 0.3)
        assertEquals(1320.0, distanceKm, 15.0)
        assertEquals("جنوب شرق", QiblaCalculator.cardinalDirectionArabic(bearing))
    }

    @Test
    fun cairoBearingIsAccurate() {
        val bearing = QiblaCalculator.bearingToKaabaDegrees(30.0444, 31.2357)
        // Cairo to Kaaba: ~136.1 deg
        assertEquals(136.1, bearing, 0.4)
    }

    @Test
    fun londonBearingIsAccurate() {
        val bearing = QiblaCalculator.bearingToKaabaDegrees(51.5074, -0.1278)
        // London to Kaaba: ~119.0 deg
        assertEquals(119.0, bearing, 0.5)
    }

    @Test
    fun signedAngleDiffAndSmoothingHandleWrapAround() {
        // From 350° to 10° is +20° (turn right)
        assertEquals(20f, QiblaCalculator.signedAngleDiffDegrees(10f, 350f), 0.01f)
        // From 10° to 350° is -20° (turn left)
        assertEquals(-20f, QiblaCalculator.signedAngleDiffDegrees(350f, 10f), 0.01f)
        // Smoothing across 0°/360° stays near North, never jumps via 180°
        val smoothed = QiblaCalculator.smoothAngleDegrees(355f, 5f, 0.5f)
        assertTrue(smoothed in 0f..1f || smoothed in 359f..360f)
    }
}
