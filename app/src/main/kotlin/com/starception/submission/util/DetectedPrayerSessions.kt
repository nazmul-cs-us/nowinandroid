package com.starception.submission.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

enum class PrayerDetectionMethod { MOTION_PATTERN, AI_MODEL }
internal enum class DetectedPrayerReviewState { PENDING, CONFIRMED, AUTO_MARKED, ALREADY_MARKED, DISMISSED }

/** A detection suggestion, never proof of prayer completion or reviewed sensor labels. */
internal data class DetectedPrayerSession(
    val id: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val prayerDate: LocalDate,
    val estimatedRakahs: Int,
    val method: PrayerDetectionMethod,
    val experimental: Boolean,
    val reviewState: DetectedPrayerReviewState = DetectedPrayerReviewState.PENDING,
) {
    fun toJson() = JSONObject().put("id", id).put("started_at", startedAtMillis).put("ended_at", endedAtMillis)
        .put("prayer_date", prayerDate.toString()).put("estimated_rakahs", estimatedRakahs)
        .put("method", method.name).put("experimental", experimental).put("review_state", reviewState.name)

    companion object {
        fun parse(value: JSONObject): DetectedPrayerSession? = runCatching {
            val id = value.getString("id")
            require(UUID.fromString(id).toString() == id)
            DetectedPrayerSession(id, value.getLong("started_at"), value.getLong("ended_at"),
                LocalDate.parse(value.getString("prayer_date")), value.getInt("estimated_rakahs"),
                PrayerDetectionMethod.valueOf(value.getString("method")), value.getBoolean("experimental"),
                DetectedPrayerReviewState.valueOf(value.getString("review_state"))).also {
                require(it.startedAtMillis > 0 && it.endedAtMillis >= it.startedAtMillis && it.estimatedRakahs in 0..100)
            }
        }.getOrNull()
    }
}

/** Detection bookkeeping provenance, including whether the user confirmed the automatic estimate. */
data class DetectedPrayerCompletion(
    val sessionId: String,
    val method: PrayerDetectionMethod,
    val experimental: Boolean,
    val estimatedRakahs: Int,
    val detectedAtMillis: Long,
    val confirmedAtMillis: Long,
    val completionConfirmedByUser: Boolean = true,
) {
    fun toJson(): String = JSONObject().put("session_id", sessionId).put("method", method.name)
        .put("experimental", experimental).put("estimated_rakahs", estimatedRakahs)
        .put("detected_at", detectedAtMillis).put("confirmed_at", confirmedAtMillis)
        .put("completion_confirmed_by_user", completionConfirmedByUser).toString()

    companion object {
        fun parse(text: String?): DetectedPrayerCompletion? = runCatching {
            val value = JSONObject(requireNotNull(text))
            DetectedPrayerCompletion(value.getString("session_id"), PrayerDetectionMethod.valueOf(value.getString("method")),
                value.getBoolean("experimental"), value.getInt("estimated_rakahs"),
                value.getLong("detected_at"), value.getLong("confirmed_at"),
                value.optBoolean("completion_confirmed_by_user", true))
        }.getOrNull()
    }
}

internal enum class DetectedPrayerConfirmationResult { MARKED, ALREADY_MARKED, ALREADY_REVIEWED, INVALID, FAILED }

