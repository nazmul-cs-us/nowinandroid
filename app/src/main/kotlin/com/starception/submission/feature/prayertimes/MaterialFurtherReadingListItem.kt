package com.starception.submission.feature.prayertimes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.material.button.MaterialButton
import com.google.android.material.listitem.ListItemCardView
import com.google.android.material.listitem.ListItemLayout
import com.google.android.material.listitem.RevealableListItem
import com.google.android.material.listitem.SwipeableListItem
import kotlin.math.roundToInt
import com.starception.submission.R
import com.google.android.material.R as MaterialR

/** Native Material swipe behavior with the app's news-card shape and readable previews. */
@Composable
internal fun MaterialFurtherReadingListItem(
    title: String,
    source: String,
    details: String?,
    excerpt: String?,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    last: Boolean = false,
    translationStatus: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val currentOpen = rememberUpdatedState(onOpen)
    val currentExpanded = rememberUpdatedState(onExpandedChange)
    val currentDelete = rememberUpdatedState(onDelete)
    val currentCopy = rememberUpdatedState(listOfNotNull(source, title, excerpt, details, translationStatus)
        .filter(String::isNotBlank).joinToString("\n\n"))
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (colors.surface.luminance() < .5f) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val themed = ContextThemeWrapper(context.createConfigurationContext(configuration),
                MaterialR.style.Theme_Material3Expressive_DayNight_NoActionBar)
            val layout = LayoutInflater.from(themed).inflate(R.layout.home_further_reading_item, null) as ListItemLayout
            val card = layout.findViewById<ListItemCardView>(R.id.reading_card)
            // Move the existing 48dp action closer to the edge; give that space to the excerpt.
            val endPadding = (4 * themed.resources.displayMetrics.density).roundToInt()
            val rtl = themed.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            card.setContentPadding(
                if (rtl) endPadding else card.contentPaddingLeft,
                card.contentPaddingTop,
                if (rtl) card.contentPaddingRight else endPadding,
                card.contentPaddingBottom,
            )
            val end = layout.findViewById<MaterialButton>(R.id.reading_end)
            val start = layout.findViewById<MaterialButton>(R.id.reading_start)
            val copy = layout.findViewById<MaterialButton>(R.id.reading_copy)
            fun read() {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
                currentExpanded.value(false)
                currentOpen.value()
            }
            card.setOnClickListener { read() }
            start.setOnClickListener {
                layout.setSwipeState(SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION, Gravity.START)
            }
            end.setOnClickListener {
                val opening = layout.swipeState == SwipeableListItem.STATE_CLOSED
                currentExpanded.value(opening)
                layout.setSwipeState(if (opening) SwipeableListItem.STATE_OPEN else SwipeableListItem.STATE_CLOSED, Gravity.END)
            }
            layout.findViewById<MaterialButton>(R.id.reading_primary).setOnClickListener { read() }
            layout.findViewById<MaterialButton>(R.id.reading_open).setOnClickListener { read() }
            layout.findViewById<MaterialButton>(R.id.reading_delete).setOnClickListener {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
                currentExpanded.value(false)
                currentDelete.value?.invoke()
            }
            copy.setOnClickListener {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText(title, currentCopy.value))
                copy.announceForAccessibility("Excerpt copied")
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END)
            }
            card.addSwipeCallback(object : ListItemCardView.SwipeCallback() {
                override fun onSwipe(swipeOffset: Int) = Unit
                override fun <T> onSwipeStateChanged(newState: Int, activeRevealableListItem: T, gravity: Int)
                    where T : View, T : RevealableListItem {
                    when (newState) {
                        SwipeableListItem.STATE_DRAGGING, SwipeableListItem.STATE_OPEN -> currentExpanded.value(true)
                        SwipeableListItem.STATE_CLOSED -> currentExpanded.value(false)
                        SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION -> { read(); return }
                    }
                    val closed = newState == SwipeableListItem.STATE_CLOSED
                    end.setIconResource(if (closed) R.drawable.ic_reading_arrow_forward else R.drawable.ic_reading_arrow_back)
                    end.contentDescription = "${if (closed) "Show" else "Hide"} actions for ${layout.findViewById<TextView>(R.id.reading_title).text}"
                }
            })
            layout
        },
        update = { layout ->
            layout.tag = title
            layout.findViewById<TextView>(R.id.reading_title).apply { text = title; setTextColor(colors.onSurface.toArgb()) }
            layout.findViewById<TextView>(R.id.reading_source).apply { text = source; setTextColor(colors.onSurfaceVariant.toArgb()) }
            layout.findViewById<TextView>(R.id.reading_reference).apply {
                text = details
                isVisible = !details.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_translation_status).apply {
                text = translationStatus
                isVisible = !translationStatus.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_excerpt).apply { text = excerpt.orEmpty(); setTextColor(colors.onSurfaceVariant.toArgb()) }
            val card = layout.findViewById<ListItemCardView>(R.id.reading_card)
            card.setCardBackgroundColor(colors.surface.toArgb())
            card.strokeWidth = 0
            // Keep the library's positional states; the explicit shape matches news cards.
            layout.updateAppearance(if (first) 0 else 1, if (last) (if (first) 1 else 2) else 3)
            for (id in listOf(R.id.reading_start, R.id.reading_end)) {
                layout.findViewById<MaterialButton>(id).iconTint = ColorStateList.valueOf(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<MaterialButton>(R.id.reading_start).contentDescription = "Read $title"
            layout.findViewById<MaterialButton>(R.id.reading_end).contentDescription =
                "${if (expanded) "Hide" else "Show"} actions for $title"
            layout.findViewById<MaterialButton>(R.id.reading_copy).apply {
                contentDescription = "Copy excerpt from $title"
                isEnabled = !excerpt.isNullOrBlank()
                backgroundTintList = ColorStateList.valueOf(colors.secondaryContainer.toArgb())
                iconTint = ColorStateList.valueOf(colors.onSecondaryContainer.toArgb())
            }
            layout.findViewById<MaterialButton>(R.id.reading_delete).apply {
                isVisible = onDelete != null
                contentDescription = "Delete recommendation: $title"
                backgroundTintList = ColorStateList.valueOf(colors.errorContainer.toArgb())
                iconTint = ColorStateList.valueOf(colors.onErrorContainer.toArgb())
            }
            for (id in listOf(R.id.reading_open, R.id.reading_primary)) {
                layout.findViewById<MaterialButton>(id).apply {
                    contentDescription = "Open $title"
                    backgroundTintList = ColorStateList.valueOf(colors.primary.toArgb())
                    iconTint = ColorStateList.valueOf(colors.onPrimary.toArgb())
                }
            }
            val state = layout.swipeState
            if (!expanded && state != SwipeableListItem.STATE_CLOSED && state != SwipeableListItem.STATE_DRAGGING) {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END)
            } else if (expanded && state == SwipeableListItem.STATE_CLOSED) {
                layout.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.END)
            }
        },
    )
}
