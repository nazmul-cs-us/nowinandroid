package com.starception.submission.family

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur

/** Video remains dominant; a translucent toolbar and portrait tiles overlap its lower edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FamilyVideoCallLayout(
    state: FamilyUiState, status: String, actions: FamilyCallActions,
    remoteReady: Boolean, localReady: Boolean, remoteVideo: @Composable () -> Unit, localVideo: @Composable () -> Unit,
    localThumbnail: @Composable () -> Unit = localVideo, glassFrame: ImageBitmap? = null,
) {
    val call = state.call ?: return
    val colors = MaterialTheme.colorScheme
    val name = callDisplayName(call.peer(state.me))
    val outgoing = call.stage == "ringing" && call.caller == state.me
    val incoming = call.stage == "ringing" && call.callee == state.me
    val active = call.stage == "active"
    var shelfHeightPx by remember { mutableIntStateOf(0) }
    var headerHeightPx by remember(call.id) { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val backdrop = rememberLayerBackdrop()
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp)) {
        val tileHeight = if (maxHeight < 650.dp) 88.dp else 112.dp
        val wide = maxWidth > maxHeight
        val availableHeight = maxHeight
        val shelfWidth = if (wide) (maxWidth * .43f).coerceAtLeast(288.dp).coerceAtMost(maxWidth * .55f) else maxWidth
        val tileWidth = if (maxWidth < 360.dp) 80.dp else 88.dp
        val shelfHeight = if (shelfHeightPx > 0) with(density) { shelfHeightPx.toDp() } else 220.dp
        // In portrait the shelf belongs inside the video frame, not below it.
        val videoBottomMargin = 0.dp
        val obscuredVideo = if (wide) 0.dp else (shelfHeight - videoBottomMargin).coerceAtLeast(0.dp)
        Box(Modifier.fillMaxSize().then(if (wide) Modifier.padding(end = shelfWidth + 12.dp) else Modifier.padding(bottom = videoBottomMargin))
            .clip(RoundedCornerShape(32.dp)).background(if (outgoing) FamilyVisuals.forest else colors.surfaceContainerHigh).layerBackdrop(backdrop)
            .testTag("familyVideoMainCard")) {
            // Active remote video needs a sampled backdrop for glass controls.
            // Outgoing video belongs only in the thumbnail: a full-card sample
            // leaks through the gap between the caller hero and control shelf.
            if (!outgoing && glassFrame != null) Image(
                glassFrame, null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            if (!outgoing && !incoming) remoteVideo()
            if (outgoing) {
                FamilyOutgoingVideoHero(state, status, localReady, localVideo,
                    Modifier.fillMaxSize().padding(bottom = obscuredVideo + 12.dp))
            } else {
            Box(Modifier.fillMaxWidth().height(180.dp).background(Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = .65f), Color.Transparent))))
            Column(Modifier.fillMaxSize().padding(bottom = obscuredVideo + 12.dp)) {
                Column(Modifier.fillMaxWidth().onSizeChanged { headerHeightPx = it.height }
                    .padding(top = 24.dp, start = 20.dp, end = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(status, color = Color.White.copy(alpha = .9f), fontSize = 13.sp)
                    Text(if (incoming) "Awaiting your answer" else if (outgoing) "Your camera preview" else FamilyConnectionRoute().label(state.connectionRoute),
                        color = Color.White.copy(alpha = .8f), fontSize = 11.sp)
                }
                if (incoming || (outgoing && (!state.camera || !localReady)) || (!outgoing && !remoteReady)) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val avatarSize = if (maxHeight < 140.dp) 48 else 88
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            ContactAvatar(call.peer(state.me), avatarSize)
                            Spacer(Modifier.height(12.dp))
                            Text(when {
                                incoming -> "Answer to start video"
                                !outgoing -> "Waiting for video…"
                                !state.camera -> "Your camera is off"
                                else -> "Starting your camera…"
                            }, color = colors.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            }
            if (active) {
                FamilyDraggableVideoPreview(call.id, tileWidth, tileHeight,
                    Modifier.padding(start = 12.dp, end = 12.dp,
                        top = with(density) { headerHeightPx.toDp() } + 12.dp,
                        bottom = obscuredVideo + 12.dp)) {
                    Box(Modifier.fillMaxSize().background(colors.secondaryContainer)) {
                        if (state.camera && localReady) localThumbnail()
                        else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.VideocamOff, if (state.camera) "Starting your camera" else "Your camera is off",
                                tint = colors.onSecondaryContainer)
                        }
                        Text("You", Modifier.align(Alignment.BottomStart).padding(6.dp)
                            .background(Color.Black.copy(alpha = .5f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                            color = Color.White, fontSize = 10.sp)
                        if (state.muted) Icon(Icons.Outlined.MicOff, "Your microphone is muted",
                            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp), tint = Color.White)
                    }
                }
            }
        }
        Column(Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter)
            .then(if (wide) Modifier.width(shelfWidth).heightIn(max = availableHeight).verticalScroll(rememberScrollState())
                else Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
            .onSizeChanged { shelfHeightPx = it.height }.testTag("familyVideoShelf")
            .drawBackdrop(backdrop = backdrop, shape = { RoundedCornerShape(32.dp) },
                effects = { blur(18.dp.toPx()) }, highlight = { null }, shadow = { null }, innerShadow = { null },
                onDrawSurface = { drawRect(if (incoming) colors.surface.copy(alpha = .86f)
                    else FamilyVisuals.forest.copy(alpha = .94f)) })
            .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp)) {
                BoxWithConstraints(Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(end = 64.dp)) {
                    FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 4,
                        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (incoming) {
                            FilledTonalButton(onClick = actions.answer,
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primary, contentColor = colors.onPrimary)) {
                                Text("Accept")
                            }
                        } else if (outgoing) {
                            VideoControl(if (state.camera) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                "Camera", !state.camera, actions.camera)
                            VideoControl(if (state.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                if (state.muted) "Unmute" else "Mute", state.muted, actions.mute)
                            VideoControl(Icons.Outlined.Cameraswitch, "Flip", false, actions.flip, state.camera)
                        } else {
                            VideoControl(if (state.camera) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                "Camera", !state.camera, actions.camera)
                            VideoControl(if (state.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                if (state.muted) "Unmute" else "Mute", state.muted, actions.mute)
                            VideoControl(Icons.Outlined.Cameraswitch, "Flip", false, actions.flip, state.camera)
                            VideoControl(Icons.AutoMirrored.Outlined.VolumeUp, "Speaker", state.speaker, actions.speaker)
                        }
                    }
                }
                Column(Modifier.align(Alignment.CenterEnd),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledIconButton(onClick = actions.hangup, modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFC62828), contentColor = Color.White)) {
                        Icon(Icons.Default.CallEnd, if (incoming) "Decline" else if (outgoing) "Cancel" else "End call", Modifier.size(24.dp))
                    }
                    Text(if (incoming) "Decline" else if (outgoing) "Cancel" else "End call",
                        color = if (incoming) colors.onSurface else Color.White,
                        fontSize = 10.sp, modifier = Modifier.semantics { hideFromAccessibility() })
                }
            }
            if (!incoming) {
                val blurInk = if (state.faceBlur) FamilyVisuals.forest else Color.White
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    onClick = actions.faceBlur,
                    modifier = Modifier.align(Alignment.CenterHorizontally).testTag("familyFaceBlur")
                        .semantics {
                            selected = state.faceBlur
                            role = Role.Switch
                            toggleableState = if (state.faceBlur) ToggleableState.On else ToggleableState.Off
                            stateDescription = if (state.faceBlur) "On. Protects your preview and the video you send."
                                else "Off. Your face is visible in the video you send."
                        },
                    shape = CircleShape,
                    color = if (state.faceBlur) FamilyVisuals.mint else Color(0xFF252C29),
                    contentColor = blurInk,
                    border = BorderStroke(1.dp, blurInk.copy(alpha = .2f)),
                ) {
                    Row(
                        Modifier.heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.BlurOn, null, Modifier.size(20.dp))
                        Text(if (state.faceBlur) "Face blur on" else "Face blur off",
                             style = MaterialTheme.typography.labelLarge)
                        Switch(checked = state.faceBlur, onCheckedChange = null,
                            modifier = Modifier.height(32.dp).semantics { hideFromAccessibility() },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = FamilyVisuals.forest,
                                checkedThumbColor = FamilyVisuals.mint,
                                uncheckedTrackColor = Color.White.copy(alpha = .14f),
                                uncheckedThumbColor = Color.White,
                                uncheckedBorderColor = Color.White.copy(alpha = .4f),
                            ))
                    }
                }
                Text(if (state.faceBlur) "Protects your preview and sent video" else "Your face is visible in sent video",
                    color = Color.White.copy(alpha = .75f), fontSize = 10.sp, lineHeight = 14.sp, textAlign = TextAlign.Center)
                }
            }
            // Outgoing calls already show the local camera as the main preview.
            // Incoming calls show avatars only until the user accepts.
            if (incoming) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                Column(Modifier.width(tileWidth), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(tileHeight).clip(RoundedCornerShape(16.dp))
                        .background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                        if (incoming) ContactAvatar(state.me, 36)
                        else if (state.camera && localReady) localThumbnail()
                        else Icon(Icons.Outlined.VideocamOff, if (state.camera) "Starting your camera" else "Your camera is off",
                            tint = colors.onSecondaryContainer)
                        if (state.muted) Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(24.dp)
                            .background(FamilyVisuals.peach, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.MicOff, "Your microphone is muted", Modifier.size(14.dp), tint = FamilyVisuals.forest)
                        }
                    }
                    Text("You", color = colors.onSurface, fontSize = 11.sp)
                }
                Column(Modifier.width(tileWidth), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.fillMaxWidth().height(tileHeight).clip(RoundedCornerShape(16.dp))
                        .background(FamilyVisuals.forest).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                        ContactAvatar(call.peer(state.me), 36)
                        Text(if (incoming) "Incoming" else if (outgoing) "Waiting" else if (state.mediaConnected) "Connected" else "Connecting…",
                            color = FamilyVisuals.mint, fontSize = 10.sp, textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(name.substringBefore(' '), color = colors.onSurface, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            state.callError?.let {
                Surface(color = colors.errorContainer, shape = RoundedCornerShape(12.dp)) {
                    Text(it, Modifier.padding(10.dp), color = colors.onErrorContainer, fontSize = 12.sp)
                }
            }
        }
    }
}

/** A caller-first waiting room: a blurred camera frame is a preview, not the whole screen. */
@Composable
private fun FamilyOutgoingVideoHero(
    state: FamilyUiState, status: String, localReady: Boolean, localVideo: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val call = state.call ?: return
    BoxWithConstraints(modifier.background(Brush.verticalGradient(listOf(
        FamilyVisuals.forest, Color(0xFF31564D), FamilyVisuals.forest,
    )))) {
        val compact = maxHeight < 500.dp || LocalDensity.current.fontScale > 1.2f
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val center = androidx.compose.ui.geometry.Offset(size.width * .5f, size.height * .43f)
            for (radius in listOf(.28f, .43f, .60f)) drawCircle(
                FamilyVisuals.mint.copy(alpha = .07f), size.width * radius, center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
            )
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 18.dp, Alignment.CenterVertically)) {
            Text("FAMILY · VIDEO CALL", color = FamilyVisuals.mint.copy(alpha = .8f),
                fontSize = 10.sp, letterSpacing = 1.5.sp)
            if (!compact) Box(Modifier.background(Color.White.copy(alpha = .07f), CircleShape).padding(12.dp)) {
                ContactAvatar(call.peer(state.me), 96)
            }
            Text(callDisplayName(call.peer(state.me)), color = Color.White,
                fontSize = if (compact) 24.sp else 30.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center)
            Row(Modifier.background(Color.White.copy(alpha = .10f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Videocam, null, Modifier.size(16.dp), tint = FamilyVisuals.mint)
                Text(status, color = Color.White, fontSize = 13.sp)
            }
            if (!compact) Text("Waiting for an answer", color = FamilyVisuals.mint, fontSize = 12.sp)
            Row(Modifier.then(if (compact) Modifier.fillMaxWidth() else Modifier),
                horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (compact) Box(Modifier.background(Color.White.copy(alpha = .07f), CircleShape).padding(8.dp)) {
                ContactAvatar(call.peer(state.me), 56)
            }
            Column(Modifier.then(if (compact) Modifier.weight(1f) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(if (compact) 80.dp else 104.dp, if (compact) 72.dp else 132.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .12f))
                    .testTag("familyOutgoingSelfPreview"), contentAlignment = Alignment.Center) {
                    if (state.camera && localReady) localVideo()
                    else Icon(Icons.Outlined.VideocamOff, null, tint = FamilyVisuals.mint)
                }
                Text(when {
                    !state.camera -> "Your camera is off"
                    !localReady -> "Starting your camera…"
                    else -> "Your camera preview"
                }, color = FamilyVisuals.mint, fontSize = 11.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
            }
            }
        }
    }
}

@Composable
private fun VideoControl(icon: ImageVector, label: String, active: Boolean, action: () -> Unit,
    enabled: Boolean = true) {
        val background by animateColorAsState(if (active) FamilyVisuals.peach else Color.White.copy(alpha = .10f),
            animationSpec = tween(180), label = "familyVideoControlBackground")
        val ink by animateColorAsState(if (active) FamilyVisuals.forest else Color.White,
            animationSpec = tween(180), label = "familyVideoControlInk")
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = action, enabled = enabled,
            modifier = Modifier.size(48.dp).semantics { selected = active }
                .background(background, CircleShape),
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = ink,
                disabledContentColor = Color.White.copy(alpha = .4f))) {
            Icon(icon, label, Modifier.size(22.dp))
        }
        Text(label, color = Color.White.copy(alpha = if (enabled) .9f else .4f), fontSize = 10.sp,
            modifier = Modifier.semantics { hideFromAccessibility() })
        }
}
