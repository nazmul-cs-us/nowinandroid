/*
 * Copyright 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Tracks which prayers have been marked as prayed by the user
 */
object PrayerTracker {
    private const val TAG = "PrayerTracker"
    private const val PREFS_NAME = "prayer_tracker_prefs"
    private const val KEY_PRAYED_PRAYERS_PREFIX = "prayed_prayers_"
    private const val KEY_DETECTION_COMPLETION_PREFIX = "detected_confirmation_"

    private lateinit var prefs: SharedPreferences
    private var observedDate: String? = null
    private val _prayedPrayersToday = MutableStateFlow<Set<String>>(emptySet())
    val prayedPrayersToday: StateFlow<Set<String>> = _prayedPrayersToday.asStateFlow()
    private val _detectedCompletionsToday = MutableStateFlow<Map<String, DetectedPrayerCompletion>>(emptyMap())
    val detectedCompletionsToday: StateFlow<Map<String, DetectedPrayerCompletion>> = _detectedCompletionsToday.asStateFlow()

    /**
     * Initialize the tracker with application context
     */
    @Synchronized fun initialize(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        refreshToday()
        Log.d(TAG, "PrayerTracker initialized")
    }

    /** Refreshes the reactive snapshot, including across a midnight date change. */
    @Synchronized fun refreshToday() {
        if (!::prefs.isInitialized) return
        val today = todayKey()
        val current = getPrayedPrayersForDate(today).toSet()
        if (observedDate != today || _prayedPrayersToday.value != current) {
            observedDate = today
            _prayedPrayersToday.value = current
        }
        val origins = DetectedPrayerSessions.DAILY_PRAYERS.filter { it in current }.mapNotNull { prayer ->
            DetectedPrayerCompletion.parse(prefs.getString(detectionKey(today, prayer), null))?.let { prayer to it }
        }.toMap()
        if (_detectedCompletionsToday.value != origins) _detectedCompletionsToday.value = origins
    }

    /**
     * Mark a prayer as prayed for today
     */
    @Synchronized fun markPrayerAsPrayed(prayerName: String) {
        if (!::prefs.isInitialized) {
            Log.e(TAG, "PrayerTracker not initialized!")
            return
        }

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val key = "$KEY_PRAYED_PRAYERS_PREFIX$today"

        // Get existing prayed prayers for today
        val prayedPrayers = getPrayedPrayersForDate(today).toMutableSet()
        if (prayerName in prayedPrayers) { refreshToday(); return }

        // Add the new prayer
        prayedPrayers.add(prayerName)

        // Save back to preferences
        prefs.edit()
            .putStringSet(key, prayedPrayers)
            .remove(detectionKey(today, prayerName))
            .apply()
        observedDate = today
        _prayedPrayersToday.value = prayedPrayers.toSet()
        refreshToday()

        Log.i(TAG, "✅ Marked $prayerName as prayed for $today. Total prayed: ${prayedPrayers.size}")
    }

    /**
     * Unmark a prayer as prayed for today (toggle off)
     */
    @Synchronized fun unmarkPrayerAsPrayed(prayerName: String) {
        if (!::prefs.isInitialized) {
            Log.e(TAG, "PrayerTracker not initialized!")
            return
        }

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val key = "$KEY_PRAYED_PRAYERS_PREFIX$today"

        // Get existing prayed prayers for today
        val prayedPrayers = getPrayedPrayersForDate(today).toMutableSet()

        // Remove the prayer
        prayedPrayers.remove(prayerName)

        // Save back to preferences
        prefs.edit()
            .putStringSet(key, prayedPrayers)
            .remove(detectionKey(today, prayerName))
            .apply()
        observedDate = today
        _prayedPrayersToday.value = prayedPrayers.toSet()
        refreshToday()

        Log.i(TAG, "❌ Unmarked $prayerName as prayed for $today. Total prayed: ${prayedPrayers.size}")
    }

