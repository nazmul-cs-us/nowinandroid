package com.starception.submission.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.starception.submission.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opening a review never confirms it. All writes require the dialog's explicit action. */
internal object PrayerDetectionReviewBus {
    private const val ACTION = "com.starception.submission.REVIEW_DETECTED_PRAYER"
    internal const val EXTRA_SESSION = "detected_prayer_session_id"
    private val requested = MutableStateFlow<String?>(null)
    val sessionId = requested.asStateFlow()

    fun request(id: String) { requested.value = id }
    fun dismiss() { requested.value = null }
    fun accept(intent: Intent?) {
        if (intent?.action != ACTION) return
        runCatching { intent.getStringExtra(EXTRA_SESSION) }.getOrNull()?.takeIf { it.length <= 64 }?.let(::request)
        intent.removeExtra(EXTRA_SESSION)
    }

    fun intent(context: Context, id: String) = Intent(context, MainActivity::class.java).apply {
        action = ACTION
        data = Uri.fromParts("deenly-prayer-review", id, null)
        putExtra(EXTRA_SESSION, id)
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
}
