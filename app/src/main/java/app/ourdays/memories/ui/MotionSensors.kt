package app.ourdays.memories.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Listens for physical phone shakes via the accelerometer (zero Android permissions needed).
 * Emits normalized shake impulses (> 0f) to [onImpulse] whenever acceleration exceeds [threshold].
 */
@Composable
fun ShakeListener(
    enabled: Boolean,
    threshold: Float = 2.6f,
    minGapMs: Long = 90L,
    onImpulse: (Float) -> Unit,
) {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onImpulse)
    DisposableEffect(context, enabled, threshold, minGapMs) {
        if (!enabled) return@DisposableEffect onDispose {}
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose {}
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return@DisposableEffect onDispose {}
        var lastTime = 0L
        var gravity = 9.81f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val mag = sqrt(x * x + y * y + z * z)
                gravity = gravity * 0.85f + mag * 0.15f
                val delta = abs(mag - gravity)
                val now = System.currentTimeMillis()
                if (delta >= threshold && now - lastTime >= minGapMs) {
                    lastTime = now
                    callback(((delta - threshold) / 9f).coerceIn(0.08f, 0.35f))
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
}

/**
 * Returns a smoothed device tilt vector [Offset] (x = roll left/right, y = pitch up/down), each in -1f..1f.
 * Uses accelerometer gravity orientation so it works reliably on all devices with zero permissions.
 */
@Composable
fun rememberTiltState(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, enabled) {
        if (!enabled) {
            state.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return@DisposableEffect onDispose {}
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return@DisposableEffect onDispose {}
        var sx = 0f
        var sy = 0f
        var baseY: Float? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX = (-event.values[0] / 5.5f).coerceIn(-1f, 1f)
                // Centre pitch around the user's comfortable holding angle on first reading.
                val currentY = event.values[1]
                val anchor = baseY ?: currentY.also { baseY = it }
                val rawY = ((currentY - anchor) / 5.5f).coerceIn(-1f, 1f)
                sx += (rawX - sx) * 0.14f
                sy += (rawY - sy) * 0.14f
                state.value = Offset(sx, sy)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return state
}
