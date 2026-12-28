package com.starception.submission.shared.salah

import com.starception.submission.shared.storage.platformKeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal enum class PrayerDetectionSource(val label: String) {
    MOTION_PATTERN("Motion pattern"),
    RECORDED_MOTION("Recovered motion estimate"),
    AI_MODEL("AI model"),
}

internal data class DetectedPrayerReview(
    val startedAt: Long,
    val rakahs: Int,
    val source: PrayerDetectionSource,
) {
    fun date(timeZone: TimeZone) = Instant.fromEpochMilliseconds(startedAt).toLocalDateTime(timeZone).date
}

/** Main-thread storage of review summaries, independent of prayer completion. */
internal object DetectedPrayerReviews {
    private const val KEY = "salah_detected_reviews_v1"
    private val store = platformKeyValueStore()
    private val pendingReviews = MutableStateFlow(read())
    val pending = pendingReviews.asStateFlow()
    private val selectedReview = MutableStateFlow<DetectedPrayerReview?>(null)
    val selected = selectedReview.asStateFlow()

    fun add(startedAt: Long, rakahs: Int, source: PrayerDetectionSource) {
        if (rakahs !in 1..100 || startedAt <= 0 || pending.value.any { it.startedAt == startedAt }) return
        save((listOf(DetectedPrayerReview(startedAt, rakahs, source)) + pending.value).take(30))
    }

    fun open(review: DetectedPrayerReview) { selectedReview.value = review }
    fun close() { selectedReview.value = null }

    fun resolve(review: DetectedPrayerReview) {
        save(pending.value.filterNot { it.startedAt == review.startedAt })
        close()
    }

    private fun read(): List<DetectedPrayerReview> =
        store.getString(KEY).orEmpty().lineSequence().mapNotNull { row ->
            val fields = row.split(',')
            if (fields.size != 3) return@mapNotNull null
            val timestamp = fields[0].toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val count = fields[1].toIntOrNull()?.takeIf { it in 1..100 } ?: return@mapNotNull null
            val source = PrayerDetectionSource.entries.firstOrNull { it.name == fields[2] } ?: return@mapNotNull null
            DetectedPrayerReview(timestamp, count, source)
        }.distinctBy { it.startedAt }.take(30).toList()

    private fun save(reviews: List<DetectedPrayerReview>) {
        store.putString(KEY, reviews.joinToString("\n") { "${it.startedAt},${it.rakahs},${it.source.name}" })
        pendingReviews.value = reviews
    }
}
