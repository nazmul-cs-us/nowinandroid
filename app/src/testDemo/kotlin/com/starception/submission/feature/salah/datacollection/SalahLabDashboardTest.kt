package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SalahLabDashboardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun settingsEntryNavigatesDirectlyWithNoIntermediateButton() {
        var opens = 0
        compose.setContent { MaterialTheme { SalahTrainingEntry { opens++ } } }
        compose.onNodeWithText("Open Training Lab").assertDoesNotExist()
        compose.onNodeWithText("Salah Training").performClick()
        assertEquals(1, opens)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun fullPrayerSetupIsOneActionAndDoesNotStartRecording() {
        var setups = 0
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                SalahTrainingPage(SalahTrainingTab.RECORD, {}, isLandscape = false) {
                    item { LivePrayerRecordingCard { setups++ } }
                }
            }
        }
        compose.onNodeWithText("Record a full prayer").assertIsDisplayed()
        compose.onNodeWithText("Set up recording").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, setups) }
    }

    @Test fun reviewActionOpensLibraryAndKeepsSimulationsOutOfRealCounts() {
        val state = SalahDataCollectionUiState(dataFiles = listOf(
            DataFileInfo("real.jsonl", 1, 1, totalSamples = 100),
            DataFileInfo("pending.jsonl", 1, 1, totalSamples = 50, isPendingReview = true),
            DataFileInfo("empty.jsonl", 0, 1),
        ))
        val tab = mutableStateOf(SalahTrainingTab.RECORD)
        compose.setContent { MaterialTheme {
            SalahTrainingPage(tab.value, { tab.value = it }, isLandscape = false) {
                if (tab.value == SalahTrainingTab.RECORD) item {
                    SalahLabOverview(state, 12) { tab.value = SalahTrainingTab.LIBRARY }
                } else item { androidx.compose.material3.Text("Real and simulated library") }
            }
        } }
        compose.onNode(hasText("2") and hasAnyAncestor(hasTestTag("lab-metric-Real recordings"))).assertIsDisplayed()
        compose.onNode(hasText("1") and hasAnyAncestor(hasTestTag("lab-metric-Needs review"))).assertIsDisplayed()
        compose.onNode(hasText("12") and hasAnyAncestor(hasTestTag("lab-metric-Simulations"))).assertIsDisplayed()
        compose.onNodeWithText("Review recordings").performScrollTo().performClick()
        compose.onNodeWithText("Library").assertIsSelected()
        compose.onNodeWithText("Real and simulated library").assertIsDisplayed()
    }

    @Test fun emptyStateDoesNotCountSimulationsAsRealEvidence() {
        compose.setContent { MaterialTheme { SalahLabOverview(SalahDataCollectionUiState(), 12) {} } }
        compose.onNodeWithText("Start with a complete prayer recording. Simulations do not replace real-world evidence.").assertIsDisplayed()
        compose.onNode(hasText("0") and hasAnyAncestor(hasTestTag("lab-metric-Real recordings"))).assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w852dp-h393dp-land")
    fun largeTextLandscapeKeepsMetricsAndActionReachable() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.7f)) {
                MaterialTheme {
                    SalahTrainingPage(SalahTrainingTab.RECORD, {}, isLandscape = true) {
                        item { SalahLabOverview(SalahDataCollectionUiState(), 12) {} }
                    }
                }
            }
        }
        compose.onNodeWithText("Simulations").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Explore library").performScrollTo().assertIsDisplayed()
    }
}
