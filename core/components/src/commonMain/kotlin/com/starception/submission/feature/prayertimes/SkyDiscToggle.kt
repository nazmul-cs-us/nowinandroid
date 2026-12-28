package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** The backdrop stays fixed while the pager scrolls. Only the disc handles presses. */
@Composable
fun SkyDiscToggle(
    sky: ValleySky,
    modifier: Modifier,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    scrollOffset: () -> Int = { 0 },
) {
    BoxWithConstraints(modifier) {
        val x = maxWidth * (sky.x - .5f)
        val y = maxHeight * sky.y
        Box(
            Modifier.align(Alignment.TopCenter)
                .absoluteOffset { IntOffset(x.roundToPx(), (y - 24.dp).roundToPx() + scrollOffset()) }
                .size(48.dp)
                .clip(CircleShape)
                .semantics { contentDescription = if (sky.night) "Moon" else "Sun" }
                .combinedClickable(
                    onClick = onOpen,
                    onDoubleClick = onToggle,
                    onLongClickLabel = if (sky.night) "Show daylight" else "Show night sky",
                    onLongClick = onToggle,
                ),
        )
    }
}
