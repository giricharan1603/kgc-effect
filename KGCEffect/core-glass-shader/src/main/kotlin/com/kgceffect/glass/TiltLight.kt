package com.kgceffect.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/**
 * Maps accelerometer x/y (m/s^2) to the specular light direction in the device frame.
 * Cosmetic mapping, tuned by feel: tilting the phone slides the highlight along the glass
 * edges as if a fixed lamp were above-left. Always returns a non-zero, bounded vector.
 */
internal fun tiltToLight(ax: Float, ay: Float): Offset {
    val lx = (-0.6f + (ax / 9.81f) * 0.7f).coerceIn(-1.4f, 0.2f)
    val ly = (-0.8f + ((ay - 6f) / 9.81f) * 0.5f).coerceIn(-1.4f, -0.1f)
    return Offset(lx, ly)
}

/**
 * Optional tilt-driven lighting (FR-10). The sensor is registered only between [start] and
 * [stop]; the host calls those from the lifecycle (foreground only) and skips them entirely
 * in battery saver, "reduce animations", battery tier or when the user turns Motion off.
 * Sensor data is used in RAM only and is never stored or sent anywhere.
 */
class TiltLight(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    /** Read from draw scopes so updates only redraw, never recompose. */
    var direction by mutableStateOf(GlassEnvironment.DEFAULT_LIGHT)
        private set

    private var started = false
    private var primed = false
    private var fx = 0f
    private var fy = 0f

    fun start() {
        val s = accelerometer ?: return
        if (started) return
        started = true
        primed = false
        // SENSOR_DELAY_UI (~16 Hz) is plenty for a soft highlight and keeps GPU redraws low.
        sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (!started) return
        started = false
        sensorManager.unregisterListener(this)
        direction = GlassEnvironment.DEFAULT_LIGHT
    }

    override fun onSensorChanged(event: SensorEvent) {
        val ax = event.values[0]
        val ay = event.values[1]
        if (!primed) {
            fx = ax; fy = ay; primed = true
        } else {
            fx += (ax - fx) * SMOOTHING
            fy += (ay - fy) * SMOOTHING
        }
        val target = tiltToLight(fx, fy)
        // Only publish noticeable changes so a resting phone causes no redraws.
        if (abs(target.x - direction.x) > MIN_DELTA || abs(target.y - direction.y) > MIN_DELTA) {
            direction = target
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val SMOOTHING = 0.12f
        const val MIN_DELTA = 0.025f
    }
}
