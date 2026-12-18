package com.starception.submission.feature.prayertimes

import android.app.Application
import android.os.Looper
import com.google.android.material.listitem.ListItemLayout
import com.google.android.material.listitem.SwipeableListItem
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.action.ViewActions.swipeUp
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.R
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h600dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaterialFurtherReadingListItemTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actualCatalogWidgetsRenderAndRevealTheirNativeActions() {
        var opened = 0
        compose.setContent { CatalogReadingFixture(onOpen = { opened++ }) }
        capture("catalog-light-closed")
        revealOverflow("Surah Al-Maarij")
        onView(withContentDescription("Show actions for Surah Al-Maarij")).perform(click())
        settleNativeMotion()
        onView(allOf(withContentDescription("Save reading: Surah Al-Maarij"), isDisplayed()))
            .check(matches(isDisplayed()))
        capture("catalog-light-revealed")
        onView(allOf(withContentDescription("Open Surah Al-Maarij"), isDisplayed())).perform(click())
        assertEquals(1, opened)
    }

    @Test fun catalogPrimaryActionOpensTheReadingOnceAndResetsTheRow() {
        var opened = 0
        compose.setContent { CatalogReadingFixture(single = true, onOpen = { opened++ }) }
        lateinit var layout: ListItemLayout
        onView(withId(R.id.reading_card)).check { view, error ->
            if (error != null) throw error
            layout = view.parent as ListItemLayout
        }
        compose.runOnIdle {
            // Exercise the library's primary-action callback without the paused
            // Robolectric clock trying to drain ViewDragHelper's gesture frames.
            layout.setSwipeState(SwipeableListItem.STATE_SWIPE_PRIMARY_ACTION, Gravity.START, false)
        }
        assertEquals(1, opened)
        assertEquals(SwipeableListItem.STATE_CLOSED, layout.swipeState)
    }

    @Test fun darkCatalogRowsKeepTheirCompactNativeTypography() {
        compose.setContent { CatalogReadingFixture(dark = true) }
        capture("catalog-dark-closed")
        revealOverflow("Surah Al-Maarij")
        onView(withContentDescription("Show actions for Surah Al-Maarij")).perform(click())
        settleNativeMotion()
        capture("catalog-dark-revealed")
    }

    @Test fun nativeRowsLetVerticalDragsScrollTheComposePage() {
        lateinit var scroll: ScrollState
        var opened = 0
        compose.setContent {
            scroll = rememberScrollState()
            CatalogReadingFixture(
                modifier = Modifier.height(240.dp).verticalScroll(scroll),
                onOpen = { opened++ },
            )
        }
        onView(allOf(withId(R.id.reading_card), hasDescendant(withText("Surah Al-Maarij"))))
            .perform(swipeUp())
        compose.runOnIdle {
            assertTrue("A vertical drag over the native row must scroll the page", scroll.value > 0)
            assertEquals(0, opened)
        }
    }

    @Test fun shortAndLongRowsBothFillTheAvailableWidth() {
        compose.setContent { CatalogReadingFixture() }
        for (title in listOf("Surah Al-Maarij", "Invocations during Ruku")) {
            onView(withText(title)).check { view, error ->
                if (error != null) throw error
                var parent = view.parent
                while (parent !is ListItemLayout) parent = parent.parent
                assertEquals(view.rootView.width, parent.width)
            }
        }
    }

    @Test fun readingPreviewReportsItsLifetimeSoTimedRecommendationsCanWaitUntilItCloses() {
        val shown = mutableStateOf(true)
        var readingOpen = false
        compose.setContent { MaterialTheme {
            if (shown.value) MaterialFurtherReadingListItem(
                title = "Morning remembrance", source = "Fortress of the Muslim", itemType = "Dua",
                details = "Dua 79", excerpt = "O Allah, You are my Lord and I seek Your forgiveness.",
                expanded = false, onExpandedChange = {}, onOpen = {},
                onPreviewVisibleChange = { readingOpen = it },
            )
        } }
        onView(withId(R.id.reading_card)).perform(longClick())
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(readingOpen); shown.value = false }
        compose.waitForIdle()
        assertFalse(readingOpen)
    }

    private fun settleNativeMotion() {
        compose.runOnIdle { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)) }
        compose.waitForIdle()
    }

    private fun revealOverflow(title: String) {
        onView(allOf(withId(R.id.reading_card), hasDescendant(withText(title)))).check { view, error ->
            if (error != null) throw error
            val row = view.parent as ReadingSwipeListLayout
            // A press reveals controls without activating the reading. Cancel
            // the press before using the newly visible overflow button.
            val t = android.os.SystemClock.uptimeMillis()
            for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_CANCEL)) {
                val event = android.view.MotionEvent.obtain(t, t, action, 8f, 8f, 0)
                row.dispatchTouchEvent(event); event.recycle()
            }
        }
        compose.runOnIdle { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200)) }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        val directory = File("build/outputs/further-reading").apply { mkdirs() }
        compose.onRoot().captureRoboImage(File(directory, "$name.png").path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

@Composable
private fun CatalogReadingFixture(dark: Boolean = false, single: Boolean = false, modifier: Modifier = Modifier, onOpen: () -> Unit = {}) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        var expanded by remember { mutableStateOf<String?>(null) }
        val titles = if (single) listOf("Surah Al-Maarij") else listOf("Surah Al-Maarij", "Yawning in prayer (salah) is from the Shaitan", "Invocations during Ruku")
        Column(Modifier.fillMaxWidth().then(modifier).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 8.dp)) {
            titles.forEachIndexed { index, title ->
                MaterialFurtherReadingListItem(
                    title = title,
                    source = when (index) { 0 -> "Quran"; 1 -> "Jami' at-Tirmidhi"; else -> "Fortress of the Muslim" },
                    itemType = when (index) { 0 -> "Quran"; 1 -> "Hadith"; else -> "Dua" },
                    details = if (index == 0) "70:22 · English" else "English",
                    excerpt = when (index) {
                        0 -> "Except the observers of prayer"
                        1 -> "Yawning in prayer (salah) is from the Shaitan, so when one of you yawns then let him suppress (it) as much as possible."
                        else -> "Glory to my Lord the Exalted. (Three times in Arabic)"
                    },
                    expanded = expanded == title,
                    onExpandedChange = { open -> if (open) expanded = title else if (expanded == title) expanded = null },
                    onOpen = onOpen,
                    onSave = {},
                    first = index == 0,
                    last = index == titles.lastIndex,
                    modifier = Modifier.padding(bottom = if (index == titles.lastIndex) 0.dp else 12.dp),
                )
            }
        }
    }
}
