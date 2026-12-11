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

internal val PrayerArcGold = Color(0xFFECDDC4)
internal const val PrayerArcTickIntervals = 12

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

internal data class PrayerArcGeometry(val width: Float, val height: Float, val inset: Float, val sweepAngle: Float = 140f) {
    // A true circular sweep, not a stretched semicircle. Equal
    // angular tick steps now have equal spacing and every tick is radial.
    val startAngle = 270f - sweepAngle / 2
    private val endInsetAngle = Math.toRadians(((180f - sweepAngle) / 2).toDouble())
    val radiusX = ((width / 2 - inset).coerceAtLeast(1f) / cos(endInsetAngle)).toFloat()
    val radiusY = radiusX
    val center = Offset(width / 2, height - inset + radiusX * sin(endInsetAngle).toFloat())
    fun point(fraction: Float, extra: Float = 0f): Offset {
        val angle = Math.toRadians((startAngle + sweepAngle * fraction.coerceIn(0f, 1f)).toDouble())
        return Offset(center.x + (radiusX + extra) * cos(angle).toFloat(),
            center.y + (radiusY + extra) * sin(angle).toFloat())
    }
    fun fractionAt(point: Offset): Float {
        val x = point.x - center.x
        val y = point.y - center.y
        if (y >= 0) return if (x < 0) 0f else 1f
        val angle = Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 360.0
        return ((angle - startAngle) / sweepAngle).toFloat().coerceIn(0f, 1f)
    }
    fun nearArc(point: Offset, tolerance: Float): Boolean {
        val x = point.x - center.x
        val y = point.y - center.y
        return point.y <= height - inset + tolerance && abs(sqrt(x * x + y * y) - radiusX) <= tolerance
    }
}

internal fun prayerArcMinutes(seconds: Long, roundUp: Boolean = false): Long =
    if (roundUp) (seconds.coerceAtLeast(0) + 59) / 60 else seconds.coerceAtLeast(0) / 60

internal fun prayerArcDurationText(minutes: Long): String =
    if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

@Composable
internal fun PrayerArcDuration(minutes: Long, large: Boolean, modifier: Modifier = Modifier,
    style: PrayerArcStyle = PrayerArcStyle.PRECISION, prefix: String = "", suffix: String = "") {
    val numberSize = if (large) (if (style == PrayerArcStyle.MINIMAL) 54.sp else 58.sp)
        else (if (style == PrayerArcStyle.MINIMAL) 29.sp else 31.sp)
    val unitSize = if (large) (if (style == PrayerArcStyle.MINIMAL) 22.sp else 23.sp) else 17.sp
    val text = buildAnnotatedString {
        append(prefix)
        if (minutes >= 60) {
            append((minutes / 60).toString())
            withStyle(SpanStyle(fontSize = unitSize)) { append("h ") }
        }
        append((minutes % 60).toString())
        withStyle(SpanStyle(fontSize = unitSize)) { append("m") }
        withStyle(SpanStyle(fontSize = unitSize)) { append(suffix) }
    }
    Text(text, modifier = modifier, color = PrayerArcGold,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = numberSize,
            lineHeight = numberSize * 1.18f, letterSpacing = (-1).sp,
            fontFeatureSettings = "tnum"),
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
    style: PrayerArcStyle = PrayerArcStyle.PRECISION,
    startName: String = "",
    endName: String = "",
    counterTag: String = "prayerArcElapsed",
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
                    .pointerInput(window, style) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val geometry = PrayerArcGeometry(size.width.toFloat(), size.height.toFloat(), 12.dp.toPx(), style.sweepDegrees)
                            if (!geometry.nearArc(down.position, 24.dp.toPx())) return@awaitEachGesture
                            down.consume()
                            latestPreview.value(geometry.fractionAt(down.position))
                            drag(down.id) { change ->
                                change.consume()
                                latestPreview.value(geometry.fractionAt(change.position))
                            }
                        }
                    }) {
                    val geometry = PrayerArcGeometry(size.width, size.height, 12.dp.toPx(), style.sweepDegrees)
                    val stroke = .65.dp.toPx()
                    val topLeft = Offset(geometry.center.x - geometry.radiusX, geometry.center.y - geometry.radiusY)
                    val bounds = Size(geometry.radiusX * 2, geometry.radiusY * 2)
                    drawArc(PrayerArcGold.copy(alpha = .65f), geometry.startAngle, geometry.sweepAngle, false,
                        topLeft = topLeft, size = bounds, style = Stroke(stroke, cap = StrokeCap.Round))
                    repeat(style.tickIntervals + 1) { index ->
                        val major = index % 3 == 0 || index == style.tickIntervals
                        val position = index.toFloat() / style.tickIntervals
                        drawLine(PrayerArcGold.copy(alpha = if (major) .7f else .4f),
                            geometry.point(position, 3.dp.toPx()),
                            geometry.point(position, (if (major) 8.dp else 5.dp).toPx()),
                            strokeWidth = .45.dp.toPx(), cap = StrokeCap.Round)
                    }
                    val dot = geometry.point(fraction)
                    drawCircle(PrayerArcGold, 3.dp.toPx(), dot)
                    drawCircle(Color(0xFF172536).copy(alpha = .4f), 3.dp.toPx(), dot,
                        style = Stroke(.6.dp.toPx()))
                }
                if (!largeText) {
                    Column(Modifier.align(Alignment.Center).padding(top = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        PrayerArcDuration(minutes, true, Modifier.testTag(counterTag), style)
                        Text(label, color = PrayerArcGold, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    if (style != PrayerArcStyle.MINIMAL && startName.isNotBlank()) Text(startName,
                        color = PrayerArcGold.copy(alpha = .75f), style = MaterialTheme.typography.labelSmall)
                    Text(startLabel, color = PrayerArcGold.copy(alpha = .9f),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Normal)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    if (style != PrayerArcStyle.MINIMAL && endName.isNotBlank()) Text(endName,
                        color = PrayerArcGold.copy(alpha = .75f), style = MaterialTheme.typography.labelSmall)
                    Text(endLabel, color = PrayerArcGold.copy(alpha = .9f),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Normal)
                }
            }
            if (largeText) {
                Spacer(Modifier.height(16.dp))
                PrayerArcDuration(minutes, true, Modifier.testTag(counterTag), style)
                Text(label, color = PrayerArcGold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
        }
    }
}
