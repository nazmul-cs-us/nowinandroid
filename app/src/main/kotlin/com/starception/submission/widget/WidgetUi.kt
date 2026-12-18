package com.starception.submission.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.action.Action
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentHeight
import androidx.glance.unit.ColorProvider
import com.starception.submission.MainActivity

internal fun widgetOpenAction(context: Context, target: WidgetNavigationTarget): Action = actionStartActivity(
    WidgetNavigationBus.put(Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), target),
)

/** Glance has no Compose UI host; provide what the shared navigation vectors need. */
@Composable
internal fun WidgetIconEnvironment(content: @Composable () -> Unit) {
    val context = LocalContext.current
    CompositionLocalProvider(
        LocalDensity provides Density(context.resources.displayMetrics.density),
        LocalLayoutDirection provides if (context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL)
            LayoutDirection.Rtl else LayoutDirection.Ltr,
        content = content,
    )
}

/** Synthetic IDs belong to non-interactive snapshots, not placed launcher widgets. */
@Composable
internal fun isWidgetPreview(): Boolean = (LocalGlanceId.current as? AppWidgetId)?.appWidgetId?.let { it < 0 } == true

/** Shared single-line Ubuntu header, with the same 48dp action space as placed widgets. */
@Composable
internal fun WidgetTitleBar(
    startIcon: ImageProvider,
    title: String,
    iconColor: ColorProvider = GlanceTheme.colors.primary,
    textColor: ColorProvider = GlanceTheme.colors.onSurface,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(GlanceModifier.fillMaxWidth().height(48.dp).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Image(startIcon, null, modifier = GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(iconColor))
        Spacer(GlanceModifier.width(8.dp))
        WidgetText(title, size = 15.sp, color = textColor, weight = WidgetFontWeight.Bold,
            maxLines = 1, modifier = GlanceModifier.defaultWeight().wrapContentHeight())
        actions()
    }
}
