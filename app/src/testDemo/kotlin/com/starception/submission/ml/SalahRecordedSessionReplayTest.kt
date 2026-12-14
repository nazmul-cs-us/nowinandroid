package com.starception.submission.ml

import android.app.Application
import java.io.File
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opt-in private-recording regression, never an independent accuracy benchmark. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SalahRecordedSessionReplayTest {
    @Test fun recordedWindowsFollowTheSameAutomaticPathForBackgroundAndRecording() {
        val filename = System.getenv("SALAH_REPLAY_FILE")
        assumeTrue("A private recording is supplied only for a consented local replay", filename != null)
        val file = File(requireNotNull(filename))
        val original = file.readBytes()
        val rows = original.toString(Charsets.UTF_8).lineSequence().filter(String::isNotBlank).map(::JSONObject).toList()
        val targets = rows.map { it.getInt("target_rakah_count") }.distinct()
        assertEquals(1, targets.size)
        val expected = targets.single()
        assertTrue(expected in 2..4)
        // Neither production constructor takes the recording's target count.
        val background = AutomaticSalahRecognition(true)
        val recording = AutomaticSalahRecognition(true)
        var firstConfirmed: Long? = null
        var lastResult: AutomaticSalahRecognition.Result? = null
        val transitions = JSONArray()
        var previous: SalahPosture? = null
        var modelPredictionWindows = 0
        val sessionCounts = mutableListOf<Int>()
        var sessionActive = false
        var lastPrayerPosture: SalahPosture? = null
        for (row in rows) {
            val sample = SalahDataSample.fromJson(row)
            // Draft/manual/reviewed labels are never classifier inputs. Otherwise
            // replaying a labelled session would manufacture a successful result.
            val classified = row.optString("label_source") == "model_prediction" && row.has("predicted_confidence")
            if (classified) modelPredictionWindows++
            val modelPose = if (classified) SalahPosture.valueOf(row.getString("posture")) else null
            val confidence = if (classified) row.getDouble("predicted_confidence").toFloat() else null
            val actual = background.process(sample, modelPose, confidence)
            assertEquals(actual, recording.process(sample, modelPose, confidence))
            if (actual != null) {
                if (actual.validation.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED && firstConfirmed == null) {
                    firstConfirmed = sample.timestamp
                }
                if (actual.validation.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED) {
                    if (!sessionActive) {
                        sessionCounts += 0
                        sessionActive = true
                    }
                    assertTrue("A confirmed session cannot silently lose counted cycles",
                        actual.validation.rakahCount >= sessionCounts.last())
                    sessionCounts[sessionCounts.lastIndex] = actual.validation.rakahCount
                    lastPrayerPosture = actual.validation.confirmedPosture
                } else if (actual.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED && sessionActive) {
                    assertEquals(sessionCounts.last(), actual.validation.rakahCount)
                    sessionActive = false
                }
                if (actual.posture != null && actual.posture != previous) {
                    transitions.put(JSONObject().put("timestamp_ms", sample.timestamp)
                        .put("posture", actual.posture.name).put("count", actual.validation.rakahCount))
                    previous = actual.posture
                }
                lastResult = actual
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(original).joinToString("") { "%02x".format(it) }
        val report = JSONObject().put("recording_sha256", digest).put("windows", rows.size)
            .put("expected_user_declared_rakahs", expected).put("observed_rakahs", sessionCounts.singleOrNull() ?: 0)
            .put("session_counts", JSONArray(sessionCounts)).put("session_still_active_at_end", sessionActive)
            .put("active_count_at_end", background.completedRakahs)
            .put("confirmed_at_ms", firstConfirmed ?: JSONObject.NULL)
            .put("confirmed_after_seconds", firstConfirmed?.let { (it - rows.first().getLong("timestamp")) / 1000.0 } ?: JSONObject.NULL)
            .put("final_prayer_posture", lastPrayerPosture?.name ?: JSONObject.NULL)
            .put("last_stream_posture", lastResult?.validation?.confirmedPosture?.name ?: JSONObject.NULL)
            .put("same_background_and_recording_results", true).put("original_modified", false)
            .put("recorded_model_prediction_windows_used", modelPredictionWindows)
            .put("draft_or_reviewed_labels_used_as_predictions", false)
            .put("human_reviewed", false).put("independent_accuracy_benchmark", false).put("transitions", transitions)
        System.getenv("SALAH_REPLAY_REPORT")?.let { File(it).writeText(report.toString(2) + "\n") }
        assertNotNull("The actual automatic path must confirm the recorded prayer", firstConfirmed)
        assertEquals("One recorded prayer must not be manufactured from separate false detections", 1, sessionCounts.size)
        assertEquals("Count the observed cycles, never the target setting", expected, sessionCounts.single())
        assertEquals(background.completedRakahs, recording.completedRakahs)
        if (sessionActive) assertEquals(expected, background.completedRakahs)
        assertArrayEquals("A replay must not relabel or edit the original", original, file.readBytes())
    }
}
