/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.prayer.motion

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Experimental, rotation-relative motion sequence estimator, not a learned classifier.
 *
 * No labels, pocket choice, participant, or requested count are inputs. A stable
 * reference is acquired automatically and only an ordered bow, upright return,
 * prostration, sit and second prostration confirms the first observed cycle.
 * Static sitting labels are derived from sequence context, never an imagined
 * distinction between almost identical seated sensor windows.
 *
 * All angular comparisons use dot products, avoiding the +/-180 degree boundary.
 * This does not establish reliability for every placement or non-prayer activity.
 */
class RelativeSalahMotionDetector {
    enum class Posture { UPRIGHT, BOWED, PROSTRATING, BETWEEN_PROSTRATIONS, SEATED_AFTER_CYCLE }
    private enum class Stage { ACQUIRE, BOW, RETURN, PROSTRATE, SIT, SECOND_PROSTRATION, NEXT_CYCLE }

    private data class Vector(val x: Double, val y: Double, val z: Double) {
        operator fun plus(other: Vector) = Vector(x + other.x, y + other.y, z + other.z)
        operator fun minus(other: Vector) = Vector(x - other.x, y - other.y, z - other.z)
        operator fun times(scale: Double) = Vector(x * scale, y * scale, z * scale)
        fun dot(other: Vector) = x * other.x + y * other.y + z * other.z
        fun norm() = sqrt(dot(this))
        fun unit() = this * (1.0 / norm())
        fun angle(other: Vector) = acos((dot(other) / (norm() * other.norm())).coerceIn(-1.0, 1.0)) * 180.0 / PI
    }

    private var stage = Stage.ACQUIRE
    private var upright: Vector? = null
    private var standingBeforeBow: Vector? = null
    private var alternativeStanding: Vector? = null
    private var bow: Vector? = null
    private var firstProstration: Vector? = null
    private var secondProstration: Vector? = null
    private var prostrationFamily: Vector? = null
    private var seatedReference: Vector? = null
    private var candidate: Vector? = null
    private var candidateCount = 0
    private var candidateSince = 0L
    private var lastTimestamp = 0L
    private var orderedCycleStartedAt = 0L
    private var refineUprightOnce = false

    var completedCycles = 0
        private set
    var hasOrderedBow = false
        private set
    val hasDetectedPrayer get() = completedCycles > 0
    val isTracking get() = upright != null
    /** A plausible floor candidate is still earning its hold; never a counted pose. */
    val isSettlingFloor: Boolean get() {
        val direction = candidate ?: return false
        val reference = upright ?: return false
        val distance = reference.angle(direction)
        val bowDistance = bow?.let(reference::angle) ?: return false
        val floor = distance in maxOf(12.0, bowDistance * 1.2)..50.0 &&
            (if (completedCycles > 0) prostrationFamily?.angle(direction)?.let { it <= 25.0 && it < distance } == true
            else bow?.angle(direction)?.let { it >= 8.0 } == true)
        return floor && when (stage) {
            Stage.PROSTRATE -> true
            Stage.SECOND_PROSTRATION -> firstProstration?.angle(direction)?.let { it <= 20.0 } == true &&
                seatedReference?.angle(direction)?.let { it >= 25.0 } == true
            else -> false
        }
    }

    fun reset() {
        stage = Stage.ACQUIRE
        upright = null
        standingBeforeBow = null
        alternativeStanding = null
        bow = null
        firstProstration = null
        secondProstration = null
        prostrationFamily = null
        seatedReference = null
        candidate = null
        candidateCount = 0
        candidateSince = 0
        lastTimestamp = 0
        orderedCycleStartedAt = 0
        refineUprightOnce = false
        completedCycles = 0
        hasOrderedBow = false
    }

    fun diagnosticSummary(): String =
        "relative_stage=$stage tracking=$isTracking candidate_windows=$candidateCount cycles=$completedCycles"

