package com.starception.submission.feature.prayertimes

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.google.android.material.listitem.ListItemLayout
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
