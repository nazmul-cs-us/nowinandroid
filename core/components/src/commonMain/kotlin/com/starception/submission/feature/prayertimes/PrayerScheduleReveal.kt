package com.starception.submission.feature.prayertimes

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.component.FluidReveal

const val PrayerScheduleExpandDurationMillis = 1_400
const val PrayerScheduleCollapseDurationMillis = 1_100
val PrayerScheduleEasing = FastOutSlowInEasing

/** Use the original stretch → neck → split morph with the unchanged prayer header and cards. */
@Composable
fun PrayerScheduleReveal(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    FluidReveal(
        expanded = expanded,
        onExpandedChange = {},
        originColor = Color(0xFF1B1E2A),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        outlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .35f),
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
        bringContentIntoView = false,
        contentPadding = 0.dp,
        bottomPadding = 0.dp,
        expandDurationMillis = PrayerScheduleExpandDurationMillis,
        collapseDurationMillis = PrayerScheduleCollapseDurationMillis,
        transientSurface = true,
        header = header,
    ) { _, _ -> content() }
}
