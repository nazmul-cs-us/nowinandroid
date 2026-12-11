package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.feature.quran.MatchedAudioDownloadState
import com.starception.submission.feature.quran.ReciterSelectionStore
import org.junit.Assert.assertTrue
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
class RecitationSyncDismissalTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun reset() {
        context.getSharedPreferences("quran_reciter", 0).edit().clear().commit()
    }

    @Test fun notNowDismissesTheOfferAndStaysDismissedAcrossAFreshComposition() {
        var entry by mutableIntStateOf(0)
        compose.setContent { MaterialTheme { key(entry) {
            RecitationSyncStatus("Ayah highlighting needs the matched recording",
                MatchedAudioDownloadState(), onEnable = {}, onCancel = {})
        } } }
        compose.onNodeWithText("Ayah-synced Mishary audio").assertIsDisplayed()
        compose.onNodeWithText("Not now").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ayah-synced Mishary audio")
            .assertDoesNotExist()
        // A fresh composition (next screen entry) stays quiet.
        compose.runOnIdle { entry++ }
        compose.waitForIdle()
        compose.onNodeWithText("Ayah-synced Mishary audio").assertDoesNotExist()
        assertTrue(context.getSharedPreferences("quran_reciter", 0)
            .getBoolean(MATCHED_AUDIO_PROMO_DISMISSED, false))
    }

    @Test fun anActiveDownloadCannotBeHiddenAndKeepsNoSecondAction() {
        compose.setContent { MaterialTheme {
            RecitationSyncStatus(null, MatchedAudioDownloadState(downloading = true, progress = 0.4f),
                onEnable = {}, onCancel = {})
        } }
        compose.onNodeWithText("Ayah-synced Mishary audio").assertIsDisplayed()
        compose.onNodeWithText("Not now").assertDoesNotExist()
        // Even a prior "Not now" must not hide a transfer the user restarted;
        // write the flag through the real preference after composition.
        context.getSharedPreferences("quran_reciter", 0).edit()
            .putBoolean(MATCHED_AUDIO_PROMO_DISMISSED, true).commit()
        compose.waitForIdle()
        compose.onNodeWithText("Ayah-synced Mishary audio").assertIsDisplayed()
    }

    @Test fun choosingMatchedAudioInThePickerRevivesTheOfferAfterAnEarlierNotNow() {
        context.getSharedPreferences("quran_reciter", 0).edit()
            .putBoolean(MATCHED_AUDIO_PROMO_DISMISSED, true).commit()
        var entry by mutableIntStateOf(0)
        compose.setContent { MaterialTheme { key(entry) {
            RecitationSyncStatus("Ayah highlighting needs the matched recording",
                MatchedAudioDownloadState(), onEnable = {}, onCancel = {})
        } } }
        compose.onNodeWithText("Ayah-synced Mishary audio").assertDoesNotExist()
        // Explicitly re-selecting the source clears the decline; a fresh
        // composition then shows the offer again with its way out visible.
        ReciterSelectionStore(context).selectMatchedAudio()
        compose.runOnIdle { entry++ }
        compose.waitForIdle()
        compose.onNodeWithText("Ayah-synced Mishary audio").assertIsDisplayed()
        compose.onNodeWithText("Not now").assertIsDisplayed()
    }

    @Test fun dismissalAlsoHidesOffersOnAlreadyComposedSurahPages() {
        compose.setContent { MaterialTheme { Column {
            repeat(2) {
                RecitationSyncStatus("Matched recording needed", MatchedAudioDownloadState(), {}, {})
            }
        } } }
        compose.onAllNodesWithText("Not now").assertCountEquals(2)[0].performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Ayah-synced Mishary audio").assertCountEquals(0)
    }

    @Test fun explicitlySelectingMatchedAudioUpdatesAnAlreadyOpenReader() {
        context.getSharedPreferences("quran_reciter", 0).edit()
            .putBoolean(MATCHED_AUDIO_PROMO_DISMISSED, true).commit()
        compose.setContent { MaterialTheme {
            RecitationSyncStatus("Matched recording needed", MatchedAudioDownloadState(), {}, {})
        } }
        compose.onNodeWithText("Not now").assertDoesNotExist()
        compose.runOnIdle { ReciterSelectionStore(context).selectMatchedAudio() }
        compose.waitForIdle()
        compose.onNodeWithText("Not now").assertIsDisplayed()
    }

    @Test fun bothActionsAreContainedInsideTheFloatingCard() = assertActionBounds()

    @Test fun normalTextUsesTwoEqualTouchSizedButtons() {
        compose.setContent { MaterialTheme {
            RecitationSyncStatus("Matched recording needed", MatchedAudioDownloadState(), {}, {})
        } }
        val dismiss = compose.onNodeWithText("Not now").assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        val download = compose.onNodeWithText("Download").assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(dismiss.width, download.width, 1f)
        org.junit.Assert.assertEquals(dismiss.height, download.height, 1f)
        org.junit.Assert.assertEquals(dismiss.top, download.top, 1f)
        assertTrue(dismiss.right < download.left)
    }

    @Test fun largeTextStacksFullWidthActionsWithDownloadFirst() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                MaterialTheme {
                    RecitationSyncStatus("Matched recording needed", MatchedAudioDownloadState(), {}, {})
                }
            }
        }
        val dismiss = compose.onNodeWithText("Not now").assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        val download = compose.onNodeWithText("Download").assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertEquals(dismiss.width, download.width, 1f)
        assertTrue(download.bottom < dismiss.top)
    }

    @Test
    @Config(qualifiers = "w280dp-h852dp", sdk = [35])
    fun largeTextWrapsActionsWithoutDrawingThemOnTheAyah() = assertActionBounds(fontScale = 1.8f)

    private fun assertActionBounds(fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme { Box(Modifier.fillMaxSize().testTag("reader")) {
                    Text("Ayah text beneath the prompt", modifier = Modifier.align(Alignment.BottomEnd))
                    RecitationSyncStatus("Matched recording needed", MatchedAudioDownloadState(), {}, {},
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
                } }
            }
        }
        val card = compose.onNodeWithTag("recitation-sync-card").fetchSemanticsNode().boundsInRoot
        val dismiss = compose.onNodeWithText("Not now").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val download = compose.onNodeWithText("Download").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val inset = with(compose.density) { 8.dp.toPx() }
        for (action in listOf(dismiss, download)) {
            assertTrue("Actions must stay horizontally inside the card", action.left >= card.left + inset &&
                action.right <= card.right - inset)
            assertTrue("Actions must stay above the card's bottom padding", action.top >= card.top + inset &&
                action.bottom <= card.bottom - inset)
        }
        assertTrue("The actions must not overlap", !dismiss.overlaps(download))
    }
}
