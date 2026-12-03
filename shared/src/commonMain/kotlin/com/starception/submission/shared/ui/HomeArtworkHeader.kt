package com.starception.submission.shared.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.starception.submission.feature.prayertimes.HomeHeaderDetail
import com.starception.submission.feature.prayertimes.HomeHeaderTypography
import com.starception.submission.feature.prayertimes.HomeRotatingHeaderText
import kotlin.math.PI
import kotlin.math.sin

/** The native startup overlay releases the landing animation after it fades away. */
internal object HomeHeaderEntranceGate {
    var ready by mutableStateOf(true)
}

/** Home actions gently grow out of the profile chevron after their slots have been measured. */
@Composable
internal fun HomeArtworkHeader(
    signedIn: Boolean,
    displayName: String?,
    supportingTexts: List<HomeHeaderDetail>,
    ink: Color,
    onDarkArtwork: Boolean,
    entranceAlreadyPlayed: Boolean,
    onEntranceStarted: () -> Unit,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    guideHomeActions: Boolean = false,
) {
    val progress = remember { Animatable(if (entranceAlreadyPlayed) 1f else 0f) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    var actionsMeasured by remember { mutableStateOf(false) }
    val onStarted by rememberUpdatedState(onEntranceStarted)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ready = origin != null && (actionsMeasured || LocalNativeDesktopNavigation.current) && HomeHeaderEntranceGate.ready
    LaunchedEffect(ready, lifecycle) {
        if (!ready || progress.value == 1f) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            onStarted()
            // Continue from the same face if the app backgrounds during the reveal.
            // Compose's duration scale also makes this immediate when animations are disabled.
            progress.animateTo(
                1f,
                tween(
                    durationMillis = (1_600 * (1f - progress.value)).toInt(),
                    delayMillis = if (progress.value == 0f) 120 else 0,
                    easing = LinearEasing,
                ),
            )
        }
    }
    val greetingLabel = if (signedIn) displayName?.trim().orEmpty() else "Sign In"
    val shadow = Shadow(
        color = Color.Black.copy(alpha = if (onDarkArtwork) .24f else .03f),
        offset = Offset(0f, 1f),
        blurRadius = 3f,
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f)
                .clickable(onClickLabel = if (signedIn) "Open profile" else "Sign in", onClick = onProfileClick),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val greetingStyle = HomeHeaderTypography.greeting.copy(
                    fontWeight = FontWeight.Normal,
                    letterSpacing = .2.sp,
                    shadow = shadow,
                )
                Text(
                    text = if (greetingLabel.isBlank()) "Salam" else "Salam,",
                    modifier = Modifier.alignByBaseline(),
                    style = greetingStyle,
                    color = ink,
                    maxLines = 1,
                )
                if (greetingLabel.isNotBlank()) {
                    Text(
                        text = greetingLabel,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                        style = greetingStyle.copy(fontWeight = FontWeight.Bold),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // The measuring slot stays still while the chevron gives a tiny release pulse.
                Box(
                    Modifier.size(18.dp).onGloballyPositioned { origin = it.boundsInRoot().center },
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).graphicsLayer {
                            val release = (progress.value / .4f).coerceIn(0f, 1f)
                            scaleX = 1f + .06f * sin(PI.toFloat() * release)
                            scaleY = scaleX
                        },
                        tint = ink,
                    )
                }
            }
            HomeRotatingHeaderText(
                texts = supportingTexts,
                style = HomeHeaderTypography.detail.copy(letterSpacing = .45.sp, shadow = shadow),
                color = ink.copy(alpha = .92f),
            )
        }
        if (!LocalNativeDesktopNavigation.current) AppHeaderActions(
            onDarkArtwork = onDarkArtwork,
            onSearchClick = onSearchClick,
            onSettingsClick = onSettingsClick,
            guideHomeActions = guideHomeActions,
            compact = true,
            artworkInk = ink,
            entranceProgress = { progress.value },
            entranceOrigin = { origin },
            modifier = Modifier.onGloballyPositioned { actionsMeasured = true },
        )
    }
}
