package com.starception.submission.core.designsystem.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** One app-wide choice for Arabic content; never applied to translation or UI fonts. */
object ArabicFontSettings {
    const val PREFERENCES = "quran_prefs"
    const val KEY = "arabic_font"
    const val DEFAULT = "indopak_script"

    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun current(context: Context): String = preferences(context).getString(KEY, DEFAULT) ?: DEFAULT

    fun select(context: Context, selection: String) {
        require(selection in QuranFonts.selections)
        preferences(context).edit().putString(KEY, selection).apply()
    }
}

@Composable
fun rememberArabicFontSelection(context: Context = LocalContext.current): State<String> {
    val preferences = remember(context.applicationContext) { ArabicFontSettings.preferences(context) }
    val selection = remember(preferences) {
        mutableStateOf(preferences.getString(ArabicFontSettings.KEY, ArabicFontSettings.DEFAULT) ?: ArabicFontSettings.DEFAULT)
    }
    DisposableEffect(preferences) {
        fun refresh() {
            selection.value = preferences.getString(ArabicFontSettings.KEY, ArabicFontSettings.DEFAULT) ?: ArabicFontSettings.DEFAULT
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == ArabicFontSettings.KEY) refresh()
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        refresh() // Cover edits between the initial read and listener registration.
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return selection
}
