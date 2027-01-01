package com.starception.submission.family

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val tray = Color(0xFF191919)
private val button = Color(0xFF262626)
private val hangup = Color(0xFFD93025)
private val secondary = Color(0xFFDDDDDD)

@Composable
internal fun FamilyReturnToCall(name: String, restore: () -> Unit) {
    Row(Modifier.widthIn(max = 300.dp).clip(CircleShape).background(tray)
        .clickable(role = Role.Button, onClick = restore).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Call, null, tint = Color(0xFF78E9A4))
        Spacer(Modifier.width(8.dp))
        Text("Return to call · $name", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun FamilyCallLayout(
    state: FamilyUiState, status: String, incoming: Boolean, actions: FamilyCallActions,
    videoStage: @Composable () -> Unit,
) {
    val call = state.call ?: return
    val entrance = remember(call.id) { Animatable(0f) }
    LaunchedEffect(call.id) { entrance.animateTo(1f, tween(400)) }
    val name = callDisplayName(call.peer(state.me))
    val video = call.kind == "video" && !incoming
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF0E0E0E)).safeDrawingPadding()) {
        val wide = maxWidth > maxHeight && maxWidth >= 480.dp
        val short = maxHeight < 600.dp
        val stage: @Composable () -> Unit = {
            // Only swap the stage on an incoming video answer, never on timer ticks.
            AnimatedContent(video, modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = (entrance.value * 2f).coerceAtMost(1f)
                scaleX = .93f + .07f * entrance.value
                scaleY = scaleX
            }, transitionSpec = {
                (fadeIn(tween(250, 70)) + scaleIn(tween(320), initialScale = .88f)) togetherWith
                    (fadeOut(tween(150)) + scaleOut(tween(210), targetScale = .76f))
            }, label = "Answer video call") { showVideo ->
                if (showVideo) videoStage() else CallerIdentity(name, status, incoming, short) { entrance.value }
            }
        }
        val dockMotion = Modifier.graphicsLayer {
            val progress = ((entrance.value - .15f) / .85f).coerceIn(0f, 1f)
            translationY = 32.dp.toPx() * (1f - progress)
            alpha = progress
            scaleX = .88f + .12f * progress
            scaleY = scaleX
        }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).graphicsLayer {
                alpha = (entrance.value * 3f).coerceAtMost(1f)
                translationY = -12.dp.toPx() * (1f - entrance.value)
            }, verticalAlignment = Alignment.CenterVertically) {
                CallButton(Icons.AutoMirrored.Outlined.ArrowBack, "Minimize call", actions.minimize)
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    if (video) Row(Modifier.clip(CircleShape).background(button).animateContentSize(tween(240)).padding(start = 6.dp, end = 12.dp)
                        .heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        CallInitial(name, 30.dp)
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(name, color = Color.White, fontSize = 14.sp, lineHeight = 17.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(status, color = secondary, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1)
                        }
                    }
                }
                if (!incoming) CallButton(
                    if (state.speaker) Icons.AutoMirrored.Outlined.VolumeUp else Icons.Outlined.PhoneInTalk,
                    "Speaker", actions.speaker, active = state.speaker,
                    modifier = Modifier.semantics { stateDescription = if (state.speaker) "On" else "Off" },
                )
            }
            if (wide) {
                Row(Modifier.weight(1f).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { stage() }
                    CallDock(state, actions, incoming, compact = true, modifier = dockMotion.fillMaxWidth(.42f))
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = if (short) 4.dp else 10.dp),
                    contentAlignment = Alignment.Center) { stage() }
                CallDock(state, actions, incoming, short, dockMotion.widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 15.dp))
            }
        }
    }
}

@Composable
private fun CallInitial(name: String, diameter: Dp) {
    Box(Modifier.size(diameter).clip(CircleShape).background(Color(0xFFEE7000))
        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val size = with(androidx.compose.ui.platform.LocalDensity.current) { (diameter * .52f).toSp() }
        Text(name.take(1).uppercase(), color = Color.White, fontSize = size, lineHeight = size)
    }
}

