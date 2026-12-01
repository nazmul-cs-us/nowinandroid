package com.starception.submission.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.feature.prayertimes.HomeHeaderDetail
import com.starception.submission.feature.prayertimes.HomeHeaderDetailKind
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h180dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHeaderEntranceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun actionsStayHiddenUntilSettledThenKeepSeparateTouchTargets() {
        compose.mainClock.autoAdvance = false
        var searchClicks = 0
        var settingsClicks = 0
        compose.setContent {
            HeaderFixture(onSearch = { searchClicks++ }, onSettings = { settingsClicks++ })
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Search").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        capture("start")
        compose.mainClock.advanceTimeBy(650)
        capture("morph")
        compose.onNodeWithContentDescription("Search").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(350)
        capture("forming")
        compose.mainClock.advanceTimeBy(300)
        capture("settling")
        compose.mainClock.advanceTimeBy(650)
        capture("settled")
        compose.onNodeWithContentDescription("Search").assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithContentDescription("Settings").assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, searchClicks)
        assertEquals(1, settingsClicks)
    }

    @Test fun returningToHeaderAndRestoringStateDoNotReplayEntrance() {
        compose.mainClock.autoAdvance = false
        val showHeader = mutableStateOf(true)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { HeaderFixture(visible = showHeader.value) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithContentDescription("Search").assertIsDisplayed()
        compose.runOnIdle {
            showHeader.value = false
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithContentDescription("Search").assertDoesNotExist()
        compose.runOnIdle {
            showHeader.value = true
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithContentDescription("Search").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithContentDescription("Search").assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w320dp-h180dp")
    fun longNameKeepsActionsInsideNarrowHeader() {
        compose.setContent { HeaderFixture(name = "A very long family display name") }
        val search = compose.onNodeWithContentDescription("Search").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val settings = compose.onNodeWithContentDescription("Settings").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(search.left >= root.left && settings.right <= root.right)
        capture("narrow")
    }

    private fun capture(name: String) {
        val directory = File("build/outputs/home-header-entrance").apply { mkdirs() }
        compose.onRoot().captureRoboImage(
            File(directory, "$name.png").path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun HeaderFixture(
    visible: Boolean = true,
    name: String = "Nazmul",
    onSearch: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    var played by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalInspectionMode provides true) { PreviewContextConfigurationEffect() }
    MaterialTheme {
        Box(Modifier.fillMaxSize().background(Color(0xFFD4DCE1)).padding(24.dp)) {
            if (visible) HomeArtworkHeader(
                signedIn = true,
                displayName = name,
                supportingTexts = listOf(HomeHeaderDetail("Dubai · UAE", HomeHeaderDetailKind.Location)),
                ink = Color(0xFF1F1A2A),
                onDarkArtwork = false,
                entranceAlreadyPlayed = played,
                onEntranceStarted = { played = true },
                onProfileClick = {},
                onSearchClick = onSearch,
                onSettingsClick = onSettings,
            )
        }
    }
}
