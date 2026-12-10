package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import com.starception.submission.ml.SalahTestOptions
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SalahTrainingLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tabsSeparateRecordingLibraryAndTestingWithoutMixingTheirContents() {
        val selected = mutableStateOf(SalahTrainingTab.RECORD)
        compose.setContent { MaterialTheme {
            SalahTrainingPage(selected.value, onSelect = { selected.value = it }, isLandscape = false) {
                item("${selected.value}-content") { Text("${selected.value.label} content") }
            }
        } }
        compose.onNodeWithText("Record content").assertIsDisplayed()
        compose.onNodeWithText("Testing content").assertDoesNotExist()
        compose.onNodeWithText("Testing").performClick().assertIsSelected()
        compose.onNodeWithText("Testing content").assertIsDisplayed()
        compose.onNodeWithText("Record content").assertDoesNotExist()
        compose.onNodeWithText("Library").performClick().assertIsSelected()
        compose.onNodeWithText("Library content").assertIsDisplayed()
    }

    @Test fun scrollViewportClearsTheFloatingNavigationInsteadOfJustPaddingTheLastItem() {
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize().testTag("page")) {
                SalahTrainingPage(SalahTrainingTab.RECORD, onSelect = {}, isLandscape = false) {
                    items(20) { Text("Recording $it", Modifier.height(80.dp)) }
                }
            }
        } }
        val page = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val viewport = compose.onNodeWithTag("salah-training-content").fetchSemanticsNode().boundsInRoot
        val requiredClearance = with(compose.density) { 92.dp.toPx() }
        assertTrue("Every scroll position must clear floating navigation",
            viewport.bottom <= page.bottom - requiredClearance + 1f)
        compose.onNodeWithTag("salah-training-content").performScrollToIndex(19)
        compose.onNodeWithText("Recording 19").assertIsDisplayed()
    }

    @Test fun eachTabRestoresItsOwnScrollPosition() {
        val selected = mutableStateOf(SalahTrainingTab.RECORD)
        compose.setContent { MaterialTheme {
            SalahTrainingPage(selected.value, onSelect = { selected.value = it }, isLandscape = false) {
                items(30, key = { "${selected.value}-$it" }) { Text("${selected.value.label} $it", Modifier.height(80.dp)) }
            }
        } }
        compose.onNodeWithTag("salah-training-content").performScrollToIndex(15)
        compose.onNodeWithText("Record 15").assertIsDisplayed()
        compose.onNodeWithText("Testing").performClick()
        compose.onNodeWithText("Testing 0").assertIsDisplayed()
        compose.onNodeWithText("Record").performClick()
        compose.onNodeWithText("Record 15").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w852dp-h393dp-land")
    fun landscapeDoesNotReserveSpaceForThePortraitNavigationPill() {
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize().testTag("page")) {
                SalahTrainingPage(SalahTrainingTab.RECORD, onSelect = {}, isLandscape = true) {
                    item { Text("Landscape capture") }
                }
            }
        } }
        val page = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val viewport = compose.onNodeWithTag("salah-training-content").fetchSemanticsNode().boundsInRoot
        assertTrue("The shell already reserves side-navigation space", viewport.bottom >= page.bottom - 1f)
        compose.onNodeWithText("Landscape capture").assertIsDisplayed()
    }

    @Test fun largeTextKeepsTheStopActionScrollableAndAboveFloatingNavigation() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.7f)) {
                MaterialTheme {
                    SalahTrainingPage(SalahTrainingTab.TESTING, onSelect = {}, isLandscape = false) {
                        item {
                            SalahExperimentControls(SalahTestOptions(true, true, true), hasDndAccess = true,
                                onDetection = {}, onDnd = {}, onAnnouncements = {},
                                onAnnouncementMode = {}, onGrantDnd = {}, onStop = {})
                        }
                    }
                }
            }
        }
        val stop = compose.onNodeWithText("Stop all prayer testing").performScrollTo().assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val viewport = compose.onNodeWithTag("salah-training-content").fetchSemanticsNode().boundsInRoot
        assertTrue(stop.bottom <= viewport.bottom)
        assertTrue(stop.left >= viewport.left && stop.right <= viewport.right)
    }
}