@Composable
private fun CallerIdentity(name: String, status: String, incoming: Boolean, short: Boolean, entrance: () -> Float) {
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp).testTag("familyVoiceCaller"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(status, color = Color.White, fontSize = 14.sp, lineHeight = 18.sp)
        Text(name, fontSize = if (short) 24.sp else 30.sp, lineHeight = if (short) 28.sp else 36.sp,
            color = Color.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.animateContentSize(tween(260))) {
            if (!incoming) Text("Audio call", color = Color.White, fontSize = 14.sp, lineHeight = 18.sp)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size = minOf(maxWidth * .48f, maxHeight * .78f, 220.dp)
            if (size > 16.dp) Box(Modifier.offset(y = -(maxHeight - size) * .17f).graphicsLayer {
                scaleX = .55f + .45f * entrance()
                scaleY = scaleX
            }) { CallInitial(name, size) }
        }
    }
}

@Composable
private fun CallDock(state: FamilyUiState, actions: FamilyCallActions, incoming: Boolean, compact: Boolean, modifier: Modifier) {
    val call = state.call ?: return
    val video = call.kind == "video"
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val message = state.callError ?: when {
            state.muted -> "Your microphone is muted"
            video && !incoming && state.camera && !state.faceBlur -> "Face blur off"
            call.stage == "active" -> FamilyConnectionRoute().label(state.connectionRoute)
            else -> null
        }
        Box(Modifier.fillMaxWidth().animateContentSize(tween(230)), contentAlignment = Alignment.Center) {
            if (message != null) Text(message, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2,
                color = if (state.callError != null) Color(0xFFFFB4AB) else secondary, textAlign = TextAlign.Center)
        }
        val answered by animateFloatAsState(if (incoming) 0f else 1f, tween(280), label = "Expand call controls")
        if (state.me.isNotBlank()) Row(Modifier.padding(top = if (compact) 4.dp else 12.dp,
            bottom = if (compact) 10.dp else 34.dp), verticalAlignment = Alignment.CenterVertically) {
            CallInitial(callDisplayName(state.me), 22.dp)
            Text(state.me.substringBefore('/'), color = secondary, fontSize = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tray)
            .testTag(if (video) "familyVideoShelf" else "familyVoiceControls").padding(if (compact) 8.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (incoming) {
                CallButton(Icons.Outlined.Call, "Accept", actions.answer, Modifier.weight(1f), fill = Color(0xFF168548), showLabel = true)
            } else {
                CallButton(if (video && state.camera) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                    "Camera", actions.camera, Modifier.weight(1f), active = !state.camera, enabled = video,
                    fill = if (!video) Color(0xFF725957) else if (state.camera) button else secondary)
                CallButton(if (state.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                    if (state.muted) "Unmute" else "Mute", actions.mute,
                    Modifier.weight(answered.coerceAtLeast(.001f)).graphicsLayer { alpha = answered },
                    active = state.muted, fill = if (state.muted) secondary else button)
            }
            CallButton(Icons.Filled.CallEnd, when {
                incoming -> "Decline"
                call.stage == "ringing" -> "Cancel"
                else -> "End call"
            }, actions.hangup, Modifier.weight(1f), fill = hangup, showLabel = incoming)
        }
    }
}

@Composable
internal fun CallButton(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    active: Boolean = false, enabled: Boolean = true, fill: Color = tray, showLabel: Boolean = false,
) {
    val ink = when {
        !enabled && fill == tray -> Color.White.copy(alpha = .38f)
        !enabled -> Color.Black.copy(alpha = .52f)
        fill == secondary -> tray
        else -> Color.White
    }
    val background by animateColorAsState(fill, tween(180), label = "Button fill")
    val foreground by animateColorAsState(ink, tween(180), label = "Button ink")
    Row(modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(CircleShape).background(background)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { selected = active; contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Crossfade(icon, animationSpec = tween(160), label = "Call control") {
            Icon(it, null, Modifier.size(21.dp), tint = foreground)
        }
        if (showLabel) Text(label, color = ink, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
    }
}
