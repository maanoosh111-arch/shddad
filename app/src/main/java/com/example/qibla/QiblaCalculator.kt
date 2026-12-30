package com.example.qibla

import android.hardware.GeomagneticField
import com.example.data.PortSaidPrayerCalculator
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class QiblaLocationState(
    val latitude: Double = PortSaidPrayerCalculator.PORT_SAID_LATITUDE,
    val longitude: Double = PortSaidPrayerCalculator.PORT_SAID_LONGITUDE,
    val altitudeMeters: Double = 0.0,
    val isGpsLocation: Boolean = false,
    val label: String = "بورسعيد، مصر",
)

/**
 * Exact spherical geodesy calculations for the Qibla direction toward the Holy Kaaba
 * in Makkah (21.422487° N, 39.826206° E), plus magnetic declination correction for True North.
 */
object QiblaCalculator {

    const val KAABA_LATITUDE = 21.422487
    const val KAABA_LONGITUDE = 39.826206
    private const val EARTH_RADIUS_KM = 6371.0

    /**
     * Computes the true forward azimuth (bearing) from the given coordinates to the Kaaba,
     * measured clockwise from True North in degrees [0, 360).
     */
    fun bearingToKaabaDegrees(latitude: Double, longitude: Double): Double {
        val lat1 = Math.toRadians(latitude)
        val lon1 = Math.toRadians(longitude)
        val lat2 = Math.toRadians(KAABA_LATITUDE)
        val lon2 = Math.toRadians(KAABA_LONGITUDE)
        val deltaLon = lon2 - lon1

        val y = sin(deltaLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(deltaLon)
        val rawDeg = Math.toDegrees(atan2(y, x))
        return (rawDeg + 360.0) % 360.0
    }

    /**
     * Computes the great-circle distance from the given coordinates to the Kaaba in kilometers.
     */
    fun distanceToKaabaKm(latitude: Double, longitude: Double): Double {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(KAABA_LATITUDE)
        val deltaLat = Math.toRadians(KAABA_LATITUDE - latitude)
        val deltaLon = Math.toRadians(KAABA_LONGITUDE - longitude)

        val sinLat = sin(deltaLat / 2.0)
        val sinLon = sin(deltaLon / 2.0)
        val a = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Returns magnetic declination in degrees (positive means Magnetic North is East of True North).
     * True Azimuth = (Magnetic Azimuth + Declination + 360) % 360.
     */
    fun magneticDeclinationDegrees(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double = 0.0,
        timeMillis: Long = System.currentTimeMillis(),
    ): Float {
        return runCatching {
            GeomagneticField(
                latitude.toFloat(),
                longitude.toFloat(),
                altitudeMeters.toFloat(),
                timeMillis,
            ).declination
        }.getOrDefault(0f)
    }

    /**
     * Shortest signed angle delta from [currentDeg] to [targetDeg] in (-180, 180].
     * Positive means turn right (clockwise); negative means turn left (counter-clockwise).
     */
    fun signedAngleDiffDegrees(targetDeg: Float, currentDeg: Float): Float {
        return ((targetDeg - currentDeg + 540f) % 360f) - 180f
    }

    /**
     * Smoothly interpolates [currentDeg] toward [targetDeg] along the shortest circular arc
     * to prevent jumps across the 359° <-> 0° boundary.
     */
    fun smoothAngleDegrees(currentDeg: Float, targetDeg: Float, alpha: Float): Float {
        val delta = signedAngleDiffDegrees(targetDeg, currentDeg)
        return (currentDeg + delta * alpha + 360f) % 360f
    }

    fun cardinalDirectionArabic(bearingDeg: Double): String {
        val norm = ((bearingDeg % 360.0) + 360.0) % 360.0
        return when {
            norm < 22.5 || norm >= 337.5 -> "شمال"
            norm < 67.5 -> "شمال شرق"
            norm < 112.5 -> "شرق"
            norm < 157.5 -> "جنوب شرق"
            norm < 202.5 -> "جنوب"
            norm < 247.5 -> "جنوب غرب"
            norm < 292.5 -> "غرب"
            else -> "شمال غرب"
        }
    }

    fun isAligned(diffDeg: Float, thresholdDeg: Float = 3.0f): Boolean =
        abs(diffDeg) <= thresholdDeg
}
