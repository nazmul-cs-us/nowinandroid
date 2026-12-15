package com.starception.submission.prayer.motion

import kotlin.test.*

class PrayerVehiclePolicyTest {
    @Test fun knownVehicleActivityWinsThroughTrafficStopsWithoutFreshSpeed() {
        val evidence = PrayerVehiclePolicy.Evidence(inVehicle = true, vehicleEventElapsedMs = 1_000)
        assertEquals("IN_VEHICLE", PrayerVehiclePolicy.reason(evidence, 180_000))
        assertEquals("IN_VEHICLE", PrayerVehiclePolicy.reason(evidence, 1_200_000))
    }

    @Test fun explicitExitSettlesThenAllowsANewPattern() {
        val evidence = PrayerVehiclePolicy.Evidence(inVehicle = false, vehicleEventElapsedMs = 100_000)
        assertNotNull(PrayerVehiclePolicy.reason(evidence, 120_000))
        assertNull(PrayerVehiclePolicy.reason(evidence, 131_000))
    }

    @Test fun reliableSpeedHoldsAcrossBriefMissingOrZeroReadings() {
        val evidence = PrayerVehiclePolicy.Evidence(fastSpeedElapsedMs = 100_000)
        assertNotNull(PrayerVehiclePolicy.reason(evidence, 150_000))
        assertNull(PrayerVehiclePolicy.reason(evidence, 191_000))
        assertFalse(PrayerVehiclePolicy.reliableFastSpeed(20.0, 100.0, 100_000, 100_000))
        assertFalse(PrayerVehiclePolicy.reliableFastSpeed(20.0, 10.0, 50_000, 100_000))
        assertFalse(PrayerVehiclePolicy.reliableFastSpeed(Double.NaN, 10.0, 100_000, 100_000))
        assertTrue(PrayerVehiclePolicy.reliableFastSpeed(10.0, 10.0, 100_000, 100_000))
    }

    @Test fun staleFutureAndOutOfOrderTransitionsCannotLatchVehicleContext() {
        val evidence = PrayerVehiclePolicy.Evidence(vehicleEventElapsedMs = 20_000)
        assertFalse(PrayerVehiclePolicy.validTransition(evidence, 19_000, 30_000))
        assertFalse(PrayerVehiclePolicy.validTransition(evidence, 40_000, 30_000))
        assertNull(PrayerVehiclePolicy.reason(evidence.copy(inVehicle = true), 30_000 + PrayerVehiclePolicy.MAX_VEHICLE_EVENT_AGE_MS))
        assertNull(PrayerVehiclePolicy.reason(PrayerVehiclePolicy.Evidence(), 30_000))
    }
}
