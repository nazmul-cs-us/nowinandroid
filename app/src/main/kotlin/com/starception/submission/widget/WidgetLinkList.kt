package com.starception.submission.widget

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.starception.submission.R
import com.starception.submission.widget.samples.collections.layout.RoundedScrollingLazyColumn

internal data class WidgetLink(@DrawableRes val icon: Int, val title: String, val detail: String,
    val target: WidgetNavigationTarget)

/** Read-only rows open the real app; they never imitate switches or silently mark a prayer. */
@Composable
internal fun WidgetLinkList(title: String, @DrawableRes icon: Int, items: List<WidgetLink>) {
    val context = LocalContext.current
    WidgetScaffold(backgroundColor = LocalWidgetHostBackground.current, titleBar = {
        WidgetTitleBar(ImageProvider(icon), title)
    }) {
        RoundedScrollingLazyColumn(items = items, itemContentProvider = { item ->
            Row(GlanceModifier.fillMaxWidth().height(56.dp).cornerRadius(16.dp)
                .background(GlanceTheme.colors.secondaryContainer)
                .clickable(widgetOpenAction(context, item.target)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(item.icon), null, GlanceModifier.size(22.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer))
                Spacer(GlanceModifier.width(10.dp))
                Column(GlanceModifier.defaultWeight()) {
                    WidgetText(item.title, 14.sp, GlanceTheme.colors.onSecondaryContainer,
                        weight = WidgetFontWeight.Bold, maxLines = 1)
                    WidgetText(item.detail, 11.sp, GlanceTheme.colors.onSecondaryContainer,
                        weight = WidgetFontWeight.Regular, maxLines = 1)
                }
                Image(ImageProvider(R.drawable.ic_reading_arrow_forward), null, GlanceModifier.size(16.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer))
            }
        })
    }
}
