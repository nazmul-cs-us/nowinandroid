package com.starception.submission.feature.prayertimes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class HomeCoverSkyInformation(
    val prayerTime: String? = null,
    val completedPrayers: Int = 0,
    val revelationType: String? = null,
    val qiblaBearing: Double? = null,
    val suggestionSource: String? = null,
    val readingTime: String? = null,
) {
    fun textFor(page: Int): String? = when (page) {
        0 -> prayerTime
        1 -> "${completedPrayers.coerceIn(0, 5)} of 5 prayers completed today"
        2 -> revelationType?.let { "$it revelation" }
        3 -> qiblaBearing?.takeIf(Double::isFinite)?.let { "Qibla bearing ${it.roundToInt().mod(360)}° from true north" }
        4 -> suggestionSource?.takeIf(String::isNotBlank)?.let { "Reading from $it" }
            ?: readingTime?.let { "${it.replaceFirstChar(Char::uppercaseChar)} guidance" }
        else -> null
    }
}

@Composable
fun HomeCoverEngraving(
    text: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
) {
    val lowerEdge = with(LocalDensity.current) {
        Shadow(
            color = Color(0xFFEAF3FF).copy(alpha = .88f),
            offset = Offset(0f, 1.2.dp.toPx()),
            blurRadius = .7.dp.toPx(),
        )
    }
    Text(
        text = text,
        modifier = modifier,
        color = Color(0xFF111D2A).copy(alpha = .85f),
        style = MaterialTheme.typography.labelLarge.copy(shadow = lowerEdge),
        fontWeight = FontWeight.Medium,
        letterSpacing = .3.sp,
        textAlign = textAlign,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}
