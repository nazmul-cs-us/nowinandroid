/*
 * Copyright 2024 The Android Open Source Project
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 */
package com.starception.submission.widget

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.unit.ColorProvider

/** Same slots/padding as AndroidX Scaffold, with an image-capable single background view. */
@Composable
internal fun WidgetScaffold(
    modifier: GlanceModifier = GlanceModifier,
    titleBar: (@Composable () -> Unit)? = null,
    backgroundColor: ColorProvider = GlanceTheme.colors.widgetBackground,
    horizontalPadding: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    if (LocalWidgetPlateImage.current == null) {
        androidx.glance.appwidget.components.Scaffold(modifier = modifier, titleBar = titleBar,
            backgroundColor = backgroundColor, horizontalPadding = horizontalPadding, content = content)
        return
    }
    // Mirrors AndroidX's layout contract; only the background paint differs.
    val corner = if (Build.VERSION.SDK_INT >= 31) GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
        else GlanceModifier
    Column(modifier.fillMaxSize().themedWidgetPlate().appWidgetBackground().then(corner)) {
        titleBar?.invoke()
        Box(GlanceModifier.padding(horizontal = horizontalPadding).defaultWeight(), content = content)
    }
}
