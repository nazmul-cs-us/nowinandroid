package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.starception.submission.core.qurandatabase.QuranVerseWords
import com.starception.submission.core.qurandatabase.QuranWordMeaning
import com.starception.submission.core.designsystem.theme.QuranFonts
import com.starception.submission.feature.quran.MatchedAudioDownloadState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecitationSyncUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unsupportedAudioOffersAnExplicitSwitchWithoutAutomaticallyChangingTheRecording() {
        var requests = 0
        compose.setContent { MaterialTheme {
            RecitationSyncStatus("This recording doesn't match the available ayah timings.",
                MatchedAudioDownloadState(), { requests++ }, {})
        } }
        assertEquals(0, requests)
        compose.onNodeWithText("Ayah-synced Mishary audio").assertIsDisplayed()
        compose.onNodeWithText("Download").assertIsDisplayed().performClick()
        assertEquals(1, requests)
    }

    @Test fun aDownloadShowsProgressAndCancelRatherThanAnotherSwitchButton() {
        var cancels = 0
        compose.setContent { MaterialTheme {
            RecitationSyncStatus(null, MatchedAudioDownloadState(3, downloading = true, progress = .42f),
                { fail("Must not switch again during a download") }, { cancels++ })
        } }
        compose.onNodeWithText("Downloading").assertIsDisplayed()
        compose.onNodeWithText("42%").assertIsDisplayed()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Cancel download").performClick()
        assertEquals(1, cancels)
    }

    @Test fun supportedPlaybackDoesNotCoverTheReaderWithAnUnnecessaryStatusCard() {
        compose.setContent { MaterialTheme { RecitationSyncStatus(null, MatchedAudioDownloadState(), {}, {}) } }
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Cancel download").assertDoesNotExist()
    }

    @Test fun failedMatchedAudioUsesTheStandardRetryActionWithoutSilentlyRestarting() {
        var retries = 0
        compose.setContent { MaterialTheme {
            RecitationSyncStatus(null, MatchedAudioDownloadState(2, error = "Connection lost"), { retries++ }, {})
        } }
        assertEquals(0, retries)
        compose.onNodeWithText("Connection lost").assertIsDisplayed()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
        assertEquals(1, retries)
    }

    @Test fun theSharedMissingAssetCardRetainsSizeMobileDataWarningAndDownloadAction() {
        var downloads = 0
        compose.setContent { MaterialTheme { Box(
            Modifier.padding(horizontal = 24.dp).width(280.dp).testTag("download-column"),
        ) {
            com.starception.submission.download.MissingContentCard(
                resourceName = "Arabic tafsir", description = "Read offline",
                downloadState = com.starception.submission.download.DownloadCardState.Idle,
                onDownload = { downloads++ }, categorySize = 1024L * 1024,
                onCellularData = true, compact = true)
        } } }
        val column = compose.onNodeWithTag("download-column").getUnclippedBoundsInRoot()
        val description = compose.onNodeWithText("Read offline").getUnclippedBoundsInRoot()
        assertEquals((column.left + 16.dp).value, description.left.value, 1f)
        compose.onNodeWithText("You're on mobile data — this download will use your data plan.").assertIsDisplayed()
        compose.onNodeWithText("Download (1.0 MB)").assertIsDisplayed().performClick()
        assertEquals(1, downloads)
    }

    private val verse = QuranVerseWords(1, 1, "english", listOf(
        QuranWordMeaning(1, "بِسْمِ", "In the name", null),
        QuranWordMeaning(2, "ٱللَّهِ", "of Allah", null),
        QuranWordMeaning(3, "ٱلرَّحْمَٰنِ", "the Most Gracious", null)))

    @Test fun wordCardsHaveEqualWidthsAndRowHeightsAndUseTheSelectedArabicFont() {
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) {
            WordByWordGrid(verse, TextStyle(fontFamily = QuranFonts.NoorEHidayat))
        } } }
        val cards = (1..3).map { compose.onNodeWithTag("word-$it").fetchSemanticsNode().boundsInRoot }
        assertTrue(cards[0].center.x > cards[1].center.x && cards[1].center.x > cards[2].center.x)
        cards.drop(1).forEach {
            assertEquals(cards[0].width, it.width, 1f)
            assertEquals(cards[0].height, it.height, 1f)
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("بِسْمِ", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(QuranFonts.NoorEHidayat, layouts.single().layoutInput.style.fontFamily)
    }

    @Test fun largeTextReducesTheNumberOfColumnsInsteadOfClippingMeanings() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                MaterialTheme { Box(Modifier.width(360.dp)) { WordByWordGrid(verse) } }
            }
        }
        val first = compose.onNodeWithTag("word-1").fetchSemanticsNode().boundsInRoot
        val third = compose.onNodeWithTag("word-3").fetchSemanticsNode().boundsInRoot
        assertTrue(third.top >= first.bottom)
        compose.onNodeWithText("the Most Gracious").assertIsDisplayed()
    }
}
