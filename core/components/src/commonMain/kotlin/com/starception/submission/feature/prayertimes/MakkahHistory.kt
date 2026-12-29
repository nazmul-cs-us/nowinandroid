package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal const val MAKKAH_FILM = "files/makkah-history.mp4"

@Composable
internal expect fun rememberMakkahPlayback(): () -> Unit

@Composable
fun MakkahHistoryButton(modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = rememberMakkahPlayback(),
        modifier = modifier,
        shape = CircleShape,
        contentPadding = PaddingValues(start = 6.dp, end = 11.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Color(0xDB10212B),
            contentColor = Color(0xFFFFE3AC),
        ),
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
        Text("History", style = MaterialTheme.typography.labelMedium)
    }
}