    /**
     * Toggle prayer status for today (mark if not marked, unmark if marked)
     */
    @Synchronized fun togglePrayerStatus(prayerName: String) {
        if (isPrayerMarkedToday(prayerName)) {
            unmarkPrayerAsPrayed(prayerName)
        } else {
            markPrayerAsPrayed(prayerName)
        }
    }

    /**
     * Get the count of prayers marked as prayed today
     */
    fun getPrayedCountToday(): Int {
        if (!::prefs.isInitialized) {
            Log.e(TAG, "PrayerTracker not initialized!")
            return 0
        }

        refreshToday()
        return _prayedPrayersToday.value.size
    }

    fun getPrayedPrayersToday(): Set<String> {
        refreshToday()
        return _prayedPrayersToday.value
    }

    @Synchronized fun getPrayedPrayers(date: LocalDate): Set<String> = getPrayedPrayersForDate(date.toString()).toSet()

    @Synchronized internal fun markDetectedPrayerAsPrayed(
        prayerName: String,
        date: LocalDate,
        completion: DetectedPrayerCompletion,
    ): DetectedPrayerConfirmationResult {
        if (!::prefs.isInitialized || prayerName !in DetectedPrayerSessions.DAILY_PRAYERS) return DetectedPrayerConfirmationResult.INVALID
        val day = date.toString()
        val existing = getPrayedPrayersForDate(day)
        if (prayerName in existing) return DetectedPrayerConfirmationResult.ALREADY_MARKED
        val saved = prefs.edit().putStringSet("$KEY_PRAYED_PRAYERS_PREFIX$day", existing + prayerName)
            .putString(detectionKey(day, prayerName), completion.toJson()).commit()
        if (!saved) return DetectedPrayerConfirmationResult.FAILED
        refreshToday()
        return DetectedPrayerConfirmationResult.MARKED
    }

    /**
     * Get all prayers marked as prayed for a specific date
     */
    private fun getPrayedPrayersForDate(date: String): Set<String> {
        if (!::prefs.isInitialized) {
            return emptySet()
        }

        val key = "$KEY_PRAYED_PRAYERS_PREFIX$date"
        return prefs.getStringSet(key, emptySet()) ?: emptySet()
    }

    /**
     * Check if a specific prayer has been marked as prayed today
     */
    fun isPrayerMarkedToday(prayerName: String): Boolean {
        refreshToday()
        return _prayedPrayersToday.value.contains(prayerName)
    }

    /**
     * Clear all prayed prayers for today (useful for testing)
     */
    @Synchronized fun clearToday() {
        if (!::prefs.isInitialized) {
            return
        }

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val key = "$KEY_PRAYED_PRAYERS_PREFIX$today"
        prefs.edit().also { editor ->
            editor.remove(key)
            DetectedPrayerSessions.DAILY_PRAYERS.forEach { editor.remove(detectionKey(today, it)) }
        }.apply()
        observedDate = today
        _prayedPrayersToday.value = emptySet()
        _detectedCompletionsToday.value = emptyMap()
        Log.d(TAG, "Cleared prayed prayers for $today")
    }

    private fun todayKey(): String =
        LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    private fun detectionKey(day: String, prayerName: String) = "$KEY_DETECTION_COMPLETION_PREFIX${day}_$prayerName"

    /**
     * Clean up old prayer records (older than 7 days)
     */
    @Synchronized fun cleanupOldRecords() {
        if (!::prefs.isInitialized) {
            return
        }

        val sevenDaysAgo = LocalDate.now().minusDays(7).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val allKeys = prefs.all.keys
        val keysToRemove = allKeys.filter { key ->
            (key.startsWith(KEY_PRAYED_PRAYERS_PREFIX) && key.removePrefix(KEY_PRAYED_PRAYERS_PREFIX) < sevenDaysAgo) ||
                (key.startsWith(KEY_DETECTION_COMPLETION_PREFIX) &&
                    key.removePrefix(KEY_DETECTION_COMPLETION_PREFIX).take(10) < sevenDaysAgo)
        }

        if (keysToRemove.isNotEmpty()) {
            val editor = prefs.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.apply()
            Log.d(TAG, "Cleaned up ${keysToRemove.size} old prayer records")
        }
    }
}
