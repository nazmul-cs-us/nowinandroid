package com.starception.submission.shared.ml

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.*

/** Private local evidence only; no recordings are bundled in either app or committed as fixtures. */
class SharedSalahPrivateReplayTest {
    @Test fun portableIosCoreReplaysRealRecordedWindowsWithoutUsingDraftLabels() {
        val filename = System.getenv("SALAH_REPLAY_FILE")
        assumeTrue("A consented private recording is supplied for this local regression", filename != null)
        val file = File(requireNotNull(filename)); val original = file.readBytes()
        val rows = original.toString(Charsets.UTF_8).lineSequence().filter(String::isNotBlank).toList()
        val target = Json.parseToJsonElement(rows.first()).jsonObject.getValue("target_rakah_count").jsonPrimitive.int
        val recognition = AutomaticSalahRecognition()
        val sessions = mutableListOf<Int>(); var active = false
        for (line in rows) {
            val sample = assertNotNull(parseSalahSampleLine(line))
            // Motion-only replay: model/draft/manual labels cannot provide an answer.
            val result = recognition.process(sample, null, null) ?: continue
            if (result.validation.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED) {
                if (!active) { sessions += 0; active = true }
                sessions[sessions.lastIndex] = result.validation.rakahCount
            } else if (result.validation.prayerState == SalahSequenceValidator.PrayerState.COMPLETED) active = false
        }
        System.getenv("SALAH_SHARED_REPLAY_REPORT")?.let { path ->
            File(path).writeText(buildJsonObject {
                put("portable_core", true); put("iphone_hardware_test", false)
                put("source_sha256", MessageDigest.getInstance("SHA-256").digest(original).joinToString("") { "%02x".format(it) })
                put("session_counts", buildJsonArray { sessions.forEach { add(it) } }); put("target", target)
                put("labels_used_as_inputs", false); put("original_modified", false)
            }.toString())
        }
        assertEquals(listOf(target), sessions)
        assertContentEquals(original, file.readBytes())
    }
}
