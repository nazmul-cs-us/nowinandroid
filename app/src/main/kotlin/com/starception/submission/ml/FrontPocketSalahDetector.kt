package com.starception.submission.ml

import kotlin.math.abs
import kotlin.math.sqrt

/** Counts ordered, held postures for a phone secured in a front trouser pocket. */
internal class FrontPocketSalahDetector(private val targetRakahs: Int) {
    private enum class Pose { UPRIGHT, BOWED, PROSTRATING, SEATED }
    private enum class Stage { START, BOW, RETURN_UPRIGHT, FIRST_SUJUD, SIT, SECOND_SUJUD, BETWEEN_RAKAHS }

    private var stage = Stage.START
    private var standingZ: Double? = null
    private var candidate: Pose? = null
    private var candidateSince = 0L
    private var lastWindow = 0L
    private var acceptedPose: Pose? = null
    private var acceptedPosture: SalahPosture? = null

    var completedRakahs = 0
        private set
    var hasDetectedPrayer = false
        private set

    fun detect(sample: SalahDataSample): SalahPosture? {
        val timestamp = sample.timestamp
        if (lastWindow != 0L && timestamp <= lastWindow) return null
        // A long missing stretch is not evidence that the preceding posture continued.
        if (lastWindow != 0L && timestamp - lastWindow > 2_000) {
            stage = Stage.START
            standingZ = null
            candidate = null
            acceptedPose = null
            acceptedPosture = null
        }
        lastWindow = timestamp

        val x = sample.accelX.average()
        val y = sample.accelY.average()
        val z = sample.accelZ.average()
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

        val posture = advance(pose, z) ?: return null
        acceptedPose = pose
        acceptedPosture = posture
        return posture
    }

    private fun classify(x: Double, y: Double, z: Double): Pose? {
        // In this placement the two sujud holds tilt the phone in the opposite
        // direction to the intervening sit. Bowing mainly changes the z axis.
        if (x > 0.60 && y < -8.5 && z > -2.7) return Pose.PROSTRATING
        if (x < -5.5 && y > -5.7 && z < -3.5) return Pose.SEATED
        if (x >= -0.5 || y >= -8.2) return null

        val baseline = standingZ ?: return Pose.UPRIGHT.takeIf { z in -1.0..2.0 }
        return when {
            z < baseline - 0.85 -> Pose.BOWED
            abs(z - baseline) <= 0.65 -> Pose.UPRIGHT
            else -> null
        }
    }

    private fun advance(pose: Pose, z: Double): SalahPosture? = when (pose) {
        Pose.UPRIGHT -> when (stage) {
            Stage.RETURN_UPRIGHT -> {
                stage = Stage.FIRST_SUJUD
                SalahPosture.QIYAM
            }
            Stage.START, Stage.BETWEEN_RAKAHS, Stage.SIT, Stage.SECOND_SUJUD -> {
                standingZ = z
                stage = Stage.BOW
                SalahPosture.QIYAM
            }
            else -> null
        }
        Pose.BOWED -> if (stage == Stage.BOW || stage == Stage.FIRST_SUJUD) {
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
            Stage.BETWEEN_RAKAHS -> if (completedRakahs % 2 == 0 || completedRakahs == targetRakahs) {
                SalahPosture.TASHAHHUD
            } else {
                SalahPosture.JALSA
            }
            else -> null
        }
    }

    private fun FloatArray.meanSquare(): Double = sumOf { it.toDouble() * it } / size
}
