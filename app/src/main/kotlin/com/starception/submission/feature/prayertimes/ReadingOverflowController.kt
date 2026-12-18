package com.starception.submission.feature.prayertimes

import android.animation.ValueAnimator
import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.core.view.ViewCompat

/** Presentation only: never consumes gestures or opens, saves or deletes a reading. */
internal class ReadingOverflowController(
    private val row: View,
    private val card: View,
    private val menu: View,
) {
    private val accessibility = row.context.getSystemService(AccessibilityManager::class.java)
    private var attached = false
    private var touching = false
    private var trayOpen = false
    private var generation = 0
    private val hide = Runnable { if (!keepVisible()) conceal() }
    private val explorationListener = AccessibilityManager.TouchExplorationStateChangeListener {
        if (it) reveal() else scheduleHide()
    }

    init {
        menu.visibility = View.GONE
        menu.isClickable = false
        menu.isFocusable = false
        card.onFocusChangeListener = View.OnFocusChangeListener { _, focused -> if (focused) reveal() else scheduleHide() }
        menu.onFocusChangeListener = View.OnFocusChangeListener { _, focused -> if (focused) reveal() else scheduleHide() }
        ViewCompat.addAccessibilityAction(card, row.context.getString(com.starception.submission.R.string.reading_show_actions)) { _, _ ->
            reveal()
            menu.performClick()
            true
        }
    }

    fun attach() {
        if (attached) return
        attached = true
        accessibility?.addTouchExplorationStateChangeListener(explorationListener)
        if (keepVisible()) reveal()
    }
    fun detach() {
        attached = false
        accessibility?.removeTouchExplorationStateChangeListener(explorationListener)
        row.removeCallbacks(hide)
        generation++
        menu.animate().cancel()
        menu.visibility = View.GONE
        touching = false
    }
    fun touch(active: Boolean) {
        touching = active
        if (active) reveal() else scheduleHide()
    }
    fun pin(open: Boolean) {
        trayOpen = open
        if (open) reveal() else scheduleHide()
    }
    fun hover(active: Boolean) { if (active) reveal() else scheduleHide() }
    private fun keepVisible() = touching || trayOpen || card.hasFocus() || menu.hasFocus() || accessibility?.isTouchExplorationEnabled == true
    private fun duration() = if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) 0L else 160L
    private fun endOffset(): Float = (48 * row.resources.displayMetrics.density) *
        if (row.layoutDirection == View.LAYOUT_DIRECTION_RTL) -1 else 1

    private fun reveal() {
        generation++
        row.removeCallbacks(hide)
        menu.animate().cancel()
        if (menu.visibility != View.VISIBLE) {
            menu.alpha = 0f
            menu.translationX = endOffset()
            menu.visibility = View.VISIBLE
        }
        menu.isClickable = true
        menu.isFocusable = true
        menu.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        menu.animate().alpha(1f).translationX(0f).setDuration(duration()).start()
    }
    private fun scheduleHide() {
        row.removeCallbacks(hide)
        if (!attached) return
        if (keepVisible()) return
        val delay = if (Build.VERSION.SDK_INT >= 29) accessibility?.getRecommendedTimeoutMillis(3000,
            AccessibilityManager.FLAG_CONTENT_CONTROLS)?.toLong() ?: 3000L else 3000L
        row.postDelayed(hide, delay)
    }
    private fun conceal() {
        if (menu.visibility != View.VISIBLE) return
        val token = ++generation
        menu.isClickable = false
        menu.isFocusable = false
        menu.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        menu.animate().alpha(0f).translationX(endOffset()).setDuration(duration()).withEndAction {
            if (generation == token && !keepVisible()) menu.visibility = View.GONE
        }.start()
    }
}
