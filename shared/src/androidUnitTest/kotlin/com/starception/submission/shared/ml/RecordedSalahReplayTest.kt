package com.starception.submission.shared.ml

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.*

/** Regression recordings captured outside iOS. Only timestamp and acceleration reach the estimator. */
class RecordedSalahReplayTest {
    @Test fun matchesReviewedCountsAndRejectsNonPrayerMotion() {
        val folder = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .map { it.resolve("training/salah_model/data/device_20260811") }.first { it.isDirectory }
        val cases = mapOf(
            "85a8200d" to listOf(4),
            "de1aab85" to listOf(2),
            "3f79a1b5" to emptyList(),
            "db66d5a6" to emptyList(),
            "53157975" to emptyList(),
        )
        for ((id, expected) in cases) {
            val detector = RecordedSalahDetector()
            folder.listFiles()!!.single { it.name.endsWith("_$id.jsonl") }.forEachLine { line ->
                val row = Json.parseToJsonElement(line).jsonObject
                val timestamp = row.getValue("timestamp").jsonPrimitive.long
                fun g(axis: String, i: Int) = row.getValue("accel_$axis").jsonArray[i].jsonPrimitive.double / -9.80665
                repeat(5) { i -> detector.sample(timestamp + i * 20, g("x", i), g("y", i), g("z", i)) }
            }
            assertEquals(expected, detector.finish().map { it.rakahs }, id)
        }
    }
}
