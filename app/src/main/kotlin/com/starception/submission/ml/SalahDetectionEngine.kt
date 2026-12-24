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
import org.json.JSONObject
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * TFLite inference engine for salah posture detection.
 *
 * Maintains a circular buffer of sensor windows, extracts features,
 * normalizes using training statistics, and runs the 1D CNN model.
 *
 * Usage:
 *   val engine = SalahDetectionEngine(context)
 *   // For each 100ms sensor window:
 *   val result = engine.addSampleAndClassify(sample)
 *   if (result != null) {
 *       // result.posture is the detected posture
 *       // result.confidence is the softmax probability
 *   }
 *   engine.close()
 */
class SalahDetectionEngine private constructor(
    context: Context,
    private val modelFile: String,
    private val normParamsFile: String,
    private val minimumConfidenceOverride: Float?,
) : Closeable {

    constructor(context: Context) : this(context, MODEL_FILE, NORM_PARAMS_FILE, null)

    companion object {
        private const val TAG = "SalahDetectionEngine"
        private const val MODEL_FILE = "salah_detector.tflite"
        private const val NORM_PARAMS_FILE = "salah_norm_params.json"

        // Model version - increment when feature vector changes (e.g., feature 24-25 fix)
        const val FEATURE_CONTRACT_VERSION = 2
        const val MODEL_VERSION = FEATURE_CONTRACT_VERSION // Legacy API: compatibility, not deployment identity.
        const val EXPECTED_FEATURES = 30

        internal fun createShadowCandidate(
            context: Context,
            modelFile: String,
            normParamsFile: String,
        ): SalahDetectionEngine = SalahDetectionEngine(context, modelFile, normParamsFile, 0f)

        // Per-posture confidence thresholds: lowered to improve recall.
        // The sequence validator provides additional filtering, so thresholds here
        // should favor passing detections through rather than suppressing them.
        private val POSTURE_CONFIDENCE_THRESHOLDS = mapOf(
            SalahPosture.QIYAM to 0.35f, // Standing is distinctive (upright orientation)
            SalahPosture.RUKU to 0.35f, // Bowing is distinctive (forward lean)
            SalahPosture.GOING_TO_SUJUD to 0.40f, // Brief transition
            SalahPosture.SUJUD to 0.35f, // Prostration is very distinctive (inverted)
            SalahPosture.JALSA to 0.40f, // Sitting between sujuds
            SalahPosture.TASHAHHUD to 0.40f, // Final sitting (similar to JALSA)
            SalahPosture.QIYAM_RISING to 0.40f, // Brief transition
            SalahPosture.RISING_TO_QIYAM to 0.40f, // Next-rak'ah transition
        )
        private const val DEFAULT_CONFIDENCE = 0.40f

        // EMA smoothing factor: higher = more responsive, lower = smoother
        // Increased from 0.3 to 0.6 so new detections carry more weight than history
        private const val EMA_ALPHA = 0.6f
    }

    data class ClassificationResult(
        val posture: SalahPosture,
        val confidence: Float,
        val allProbabilities: FloatArray,
        // true when using < sequenceLength windows
        val isPartialSequence: Boolean = false,
    )

    private val interpreter: Interpreter
    private val featureMean: FloatArray
    private val featureStd: FloatArray
    private val sequenceLength: Int
    private val featuresPerWindow: Int
    private val modelPostures: List<SalahPosture>
    val modelStatus: SalahModelStatus
    val isExperimental: Boolean get() = modelStatus.experimental

    // Circular buffer of feature vectors
    private val featureBuffer: Array<FloatArray>
    private var bufferIndex = 0
    private var bufferFilled = 0

    // EMA smoothed confidence scores (one per posture class)
    private val smoothedConfidences: FloatArray

    init {
        // Load normalization parameters
        minimumConfidenceOverride?.let { require(it in 0f..1f) }
        val normJson = context.assets.open(normParamsFile).bufferedReader().readText()
        val params = JSONObject(normJson)
        modelStatus = SalahModelStatus.fromJson(params)
        require(!modelStatus.experimental || com.starception.submission.BuildConfig.DEBUG) {
            "Experimental Salah models are restricted to debug builds"
        }

        val meanArray = params.getJSONArray("mean")
        val stdArray = params.getJSONArray("std")
        sequenceLength = params.getInt("sequence_length")
        featuresPerWindow = params.getInt("features_per_window")

        // Treat the model, normalization parameters, and Kotlin feature extractor as
        // one versioned artifact. A warning is unsafe here: a mismatched order or shape
        // can still produce plausible-looking but meaningless classifications.
        val featureVersion = modelStatus.featureContractVersion
        require(featureVersion == FEATURE_CONTRACT_VERSION) {
            "Feature contract $featureVersion does not match code contract $FEATURE_CONTRACT_VERSION"
        }
        require(sequenceLength > 0) { "sequence_length must be positive" }
        require(featuresPerWindow == EXPECTED_FEATURES) {
            "Model expects $featuresPerWindow features; code extracts $EXPECTED_FEATURES"
        }
        require(meanArray.length() == featuresPerWindow && stdArray.length() == featuresPerWindow) {
            "Normalization arrays must each contain $featuresPerWindow values"
        }
        val modelLabels = params.getJSONArray("posture_labels").let { labels ->
            List(labels.length()) { labels.getString(it) }
        }
        val codeLabels = SalahPosture.classificationLabels.map { it.name }
        require(modelLabels == codeLabels.take(modelLabels.size)) {
            "Model label order $modelLabels is not a supported prefix of $codeLabels"
        }
        modelPostures = modelLabels.map(SalahPosture::valueOf)
        smoothedConfidences = FloatArray(modelPostures.size)

        featureMean = FloatArray(meanArray.length()) { meanArray.getDouble(it).toFloat() }
        featureStd = FloatArray(stdArray.length()) { i ->
            val s = stdArray.getDouble(i).toFloat()
            if (s < 1e-7f) 1.0f else s // Avoid division by zero (matching Python)
        }
        require(featureMean.all { it.isFinite() } && featureStd.all { it.isFinite() && it > 0f }) {
            "Normalization parameters must be finite with positive standard deviations"
        }

        // Initialize circular buffer
        featureBuffer = Array(sequenceLength) { FloatArray(featuresPerWindow) }

        // Load TFLite model
        val modelBuffer = loadModelFile(context, modelFile)
        if (modelStatus.experimental) require(!modelStatus.modelSha256.isNullOrEmpty()) { "Experimental model needs its artifact hash" }
        modelStatus.modelSha256?.let { expected ->
            val hash = MessageDigest.getInstance("SHA-256")
            val bytes = modelBuffer.asReadOnlyBuffer()
            val chunk = ByteArray(64 * 1024)
            while (bytes.hasRemaining()) {
                val size = minOf(chunk.size, bytes.remaining())
                bytes.get(chunk, 0, size)
                hash.update(chunk, 0, size)
            }
            val actual = hash.digest().joinToString("") { "%02x".format(it) }
            require(actual == expected) { "Model artifact does not match its normalisation/version metadata" }
        }
        val options = Interpreter.Options().apply {
            setNumThreads(2)
        }
        interpreter = Interpreter(modelBuffer, options)

        val expectedInputShape = intArrayOf(1, sequenceLength, featuresPerWindow)
        val expectedOutputShape = intArrayOf(1, modelPostures.size)
        val actualInputShape = interpreter.getInputTensor(0).shape()
        val actualOutputShape = interpreter.getOutputTensor(0).shape()
        if (!actualInputShape.contentEquals(expectedInputShape) ||
            !actualOutputShape.contentEquals(expectedOutputShape)
        ) {
            interpreter.close()
            error(
                "TFLite tensor mismatch: input=${actualInputShape.contentToString()} " +
                    "output=${actualOutputShape.contentToString()}",
            )
        }

        Log.d(
            TAG,
            "Initialized: seq=$sequenceLength, features=$featuresPerWindow, " +
                "model_version=${modelStatus.version}, feature_contract=$featureVersion, experimental=${modelStatus.experimental}, classes=${modelPostures.size}, " +
                "experiment=${modelStatus.experimentId}, " +
                "input=${interpreter.getInputTensor(0).shape().contentToString()}, " +
                "output=${interpreter.getOutputTensor(0).shape().contentToString()}",
        )
    }

    /**
     * Add a new sensor sample and run classification.
     *
     * Returns null until the complete sequence length used during training has
     * accumulated, or when model confidence is too low. The model was not trained on
     * zero-padded partial sequences, so running those would be out-of-distribution.
     */
    fun addSampleAndClassify(sample: SalahDataSample): ClassificationResult? {
        // Extract features from this window
        val features = SalahFeatureExtractor.extractFeatures(sample)

        // Add to circular buffer
        features.copyInto(featureBuffer[bufferIndex])
        bufferIndex = (bufferIndex + 1) % sequenceLength
        bufferFilled = minOf(bufferFilled + 1, sequenceLength)

        if (bufferFilled < sequenceLength) return null
        return classify()
    }

    /**
     * Run classification on the current buffer contents.
     *
     * The buffer is full here, matching the sequence shape seen during training.
     */
    private fun classify(): ClassificationResult? {
        // Build input tensor [1, sequenceLength, featuresPerWindow]
        val inputBuffer = ByteBuffer.allocateDirect(
            4 * sequenceLength * featuresPerWindow,
        ).order(ByteOrder.nativeOrder())

        // Full sequence: the oldest entry is at bufferIndex.
        val startIdx = bufferIndex

        for (i in 0 until sequenceLength) {
            val idx = (startIdx + i) % sequenceLength
            val features = featureBuffer[idx]
            for (j in 0 until featuresPerWindow) {
                // Z-score normalize
                val normalized = (features[j] - featureMean[j]) / featureStd[j]
                inputBuffer.putFloat(normalized)
            }
        }
        inputBuffer.rewind()

        // Output tensor [1, NUM_CLASSES]
        val numClasses = modelPostures.size
        val output = Array(1) { FloatArray(numClasses) }

        // Run inference
        interpreter.run(inputBuffer, output)

        val rawProbabilities = output[0]

        // Apply EMA smoothing to reduce jitter between frames
        for (i in rawProbabilities.indices) {
            smoothedConfidences[i] = EMA_ALPHA * rawProbabilities[i] +
                (1 - EMA_ALPHA) * smoothedConfidences[i]
        }

        val probabilities = smoothedConfidences.copyOf()

        // Find best class
        var bestIndex = 0
        var bestProb = probabilities[0]
        for (i in 1 until numClasses) {
            if (probabilities[i] > bestProb) {
                bestProb = probabilities[i]
                bestIndex = i
            }
        }

        // Use per-posture confidence threshold
        val posture = modelPostures[bestIndex]
        val threshold = POSTURE_CONFIDENCE_THRESHOLDS[posture] ?: DEFAULT_CONFIDENCE

        // Debug: log raw ML output vs smoothed output for diagnosis.
        // Classification runs continuously at ~5 Hz, so building these strings
        // unconditionally allocated enough to OOM the app during a long session.
        // Off by default; enable with:
        //   adb shell setprop log.tag.SalahDetectionEngine DEBUG
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            val labels = modelPostures
            val rawStr = rawProbabilities.mapIndexed { i, p -> "${labels.getOrElse(i){"?"}}: %.2f".format(p) }.joinToString(" | ")
            val smoothStr = probabilities.mapIndexed { i, p -> "${labels.getOrElse(i){"?"}}: %.2f".format(p) }.joinToString(" | ")
            Log.d(TAG, "RAW[$rawStr] EMA[$smoothStr] best=${posture.displayName} conf=%.3f thr=%.2f ${if (bestProb < threshold) "REJECTED" else "ACCEPTED"}".format(bestProb, threshold))
        }

        if (bestProb < (minimumConfidenceOverride ?: threshold)) return null

        return ClassificationResult(posture, bestProb, probabilities, isPartialSequence = false)
    }

    /**
     * Apply EMA smoothing to externally-provided probabilities.
     * Useful for live recording mode where the caller manages the buffer.
     */
    fun smoothConfidences(rawOutput: FloatArray): FloatArray {
        for (i in rawOutput.indices) {
            smoothedConfidences[i] = EMA_ALPHA * rawOutput[i] +
                (1 - EMA_ALPHA) * smoothedConfidences[i]
        }
        return smoothedConfidences.copyOf()
    }

    fun reset() {
        bufferIndex = 0
        bufferFilled = 0
        for (row in featureBuffer) row.fill(0f)
        smoothedConfidences.fill(0f)
    }

    val isReady: Boolean get() = bufferFilled >= sequenceLength

    override fun close() {
        interpreter.close()
        Log.d(TAG, "Closed")
    }

    private fun loadModelFile(context: Context, assetName: String): MappedByteBuffer {
        return context.assets.openFd(assetName).use { fd ->
            fd.createInputStream().use { input ->
                input.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }
    }
}
