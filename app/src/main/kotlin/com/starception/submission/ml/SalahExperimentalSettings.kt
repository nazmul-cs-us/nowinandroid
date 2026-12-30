package com.starception.submission.ml

import android.content.Context
import com.starception.submission.BuildConfig

enum class SalahTestAnnouncementMode { SPEAK, VIBRATE }

data class SalahTestOptions(val detection: Boolean = true, val dnd: Boolean = BuildConfig.DEBUG,
    val announcements: Boolean = false, val announcementMode: SalahTestAnnouncementMode = SalahTestAnnouncementMode.SPEAK)

/** Local controls for a debug experiment; never change the model's validation status. */
object SalahExperimentalSettings {
    const val PREFERENCES = "salah_experimental_testing"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun read(context: Context): SalahTestOptions {
        val prefs = prefs(context)
        val mode = runCatching { SalahTestAnnouncementMode.valueOf(prefs.getString("announcement_mode", "SPEAK")!!) }
            .getOrDefault(SalahTestAnnouncementMode.SPEAK)
        return SalahTestOptions(prefs.getBoolean("detection", true), prefs.getBoolean("dnd", BuildConfig.DEBUG),
            prefs.getBoolean("announcements", false), mode)
    }

    fun setDetection(context: Context, value: Boolean) { prefs(context).edit().putBoolean("detection", value).apply() }
    fun setDnd(context: Context, value: Boolean) { prefs(context).edit().putBoolean("dnd", value).apply() }
    fun setAnnouncements(context: Context, value: Boolean) { prefs(context).edit().putBoolean("announcements", value).apply() }
    fun setAnnouncementMode(context: Context, value: SalahTestAnnouncementMode) {
        prefs(context).edit().putString("announcement_mode", value.name).apply()
    }
    fun stopAll(context: Context) {
        prefs(context).edit().putBoolean("detection", false).putBoolean("dnd", false).putBoolean("announcements", false).apply()
    }

    @JvmStatic fun detectionAllowed(context: Context, status: SalahModelStatus): Boolean =
        !status.experimental || (BuildConfig.DEBUG && read(context).detection)
    @JvmStatic fun dndAllowed(context: Context, status: SalahModelStatus): Boolean {
        val options = read(context)
        return status.allowsAutomaticEffects || (BuildConfig.DEBUG && options.detection && options.dnd)
    }
    @JvmStatic fun announcementsAllowed(context: Context, status: SalahModelStatus): Boolean {
        val options = read(context)
        return status.allowsAutomaticEffects || (BuildConfig.DEBUG && options.detection && options.announcements)
    }
}
