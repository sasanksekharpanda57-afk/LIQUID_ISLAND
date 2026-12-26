package com.liquidisland.app.modules

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.liquidisland.app.util.SafeLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Battery-safe rotation vector sensor feeding subtle gyroscope specular highlight shifts
 * to the Liquid Glass shader.
 *
 * Pre-allocates matrices/arrays to avoid per-event heap allocations, and strictly unregisters
 * whenever the island is collapsed/idle, in a non-Liquid-Glass mode, or when the screen turns off.
 */
object GyroSpecularSensor {
    private const val TAG = "GyroSpecularSensor"
    private const val SMOOTHING_ALPHA = 0.16f
    private const val MIN_EMIT_DELTA = 0.008f
    private const val MAX_TILT_RAD = 0.65f

    private val _tilt = MutableStateFlow(0f to 0f)
    val tilt: StateFlow<Pair<Float, Float>> = _tilt.asStateFlow()

    // Pre-allocated buffers: zero heap allocation inside onSensorChanged
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private var sensorManager: SensorManager? = null
    private var rotationSensor: Sensor? = null
    private var isRegistered = false
    private var smoothX = 0f
    private var smoothY = 0f
    private var lastEmittedX = 0f
    private var lastEmittedY = 0f

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
            try {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                // orientationAngles[1] = pitch, orientationAngles[2] = roll
                val rawX = clampNormalized(orientationAngles[2] / MAX_TILT_RAD)
                val rawY = clampNormalized(orientationAngles[1] / MAX_TILT_RAD)

                smoothX += (rawX - smoothX) * SMOOTHING_ALPHA
                smoothY += (rawY - smoothY) * SMOOTHING_ALPHA

                if (abs(smoothX - lastEmittedX) >= MIN_EMIT_DELTA ||
                    abs(smoothY - lastEmittedY) >= MIN_EMIT_DELTA
                ) {
                    lastEmittedX = smoothX
                    lastEmittedY = smoothY
                    _tilt.value = smoothX to smoothY
                }
            } catch (_: Throwable) {
                // Never allow sensor math quirks to crash the overlay
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Enables or disables sensor listening. Safe to call repeatedly on state changes.
     */
    fun setActive(context: Context, active: Boolean) {
        if (active) {
            registerSafely(context.applicationContext)
        } else {
            unregisterSafely()
        }
    }

    private fun registerSafely(context: Context) {
        if (isRegistered) return
        try {
            val sm = sensorManager
                ?: (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
                ?: return
            sensorManager = sm

            val sensor = rotationSensor ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
            rotationSensor = sensor

            val ok = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            isRegistered = ok
            if (ok) {
                SafeLog.d(TAG, "TYPE_ROTATION_VECTOR registered at SENSOR_DELAY_UI")
            }
        } catch (t: Throwable) {
            isRegistered = false
            SafeLog.w(TAG, "Failed registering rotation vector sensor", t)
        }
    }

    fun unregisterSafely() {
        if (!isRegistered) return
        try {
            sensorManager?.unregisterListener(listener)
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Error unregistering rotation vector sensor", t)
        } finally {
            isRegistered = false
            smoothX = 0f
            smoothY = 0f
            lastEmittedX = 0f
            lastEmittedY = 0f
            _tilt.value = 0f to 0f
        }
    }

    internal fun clampNormalized(raw: Float): Float {
        if (!raw.isFinite()) return 0f
        return raw.coerceIn(-1f, 1f)
    }
}
