package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.Location
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class, com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
class ExpandedPrayerNowStageTest {
    @get:Rule val compose = createComposeRule()
    private val date = LocalDate.of(2026, 12, 8)
    private val times = DayPrayerTimes(date.atStartOfDay(), LocalTime.of(5, 30), LocalTime.of(6, 45),
        LocalTime.of(12, 10), LocalTime.of(15, 9), LocalTime.of(17, 29), LocalTime.of(18, 51),
        Location(25.2, 55.3, 4.0, city = "Dubai"))

    @Before fun defaultDisplayStyle() {
        PrayerArcStyles.preferences(ApplicationProvider.getApplicationContext<Application>()).edit().clear().commit()
    }

    private fun render(height: Int = 852, fontScale: Float = 1f, schedule: DayPrayerTimes? = times,
        now: LocalTime = LocalTime.of(13, 33), clock: State<LocalTime>? = null, onPageSwipe: () -> Unit = {}) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.size(393.dp, height.dp).background(Color(0xFF263442))
                        .pointerInput(Unit) { detectHorizontalDragGestures { _, _ -> onPageSwipe() } }
                        .padding(start = 16.dp, end = 16.dp, top = 80.dp, bottom = 88.dp)) {
                        ExpandedPrayerNowStage(schedule, clock?.value ?: now, date, displayTime = { name ->
                            times.getAllPrayers().first { it.name == name }.time.format(DateTimeFormatter.ofPattern("h:mm a"))
                        }, timelineProgress = .01f)
                    }
                }
            }
        }
    }

    @Test fun referenceLayoutUsesActualElapsedTimeArcEndpointsAndAnUnboxedCountdown() {
        render()
        compose.onNodeWithTag("prayerWindowArc").assertIsDisplayed()
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 23m").assertIsDisplayed()
        compose.onNodeWithText("since Dhuhr").assertIsDisplayed()
        compose.onNodeWithText("12:10 PM").assertIsDisplayed()
        compose.onNodeWithText("3:09 PM").assertIsDisplayed()
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 36m").assertIsDisplayed()
        compose.onNodeWithText("until Asr").assertIsDisplayed()
        compose.onNodeWithTag("expandedPrayerUpcoming").assertDoesNotExist()
        val progress = compose.onNodeWithTag("prayerWindowArc").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(83f / 179, progress.current, .001f)
        val image = java.io.File("build/outputs/prayer-arc/native-stage.png")
        image.parentFile.mkdirs()
        compose.onRoot().captureRoboImage(image.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun accessibleScrubbingPreviewsWithoutChangingSettingsAndReturnsToTheLiveClock() {
        val prefs = ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("prayer_settings", 0)
        val before = prefs.all.toMap()
        val clock = mutableStateOf(LocalTime.of(13, 33))
        render(clock = clock)
        compose.onNodeWithTag("prayerWindowArc").performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        compose.onNodeWithTag("prayerArcPreview").assertIsDisplayed()
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 30m")
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 29m")
        compose.runOnIdle { clock.value = LocalTime.of(14, 0) }
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 30m")
        compose.onNodeWithText("Back to now").performClick()
        compose.onNodeWithTag("prayerArcPreview").assertDoesNotExist()
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 50m")
        assertEquals(before, prefs.all)
    }

    @Test fun draggingTheArcDoesNotSwipeToAnotherTile() {
        var pageSwipes = 0
        render(onPageSwipe = { pageSwipes++ })
        val inset = with(compose.density) { 12.dp.toPx() }
        compose.onNodeWithTag("prayerWindowArc").performTouchInput {
            val geometry = PrayerArcGeometry(width.toFloat(), height.toFloat(), inset)
            swipe(geometry.point(.2f), geometry.point(.8f), 600)
        }
        compose.onNodeWithTag("prayerArcPreview").assertIsDisplayed()
        assertEquals(0, pageSwipes)
    }

    @Test fun keyboardCanExploreBothEndpoints() {
        render()
        compose.onNodeWithTag("prayerWindowArc").performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        compose.onNodeWithTag("prayerWindowArc").performKeyInput { pressKey(Key.MoveEnd) }
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("2h 59m")
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("0m")
        compose.onNodeWithTag("prayerWindowArc").performKeyInput { pressKey(Key.MoveHome) }
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("0m")
    }

    @Test fun aNewPrayerWindowClearsTheOldPreview() {
        val clock = mutableStateOf(LocalTime.of(13, 33))
        render(clock = clock)
        compose.onNodeWithTag("prayerWindowArc").performSemanticsAction(SemanticsActions.SetProgress) { it(.1f) }
        compose.onNodeWithTag("prayerArcPreview").assertIsDisplayed()
        compose.runOnIdle { clock.value = LocalTime.of(15, 10) }
        compose.onNodeWithTag("prayerArcPreview").assertDoesNotExist()
        compose.onNodeWithText("since Asr").assertIsDisplayed()
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1m")
    }

    @Test fun shortScreensAndLargeFontsKeepTheCountdownAndResetReachable() {
        render(height = 560, fontScale = 1.6f)
        compose.onNodeWithTag("prayerArcRemaining").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("prayerWindowArc").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.4f) }
        compose.onNodeWithText("Back to now").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("prayerArcPreview").assertDoesNotExist()
    }

    @Test fun unavailableTimesDoNotProduceAnInventedSchedule() {
        render(schedule = null)
        compose.onNodeWithText("Today's prayer times are not available").assertIsDisplayed()
        compose.onNodeWithTag("prayerWindowArc").assertDoesNotExist()
    }

    @Test fun yesterdaysTimesDoNotProduceALiveArc() {
        render(schedule = times.copy(date = date.minusDays(1).atStartOfDay()))
        compose.onNodeWithText("Today's prayer times are not available").assertIsDisplayed()
        compose.onNodeWithTag("prayerWindowArc").assertDoesNotExist()
    }

    @Test fun fajrEndsAtSunriseButTheNextObligatoryPrayerIsDhuhr() {
        render(now = LocalTime.of(6, 0))
        compose.onNodeWithText("since Fajr").assertIsDisplayed()
        compose.onNodeWithText("6:45 AM").assertIsDisplayed()
        compose.onNodeWithText("until Dhuhr").assertIsDisplayed()
    }

    @Test fun afterIshaDoesNotInventTomorrowsFajrTime() {
        render(now = LocalTime.of(22, 0))
        compose.onNodeWithTag("prayerWindowArc").assertDoesNotExist()
        compose.onNodeWithText("Last prayer today").assertIsDisplayed()
        compose.onNodeWithText("Next prayer time unavailable").assertIsDisplayed()
    }

    @Test fun beforeFajrDoesNotInventYesterdaysPrayerWindow() {
        render(now = LocalTime.of(4, 0))
        compose.onNodeWithTag("prayerWindowArc").assertDoesNotExist()
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 30m")
    }

    @Test fun nextPrayerSkipsSunriseAndAdvancesAtTheExactStartOfAPrayer() {
        assertEquals("Fajr", nextExpandedPrayer(times, LocalTime.of(4, 0))?.name)
        assertEquals("Dhuhr", nextExpandedPrayer(times, LocalTime.of(6, 0))?.name)
        assertEquals("Dhuhr", nextExpandedPrayer(times, LocalTime.of(11, 17))?.name)
        assertEquals("Asr", nextExpandedPrayer(times, times.dhuhr)?.name)
        assertNull(nextExpandedPrayer(times, LocalTime.of(22, 0)))
        assertEquals("Starts in 1m", expandedPrayerCountdown(LocalTime.of(12, 9, 50), times.dhuhr))
    }

    @Test fun everyArcPositionMapsBackToTheSameMinuteAndNeverEscapesTheWindow() {
        val window = expandedPrayerArcWindow(times, LocalTime.of(13, 0))!!
        val geometry = PrayerArcGeometry(360f, 170f, 12f)
        for (minute in 0..179) {
            val fraction = minute / 179f
            assertEquals(fraction, geometry.fractionAt(geometry.point(fraction)), .0001f)
            assertEquals(times.dhuhr.plusMinutes(minute.toLong()), window.timeAt(fraction))
        }
        assertEquals(times.dhuhr, window.timeAt(-1f))
        assertEquals(times.asr, window.timeAt(2f))
        assertEquals(times.dhuhr, window.timeAt(Float.NaN))
        assertFalse(geometry.nearArc(geometry.center, 24f))
        assertEquals(0f, geometry.fractionAt(Offset(0f, 300f)), 0f)
        assertEquals(1f, geometry.fractionAt(Offset(400f, 300f)), 0f)
    }

    @Test fun circularArcHasLevelEndpointsAndEvenRadialTicks() {
        val geometry = PrayerArcGeometry(360f, 170f, 12f)
        assertEquals(12f, geometry.point(0f).x, .001f)
        assertEquals(348f, geometry.point(1f).x, .001f)
        assertEquals(158f, geometry.point(0f).y, .001f)
        assertEquals(geometry.point(0f).y, geometry.point(1f).y, .001f)
        var previous = geometry.point(0f)
        val spacing = (geometry.point(1f / PrayerArcTickIntervals) - previous).getDistance()
        for (index in 0..PrayerArcTickIntervals) {
            val position = index.toFloat() / PrayerArcTickIntervals
            val point = geometry.point(position)
            assertEquals("The curve must not stretch into an ellipse", geometry.radiusX,
                (point - geometry.center).getDistance(), .001f)
            assertEquals("Ticks must extend radially by their specified length", 8f,
                (geometry.point(position, 8f) - point).getDistance(), .001f)
            if (index > 0) assertEquals("Tick spacing must be uniform", spacing, (point - previous).getDistance(), .001f)
            previous = point
        }
    }
}
