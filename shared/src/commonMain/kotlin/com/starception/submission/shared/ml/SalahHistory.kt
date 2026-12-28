package com.starception.submission.shared.ml

import com.starception.submission.shared.salah.DetectedPrayerReviews
import com.starception.submission.shared.salah.PrayerDetectionSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

interface SalahHistoryProvider {
    fun configureRecovery(enabled: Boolean)
}

/** Main-thread boundary. The native host alone owns consent and recording windows. */
object SalahHistory {
    internal data class Status(val available: Boolean, val enabled: Boolean, val message: String)
    private val state = MutableStateFlow<Status?>(null)
    internal val status = state.asStateFlow()
    private var provider: SalahHistoryProvider? = null

    fun register(provider: SalahHistoryProvider) { this.provider = provider }
    internal fun enable(enabled: Boolean) { provider?.configureRecovery(enabled) }
    fun update(available: Boolean, enabled: Boolean, message: String) {
        state.value = Status(available, enabled, message)
    }

    fun review(startedAt: Long, rakahs: Int) {
        if (state.value?.enabled != true || startedAt <= 0 || rakahs !in 2..4) return
        if (DetectedPrayerReviews.pending.value.any { kotlin.math.abs(it.startedAt - startedAt) < 120_000 }) return
        DetectedPrayerReviews.add(startedAt, rakahs, PrayerDetectionSource.RECORDED_MOTION)
    }
}
