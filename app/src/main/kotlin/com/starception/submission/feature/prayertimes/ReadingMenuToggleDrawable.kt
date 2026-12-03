package com.starception.submission.feature.prayertimes

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** The outside dots become the strokes of the close icon as the menu is revealed. */
internal class ReadingMenuToggleDrawable(private val sizePx: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }
    private var tint: ColorStateList? = null
    private var opacity = 255
    private var progress = 0f

    fun updateProgress(revealProgress: Float) {
        val next = revealProgress * revealProgress * (3f - 2f * revealProgress)
        if (progress == next) return
        progress = next
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 24f, bounds.height() / 24f)

        val dotRadius = mix(1.7f, 1f)
        val centerRadius = 1.7f * (1f - progress)
        if (centerRadius > 0f) canvas.drawCircle(12f, 12f, centerRadius, paint)
        paint.strokeWidth = dotRadius * 2
        if (progress == 0f) {
            canvas.drawCircle(6f, 12f, dotRadius, paint)
            canvas.drawCircle(18f, 12f, dotRadius, paint)
        } else {
            canvas.drawLine(6f, mix(12f, 6f), mix(6f, 18f), mix(12f, 18f), paint)
            canvas.drawLine(18f, mix(12f, 6f), mix(18f, 6f), mix(12f, 18f), paint)
        }
        canvas.restore()
    }

    private fun mix(start: Float, finish: Float) = start + (finish - start) * progress

    override fun setTintList(tint: ColorStateList?) {
        this.tint = tint
        onStateChange(state)
    }

    override fun isStateful(): Boolean = tint?.isStateful == true

    override fun onStateChange(state: IntArray): Boolean {
        val color = tint?.let { it.getColorForState(state, it.defaultColor) } ?: Color.WHITE
        paint.color = color
        paint.alpha = Color.alpha(color) * opacity / 255
        invalidateSelf()
        return true
    }

    override fun setAlpha(alpha: Int) {
        opacity = alpha
        onStateChange(state)
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth(): Int = sizePx

    override fun getIntrinsicHeight(): Int = sizePx
}
