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

package com.starception.submission.ml

import android.content.Context
import android.util.Log
import com.starception.submission.BuildConfig
import java.io.Closeable
import java.io.FileNotFoundException

data class SalahShadowPrediction(
    val experimentId: String,
    val posture: SalahPosture,
    val confidence: Float,
)

/**
 * Runs the two December 22 candidates alongside the active model for diagnostics.
 * These predictions are deliberately not prayer evidence and must not enter
 * [AutomaticSalahRecognition].
 */
class SalahShadowComparisonEngine private constructor(
    private val candidates: List<Candidate>,
) : Closeable {

    private data class Candidate(
        val experimentId: String,
        val engine: SalahDetectionEngine,
    )

    fun addSampleAndClassify(sample: SalahDataSample): List<SalahShadowPrediction> = candidates.mapNotNull { candidate ->
        candidate.engine.addSampleAndClassify(sample)?.let { result ->
            SalahShadowPrediction(candidate.experimentId, result.posture, result.confidence)
        }
    }

    fun reset() = candidates.forEach { it.engine.reset() }

    override fun close() = candidates.forEach { it.engine.close() }

    companion object {
        private const val TAG = "SalahShadowCompare"

        private data class CandidateAssets(
            val experimentId: String,
            val modelFile: String,
            val normParamsFile: String,
        )

        private val CANDIDATES = listOf(
            CandidateAssets(
                experimentId = "false_positive_candidate_20261222",
                modelFile = "salah_shadow_false_positive_candidate_20261222.tflite",
                normParamsFile = "salah_shadow_false_positive_candidate_20261222_norm_params.json",
            ),
            CandidateAssets(
                experimentId = "no_augmentation_candidate_20261222",
                modelFile = "salah_shadow_no_augmentation_candidate_20261222.tflite",
                normParamsFile = "salah_shadow_no_augmentation_candidate_20261222_norm_params.json",
            ),
        )

        @JvmStatic
        fun loadOptional(context: Context): SalahShadowComparisonEngine? {
            if (!BuildConfig.DEBUG || BuildConfig.FLAVOR != "demo") return null

            val loaded = mutableListOf<Candidate>()
            try {
                CANDIDATES.forEach { assets ->
                    // Keep the unfiltered top class for comparison, even below
                    // the active detector's confidence thresholds.
                    val engine = SalahDetectionEngine.createShadowCandidate(
                        context, assets.modelFile, assets.normParamsFile,
                    )
                    try {
                        require(engine.modelStatus.experimental) { "${assets.experimentId} is not marked experimental" }
                        require(engine.modelStatus.shadowOnly) { "${assets.experimentId} is not marked shadow-only" }
                        require(engine.modelStatus.experimentId == assets.experimentId) {
                            "Expected ${assets.experimentId}, found ${engine.modelStatus.experimentId}"
                        }
                        loaded += Candidate(assets.experimentId, engine)
                    } catch (error: Exception) {
                        engine.close()
                        throw error
                    }
                }
                return SalahShadowComparisonEngine(loaded)
            } catch (_: FileNotFoundException) {
                loaded.forEach { it.engine.close() }
                Log.i(TAG, "Shadow candidate assets are missing; run export_shadow_candidates.py to enable comparison")
            } catch (error: Exception) {
                loaded.forEach { it.engine.close() }
                Log.w(TAG, "Shadow candidate comparison unavailable; active detector is unchanged", error)
            }
            return null
        }
    }
}
