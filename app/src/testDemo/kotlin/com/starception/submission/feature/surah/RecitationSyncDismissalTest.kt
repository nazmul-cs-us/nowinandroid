package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
}
