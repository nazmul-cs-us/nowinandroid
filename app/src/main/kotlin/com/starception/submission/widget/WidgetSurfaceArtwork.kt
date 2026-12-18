package com.starception.submission.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.annotation.DrawableRes
import kotlin.math.roundToInt

/** Match the launcher allocation in device pixels, bounded for RemoteViews' bitmap budget. */
internal fun widgetSurfacePixels(widthDp: Float, heightDp: Float, density: Float, rectangular: Boolean): Pair<Int, Int> {
    val width = widthDp.takeIf { it.isFinite() && it > 0f } ?: 170f
    val height = heightDp.takeIf { it.isFinite() && it > 0f } ?: 170f
    val scale = density.takeIf { it.isFinite() && it > 0f } ?: 1f
    val w = (if (rectangular) width else minOf(width, height)) * scale
    val h = (if (rectangular) height else minOf(width, height)) * scale
    val downsample = maxOf(1f, maxOf(w, h) / 1280f)
    return (w / downsample).roundToInt().coerceIn(64, 1280) to
        (h / downsample).roundToInt().coerceIn(64, 1280)
}

/** RemoteViews artwork, not a wallpaper screenshot or live backdrop-blur implementation. */
internal object WidgetSurfaceArtwork {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private const val HOME_ASSET = "composeResources/com.starception.submission.core.images.resources/drawable/home_cover_prayer_sunrise_lake.webp"

    @Synchronized
    fun render(context: Context, type: WidgetBackgroundType, dark: Boolean,
        width: Int = 512, height: Int = 512, @DrawableRes maskRes: Int? = null, plateAlpha: Float = 1f): Bitmap {
        require(type.isIllustratedSurface())
        val w = width.coerceIn(64, 1280); val h = height.coerceIn(64, 1280)
        val a = plateAlpha.takeIf { it.isFinite() && it > 0f }?.coerceIn(.01f, 1f) ?: 1f
        val key = "$type:$dark:$w:$h:$maskRes:${if (type == WidgetBackgroundType.HOME_ARTWORK) a else 1f}"
        cache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // RemoteViews must not density-scale an already device-pixel-sized plate.
        bitmap.density = Bitmap.DENSITY_NONE
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val colors = if (dark) intArrayOf(0xFF314052.toInt(), 0xFF152031.toInt(), 0xFF263448.toInt())
            else intArrayOf(0xFFF1F6FF.toInt(), 0xFFCEDAE9.toInt(), 0xFFE8EDF6.toInt())
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), colors, floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        if (type == WidgetBackgroundType.HOME_ARTWORK) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching { context.assets.open(HOME_ASSET).use { BitmapFactory.decodeStream(it, null, options) } }
            val decode = BitmapFactory.Options().apply {
                inSampleSize = 1
                while (options.outWidth / inSampleSize > w * 2 || options.outHeight / inSampleSize > h * 2) inSampleSize *= 2
            }
            val image = runCatching { context.assets.open(HOME_ASSET).use { BitmapFactory.decodeStream(it, null, decode) } }.getOrNull()
            if (image != null) {
                val scale = maxOf(w.toFloat() / image.width, h.toFloat() / image.height)
                val iw = image.width * scale; val ih = image.height * scale
                canvas.drawBitmap(image, null, RectF((w-iw)/2, (h-ih)/2, (w+iw)/2, (h+ih)/2), paint)
                image.recycle()
            }
            // Account for the *final* plate alpha over even a white wallpaper.
            // Keep body pixels below .43 sRGB without changing the saved opacity.
            val requiredVeil = 1f - ((.43f - (1f - a)) / a).coerceIn(0f, 1f)
            val veil = maxOf(if (dark) .68f else .58f, requiredVeil)
            canvas.drawColor(Color.argb((veil * 255).roundToInt(), 0, 0, 0))
        } else {
            paint.shader = LinearGradient(0f, 0f, w*.6f, h.toFloat(),
                intArrayOf(0x48FFFFFF, 0x08FFFFFF, 0x18000000), null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.shader = null
        }
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(mask)
        if (maskRes != null) {
            context.getDrawable(maskRes)?.mutate()?.apply { setBounds(0, 0, w, h); draw(maskCanvas) }
        } else {
            paint.color = Color.WHITE
            val radius = minOf(w, h) * .11f
            maskCanvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
        }
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        canvas.drawBitmap(mask, 0f, 0f, paint)
        paint.xfermode = null
        if (type == WidgetBackgroundType.HOME_ARTWORK) {
            // Artwork has a clean silhouette. The translucent contour belongs
            // only to Glass look; on a dark photo it reads as a fuzzy grey halo.
            mask.recycle()
            cache.put(key, bitmap)
            return bitmap
        }
        // A fine contour follows the actual cookie/rectangle silhouette.
        val rim = mask.copy(Bitmap.Config.ARGB_8888, true)
        val rimCanvas = Canvas(rim)
        rimCanvas.save()
        val inset = minOf(w, h) * .006f
        rimCanvas.scale((w-2*inset)/w, (h-2*inset)/h, w/2f, h/2f)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        rimCanvas.drawBitmap(mask, 0f, 0f, paint)
        rimCanvas.restore()
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xB8FFFFFF.toInt(), 0x20FFFFFF, 0x60000000), null, Shader.TileMode.CLAMP)
        rimCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null; paint.xfermode = null
        canvas.drawBitmap(rim, 0f, 0f, paint)
        rim.recycle(); mask.recycle()
        cache.put(key, bitmap)
        return bitmap
    }
}
