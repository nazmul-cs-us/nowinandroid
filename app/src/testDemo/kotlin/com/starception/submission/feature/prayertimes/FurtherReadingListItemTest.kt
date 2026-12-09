@file:Suppress("DEPRECATION")

package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.settings.components.SettingsSection
import io.github.alexzhirkevich.cupertino.adaptive.AdaptiveTheme
import io.github.alexzhirkevich.cupertino.adaptive.ExperimentalAdaptiveApi
import io.github.alexzhirkevich.cupertino.adaptive.MaterialThemeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@OptIn(ExperimentalRoborazziApi::class, ExperimentalAdaptiveApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h650dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FurtherReadingListItemTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actionsAreHiddenUntilRevealedAndReadOpensTheCorrectItem() {
        val opened = mutableListOf<Int>()
        compose.setContent { ReadingFixture(onOpen = opened::add) }
        compose.onNodeWithContentDescription("Open Reading 1").assertDoesNotExist()
        capture("closed")
        compose.onNodeWithContentDescription("Show actions for Reading 1").performClick()
        compose.onNodeWithContentDescription("Open Reading 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Show actions for Reading 2").performClick()
        compose.onNodeWithContentDescription("Open Reading 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Open Reading 2").assertIsDisplayed()
        capture("actions")
        compose.onNodeWithContentDescription("Open Reading 2").performClick()
        assertEquals(listOf(2), opened)
        compose.onNodeWithContentDescription("Open Reading 2").assertDoesNotExist()
        compose.onNodeWithText("Reading 1").performClick()
        assertEquals(listOf(2, 1), opened)
    }

    @Test fun horizontalSwipeRevealsActionsAndReverseSwipeClosesThem() {
        compose.setContent { ReadingFixture() }
        compose.onNodeWithText("Reading 1").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Open Reading 1").assertIsDisplayed()
        compose.onNodeWithText("Reading 1").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Open Reading 1").assertDoesNotExist()
    }

    @Test fun rightToLeftLayoutReversesTheRevealGesture() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { ReadingFixture() }
        }
        compose.onNodeWithText("Reading 1").performTouchInput { swipeRight() }
        compose.onNodeWithContentDescription("Open Reading 1").assertIsDisplayed()
        compose.onNodeWithText("Reading 1").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Open Reading 1").assertDoesNotExist()
    }

    @Test fun copyKeepsTheDisplayedExcerptAndCitationTogether() {
        lateinit var clipboard: ClipboardManager
        compose.setContent {
            clipboard = LocalClipboardManager.current
            ReadingFixture()
        }
        compose.onNodeWithContentDescription("Show actions for Reading 1").performClick()
        compose.onNodeWithContentDescription("Copy excerpt from Reading 1").performClick()
        compose.runOnIdle {
            val copied = clipboard.getText().toString()
            assertTrue(copied.contains("A moment of reflection before prayer."))
            assertTrue(copied.contains("Quran"))
            assertTrue(copied.contains("1:1"))
        }
    }

    @Test @Config(qualifiers = "w393dp-h320dp")
    fun verticalScrollDoesNotOpenReadingActions() {
        lateinit var scroll: ScrollState
        compose.setContent {
            scroll = rememberScrollState()
            ReadingFixture(modifier = Modifier.verticalScroll(scroll))
        }
        compose.onNodeWithText("Reading 1").performTouchInput { swipeUp() }
        compose.onNodeWithContentDescription("Open Reading 1").assertDoesNotExist()
        compose.runOnIdle { assertTrue(scroll.value > 0) }
    }

    @Test fun settingsDisclosureCanReverseDuringItsMorph() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            AdaptiveTheme(material = MaterialThemeSpec.Default()) {
                var expanded by remember { mutableStateOf(false) }
                SettingsSection("Reading settings", isExpanded = expanded, onToggleExpanded = { expanded = !expanded }) {
                    Text("Reading preferences")
                }
            }
        }
        compose.onNodeWithText("Reading preferences").assertDoesNotExist()
        compose.onNodeWithText("Reading settings").performClick()
        compose.runOnIdle { Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("Reading preferences").assertExists()
        compose.onNodeWithText("Reading settings").performClick()
        compose.runOnIdle { Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithText("Reading preferences").assertDoesNotExist()
    }

    private fun capture(name: String) {
        val directory = File("build/outputs/further-reading").apply { mkdirs() }
        compose.onRoot().captureRoboImage(File(directory, "$name.png").path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

@Composable
@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
private fun ReadingFixture(modifier: Modifier = Modifier, onOpen: (Int) -> Unit = {}) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
    }
    MaterialTheme {
        var active by remember { mutableStateOf<Int?>(null) }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).then(modifier).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Further reading", style = MaterialTheme.typography.labelLarge)
            for (number in 1..3) FurtherReadingListItem(
                title = "Reading $number", source = "Quran", details = "1:$number",
                excerpt = "A moment of reflection before prayer.", kind = FurtherReadingKind.Quran,
                first = number == 1, last = number == 3, expanded = active == number,
                onExpandedChange = { open -> if (open) active = number else if (active == number) active = null },
                onOpen = { onOpen(number) },
            )
        }
    }
}
