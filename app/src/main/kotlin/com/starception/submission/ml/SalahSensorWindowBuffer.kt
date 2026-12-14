package com.starception.submission.ml

import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/** Bounded, timestamp-paired raw input for the 5-sample / ~100ms sensor contract. */
class SalahSensorWindowBuffer {
    private data class Point(val time: Long, val x: Float, val y: Float, val z: Float)
    data class Window(
        val sensorTimestampNs: Long,
        val accelX: FloatArray, val accelY: FloatArray, val accelZ: FloatArray,
        val gyroX: FloatArray, val gyroY: FloatArray, val gyroZ: FloatArray,
        val centerSkewNs: Long,
    ) {
        fun asSample(wallAnchorMs: Long, sensorAnchorNs: Long): SalahDataSample {
            val ax = accelX.average(); val ay = accelY.average(); val az = accelZ.average()
            val gx = gyroX.average(); val gy = gyroY.average(); val gz = gyroZ.average()
            return SalahDataSample(wallAnchorMs + (sensorTimestampNs - sensorAnchorNs) / 1_000_000,
                "live", SalahPosture.NOT_PRAYING, accelX, accelY, accelZ, gyroX, gyroY, gyroZ,
                Math.toDegrees(atan2(ay, az)).toFloat(), Math.toDegrees(atan2(ax, az)).toFloat(),
                sqrt(ax * ax + ay * ay + az * az).toFloat(), sqrt(gx * gx + gy * gy + gz * gz).toFloat())
        }
    }

    private val accel = ArrayDeque<Point>()
    private val gyro = ArrayDeque<Point>()
    private var lastAccel = 0L
    private var lastGyro = 0L
    var droppedSamples = 0L
        private set
    var staleSamples = 0L
        private set
    val pendingAccel: Int @Synchronized get() = accel.size
    val pendingGyro: Int @Synchronized get() = gyro.size

    @Synchronized fun reset() {
        accel.clear(); gyro.clear(); lastAccel = 0L; lastGyro = 0L
        droppedSamples = 0; staleSamples = 0
    }

    @Synchronized fun addAccelerometer(timeNs: Long, x: Float, y: Float, z: Float, arrivalNs: Long): Window? =
        offer(true, timeNs, x, y, z, arrivalNs)

    @Synchronized fun addGyroscope(timeNs: Long, x: Float, y: Float, z: Float, arrivalNs: Long): Window? =
        offer(false, timeNs, x, y, z, arrivalNs)

    private fun offer(isAccel: Boolean, time: Long, x: Float, y: Float, z: Float, arrival: Long): Window? {
        trimOld(accel, arrival); trimOld(gyro, arrival)
        if (!x.isFinite() || !y.isFinite() || !z.isFinite() || time <= 0L || time > arrival + 20_000_000L) {
            droppedSamples++; return null
        }
        if (arrival - time > MAX_AGE_NS) { staleSamples++; return null }
        val previous = if (isAccel) lastAccel else lastGyro
        if (previous != 0L && time - previous < 18_000_000L) return null
        if (isAccel) lastAccel = time else lastGyro = time
        val queue = if (isAccel) accel else gyro
        queue.addLast(Point(time, x, y, z))
        while (queue.size > MAX_PENDING) { queue.removeFirst(); droppedSamples++ }

        while (accel.size >= 5 && gyro.size >= 5) {
            val a = accel.take(5); val g = gyro.take(5)
            val aSpan = a.last().time - a.first().time
            val gSpan = g.last().time - g.first().time
            if (aSpan !in 60_000_000L..160_000_000L) { accel.removeFirst(); droppedSamples++; continue }
            if (gSpan !in 60_000_000L..160_000_000L) { gyro.removeFirst(); droppedSamples++; continue }
            val skew = a[2].time - g[2].time
            if (abs(skew) > 10_000_000L) {
                (if (skew < 0L) accel else gyro).removeFirst(); droppedSamples++; continue
            }
            repeat(5) { accel.removeFirst(); gyro.removeFirst() }
            return Window((a[2].time + g[2].time) / 2,
                a.map { it.x }.toFloatArray(), a.map { it.y }.toFloatArray(), a.map { it.z }.toFloatArray(),
                g.map { it.x }.toFloatArray(), g.map { it.y }.toFloatArray(), g.map { it.z }.toFloatArray(), abs(skew))
        }
        return null
    }

    private fun trimOld(queue: ArrayDeque<Point>, arrival: Long) {
        while (queue.isNotEmpty() && arrival - queue.first.time > MAX_AGE_NS) {
            queue.removeFirst(); staleSamples++
        }
    }

    companion object {
        private const val MAX_PENDING = 32
        private const val MAX_AGE_NS = 500_000_000L
        @JvmStatic fun isCurrent(sensorTimestampNs: Long, nowNs: Long): Boolean =
            nowNs - sensorTimestampNs in 0L..MAX_AGE_NS
    }
}
