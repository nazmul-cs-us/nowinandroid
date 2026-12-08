package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.Location
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExpandedPrayerNowStageTest {
    @get:Rule val compose = createComposeRule()
    private val date = LocalDate.of(2026, 12, 8)
    private val times = DayPrayerTimes(date.atStartOfDay(), LocalTime.of(5, 30), LocalTime.of(6, 45),
        LocalTime.of(12, 10), LocalTime.of(15, 9), LocalTime.of(17, 29), LocalTime.of(18, 51),
        Location(25.2, 55.3, 4.0, city = "Dubai"))

    @Test fun nextPrayerSkipsSunriseAndNeverRecommendsTheExpiredFajrWindow() {
        assertEquals("Fajr", nextExpandedPrayer(times, LocalTime.of(4, 0))?.name)
        assertEquals("Dhuhr", nextExpandedPrayer(times, LocalTime.of(6, 0))?.name)
        assertEquals("Dhuhr", nextExpandedPrayer(times, LocalTime.of(11, 17))?.name)
        assertEquals("Asr", nextExpandedPrayer(times, LocalTime.of(12, 11))?.name)
        assertNull(nextExpandedPrayer(times, LocalTime.of(22, 0)))
    }

    @Test fun countdownDoesNotShowZeroMinutesBeforeThePrayerStarts() {
        assertEquals("Starts in 53m", expandedPrayerCountdown(LocalTime.of(11, 17), times.dhuhr))
        assertEquals("Starts in 1h 10m", expandedPrayerCountdown(LocalTime.of(11, 0), times.dhuhr))
        assertEquals("Starts in 1m", expandedPrayerCountdown(LocalTime.of(12, 9, 50), times.dhuhr))
        assertEquals("Starting now", expandedPrayerCountdown(times.dhuhr, times.dhuhr))
    }

    private fun render(height: Int = 852, fontScale: Float = 1f, schedule: DayPrayerTimes? = times,
                       now: LocalTime = LocalTime.of(11, 17)) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.size(393.dp, height.dp).background(Color(0xFF263442))
                        .padding(start = 16.dp, end = 16.dp, top = 80.dp, bottom = 88.dp)) {
                        ExpandedPrayerNowStage(schedule, now, date, displayTime = { name ->
                            times.getAllPrayers().first { it.name == name }.time.format(DateTimeFormatter.ofPattern("h:mm a"))
                        }, timelineProgress = .75f)
                    }
                }
            }
        }
    }

    @Test fun expressiveTextIsRebalancedOverTheArtworkWithoutCardsOrATimetable() {
        render()
        val title = compose.onNodeWithText("Make time for Dhuhr").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("The expressive text must sit above the old bottom-pinned footer", title.top < root.height * .45f)
        compose.onNodeWithTag("expandedPrayerProgress").assertIsDisplayed()
        compose.onNodeWithText("Next prayer").assertIsDisplayed()
        compose.onNodeWithText("Dhuhr · 12:10 PM").assertIsDisplayed()
        compose.onNodeWithTag("expandedPrayerSchedule").assertDoesNotExist()
        compose.onNodeWithTag("expandedPrayerSummary").assertDoesNotExist()
        compose.onNodeWithText("Today's prayer times").assertDoesNotExist()
        compose.onNodeWithText("Make Time for Fajr").assertDoesNotExist()
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/expanded_prayer_now_expressive.png")
    }

    @Test fun shortScreensAndLargerFontsCanReachTheNextPrayerText() {
        render(height = 560, fontScale = 1.6f)
        compose.onNodeWithText("Dhuhr · 12:10 PM").performScrollTo().assertIsDisplayed()
    }

    @Test fun unavailableTimesDoNotProduceAnInventedSchedule() {
        render(schedule = null)
        compose.onNodeWithText("Today's prayer times are not available").assertIsDisplayed()
        compose.onNodeWithTag("expandedPrayerSchedule").assertDoesNotExist()
    }

    @Test fun yesterdaysTimesAreNotPresentedAsTodaysCountdown() {
        render(schedule = times.copy(date = date.minusDays(1).atStartOfDay()))
        compose.onNodeWithText("Today's prayer times are not available").assertIsDisplayed()
        compose.onNodeWithText("Make time for Dhuhr").assertDoesNotExist()
    }

    @Test fun afterIshaDoesNotInventTomorrowsFajrTimeOrClaimPrayersWereCompleted() {
        render(now = LocalTime.of(22, 0))
        compose.onNodeWithText("Last prayer today").assertIsDisplayed()
        compose.onNodeWithText("A moment to reflect").assertIsDisplayed()
        compose.onNodeWithText("0 prayers complete").assertDoesNotExist()
    }

    @Test fun duringFajrRetainsTheExpressivePrayerPromptAndElapsedTime() {
        render(now = LocalTime.of(6, 0))
        compose.onNodeWithText("Make time for Fajr").assertIsDisplayed()
        compose.onNodeWithText("30m since Fajr").assertIsDisplayed()
    }
}
