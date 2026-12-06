@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.starception.submission.shared.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import com.starception.submission.core.images.currentHomeArtwork
import com.starception.submission.core.images.currentHomeArtworkBitmap
import com.starception.submission.feature.prayertimes.HomeCoverArtworkImages
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIImage
import platform.UIKit.UIImageView
import platform.UIKit.UIView
import platform.UIKit.UIViewContentMode

/** Swift creates the effect so SDK symbols stay weak linked on earlier iOS releases. */
interface DesktopGlassViewProviding {
    fun createGlass(cornerRadius: Double): UIView
}

private var desktopGlassViewProvider: DesktopGlassViewProviding? = null

fun RegisterDesktopGlassViewProvider(provider: DesktopGlassViewProviding) {
    desktopGlassViewProvider = provider
}

internal fun desktopGlassRenderer(enabled: Boolean): DesktopGlassRenderer? =
    desktopGlassViewProvider?.takeIf { enabled }?.let(::IosDesktopGlassRenderer)

private class IosDesktopGlassRenderer(
    private val provider: DesktopGlassViewProviding,
) : DesktopGlassRenderer {
    private val decorativeView = UIKitInteropProperties(
        interactionMode = null,
        isNativeAccessibilityEnabled = false,
    )

    @Composable
    override fun Artwork(useNightArtwork: Boolean, modifier: Modifier) {
        val bitmap = currentHomeArtworkBitmap(0) ?: imageResource(currentHomeArtwork(0, useNightArtwork))
        val artwork by produceState<UIImage?>(null, bitmap) {
            value = withContext(Dispatchers.Default) {
                val image = Image.makeFromBitmap(bitmap.asSkiaBitmap())
                try {
                    val encoded = image.encodeToData() ?: return@withContext null
                    try {
                        val bytes = encoded.bytes
                        if (bytes.isEmpty()) null else bytes.usePinned { pinned ->
                            UIImage.imageWithData(NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong()))
                        }
                    } finally {
                        encoded.close()
                    }
                } finally {
                    image.close()
                }
            }
        }

        if (artwork == null) {
            Box(modifier) { HomeCoverArtworkImages(lowerPage = 0, swipeProgress = 0f, useNightArtwork = useNightArtwork) }
            return
        }

        UIKitView(
            modifier = modifier,
            factory = {
                UIImageView().apply {
                    contentMode = UIViewContentMode.UIViewContentModeScaleAspectFill
                    clipsToBounds = true
                }
            },
            update = { it.image = artwork },
            properties = decorativeView,
        )
    }

    @Composable
    override fun Glass(cornerRadius: Dp, modifier: Modifier) {
        UIKitView(
            modifier = modifier,
            factory = { provider.createGlass(cornerRadius.value.toDouble()) },
            properties = decorativeView,
        )
    }
}
