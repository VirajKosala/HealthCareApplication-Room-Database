package com.example.healthcare.ui.steps

import android.content.Context
import android.content.SharedPreferences
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Simple manager that uses the hardware TYPE_STEP_COUNTER to compute today's steps.
 * It keeps a daily baseline (first counter value of the day) and reports (current - baseline).
 */
class StepCounterManager(
    private val context: Context,
    private val onStepsUpdated: (Int) -> Unit
) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val stepCounter: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val stepDetector: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val linearAcc: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ayubo_prefs", Context.MODE_PRIVATE)

    private fun todayKey(): String = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())

    val isAvailable: Boolean get() = (stepCounter != null) || (stepDetector != null) || (linearAcc != null) || (accelerometer != null)

    fun start() {
        if (stepCounter != null) {
            sensorManager?.registerListener(this, stepCounter, SensorManager.SENSOR_DELAY_NORMAL)
        }
        if (stepDetector != null) {
            sensorManager?.registerListener(this, stepDetector, SensorManager.SENSOR_DELAY_NORMAL)
        }
        // Always listen to accel sources, but we'll gate counting based on hardware activity
        if (linearAcc != null) {
            sensorManager?.registerListener(this, linearAcc, SensorManager.SENSOR_DELAY_GAME)
        } else if (accelerometer != null) {
            sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_STEP_COUNTER) {
            val totalCounter = event.values.firstOrNull()?.toInt() ?: return
            lastHwEventAt = System.currentTimeMillis()
            val day = todayKey()
            val baseKey = "steps_base_$day"
            val base = prefs.getInt(baseKey, Int.MIN_VALUE)
            val baseline = if (base == Int.MIN_VALUE) {
                prefs.edit().putInt(baseKey, totalCounter).apply()
                totalCounter
            } else base
            var todaySteps = totalCounter - baseline
            if (todaySteps < 0) {
                // Counter was reset (reboot). Reset baseline to current counter.
                prefs.edit().putInt(baseKey, totalCounter).apply()
                todaySteps = 0
            }
            prefs.edit().putInt("steps_${day}", todaySteps).apply()
            onStepsUpdated(todaySteps)
            return
        }

        if (event?.sensor?.type == Sensor.TYPE_STEP_DETECTOR) {
            val day = todayKey()
            val key = "steps_det_${day}"
            val current = prefs.getInt(key, 0) + 1
            prefs.edit().putInt(key, current).apply()
            // Also mirror into generic today key so UI reads the same
            prefs.edit().putInt("steps_${day}", current).apply()
            onStepsUpdated(current)
            lastHwEventAt = System.currentTimeMillis()
            return
        }

        // ---- Accelerometer / Linear Acc fallback ----
        val type = event?.sensor?.type
        if (type == Sensor.TYPE_LINEAR_ACCELERATION || type == Sensor.TYPE_ACCELEROMETER) {
            val ax = event.values.getOrNull(0) ?: 0f
            val ay = event.values.getOrNull(1) ?: 0f
            val az = event.values.getOrNull(2) ?: 0f
            val magnitude = if (type == Sensor.TYPE_LINEAR_ACCELERATION) {
                // Already gravity-removed
                kotlin.math.sqrt(ax * ax + ay * ay + az * az)
            } else {
                // High-pass filter to remove gravity
                applyHighPass(ax, ay, az)
            }
            // Only use accelerometer fallback if hardware sensors are absent, or have been silent for a while
            val noHardware = (stepCounter == null && stepDetector == null)
            val hwSilent = (System.currentTimeMillis() - lastHwEventAt) > 10_000
            if (noHardware || hwSilent) {
                processAccelMagnitude(magnitude)
            }
            return
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) { /* no-op */ }

    // --- Accelerometer fallback internals ---
    private var hpPrev = floatArrayOf(0f, 0f, 0f)
    private var lpPrev = floatArrayOf(0f, 0f, 0f)
    private val hpAlpha = 0.9f // high-pass filter factor
    private var lastStepAt = 0L
    private var lastHwEventAt = 0L
    private var accelStepCountToday = 0

    private fun applyHighPass(x: Float, y: Float, z: Float): Float {
        // Remove gravity using simple high-pass via low-pass subtraction
        // lp_n = alpha*lp_{n-1} + (1-alpha)*x
        val a = 0.8f
        lpPrev[0] = a * lpPrev[0] + (1 - a) * x
        lpPrev[1] = a * lpPrev[1] + (1 - a) * y
        lpPrev[2] = a * lpPrev[2] + (1 - a) * z
        val hx = x - lpPrev[0]
        val hy = y - lpPrev[1]
        val hz = z - lpPrev[2]
        return kotlin.math.sqrt(hx * hx + hy * hy + hz * hz)
    }

    private fun processAccelMagnitude(mag: Float) {
        // Simple peak detection with debounce
        val now = System.currentTimeMillis()
        val minStepIntervalMs = 300 // slightly more sensitive
        val threshold = 0.8f // slightly more sensitive threshold

        if (mag > threshold && (now - lastStepAt) > minStepIntervalMs) {
            lastStepAt = now
            val day = todayKey()
            // Reset daily cache if day changed
            if (prefs.getString("accel_day", null) != day) {
                accelStepCountToday = 0
                prefs.edit().putString("accel_day", day).apply()
            }
            accelStepCountToday += 1
            prefs.edit().putInt("steps_${day}", accelStepCountToday).apply()
            onStepsUpdated(accelStepCountToday)
        }
    }
}

