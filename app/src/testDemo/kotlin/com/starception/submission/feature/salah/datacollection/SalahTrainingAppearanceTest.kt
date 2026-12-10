package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.designsystem.theme.NiaTheme
import com.starception.submission.core.model.data.ThemeBrand
import com.starception.submission.ml.SalahModelStatus
import com.starception.submission.ml.SalahRecordingContext
import com.starception.submission.ml.SalahTestAnnouncementMode
import com.starception.submission.ml.SalahTestOptions
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Small, targeted renders of the shared layout, not a device accuracy test. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SalahTrainingAppearanceTest {
    @get:Rule val compose = createComposeRule()
    private val model = SalahModelStatus(3, 2, true, 9, "experiment-v3", "sha", .42)

    @Before fun resetResearchContext() {
        ApplicationProvider.getApplicationContext<Application>()
            .getSharedPreferences(SalahRecordingContext.PREFERENCES, 0).edit().clear().commit()
    }

    @Test fun recordStartsWithTheFullPrayerActionAndCollapsedResearchDetails() {
        compose.setContent { PreviewTheme {
            PreviewPage(SalahTrainingTab.RECORD) {
                item { LivePrayerRecordingCard {} }
                item { SalahModelStatusCard(model, compact = true) }
                item { SalahRecordingTools(enabled = true, postureExpanded = false, onTogglePosture = {}) }
            }
        } }
        compose.onNodeWithText("Record a full prayer").assertIsDisplayed()
        compose.onNodeWithText("Recording details").assertIsDisplayed()
        compose.onNodeWithText("Posture training").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/salah-layout/record.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun testingKeepsAllControlsAndTheStopActionVisibleWithoutAPinkWarningPanel() {
        compose.setContent { PreviewTheme {
            PreviewPage(SalahTrainingTab.TESTING) {
                item { SalahModelStatusCard(model) }
                item {
                    Card(shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Box(Modifier.padding(16.dp)) {
                            SalahExperimentControls(
                                SalahTestOptions(true, true, true, SalahTestAnnouncementMode.VIBRATE),
                                hasDndAccess = true, onDetection = {}, onDnd = {}, onAnnouncements = {},
                                onAnnouncementMode = {}, onGrantDnd = {}, onStop = {},
                            )
                        }
                    }
                }
            }
        } }
        compose.onNodeWithText("Stop all prayer testing").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/salah-layout/testing.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Composable
    private fun PreviewTheme(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
        }
        NiaTheme(darkTheme = false, themeBrand = ThemeBrand.PURPLE_GOLD, content = content)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun PreviewPage(tab: SalahTrainingTab, content: LazyListScope.() -> Unit) {
        Scaffold(topBar = {
            TopAppBar(title = { Column {
                Text("Salah Training", style = MaterialTheme.typography.titleMedium)
                Text("Build reliable prayer detection", style = MaterialTheme.typography.bodySmall)
            } })
        }) { padding ->
            SalahTrainingPage(tab, onSelect = {}, isLandscape = false,
                modifier = Modifier.padding(padding), content = content)
        }
    }
}