internal class DetectedPrayerSessions(
    context: Context,
    private val today: () -> LocalDate = LocalDate::now,
    private val wallTime: () -> Long = System::currentTimeMillis,
) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun pending(): List<DetectedPrayerSession> = synchronized(lock) {
        read().filter { it.reviewState == DetectedPrayerReviewState.PENDING }.sortedByDescending { it.endedAtMillis }
    }

    fun find(id: String): DetectedPrayerSession? = synchronized(lock) { read().firstOrNull { it.id == id } }

    /** Persists a summary only. Never writes PrayerTracker or any recording file. */
    fun addEnded(session: DetectedPrayerSession): Boolean = synchronized(lock) {
        if (DetectedPrayerSession.parse(session.toJson()) == null || session.reviewState != DetectedPrayerReviewState.PENDING) return@synchronized false
        val existing = read()
        if (existing.any { it.id == session.id }) return@synchronized false
        save((listOf(session) + existing).take(MAX_SESSIONS))
    }

    fun dismiss(id: String): Boolean = synchronized(lock) {
        val rows = read()
        if (rows.none { it.id == id && it.reviewState == DetectedPrayerReviewState.PENDING }) return@synchronized false
        save(rows.map { if (it.id == id) it.copy(reviewState = DetectedPrayerReviewState.DISMISSED) else it })
    }

    /** User-confirmed path for selecting a prayer/date when schedule resolution is unavailable. */
    fun confirm(id: String, prayerName: String, date: LocalDate): DetectedPrayerConfirmationResult = synchronized(lock) {
        val currentDate = today()
        if (prayerName !in DAILY_PRAYERS || date > currentDate || date < currentDate.minusDays(7)) return@synchronized DetectedPrayerConfirmationResult.INVALID
        val rows = read()
        val session = rows.firstOrNull { it.id == id } ?: return@synchronized DetectedPrayerConfirmationResult.INVALID
        if (session.reviewState != DetectedPrayerReviewState.PENDING) return@synchronized DetectedPrayerConfirmationResult.ALREADY_REVIEWED
        PrayerTracker.initialize(context)
        val completion = DetectedPrayerCompletion(id, session.method, session.experimental, session.estimatedRakahs,
            session.startedAtMillis, wallTime())
        val result = PrayerTracker.markDetectedPrayerAsPrayed(prayerName, date, completion)
        if (result == DetectedPrayerConfirmationResult.MARKED || result == DetectedPrayerConfirmationResult.ALREADY_MARKED) {
            // Completion/provenance is committed atomically first. If this second
            // write fails, a retry sees ALREADY_MARKED and cannot double-count or
            // overwrite an existing manual completion's origin.
            save(rows.map { if (it.id == id) it.copy(reviewState = DetectedPrayerReviewState.CONFIRMED) else it })
        }
        result
    }

    /** Auto-mark a completed detector session when its start falls in a unique scheduled prayer window. */
    fun markAutomatically(
        id: String,
        prayerName: String,
        date: LocalDate,
    ): DetectedPrayerConfirmationResult = synchronized(lock) {
        val currentDate = today()
        if (prayerName !in DAILY_PRAYERS || date > currentDate || date < currentDate.minusDays(7)) {
            return@synchronized DetectedPrayerConfirmationResult.INVALID
        }
        val rows = read()
        val session = rows.firstOrNull { it.id == id } ?: return@synchronized DetectedPrayerConfirmationResult.INVALID
        if (session.reviewState != DetectedPrayerReviewState.PENDING) {
            return@synchronized DetectedPrayerConfirmationResult.ALREADY_REVIEWED
        }
        PrayerTracker.initialize(context)
        val completion = DetectedPrayerCompletion(
            sessionId = id,
            method = session.method,
            experimental = session.experimental,
            estimatedRakahs = session.estimatedRakahs,
            detectedAtMillis = session.startedAtMillis,
            confirmedAtMillis = wallTime(),
            completionConfirmedByUser = false,
        )
        val result = PrayerTracker.markDetectedPrayerAsPrayed(prayerName, date, completion)
        if (result == DetectedPrayerConfirmationResult.MARKED || result == DetectedPrayerConfirmationResult.ALREADY_MARKED) {
            val state = if (result == DetectedPrayerConfirmationResult.MARKED) {
                DetectedPrayerReviewState.AUTO_MARKED
            } else {
                DetectedPrayerReviewState.ALREADY_MARKED
            }
            // The prayer mark is committed first. A retry after a failed session-state
            // write gets ALREADY_MARKED and can finish consuming the pending suggestion.
            save(rows.map { if (it.id == id) it.copy(reviewState = state) else it })
        }
        result
    }

    private fun read(): List<DetectedPrayerSession> = runCatching {
        val values = JSONArray(prefs.getString(KEY, "[]"))
        (0 until values.length()).mapNotNull { index -> values.optJSONObject(index)?.let(DetectedPrayerSession::parse) }
            .filter { it.prayerDate >= today().minusDays(7) && it.prayerDate <= today().plusDays(1) }
            .distinctBy { it.id }.take(MAX_SESSIONS)
    }.getOrDefault(emptyList())

    private fun save(rows: List<DetectedPrayerSession>): Boolean {
        val data = JSONArray().apply { rows.forEach { put(it.toJson()) } }
        val saved = prefs.edit().putString(KEY, data.toString()).commit()
        if (saved) revision.update { it + 1 }
        return saved
    }

    companion object {
        internal const val PREFERENCES = "salah_detection_suggestions"
        private const val KEY = "sessions_v1"
        private const val MAX_SESSIONS = 30
        val DAILY_PRAYERS = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
        private val lock = Any()
        private val revision = MutableStateFlow(0L)
        val changes = revision.asStateFlow()
    }
}
