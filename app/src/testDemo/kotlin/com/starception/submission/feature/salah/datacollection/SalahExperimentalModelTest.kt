package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.starception.submission.ml.SalahModelStatus
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Before
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SalahExperimentalModelTest {
    @get:Rule val compose = createComposeRule()
    @Before fun defaultTestOptions() {
        ApplicationProvider.getApplicationContext<Application>()
            .getSharedPreferences(com.starception.submission.ml.SalahExperimentalSettings.PREFERENCES, 0).edit().clear().commit()
    }

    @Test fun deploymentV3DoesNotRequireChangingTheCompatibleFeatureContract() {
        val status = SalahModelStatus.fromJson(JSONObject("""{"model_version":3,"feature_contract_version":2,
            "experimental":true,"posture_labels":["a","b","c","d","e","f","g","h","i"],
            "experiment_id":"candidate-v3","experimental_local_test_accuracy":0.42}"""))
        assertEquals(3, status.version)
        assertEquals(2, status.featureContractVersion)
        assertEquals(9, status.labels)
        assertFalse(status.allowsAutomaticEffects)
        compose.setContent { MaterialTheme { SalahModelStatusCard(status) } }
        compose.onNodeWithText("Experimental model v3").assertIsDisplayed()
        compose.onNodeWithText("Relative-motion estimates · live verification pending").assertIsDisplayed()
        compose.onNodeWithText("Feature contract v2").assertDoesNotExist()
        compose.onNodeWithText("Experimental model v3").performClick()
        compose.onNodeWithText("Feature contract v2").assertIsDisplayed()
        compose.onNodeWithText("9 posture classes").assertIsDisplayed()
        compose.onNodeWithText("Measured local test accuracy: 42% · Below the >90% target").assertIsDisplayed()
    }

    @Test fun existingLegacyMetadataKeepsItsFeatureCompatibilityAndVersion() {
        val legacy = SalahModelStatus.fromJson(JSONObject("""{"model_version":2}"""))
        assertEquals(2, legacy.version)
        assertEquals(2, legacy.featureContractVersion)
        assertFalse(legacy.experimental)
    }

    @Test fun syntheticCandidateV4KeepsItsFailedScoreAndNeverAllowsAutomaticEffects() {
        val status = SalahModelStatus.fromJson(JSONObject("""{"model_version":4,"feature_contract_version":2,
            "experimental":true,"posture_labels":["a","b","c","d","e","f","g","h","i"],
            "experiment_id":"candidate","experimental_local_test_accuracy":0.2431}"""))
        assertEquals(4, status.version)
        assertEquals(2, status.featureContractVersion)
        assertEquals(9, status.labels)
        assertFalse(status.allowsAutomaticEffects)
        compose.setContent { MaterialTheme { SalahModelStatusCard(status) } }
        compose.onNodeWithText("Experimental model v4").performClick()
        compose.onNodeWithText("Relative-motion estimates · live verification pending").assertIsDisplayed()
        compose.onNodeWithText("Counts require a complete ordered motion cycle. Model output is diagnostic only; estimates can still be wrong.").assertIsDisplayed()
        compose.onNodeWithText("Measured local test accuracy: 24% · Below the >90% target").assertIsDisplayed()
        val options = com.starception.submission.ml.SalahExperimentalSettings.read(
            ApplicationProvider.getApplicationContext<Application>())
        assertFalse(options.dnd)
        assertFalse(options.announcements)
    }
}
