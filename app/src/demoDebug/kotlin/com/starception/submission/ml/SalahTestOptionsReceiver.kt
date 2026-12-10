package com.starception.submission.ml

import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.starception.submission.BuildConfig
import com.starception.submission.util.ActivityTracker

/** Protected by the platform DUMP permission and declared only in demoDebug. */
class SalahTestOptionsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!BuildConfig.DEBUG || intent.action != "com.starception.submission.SET_SALAH_TEST_OPTIONS") return
        val status = runCatching { SalahModelStatus.read(context) }.getOrNull()
        if (status?.experimental != true) {
            resultCode = Activity.RESULT_CANCELED
            resultData = "No experimental model is installed; nothing changed"
            return
        }
        val mode = intent.getStringExtra("announcement_mode")?.let { value ->
            SalahTestAnnouncementMode.entries.firstOrNull { it.name == value }
        }
        if (intent.hasExtra("announcement_mode") && mode == null) {
            resultCode = Activity.RESULT_CANCELED
            resultData = "Invalid announcement mode; nothing changed"
            return
        }
        if (intent.hasExtra("detection")) SalahExperimentalSettings.setDetection(context, intent.getBooleanExtra("detection", false))
        if (intent.hasExtra("dnd")) SalahExperimentalSettings.setDnd(context, intent.getBooleanExtra("dnd", false))
        if (intent.hasExtra("announcements")) SalahExperimentalSettings.setAnnouncements(context, intent.getBooleanExtra("announcements", false))
        mode?.let { SalahExperimentalSettings.setAnnouncementMode(context, it) }
        ActivityTracker.initialize(context.applicationContext, startDetectionNow = true)
        ActivityTracker.refreshSalahExperimentOptions()
        val options = SalahExperimentalSettings.read(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        resultCode = Activity.RESULT_OK
        resultData = "model_v${status.version} experimental=true detection_running=${ActivityTracker.isSalahDetectionActive()} " +
            "dnd_requested=${options.dnd} dnd_access=${manager.isNotificationPolicyAccessGranted} " +
            "announcements=${options.announcements} mode=${options.announcementMode.name}"
    }
}
