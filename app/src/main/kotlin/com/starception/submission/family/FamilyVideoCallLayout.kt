package com.starception.submission.family

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp

@Composable
internal fun FamilyVideoCallLayout(
    state: FamilyUiState, actions: FamilyCallActions, remoteReady: Boolean, localReady: Boolean,
    remoteVideo: @Composable () -> Unit, localVideo: @Composable () -> Unit, localThumbnail: @Composable () -> Unit,
) {
    val call = state.call ?: return
    val outgoing = call.stage == "ringing"
    val dock by animateFloatAsState(if (outgoing) 0f else 1f, tween(420), label = "Dock self video")
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val portrait = maxHeight > maxWidth
        val previewWidth = if (portrait) minOf(maxWidth * .76f, maxOf(210.dp, maxHeight * (9f / 16f))) else maxWidth
        val previewHeight = if (portrait) minOf(maxHeight, previewWidth * (16f / 9f)) else maxHeight
        val frame = Modifier.size(
            lerp(previewWidth, (maxWidth - 20.dp).coerceAtLeast(0.dp), dock),
            lerp(previewHeight, maxHeight, dock),
        )
        Box(frame.clip(RoundedCornerShape(16.dp)).background(Color(0xFF212121)).testTag("familyVideoMainCard"),
            contentAlignment = Alignment.Center) {
            if (!outgoing) {
                if (remoteReady) remoteVideo() else VideoPlaceholder("Waiting for video…")
            }
            val inset = 10.dp * dock
            FamilyDraggableVideoPreview(call.id, 88.dp, 112.dp,
                Modifier.padding(start = inset, end = inset, top = inset, bottom = 70.dp * dock),
                dockFraction = dock) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.camera && localReady) {
                        // Keep the renderer at one composition site throughout the handoff.
                        val render = if (outgoing) localVideo else localThumbnail
                        render()
                    } else if (outgoing) {
                        VideoPlaceholder(if (state.camera) "Starting your camera…" else "Your camera is off")
                    } else {
                        Text(if (state.camera) "Starting…" else "Camera off",
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = if (state.camera) "Starting your camera…" else "Your camera is off"
                            }, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .6f))))
                .padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CallButton(Icons.Outlined.BlurOn, if (state.faceBlur) "Face blur on" else "Face blur off",
                    actions.faceBlur, Modifier.testTag("familyFaceBlur").semantics {
                        role = Role.Switch
                        toggleableState = if (state.faceBlur) ToggleableState.On else ToggleableState.Off
                        stateDescription = if (state.faceBlur) "Protects your preview and sent video" else "Your face is visible in sent video"
                    }, active = state.faceBlur, fill = if (state.faceBlur) Color(0xFF254637) else Color(0xFF191919))
                Text(if (outgoing) callDisplayName(state.me) else callDisplayName(call.peer(state.me)), color = Color.White,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp), fontSize = 16.sp,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                CallButton(Icons.Outlined.Cameraswitch, "Flip", actions.flip, enabled = state.camera)
            }
        }
    }
}

@Composable
private fun VideoPlaceholder(message: String) {
    Text(message, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 68.dp), color = Color.White,
        textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 18.sp)
}
