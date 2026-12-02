package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrayerScheduleRevealTest {
    @get:Rule val compose = createComposeRule()

    @Test fun closedScheduleIsHiddenAndOpeningRestoresItsFullHeight() {
        val expanded = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                PrayerScheduleReveal(expanded.value, Modifier.testTag("schedule")) {
                    Box(Modifier.height(200.dp)) { Text("Prayer times") }
                }
            }
        }
        compose.onNodeWithTag("schedule").assertHeightIsEqualTo(0.dp)
        compose.onNodeWithText("Prayer times").assertDoesNotExist()
        compose.runOnIdle { expanded.value = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithTag("schedule").assertHeightIsEqualTo(200.dp)
        compose.onNodeWithText("Prayer times").assertIsDisplayed()
    }

    @Test fun reversingBeforeOpeningCompletesReturnsToCollapsedLayout() {
        val expanded = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.fillMaxSize()) {
                PrayerScheduleReveal(expanded.value, Modifier.testTag("schedule")) {
                    Box(Modifier.height(200.dp)) { Text("Prayer times") }
                }
            }
        }
        compose.runOnIdle { expanded.value = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(120)
        compose.waitForIdle()
        compose.onNodeWithTag("schedule").assertHeightIsAtLeast(1.dp)
        compose.runOnIdle { expanded.value = false }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithTag("schedule").assertHeightIsEqualTo(0.dp)
        compose.onNodeWithText("Prayer times").assertDoesNotExist()
    }

    @Test fun cardsKeepTheirMeasuredSizeThroughoutTheMorph() {
        val expanded = mutableStateOf(false)
        val measured = mutableListOf<IntSize>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.width(320.dp)) {
                PrayerScheduleReveal(expanded.value) {
                    Box(Modifier.fillMaxWidth().height(200.dp).onSizeChanged { measured.add(it) })
                }
            }
        }
        compose.runOnIdle { expanded.value = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        repeat(12) {
            compose.mainClock.advanceTimeBy(50)
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue(measured.isNotEmpty())
            assertEquals(1, measured.distinct().size)
        }
    }
}
