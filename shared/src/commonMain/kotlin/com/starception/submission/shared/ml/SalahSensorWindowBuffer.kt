package com.starception.submission.shared.ml

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Serial-queue-confined portable counterpart of Android's bounded timestamp windower. */
internal class SalahSensorWindowBuffer {
    private data class Point(val time: Long, val x: Float, val y: Float, val z: Float)
    data class Window(val sensorTimestampNs: Long, val accelX: FloatArray, val accelY: FloatArray,
        val accelZ: FloatArray, val gyroX: FloatArray, val gyroY: FloatArray, val gyroZ: FloatArray, val centerSkewNs: Long) {
        fun asSample(wallAnchorMs: Long, sensorAnchorNs: Long, sessionId: String): SalahDataSample {
            val ax = accelX.average(); val ay = accelY.average(); val az = accelZ.average()
            val gx = gyroX.average(); val gy = gyroY.average(); val gz = gyroZ.average()
            return SalahDataSample(wallAnchorMs + (sensorTimestampNs - sensorAnchorNs) / 1_000_000,
                sessionId, SalahPosture.NOT_PRAYING, accelX, accelY, accelZ, gyroX, gyroY, gyroZ,
                (atan2(ay, az) * 180 / kotlin.math.PI).toFloat(), (atan2(ax, az) * 180 / kotlin.math.PI).toFloat(),
                sqrt(ax * ax + ay * ay + az * az).toFloat(), sqrt(gx * gx + gy * gy + gz * gz).toFloat(),
                collectionMode = "live", labelSource = "unclassified", sensorPlatform = "ios_core_motion",
                sensorTimestampNs = sensorTimestampNs)
        }
    }
    private val accel = ArrayDeque<Point>(); private val gyro = ArrayDeque<Point>()
    private var lastAccel = 0L; private var lastGyro = 0L
    var droppedSamples = 0L; private set
    var staleSamples = 0L; private set
    val pendingAccel get() = accel.size
    val pendingGyro get() = gyro.size
    fun reset() { accel.clear(); gyro.clear(); lastAccel = 0; lastGyro = 0; droppedSamples = 0; staleSamples = 0 }
    fun addAccelerometer(t: Long, x: Float, y: Float, z: Float, arrival: Long) = offer(true, t, x, y, z, arrival)
    fun addGyroscope(t: Long, x: Float, y: Float, z: Float, arrival: Long) = offer(false, t, x, y, z, arrival)
    private fun offer(isAccel: Boolean, time: Long, x: Float, y: Float, z: Float, arrival: Long): Window? {
        trimOld(accel, arrival); trimOld(gyro, arrival)
        if (!x.isFinite() || !y.isFinite() || !z.isFinite() || time <= 0 || time > arrival + 20_000_000) { droppedSamples++; return null }
        if (arrival - time > MAX_AGE_NS) { staleSamples++; return null }
        val previous = if (isAccel) lastAccel else lastGyro
        if (previous != 0L && time - previous < 18_000_000) return null
        if (isAccel) lastAccel = time else lastGyro = time
        val queue = if (isAccel) accel else gyro
        queue.addLast(Point(time, x, y, z))
        while (queue.size > 32) { queue.removeFirst(); droppedSamples++ }
        while (accel.size >= 5 && gyro.size >= 5) {
            val a = accel.take(5); val g = gyro.take(5)
            if (a.last().time - a.first().time !in 60_000_000L..160_000_000L) { accel.removeFirst(); droppedSamples++; continue }
            if (g.last().time - g.first().time !in 60_000_000L..160_000_000L) { gyro.removeFirst(); droppedSamples++; continue }
            val skew = a[2].time - g[2].time
            if (abs(skew) > 10_000_000) { (if (skew < 0) accel else gyro).removeFirst(); droppedSamples++; continue }
            repeat(5) { accel.removeFirst(); gyro.removeFirst() }
            return Window((a[2].time + g[2].time) / 2,
                a.map { it.x }.toFloatArray(), a.map { it.y }.toFloatArray(), a.map { it.z }.toFloatArray(),
                g.map { it.x }.toFloatArray(), g.map { it.y }.toFloatArray(), g.map { it.z }.toFloatArray(), abs(skew))
        }
        return null
    }
    private fun trimOld(queue: ArrayDeque<Point>, arrival: Long) {
        while (queue.isNotEmpty() && arrival - queue.first().time > MAX_AGE_NS) { queue.removeFirst(); staleSamples++ }
    }
    companion object {
        private const val MAX_AGE_NS = 500_000_000L
        fun isCurrent(time: Long, now: Long) = now - time in 0L..MAX_AGE_NS
        // CoreMotion reports gravitational acceleration in g; Android reports
        // specific force in m/s², with the opposite static-gravity sign.
        fun coreMotionAcceleration(valueInG: Double): Float = (-valueInG * 9.80665).toFloat()
    }
}
