package com.starception.submission.ml

import android.content.Context
import org.json.JSONObject

/** Deployment identity is separate from the sensor-feature compatibility version. */
data class SalahModelStatus(
    val version: Int,
    val featureContractVersion: Int,
    val experimental: Boolean,
    val labels: Int,
    val experimentId: String?,
    val modelSha256: String?,
    val localTestAccuracy: Double?,
    val shadowOnly: Boolean = false,
) {
    val allowsAutomaticEffects: Boolean get() = !experimental

    companion object {
        fun fromJson(json: JSONObject): SalahModelStatus {
            // Shadow candidates are experiments, not numbered deployments.
            val version = json.optInt("model_version", 0)
            return SalahModelStatus(version, json.optInt("feature_contract_version", version),
                json.optBoolean("experimental", false), json.optJSONArray("posture_labels")?.length() ?: 0,
                json.optString("experiment_id").takeIf { it.isNotBlank() && it != "null" },
                json.optString("model_sha256").takeIf { it.isNotBlank() && it != "null" },
                json.optDouble("experimental_local_test_accuracy", Double.NaN).takeIf { it.isFinite() && it in 0.0..1.0 },
                json.optBoolean("shadow_only", false))
        }

        fun read(context: Context): SalahModelStatus = context.assets.open("salah_norm_params.json").bufferedReader().use {
            fromJson(JSONObject(it.readText()))
        }
    }
}
