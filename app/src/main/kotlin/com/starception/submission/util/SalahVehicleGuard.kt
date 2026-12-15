package com.starception.submission.util

import android.content.Context
import android.location.Location
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.starception.submission.prayer.motion.PrayerVehiclePolicy

/**
 * Raw vehicle context, not Travel Dua eligibility or the generic display label.
 * No audio, user settings, prayer marks or recording labels are changed here.
 */
object SalahVehicleGuard {
    private const val PREFS = "salah_vehicle_context_v1"
    private val lock = Any()

    private fun boot(context: Context) = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    }.getOrDefault(0)

    private fun preferences(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun evidence(context: Context): PrayerVehiclePolicy.Evidence {
        val prefs = preferences(context)
        if (prefs.getInt("boot", -1) != boot(context)) return PrayerVehiclePolicy.Evidence()
        return PrayerVehiclePolicy.Evidence(prefs.getBoolean("in_vehicle", false),
            prefs.getLong("vehicle_event_ms", -1), prefs.getLong("fast_speed_ms", -1))
    }

    @JvmStatic fun reason(context: Context): String? = synchronized(lock) {
        PrayerVehiclePolicy.reason(evidence(context), SystemClock.elapsedRealtime())
    }

    @JvmStatic fun isSuppressed(context: Context): Boolean = reason(context) != null

    /** Called directly from raw IN_VEHICLE transitions, before generic sensor vetoes. */
    @JvmStatic fun recordTransition(context: Context, inVehicle: Boolean, eventElapsedMs: Long) = synchronized(lock) {
        val now = SystemClock.elapsedRealtime()
        val previous = evidence(context)
        if (!PrayerVehiclePolicy.validTransition(previous, eventElapsedMs, now)) return@synchronized
        val prefs = preferences(context)
        val currentBoot = boot(context)
        prefs.edit().also { if (prefs.getInt("boot", -1) != currentBoot) it.clear() }
            .putInt("boot", currentBoot).putBoolean("in_vehicle", inVehicle)
            .putLong("vehicle_event_ms", eventElapsedMs).apply()
    }

    /** A missing/poor/stale speed fix is not proof that a vehicle has stopped. */
    @JvmStatic fun recordLocation(context: Context, location: Location) = synchronized(lock) {
        if (!location.hasSpeed() || !location.hasAccuracy()) return@synchronized
        if (Build.VERSION.SDK_INT >= 26 && location.hasSpeedAccuracy() && location.speedAccuracyMetersPerSecond > 2f) return@synchronized
        val now = SystemClock.elapsedRealtime()
        val sampleTime = location.elapsedRealtimeNanos / 1_000_000L
        if (!PrayerVehiclePolicy.reliableFastSpeed(location.speed.toDouble(), location.accuracy.toDouble(), sampleTime, now)) return@synchronized
        val previous = evidence(context)
        if (previous.fastSpeedElapsedMs >= 0 && now - previous.fastSpeedElapsedMs < 5_000) return@synchronized
        val prefs = preferences(context)
        val currentBoot = boot(context)
        prefs.edit().also { if (prefs.getInt("boot", -1) != currentBoot) it.clear() }
            .putInt("boot", currentBoot).putLong("fast_speed_ms", sampleTime).apply()
    }
}
