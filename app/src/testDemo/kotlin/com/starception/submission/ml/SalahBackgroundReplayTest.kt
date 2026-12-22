package com.starception.submission.ml

import android.app.Application
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opt-in development replay; these recordings are not an independent release benchmark. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SalahBackgroundReplayTest {
    @Test fun nonPrayerRecordingsDoNotConfirmMotionPatternSessions() {
        val directory = System.getenv("SALAH_BACKGROUND_DIR")
        assumeTrue("Supply a local directory of manually labelled non-prayer recordings", directory != null)
        val files = File(requireNotNull(directory)).listFiles { file ->
            file.name.startsWith("salah_data_notpraying_") && file.extension == "jsonl"
        }.orEmpty().sortedBy { it.name }
        require(files.isNotEmpty()) { "No non-prayer recordings found" }
        val results = JSONArray()
        var totalConfirmations = 0
        var totalDurationMs = 0L
        for (file in files) {
            val detector = AutomaticSalahRecognition(true)
            var previousTimestamp: Long? = null
            var active = false
            var confirmations = 0
            var durationMs = 0L
            var windows = 0
            file.useLines { lines ->
                lines.filter(String::isNotBlank).forEach { line ->
                    val row = JSONObject(line)
                    require(row.getString("posture") == SalahPosture.NOT_PRAYING.name) {
                        "A background test recording contains a non-background label"
                    }
                    val sample = SalahDataSample.fromJson(row)
                    previousTimestamp?.let { previous ->
                        val gap = sample.timestamp - previous
                        if (gap in 1..2_000) durationMs += gap
                    }
                    previousTimestamp = sample.timestamp
                    windows++
                    // No ground-truth or previously predicted labels are classifier inputs.
                    val result = detector.process(sample, null, null)
                    val confirmed = result?.validation?.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED
                    if (confirmed && !active) confirmations++
                    if (result != null) active = confirmed
                }
            }
            totalDurationMs += durationMs
            totalConfirmations += confirmations
            results.put(JSONObject().put("file", file.name).put("windows", windows)
                .put("observed_duration_ms", durationMs).put("false_confirmations", confirmations))
        }
        val report = JSONObject().put("recordings", results)
            .put("total_duration_ms", totalDurationMs).put("false_confirmations", totalConfirmations)
            .put("false_confirmations_per_hour", if (totalDurationMs > 0) totalConfirmations * 3_600_000.0 / totalDurationMs else JSONObject.NULL)
            .put("path", "experimental motion pattern; no model predictions")
            .put("independent_release_benchmark", false)
        System.getenv("SALAH_BACKGROUND_REPORT")?.let { File(it).writeText(report.toString(2) + "\n") }
        assertEquals("Background motion must not confirm a prayer", 0, totalConfirmations)
    }
}
