package com.starception.submission.family

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.R

private val voiceCallEndColor = Color(0xFFC62828)

/** One caller identity and a separate, unobstructed control tray. */
@Composable
internal fun FamilyVoiceCallLayout(state: FamilyUiState, status: String, actions: FamilyCallActions) {
    if (state.call == null) return
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp)) {
        val compact = maxHeight < 650.dp || LocalDensity.current.fontScale > 1.2f
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VoiceCallerCard(state, status, Modifier.weight(1f).fillMaxHeight(), compact = true)
                VoiceCallShelf(state, actions, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.widthIn(max = 540.dp).fillMaxSize().align(Alignment.Center),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                VoiceCallerCard(state, status, Modifier.weight(1f).fillMaxWidth(), compact)
                VoiceCallShelf(state, actions, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun VoiceCallerCard(state: FamilyUiState, status: String, modifier: Modifier, compact: Boolean) {
    val call = state.call ?: return
    Box(modifier.clip(RoundedCornerShape(32.dp)).background(FamilyVisuals.forest).testTag("familyVoiceCaller")) {
        // Decorative tilework, not a substitute photograph of the contact.
        Image(painterResource(R.drawable.family_voice_pattern), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color(0xFF061F1C).copy(alpha = .86f),
            Color(0xFF102E29).copy(alpha = .80f),
            Color(0xFF061F1C).copy(alpha = .90f),
        ))))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp, Alignment.CenterVertically)) {
            Text("FAMILY · VOICE CALL", color = FamilyVisuals.mint, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Box(Modifier.background(Color.White.copy(alpha = .10f), CircleShape).padding(12.dp)) {
                ContactAvatar(call.peer(state.me), if (compact) 64 else 104)
            }
            Text(callDisplayName(call.peer(state.me)), color = Color.White,
                fontSize = if (compact) 24.sp else 30.sp, lineHeight = if (compact) 30.sp else 36.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Row(Modifier.background(Color.White.copy(alpha = .10f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Call, null, Modifier.size(16.dp), tint = FamilyVisuals.mint)
            Text(status, color = Color.White.copy(alpha = .85f), fontSize = 14.sp,
                textAlign = TextAlign.Center,
                fontFamily = if (call.stage == "active" && state.mediaConnected) FontFamily.Monospace else FontFamily.SansSerif)
            }
            val guidance = when {
                call.stage == "ringing" && call.callee == state.me -> "Answer to start talking"
                call.stage == "ringing" -> "Waiting for an answer"
                state.muted -> "Your microphone is muted"
                else -> null
            }
            guidance?.let { Text(it, color = FamilyVisuals.mint, fontSize = 12.sp,
                lineHeight = 17.sp, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun VoiceCallShelf(state: FamilyUiState, actions: FamilyCallActions, modifier: Modifier) {
    val call = state.call ?: return
    val colors = MaterialTheme.colorScheme
    val incoming = call.callee == state.me && call.stage == "ringing"
    Surface(modifier.testTag("familyVoiceControls"), color = colors.surfaceContainerHigh, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            state.callError?.let {
                Text(it, color = colors.error, fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (incoming) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        VoiceCallButton(Icons.Default.CallEnd, "Decline", false, actions.hangup, voiceCallEndColor)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        VoiceCallButton(Icons.Outlined.Call, "Accept", false, actions.answer, colors.primary)
                    }
                } else {
                    if (call.stage == "active") {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            VoiceCallButton(if (state.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                if (state.muted) "Unmute" else "Mute", state.muted, actions.mute)
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            VoiceCallButton(if (state.speaker) Icons.AutoMirrored.Outlined.VolumeUp else Icons.Outlined.Hearing,
                                "Speaker", state.speaker, actions.speaker)
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        VoiceCallButton(Icons.Default.CallEnd, if (call.stage == "ringing") "Cancel" else "End call",
                            false, actions.hangup, voiceCallEndColor)
                    }
                }
            }
            if (call.stage == "active") {
                Text(FamilyConnectionRoute().label(state.connectionRoute), color = colors.onSurfaceVariant,
                    fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun VoiceCallButton(icon: ImageVector, label: String, active: Boolean, action: () -> Unit, color: Color? = null) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledIconButton(onClick = action, modifier = Modifier.size(52.dp).semantics { selected = active },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = color ?: if (active) FamilyVisuals.peach else colors.secondaryContainer,
                contentColor = if (color != null) Color.White else if (active) FamilyVisuals.forest else colors.onSecondaryContainer)) {
            Icon(icon, label, Modifier.size(24.dp))
        }
        Text(label, color = colors.onSurface, fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}
