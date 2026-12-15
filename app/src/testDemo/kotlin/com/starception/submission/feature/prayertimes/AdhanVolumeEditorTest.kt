package com.starception.submission.feature.prayertimes

import android.app.Application
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.prayer.model.PrayerNotificationPreferences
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
class AdhanVolumeEditorTest {
    @get:Rule val compose = createComposeRule()
    private val prefs = PrayerNotificationPreferences(adhanVolume = 5, fajrAdhanVolume = 15, dhuhrAdhanVolume = 65)
    @Before fun setup() { AdhanVolumeCapture.endSession() }

    @Test fun opensWithTheSelectedPrayerValueAndOnlySavesAfterExplicitSave() {
        var calls = 0
        var saved: Int? = -1
        compose.setContent { MaterialTheme { AdhanVolumeEditorDialog("Fajr", prefs,
            onDismiss = {}, onSave = { saved = it; calls++ }) } }
        compose.onNodeWithText("Fajr adhan volume").assertIsDisplayed()
        compose.onNodeWithText("15%").assertIsDisplayed()
        compose.onNodeWithTag("adhan-volume-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(73f) }
        assertEquals(0, calls)
        compose.onNodeWithTag("adhan-volume-save").performClick()
        assertEquals(1, calls)
        assertEquals(73, saved)
        assertEquals(65, prefs.dhuhrAdhanVolume)
    }

    @Test fun cancellingDoesNotSaveAndOpeningAnotherPrayerDoesNotReuseThePreviousDraft() {
        var prayer by mutableStateOf("Fajr")
        var saved = false
        var dismissed = false
        compose.setContent { MaterialTheme { AdhanVolumeEditorDialog(prayer, prefs,
            onDismiss = { dismissed = true }, onSave = { saved = true }) } }
        compose.onNodeWithTag("adhan-volume-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(42f) }
        compose.runOnIdle { prayer = "Dhuhr" }
        compose.onNodeWithText("65%").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(dismissed)
        assertFalse(saved)
    }

    @Test fun useDefaultPreservesNullRatherThanWritingTheMasterIntoEveryPrayer() {
        var saved: Int? = -1
        compose.setContent { MaterialTheme { AdhanVolumeEditorDialog("Fajr", prefs,
            onDismiss = {}, onSave = { saved = it }) } }
        compose.onNodeWithTag("adhan-volume-default").performClick()
        compose.onNodeWithTag("adhan-volume-save").performClick()
        assertNull(saved)
    }

    @Test fun unrelatedSystemVolumeBroadcastsCannotPersistAnArmedPrayerValue() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val stored = context.getSharedPreferences("prayer_settings", 0)
        stored.edit().putString("notification_preferences_json", "original").commit()
        AdhanVolumeCapture.beginSession("Fajr")
        context.sendBroadcast(Intent("android.media.VOLUME_CHANGED_ACTION")
            .putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", android.media.AudioManager.STREAM_MUSIC)
            .putExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", 100))
        context.sendBroadcast(Intent("android.media.VOLUME_CHANGED_ACTION")
            .putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", android.media.AudioManager.STREAM_ALARM)
            .putExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", 0))
        assertEquals("original", stored.getString("notification_preferences_json", null))
        assertEquals("Fajr", AdhanVolumeCapture.prayer)
        AdhanVolumeCapture.endSession()
        assertNull(AdhanVolumeCapture.prayer)
    }

    @Test fun zeroIsSavedAsMutedWithoutChangingAnyEnableChoices() {
        var saved: Int? = -1
        val disabled = prefs.copy(fajrAdhanEnabled = false)
        compose.setContent { MaterialTheme { AdhanVolumeEditorDialog("Fajr", disabled,
            onDismiss = {}, onSave = { saved = it }) } }
        compose.onNodeWithTag("adhan-volume-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.onNodeWithText("Muted · 0%").assertIsDisplayed()
        compose.onNodeWithTag("adhan-volume-save").performClick()
        assertEquals(0, saved)
        assertFalse(disabled.fajrAdhanEnabled)
    }
}
