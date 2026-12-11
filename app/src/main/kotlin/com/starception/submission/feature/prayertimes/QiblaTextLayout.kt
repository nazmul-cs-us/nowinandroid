package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Text may grow without covering the instrument or losing the footer off-screen. */
@Composable
internal fun QiblaTextStageLayout(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
            content = content)
    }
}

/** Bearing is location-based; live sensor heading must never replace this number. */
@Composable
internal fun QiblaBearingText(bearing: Int?, direction: String?) {
    Column(Modifier.fillMaxWidth().testTag("qiblaBearingText"), verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start) {
        Text("Toward Makkah", color = Color.White.copy(alpha = .8f),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
        if (bearing == null) {
            Text("Locating Qibla", color = Color.White.copy(alpha = .76f), style = MaterialTheme.typography.bodyLarge)
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.5f
                val number: @Composable (Modifier) -> Unit = { modifier ->
                    Text("$bearing°", color = Color.White,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 36.sp),
                        fontWeight = FontWeight.Medium, modifier = modifier.testTag("qiblaBearingValue"))
                }
                val cardinal: @Composable (Modifier) -> Unit = { modifier ->
                    Text(direction ?: "Using your location", color = Color.White.copy(alpha = .76f),
                        style = MaterialTheme.typography.bodyLarge, modifier = modifier)
                }
                if (stacked) {
                    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        number(Modifier)
                        cardinal(Modifier)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("qiblaBearingLine")) {
                        number(Modifier.alignByBaseline())
                        cardinal(Modifier.alignByBaseline())
                    }
                }
            }
        }
    }
}

@Composable
internal fun QiblaGuidanceText(instruction: String, heading: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.testTag("qiblaGuidanceText"), verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.Start) {
        Text(instruction, color = color, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Start)
        Text(heading, color = Color.White.copy(alpha = .72f), style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Start)
    }
}

/** Keep sensor status and globe entry together, without squeezing large-text guidance. */
@Composable
internal fun QiblaFooterLayout(guidance: @Composable (Modifier) -> Unit, controls: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 320.dp || LocalDensity.current.fontScale > 1.3f
        if (stacked) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                guidance(Modifier.fillMaxWidth())
                Box(Modifier.align(Alignment.End)) { controls() }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                guidance(Modifier.weight(1f))
                controls()
            }
        }
    }
}

/** A quiet, readable status label. A missing heading must never be called live. */
@Composable
internal fun QiblaLiveStatus(hasHeading: Boolean, isAligned: Boolean, accent: Color) {
    if (!hasHeading) return
    Row(Modifier.testTag("qiblaLiveStatus").padding(vertical = 4.dp).semantics(mergeDescendants = true) {
        contentDescription = if (isAligned) "Aligned with Qibla" else "Live compass heading"
    }, horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(accent, CircleShape))
        Text(if (isAligned) "Aligned" else "Live",
            color = if (isAligned) accent else Color.White.copy(alpha = .9f),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
            fontWeight = FontWeight.Medium)
    }
}
