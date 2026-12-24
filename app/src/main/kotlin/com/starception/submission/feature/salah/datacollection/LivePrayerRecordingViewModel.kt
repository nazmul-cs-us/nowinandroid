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

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.starception.submission.ml.AutomaticSalahRecognition
import com.starception.submission.ml.SalahDataSample
import com.starception.submission.ml.SalahDetectionEngine
import com.starception.submission.ml.SalahPocketPlacement
import com.starception.submission.ml.SalahPosture
import com.starception.submission.ml.SalahRecordingContext
import com.starception.submission.ml.SalahShadowComparisonEngine
import com.starception.submission.ml.SalahShadowPrediction
import com.starception.submission.ml.SalahSequenceValidator
import com.starception.submission.sensor.SalahDataCollectionService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LiveRecordingState(
    val isRecording: Boolean = false,
    val targetRakahCount: Int = 2,
    val elapsedSeconds: Int = 0,
    val sampleCount: Int = 0,
    val detectedPosture: SalahPosture? = null,
    val detectedConfidence: Float? = null,
    val prayerDetected: Boolean = false,
    val rakahCount: Int = 0,
    val recordedFilePath: String? = null,
    val usesAutomaticPatternFallback: Boolean = false,
    val vehicleSuppressed: Boolean = false,
    val shadowComparisonActive: Boolean = false,
    val shadowPredictions: List<SalahShadowPrediction> = emptyList(),
)

@HiltViewModel
class LivePrayerRecordingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {

    companion object {
        private const val TAG = "LivePrayerRecVM"
    }

    private val _state = MutableStateFlow(LiveRecordingState())
    val state: StateFlow<LiveRecordingState> = _state.asStateFlow()

    private val collectionService = SalahDataCollectionService(context)
    @Volatile
    private var detectionEngine: SalahDetectionEngine? = null
    @Volatile
    private var shadowComparisonEngine: SalahShadowComparisonEngine? = null
    private var recognition = AutomaticSalahRecognition(com.starception.submission.BuildConfig.DEBUG)
    private var timerJob: kotlinx.coroutines.Job? = null

    fun selectTargetRakahCount(count: Int) {
        if (_state.value.isRecording || count !in 2..4) return
        _state.update { it.copy(targetRakahCount = count) }
    }

