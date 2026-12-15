package com.starception.submission.util

import android.app.Application
import android.location.Location
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.config.TravelDuaSettings
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SalahVehicleGuardTest {
    private lateinit var context: Application

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("salah_vehicle_context_v1", 0).edit().clear().commit()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 10)
    }

    @Test fun rawVehicleEnterRemainsAuthoritativeWhenGenericDisplayTravelDuaStateSaysStill() {
        SalahVehicleGuard.recordTransition(context, true, SystemClock.elapsedRealtime())
        context.getSharedPreferences(TravelDuaSettings.PREFS_NAME, 0).edit()
            .putBoolean(TravelDuaSettings.KEY_GOOGLE_DRIVING_CONFIRMED, false)
            .putBoolean(TravelDuaSettings.KEY_ENABLED, false).commit()
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        assertEquals("IN_VEHICLE", SalahVehicleGuard.reason(context))
    }

    @Test fun exitHasAQuietSettlingPeriodButDoesNotBlockTheNextParkedPrayerForever() {
        SalahVehicleGuard.recordTransition(context, true, SystemClock.elapsedRealtime())
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        SalahVehicleGuard.recordTransition(context, false, SystemClock.elapsedRealtime())
        assertTrue(SalahVehicleGuard.isSuppressed(context))
        ShadowSystemClock.advanceBy(Duration.ofSeconds(31))
        assertFalse(SalahVehicleGuard.isSuppressed(context))
    }

    @Test fun credibleFreshSpeedSuppressesCountingButBadOrMissingSpeedDoesNotPretendToClearIt() {
        val fix = Location("test").apply {
            speed = 12f; accuracy = 5f; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        SalahVehicleGuard.recordLocation(context, fix)
        assertEquals("RECENT_VEHICLE_SPEED", SalahVehicleGuard.reason(context))
        SalahVehicleGuard.recordLocation(context, Location("no-speed").apply { accuracy = 5f })
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
        assertTrue(SalahVehicleGuard.isSuppressed(context))
        ShadowSystemClock.advanceBy(Duration.ofSeconds(61))
        assertFalse(SalahVehicleGuard.isSuppressed(context))
        SalahVehicleGuard.recordLocation(context, Location("poor").apply {
            speed = 20f; accuracy = 100f; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
        assertFalse(SalahVehicleGuard.isSuppressed(context))
    }

    @Test fun contextFromAnOlderBootAndOutOfOrderTransitionsCannotLeakIntoTheCurrentState() {
        SalahVehicleGuard.recordTransition(context, true, SystemClock.elapsedRealtime())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
        val exit = SystemClock.elapsedRealtime()
        SalahVehicleGuard.recordTransition(context, false, exit)
        SalahVehicleGuard.recordTransition(context, true, exit-1)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(31))
        assertFalse(SalahVehicleGuard.isSuppressed(context))
        SalahVehicleGuard.recordTransition(context, true, SystemClock.elapsedRealtime())
        assertTrue(SalahVehicleGuard.isSuppressed(context))
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 11)
        assertFalse(SalahVehicleGuard.isSuppressed(context))
    }
}
