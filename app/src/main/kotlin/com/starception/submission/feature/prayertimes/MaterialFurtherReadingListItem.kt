package com.starception.submission.feature.prayertimes

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.view.TouchDelegate
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import androidx.core.content.res.ResourcesCompat
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.core.designsystem.theme.QuranFonts
import com.starception.submission.core.designsystem.theme.arabicContentRanges
import com.starception.submission.core.designsystem.theme.rememberArabicFontSelection
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    previewEnabled: Boolean = itemType.equals("Hadith", true) || itemType.equals("Dua", true),
    previewContent: ReadingDetailContent = ReadingDetailContent(inlinePassage ?: copyExcerpt.orEmpty()),
    loadPreviewContent: (suspend () -> ReadingDetailContent?)? = null,
    saved: Boolean = false,
    onSave: (() -> Unit)? = null,
    saveEnabled: Boolean = true,
    onPreviewVisibleChange: (Boolean) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val selectedArabicFont by rememberArabicFontSelection(context)
    val arabicTypeface = remember(context, selectedArabicFont) {
        ResourcesCompat.getFont(context, QuranFonts.normalResourceFor(selectedArabicFont))
    }
    val currentOpen = rememberUpdatedState(onOpen)
    val currentExpanded = rememberUpdatedState(onExpandedChange)
    val currentDelete = rememberUpdatedState(onDelete)
    val currentPreviewEnabled = rememberUpdatedState(previewEnabled)
    val currentSave = rememberUpdatedState(onSave)
    var previewVisible by remember { mutableStateOf(false) }
    val currentPreviewObserver = rememberUpdatedState(onPreviewVisibleChange)
    LaunchedEffect(previewVisible) { currentPreviewObserver.value(previewVisible) }
    DisposableEffect(Unit) { onDispose { currentPreviewObserver.value(false) } }
    AndroidView(
        modifier = modifier.fillMaxWidth().clipToBounds(),
        factory = { context ->
            val configuration = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (colors.surface.luminance() < .5f) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            val themed = ContextThemeWrapper(context.createConfigurationContext(configuration),
                MaterialR.style.Theme_Material3Expressive_DayNight_NoActionBar).apply {
                theme.applyStyle(R.style.ThemeOverlay_Starception_FurtherReading, true)
            }
            val layout = LayoutInflater.from(themed).inflate(R.layout.home_further_reading_item, null) as ReadingSwipeListLayout
            val card = layout.findViewById<ListItemCardView>(R.id.reading_card)
            card.setOnLongClickListener {
                if (currentPreviewEnabled.value) {
                    currentExpanded.value(false)
                    layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
                    previewVisible = true
                    true
                } else false
            }
            // Move the existing 48dp action closer to the edge; give that space to the excerpt.
            val endPadding = (4 * themed.resources.displayMetrics.density).roundToInt()
            val rtl = themed.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val leftPadding = if (rtl) endPadding else card.contentPaddingLeft
            val rightPadding = if (rtl) card.contentPaddingRight else endPadding
            // Keep the same line breaks and row height while the card moves.
            card.setContentPadding(leftPadding, card.contentPaddingTop, rightPadding, card.contentPaddingBottom)
            val end = layout.findViewById<MaterialButton>(R.id.reading_end)
            // Keep the menu touch target square without making the source row taller.
            card.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                card.touchDelegate = if (end.isVisible) {
                    val bounds = Rect()
                    end.getDrawingRect(bounds)
                    card.offsetDescendantRectToMyCoords(end, bounds)
                    bounds.top = (bounds.centerY() - end.width / 2).coerceAtLeast(0)
                    bounds.bottom = bounds.top + end.width
                    TouchDelegate(bounds, end)
                } else null
            }
            layout.bindOverflow(card, end)
            val start = layout.findViewById<MaterialButton>(R.id.reading_start)
            val save = layout.findViewById<MaterialButton>(R.id.reading_save)
            val delete = layout.findViewById<MaterialButton>(R.id.reading_delete)
            val open = layout.findViewById<MaterialButton>(R.id.reading_open)
            val primary = layout.findViewById<MaterialButton>(R.id.reading_primary)
            val startReveal = layout.findViewById<ListItemRevealLayout>(R.id.reading_start_actions)
            fun read() {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
                currentExpanded.value(false)
                currentOpen.value()
            }
            card.setOnClickListener {
                if (layout.swipeState == SwipeableListItem.STATE_CLOSED) read()
                else {
                    currentExpanded.value(false)
                    layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END)
                }
            }
            start.setOnClickListener {
                layout.setSwipeState(SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION, Gravity.START)
            }
            end.setOnClickListener {
                val opening = layout.swipeState == SwipeableListItem.STATE_CLOSED
                currentExpanded.value(opening)
                layout.setSwipeState(if (opening) SwipeableListItem.STATE_OPEN else SwipeableListItem.STATE_CLOSED, Gravity.END)
            }
            primary.setOnClickListener {
                if (currentDelete.value != null) {
                    layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.START, false)
                    currentExpanded.value(false)
                    currentDelete.value?.invoke()
                } else read()
            }
            open.setOnClickListener { read() }
            delete.setOnClickListener {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END, false)
                currentExpanded.value(false)
                currentDelete.value?.invoke()
            }
            save.setOnClickListener {
                currentSave.value?.invoke()
                currentExpanded.value(false)
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END)
            }
            card.addSwipeCallback(object : ListItemCardView.SwipeCallback() {
                // Let ListItemLayout/ListItemRevealLayout own position, resizing,
                // icon fading and settling exactly as in Material's swipe catalog.
                override fun onSwipe(swipeOffset: Int) = Unit
                override fun <T> onSwipeStateChanged(newState: Int, activeRevealableListItem: T, gravity: Int)
                    where T : View, T : RevealableListItem {
                    layout.pinOverflow(newState != SwipeableListItem.STATE_CLOSED)
                    when (newState) {
                        SwipeableListItem.STATE_DRAGGING, SwipeableListItem.STATE_OPEN -> currentExpanded.value(true)
                        SwipeableListItem.STATE_CLOSED -> currentExpanded.value(false)
                        SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION -> {
                            // Destructive actions are always an explicit tap, never a full swipe.
                            // Keep Material's fully expanded Delete visible until it is tapped.
                            if (activeRevealableListItem === startReveal && currentDelete.value != null)
                                currentExpanded.value(true)
                            else read()
                            return
                        }
                    }
                    val closed = newState == SwipeableListItem.STATE_CLOSED
                    end.contentDescription = "${if (closed) "Show" else "Hide"} actions for ${layout.tag}"
                }
            })
            layout
        },
        update = { layout ->
            layout.tag = title
            layout.findViewById<TextView>(R.id.reading_title).apply {
                text = readingTextWithArabicFont(inlinePassage ?: title, arabicTypeface)
                if (Build.VERSION.SDK_INT >= 26) justificationMode =
                    if (inlinePassage != null) Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE
                maxLines = if (inlinePassage == null) 3 else 7
                setTextColor(colors.onSurface.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_source).apply {
                text = readingTextWithArabicFont(source, arabicTypeface)
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_reference).apply {
                text = details?.let { readingTextWithArabicFont(it, arabicTypeface) }
                isVisible = !details.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_type).apply {
                text = readingTextWithArabicFont(itemType, arabicTypeface)
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_translation_status).apply {
                text = translationStatus?.let { readingTextWithArabicFont(it, arabicTypeface) }
                isVisible = !translationStatus.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            layout.findViewById<TextView>(R.id.reading_excerpt).apply {
                text = readingTextWithArabicFont(excerpt.orEmpty(), arabicTypeface)
                if (Build.VERSION.SDK_INT >= 26) justificationMode = Layout.JUSTIFICATION_MODE_INTER_WORD
                isVisible = inlinePassage == null && !excerpt.isNullOrBlank()
                setTextColor(colors.onSurfaceVariant.toArgb())
            }
            val card = layout.findViewById<ListItemCardView>(R.id.reading_card)
            card.isLongClickable = previewEnabled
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
            layout.findViewById<MaterialButton>(R.id.reading_save).apply {
                contentDescription = "${if (saved) "Remove from Saved" else "Save reading"}: $title"
                isEnabled = onSave != null && saveEnabled
                isSelected = saved
                ViewCompat.setStateDescription(this, if (saved) "Saved" else "Not saved")
                setIconResource(if (saved) R.drawable.widget_bookmark else R.drawable.widget_bookmark_outline)
                backgroundTintList = ColorStateList.valueOf((if (saved) colors.primaryContainer else colors.secondaryContainer).toArgb())
                iconTint = ColorStateList.valueOf((if (saved) colors.onPrimaryContainer else colors.onSecondaryContainer).toArgb())
            }
            layout.findViewById<MaterialButton>(R.id.reading_delete).apply {
                val changed = isVisible != (onDelete != null)
                isVisible = onDelete != null
                if (changed) layout.findViewById<ListItemRevealLayout>(R.id.reading_actions).resetIntrinsicWidth()
                contentDescription = "Delete recommendation: $title"
                backgroundTintList = ColorStateList.valueOf(colors.errorContainer.toArgb())
                iconTint = ColorStateList.valueOf(colors.onErrorContainer.toArgb())
            }
            for (id in listOf(R.id.reading_open)) {
                layout.findViewById<MaterialButton>(id).apply {
                    contentDescription = "Open $title"
                    backgroundTintList = ColorStateList.valueOf(colors.primary.toArgb())
                    iconTint = ColorStateList.valueOf(colors.onPrimary.toArgb())
                }
            }
            layout.findViewById<MaterialButton>(R.id.reading_primary).apply {
                val deleteAction = onDelete != null
                val desiredWidth = (64 * resources.displayMetrics.density).roundToInt()
                if (layoutParams.width != desiredWidth) {
                    layoutParams = layoutParams.apply { width = desiredWidth }
                    layout.findViewById<ListItemRevealLayout>(R.id.reading_start_actions).resetIntrinsicWidth()
                }
                // Use the catalog's icon-only action: icon-button text auto-sizing
                // can otherwise leave a tiny label after the collapsed measurement.
                text = ""
                iconPadding = 0
                iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
                setIconResource(if (deleteAction) R.drawable.ic_reading_delete else R.drawable.flaticon_open_email_5804404)
                contentDescription = if (deleteAction) "Delete recommendation: $title" else "Open $title"
                backgroundTintList = ColorStateList.valueOf((if (deleteAction) colors.errorContainer else colors.primary).toArgb())
                iconTint = ColorStateList.valueOf((if (deleteAction) colors.onErrorContainer else colors.onPrimary).toArgb())
                setTextColor((if (deleteAction) colors.onErrorContainer else colors.onPrimary).toArgb())
            }
            layout.findViewById<ListItemRevealLayout>(R.id.reading_start_actions).primaryActionSwipeMode =
                if (onDelete != null) RevealableListItem.PRIMARY_ACTION_SWIPE_INDIRECT else RevealableListItem.PRIMARY_ACTION_SWIPE_DIRECT
            val state = layout.swipeState
            if (!expanded && state != SwipeableListItem.STATE_CLOSED && state != SwipeableListItem.STATE_DRAGGING) {
                layout.setSwipeState(SwipeableListItem.STATE_CLOSED, Gravity.END)
            } else if (expanded && state == SwipeableListItem.STATE_CLOSED) {
                layout.setSwipeState(SwipeableListItem.STATE_OPEN, Gravity.END)
            }
        },
    )
    if (previewVisible) ReadingDetailsPopup(title, source, details, translationStatus, previewContent,
        onDismiss = { previewVisible = false }, onOpen = onOpen, loadContent = loadPreviewContent)
}

/** Keep English typography and source text untouched; span only the Arabic runs. */
internal fun readingTextWithArabicFont(text: String, typeface: Typeface?): CharSequence {
    if (typeface == null) return text
    val ranges = arabicContentRanges(text)
    if (ranges.isEmpty()) return text
    return SpannableString(text).apply {
        for (range in ranges) setSpan(TypefaceSpan(typeface), range.first, range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
