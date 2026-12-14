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

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.booleanOrNull

/** Parses one JSONL export line (SalahDataSample.toJson) back into a sample. */
internal fun parseSalahSampleLine(line: String): SalahDataSample? {
    if (line.isBlank()) return null
    return runCatching {
        val root = Json.parseToJsonElement(line.trim()).jsonObject
        fun floats(key: String, legacy: String) = (root[key] ?: root.getValue(legacy)).jsonArray
            .map { it.jsonPrimitive.content.toFloat() }
            .toFloatArray()
        SalahDataSample(
            timestamp = root.getValue("timestamp").jsonPrimitive.content.toLong(),
            sessionId = root.getValue("session_id").jsonPrimitive.content,
            posture = SalahPosture.entries.firstOrNull {
                it.name == root.getValue("posture").jsonPrimitive.content
            } ?: SalahPosture.NOT_PRAYING,
            accelX = floats("accel_x", "accelX"),
            accelY = floats("accel_y", "accelY"),
            accelZ = floats("accel_z", "accelZ"),
            gyroX = floats("gyro_x", "gyroX"),
            gyroY = floats("gyro_y", "gyroY"),
            gyroZ = floats("gyro_z", "gyroZ"),
            pitch = root.getValue("pitch").jsonPrimitive.content.toFloat(),
            roll = root.getValue("roll").jsonPrimitive.content.toFloat(),
            accelMagnitude = (root["accel_magnitude"] ?: root.getValue("accelMagnitude")).jsonPrimitive.content.toFloat(),
            gyroMagnitude = (root["gyro_magnitude"] ?: root.getValue("gyroMagnitude")).jsonPrimitive.content.toFloat(),
            schemaVersion = root["schema_version"]?.jsonPrimitive?.intOrNull ?: 1,
            sensorUnits = root["sensor_units"]?.jsonPrimitive?.content
                ?: if (root["schema_version"]?.jsonPrimitive?.intOrNull == 2 && root["accel_x"] != null) "m_s2" else "legacy_unspecified",
            collectionMode = root["collection_mode"]?.jsonPrimitive?.content ?: "legacy",
            labelSource = root["label_source"]?.jsonPrimitive?.content ?: "legacy_unverified",
            humanReviewed = root["human_reviewed"]?.jsonPrimitive?.booleanOrNull ?: false,
            targetRakahCount = root["target_rakah_count"]?.jsonPrimitive?.intOrNull,
            predictedConfidence = root["predicted_confidence"]?.jsonPrimitive?.content?.toFloatOrNull(),
            sensorPlatform = root["sensor_platform"]?.jsonPrimitive?.content ?: "unspecified",
            sensorTimestampNs = root["sensor_timestamp_ns"]?.jsonPrimitive?.content?.toLongOrNull(),
        )
    }.getOrNull()
}
