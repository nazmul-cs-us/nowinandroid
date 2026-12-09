package com.starception.submission.family

import android.content.Context
import android.graphics.SurfaceTexture
import android.util.Size
import android.view.TextureView
import android.view.ViewGroup.LayoutParams
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.RendererCommon
import org.webrtc.ThreadUtils
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.CountDownLatch

/** A view-composited video surface that follows its parent's clip and position. */
internal class FamilyVideoTextureView(context: Context, eglContext: EglBase.Context,
    private val cropToFill: Boolean = false) :
    TextureView(context), TextureView.SurfaceTextureListener, VideoSink {
    val renderer = EglRenderer("FamilyVideo")
    private val videoLayout = RendererCommon.VideoLayoutMeasure().apply {
        setScalingType(if (cropToFill) RendererCommon.ScalingType.SCALE_ASPECT_FILL else RendererCommon.ScalingType.SCALE_ASPECT_FIT)
    }
    @Volatile private var frameSize = Size(0, 0)

    init {
        renderer.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        surfaceTextureListener = this
    }

    override fun onFrame(frame: VideoFrame) {
        val width = frame.rotatedWidth
        val height = frame.rotatedHeight
        val previous = frameSize
        if (previous.width != width || previous.height != height) {
            frameSize = Size(width, height)
            post { requestLayout() }
        }
        renderer.onFrame(frame)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = frameSize
        val fitted = videoLayout.measure(widthMeasureSpec, heightMeasureSpec, size.width, size.height)
        setMeasuredDimension(fitted.x, fitted.y)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        updateLayoutAspectRatio(width, height)
        renderer.createEglSurface(surface)
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        updateLayoutAspectRatio(width, height)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        updateLayoutAspectRatio(width, height)
    }

    private fun updateLayoutAspectRatio(width: Int, height: Int) {
        // Crop in the renderer rather than stretching the texture. Remote video
        // retains its original fit policy so the other participant is not cropped.
        renderer.setLayoutAspectRatio(familyVideoLayoutAspectRatio(width, height, cropToFill))
    }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val released = CountDownLatch(1)
        renderer.releaseEglSurface(released::countDown)
        ThreadUtils.awaitUninterruptibly(released)
        return true
    }

    fun release() {
        surfaceTextureListener = null
        renderer.release()
    }
}

internal fun familyVideoLayoutAspectRatio(width: Int, height: Int, cropToFill: Boolean): Float =
    if (cropToFill && width > 0 && height > 0) width.toFloat() / height else 0f
