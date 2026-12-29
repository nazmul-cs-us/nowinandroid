package com.starception.submission.feature.prayertimes

import androidx.compose.runtime.Composable
import androidx.compose.ui.interop.LocalUIViewController
import com.starception.submission.core.images.resources.Res
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.Foundation.NSURL
import platform.UIKit.UIModalPresentationFullScreen

@Composable
internal actual fun rememberMakkahPlayback(): () -> Unit {
    val host = LocalUIViewController.current
    return {
        val url = NSURL.URLWithString(Res.getUri(MAKKAH_FILM))
        if (url != null && host.presentedViewController == null) {
            val movie = AVPlayer(playerItem = AVPlayerItem(uRL = url))
            val controller = AVPlayerViewController().apply {
                player = movie
                modalPresentationStyle = UIModalPresentationFullScreen
            }
            host.presentViewController(controller, true) { movie.play() }
        }
    }
}
