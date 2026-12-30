package com.starception.submission.util

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.ml.SalahExperimentalSettings
import com.starception.submission.ml.AutomaticSalahRecognition
import com.starception.submission.ml.SalahDataSample
import com.starception.submission.ml.SalahPosture
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate
import java.time.ZoneId
import com.starception.submission.ml.SalahSequenceValidator.PrayerState
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SalahDetectionNotifierTest {
    private lateinit var context: Application
    private lateinit var manager: NotificationManager
    private lateinit var notifier: SalahDetectionNotifier
    private var elapsed = 1_000L

    private fun newNotifier(
        prayerNameResolver: DetectedPrayerNameResolver = DetectedPrayerNameResolver { null },
        wallTime: () -> Long = System::currentTimeMillis,
    ) = SalahDetectionNotifier(
        context = context,
        prayerNameResolver = prayerNameResolver,
        completionDispatcher = Dispatchers.Unconfined,
        wallTime = wallTime,
        elapsedRealtime = { elapsed },
    )

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        manager = context.getSystemService(NotificationManager::class.java)
        context.getSharedPreferences(DetectedPrayerSessions.PREFERENCES, 0).edit().clear().commit()
        context.getSharedPreferences("prayer_tracker_prefs", 0).edit().clear().commit()
        context.getSharedPreferences(SalahExperimentalSettings.PREFERENCES, 0).edit().clear().commit()
        context.getSharedPreferences("salah_vehicle_context_v1", 0).edit().clear().commit()
        PrayerAutoMarkFeedbackBus.state.value?.let { PrayerAutoMarkFeedbackBus.consume(it.sessionId) }
        PrayerTracker.initialize(context)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(true)
        notifier = newNotifier()
    }

    @Test fun candidatesAndServiceStartupNeverPostNotifications() {
        for (state in listOf(PrayerState.IDLE, PrayerState.DETECTING, PrayerState.COMPLETED))
            assertFalse(notifier.onState(state, 0, true))
        assertEquals(0, shadowOf(manager).allNotifications.size)
        assertNull(manager.getNotificationChannel(SalahDetectionNotifier.CHANNEL_ID))
    }

    @Test fun confirmationPostsAnHonestSilentNotificationWithoutChangingOptIns() {
        val prefs = context.getSharedPreferences(SalahExperimentalSettings.PREFERENCES, 0)
        val before = prefs.all.toMap()
        assertTrue(notifier.onState(PrayerState.CONFIRMED, 1, true))
        val notification = shadowOf(manager).getNotification(SalahDetectionNotifier.NOTIFICATION_ID)
        assertEquals("Prayer detected", notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Automatic detection · experimental"))
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("1 complete rak’ah observed"))
        assertNull(notification.sound)
        assertNull(notification.vibrate)
        assertNotNull(notification.contentIntent)
        assertNull(shadowOf(context).nextStartedActivity)
        assertEquals(before, prefs.all)
        val channel = manager.getNotificationChannel(SalahDetectionNotifier.CHANNEL_ID)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        assertFalse(channel.canBypassDnd())
    }

    @Test fun repeatedWindowsAndCounterUpdatesDoNotRepostDuringTheSamePrayer() {
        assertTrue(notifier.onState(PrayerState.CONFIRMED, 1, true))
        repeat(500) { elapsed += 1_000; assertFalse(notifier.onState(PrayerState.CONFIRMED, 2, true)) }
        assertEquals(1, shadowOf(manager).allNotifications.size)
        assertTrue(shadowOf(manager).getNotification(SalahDetectionNotifier.NOTIFICATION_ID)
            .extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("1 complete"))
    }

    @Test fun stateFlappingIsThrottledButANewLaterSessionCanNotify() {
        assertTrue(notifier.onState(PrayerState.CONFIRMED, 1, true))
        notifier.onState(PrayerState.IDLE, 0, true)
        elapsed += 1_000
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        notifier.onState(PrayerState.COMPLETED, 2, true)
        elapsed += 60_000
        assertTrue(notifier.onState(PrayerState.CONFIRMED, 1, true))
    }

    @Test fun deniedPermissionAndDisabledNotificationsAreRespected() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        notifier.resetEpisode()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(false)
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }

    @Test fun disabledChannelIsNotReenabled() {
        manager.createNotificationChannel(NotificationChannel(SalahDetectionNotifier.CHANNEL_ID, "User-disabled", NotificationManager.IMPORTANCE_NONE))
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        assertEquals(NotificationManager.IMPORTANCE_NONE, manager.getNotificationChannel(SalahDetectionNotifier.CHANNEL_ID).importance)
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }

    @Test fun disablingExperimentalDetectionPreventsStaleCallbacksFromNotifying() {
        SalahExperimentalSettings.setDetection(context, false)
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }

    @Test fun actualMotionSequenceNotifiesOnlyAfterTheFirstCompleteCycle() {
        val detector = AutomaticSalahRecognition(true)
        fun hold(x: Float, y: Float, z: Float) {
            repeat(15) {
                val sample = SalahDataSample(elapsed, "notification-test", SalahPosture.NOT_PRAYING,
                    FloatArray(5) { x }, FloatArray(5) { y }, FloatArray(5) { z },
                    FloatArray(5), FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, 0f)
                detector.process(sample, SalahPosture.NOT_PRAYING, .99f)?.validation?.let {
                    notifier.onState(it.prayerState, it.rakahCount, true)
                }
                elapsed += 100
            }
        }
        hold(-4.4f, -8.7f, .45f)
        hold(-3.25f, -9.21f, -.41f)
        hold(-4.26f, -8.77f, .46f)
        hold(.02f, -9.77f, -.57f)
        hold(-7.7f, -2.24f, -5.51f)
        assertEquals(0, shadowOf(manager).allNotifications.size)
        hold(.82f, -9.7f, -.96f)
        assertEquals(1, detector.completedRakahs)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test @Config(sdk = [28]) fun preAndroid13DoesNotRequireTheNewRuntimeNotificationPermission() {
        assertTrue(notifier.onState(PrayerState.CONFIRMED, 1, true))
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test fun completedDetectionAutomaticallyMarksResolvedPrayerAndStoresHonestProvenance() {
        PrayerTracker.initialize(context)
        notifier = newNotifier(DetectedPrayerNameResolver { "Asr" })
        assertTrue(notifier.onState(PrayerState.CONFIRMED, 1, true))
        notifier.onState(PrayerState.CONFIRMED, 4, true)
        assertTrue(notifier.onState(PrayerState.COMPLETED, 4, true))
        assertEquals(setOf("Asr"), PrayerTracker.getPrayedPrayersToday())
        val completion = requireNotNull(PrayerTracker.detectedCompletionsToday.value["Asr"])
        assertEquals(4, completion.estimatedRakahs)
        assertFalse(completion.completionConfirmedByUser)
        assertEquals(DetectedPrayerReviewState.AUTO_MARKED,
            DetectedPrayerSessions(context).find(completion.sessionId)?.reviewState)
        val banner = requireNotNull(PrayerAutoMarkFeedbackBus.state.value)
        assertEquals(completion.sessionId, banner.sessionId)
        assertEquals("Asr", banner.prayerName)
        assertEquals(4, banner.estimatedRakahs)
        assertTrue(DetectedPrayerSessions(context).pending().isEmpty())
        assertNull(shadowOf(manager).getNotification(SalahDetectionNotifier.NOTIFICATION_ID))
        assertNull(manager.activeNotifications.firstOrNull { it.id == SalahDetectionNotifier.REVIEW_NOTIFICATION_ID })
        assertFalse(notifier.onState(PrayerState.COMPLETED, 4, true))
        assertEquals(setOf("Asr"), PrayerTracker.getPrayedPrayersToday())
    }

    @Test fun unresolvedPrayerWindowFallsBackToTheExistingReviewFlow() {
        notifier = newNotifier()
        notifier.onState(PrayerState.CONFIRMED, 1, true)
        assertTrue(notifier.onState(PrayerState.COMPLETED, 2, true))
        val pending = DetectedPrayerSessions(context).pending().single()
        assertEquals(2, pending.estimatedRakahs)
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
        val notification = manager.activeNotifications.single { it.id == SalahDetectionNotifier.REVIEW_NOTIFICATION_ID }.notification
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Not marked as prayed"))
        assertEquals("Confirm prayer completed", notification.actions.single().title.toString())
        assertEquals(pending.id, shadowOf(notification.actions.single().actionIntent).savedIntent
            .getStringExtra(PrayerDetectionReviewBus.EXTRA_SESSION))
    }

    @Test fun permissionDenialStillLeavesASuggestionAvailableForInAppReview() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        assertTrue(notifier.onState(PrayerState.COMPLETED, 2, true))
        assertEquals(0, shadowOf(manager).allNotifications.size)
        assertEquals(1, DetectedPrayerSessions(context).pending().size)
    }

    @Test fun resettingMonitoringDoesNotPretendTheUserCompletedAPrayer() {
        notifier.onState(PrayerState.CONFIRMED, 1, true)
        notifier.resetEpisode()
        assertFalse(notifier.onState(PrayerState.COMPLETED, 1, true))
        assertTrue(DetectedPrayerSessions(context).pending().isEmpty())
    }

    @Test fun aSessionCrossingMidnightRetainsTheCandidateStartDate() {
        var now = LocalDate.now().minusDays(1).atTime(23, 59, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        notifier = newNotifier(wallTime = { now })
        notifier.onState(PrayerState.DETECTING, 0, true)
        now += 60_000
        notifier.onState(PrayerState.CONFIRMED, 1, true)
        now += 180_000
        notifier.onState(PrayerState.COMPLETED, 4, true)
        assertEquals(LocalDate.now().minusDays(1), DetectedPrayerSessions(context).pending().single().prayerDate)
    }

    @Test fun oldReviewActionsCannotPointAtANewerSessionOrCancelItsStartNotification() {
        notifier.onState(PrayerState.CONFIRMED, 1, true)
        notifier.onState(PrayerState.COMPLETED, 2, true)
        val first = DetectedPrayerSessions(context).pending().single()
        val firstIntent = shadowOf(manager.activeNotifications.single { it.id == SalahDetectionNotifier.REVIEW_NOTIFICATION_ID }
            .notification.contentIntent).savedIntent
        elapsed += 120_000
        notifier.onState(PrayerState.CONFIRMED, 1, true)
        SalahDetectionNotifier.cancelReview(context, first.id)
        assertNotNull(shadowOf(manager).getNotification(SalahDetectionNotifier.NOTIFICATION_ID))
        notifier.onState(PrayerState.COMPLETED, 3, true)
        val second = DetectedPrayerSessions(context).pending().first { it.id != first.id }
        val secondIntent = shadowOf(manager.activeNotifications.single { it.id == SalahDetectionNotifier.REVIEW_NOTIFICATION_ID }
            .notification.contentIntent).savedIntent
        assertNotEquals(firstIntent.data, secondIntent.data)
        assertEquals(first.id, firstIntent.getStringExtra(PrayerDetectionReviewBus.EXTRA_SESSION))
        assertEquals(second.id, secondIntent.getStringExtra(PrayerDetectionReviewBus.EXTRA_SESSION))
    }

    @Test fun vehicleEvidenceBlocksBothStartAndCompletionReviewWithoutMarkingAnyPrayer() {
        SalahVehicleGuard.recordTransition(context, true, android.os.SystemClock.elapsedRealtime())
        assertFalse(notifier.onState(PrayerState.CONFIRMED, 1, true))
        assertFalse(notifier.onState(PrayerState.COMPLETED, 4, true))
        assertEquals(0, shadowOf(manager).allNotifications.size)
        assertTrue(DetectedPrayerSessions(context).pending().isEmpty())
        assertTrue(PrayerTracker.getPrayedPrayersToday().isEmpty())
    }

    @Test fun enteringVehicleAfterAnEstimateCancelsItsStartNotificationWithoutCreatingAReview() {
        notifier.onState(PrayerState.CONFIRMED, 1, true)
        SalahVehicleGuard.recordTransition(context, true, android.os.SystemClock.elapsedRealtime())
        assertFalse(notifier.onState(PrayerState.COMPLETED, 1, true))
        assertNull(shadowOf(manager).getNotification(SalahDetectionNotifier.NOTIFICATION_ID))
        assertTrue(DetectedPrayerSessions(context).pending().isEmpty())
    }
}
