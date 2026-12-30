package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.ml.SalahExperimentalSettings
import com.starception.submission.ml.SalahModelStatus
import com.starception.submission.ml.SalahTestAnnouncementMode
import com.starception.submission.ml.SalahTestOptions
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
class SalahExperimentOptionsTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val status = SalahModelStatus(3, 2, true, 9, "experiment-v3", "sha", .42)
    @Before fun reset() { context.getSharedPreferences(SalahExperimentalSettings.PREFERENCES, 0).edit().clear().commit() }

    @Test fun debugDndIsEnabledByDefaultAndCanBeDisabledWithoutChangingTheModelStatus() {
        assertTrue(SalahExperimentalSettings.detectionAllowed(context, status))
        assertTrue(SalahExperimentalSettings.dndAllowed(context, status))
        assertFalse(SalahExperimentalSettings.announcementsAllowed(context, status))
        SalahExperimentalSettings.setDnd(context, false)
        assertFalse(SalahExperimentalSettings.dndAllowed(context, status))
        SalahExperimentalSettings.setDnd(context, true)
        SalahExperimentalSettings.setAnnouncements(context, true)
        assertTrue(SalahExperimentalSettings.dndAllowed(context, status))
        assertTrue(SalahExperimentalSettings.announcementsAllowed(context, status))
        assertEquals(3, status.version)
        assertTrue(status.experimental)
        assertFalse(status.allowsAutomaticEffects) // The model itself still isn't approved.
    }

    @Test fun stopAllPersistsAndSuspendsDndAndAnnouncementsEvenWhenTheirOldFlagsWereOn() {
        SalahExperimentalSettings.setDnd(context, true)
        SalahExperimentalSettings.setAnnouncements(context, true)
        SalahExperimentalSettings.setDetection(context, false)
        assertFalse(SalahExperimentalSettings.dndAllowed(context, status))
        assertFalse(SalahExperimentalSettings.announcementsAllowed(context, status))
        SalahExperimentalSettings.stopAll(context)
        val saved = SalahExperimentalSettings.read(context)
        assertFalse(saved.detection || saved.dnd || saved.announcements)
    }

    @Test fun prayerTestSpeechDoesNotUnmuteOtherActivityAlertsAndModeChoicePersists() {
        val normal = context.getSharedPreferences("activity_tracker_prefs", 0)
        normal.edit().putString("notification_mode", "MUTE").commit()
        SalahExperimentalSettings.setAnnouncements(context, true)
        SalahExperimentalSettings.setAnnouncementMode(context, SalahTestAnnouncementMode.VIBRATE)
        assertEquals(SalahTestAnnouncementMode.VIBRATE, SalahExperimentalSettings.read(context).announcementMode)
        assertEquals("MUTE", normal.getString("notification_mode", null))
    }

    @Test fun experimentalSwitchesDoNotChangeTheRegularModelsExistingBehavior() {
        SalahExperimentalSettings.stopAll(context)
        val regular = status.copy(version = 2, experimental = false)
        assertTrue(SalahExperimentalSettings.detectionAllowed(context, regular))
        assertTrue(SalahExperimentalSettings.dndAllowed(context, regular))
        assertTrue(SalahExperimentalSettings.announcementsAllowed(context, regular))
    }

    @Test fun controlsExposePermissionRequirementsAndHaveAOneTapStopAction() {
        val options = mutableStateOf(SalahTestOptions(dnd = false))
        var permissionRequests = 0
        compose.setContent { MaterialTheme {
            SalahExperimentControls(options.value, false,
                onDetection = { options.value = options.value.copy(detection = it) },
                onDnd = { options.value = options.value.copy(dnd = it) },
                onAnnouncements = { options.value = options.value.copy(announcements = it) },
                onAnnouncementMode = { options.value = options.value.copy(announcementMode = it) },
                onGrantDnd = { permissionRequests++ }, onStop = { options.value = SalahTestOptions(false, false, false) })
        } }
        compose.onNodeWithContentDescription("Experimental Do Not Disturb").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Allow DND access").assertIsDisplayed().performClick()
        assertEquals(1, permissionRequests)
        compose.onNodeWithContentDescription("Prayer test announcements").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Vibrate").performClick()
        assertEquals(SalahTestAnnouncementMode.VIBRATE, options.value.announcementMode)
        compose.onNodeWithText("Stop all prayer testing").performClick()
        assertFalse(options.value.detection || options.value.dnd || options.value.announcements)
    }

    @Test fun disablingDetectionDisablesEffectsWithoutChangingTheChosenAnnouncementMode() {
        val options = mutableStateOf(SalahTestOptions(true, true, true, SalahTestAnnouncementMode.VIBRATE))
        compose.setContent { MaterialTheme {
            SalahExperimentControls(options.value, true,
                onDetection = { options.value = options.value.copy(detection = it) },
                onDnd = {}, onAnnouncements = {}, onAnnouncementMode = {}, onGrantDnd = {}, onStop = {})
        } }
        compose.onNodeWithContentDescription("Automatic prayer detection").performClick()
        compose.onNodeWithContentDescription("Experimental Do Not Disturb").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Prayer test announcements").assertIsNotEnabled()
        compose.onNodeWithText("Vibrate").assertIsNotEnabled().assertIsSelected()
        assertEquals(SalahTestAnnouncementMode.VIBRATE, options.value.announcementMode)
    }
}
