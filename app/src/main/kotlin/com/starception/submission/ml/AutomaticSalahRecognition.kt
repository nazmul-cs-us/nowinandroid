package com.starception.submission.ml

/** Shared by background detection and the recording screen; no pocket/target selection is needed. */
class AutomaticSalahRecognition @JvmOverloads constructor(
    private val patternFallbackEnabled: Boolean,
    val modelValidator: SalahSequenceValidator = SalahSequenceValidator(),
    private val sarmShadowModel: SarmShadowModel? = null,
) {
    data class Result(
        val posture: SalahPosture?,
        /** Null for geometric motion estimates: these have no calibrated model probability. */
        val confidence: Float?,
        val labelSource: String,
        val validation: SalahSequenceValidator.ValidationResult,
    )

    private val motion = RelativeSalahDetector()
    // Debug diagnostics are independent of model availability and never confirm prayer.
    private var sarmLastSample = 0L
    private val sarmFeatures = SarmFeatureStream()
    private var lastSarmFeatures: SarmFeatureStream.Features? = null
    private var lastSarmPrediction: SarmShadowModel.Prediction? = null
    private var lastTimestamp = 0L
    private var lastMotionEvidence = 0L
    private var lastAcceptedEvidence = 0L
    private var lastSettlingFloor = 0L
    private var motionOwnsSession = false
    private var modelOwnsSession = false
    private var lastMotionPosture: SalahPosture? = null
    var completedRakahs = 0
        private set

    fun diagnosticSummary(): String =
        "fallback_enabled=$patternFallbackEnabled motion_owner=$motionOwnsSession model_owner=$modelOwnsSession " +
            motion.diagnosticSummary() + " sarm_features=" + (lastSarmFeatures?.let {
                "${it.maxX},${it.maxY},${it.maxZ}"
            } ?: "not_ready") + " sarm_windows=" + (lastSarmFeatures?.windowCount ?: 0) +
            " sarm_shadow=" + (lastSarmPrediction?.let {
                "${it.label}:${it.confidence}"
            } ?: when {
                sarmShadowModel == null -> "no_model"
                lastSarmFeatures == null -> "not_ready"
                lastSarmFeatures?.windowCount != 120 -> "insufficient_samples"
                else -> "prediction_failed"
            })

    fun reset() {
        motion.reset()
        sarmLastSample = 0L
        sarmFeatures.reset()
        lastSarmFeatures = null
        lastSarmPrediction = null
        modelValidator.reset()
        lastTimestamp = 0L
        lastMotionEvidence = 0L
        lastAcceptedEvidence = 0L
        lastSettlingFloor = 0L
        motionOwnsSession = false
        modelOwnsSession = false
        lastMotionPosture = null
        completedRakahs = 0
    }

    @JvmOverloads
    fun process(sample: SalahDataSample, modelPosture: SalahPosture?, modelConfidence: Float?, vehicleSuppressed: Boolean = false): Result? {
        if (vehicleSuppressed) {
            reset()
            // Aborted vehicle evidence is not a completed prayer and must never
            // generate a completion-review suggestion.
            return Result(null, null, "vehicle_suppressed", SalahSequenceValidator.ValidationResult(
                false, null, SalahSequenceValidator.PrayerState.IDLE, 0, "Prayer counting paused by vehicle evidence"))
        }
        val now = sample.timestamp
        if (listOf(sample.accelX, sample.accelY, sample.accelZ, sample.gyroX, sample.gyroY, sample.gyroZ)
                .any { axis -> axis.size != 5 || axis.any { !it.isFinite() } }) {
            return interrupt("Invalid sensor window")
        }
        if (lastTimestamp != 0L && now == lastTimestamp) return null
        if (lastTimestamp != 0L && (now < lastTimestamp || now - lastTimestamp > 2_000L)) {
            val interrupted = interrupt("Discontinuous sensor timestamps")
            if (interrupted != null) return interrupted
        }
        lastTimestamp = now

        if (com.starception.submission.BuildConfig.DEBUG) {
            if (now - sarmLastSample > 400L) {
                lastSarmFeatures = null
                lastSarmPrediction = null
            }
            sarmLastSample = now
            sarmFeatures.add(sample)?.let {
                lastSarmFeatures = it
                val forest = sarmShadowModel
                lastSarmPrediction = if (forest != null && it.windowCount == 120) {
                    runCatching { forest.predict(floatArrayOf(it.maxX, it.maxY, it.maxZ)) }.getOrNull()
                } else null
            }
        }

        val pose = if (patternFallbackEnabled) motion.detect(sample) else null
        if (motion.isSettlingFloor) lastSettlingFloor = now
        if (pose != null) {
            lastMotionEvidence = now
            lastMotionPosture = pose
        }
        val model = if (modelPosture != null && modelConfidence != null && modelConfidence.isFinite()) {
            modelValidator.processDetection(modelPosture, modelConfidence, now)
        } else null

        if (!motionOwnsSession && !modelOwnsSession) {
            if (motion.hasDetectedPrayer) motionOwnsSession = true
            else if (!patternFallbackEnabled && model?.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED) modelOwnsSession = true
        }

        val evidence = when {
            motionOwnsSession -> pose != null
            modelOwnsSession -> model?.accepted == true
            else -> false
        }
        if (evidence) lastAcceptedEvidence = now
        // After two cycles, a quiet sitting is ambiguous: it may be the final
        // sitting of a two-rak'ah prayer or the first tashahhud before a third or
        // fourth cycle. The shorter timeout can end longer prayers at cycle two.
        val observedRakahs = when {
            motionOwnsSession -> motion.completedRakahs
            modelOwnsSession -> model?.rakahCount ?: modelValidator.completedRakahs
            else -> completedRakahs
        }
        val noEvidenceTimeoutMs = if (observedRakahs >= 2) {
            CONTINUATION_SITTING_TIMEOUT_MS
        } else {
            NO_STABLE_EVIDENCE_TIMEOUT_MS
        }
        if ((motionOwnsSession || modelOwnsSession) && lastAcceptedEvidence != 0L &&
            now - lastAcceptedEvidence > noEvidenceTimeoutMs &&
            !(motionOwnsSession && floorIsSettling(now, lastAcceptedEvidence))) {
            return interrupt("No stable prayer evidence for ${noEvidenceTimeoutMs / 1000} seconds")
        }

        if (motionOwnsSession) {
            completedRakahs = motion.completedRakahs
            return motionResult(pose, SalahSequenceValidator.PrayerState.CONFIRMED)
        }
        if (modelOwnsSession && model != null) {
            completedRakahs = model.rakahCount
            return Result(modelPosture, modelConfidence, "model_prediction", model)
        }
        if (motion.isTracking) {
            if (lastMotionEvidence != 0L && now - lastMotionEvidence > 10_000L && !floorIsSettling(now, lastMotionEvidence)) {
                motion.reset()
                lastSettlingFloor = 0L
                lastMotionPosture = null
            } else {
                return motionResult(pose, if (motion.hasOrderedBow) SalahSequenceValidator.PrayerState.DETECTING
                    else SalahSequenceValidator.PrayerState.IDLE)
            }
        }
        return model?.let {
            Result(modelPosture, modelConfidence, if (patternFallbackEnabled) "model_preview" else "model_prediction",
                if (patternFallbackEnabled) it.copy(accepted = false,
                    prayerState = SalahSequenceValidator.PrayerState.IDLE, rakahCount = 0,
                    message = "Waiting for a complete ordered motion cycle; model output is diagnostic only") else it)
        }
    }

    // Do not complete/reset in the middle of earning an 800ms floor hold.
    // This never refreshes accepted evidence or advances a stage. The extra
    // budget is capped at two seconds, including short gyro/hold interruptions.
    private fun floorIsSettling(now: Long, lastEvidence: Long): Boolean =
        lastSettlingFloor > 0L && now - lastSettlingFloor in 0L..1_000L && now - lastEvidence <= 12_000L

    private fun interrupt(message: String): Result? {
        val active = motionOwnsSession || modelOwnsSession
        val count = completedRakahs
        val posture = lastMotionPosture
        reset()
        return if (active) Result(posture, null, "session_complete", SalahSequenceValidator.ValidationResult(
            false, posture, SalahSequenceValidator.PrayerState.COMPLETED, count, message)) else null
    }

    private fun motionResult(pose: SalahPosture?, state: SalahSequenceValidator.PrayerState): Result =
        Result(pose, null, "motion_pattern", SalahSequenceValidator.ValidationResult(
            pose != null, pose ?: lastMotionPosture, state, motion.completedRakahs,
            if (state == SalahSequenceValidator.PrayerState.CONFIRMED) "Complete ordered relative-motion cycle observed"
            else "Waiting for an ordered prayer pattern"))

    private companion object {
        const val NO_STABLE_EVIDENCE_TIMEOUT_MS = 10_000L
        const val CONTINUATION_SITTING_TIMEOUT_MS = 60_000L
    }
}
