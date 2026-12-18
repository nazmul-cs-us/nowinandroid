/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.widget.samples.collections

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import com.starception.submission.R
import com.starception.submission.widget.StarceptionWidgetTheme
import com.starception.submission.widget.loadWidgetThemeSource

/**
 * Today's actual prayer times and saved completion status. Review happens in the app.
 */
class CheckListAppWidget : GlanceAppWidget() {
    // Unlike the "Single" size mode, using "Exact" allows us to have better control over rendering in
    // different sizes. And, unlike the "Responsive" mode, it doesn't cause several views for each
    // supported size to be held in the widget host's memory.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = com.starception.submission.widget.loadPrayerWidgetStateCached(context)
        com.starception.submission.util.PrayerTracker.initialize(context)
        val marked = com.starception.submission.util.PrayerTracker.getPrayedPrayers(java.time.LocalDate.now())
        val themeSource = loadWidgetThemeSource(context)

        provideContent {
            StarceptionWidgetTheme(themeSource) {
                com.starception.submission.widget.WidgetLinkList("Prayer checklist", R.drawable.flaticon_mosque_15018020,
                    prayerChecklistWidgetLinks((state as? com.starception.submission.widget.PrayerWidgetState.Available)?.prayers.orEmpty(), marked))
            }
        }
    }

}

internal fun prayerChecklistWidgetLinks(prayers: List<com.starception.submission.widget.WidgetPrayer>, marked: Set<String>) =
    prayers.map { prayer ->
        com.starception.submission.widget.WidgetLink(
            if (prayer.name in marked) R.drawable.sample_checked_circle_icon else R.drawable.sample_circle_icon,
            prayer.name, "${prayer.time} · ${if (prayer.name in marked) "Marked prayed" else "Open to review"}",
            com.starception.submission.widget.WidgetNavigationTarget.AppTab(com.starception.submission.navigation.TopLevelDestination.HOME))
    }.ifEmpty {
        listOf(com.starception.submission.widget.WidgetLink(R.drawable.ic_app_search_schedule_24,
            "Prayer times", "Open the app to set a location",
            com.starception.submission.widget.WidgetNavigationTarget.AppTab(com.starception.submission.navigation.TopLevelDestination.HOME)))
    }

class CheckListAppWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = CheckListAppWidget()

}
