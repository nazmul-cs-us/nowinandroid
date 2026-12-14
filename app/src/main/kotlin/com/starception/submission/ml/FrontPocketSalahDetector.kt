package com.starception.submission.ml

import kotlin.math.abs
import kotlin.math.sqrt

/** Counts ordered, held postures for a phone secured in a front trouser pocket. */
internal class FrontPocketSalahDetector(private val targetRakahs: Int = 0) {
    private enum class Pose { UPRIGHT, BOWED, PROSTRATING, SEATED }
    private enum class Stage { START, BOW, RETURN_UPRIGHT, FIRST_SUJUD, SIT, SECOND_SUJUD, BETWEEN_RAKAHS }

    private var stage = Stage.START
    private var standingZ: Double? = null
    private var standingX: Double? = null
    private var xDirection = 1.0
    private var yDirection = 1.0
    private var candidate: Pose? = null
    private var candidateSince = 0L
    private var lastWindow = 0L
    private var acceptedPose: Pose? = null
    private var acceptedPosture: SalahPosture? = null

    var completedRakahs = 0
        private set
    var hasDetectedPrayer = false
        private set
    var hasOrderedBow = false
        private set
    val isTracking: Boolean get() = standingZ != null

    /** Read-only diagnostics; never used as posture or training evidence. */
    fun diagnosticSummary(): String =
        "stage=$stage tracking=$isTracking candidate=$candidate accepted=$acceptedPose " +
            "baseline_x=$standingX baseline_z=$standingZ cycles=$completedRakahs"

    fun reset() {
        stage = Stage.START
        standingZ = null
        standingX = null
        candidate = null
        candidateSince = 0L
        lastWindow = 0L
        acceptedPose = null
        acceptedPosture = null
        completedRakahs = 0
        hasDetectedPrayer = false
        hasOrderedBow = false
    }

    fun detect(sample: SalahDataSample): SalahPosture? {
        val timestamp = sample.timestamp
        if (lastWindow != 0L && timestamp <= lastWindow) return null
        // A long missing stretch is not evidence that the preceding posture continued.
        if (lastWindow != 0L && timestamp - lastWindow > 2_000) {
            reset()
        }
        lastWindow = timestamp

        if (listOf(sample.accelX, sample.accelY, sample.accelZ, sample.gyroX, sample.gyroY, sample.gyroZ)
                .any { it.isEmpty() || it.any { value -> !value.isFinite() } }) return null
        val rawX = sample.accelX.average()
        val rawY = sample.accelY.average()
        val rawZ = sample.accelZ.average()
        if (!isTracking) {
            // Learn the phone's axis signs, not a user-selected pocket setting.
            // Only a plausible upright, leg-aligned hold can seed this path.
            if (abs(rawX) !in .5..6.0 || abs(rawY) < 8.0 || abs(rawZ) > 2.0) {
                candidate = null
                return null
            }
            xDirection = if (rawX < 0) 1.0 else -1.0
            yDirection = if (rawY < 0) 1.0 else -1.0
        }
        val x = rawX * xDirection
        val y = rawY * yDirection
        val z = rawZ * xDirection * yDirection
        val spin = sqrt(sample.gyroX.meanSquare() + sample.gyroY.meanSquare() + sample.gyroZ.meanSquare())
        val pose = if (spin <= 0.27 && sqrt(x * x + y * y + z * z) in 9.3..10.3) {
            classify(x, y, z)
        } else {
            null
        }
        if (pose != candidate) {
            candidate = pose
            candidateSince = timestamp
        }
        if (pose == null) return null
        if (pose == acceptedPose) return acceptedPosture
        if (timestamp - candidateSince < 800) return null

        val posture = advance(pose, x, z) ?: return null
        acceptedPose = pose
        acceptedPosture = posture
        return posture
    }

    private fun classify(x: Double, y: Double, z: Double): Pose? {
        // In this placement the two sujud holds tilt the phone in the opposite
        // direction to the intervening sit. Bowing mainly changes the z axis.
        // The two prostrations need not have the same absolute X value. Use the
        // displacement from this session's standing pose instead of X > 0.60.
        val baselineX = standingX
        if (baselineX != null && x > maxOf(-1.5, baselineX + 2.0) && y < -8.5) return Pose.PROSTRATING
        // A final seated hold can place most gravity on X with Z near zero.
        // Requiring Z < -3.5 lost that valid seated orientation entirely.
        if (x < -6.0 && y > -6.5) return Pose.SEATED
        if (x >= -0.5 || y >= -8.2) return null

        val baseline = standingZ ?: return Pose.UPRIGHT.takeIf { z in -1.0..2.0 }
        val zDrop = baseline - z
        val xShift = x - (standingX ?: x)
        return when {
            // A shallower bow can move X and Z together without crossing the old
            // Z-only threshold. Require both changes for the additional branch.
            zDrop > .65 || (zDrop > .4 && xShift > .55) -> Pose.BOWED
            abs(z - baseline) <= 0.65 -> Pose.UPRIGHT
            else -> null
        }
    }

    private fun advance(pose: Pose, x: Double, z: Double): SalahPosture? = when (pose) {
        Pose.UPRIGHT -> when (stage) {
            Stage.RETURN_UPRIGHT -> {
                stage = Stage.FIRST_SUJUD
                SalahPosture.QIYAM
            }
            Stage.START, Stage.BETWEEN_RAKAHS, Stage.SIT, Stage.SECOND_SUJUD -> {
                standingZ = z
                standingX = x
                stage = Stage.BOW
                SalahPosture.QIYAM
            }
            else -> null
        }
        Pose.BOWED -> if (stage == Stage.BOW || stage == Stage.FIRST_SUJUD) {
            hasOrderedBow = true
            stage = Stage.RETURN_UPRIGHT
            SalahPosture.RUKU
        } else {
            null
        }
        Pose.PROSTRATING -> when (stage) {
            Stage.FIRST_SUJUD -> {
                hasDetectedPrayer = true
                stage = Stage.SIT
                SalahPosture.SUJUD
            }
            Stage.SECOND_SUJUD -> {
                stage = Stage.BETWEEN_RAKAHS
                completedRakahs++
                SalahPosture.SUJUD
            }
            else -> null
        }
        Pose.SEATED -> when (stage) {
            Stage.SIT -> {
                stage = Stage.SECOND_SUJUD
                SalahPosture.JALSA
            }
            Stage.BETWEEN_RAKAHS -> if (targetRakahs == 0 || completedRakahs % 2 == 0 || completedRakahs == targetRakahs) {
                SalahPosture.TASHAHHUD
            } else {
                SalahPosture.JALSA
            }
            else -> null
        }
    }

    private fun FloatArray.meanSquare(): Double = sumOf { it.toDouble() * it } / size
}
