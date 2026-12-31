package com.starception.submission.shared.ml

import com.starception.submission.shared.salah.PrayerDetectionSource

/** Same session arbitration as Android. Motion estimates never invent model probabilities. */
internal class AutomaticSalahRecognition(
    private val patternFallbackEnabled: Boolean = true,
    val modelValidator: SalahSequenceValidator = SalahSequenceValidator(),
) {
    data class Result(val posture: SalahPosture?, val confidence: Float?, val labelSource: String,
        val validation: SalahSequenceValidator.ValidationResult,
        val reviewSource: PrayerDetectionSource? = null,
    )
    private val motion = RelativeSalahDetector()
    private var lastTimestamp = 0L
    private var lastMotionEvidence = 0L
    private var lastAcceptedEvidence = 0L
    private var lastSettlingFloor = 0L
    private var motionOwnsSession = false
    private var modelOwnsSession = false
    private var lastMotionPosture: SalahPosture? = null
    var completedRakahs = 0
        private set

    fun reset() {
        motion.reset(); modelValidator.reset(); lastTimestamp = 0; lastMotionEvidence = 0
        lastAcceptedEvidence = 0; lastSettlingFloor = 0; motionOwnsSession = false; modelOwnsSession = false
        lastMotionPosture = null; completedRakahs = 0
    }

    fun process(sample: SalahDataSample, modelPosture: SalahPosture?, modelConfidence: Float?, vehicleSuppressed: Boolean = false): Result? {
        if (vehicleSuppressed) {
            reset()
            return Result(null, null, "vehicle_suppressed", SalahSequenceValidator.ValidationResult(
                false, null, SalahSequenceValidator.PrayerState.IDLE, 0, "Prayer counting paused by vehicle evidence"))
        }
        val now = sample.timestamp
        if (listOf(sample.accelX, sample.accelY, sample.accelZ, sample.gyroX, sample.gyroY, sample.gyroZ)
                .any { a -> a.size != 5 || a.any { !it.isFinite() } }) return interrupt("Invalid sensor window")
        if (lastTimestamp != 0L && now == lastTimestamp) return null
        if (lastTimestamp != 0L && (now < lastTimestamp || now - lastTimestamp > 2_000)) {
            interrupt("Discontinuous sensor timestamps")?.let { return it }
        }
        lastTimestamp = now
        val pose = if (patternFallbackEnabled) motion.detect(sample) else null
        if (motion.isSettlingFloor) lastSettlingFloor = now
        if (pose != null) { lastMotionEvidence = now; lastMotionPosture = pose }
        val model = if (modelPosture != null && modelConfidence != null && modelConfidence.isFinite())
            modelValidator.processDetection(modelPosture, modelConfidence, now) else null
        if (!motionOwnsSession && !modelOwnsSession) {
            if (motion.hasDetectedPrayer) motionOwnsSession = true
            else if (!patternFallbackEnabled && model?.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED) modelOwnsSession = true
        }
        val evidence = when { motionOwnsSession -> pose != null; modelOwnsSession -> model?.accepted == true; else -> false }
        if (evidence) lastAcceptedEvidence = now
        // Match Android during the possible middle sitting. Only tolerate
        // unclassified windows here. Sensor outages still interrupt above.
        val timeoutMs = if (completedRakahs >= 2) 60_000L else 10_000L
        if ((motionOwnsSession || modelOwnsSession) && lastAcceptedEvidence != 0L && now - lastAcceptedEvidence > timeoutMs &&
            !(motionOwnsSession && floorIsSettling(now, lastAcceptedEvidence)))
            return interrupt("No stable prayer evidence for ${timeoutMs / 1000} seconds", finished = true)
        if (motionOwnsSession) { completedRakahs = motion.completedRakahs; return motionResult(pose, SalahSequenceValidator.PrayerState.CONFIRMED) }
        if (modelOwnsSession && model != null) {
            completedRakahs = model.rakahCount
            return Result(modelPosture, modelConfidence, "model_prediction", model)
        }
        if (motion.isTracking) {
            if (lastMotionEvidence != 0L && now - lastMotionEvidence > 10_000 && !floorIsSettling(now, lastMotionEvidence)) { motion.reset(); lastSettlingFloor = 0; lastMotionPosture = null }
            else return motionResult(pose, if (motion.hasOrderedBow) SalahSequenceValidator.PrayerState.DETECTING else SalahSequenceValidator.PrayerState.IDLE)
        }
        return model?.let {
            Result(modelPosture, modelConfidence, if (patternFallbackEnabled) "model_preview" else "model_prediction",
                if (patternFallbackEnabled) it.copy(accepted = false, prayerState = SalahSequenceValidator.PrayerState.IDLE,
                    rakahCount = 0, message = "Waiting for a complete ordered motion cycle; model output is diagnostic only") else it)
        }
    }

    private fun floorIsSettling(now: Long, lastEvidence: Long): Boolean =
        lastSettlingFloor > 0L && now - lastSettlingFloor in 0L..1_000L && now - lastEvidence <= 12_000L

    private fun interrupt(message: String, finished: Boolean = false): Result? {
        val active = motionOwnsSession || modelOwnsSession; val count = completedRakahs; val posture = lastMotionPosture
        val source = if (finished && count > 0) {
            if (motionOwnsSession) PrayerDetectionSource.MOTION_PATTERN else PrayerDetectionSource.AI_MODEL
        } else null
        reset()
        return if (active) Result(posture, null, "session_complete", SalahSequenceValidator.ValidationResult(
            false, posture, SalahSequenceValidator.PrayerState.COMPLETED, count, message), source) else null
    }
    private fun motionResult(pose: SalahPosture?, state: SalahSequenceValidator.PrayerState) =
        Result(pose, null, "motion_pattern", SalahSequenceValidator.ValidationResult(pose != null,
            pose ?: lastMotionPosture, state, motion.completedRakahs, if (state == SalahSequenceValidator.PrayerState.CONFIRMED)
                "Complete ordered relative-motion cycle observed" else "Waiting for an ordered prayer pattern"))
}
