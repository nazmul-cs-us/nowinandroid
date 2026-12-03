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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.material.button.MaterialButton
import com.google.android.material.listitem.ListItemCardView
import com.google.android.material.listitem.ListItemLayout
import com.google.android.material.listitem.ListItemRevealLayout
import com.google.android.material.listitem.RevealableListItem
import com.google.android.material.listitem.SwipeableListItem
import com.google.android.material.shape.RelativeCornerSize
import kotlin.math.roundToInt
import com.starception.submission.R
import com.google.android.material.R as MaterialR

/** Native Material swipe behavior with the app's news-card shape and readable previews. */
@Composable
internal fun MaterialFurtherReadingListItem(
    title: String,
    source: String,
    itemType: String,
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
    copyExcerpt: String? = excerpt,
    inlinePassage: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val currentOpen = rememberUpdatedState(onOpen)
    val currentExpanded = rememberUpdatedState(onExpandedChange)
    val currentDelete = rememberUpdatedState(onDelete)
    val currentCopy = rememberUpdatedState(listOfNotNull(
        source, title.takeUnless { copyExcerpt?.startsWith(it) == true }, copyExcerpt, details, translationStatus,
    )
        .filter(String::isNotBlank).joinToString("\n\n"))
    AndroidView(
        modifier = modifier.fillMaxWidth().clipToBounds(),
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
            val leftPadding = if (rtl) endPadding else card.contentPaddingLeft
            val rightPadding = if (rtl) card.contentPaddingRight else endPadding
            val topPadding = card.contentPaddingTop
            val bottomPadding = card.contentPaddingBottom
            fun fitVisibleContent(offset: Int) {
                // Reflow text into the visible section once Material's swipe menu settles.
                val left = leftPadding + (-offset).coerceAtLeast(0)
                val right = rightPadding + offset.coerceAtLeast(0)
                if (card.contentPaddingLeft != left || card.contentPaddingRight != right) {
                    card.setContentPadding(left, topPadding, right, bottomPadding)
                }
            }
            fitVisibleContent(0)
            val end = layout.findViewById<MaterialButton>(R.id.reading_end)
            val menuToggle = ReadingMenuToggleDrawable(
                (24 * themed.resources.displayMetrics.density).roundToInt(),
            )
            end.icon = menuToggle
            val start = layout.findViewById<MaterialButton>(R.id.reading_start)
            val copy = layout.findViewById<MaterialButton>(R.id.reading_copy)
            val reveal = layout.findViewById<ListItemRevealLayout>(R.id.reading_actions)
            val delete = layout.findViewById<MaterialButton>(R.id.reading_delete)
            val open = layout.findViewById<MaterialButton>(R.id.reading_open)
            val menuMorph = ReadingActionMorph(reveal, listOf(delete, copy, open), menuToggle)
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
            open.setOnClickListener { read() }
            delete.setOnClickListener {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
                currentExpanded.value(false)
                currentDelete.value?.invoke()
            }
            copy.setOnClickListener {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText(title, currentCopy.value))
                copy.announceForAccessibility("Excerpt copied")
                currentExpanded.value(false)
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END)
            }
            card.addSwipeCallback(object : ListItemCardView.SwipeCallback() {
                private var offset = 0

                override fun onSwipe(swipeOffset: Int) {
                    offset = swipeOffset
                    menuMorph.update(if (layout.layoutDirection == View.LAYOUT_DIRECTION_RTL) offset else -offset)
                    if (layout.swipeState == SwipeableListItem.STATE_OPEN) fitVisibleContent(offset)
                }
                override fun <T> onSwipeStateChanged(newState: Int, activeRevealableListItem: T, gravity: Int)
                    where T : View, T : RevealableListItem {
                    when (newState) {
                        SwipeableListItem.STATE_DRAGGING, SwipeableListItem.STATE_OPEN -> currentExpanded.value(true)
                        SwipeableListItem.STATE_CLOSED -> currentExpanded.value(false)
                        SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION -> { read(); return }
                    }
                    val closed = newState == SwipeableListItem.STATE_CLOSED
                    if (closed || newState == SwipeableListItem.STATE_OPEN) {
                        fitVisibleContent(if (closed) 0 else offset)
                        layout.findViewById<TextView>(R.id.reading_source).maxLines = if (closed) 1 else 2
                    }
                    end.contentDescription = "${if (closed) "Show" else "Hide"} actions for ${layout.tag}"
                }
            })
            layout
        },
        update = { layout ->
            layout.tag = title
            layout.findViewById<TextView>(R.id.reading_title).apply {
                text = inlinePassage ?: title
                maxLines = if (inlinePassage == null) 3 else 7
                setTextColor(colors.onSurface.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_source).apply { text = source; setTextColor(colors.onSurfaceVariant.toArgb()) }
            layout.findViewById<TextView>(R.id.reading_reference).apply {
                text = details
                isVisible = !details.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_type).apply {
                text = itemType
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_translation_status).apply {
                text = translationStatus
                isVisible = !translationStatus.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_excerpt).apply {
                text = excerpt.orEmpty()
                isVisible = inlinePassage == null && !excerpt.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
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
                isEnabled = !copyExcerpt.isNullOrBlank()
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

/** Uses Material's actual reveal distance so a partial swipe can reverse without a jump. */
private class ReadingActionMorph(
    private val reveal: ListItemRevealLayout,
    private val buttons: List<MaterialButton>,
    private val menuToggle: ReadingMenuToggleDrawable,
) {
    private val originalShapes = buttons.associateWith { it.shapeAppearanceModel }

    fun update(revealedWidth: Int) {
        val width = reveal.intrinsicWidth
        if (width <= 0) return
        val progress = (revealedWidth.toFloat() / width).coerceIn(0f, 1f)
        menuToggle.updateProgress(progress)
        val visibleButtons = buttons.filter { it.isVisible }
        val rtl = reveal.layoutDirection == View.LAYOUT_DIRECTION_RTL

        visibleButtons.forEachIndexed { index, button ->
            // The action next to the moving card rounds last. The outside of the group
            // stays rounded while its adjoining edges ease from flat to capsule shaped.
            val delay = (visibleButtons.lastIndex - index) * .12f
            val phase = ((progress - delay) / (1f - delay)).coerceIn(0f, 1f)
            val eased = phase * phase * (3f - 2f * phase)
            val inner = RelativeCornerSize(.12f + .38f * eased)
            val outer = RelativeCornerSize(.5f)
            val start = if (index == 0) outer else inner
            val end = if (index == visibleButtons.lastIndex) outer else inner
            val left = if (rtl) end else start
            val right = if (rtl) start else end
            button.shapeAppearanceModel = originalShapes.getValue(button).toBuilder()
                .setTopLeftCornerSize(left)
                .setBottomLeftCornerSize(left)
                .setTopRightCornerSize(right)
                .setBottomRightCornerSize(right)
                .build()
            button.icon?.alpha = (255f * eased).roundToInt()
        }
    }
}
