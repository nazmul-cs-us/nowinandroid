package com.starception.submission.settings.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberAppGuideStore(): AppGuideStore {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val preferences = context.getSharedPreferences("deenly_app_guide", Context.MODE_PRIVATE)
        object : AppGuideStore {
            override fun visited(section: GuideSection) = preferences.getBoolean("visited_" + section.name, false)
            override fun visit(section: GuideSection) { preferences.edit().putBoolean("visited_" + section.name, true).apply() }
            override fun tipSeen(section: GuideSection) = preferences.getBoolean(APP_GUIDE_TIP_PREFIX + (section.tipKey ?: section.name), false)
            override fun markTipSeen(section: GuideSection) { preferences.edit().putBoolean(APP_GUIDE_TIP_PREFIX + (section.tipKey ?: section.name), true).apply() }
            override fun resetTips() {
                preferences.edit().apply {
                    GuideSection.entries.forEach { remove(APP_GUIDE_TIP_PREFIX + (it.tipKey ?: it.name)) }
                }.apply()
            }
            override fun tipsEnabled() = preferences.getBoolean("tips_enabled", true)
            override fun setTipsEnabled(enabled: Boolean) { preferences.edit().putBoolean("tips_enabled", enabled).apply() }
        }
    }
}

@Composable
internal actual fun AppGuideBackHandler(enabled: Boolean, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}
