package com.starception.submission.prayer.motion

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Contract-3 candidate statistics; never change the input of a contract-2 model in place. */
object CircularAngleStatistics {
    data class Statistics(val meanDegrees: Double, val varianceDegreesSquared: Double, val rangeDegrees: Double)

    fun calculate(degrees: DoubleArray): Statistics {
        require(degrees.isNotEmpty() && degrees.all { it.isFinite() })
        val sorted = degrees.map { it.mod(360.0) }.sorted()
        var largestGap = -1.0
        var gapIndex = 0
        for (i in sorted.indices) {
            val next = if (i == sorted.lastIndex) sorted[0] + 360 else sorted[i + 1]
            val gap = next - sorted[i]
            if (gap > largestGap) { largestGap = gap; gapIndex = i }
        }
        val range = (360.0 - largestGap).coerceIn(0.0, 360.0)
        val sine = degrees.sumOf { sin(it * PI / 180) }
        val cosine = degrees.sumOf { cos(it * PI / 180) }
        val mean = if (sine * sine + cosine * cosine > 1e-12) atan2(sine, cosine) * 180 / PI
            else (sorted[(gapIndex + 1) % sorted.size] + range / 2 + 180).mod(360.0) - 180
        val variance = degrees.sumOf {
            val difference = (it - mean + 180).mod(360.0) - 180
            difference * difference
        } / degrees.size
        return Statistics(mean, variance, range)
    }
}
