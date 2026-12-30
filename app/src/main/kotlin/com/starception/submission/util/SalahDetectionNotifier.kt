package com.starception.submission.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.starception.submission.MainActivity
import com.starception.submission.R
import com.starception.submission.ml.SalahExperimentalSettings
import com.starception.submission.ml.SalahSequenceValidator
import com.starception.submission.prayer.util.FileLogger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Handles detection notices and completed-session bookkeeping without bypassing Android controls. */
internal class SalahDetectionNotifier(
    context: Context,
    private val prayerNameResolver: DetectedPrayerNameResolver = ScheduledDetectedPrayerNameResolver(context),
    completionDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val wallTime: () -> Long = System::currentTimeMillis,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) {
    private val context = context.applicationContext
    private val completionScope = CoroutineScope(SupervisorJob() + completionDispatcher)
    private var confirmedEpisode = false
    private var lastPostedAt: Long? = null
    private var candidateStartedAt: Long? = null
    private data class Episode(val id: String, val startedAt: Long, val day: LocalDate,
        var maximumCycles: Int, val experimental: Boolean)
    private var episode: Episode? = null
    private val sessions = DetectedPrayerSessions(context)

    @Synchronized
    fun resetEpisode() { confirmedEpisode = false; candidateStartedAt = null; episode = null }

    @Synchronized
    fun suppressForVehicle() {
        resetEpisode()
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /** Called for actual detector states, not service startup, simulations or model previews. */
    @Synchronized
    fun onState(state: SalahSequenceValidator.PrayerState, rakahCount: Int, experimental: Boolean): Boolean {
        if (SalahVehicleGuard.isSuppressed(context)) {
            suppressForVehicle()
            return false
        }
        if (state == SalahSequenceValidator.PrayerState.COMPLETED) {
            val ended = episode
            resetEpisode()
            if (ended == null || !allowed(ended.experimental)) return false
            val session = DetectedPrayerSession(ended.id, ended.startedAt, maxOf(ended.startedAt, wallTime()), ended.day,
                maxOf(0, ended.maximumCycles, rakahCount).coerceAtMost(100),
                if (ended.experimental) PrayerDetectionMethod.MOTION_PATTERN else PrayerDetectionMethod.AI_MODEL, ended.experimental)
            if (!sessions.addEnded(session)) return false
            completionScope.launch {
                val prayerName = runCatching { prayerNameResolver.resolve(session.startedAtMillis) }.getOrNull()
                val result = prayerName?.let { name ->
                    runCatching { sessions.markAutomatically(session.id, name, session.prayerDate) }
                        .getOrDefault(DetectedPrayerConfirmationResult.FAILED)
                }
                when (result) {
                    DetectedPrayerConfirmationResult.MARKED -> {
                        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
                        FileLogger.i(TAG, "AUTO_MARKED prayer=$prayerName cycles=${session.estimatedRakahs} experimental=${session.experimental}")
                        PrayerAutoMarkFeedbackBus.publish(
                            PrayerAutoMarkFeedback(
                                sessionId = session.id,
                                prayerName = requireNotNull(prayerName),
                                estimatedRakahs = session.estimatedRakahs,
                                markedAtMillis = wallTime(),
                            ),
                        )
                    }
                    DetectedPrayerConfirmationResult.ALREADY_MARKED,
                    DetectedPrayerConfirmationResult.ALREADY_REVIEWED,
                    -> NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
                    else -> postReview(session)
                }
            }
            return true
        }
        if (state != SalahSequenceValidator.PrayerState.CONFIRMED) {
            confirmedEpisode = false
            episode = null
            if (state == SalahSequenceValidator.PrayerState.DETECTING) {
                if (candidateStartedAt == null) candidateStartedAt = wallTime()
            } else candidateStartedAt = null
            return false
        }
        if (episode == null) {
            if (!allowed(experimental)) return false
            val start = candidateStartedAt ?: wallTime()
            episode = Episode(UUID.randomUUID().toString(), start,
                Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()).toLocalDate(), maxOf(0, rakahCount), experimental)
        } else episode?.let { it.maximumCycles = maxOf(it.maximumCycles, rakahCount) }
        if (confirmedEpisode) return false
        confirmedEpisode = true
        if (!allowed(experimental)) return false
        val now = elapsedRealtime()
        if (lastPostedAt?.let { now - it in 0 until COOLDOWN_MS } == true) return false
        val compatibleManager = notificationManager() ?: return false
        val countText = if (rakahCount > 0) context.resources.getQuantityString(
            R.plurals.salah_detection_cycles_observed, rakahCount, rakahCount,
        ) else context.getString(R.string.salah_detection_pattern_observed)
        val text = context.getString(if (experimental) R.string.salah_detection_experimental_notification_body
            else R.string.salah_detection_notification_body, countText)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_prayer)
            .setContentTitle(context.getString(R.string.salah_detection_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(context, NOTIFICATION_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000L)
            .build()
        return try {
            compatibleManager.notify(NOTIFICATION_ID, notification)
            lastPostedAt = now
            FileLogger.i("SalahDetectionNotifier", "PRAYER_DETECTION_NOTIFICATION_POSTED experimental=$experimental observed_cycles=$rakahCount")
            true
        } catch (_: SecurityException) {
            // Permission may have been revoked between the check and notify().
            false
        }
    }

    private fun allowed(experimental: Boolean) = !experimental ||
        (com.starception.submission.BuildConfig.DEBUG && SalahExperimentalSettings.read(context).detection)

    private fun notificationManager(): NotificationManagerCompat? {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return null
        val compatible = NotificationManagerCompat.from(context)
        if (!compatible.areNotificationsEnabled()) return null
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        if (Build.VERSION.SDK_INT >= 26) {
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.salah_detection_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = context.getString(R.string.salah_detection_channel_description)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                })
            }
            if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return null
        }
        return compatible
    }

    private fun postReview(session: DetectedPrayerSession): Boolean {
        if (SalahVehicleGuard.isSuppressed(context)) {
            sessions.dismiss(session.id)
            suppressForVehicle()
            return false
        }
        val manager = notificationManager() ?: return false
        val source = context.getString(if (session.method == PrayerDetectionMethod.MOTION_PATTERN)
            R.string.detected_prayer_source_motion else R.string.detected_prayer_source_ai)
        val estimate = context.resources.getQuantityString(R.plurals.detected_prayer_estimated_cycles,
            session.estimatedRakahs, session.estimatedRakahs)
        val text = context.getString(R.string.detected_prayer_review_notification_body, source, estimate)
        val openReview = PendingIntent.getActivity(context, REVIEW_NOTIFICATION_ID,
            PrayerDetectionReviewBus.intent(context, session.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_prayer).setContentTitle(context.getString(R.string.detected_prayer_review_title))
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(openReview)
            .addAction(R.drawable.ic_prayer, context.getString(R.string.detected_prayer_review_action), openReview)
            .setCategory(NotificationCompat.CATEGORY_STATUS).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setSilent(true).setOnlyAlertOnce(true).setAutoCancel(true).setTimeoutAfter(24 * 60 * 60_000L).build()
        return try {
            manager.cancel(NOTIFICATION_ID)
            manager.notify(reviewTag(session.id), REVIEW_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) { false }
    }

    companion object {
        private const val TAG = "SalahDetectionNotifier"
        internal const val CHANNEL_ID = "salah_detection_status"
        internal const val NOTIFICATION_ID = 42_041
        internal const val REVIEW_NOTIFICATION_ID = 42_042
        internal fun reviewTag(id: String) = "detected-prayer:$id"
        internal fun cancelReview(context: Context, id: String) {
            NotificationManagerCompat.from(context).cancel(reviewTag(id), REVIEW_NOTIFICATION_ID)
        }
        private const val COOLDOWN_MS = 60_000L
    }
}
