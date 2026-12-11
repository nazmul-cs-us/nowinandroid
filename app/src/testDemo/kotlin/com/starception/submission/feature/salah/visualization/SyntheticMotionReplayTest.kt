package com.starception.submission.feature.salah.visualization

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SyntheticMotionReplayTest {
    @get:Rule val files = TemporaryFolder()
    @get:Rule val compose = createComposeRule()
    private val name = "synthetic_front_trouser_4r_seed42.jsonl"
    private fun row(time: Long = 0): JSONObject = JSONObject().apply {
        put("collection_mode", "synthetic"); put("synthetic", true); put("human_reviewed", false)
        put("training_only", true); put("dataset_split", "train")
        put("evaluation_allowed", false); put("deployment_allowed", false)
        put("session_id", name.removeSuffix(".jsonl")); put("timestamp", time); put("posture", "QIYAM")
        for (key in listOf("accel_x", "accel_y", "accel_z", "gyro_x", "gyro_y", "gyro_z")) {
            put(key, JSONArray(List(5) { if (key == "accel_z") 9.81 else 0.0 }))
        }
        put("pitch", 0.0); put("roll", 0.0); put("accel_magnitude", 9.81); put("gyro_magnitude", 0.0)
    }

    @Test fun loadsOneSyntheticSessionWithoutChangingItsBytesOrIdentity() {
        val root = files.newFolder()
        val file = File(root, name).apply { writeText("${row()}\n${row(100)}\n") }
        val original = file.readBytes()
        val store = SyntheticMotionReplayStore(root)
        assertEquals(listOf(name), store.list().map { it.fileName })
        val samples = store.load(name)
        assertEquals(2, samples.size)
        assertEquals(0, samples[0].timestamp)
        assertEquals(100, samples[1].timestamp)
        assertEquals(name.removeSuffix(".jsonl"), samples[0].sessionId)
        assertArrayEquals(original, file.readBytes())
    }

    @Test fun rejectsRealRecordingsEvaluationDataAndMissingSyntheticRestrictions() {
        val root = files.newFolder(); val file = File(root, name); val store = SyntheticMotionReplayStore(root)
        for (bad in listOf(row().put("collection_mode", "live"), row().put("human_reviewed", true),
            row().put("dataset_split", "test"), row().put("deployment_allowed", true), row().put("synthetic", false))) {
            file.writeText("$bad\n")
            assertThrows(IllegalArgumentException::class.java) { store.load(name) }
        }
    }

    @Test fun refusesTraversalMixedSessionsBrokenAxesAndDiscontinuousTime() {
        val root = files.newFolder(); val file = File(root, name); val store = SyntheticMotionReplayStore(root)
        assertThrows(IllegalArgumentException::class.java) { store.load("../$name") }
        file.writeText("${row()}\n${row(100).put("session_id", "another-source")}\n")
        assertThrows(IllegalArgumentException::class.java) { store.load(name) }
        file.writeText("${row().put("accel_x", JSONArray(listOf(0, 0)))}\n")
        assertThrows(IllegalArgumentException::class.java) { store.load(name) }
        file.writeText("${row()}\n${row(200)}\n")
        assertThrows(IllegalArgumentException::class.java) { store.load(name) }
    }

    @Test fun syntheticPlaybackCannotBeConfusedWithTheCanonicalPoseSample() {
        val loaded = VisualizationState(syntheticReplayName = name)
        assertTrue(loaded.isSyntheticPlayback)
        assertFalse(loaded.copy(posePlaybackSource = PosePlaybackSource.TWO_RAKAH_SAMPLE).isSyntheticPlayback)
        assertFalse(VisualizationState().isSyntheticPlayback)
    }

    @Test fun libraryCardShowsExplicitSimulationNoticeAndSelectsTheOriginalFilename() {
        var selected: String? = null
        compose.setContent { MaterialTheme {
            SyntheticMotionReplayCard(listOf(SyntheticReplayInfo(name, "4 rak'ahs · seed 42")), null, {}, { selected = it })
        } }
        compose.onNodeWithText("Synthetic sensor data driving scripted humanoid poses—not a real recording or proof of model accuracy.")
            .assertIsDisplayed()
        compose.onNodeWithText("Choose simulation (1)").performClick()
        compose.onNodeWithTag("replay-$name").performClick()
        assertEquals(name, selected)
    }

    @Test fun controlsIdentifyLoadedMotionAsSimulatedAndPreserveItAcrossBuiltInSamples() {
        val state = mutableStateOf(VisualizationState(totalSamples = 50, syntheticReplayName = name))
        compose.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            VisualizationControls(state.value, { state.value = it })
        } } }
        compose.onNodeWithText("Simulated").assertIsSelected()
        compose.onNodeWithText("Synthetic motion · scripted poses, not a real recording. Model agreement here is not real-world accuracy.")
            .assertIsDisplayed()
        compose.onNodeWithText("3 Rak'ah").performClick()
        assertFalse(state.value.isSyntheticPlayback)
        compose.onNodeWithText("Simulated").performClick()
        assertTrue(state.value.isSyntheticPlayback)
        assertEquals(name, state.value.syntheticReplayName)
    }
}
