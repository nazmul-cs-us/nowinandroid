package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class HomeCoverSkyInformation(
    val prayerTime: String? = null,
    val nextPrayerTime: String? = null,
    val completedPrayers: Int = 0,
    val nextUnmarkedPrayer: String? = null,
    val revelationType: String? = null,
    val surahArabicName: String? = null,
    val qiblaBearing: Double? = null,
    val qiblaDistanceKm: Double? = null,
    val suggestionSource: String? = null,
    val suggestionTopic: String? = null,
    val readingTime: String? = null,
) {
    fun detailFor(page: Int): HomeCoverSkyDetail? = when (page) {
        0 -> (prayerTime ?: nextPrayerTime)?.let { headline ->
            HomeCoverSkyDetail(headline, nextPrayerTime.takeUnless { it == headline })
        }
        1 -> HomeCoverSkyDetail(
            "${completedPrayers.coerceIn(0, 5)} of 5 prayers completed today",
            nextUnmarkedPrayer?.let { "Next unmarked prayer · $it" },
        )
        2 -> revelationType?.let { HomeCoverSkyDetail("$it revelation", surahArabicName) }
        3 -> qiblaBearing?.takeIf(Double::isFinite)?.let { bearing ->
            HomeCoverSkyDetail(
                "Qibla bearing ${bearing.roundToInt().mod(360)}° from true north",
                qiblaDistanceKm?.takeIf(Double::isFinite)?.let { "${it.roundToInt()} km to the Kaaba" },
            )
        }
        4 -> {
            val time = readingTime?.let { "${it.replaceFirstChar(Char::uppercaseChar)} guidance" }
            suggestionSource?.takeIf(String::isNotBlank)
                ?.let { HomeCoverSkyDetail("Reading from $it", suggestionTopic ?: time) }
                ?: time?.let { HomeCoverSkyDetail(it) }
        }
        else -> null
    }
}

data class HomeCoverSkyDetail(val headline: String, val supporting: String? = null)

@Composable
fun HomeCoverEngraving(
    detail: HomeCoverSkyDetail,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
) {
    val fontFamily = HomeHeaderTypography.detail.fontFamily
    Column(
        modifier,
        horizontalAlignment = if (textAlign == TextAlign.Start) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EngravedLine(detail.headline, TextStyle(fontFamily = fontFamily, fontSize = 24.sp, lineHeight = 29.sp,
            fontWeight = FontWeight.Medium, textAlign = textAlign, letterSpacing = .2.sp))
        detail.supporting?.let { supporting ->
            EngravedLine(supporting, TextStyle(fontFamily = fontFamily, fontSize = 18.sp, lineHeight = 23.sp,
                fontWeight = FontWeight.Normal, textAlign = textAlign, letterSpacing = .2.sp))
        }
    }
}

@Composable
private fun EngravedLine(text: String, style: TextStyle) {
    var layout by remember(text, style) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = style,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = Modifier.drawWithContent {
            val glyphs = layout ?: return@drawWithContent
            // Shade the photo under each glyph so its color and detail show through the recess.
            drawText(
                glyphs,
                color = Color.White,
                topLeft = Offset(0f, .5.dp.toPx()),
                alpha = .20f,
                blendMode = BlendMode.Screen,
            )
            drawText(glyphs, color = Color.Black, alpha = .38f, blendMode = BlendMode.Multiply)
        },
    )
}
