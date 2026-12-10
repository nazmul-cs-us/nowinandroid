package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.ml.SalahPocketPlacement
import com.starception.submission.ml.SalahRecordingContext
import org.json.JSONObject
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
class SalahRecordingContextTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    @Before fun reset() { context.getSharedPreferences(SalahRecordingContext.PREFERENCES, 0).edit().clear().commit() }

    @Test fun unknownPlacementAndParticipantAreNotInventedForExistingUsers() {
        val snapshot = SalahRecordingContext.capture(context)
        assertEquals(SalahPocketPlacement.UNKNOWN, snapshot.pocket)
        assertNull(snapshot.participantCode)
        val row = JSONObject()
        snapshot.appendTo(row)
        assertEquals("unknown", row.getString("pocket_placement"))
        assertFalse(row.has("participant_id"))
    }

    @Test fun changingTheNextRecordingContextCannotRelabelAnAlreadyCapturedSession() {
        SalahRecordingContext.selectPocket(context, SalahPocketPlacement.FRONT_TROUSER)
        SalahRecordingContext.setParticipantCode(context, "P01")
        val recording = SalahRecordingContext.capture(context)
        SalahRecordingContext.selectPocket(context, SalahPocketPlacement.SHIRT_CHEST)
        SalahRecordingContext.setParticipantCode(context, "P02")
        val first = JSONObject().also(recording::appendTo)
        val next = JSONObject().also(SalahRecordingContext.capture(context)::appendTo)
        assertEquals("front_trouser", first.getString("pocket_placement"))
        assertEquals("P01", first.getString("participant_id"))
        assertEquals("shirt_chest", next.getString("pocket_placement"))
        assertEquals("P02", next.getString("participant_id"))
    }

    @Test fun datasetSetupSavesBothPlacementsAndTheAnonymousCodeBeforeRecording() {
        compose.setContent { MaterialTheme { SalahRecordingContextCard() } }
        compose.onNodeWithTag("salah-recording-participant").assertDoesNotExist()
        compose.onNodeWithText("Recording details").performClick()
        compose.onNodeWithTag("salah-recording-pocket").performClick()
        compose.onNodeWithText("Front trouser pocket").performClick()
        compose.waitForIdle()
        assertEquals(SalahPocketPlacement.FRONT_TROUSER, SalahRecordingContext.capture(context).pocket)
        compose.onNodeWithTag("salah-recording-pocket").performClick()
        compose.onNodeWithText("Shirt / chest pocket").performClick()
        compose.onNodeWithTag("salah-recording-participant").performTextInput("P01")
        compose.waitForIdle()
        assertEquals(SalahPocketPlacement.SHIRT_CHEST, SalahRecordingContext.capture(context).pocket)
        assertEquals("P01", SalahRecordingContext.capture(context).participantCode)
    }

    @Test fun recordingLocksTheContextControlsAndInvalidCodesCannotReplaceSavedMetadata() {
        SalahRecordingContext.setParticipantCode(context, "P01")
        compose.setContent { MaterialTheme { SalahRecordingContextCard(enabled = false) } }
        compose.onNodeWithText("Recording details").performClick()
        compose.onNodeWithTag("salah-recording-pocket").assertIsNotEnabled()
        compose.onNodeWithTag("salah-recording-participant").assertIsNotEnabled()
        assertThrows(IllegalArgumentException::class.java) { SalahRecordingContext.setParticipantCode(context, "not a code") }
        assertEquals("P01", SalahRecordingContext.capture(context).participantCode)
    }

    @Test fun collapsingTheDetailsPreservesTheSelectedPocketAndParticipant() {
        SalahRecordingContext.selectPocket(context, SalahPocketPlacement.SHIRT_CHEST)
        SalahRecordingContext.setParticipantCode(context, "P01")
        compose.setContent { MaterialTheme { SalahRecordingContextCard() } }
        compose.onNodeWithText("Shirt / chest pocket · P01").assertIsDisplayed()
        compose.onNodeWithText("Recording details").performClick()
        compose.onNodeWithTag("salah-recording-participant").assertTextContains("P01")
        compose.onNodeWithText("Recording details").performClick()
        compose.onNodeWithTag("salah-recording-participant").assertDoesNotExist()
        assertEquals("P01", SalahRecordingContext.capture(context).participantCode)
        assertEquals(SalahPocketPlacement.SHIRT_CHEST, SalahRecordingContext.capture(context).pocket)
    }
}
