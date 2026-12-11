package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.PrayerTime
import java.time.Duration
import java.time.LocalTime
import kotlin.math.*

internal val PrayerArcGold = Color(0xFFF0D8AE)

internal data class PrayerArcWindow(val start: PrayerTime, val end: PrayerTime) {
    val seconds: Long get() = Duration.between(start.time, end.time).seconds
    fun fraction(time: LocalTime): Float =
        if (seconds <= 0) 0f else (Duration.between(start.time, time).seconds.toFloat() / seconds).coerceIn(0f, 1f)
    fun timeAt(fraction: Float): LocalTime {
        val safe = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
        val offset = ((safe.toDouble() * seconds / 60).roundToLong() * 60).coerceIn(0, seconds.coerceAtLeast(0))
        return start.time.plusSeconds(offset)
    }
}

/** Only known same-day boundaries. Sunrise ends Fajr; no invented overnight schedule. */
internal fun expandedPrayerArcWindow(times: DayPrayerTimes, now: LocalTime): PrayerArcWindow? {
    val events = times.getAllPrayers(now)
    val start = events.lastOrNull { !it.time.isAfter(now) } ?: return null
    val end = events.firstOrNull { it.time.isAfter(now) } ?: return null
    return PrayerArcWindow(start, end).takeIf { it.seconds > 0 }
}

internal data class PrayerArcGeometry(val width: Float, val height: Float, val inset: Float) {
    val center = Offset(width / 2, height - inset)
    val radiusX = (width / 2 - inset).coerceAtLeast(1f)
    val radiusY = (height - inset * 2).coerceAtLeast(1f)
    fun point(fraction: Float, extra: Float = 0f): Offset {
        val angle = PI + PI * fraction.coerceIn(0f, 1f)
        return Offset(center.x + (radiusX + extra) * cos(angle).toFloat(),
            center.y + (radiusY + extra) * sin(angle).toFloat())
    }
    fun fractionAt(point: Offset): Float {
        val x = (point.x - center.x) / radiusX
        val y = (point.y - center.y) / radiusY
        if (y >= 0) return if (x < 0) 0f else 1f
        return ((atan2(y.toDouble(), x.toDouble()) + PI) / PI).toFloat().coerceIn(0f, 1f)
    }
    fun nearArc(point: Offset, tolerance: Float): Boolean {
        val x = (point.x - center.x) / radiusX
        val y = (point.y - center.y) / radiusY
        return point.y <= center.y + tolerance && abs(sqrt(x * x + y * y) - 1f) * min(radiusX, radiusY) <= tolerance
    }
}

internal fun prayerArcMinutes(seconds: Long, roundUp: Boolean = false): Long =
    if (roundUp) (seconds.coerceAtLeast(0) + 59) / 60 else seconds.coerceAtLeast(0) / 60

internal fun prayerArcDurationText(minutes: Long): String =
    if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

@Composable
internal fun PrayerArcDuration(minutes: Long, large: Boolean, modifier: Modifier = Modifier) {
    val numberSize = if (large) 62.sp else 40.sp
    val unitSize = if (large) 26.sp else 20.sp
    val text = buildAnnotatedString {
        if (minutes >= 60) {
            append((minutes / 60).toString())
            withStyle(SpanStyle(fontSize = unitSize)) { append("h ") }
        }
        append((minutes % 60).toString())
        withStyle(SpanStyle(fontSize = unitSize)) { append("m") }
    }
    Text(text, modifier = modifier, color = PrayerArcGold,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = numberSize,
            lineHeight = if (large) 70.sp else 48.sp, letterSpacing = (-1).sp),
        fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
}

@Composable
internal fun PrayerWindowArc(
    window: PrayerArcWindow,
    fraction: Float,
    label: String,
    minutes: Long,
    startLabel: String,
    endLabel: String,
    previewDescription: String,
    onPreview: (Float) -> Unit,
) {
    val latestPreview = rememberUpdatedState(onPreview)
    val latestFraction = rememberUpdatedState(fraction)
    val largeText = LocalDensity.current.fontScale > 1.3f
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val plotHeight = maxWidth * .42f + 12.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(plotHeight)) {
                Canvas(Modifier.fillMaxSize().testTag("prayerWindowArc")
                    .semantics {
                        contentDescription = "Explore prayer window"
                        stateDescription = previewDescription
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                        setProgress { value ->
                            if (!value.isFinite()) false else { latestPreview.value(value.coerceIn(0f, 1f)); true }
                        }
                    }
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val step = 60f / window.seconds.coerceAtLeast(60)
                        val target = when (event.key) {
                            Key.DirectionRight, Key.DirectionUp -> latestFraction.value + step
                            Key.DirectionLeft, Key.DirectionDown -> latestFraction.value - step
                            Key.MoveHome -> 0f
                            Key.MoveEnd -> 1f
                            else -> return@onKeyEvent false
                        }
                        latestPreview.value(target.coerceIn(0f, 1f)); true
                    }
                    .focusable()
                    .pointerInput(window) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val geometry = PrayerArcGeometry(size.width.toFloat(), size.height.toFloat(), 12.dp.toPx())
                            if (!geometry.nearArc(down.position, 24.dp.toPx())) return@awaitEachGesture
                            down.consume()
                            latestPreview.value(geometry.fractionAt(down.position))
                            drag(down.id) { change ->
                                change.consume()
                                latestPreview.value(geometry.fractionAt(change.position))
                            }
                        }
                    }) {
                    val geometry = PrayerArcGeometry(size.width, size.height, 12.dp.toPx())
                    val stroke = .7.dp.toPx()
                    drawArc(PrayerArcGold.copy(alpha = .9f), 180f, 180f, false,
                        topLeft = Offset(geometry.center.x - geometry.radiusX, geometry.center.y - geometry.radiusY),
                        size = Size(geometry.radiusX * 2, geometry.radiusY * 2), style = Stroke(stroke))
                    repeat(61) { index ->
                        drawLine(PrayerArcGold.copy(alpha = if (index % 5 == 0) .85f else .45f),
                            geometry.point(index / 60f, 2.dp.toPx()),
                            geometry.point(index / 60f, (if (index % 5 == 0) 9.dp else 5.dp).toPx()),
                            strokeWidth = .5.dp.toPx(), cap = StrokeCap.Round)
                    }
                    val dot = geometry.point(fraction)
                    drawCircle(PrayerArcGold.copy(alpha = .08f), 11.dp.toPx(), dot)
                    drawCircle(PrayerArcGold.copy(alpha = .14f), 7.dp.toPx(), dot)
                    drawCircle(Color(0xFFFFC77E), 4.dp.toPx(), dot)
                }
                if (!largeText) {
                    Column(Modifier.align(Alignment.Center).padding(top = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        PrayerArcDuration(minutes, true, Modifier.testTag("prayerArcElapsed"))
                        Text(label, color = PrayerArcGold, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(startLabel, color = PrayerArcGold, style = MaterialTheme.typography.labelLarge)
                Text(endLabel, color = PrayerArcGold, style = MaterialTheme.typography.labelLarge)
            }
            if (largeText) {
                Spacer(Modifier.height(16.dp))
                PrayerArcDuration(minutes, true, Modifier.testTag("prayerArcElapsed"))
                Text(label, color = PrayerArcGold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
}
