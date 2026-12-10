package com.starception.submission.feature.quran

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

data class ReciterSelection(
    val id: String? = null,
    val name: String = DEFAULT_RECITER_NAME,
    val riwayah: String = "",
    val matchedAudio: Boolean = false,
)

const val DEFAULT_RECITER_NAME = "Mishary Rashid Al-Alafasy"

/** Observe edits made by any picker, including an already-open reader or Settings page. */
class ReciterSelectionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("quran_reciter", Context.MODE_PRIVATE)
    private val quranPreferences = context.applicationContext.getSharedPreferences("quran_prefs", Context.MODE_PRIVATE)

    fun current(): ReciterSelection {
        val id = preferences.getString("selected_id", null)
        val matched = id == null && preferences.getBoolean("selected_matched_audio", false)
        val legacyName = preferences.getString("selected_name", null).orEmpty()
        return ReciterSelection(
            id = id,
            name = legacyName.substringBefore(" · ").takeIf { it.isNotBlank() && it != "Deenly audio" }
                ?: DEFAULT_RECITER_NAME,
            riwayah = preferences.getString("selected_riwayah", null)
                ?: legacyName.substringAfter(" · ", ""),
            matchedAudio = matched,
        )
    }

    val selections: Flow<ReciterSelection> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith("selected_")) trySend(current())
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(current())
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun hasTranslationAudioSelection(): Boolean =
        quranPreferences.getString("quran_translation", "ar") in setOf("bn", "en", "ur", "hi")

    fun select(reciter: ReciterCatalog.Reciter?) {
        // Every entry in this picker is Arabic (including the default). Keep
        // the language selector and playback preference in sync with the voice.
        quranPreferences.edit()
            .putString("quran_translation", "ar")
            .putString("audio_language", AudioLanguage.ARABIC_ONLY.name)
            .apply()
        preferences.edit().apply {
            putBoolean("selected_matched_audio", false)
            if (reciter == null) {
                remove("selected_id")
                remove("selected_server")
                remove("selected_surahs")
                remove("selected_riwayah")
                putString("selected_name", DEFAULT_RECITER_NAME)
            } else {
                putString("selected_id", reciter.id)
                putString("selected_name", reciter.name)
                putString("selected_riwayah", reciter.riwaya)
                putString("selected_server", reciter.server)
                putString("selected_surahs", reciter.surahs.joinToString(","))
            }
        }.apply()
    }

    /** Explicit source selection, not an inference from a reciter's name. */
    fun selectMatchedAudio() {
        quranPreferences.edit().putString("quran_translation", "ar")
            .putString("audio_language", AudioLanguage.ARABIC_ONLY.name).apply()
        preferences.edit().remove("selected_id").remove("selected_server").remove("selected_surahs")
            .putString("selected_name", DEFAULT_RECITER_NAME).putBoolean("selected_matched_audio", true)
            .putString("selected_riwayah", "Ayah-synced · Quran.com")
            // Choosing the source again revives its offer after a "Not now".
            .putBoolean("matched_audio_promo_dismissed", false).apply()
    }
}
