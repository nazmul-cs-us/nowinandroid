package com.starception.submission.shared.ui

/** Content shared with the native sheet; showing help never starts sensor capture. */
data class PrayerSensorGuideStep(val title: String, val body: String)

interface PrayerSensorGuideProviding { fun showGuide() }

object PrayerSensorGuide {
    private var provider: PrayerSensorGuideProviding? = null
    val title = "Live sensor experiment"
    val notice = "Experimental · iOS 26+. Locked-screen sensor capture has not been verified on a physical iPhone."
    val steps = listOf(
        PrayerSensorGuideStep("Start while the app is open",
            "In prayer settings, find Background sensor experiment and tap Start sensor experiment. This is a separate, optional session. Close Training Lab first. For estimates after locking, use Recover prayers after locking on supported iPhones instead."),
        PrayerSensorGuideStep("Check that samples are arriving",
            "Wait for the number of paired sensor windows analyzed to increase. A visible Live Activity alone does not mean sensors are working. If iOS refuses the request or motion input is unavailable, use app-open monitoring."),
        PrayerSensorGuideStep("Understand the limits",
            "A session lasts up to 15 minutes. You may try locking the phone or switching apps, but continued capture is not guaranteed. iOS can end the task, and the app stops the experiment if sensor input is interrupted."),
        PrayerSensorGuideStep("Stop and review",
            "Tap Stop sensor experiment in prayer settings, or cancel through the system activity. Counts are experimental estimates, not confirmed prayer completions. Help does not change audio, Focus, prayer marks or monitoring settings."),
    )
    fun register(provider: PrayerSensorGuideProviding) { this.provider = provider }
    fun show() { provider?.showGuide() }
}