    /** Acceleration includes gravity in m/s²; gyroRms is rad/s, not magnitude of mean gyro. */
    fun detect(timestampMs: Long, ax: Double, ay: Double, az: Double, gyroRms: Double): Posture? {
        if (timestampMs <= 0 || listOf(ax, ay, az, gyroRms).any { !it.isFinite() } || gyroRms < 0) {
            reset()
            return null
        }
        if (timestampMs == lastTimestamp) return null
        if (lastTimestamp != 0L && (timestampMs < lastTimestamp || timestampMs - lastTimestamp > 2_000)) reset()
        // Do not join a forgotten, unconfirmed bow to unrelated floor activity
        // minutes later merely because the phone kept supplying a stable hold.
        if (completedCycles == 0 && orderedCycleStartedAt != 0L && timestampMs - orderedCycleStartedAt > 120_000) reset()
        lastTimestamp = timestampMs
        val gravity = Vector(ax, ay, az)
        if (gyroRms > .27 || gravity.norm() !in 9.3..10.3) {
            candidate = null
            candidateCount = 0
            return null
        }
        val direction = gravity.unit()
        val previous = candidate
        val reference = upright
        val bowed = bow
        val minimumBow = if (completedCycles > 0) 1.5 else 3.0
        // Bowing and the upright return can be closer than the permitted pocket
        // wobble. Do not average the two sides of that transition into one hold.
        val crossedReturnBoundary = stage == Stage.RETURN && previous != null && bowed != null &&
            previous.angle(bowed) < 1.5 && direction.angle(bowed) >= 1.5
        // Likewise, a slow bow must start its own hold rather than being averaged
        // together with the preceding upright hold just because both are low-spin.
        val crossedBowBoundary = stage == Stage.BOW && previous != null && reference != null &&
            previous.angle(reference) < minimumBow && direction.angle(reference) in minimumBow..18.0
        // Allow normal low-spin leg/pocket wobble during the brief return to
        // upright. A three-degree plateau repeatedly discarded that real hold.
        if (previous == null || crossedReturnBoundary || crossedBowBoundary || previous.angle(direction) > 5.0) {
            candidate = direction
            candidateCount = 1
            candidateSince = timestampMs
        } else {
            candidateCount++
            candidate = (previous + (direction - previous) * (1.0 / candidateCount)).unit()
        }
        if (timestampMs - candidateSince < 800) return null
        return advance(requireNotNull(candidate), timestampMs)
    }

