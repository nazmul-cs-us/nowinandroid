package com.starception.submission.feature.prayertimes

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.roundToInt

/** No background compass work or stale/uncalibrated "aligned" claims on the Home cover. */
@Composable
internal fun rememberHomeQiblaHeading(enabled: Boolean, coordinates: Pair<Double, Double>?): Double? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val rotation = LocalView.current.display?.rotation ?: Surface.ROTATION_0
    var heading by remember(coordinates, rotation) { mutableStateOf<Double?>(null) }
    DisposableEffect(context, lifecycle, enabled, coordinates, rotation) {
        heading = null
        val location = coordinates?.takeIf {
            it.first.isFinite() && it.second.isFinite() && it.first in -90.0..90.0 && it.second in -180.0..180.0
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (!enabled || location == null || manager == null || sensor == null) {
            return@DisposableEffect onDispose { }
        }
        val declination = GeomagneticField(location.first.toFloat(), location.second.toFloat(), 0f,
            System.currentTimeMillis()).declination
        val matrix = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) {
                    heading = null
                    return
                }
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                val axes = when (rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                if (!SensorManager.remapCoordinateSystem(matrix, axes.first, axes.second, remapped)) return
                SensorManager.getOrientation(remapped, orientation)
                val degrees = Math.toDegrees(orientation[0].toDouble()) + declination
                heading = degrees.mod(360.0).roundToInt().mod(360).toDouble()
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) heading = null
            }
        }
        var registered = false
        fun update() {
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                if (!registered) registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            } else {
                manager.unregisterListener(listener)
                registered = false
                heading = null
            }
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        lifecycle.addObserver(observer)
        update()
        onDispose {
            lifecycle.removeObserver(observer)
            manager.unregisterListener(listener)
        }
    }
    return heading.takeIf { enabled }
}
