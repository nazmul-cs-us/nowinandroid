package com.starception.submission.util

import android.content.Context
import com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint
import com.starception.submission.prayer.model.DayPrayerTimes
import dagger.hilt.android.EntryPointAccessors
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resolves a completed detection to the obligatory prayer active when its motion began. */
internal fun interface DetectedPrayerNameResolver {
    suspend fun resolve(startedAtMillis: Long): String?
}

/** Uses the user's saved schedule; unresolved/out-of-window detections remain reviewable. */
internal class ScheduledDetectedPrayerNameResolver(context: Context) : DetectedPrayerNameResolver {
    private val appContext = context.applicationContext

    override suspend fun resolve(startedAtMillis: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            val startedAt = Instant.ofEpochMilli(startedAtMillis).atZone(ZoneId.systemDefault())
            val entryPoint = EntryPointAccessors.fromApplication(
                appContext,
                PrayerTimeCalculatorEntryPoint::class.java,
            )
            val settings = entryPoint.prayerSettingsRepository().getLoadedSettings()
            val location = settings.location ?: entryPoint.locationCache().getAnyCachedLocation() ?: return@withContext null
            val schedule = entryPoint.prayerTimeCalculatorService().calculatePrayerTimes(
                startedAt.toLocalDate(),
                location,
                settings.copy(location = location),
            ) ?: return@withContext null
            activeObligatoryPrayerAt(schedule, startedAt.toLocalTime())
        }.getOrNull()
    }
}

internal fun activeObligatoryPrayerAt(schedule: DayPrayerTimes, time: LocalTime): String? =
    schedule.getAllPrayers(time)
        .singleOrNull { it.isCurrently && it.name in DetectedPrayerSessions.DAILY_PRAYERS }
        ?.name