    private fun advance(direction: Vector, timestampMs: Long): Posture? {
        val reference = upright
        if (reference == null) {
            return acquireReference(direction)
        }
        val distance = reference.angle(direction)
        val bowDistance = bow?.let(reference::angle) ?: 0.0
        val bowDeparture = bow?.angle(direction) ?: 0.0
        val continuing = completedCycles > 0
        val minimumBow = if (continuing) 1.5 else 3.0
        // A pocket can settle sideways after a bow. Requiring a near-exact return
        // to its old direction lost a stable upright hold and split a real session.
        // Accept a distinct held return progressing toward upright within a bounded
        // cone, never a direct jump from bow to prostration (minimum 12 degrees).
        val returnedWithDrift = distance <= 10.0 && bowDeparture >= 4.0 &&
            bowDistance - distance >= maxOf(1.5, bowDistance * .15)
        // Once a complete ordered cycle establishes the floor families, later
        // bows may be shallow and a distinct return can drift sideways rather
        // than approach the old standing direction. The bow itself must never
        // satisfy its own return, even when it is inside the old four-degree cone.
        val minimumReturnDeparture = if (continuing) maxOf(1.5, minOf(3.0, bowDistance * .4)) else 1.5
        val returned = bowDeparture >= minimumReturnDeparture &&
            (distance <= maxOf(4.0, bowDistance * .6) || returnedWithDrift || (continuing && distance <= 12.0))
        // A phone in a trouser pocket can move sideways in prostration, opposite
        // the bow's lateral direction. Require a separate held displacement,
        // then corroborate it with a distinct sit and matching second floor hold.
        val distinctInitialFloor = bowDeparture >= 8.0
        val prostrating = distance in maxOf(12.0, bowDistance * 1.2)..50.0 &&
            (if (continuing) prostrationFamily?.angle(direction)?.let { it <= 25.0 && it < distance } == true else distinctInitialFloor)
        val settledStanding = standingBeforeBow?.let { standing ->
            standing.angle(reference) >= 8.0 && standing.angle(direction) <= 6.0 &&
                (prostrationFamily?.angle(direction)?.let { it > standing.angle(direction) + 5.0 } != false)
        } == true
        // Learn the seated family from the first intervening sit. A large angle
        // from standing alone also describes putting the phone flat on a desk.
        val seated = distance >= 38.0 && (seatedReference?.angle(direction)?.let { it <= 45.0 } != false)
        return when (stage) {
            Stage.ACQUIRE -> null
            Stage.BOW -> when {
                distance in minimumBow..18.0 -> {
                    refineUprightOnce = false
                    bow = direction
                    standingBeforeBow = reference
                    alternativeStanding = null
                    orderedCycleStartedAt = timestampMs
                    hasOrderedBow = true
                    stage = Stage.RETURN
                    Posture.BOWED
                }
                distance <= 3.0 -> {
                    // The first 800ms after rising can still contain pocket
                    // settling. Refine once from the longer, clearly upright
                    // hold, then freeze it so a slow bow is not learned away.
                    if (refineUprightOnce && timestampMs - candidateSince >= 2_000) {
                        upright = direction
                        refineUprightOnce = false
                    }
                    Posture.UPRIGHT
                }
                // The first hold may have been the phone resting before it was
                // pocketed. Reacquire before any ordered bow, not during a cycle.
                !hasOrderedBow && completedCycles == 0 && distance > 18.0 && timestampMs - candidateSince >= 2_000 -> {
                    acquireReference(direction)
                }
                else -> null
            }
            Stage.RETURN -> when {
                returned -> {
                    // Carry the observed return frame forward, rather than making
                    // the remaining cycle inherit the earlier pocket alignment.
                    upright = direction
                    alternativeStanding = null
                    stage = Stage.PROSTRATE
                    Posture.UPRIGHT
                }
                // Retain both interpretations of a long, unconfirmed setup
                // tilt. A genuine long bow can still return to the old frame
                // through the branch above; a later distinct bow can instead
                // establish the long-held frame as standing, without manual
                // pocket selection or throwing away an already counted cycle.
                completedCycles == 0 && alternativeStanding?.angle(direction)?.let { it in 3.0..18.0 } == true -> {
                    upright = alternativeStanding
                    standingBeforeBow = alternativeStanding
                    bow = direction
                    alternativeStanding = null
                    orderedCycleStartedAt = timestampMs
                    Posture.BOWED
                }
                // A phone held/tilted before being pocketed is not a completed
                // bow. Discard that unconfirmed candidate and acquire the new
                // stable frame rather than requiring a manual restart.
                completedCycles == 0 && distance > 45.0 && timestampMs - candidateSince >= 2_000 -> acquireReference(direction)
                bow?.angle(direction)?.let { it <= 3.0 } == true -> {
                    if (completedCycles == 0 && timestampMs - candidateSince >= 15_000) alternativeStanding = direction
                    Posture.BOWED
                }
                else -> null
            }
            Stage.PROSTRATE -> when {
                // A shallow bow can contain a temporary sideways plateau that
                // satisfies the bounded return cone before the actual return.
                // Recover the clearly standing frame instead of timing out just
                // as the first real floor hold settles in the next window.
                settledStanding -> {
                    upright = direction
                    Posture.UPRIGHT
                }
                prostrating -> {
                    firstProstration = direction
                    stage = Stage.SIT
                    Posture.PROSTRATING
                }
                returned -> Posture.UPRIGHT
                else -> null
            }
            Stage.SIT -> when {
                // The broad angle regions overlap. A single held phone tilt
                // must not become prostration -> sit -> second prostration on
                // successive 100ms callbacks without distinct physical holds.
                seated && firstProstration?.angle(direction)?.let { it >= 25.0 } == true -> {
                    if (seatedReference == null) seatedReference = direction
                    stage = Stage.SECOND_PROSTRATION
                    Posture.BETWEEN_PROSTRATIONS
                }
                firstProstration?.angle(direction)?.let { it <= 12.0 } == true -> Posture.PROSTRATING
                else -> null
            }
            Stage.SECOND_PROSTRATION -> when {
                prostrating && firstProstration?.angle(direction)?.let { it <= 20.0 } == true &&
                    seatedReference?.angle(direction)?.let { it >= 25.0 } == true -> {
                    completedCycles++
                    secondProstration = direction
                    prostrationFamily = firstProstration
                    stage = Stage.NEXT_CYCLE
                    Posture.PROSTRATING
                }
                seated -> Posture.BETWEEN_PROSTRATIONS
                else -> null
            }
            Stage.NEXT_CYCLE -> when {
                // Carry a settled lateral pocket shift into the next standing
                // frame, without calling either of the two floor holds upright.
                distance <= 15.0 && firstProstration?.angle(direction)?.let { it >= 8.0 } == true &&
                    secondProstration?.angle(direction)?.let { it >= 8.0 } == true &&
                    seatedReference?.angle(direction)?.let { it >= 25.0 } == true -> {
                    upright = direction
                    refineUprightOnce = true
                    bow = null
                    firstProstration = null
                    stage = Stage.BOW
                    Posture.UPRIGHT
                }
                seated -> Posture.SEATED_AFTER_CYCLE
                firstProstration?.angle(direction)?.let { it <= 20.0 } == true -> Posture.PROSTRATING
                else -> null
            }
        }
    }

    private fun acquireReference(direction: Vector): Posture {
        upright = direction
        standingBeforeBow = null
        alternativeStanding = null
        bow = null
        firstProstration = null
        secondProstration = null
        prostrationFamily = null
        seatedReference = null
        hasOrderedBow = false
        orderedCycleStartedAt = 0
        refineUprightOnce = true
        stage = Stage.BOW
        return Posture.UPRIGHT
    }
}
