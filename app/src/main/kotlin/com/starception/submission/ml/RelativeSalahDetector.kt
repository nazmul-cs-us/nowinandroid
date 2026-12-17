package com.starception.submission.ml

import com.starception.submission.prayer.motion.RelativeSalahMotionDetector
import kotlin.math.sqrt

/** Adapts raw windows to the platform-independent relative sequence estimator. */
internal class RelativeSalahDetector {
    private val motion = RelativeSalahMotionDetector()
    val completedRakahs get() = motion.completedCycles
    val hasDetectedPrayer get() = motion.hasDetectedPrayer
    val hasOrderedBow get() = motion.hasOrderedBow
    val isTracking get() = motion.isTracking
    val isSettlingFloor get() = motion.isSettlingFloor
    fun reset() = motion.reset()
    fun diagnosticSummary() = motion.diagnosticSummary()

    fun detect(sample: SalahDataSample): SalahPosture? {
        val axes = listOf(sample.accelX, sample.accelY, sample.accelZ, sample.gyroX, sample.gyroY, sample.gyroZ)
        if (axes.any { it.size != 5 || it.any { value -> !value.isFinite() } }) { reset(); return null }
        val spin = sqrt(axes.drop(3).sumOf { axis -> axis.sumOf { it.toDouble() * it } / axis.size })
        return when (motion.detect(sample.timestamp, axes[0].average(), axes[1].average(), axes[2].average(), spin)) {
            RelativeSalahMotionDetector.Posture.UPRIGHT -> SalahPosture.QIYAM
            RelativeSalahMotionDetector.Posture.BOWED -> SalahPosture.RUKU
            RelativeSalahMotionDetector.Posture.PROSTRATING -> SalahPosture.SUJUD
            RelativeSalahMotionDetector.Posture.BETWEEN_PROSTRATIONS -> SalahPosture.JALSA
            RelativeSalahMotionDetector.Posture.SEATED_AFTER_CYCLE -> SalahPosture.TASHAHHUD
            null -> null
        }
    }
}
