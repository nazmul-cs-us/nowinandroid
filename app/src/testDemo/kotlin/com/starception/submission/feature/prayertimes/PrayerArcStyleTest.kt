package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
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
class PrayerArcStyleTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val date = LocalDate.of(2026, 12, 8)
    private val times = DayPrayerTimes(date.atStartOfDay(), LocalTime.of(5, 30), LocalTime.of(6, 45),
        LocalTime.of(12, 10), LocalTime.of(15, 9), LocalTime.of(17, 29), LocalTime.of(18, 51), Location(25.2, 55.3, 4.0))

    @Before fun reset() { PrayerArcStyles.preferences(context).edit().clear().commit() }

    private fun render(now: LocalTime = LocalTime.of(13, 33), entry: State<Int>? = null, fontScale: Float = 1f, height: Int = 852) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme { Box(Modifier.size(393.dp, height.dp).padding(horizontal = 16.dp, vertical = 80.dp)) {
                    key(entry?.value) {
                        ExpandedPrayerNowStage(times, now, date, displayTime = { name ->
                            times.getAllPrayers(now).first { it.name == name }.time.format(DateTimeFormatter.ofPattern("h:mm a"))
                        })
                    }
                } }
            }
        }
    }

    private fun choose(style: PrayerArcStyle) {
        compose.onNodeWithContentDescription("Prayer display style").performClick()
        compose.onNodeWithTag("prayerStyle-${style.name}").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Only the display changes. Prayer times and alarms stay the same.").assertDoesNotExist()
    }

    @Test fun allThreeStylesAreSelectableAndShowTheSameUnderlyingTimes() {
        render()
        compose.onNodeWithTag("prayerArcStyleButton").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 23m")
        choose(PrayerArcStyle.MINIMAL)
        assertEquals(PrayerArcStyle.MINIMAL, PrayerArcStyles.read(PrayerArcStyles.preferences(context)))
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 23m")
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("in 1h 36m")
        compose.onNodeWithText("Dhuhr").assertDoesNotExist()
        choose(PrayerArcStyle.COUNTDOWN)
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 36m")
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 23m ago")
        compose.onNodeWithText("Started at 12:10 PM").assertIsDisplayed()
        val range = compose.onNodeWithTag("prayerWindowArc").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals("Countdown-first must not invert the actual elapsed position", 83f / 179, range.current, .001f)
        choose(PrayerArcStyle.PRECISION)
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 23m")
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 36m")
        compose.onNodeWithText("Dhuhr").assertIsDisplayed()
    }

    @Test fun selectionSurvivesAFreshCompositionWithoutChangingCalculationSettings() {
        val calculationPrefs = context.getSharedPreferences("prayer_settings", 0)
        val before = calculationPrefs.all.toMap()
        val entry = mutableStateOf(0)
        render(entry = entry)
        choose(PrayerArcStyle.COUNTDOWN)
        compose.runOnIdle { entry.value++ }
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 23m ago")
        compose.onNodeWithContentDescription("Prayer display style").performClick()
        compose.onNodeWithTag("prayerStyle-COUNTDOWN").assertIsSelected()
        compose.onNodeWithContentDescription("Close display styles").performClick()
        assertEquals(before, calculationPrefs.all)
    }

    @Test fun changingStylesDoesNotDiscardThePreviewAndResetStillReturnsToNow() {
        render()
        compose.onNodeWithTag("prayerWindowArc").performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        choose(PrayerArcStyle.MINIMAL)
        compose.onNodeWithTag("prayerArcPreview").assertIsDisplayed()
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("in 1h 29m")
        choose(PrayerArcStyle.COUNTDOWN)
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 29m")
        compose.onNodeWithTag("prayerArcElapsed").assertTextEquals("1h 30m ago")
        compose.onNodeWithText("Back to now").performClick()
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 36m")
    }

    @Test fun chooserAndResetStayReachableOnShortScreensWithLargeText() {
        render(fontScale = 1.6f, height = 560)
        choose(PrayerArcStyle.COUNTDOWN)
        compose.onNodeWithTag("prayerArcElapsed").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("prayerWindowArc").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.4f) }
        compose.onNodeWithText("Back to now").performScrollTo().assertIsDisplayed().performClick()
    }

    @Test fun countdownStyleDoesNotInventAnElapsedPrayerBeforeFajrOrATomorrowTimeAfterIsha() {
        PrayerArcStyles.select(context, PrayerArcStyle.COUNTDOWN)
        render(now = LocalTime.of(4, 0))
        compose.onNodeWithTag("prayerArcRemaining").assertTextEquals("1h 30m")
        compose.onNodeWithTag("prayerArcElapsed").assertDoesNotExist()
        compose.onNodeWithText("Fajr · 5:30 AM").assertIsDisplayed()
    }

    @Test fun missingNextPrayerIsHandledInEveryStyle() {
        render(now = LocalTime.of(22, 0))
        for (style in PrayerArcStyle.entries) {
            choose(style)
            compose.onNodeWithText("Next prayer time unavailable").assertIsDisplayed()
            compose.onNodeWithTag("prayerArcRemaining").assertDoesNotExist()
        }
    }

    @Test fun styleStorageDefaultsSafelyForMissingOrUnknownValues() {
        val prefs = PrayerArcStyles.preferences(context)
        assertEquals(PrayerArcStyle.PRECISION, PrayerArcStyles.read(prefs))
        prefs.edit().putString(PrayerArcStyles.KEY, "future-style").commit()
        assertEquals(PrayerArcStyle.PRECISION, PrayerArcStyles.read(prefs))
        PrayerArcStyle.entries.forEach {
            PrayerArcStyles.select(context, it)
            assertEquals(it, PrayerArcStyles.read(prefs))
        }
    }

    @Test fun everyStyleKeepsCircularGeometryAndMinuteAccurateScrubbing() {
        val window = expandedPrayerArcWindow(times, LocalTime.of(13, 0))!!
        PrayerArcStyle.entries.forEach { style ->
            val geometry = PrayerArcGeometry(360f, 170f, 12f, style.sweepDegrees)
            for (minute in 0..179) {
                val fraction = minute / 179f
                assertEquals(fraction, geometry.fractionAt(geometry.point(fraction)), .0001f)
                assertEquals(geometry.radiusX, (geometry.point(fraction) - geometry.center).getDistance(), .001f)
                assertEquals(times.dhuhr.plusMinutes(minute.toLong()), window.timeAt(fraction))
            }
        }
    }
}
