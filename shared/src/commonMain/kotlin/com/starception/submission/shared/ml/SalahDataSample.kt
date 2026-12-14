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

package com.starception.submission.shared.ml

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.add

/**
 * One 100ms sensor window (5 samples at 50Hz) plus derived features — the
 * shared mirror of the Android app's SalahDataSample, without the org.json
 * serialization (kept for the Kotlin Multiplatform hosts).
 */
data class SalahDataSample(
    val timestamp: Long,
    val sessionId: String,
    val posture: SalahPosture,

    /** Raw accelerometer data (5 samples at 50Hz = 100ms window). */
    val accelX: FloatArray,
    val accelY: FloatArray,
    val accelZ: FloatArray,

    /** Raw gyroscope data (5 samples at 50Hz = 100ms window). */
    val gyroX: FloatArray,
    val gyroY: FloatArray,
    val gyroZ: FloatArray,

    /** Derived features for quick validation. */
    val pitch: Float,
    val roll: Float,
    val accelMagnitude: Float,
    val gyroMagnitude: Float,
    val schemaVersion: Int = 2,
    val sensorUnits: String = "m_s2",
    val collectionMode: String = "live",
    val labelSource: String = "unclassified",
    val humanReviewed: Boolean = false,
    val targetRakahCount: Int? = null,
    val predictedConfidence: Float? = null,
    val sensorPlatform: String = "unspecified",
    val sensorTimestampNs: Long? = null,
) {
    /**
     * JSONL export line (same shape as the Android exporter), built without
     * org.json so it works on every KMP target.
     */
    fun toJson(): String {
        return buildJsonObject {
            put("timestamp", timestamp); put("session_id", sessionId); put("posture", posture.name)
            put("schema_version", schemaVersion); put("feature_contract_version", 2); put("sensor_units", sensorUnits)
            put("sensor_platform", sensorPlatform); put("gyro_units", "rad_s")
            sensorTimestampNs?.let { put("sensor_timestamp_ns", it) }
            put("collection_mode", collectionMode); put("label_source", labelSource); put("human_reviewed", humanReviewed)
            targetRakahCount?.let { put("target_rakah_count", it) }
            predictedConfidence?.takeIf { it.isFinite() }?.let { put("predicted_confidence", it) }
            for ((key, values) in listOf("accel_x" to accelX, "accel_y" to accelY, "accel_z" to accelZ,
                "gyro_x" to gyroX, "gyro_y" to gyroY, "gyro_z" to gyroZ)) {
                put(key, buildJsonArray { values.forEach { add(it) } })
            }
            put("pitch", pitch); put("roll", roll)
            put("accel_magnitude", accelMagnitude); put("gyro_magnitude", gyroMagnitude)
        }.toString()
    }
}
