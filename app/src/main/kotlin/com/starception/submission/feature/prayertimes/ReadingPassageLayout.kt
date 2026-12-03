package com.starception.submission.feature.prayertimes

import android.content.Context
import android.graphics.Canvas
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.widget.AppCompatTextView
import com.starception.submission.R
import kotlin.math.roundToInt

/** Lets the preview share a row with the menu without reserving its width on every line. */
internal class ReadingPassageLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private var menuTop = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val title = findViewById<ReadingPassageTextView>(R.id.reading_title)
        val excerpt = findViewById<ReadingPassageTextView>(R.id.reading_excerpt)
        val menu = findViewById<View>(R.id.reading_end)

        title.setExclusion(0, 0, 0)
        excerpt.setExclusion(0, 0, 0)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)

        val titleHeight = title.measuredHeight
        val passageHeight = titleHeight + if (excerpt.visibility == GONE) 0 else excerpt.measuredHeight
        menuTop = ((passageHeight - menu.measuredHeight) / 2).coerceAtLeast(0)

        // The icon is 24dp across in a 48dp touch target. Give the visible glyph room
        // without taking the entire touch target away from the line of text.
        val touchSlop = (8 * resources.displayMetrics.density).roundToInt()
        val textPaddingEnd = (title.parent as View).paddingEnd
        val exclusion = (menu.measuredWidth - touchSlop - textPaddingEnd).coerceAtLeast(0)
        val menuBottom = menuTop + menu.measuredHeight
        title.setExclusion(menuTop + touchSlop, menuBottom - touchSlop, exclusion)
        excerpt.setExclusion(menuTop + touchSlop - titleHeight, menuBottom - touchSlop - titleHeight, exclusion)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (title.measuredHeight != titleHeight && excerpt.visibility != GONE) {
            excerpt.setExclusion(
                menuTop + touchSlop - title.measuredHeight,
                menuBottom - touchSlop - title.measuredHeight,
                exclusion,
            )
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val menu = findViewById<View>(R.id.reading_end)
        menu.offsetTopAndBottom(menuTop - menu.top)
    }
}

/** Uses the TextView's font and line-breaking settings with a narrower band near the icon. */
internal class ReadingPassageTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs) {
    private var bandTop = 0
    private var bandBottom = 0
    private var bandWidth = 0
    private var wrappedLayout: StaticLayout? = null

    fun setExclusion(top: Int, bottom: Int, width: Int) {
        if (top == bandTop && bottom == bandBottom && width == bandWidth) return
        bandTop = top
        bandBottom = bottom
        bandWidth = width
        forceLayout()
        (parent as? View)?.forceLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        wrappedLayout = null
        val plain = layout ?: return
        val textWidth = plain.width
        if (bandWidth <= 0 || bandBottom <= compoundPaddingTop ||
            bandTop >= plain.height + compoundPaddingTop || textWidth <= bandWidth
        ) return

        val firstLine = plain.getLineForVertical((bandTop - compoundPaddingTop).coerceAtLeast(0))
        val lastLine = plain.getLineForVertical((bandBottom - compoundPaddingTop - 1).coerceAtLeast(0))
        val indents = IntArray(lastLine + 2) { line -> if (line in firstLine..lastLine) bandWidth else 0 }
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val content = transformationMethod?.getTransformation(text, this) ?: text
        val wrapped = StaticLayout.Builder.obtain(content, 0, content.length, paint, textWidth)
            .setAlignment(plain.alignment)
            .setTextDirection(if (rtl) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setIncludePad(includeFontPadding)
            .setLineSpacing(lineSpacingExtra, lineSpacingMultiplier)
            .setBreakStrategy(breakStrategy)
            .setHyphenationFrequency(hyphenationFrequency)
            .setMaxLines(maxLines)
            .setEllipsize(ellipsize)
            .setIndents(if (rtl) indents else null, if (rtl) null else indents)
            .build()
        wrappedLayout = wrapped
        val height = maxOf(suggestedMinimumHeight, wrapped.height + compoundPaddingTop + compoundPaddingBottom)
        setMeasuredDimension(measuredWidth, resolveSize(height, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val wrapped = wrappedLayout ?: return super.onDraw(canvas)
        paint.color = currentTextColor
        canvas.save()
        canvas.translate(compoundPaddingLeft.toFloat(), compoundPaddingTop.toFloat())
        wrapped.draw(canvas)
        canvas.restore()
    }
}
