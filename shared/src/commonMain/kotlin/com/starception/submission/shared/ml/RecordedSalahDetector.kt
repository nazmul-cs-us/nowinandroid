package com.starception.submission.shared.ml

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Offline pocket-motion estimator, confined to one worker. Unlike the live detector,
 * replay can wait for the end of a hold and compare both prostrations before deciding.
 * The only inputs are Core Motion acceleration in g and the sample's wall time.
 */
class RecordedSalahDetector {
    class Estimate(val startedAt: Long, val rakahs: Int)
    private data class Direction(val x: Double, val y: Double, val z: Double) {
        fun angle(other: Direction) =
            acos((x * other.x + y * other.y + z * other.z).coerceIn(-1.0, 1.0)) * 180 / PI
    }
    // acos can turn an exact 5° hold into 4.999999999999992°.
    private fun Double.belowDegrees(minimum: Double) = this < minimum - 1e-9

    private class Hold(val start: Long, var end: Long, val direction: Direction)
    private val holds = ArrayDeque<Hold>()
    private val estimates = mutableListOf<Estimate>()
    private var candidate: Hold? = null
    private var last = 0L
    private var n = 0
    private var x = 0.0
    private var y = 0.0
    private var z = 0.0
    private var squares = 0.0
    private var firstBow = 0L
    private var lastFloor: Hold? = null
    private var seat: Direction? = null
    private var cycles = 0
    private var seated = false

    fun sample(timeMs: Long, gx: Double, gy: Double, gz: Double) {
        if (timeMs <= last) return
        if (last != 0L && timeMs - last > 1_200) endSegment()
        last = timeMs
        x += gx
        y += gy
        z += gz
        squares += gx * gx + gy * gy + gz * gz
        if (++n < 5) return
        val length = sqrt(x * x + y * y + z * z)
        val norm = length / n
        val variance = squares / n - norm * norm
        val direction = if (norm in .94..1.06 && variance <= .0036) Direction(x / length, y / length, z / length) else null
        clearWindow()
        val previous = candidate
        if (direction != null && previous != null && previous.direction.angle(direction) <= 4.0) {
            previous.end = timeMs
        } else {
            flushHold()
            if (direction != null) candidate = Hold(timeMs, timeMs, direction)
        }
    }

    private fun clearWindow() {
        n = 0
        x = 0.0
        y = 0.0
        z = 0.0
        squares = 0.0
    }

    private fun flushHold() {
        val hold = candidate ?: return
        candidate = null
        if (hold.end - hold.start < 800) return
        val prior = holds.lastOrNull()
        // Preserve a 5° bow, or a 4° return toward a recent standing
        // direction. Merge smaller pocket shifts within a single hold.
        val earlier = holds.getOrNull(holds.size - 2)
        val possibleReturn = earlier != null && earlier.direction.angle(hold.direction) <= 10 &&
            !earlier.direction.angle(holds.last().direction).belowDegrees(5.0)
        val mergeAngle = if (possibleReturn) 4.0 else 5.0
        if (prior != null && hold.start - prior.end < 2_500 &&
            prior.direction.angle(hold.direction).belowDegrees(mergeAngle)) {
            prior.end = hold.end
            return
        }
        val floor = lastFloor
        if (floor != null && hold.start - floor.end > 120_000) finishSequence()
        if (floor != null && hold.start - floor.end in 0..10_000 && seat?.angle(hold.direction)?.let { it <= 20 } == true) {
            seated = true
        }
        holds.addLast(hold)
        if (holds.size < 6) return
        val standing = holds.removeFirst()
        val (bow, rise, first, sit, second) = holds
        // Require an ordered bow and return, then matching floor positions
        // separated by a distinct seated hold. Relative angles tolerate pocket rotation.
        if (!startsCycle(standing, bow, rise, first) || second.start - bow.start !in 6_000..90_000 ||
            standing.direction.angle(sit.direction) < 35 ||
            first.direction.angle(sit.direction) < 30 || second.direction.angle(sit.direction) < 30 ||
            first.direction.angle(second.direction) > 18) return
        if (floor != null && (bow.start - floor.end > 120_000 || floor.direction.angle(second.direction) > 25)) {
            finishSequence()
        }
        if (cycles == 0) firstBow = bow.start
        cycles++
        lastFloor = second
        seat = sit.direction
        seated = false
        holds.clear()
    }

    private fun startsCycle(standing: Hold, bow: Hold, rise: Hold, first: Hold): Boolean {
        val up = standing.direction
        val bowAngle = up.angle(bow.direction)
        return bow.start - standing.end <= 10_000 &&
            !bowAngle.belowDegrees(5.0) && bowAngle <= 40.0 && up.angle(rise.direction) <= 10 &&
            !bow.direction.angle(rise.direction).belowDegrees(4.0) && up.angle(first.direction) in 12.0..60.0
    }

    private fun finishSequence() {
        if (seated && cycles in 2..4) estimates.add(Estimate(firstBow, cycles))
        lastFloor = null
        seat = null
        cycles = 0
        seated = false
    }

    private fun endSegment() {
        flushHold()
        finishSequence()
        holds.clear()
        clearWindow()
    }

    fun finish(): List<Estimate> {
        endSegment()
        return estimates.toList().also { estimates.clear() }
    }
}