    fun startRecording() {
        if (_state.value.isRecording) return

        val targetRakahCount = _state.value.targetRakahCount
        val allowPattern = com.starception.submission.BuildConfig.DEBUG ||
            SalahRecordingContext.capture(context).pocket == SalahPocketPlacement.FRONT_TROUSER
        recognition = AutomaticSalahRecognition(
            allowPattern,
            sarmShadowModel = com.starception.submission.ml.SarmShadowModel.loadOptional(context),
        )
        Log.i(TAG, "Starting $targetRakahCount rak'ah live prayer recording...")

        var wasVehicleSuppressed = false
        var lastShadowLogTimestamp = 0L
        val estimate = fun(sample: SalahDataSample): SalahDataCollectionService.LivePostureEstimate? {
            return try {
                val vehicleSuppressed = com.starception.submission.util.SalahVehicleGuard.isSuppressed(context)
                if (vehicleSuppressed != wasVehicleSuppressed) {
                    detectionEngine?.reset()
                    shadowComparisonEngine?.reset()
                }
                wasVehicleSuppressed = vehicleSuppressed
                val model = if (vehicleSuppressed) null else detectionEngine?.addSampleAndClassify(sample)
                // Shadow outputs are displayed/logged for model comparison only. They
                // are intentionally not passed to AutomaticSalahRecognition.
                val shadowPredictions = if (vehicleSuppressed) emptyList() else
                    shadowComparisonEngine?.addSampleAndClassify(sample).orEmpty()
                if (shadowPredictions.isNotEmpty() && sample.timestamp - lastShadowLogTimestamp >= 1_000L) {
                    lastShadowLogTimestamp = sample.timestamp
                    Log.d(TAG, "Shadow-only predictions: " + shadowPredictions.joinToString { prediction ->
                        "${prediction.experimentId}=${prediction.posture.name}:${"%.2f".format(prediction.confidence)}"
                    })
                }
                val detected = recognition.process(sample, model?.posture, model?.confidence, vehicleSuppressed)
                val result = if (vehicleSuppressed) SalahDataCollectionService.LivePostureEstimate(
                    SalahPosture.NOT_PRAYING, null, "vehicle_suppressed") else detected?.posture?.let {
                    SalahDataCollectionService.LivePostureEstimate(it, detected.confidence, detected.labelSource)
                }
                _state.update {
                    it.copy(
                        detectedPosture = result?.posture,
                        detectedConfidence = result?.confidence,
                        prayerDetected = !vehicleSuppressed && (it.prayerDetected ||
                            (detected?.validation?.prayerState == SalahSequenceValidator.PrayerState.CONFIRMED)),
                        vehicleSuppressed = vehicleSuppressed,
                        shadowPredictions = when {
                            vehicleSuppressed -> emptyList()
                            shadowPredictions.isNotEmpty() -> shadowPredictions
                            else -> it.shadowPredictions
                        },
                        sampleCount = it.sampleCount + 1,
                        rakahCount = detected?.validation?.rakahCount?.takeIf { count -> count > 0 } ?: it.rakahCount,
                    )
                }
                result
            } catch (e: Exception) {
                Log.e(TAG, "Error in real-time ML prediction", e)
                null
            }
        }
        collectionService.predictLivePosture = estimate

        // Keep UI state in sync when the service auto-stops at the 30-minute limit;
        // without this the screen stays in "recording" and the review step is lost.
        collectionService.onLiveAutoStopped = { filePath ->
            Log.i(TAG, "Live recording auto-stopped, saved to: $filePath")
            timerJob?.cancel()
            _state.update { it.copy(isRecording = false, recordedFilePath = filePath) }
            detectionEngine?.close()
            detectionEngine = null
            shadowComparisonEngine?.close()
            shadowComparisonEngine = null
            _state.update { it.copy(shadowComparisonActive = false, shadowPredictions = emptyList()) }
        }

        _state.value = LiveRecordingState(
            isRecording = true,
            targetRakahCount = targetRakahCount,
            usesAutomaticPatternFallback = allowPattern,
        )
        collectionService.startLivePrayerRecording(targetRakahCount)

        viewModelScope.launch(Dispatchers.Default) {
            try {
                val engine = SalahDetectionEngine(context)
                val shadowEngine = SalahShadowComparisonEngine.loadOptional(context)
                if (_state.value.isRecording && collectionService.predictLivePosture === estimate) {
                    detectionEngine = engine
                    shadowComparisonEngine = shadowEngine
                    _state.update { it.copy(shadowComparisonActive = shadowEngine != null) }
                } else {
                    engine.close()
                    shadowEngine?.close()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize ML engine, recording without predictions", e)
            }
        }

        // Start elapsed time counter
        timerJob = viewModelScope.launch {
            while (_state.value.isRecording) {
                delay(1000)
                _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    fun stopRecording() {
        if (!_state.value.isRecording) return

        Log.i(TAG, "Stopping live prayer recording...")
        timerJob?.cancel()

        val filePath = collectionService.stopLivePrayerRecording()
        _state.update { it.copy(isRecording = false, recordedFilePath = filePath) }

        detectionEngine?.close()
        detectionEngine = null
        shadowComparisonEngine?.close()
        shadowComparisonEngine = null
        _state.update { it.copy(shadowComparisonActive = false, shadowPredictions = emptyList()) }

        Log.i(TAG, "Live recording saved to: $filePath")
    }

    override fun onCleared() {
        super.onCleared()
        if (_state.value.isRecording) {
            stopRecording()
        }
        detectionEngine?.close()
        shadowComparisonEngine?.close()
    }
}
