/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.feature.salah.datacollection

import com.starception.submission.ml.SarmEventLabel
import org.json.JSONObject
import java.io.File

const val SARM_WINDOW = 120

data class SarmSignal(
    val count: Int = 0,
    val first: Long = 0,
    val last: Long = 0,
    val largestGap: Long = 0,
    val issue: String? = null,
) {
    val span get() = last - first

    // Check the first full feature window. Extra rows are a startup allowance.
    fun add(time: Long): SarmSignal {
        if (count >= SARM_WINDOW) return this
        if (count == 0) return SarmSignal(1, time, time)
        val gap = time - last
        return copy(
            count = count + 1, last = time, largestGap = maxOf(largestGap, gap),
            issue = issue ?: when {
                gap <= 0 -> "Timestamps out of order"
                gap > 400 -> "Sensor gap of ${gap} ms"
                count + 1 == SARM_WINDOW && time - first !in 11_000L..13_000L -> "Window outside 11–13 seconds"
                else -> null
            },
        )
    }
}

enum class SarmReview { PENDING, APPROVED, EXCLUDED }

data class SarmClip(
    val name: String,
    val label: SarmEventLabel,
    val session: String,
    val pocket: String,
    val signal: SarmSignal,
    val trace: List<Float>,
    val review: SarmReview,
)

data class SarmEvaluation(val sessions: Int, val correct: Int, val total: Int, val events: Int, val hits: Int, val falseAlarms: Int) {
    companion object {
        fun parse(report: JSONObject): SarmEvaluation {
            val labels = report.getJSONArray("labels")
            val matrix = report.getJSONObject("120").getJSONArray("confusion")
            require(labels.length() == 4 && matrix.length() == 4)
            val codes = List(4) { labels.getString(it) }
            require(codes.toSet() == SarmEventLabel.entries.map { it.code }.toSet())
            val background = codes.indexOf("BACKGROUND")
            val rows = List(4) { i ->
                val row = matrix.getJSONArray(i)
                require(row.length() == 4)
                List(4) { row.getInt(it).also { value -> require(value >= 0) } }
            }
            val total = rows.sumOf { it.sum() }
            require(total > 0)
            val correct = rows.indices.sumOf { rows[it][it] }
            val negatives = rows[background].sum()
            val trueNegatives = rows[background][background]
            return SarmEvaluation(report.getInt("sessions"), correct, total, total - negatives,
                correct - trueNegatives, negatives - trueNegatives)
        }
    }
}

internal class SarmLab(private val dir: File) {
    private fun decision(name: String) = File(dir, "$name.review")

    fun review(clip: SarmClip, status: SarmReview) {
        require(File(dir, clip.name).isFile)
        decision(clip.name).writeText("${clip.session}:$status")
    }

    fun clips(): List<SarmClip> = dir.listFiles().orEmpty()
        .filter { it.name.startsWith("sarm_event_") && it.extension == "jsonl" }
        .sortedByDescending { it.lastModified() }
        .mapNotNull { runCatching { read(it) }.getOrNull() }

    fun read(file: File): SarmClip {
        var signal = SarmSignal()
        val trace = mutableListOf<Float>()
        val rows = file.useLines { lines -> lines.take(SARM_WINDOW).map { JSONObject(it) }.toList() }
        require(rows.size == SARM_WINDOW) { "Only ${rows.size} of $SARM_WINDOW windows received" }
        val first = rows.first()
        val label = SarmEventLabel.valueOf(first.getString("sarm_event_label"))
        val session = first.getString("session_id")
        require(session.isNotBlank())
        for (row in rows) {
            require(row.getString("session_id") == session && row.getString("sarm_event_label") == label.code)
            signal = signal.add(row.getLong("timestamp"))
            signal.issue?.let { throw IllegalArgumentException(it) }
            for (axis in listOf("accel_x", "accel_y", "accel_z", "gyro_x", "gyro_y", "gyro_z")) {
                val data = row.getJSONArray(axis)
                require(data.length() == 5 && (0..4).all { data.getDouble(it).toFloat().isFinite() }) {
                    "Incomplete sensor readings"
                }
            }
            trace.add(row.getDouble("pitch").toFloat().also { require(it.isFinite()) })
        }
        val saved = decision(file.name).takeIf { it.isFile }?.readText()
        val status = SarmReview.entries.find { saved == "$session:$it" } ?: SarmReview.PENDING
        return SarmClip(file.name, label, session, first.optString("pocket_placement", "unknown"),
            signal, trace, status)
    }
}
