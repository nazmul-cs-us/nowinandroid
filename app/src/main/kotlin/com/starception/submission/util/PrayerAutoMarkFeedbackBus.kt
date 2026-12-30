package com.starception.submission.util

import android.content.Context
import com.starception.submission.R
import com.starception.submission.feature.prayertimes.wobble.SyncBarFeedback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** In-process handoff from background prayer detection to the activity-owned banner. */
internal data class PrayerAutoMarkFeedback(
    val sessionId: String,
    val prayerName: String,
    val estimatedRakahs: Int,
    val markedAtMillis: Long,
)

internal object PrayerAutoMarkFeedbackBus {
    private val _state = MutableStateFlow<PrayerAutoMarkFeedback?>(null)
    val state = _state.asStateFlow()

    fun publish(feedback: PrayerAutoMarkFeedback) {
        _state.value = feedback
    }

    fun consume(sessionId: String) {
        _state.update { current -> if (current?.sessionId == sessionId) null else current }
    }
}

internal const val PRAYER_AUTO_MARK_FEEDBACK_DURATION_MS = 8_000L

internal fun PrayerAutoMarkFeedback.remainingVisibleMillis(nowMillis: Long): Long =
    (PRAYER_AUTO_MARK_FEEDBACK_DURATION_MS - (nowMillis - markedAtMillis).coerceAtLeast(0L))
        .coerceAtLeast(0L)

internal fun PrayerAutoMarkFeedback.toSyncBarFeedback(context: Context): SyncBarFeedback {
    val rakahs = estimatedRakahs.coerceAtLeast(0)
    return SyncBarFeedback(
        text = context.resources.getQuantityString(
            R.plurals.detected_prayer_auto_marked_banner,
            rakahs,
            rakahs,
            prayerName,
        ),
        episodeKey = "auto-prayer-mark:$sessionId",
    )
}
