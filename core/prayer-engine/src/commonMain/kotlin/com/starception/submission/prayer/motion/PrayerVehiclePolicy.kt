package com.starception.submission.prayer.motion

/** Vehicle evidence is independent of the activity label that prayer detection may override. */
object PrayerVehiclePolicy {
    data class Evidence(
        val inVehicle: Boolean = false,
        val vehicleEventElapsedMs: Long = -1,
        val fastSpeedElapsedMs: Long = -1,
    )

    const val MAX_VEHICLE_EVENT_AGE_MS = 6 * 60 * 60_000L
    const val RECENT_SPEED_HOLD_MS = 90_000L
    const val EXIT_SETTLE_MS = 30_000L

    fun validTransition(evidence: Evidence, eventElapsedMs: Long, nowElapsedMs: Long): Boolean =
        fresh(eventElapsedMs, nowElapsedMs, MAX_VEHICLE_EVENT_AGE_MS) &&
            eventElapsedMs > evidence.vehicleEventElapsedMs

    fun reliableFastSpeed(speedMps: Double, accuracyMeters: Double, sampleElapsedMs: Long, nowElapsedMs: Long): Boolean =
        speedMps.isFinite() && accuracyMeters.isFinite() && speedMps >= 2.78 &&
            accuracyMeters in 0.0..25.0 && fresh(sampleElapsedMs, nowElapsedMs, 10_000)

    fun reason(evidence: Evidence, nowElapsedMs: Long): String? = when {
        evidence.inVehicle && fresh(evidence.vehicleEventElapsedMs, nowElapsedMs, MAX_VEHICLE_EVENT_AGE_MS) -> "IN_VEHICLE"
        fresh(evidence.fastSpeedElapsedMs, nowElapsedMs, RECENT_SPEED_HOLD_MS) -> "RECENT_VEHICLE_SPEED"
        !evidence.inVehicle && fresh(evidence.vehicleEventElapsedMs, nowElapsedMs, EXIT_SETTLE_MS) -> "VEHICLE_EXIT_SETTLING"
        else -> null
    }

    private fun fresh(time: Long, now: Long, maximumAge: Long) = time >= 0 && time <= now && now - time <= maximumAge
}
