package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.starception.submission.core.images.resources.Res

@Composable
internal actual fun rememberMakkahPlayback(): () -> Unit {
    var visible by remember { mutableStateOf(false) }
    if (visible) Dialog(
        onDismissRequest = { visible = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val context = LocalContext.current
        val owner = LocalLifecycleOwner.current
        val player = remember(context, owner) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Res.getUri(MAKKAH_FILM)))
                prepare()
                play()
            }
        }
        DisposableEffect(player) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) player.pause()
            }
            owner.lifecycle.addObserver(observer)
            onDispose {
                owner.lifecycle.removeObserver(observer)
                player.release()
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { PlayerView(it) },
                update = { it.player = player },
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(onClick = { visible = false }, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(Icons.Rounded.Close, "Close history", tint = Color.White)
            }
        }
    }
    return { visible = true }
}
