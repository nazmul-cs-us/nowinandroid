package com.starception.submission.feature.prayertimes

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import com.google.android.material.listitem.ListItemLayout
import com.starception.submission.R
import com.starception.submission.BuildConfig
import kotlin.math.abs

/** Let the Compose page own vertical movement before Material's swipe detector sees it. */
class ReadingSwipeListLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ListItemLayout(context, attrs) {
    private enum class Axis { Undecided, Horizontal, Vertical }
    private var axis = Axis.Undecided
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var overflow: ReadingOverflowController? = null
    private var overflowOnlyTap = false

    internal fun bindOverflow(card: View, menu: View) {
        overflow = ReadingOverflowController(this, card, menu)
        if (isAttachedToWindow) overflow?.attach()
    }
    internal fun pinOverflow(open: Boolean) { overflow?.pin(open) }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val endZone = 64 * resources.displayMetrics.density
            val atEnd = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) event.x <= endZone else event.x >= width - endZone
            overflowOnlyTap = overflow != null && atEnd && findViewById<View>(R.id.reading_end)?.visibility != View.VISIBLE
            overflow?.touch(true)
        }
        val handled = if (event.actionMasked == MotionEvent.ACTION_UP && overflowOnlyTap && axis == Axis.Undecided) {
            // A first tap at the trailing edge exposes the menu without opening
            // the reading underneath it. Body taps and all drags keep their behavior.
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            true
        } else super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) overflow?.touch(false)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) overflowOnlyTap = false
        return handled
    }
    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_HOVER_ENTER) overflow?.hover(true)
        if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) overflow?.hover(false)
        return super.dispatchHoverEvent(event)
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); overflow?.attach() }
    override fun onDetachedFromWindow() { overflow?.detach(); super.onDetachedFromWindow() }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val card = findViewById<View>(R.id.reading_card)
        if (card == null) { super.onMeasure(widthMeasureSpec, heightMeasureSpec); return }
        // Material reveal layouts cache intrinsic height. They must follow the
        // current card, not force FrameLayout to retain an older long passage.
        measureChildWithMargins(card, widthMeasureSpec, 0, heightMeasureSpec, 0)
        val margins = card.layoutParams as MarginLayoutParams
        val desired = card.measuredHeight + margins.topMargin + margins.bottomMargin + paddingTop + paddingBottom
        val height = resolveSize(desired, heightMeasureSpec)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        updateAxis(event)
        if (event.actionMasked == MotionEvent.ACTION_MOVE && axis != Axis.Horizontal) {
            if (axis == Axis.Vertical) parent?.requestDisallowInterceptTouchEvent(false)
            return false
        }
        val intercepted = super.onInterceptTouchEvent(event)
        finishGesture(event)
        return intercepted
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        updateAxis(event)
        if (event.actionMasked == MotionEvent.ACTION_MOVE && axis != Axis.Horizontal) {
            if (axis == Axis.Vertical) parent?.requestDisallowInterceptTouchEvent(false)
            return false
        }
        val handled = super.onTouchEvent(event)
        finishGesture(event)
        return handled
    }

    private fun updateAxis(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                axis = Axis.Undecided
            }
            MotionEvent.ACTION_MOVE -> if (axis == Axis.Undecided) {
                val dx = abs(event.x - downX)
                val dy = abs(event.y - downY)
                if (maxOf(dx, dy) > slop) {
                    axis = if (dy >= dx) Axis.Vertical else Axis.Horizontal
                    if (BuildConfig.DEBUG) Log.d("ReadingSwipe", "gestureAxis=${axis.name.lowercase()}")
                }
            }
        }
    }

    private fun finishGesture(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            axis = Axis.Undecided
        }
    }
}
