/*
 * Copyright 2024 The Android Open Source Project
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

package com.starception.submission.widget.samples.toolbars

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import com.starception.submission.R
import com.starception.submission.widget.StarceptionWidgetTheme
import com.starception.submission.widget.loadWidgetThemeSource
import com.starception.submission.widget.samples.toolbars.layout.SearchToolBarButton
import com.starception.submission.widget.samples.toolbars.layout.SearchToolBarLayout
import androidx.glance.LocalContext
import com.starception.submission.widget.WidgetNavigationBus
import com.starception.submission.widget.WidgetNavigationTarget
import com.starception.submission.widget.WidgetIconEnvironment
import com.starception.submission.widget.widgetOpenAction
import com.starception.submission.core.ui.R as CoreUiR

/**
 * A widget to demonstrate the [SearchToolBarLayout].
 */
class SearchToolBarAppWidget : GlanceAppWidget() {
    // Unlike the "Single" size mode, using "Exact" allows us to have better control over rendering in
    // different sizes. And, unlike the "Responsive" mode, it doesn't cause several views for each
    // supported size to be held in the widget host's memory.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val themeSource = loadWidgetThemeSource(context)
        provideContent {
            StarceptionWidgetTheme(themeSource) {
                WidgetContent()
            }
        }
    }

    @Composable
    fun WidgetContent() {
        val context = LocalContext.current
        WidgetIconEnvironment {
        SearchToolBarLayout(
            searchButton = SearchToolBarButton(
                iconRes = CoreUiR.drawable.flaticon_search_152536,
                contentDescription = "Search Deenly",
                text = "Search Deenly",
                onClick = widgetOpenAction(context, WidgetNavigationTarget.Search),
            ),
            trailingButtons = WidgetNavigationBus.widgetAppTabs.drop(1).map { destination ->
                val action = appTabButton(destination)
                SearchToolBarButton(action.iconRes, action.contentDescription, action.onClick,
                    imageProvider = action.imageProvider)
            },
        )
        }
    }
}

/**
 * Receiver registered in the manifest for the [SearchToolBarAppWidget].
 */
class SearchToolBarAppWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SearchToolBarAppWidget()
}
