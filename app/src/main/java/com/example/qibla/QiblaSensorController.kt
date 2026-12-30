package com.example.qibla

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.abs

enum class CompassAccuracy(val arabicLabel: String, val needsCalibration: Boolean) {
    HIGH("دقة عالية", false),
    MEDIUM("دقة متوسطة", false),
    LOW("دقة منخفضة — تحتاج معايرة", true),
    UNRELIABLE("غير مستقرة — تحتاج معايرة", true),
    NO_SENSOR("لا يوجد مستشعر بوصلة", true),
}

data class CompassReading(
    val trueAzimuthDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val accuracy: CompassAccuracy = CompassAccuracy.MEDIUM,
    val hasSensor: Boolean = true,
    val isTiltedTooMuch: Boolean = false,
)

/**
 * Hardware-backed real-time compass controller using Sensor.TYPE_ROTATION_VECTOR (preferred)
 * with automatic fallback to Sensor.TYPE_ACCELEROMETER + Sensor.TYPE_MAGNETIC_FIELD.
 * Applies DisplayManager rotation remapping and GeomagneticField declination for True North.
 */
class QiblaSensorController(
    context: Context,
    private val onReading: (CompassReading) -> Unit,
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)

    private val rotationVectorSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val useRotationVector = rotationVectorSensor != null
    val hasCompassHardware: Boolean =
        useRotationVector || (accelerometerSensor != null && magnetometerSensor != null)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val gravityValues = FloatArray(3)
    private val geomagneticValues = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false

    @Volatile
    private var declinationDeg: Float = 0f
    private var smoothedAzimuthDeg: Float = 0f
    private var hasInitialHeading = false
    private var currentAccuracy: CompassAccuracy =
        if (hasCompassHardware) CompassAccuracy.MEDIUM else CompassAccuracy.NO_SENSOR
    private var lastEmitMillis: Long = 0L

    fun updateDeclination(declination: Float) {
        declinationDeg = declination
    }

    fun start() {
        if (!hasCompassHardware || sensorManager == null) {
            onReading(
                CompassReading(
                    hasSensor = false,
                    accuracy = CompassAccuracy.NO_SENSOR,
                )
            )
            return
        }
        hasInitialHeading = false
        if (useRotationVector && rotationVectorSensor != null) {
            sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            accelerometerSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
            magnetometerSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val matrixReady = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                true
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lowPassVec(event.values, gravityValues, hasGravity, alpha = 0.2f)
                hasGravity = true
                if (hasMagnetic) {
                    SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, geomagneticValues)
                } else {
                    false
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lowPassVec(event.values, geomagneticValues, hasMagnetic, alpha = 0.2f)
                hasMagnetic = true
                if (hasGravity) {
                    SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, geomagneticValues)
                } else {
                    false
                }
            }
            else -> false
        }

        if (!matrixReady) return

        // Always read screen rotation via DisplayManager as required across API 24-37+
        val displayRotation = displayManager
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.rotation ?: Surface.ROTATION_0

        val (axisX, axisY) = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }

        if (displayRotation == Surface.ROTATION_0) {
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
        } else {
            SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientationAngles)
        }

        val magneticAzimuth = ((Math.toDegrees(orientationAngles[0].toDouble()).toFloat()) + 360f) % 360f
        val trueAzimuth = (magneticAzimuth + declinationDeg + 360f) % 360f
        val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
        val rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

        smoothedAzimuthDeg = if (!hasInitialHeading) {
            hasInitialHeading = true
            trueAzimuth
        } else {
            QiblaCalculator.smoothAngleDegrees(smoothedAzimuthDeg, trueAzimuth, alpha = 0.16f)
        }

        // Throttle UI updates lightly (~30fps max) to stay ultra-smooth and battery-friendly
        val now = System.currentTimeMillis()
        if (now - lastEmitMillis < 32L) return
        lastEmitMillis = now

        onReading(
            CompassReading(
                trueAzimuthDeg = smoothedAzimuthDeg,
                pitchDeg = pitchDeg,
                rollDeg = rollDeg,
                accuracy = currentAccuracy,
                hasSensor = true,
                isTiltedTooMuch = abs(pitchDeg) > 35f || abs(rollDeg) > 35f,
            )
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type != Sensor.TYPE_ROTATION_VECTOR &&
            sensor?.type != Sensor.TYPE_MAGNETIC_FIELD
        ) {
            return
        }
        currentAccuracy = when (accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> CompassAccuracy.HIGH
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> CompassAccuracy.MEDIUM
            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> CompassAccuracy.LOW
            SensorManager.SENSOR_STATUS_UNRELIABLE -> CompassAccuracy.UNRELIABLE
            else -> currentAccuracy
        }
    }

    private fun lowPassVec(input: FloatArray, output: FloatArray, initialized: Boolean, alpha: Float) {
        if (!initialized) {
            System.arraycopy(input, 0, output, 0, minOf(input.size, output.size))
            return
        }
        for (i in 0 until minOf(input.size, output.size)) {
            output[i] = output[i] + alpha * (input[i] - output[i])
        }
    }
}
