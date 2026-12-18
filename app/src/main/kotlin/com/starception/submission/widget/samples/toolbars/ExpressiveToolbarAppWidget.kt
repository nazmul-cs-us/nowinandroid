/*
 * Copyright 2023 The Android Open Source Project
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
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.glance.GlanceId
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import com.starception.submission.R
import com.starception.submission.MainActivity
import com.starception.submission.navigation.TopLevelDestination
import com.starception.submission.widget.StarceptionWidgetTheme
import com.starception.submission.widget.WidgetNavigationBus
import com.starception.submission.widget.WidgetNavigationTarget
import com.starception.submission.widget.loadWidgetThemeSource
import com.starception.submission.widget.samples.toolbars.layout.ExpressiveToolBarButton
import com.starception.submission.widget.samples.toolbars.layout.ExpressiveToolbarLayout

/**
 * The app's five navigation tabs in the existing four-sided cookie shape.
 * Reuses the navigation bar's icons, including the app's dedicated Family artwork.
 */
class ExpressiveToolbarAppWidget : GlanceAppWidget() {
    // Unlike the "Single" size mode, using "Exact" allows us to have better control over rendering in
    // different sizes. And, unlike the "Responsive" mode, it doesn't cause several views for each
    // supported size to be held in the widget host's memory.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val themeSource = loadWidgetThemeSource(context)
        provideContent {
            StarceptionWidgetTheme(themeSource, drawRectangularBackground = false) {
                WidgetContent()
            }
        }
    }

    @Composable
    fun WidgetContent() {
        val context = LocalContext.current
        // Glance is not a Compose UI host; vector painters still need these locals.
        CompositionLocalProvider(
            LocalDensity provides Density(context.resources.displayMetrics.density),
            LocalLayoutDirection provides LayoutDirection.Ltr,
        ) {
            val buttons = WidgetNavigationBus.widgetAppTabs.map { destination ->
                appTabButton(destination)
            }
            ExpressiveToolbarLayout(
                centerButton = buttons.first(),
                cornerButtons = buttons.drop(1),
            )
        }
    }
}

@Composable
internal fun appTabButton(destination: TopLevelDestination): ExpressiveToolBarButton {
    val context = LocalContext.current
    val label = when (destination) {
        TopLevelDestination.HOME -> "Home"
        TopLevelDestination.BOOKMARKS -> "Saved"
        TopLevelDestination.COURSE -> "Course"
        TopLevelDestination.FAMILY -> "Family"
        TopLevelDestination.INTERESTS -> "Interests"
        else -> error("Not a widget shortcut")
    }
    val icon = if (destination.iconRes != null) {
        ImageProvider(destination.iconRes)
    } else {
        val painter = rememberVectorPainter(destination.selectedIcon)
        remember(destination, painter) {
            val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(192f, 192f)) {
                with(painter) { draw(size) }
            }
            ImageProvider(bitmap)
        }
    }
    return ExpressiveToolBarButton(
        iconRes = destination.iconRes ?: R.drawable.flaticon_mosque_15018020,
        imageProvider = icon,
        contentDescription = label,
        onClick = actionStartActivity(WidgetNavigationBus.put(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            WidgetNavigationTarget.AppTab(destination),
        )),
    )
}

class ExpressiveToolbarAppWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ExpressiveToolbarAppWidget()
}
