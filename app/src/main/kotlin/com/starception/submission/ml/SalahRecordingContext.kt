package com.starception.submission.ml

import android.content.Context
import android.os.Build
import org.json.JSONObject

enum class SalahPocketPlacement(val jsonValue: String, val label: String) {
    UNKNOWN("unknown", "Not specified"),
    FRONT_TROUSER("front_trouser", "Front trouser pocket"),
    SHIRT_CHEST("shirt_chest", "Shirt / chest pocket"),
}

/** Dataset context only. It must never become a required runtime prayer-detection setting. */
data class SalahRecordingContext(
    val pocket: SalahPocketPlacement,
    val participantCode: String?,
    val deviceModel: String,
) {
    fun appendTo(json: JSONObject) {
        json.put("pocket_placement", pocket.jsonValue)
        json.put("device_model", deviceModel)
        participantCode?.let { json.put("participant_id", it) }
    }

    companion object {
        const val PREFERENCES = "salah_recording_context"
        const val POCKET_KEY = "pocket_placement"
        const val PARTICIPANT_KEY = "participant_code"
        private val codePattern = Regex("[A-Za-z0-9_-]{1,32}")

        fun capture(context: Context): SalahRecordingContext {
            val prefs = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            val pocket = SalahPocketPlacement.entries.firstOrNull { it.jsonValue == prefs.getString(POCKET_KEY, null) }
                ?: SalahPocketPlacement.UNKNOWN
            val code = prefs.getString(PARTICIPANT_KEY, null)?.takeIf { codePattern.matches(it) }
            return SalahRecordingContext(pocket, code, "${Build.MANUFACTURER}/${Build.MODEL}")
        }

        fun selectPocket(context: Context, pocket: SalahPocketPlacement) {
            context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putString(POCKET_KEY, pocket.jsonValue).apply()
        }

        fun setParticipantCode(context: Context, code: String) {
            require(code.isEmpty() || codePattern.matches(code)) { "Use an anonymous code of up to 32 letters, digits, underscores or hyphens" }
            context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putString(PARTICIPANT_KEY, code.takeIf(String::isNotEmpty)).apply()
        }
    }
}
