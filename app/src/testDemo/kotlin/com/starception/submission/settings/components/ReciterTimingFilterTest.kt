package com.starception.submission.settings.components

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.feature.quran.ReciterCatalog
import com.starception.submission.feature.quran.ReciterSelectionStore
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
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
class ReciterTimingFilterTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val rows = listOf(
        ReciterCatalog.Reciter("7-1", "Research voice", "https://example.org/audio/", (1..114).toSet(), "Hafs"),
        ReciterCatalog.Reciter("qdc-7", "Research voice", "https://example.org/timed/", (1..114).toSet(), "Hafs"),
    )
    private val coverage = mapOf(7 to ((1..114).toSet() - setOf(14, 60, 82)))

    @Before fun resetIsolatedPreferences() {
        context.getSharedPreferences("quran_reciter", 0).edit().clear().commit()
        context.getSharedPreferences("deenly_app_guide", 0).edit().putBoolean("tips_enabled", false).commit()
        ReciterSelectionStore(context).select(rows.first())
    }

    @Test fun filteringRevealsTimedVariantWithoutSelectingOrStartingPlayback() {
        var selections = 0
        var previews = 0
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                ReciterBrowser(false, 1, { selections++ }, { previews++ },
                    loadReciters = { _, _ -> rows }, loadTimingCoverage = { coverage })
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Research voice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("reciter-list").performScrollToNode(hasText("Research voice"))
        compose.onNodeWithText("Audio only · no ayah highlighting").assertIsDisplayed()
        compose.onNodeWithTag("reciter-list").performScrollToNode(hasTestTag("ayah-sync-filter"))
        compose.onNodeWithTag("ayah-sync-filter").performClick().assertIsSelected()
        compose.onNodeWithTag("reciter-list").performScrollToNode(hasText("Research voice"))
        compose.onNodeWithText("Ayah-synced for this Surah · 111/114 supported").assertIsDisplayed()
        compose.onNodeWithText("Audio only · no ayah highlighting").assertDoesNotExist()
        assertEquals("7-1", ReciterSelectionStore(context).current().id)
        assertEquals(0, selections)
        assertEquals(0, previews)
        compose.onNodeWithTag("reciter-list").performScrollToNode(hasTestTag("ayah-sync-filter"))
        compose.onNodeWithTag("ayah-sync-filter").performClick().assertIsNotSelected()
        compose.onNodeWithTag("reciter-list").performScrollToNode(hasText("Research voice"))
        compose.onNodeWithText("Audio only · no ayah highlighting").assertIsDisplayed()
        assertEquals("7-1", ReciterSelectionStore(context).current().id)
    }

    @Test fun withheldCurrentSurahHasNoFalseSyncedMatch() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                ReciterBrowser(false, 14, {}, {}, loadReciters = { _, _ -> rows }, loadTimingCoverage = { coverage })
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Research voice").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ayah-sync-filter").performClick()
        compose.onNodeWithText("No matching reciters").assertIsDisplayed()
        compose.onNodeWithText("Clear filters").performClick()
        compose.onNodeWithTag("reciter-list").performScrollToNode(hasText("Research voice"))
        compose.onNodeWithText("Research voice").assertIsDisplayed()
        assertEquals("7-1", ReciterSelectionStore(context).current().id)
    }
}
