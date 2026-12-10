package com.starception.submission.settings.components

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.feature.quran.ReciterSelectionStore
import org.junit.Assert.assertFalse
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
class MatchedAudioDismissalTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun reset() {
        context.getSharedPreferences("quran_reciter", 0).edit().clear().commit()
        context.getSharedPreferences("quran_prefs", 0).edit().clear().commit()
    }

    @Test fun ayahSyncedModeShowsADismissActionAndTappingDefaultReturnsToStandardAudio() {
        // The user opted into the matched full-surah source at some point.
        ReciterSelectionStore(context).selectMatchedAudio()
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                ReciterStorageSection(initiallyExpanded = true, manageDownloads = false, surahNumber = 1)
            }
        }
        // The picker must say which mode is active and how to leave it.
        compose.onNodeWithText("Ayah-synced recitation · tap for standard audio").assertIsDisplayed()
        compose.onNodeWithText("Standard audio · no ayah highlighting").assertDoesNotExist()
        // The default row shares the reciter's name; tap it to dismiss.
        compose.onNodeWithText("Mishary Rashid Al-Alafasy").performClick()
        compose.waitForIdle()
        val selection = ReciterSelectionStore(context).current()
        assertFalse(selection.matchedAudio)
        compose.onNodeWithText("Standard audio · no ayah highlighting").assertIsDisplayed()
    }

    @Test fun standardModeRowDoesNotClaimAyahSyncIsActive() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                ReciterStorageSection(initiallyExpanded = true, manageDownloads = false, surahNumber = 1)
            }
        }
        compose.onNodeWithText("Standard audio · no ayah highlighting").assertIsDisplayed()
        compose.onNodeWithText("Ayah-synced recitation · tap for standard audio").assertDoesNotExist()
        assertTrue(ReciterSelectionStore(context).current().matchedAudio.not())
    }
}
