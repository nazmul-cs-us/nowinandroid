package com.starception.submission.feature.salah.datacollection

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.starception.submission.ml.SarmEventLabel
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w393dp-h852dp")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SarmLabTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val compose = createComposeRule()

    private fun capture(count: Int = 125, modify: (Int, JSONObject) -> Unit = { _, _ -> }) =
        folder.newFile("sarm_event_background_test.jsonl").apply {
            bufferedWriter().use { out ->
                repeat(count) { i ->
                    val row = JSONObject().put("session_id", "abc").put("timestamp", i * 100)
                        .put("sarm_event_label", "BACKGROUND").put("pitch", i)
                        .put("sarm_annotation_status", "pending_independent_review")
                    for (axis in listOf("accel_x", "accel_y", "accel_z", "gyro_x", "gyro_y", "gyro_z")) {
                        row.put(axis, JSONArray("[0,1,2,3,4]"))
                    }
                    modify(i, row)
                    out.appendLine(row.toString())
                }
            }
        }

    @Test fun timingRejectsGapsDuplicatesAndWrongDuration() {
        val start = SarmSignal().add(1000)
        assertNull(start.add(1400).issue)
        assertNotNull(start.add(1401).issue)
        assertNotNull(start.add(1000).issue)
        for (step in listOf(90L, 110L)) {
            assertNotNull((0..119).fold(SarmSignal()) { state, i -> state.add(i * step) }.issue)
        }
    }

    @Test fun malformedSensorDataNeverEntersQueue() {
        capture { i, row -> if (i == 60) row.put("gyro_y", JSONArray("[1]")) }
        assertTrue(SarmLab(folder.root).clips().isEmpty())
    }

    @Test fun incompleteClipCannotBeApproved() {
        capture(119)
        assertTrue(SarmLab(folder.root).clips().isEmpty())
    }

    @Test fun reviewSurvivesReloadWithoutChangingRawLabels() {
        val file = capture()
        val raw = file.readText()
        val lab = SarmLab(folder.root)
        val clip = lab.clips().single()
        assertEquals(SarmReview.PENDING, clip.review)
        assertEquals(11900L, clip.signal.span)
        assertEquals(SarmEventLabel.BACKGROUND, clip.label)
        for (status in listOf(SarmReview.APPROVED, SarmReview.EXCLUDED, SarmReview.PENDING)) {
            lab.review(clip, status)
            assertEquals(status, SarmLab(folder.root).clips().single().review)
            assertEquals(raw, file.readText())
        }
    }

    @Test fun dashboardSeparatesBackgroundAccuracyFromPrayerHits() {
        val json = JSONObject("""{"sessions":6,"labels":["ST","STB","STP","BACKGROUND"],
            "120":{"confusion":[[0,0,0,7],[0,0,0,8],[0,0,0,9],[90,42,17,276]]}}""")
        assertEquals(SarmEvaluation(6, 276, 449, 24, 0, 149), SarmEvaluation.parse(json))
    }

    @Test fun reviewControlsAndBackgroundSelectionWork() {
        capture()
        val clip = mutableStateOf(SarmLab(folder.root).clips().single())
        val label = mutableStateOf(SarmEventLabel.ST)
        compose.setContent {
            MaterialTheme {
                SarmEventCaptureCard(
                    clips = listOf(clip.value), signal = SarmSignal(), report = null, busy = false,
                    onReview = { item, status -> clip.value = item.copy(review = status) },
                    selectedLabel = label.value, isCountingDown = false, countdownSeconds = 0,
                    isRecording = false, secondsRemaining = 0, savedMessage = null,
                    onSelectLabel = { label.value = it }, onStart = {}, onCancel = {},
                )
            }
        }
        compose.onNodeWithText("Everyday activity", substring = true).performClick()
        compose.onNodeWithText("Capture BACKGROUND", substring = true).assertExists()
        compose.onNodeWithText("Review clips", substring = true).performClick()
        compose.onNodeWithText("Approve").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Everyday activity  1/10").assertExists()
    }
}
