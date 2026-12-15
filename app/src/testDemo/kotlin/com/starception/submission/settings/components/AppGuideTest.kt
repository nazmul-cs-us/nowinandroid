package com.starception.submission.settings.components

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w390dp-h844dp-mdpi", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppGuideTest {
    @get:Rule val compose = createComposeRule()
    private class Store : AppGuideStore {
        val visits = mutableSetOf<GuideSection>()
        val seenTips = mutableSetOf<GuideSection>()
        var tips = true
        override fun visited(section: GuideSection) = section in visits
        override fun visit(section: GuideSection) { visits += section }
        override fun tipSeen(section: GuideSection) = section in seenTips
        override fun markTipSeen(section: GuideSection) { seenTips += section }
        override fun resetTips() { seenTips.clear() }
        override fun tipsEnabled() = tips
        override fun setTipsEnabled(enabled: Boolean) { tips = enabled }
    }
    @Before fun clearPersistedVisits() {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("deenly_app_guide", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }
    private fun settle() {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }
    private fun waitForTip() {
        settle()
        compose.waitUntil(3_000) { compose.onAllNodesWithTag("appGuideTip").fetchSemanticsNodes().isNotEmpty() }
    }
    @Composable private fun HomeControls() {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Welcome to Deenly", style = MaterialTheme.typography.headlineMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Button({}, Modifier.appGuideAnchor(GuideSection.HOME)) { Text("Search") }
                Button({}, Modifier.appGuideAnchor(GuideSection.SETTINGS)) { Text("Settings") }
            }
            Button({}, Modifier.appGuideAnchor(GuideSection.PRAYER_SCHEDULE)) { Text("Tune schedule") }
            Text("Your prayers and readings, together.")
        }
    }
    private fun capture(name: String) {
        val output = File("build/outputs/app-guide").apply { mkdirs() }
        compose.onRoot().captureRoboImage(File(output, "$name.png").path,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun nextBackAndDoneAcknowledgeEachStep() {
        val store = Store()
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            HomeControls()
            AppGuideHost(GuideSection.HOME, store = store)
        } } }
        waitForTip()
        assertTrue(store.seenTips.isEmpty())
        compose.onNodeWithText("1 of 3").assertIsDisplayed()
        val firstCard = compose.onNodeWithTag("appGuideTip").fetchSemanticsNode().boundsInRoot
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(firstCard.left >= screen.left + 16 && firstCard.right <= screen.right - 16)
        capture("home-light")
        compose.onNodeWithTag("appGuideNext").performClick()
        compose.onNodeWithText("2 of 3").assertIsDisplayed()
        assertEquals(setOf(GuideSection.HOME), store.seenTips)
        compose.onNodeWithTag("appGuideBack").performClick()
        compose.onNodeWithText("1 of 3").assertIsDisplayed()
        compose.onNodeWithTag("appGuideNext").performClick()
        compose.onNodeWithTag("appGuideNext").performClick()
        compose.onNodeWithText("3 of 3").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithTag("appGuideNext").performClick()
        settle()
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
        assertEquals(setOf(GuideSection.HOME, GuideSection.SETTINGS, GuideSection.PRAYER_SCHEDULE), store.seenTips)
    }

    @Test fun existingAndroidGlassKeepsWalkthroughControlsAndContentUsable() {
        val store = Store()
        compose.setContent { MaterialTheme {
            com.starception.submission.ui.AppGuideGlassLayer(Modifier.fillMaxSize(), guide = {
                AppGuideHost(GuideSection.HOME, store = store)
            }) { HomeControls() }
        } }
        waitForTip()
        compose.onNodeWithText("1 of 3").assertIsDisplayed()
        compose.onNodeWithTag("appGuideNext").assertIsDisplayed().performClick()
        compose.onNodeWithTag("appGuideBack").assertIsDisplayed()
        compose.onNodeWithTag("appGuideTipDismiss").assertIsDisplayed()
        capture("android-glass-user-guide")
        compose.onNodeWithTag("appGuideTipDismiss").performClick()
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
    }

    @Test fun glassRendererOwnsTheWholeFloatingPlateRatherThanOnlyTwoOpaqueInsets() {
        val shapes = mutableListOf<androidx.compose.ui.graphics.Shape>()
        val renderer = object : AppGuideGlassRenderer {
            @Composable override fun Panel(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape,
                content: @Composable () -> Unit) {
                shapes += shape
                Surface(modifier, shape = shape, color = androidx.compose.ui.graphics.Color.Transparent, content = content)
            }
        }
        val store = Store()
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalAppGuideGlassRenderer provides renderer) {
            Box(Modifier.fillMaxSize()) { HomeControls(); AppGuideHost(GuideSection.HOME, store = store) }
        } } }
        waitForTip()
        assertTrue(shapes.isNotEmpty())
        assertTrue(shapes.all { it == androidx.compose.foundation.shape.RoundedCornerShape(24.dp) })
        compose.onNodeWithText(GuideSection.HOME.tip).assertIsDisplayed()
        compose.onNodeWithTag("appGuideNext").assertIsDisplayed()
        assertTrue(store.seenTips.isEmpty())
    }

    @Test fun singleStepKeepsQuietDismissalAndAnAccessiblePillAction() {
        val store = Store()
        compose.setContent { MaterialTheme {
            com.starception.submission.ui.AppGuideGlassLayer(Modifier.fillMaxSize(), guide = {
                AppGuideHost(GuideSection.SEARCH, store = store)
            }) {
                Column(Modifier.fillMaxSize().padding(24.dp)) {
                    Text("Deenly", style = MaterialTheme.typography.headlineMedium)
                    Button({}, Modifier.appGuideAnchor(GuideSection.SEARCH)) { Text("Search") }
                }
            }
        } }
        waitForTip()
        compose.onNodeWithText("Close").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertTrue(compose.onNodeWithTag("appGuideNext").fetchSemanticsNode().boundsInRoot.height >= 48f)
        capture("android-glass-refined-single-step")
        compose.onNodeWithTag("appGuideTipDismiss").performClick()
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
    }

    @Test fun spotlightPassesRealTouchesAndBlocksOtherControls() {
        val store = Store()
        var targetTaps = 0
        var otherTaps = 0
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            Button({ targetTaps++ }, Modifier.align(Alignment.TopCenter).appGuideAnchor(GuideSection.SEARCH)) {
                Text("Find reading")
            }
            Button({ otherTaps++ }, Modifier.align(Alignment.BottomCenter)) { Text("Other control") }
            AppGuideHost(GuideSection.SEARCH, store = store)
        } } }
        waitForTip()
        compose.onNodeWithText("Other control").performTouchInput { click() }
        assertEquals(0, otherTaps)
        compose.onNodeWithText("Find reading").performTouchInput { click() }
        assertEquals(1, targetTaps)
        assertTrue(store.tipSeen(GuideSection.SEARCH))
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
    }

    @Test fun skipDismissesRemainingHomeSteps() {
        val store = Store()
        var generation by mutableIntStateOf(0)
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            HomeControls()
            key(generation) { AppGuideHost(GuideSection.HOME, store = store) }
        } } }
        waitForTip()
        compose.onNodeWithTag("appGuideTipDismiss").performClick()
        compose.runOnIdle { generation++ }
        settle()
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
        assertEquals(3, store.seenTips.size)
    }

    @Test fun recreationAndTemporaryOverlayDoNotConsumeUnreadStep() {
        val store = Store()
        var generation by mutableIntStateOf(0)
        var enabled by mutableStateOf(true)
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            Button({}, Modifier.appGuideAnchor(GuideSection.SEARCH)) { Text("Search") }
            key(generation) { AppGuideHost(GuideSection.SEARCH, enabled = enabled, store = store) }
        } } }
        waitForTip()
        compose.runOnIdle { enabled = false }
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
        assertTrue(store.seenTips.isEmpty())
        compose.runOnIdle { enabled = true; generation++ }
        waitForTip()
        assertTrue(store.seenTips.isEmpty())
    }

    @Test fun waitsForVisibleControlAndRecoversWhenItDisappears() {
        val store = Store()
        var showControl by mutableStateOf(false)
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            if (showControl) Button({}, Modifier.appGuideAnchor(GuideSection.SEARCH)) { Text("Search") }
            AppGuideHost(GuideSection.SEARCH, store = store)
        } } }
        settle()
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
        compose.runOnIdle { showControl = true }
        waitForTip()
        compose.runOnIdle { showControl = false }
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
        assertFalse(store.tipSeen(GuideSection.SEARCH))
        compose.runOnIdle { showControl = true }
        waitForTip()
    }

    @Test fun existingOptOutStillPreventsTips() {
        val store = Store().apply { tips = false }
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            Box(Modifier.size(48.dp).appGuideAnchor(GuideSection.SEARCH))
            AppGuideHost(GuideSection.SEARCH, store = store)
        } } }
        settle()
        compose.onNodeWithTag("appGuideTip").assertDoesNotExist()
        assertTrue(store.visited(GuideSection.SEARCH))
    }

    @Test fun inactiveScreensAreNotCountedAsVisits() {
        val store = Store()
        var enabled by mutableStateOf(false)
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            Box(Modifier.size(48.dp).appGuideAnchor(GuideSection.HOME))
            AppGuideHost(GuideSection.HOME, enabled, store)
        } } }
        compose.waitForIdle()
        assertTrue(store.visits.isEmpty())
        compose.runOnIdle { enabled = true }
        waitForTip()
        assertEquals(setOf(GuideSection.HOME), store.visits)
    }

    @Test fun nestedSectionsNeverStackMultipleTips() {
        val store = Store()
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            Box(Modifier.size(48.dp).appGuideAnchor(GuideSection.SETTINGS))
            Box(Modifier.size(48.dp).appGuideAnchor(GuideSection.RECITERS))
            AppGuideHost(GuideSection.SETTINGS, store = store)
            AppGuideHost(GuideSection.RECITERS, store = store)
        } } }
        waitForTip()
        compose.onAllNodesWithTag("appGuideTip").assertCountEquals(1)
        assertEquals(setOf(GuideSection.SETTINGS, GuideSection.RECITERS), store.visits)
    }

    @Test fun oldSeenFlagsDoNotConsumeTheRedesignedGuide() {
        val preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("deenly_app_guide", Context.MODE_PRIVATE)
        preferences.edit().putBoolean("tip_seen_HOME_SEARCH", true).commit()
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            HomeControls()
            AppGuideHost(GuideSection.HOME)
        } } }
        waitForTip()
        assertFalse(preferences.getBoolean("walkthrough_v2_seen_HOME_SEARCH", false))
        compose.onNodeWithTag("appGuideNext").performClick()
        assertTrue(preferences.getBoolean("walkthrough_v2_seen_HOME_SEARCH", false))
    }

    @Test fun settingsReplayClearsSeenProgressAndPreservesVisits() {
        val store = Store().apply { visits += GuideSection.FAMILY; seenTips += GuideSection.entries; tips = false }
        var showSettings by mutableStateOf(true)
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            if (showSettings) AppGuideSettings(onShowWalkthrough = { showSettings = false }, store = store)
            else {
                HomeControls()
                AppGuideHost(GuideSection.HOME, store = store)
            }
        } } }
        compose.onNodeWithTag("appGuideRestart").performClick()
        waitForTip()
        assertTrue(store.tips)
        assertTrue(store.seenTips.isEmpty())
        assertTrue(store.visited(GuideSection.FAMILY))
    }

    @Test fun readerGuidesBookmarkWhenTafsirControlIsUnavailable() {
        val store = Store()
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            Button({}, Modifier.appGuideAnchor(GuideSection.BOOKMARK)) { Text("Add bookmark") }
            AppGuideHost(GuideSection.READING, store = store)
        } } }
        waitForTip()
        compose.onNodeWithText(GuideSection.BOOKMARK.tip).assertIsDisplayed()
        assertFalse(store.tipSeen(GuideSection.BOOKMARK))
        compose.onNodeWithTag("appGuideNext").performClick()
        assertTrue(store.tipSeen(GuideSection.BOOKMARK))
        assertFalse(store.tipSeen(GuideSection.READING))
    }

    @Test fun bottomControlHasCoachAboveItInDarkMode() {
        val store = Store()
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize()) {
            Button({}, Modifier.align(Alignment.BottomCenter).appGuideAnchor(GuideSection.FAMILY)) { Text("Invite member") }
            AppGuideHost(GuideSection.FAMILY, store = store)
        } } }
        waitForTip()
        val control = compose.onNodeWithText("Invite member").fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("appGuideTip").fetchSemanticsNode().boundsInRoot
        assertTrue(card.bottom <= control.top)
        capture("family-dark")
    }

    @Test @Config(qualifiers = "w844dp-h390dp-mdpi")
    fun landscapeAndLargeTextKeepCoachAndActionsVisible() {
        val store = Store()
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
            Box(Modifier.fillMaxSize()) {
                Button({}, Modifier.align(Alignment.CenterStart).appGuideAnchor(GuideSection.SEARCH)) { Text("Find reading") }
                AppGuideHost(GuideSection.SEARCH, store = store)
            }
        } } }
        waitForTip()
        compose.onNodeWithTag("appGuideNext").assertIsDisplayed()
        compose.onNodeWithTag("appGuideTipDismiss").assertIsDisplayed()
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("appGuideTip").fetchSemanticsNode().boundsInRoot
        val target = compose.onNodeWithText("Find reading").fetchSemanticsNode().boundsInRoot
        assertTrue(root.contains(card.topLeft) && root.contains(card.bottomRight))
        assertFalse(card.overlaps(target))
        capture("landscape-large-text")
    }

    @Test fun tappingTargetBeforeNavigationStillRecordsLearning() {
        val store = Store()
        var open by mutableStateOf(false)
        compose.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            if (!open) {
                Button({ open = true }, Modifier.appGuideAnchor(GuideSection.SEARCH)) { Text("Open search") }
                AppGuideHost(GuideSection.SEARCH, store = store)
            } else Text("Search opened")
        } } }
        waitForTip()
        compose.onNodeWithText("Open search").performTouchInput { click() }
        compose.onNodeWithText("Search opened").assertIsDisplayed()
        assertTrue(store.tipSeen(GuideSection.SEARCH))
    }

    @Test @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun smallPhoneAndLargeTextKeepGuideActionsUsable() {
        val store = Store()
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
            Box(Modifier.fillMaxSize()) {
                Button({}, Modifier.align(Alignment.BottomCenter).appGuideAnchor(GuideSection.FAMILY)) { Text("Invite") }
                AppGuideHost(GuideSection.FAMILY, store = store)
            }
        } } }
        waitForTip()
        compose.onNodeWithTag("appGuideNext").assertIsDisplayed()
        compose.onNodeWithTag("appGuideTipDismiss").assertIsDisplayed()
        capture("small-phone-large-text")
    }

}
