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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.starception.submission.ml.SalahBatchInference
import com.starception.submission.ml.SalahPosture
import com.starception.submission.sensor.SalahDataCollectionService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

data class PostureSegment(
    val startIndex: Int,
    val endIndex: Int,
    val posture: SalahPosture,
    val predictedPosture: SalahPosture,
    val confidence: Float,
    val wasEdited: Boolean = false,
    val unclassified: Boolean = false,
)

data class PrayerReviewState(
    val segments: List<PostureSegment> = emptyList(),
    val selectedSegmentIndex: Int? = null,
    val totalSamples: Int = 0,
    val postureCounts: Map<SalahPosture, Int> = emptyMap(),
    val isSaving: Boolean = false,
    val isLoading: Boolean = true,
    val isSaved: Boolean = false,
    val filePath: String = "",
    val targetRakahCount: Int? = null,
    val pocketPlacement: String = "unknown",
    val participantCode: String? = null,
    val windowTimestampsMs: List<Long> = emptyList(),
    val reviewAcknowledged: Boolean = false,
    val loadError: String? = null,
    val saveError: String? = null,
    // Model-vs-label quality analysis (null until run; cleared when labels change)
    val isAnalyzing: Boolean = false,
    val analysisProgress: Int = 0,
    val analysis: SalahBatchInference.BatchResult? = null,
    /** timeline segment index -> number of flagged (high-confidence disagreement) windows */
    val flaggedPerSegment: Map<Int, Int> = emptyMap(),
)

@HiltViewModel
class PrayerReviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    companion object {
        private const val TAG = "PrayerReviewVM"
    }

    private val _state = MutableStateFlow(PrayerReviewState())
    val state: StateFlow<PrayerReviewState> = _state.asStateFlow()

    private var rawLines = mutableListOf<String>()
    private var labelRevision = 0

    fun loadFile(filePath: String) {
        labelRevision++
        _state.value = PrayerReviewState(filePath = filePath)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val file = File(filePath)
                    if (!file.exists()) {
                        Log.e(TAG, "File not found: $filePath")
                        _state.value = _state.value.copy(isLoading = false, loadError = "Recording not found. No data was changed.")
                        return@withContext
                    }

                    rawLines = file.readLines().filter { it.isNotBlank() }.toMutableList()
                    val metadata = rawLines.map(::JSONObject)
                    val targets = metadata.mapNotNull { it.optInt("target_rakah_count", 0).takeIf { count -> count in 2..4 } }.distinct()
                    require(targets.size <= 1) { "Recording contains conflicting target rak'ah counts" }
                    Log.i(TAG, "Loaded ${rawLines.size} samples from $filePath")

                    // Group consecutive samples with same posture into segments
                    val segments = mutableListOf<PostureSegment>()
                    var i = 0
                    while (i < metadata.size) {
                        val json = metadata[i]
                        val posture = SalahPosture.valueOf(json.getString("posture"))
                        val unclassified = json.optString("label_source") == "unclassified"
                        val confidence = json.optDouble("predicted_confidence", 0.5).toFloat()

                        val startIdx = i
                        while (i < metadata.size) {
                            val nextJson = metadata[i]
                            val nextPosture = SalahPosture.valueOf(nextJson.getString("posture"))
                            val nextUnclassified = nextJson.optString("label_source") == "unclassified"
                            if (nextPosture != posture || nextUnclassified != unclassified) break
                            i++
                        }

                        segments.add(
                            PostureSegment(
                                startIndex = startIdx,
                                endIndex = i - 1,
                                posture = posture,
                                predictedPosture = posture,
                                confidence = confidence,
                                unclassified = unclassified,
                            ),
                        )
                    }

                    _state.value = _state.value.copy(
                        segments = segments,
                        totalSamples = rawLines.size,
                        postureCounts = countPostures(segments),
                        targetRakahCount = targets.singleOrNull(),
                        pocketPlacement = metadata.firstOrNull()?.optString("pocket_placement", "unknown") ?: "unknown",
                        participantCode = metadata.firstOrNull()?.optString("participant_id")?.takeIf { it.isNotBlank() && it != "null" },
                        windowTimestampsMs = metadata.map { it.getLong("timestamp") },
                        isLoading = false,
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading file", e)
                    _state.value = _state.value.copy(isLoading = false,
                        loadError = "Couldn't read this recording safely. ${e.message.orEmpty()}")
                }
            }
        }
    }

    /**
     * Run the current on-device model over the whole file and compare against labels.
     * Results drive the quality card and the warning badges on timeline segments.
     */
    fun analyzeQuality() {
        if (_state.value.isAnalyzing || _state.value.isSaving || _state.value.loadError != null) return
        val filePath = _state.value.filePath
        val revision = labelRevision
        if (filePath.isEmpty()) return

        viewModelScope.launch {
            _state.value = _state.value.copy(isAnalyzing = true, analysisProgress = 0)
            try {
                val result = withContext(Dispatchers.Default) {
                    SalahBatchInference(appContext).use { batch ->
                        batch.analyzeFile(filePath) { processed ->
                            _state.value = _state.value.copy(analysisProgress = processed)
                        }
                    }
                }
                if (_state.value.filePath != filePath) return@launch
                if (revision != labelRevision) {
                    _state.value = _state.value.copy(isAnalyzing = false)
                    return@launch
                }
                _state.value = _state.value.copy(
                    isAnalyzing = false,
                    analysis = result,
                    flaggedPerSegment = mapFlagsToSegments(result, _state.value.segments),
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e(TAG, "Quality analysis failed", e)
                _state.value = _state.value.copy(isAnalyzing = false)
            }
        }
    }

    /** Select the timeline segment containing [windowIndex] (from a flagged-segment tap). */
    fun selectSegmentAtWindow(windowIndex: Int) {
        val idx = _state.value.segments.indexOfFirst {
            windowIndex in it.startIndex..it.endIndex
        }
        if (idx >= 0) {
            _state.value = _state.value.copy(selectedSegmentIndex = idx)
        }
    }

    private fun mapFlagsToSegments(
        result: SalahBatchInference.BatchResult,
        segments: List<PostureSegment>,
    ): Map<Int, Int> {
        val perSegment = mutableMapOf<Int, Int>()
        for (flag in result.flaggedSegments) {
            segments.forEachIndexed { segIndex, seg ->
                val overlap = minOf(flag.endIndex, seg.endIndex) -
                    maxOf(flag.startIndex, seg.startIndex) + 1
                if (overlap > 0) {
                    perSegment[segIndex] = (perSegment[segIndex] ?: 0) + overlap
                }
            }
        }
        return perSegment
    }

    fun selectSegment(index: Int) {
        _state.value = _state.value.copy(
            selectedSegmentIndex = if (_state.value.selectedSegmentIndex == index) null else index,
        )
    }

    fun changeSegmentPosture(segmentIndex: Int, newPosture: SalahPosture) {
        if (_state.value.isSaving) return
        val segments = _state.value.segments.toMutableList()
        if (segmentIndex !in segments.indices) return

        val old = segments[segmentIndex]
        labelRevision++
        segments[segmentIndex] = old.copy(posture = newPosture, wasEdited = true, unclassified = false)

        _state.value = _state.value.copy(
            segments = segments,
            postureCounts = countPostures(segments),
            selectedSegmentIndex = null,
            // Labels changed — the previous model-vs-label comparison is stale.
            analysis = null,
            flaggedPerSegment = emptyMap(),
            reviewAcknowledged = false,
            saveError = null,
        )
    }

    private fun countPostures(segments: List<PostureSegment>): Map<SalahPosture, Int> =
        segments.filterNot { it.unclassified }.groupingBy { it.posture }
            .fold(0) { count, segment -> count + segment.endIndex - segment.startIndex + 1 }

    fun splitSegment(segmentIndex: Int, splitAtWindow: Int) {
        if (_state.value.isSaving) return
        val segments = _state.value.segments.toMutableList()
        val segment = segments.getOrNull(segmentIndex) ?: return
        if (splitAtWindow <= segment.startIndex || splitAtWindow > segment.endIndex) return
        labelRevision++
        segments[segmentIndex] = segment.copy(endIndex = splitAtWindow - 1)
        segments.add(segmentIndex + 1, segment.copy(startIndex = splitAtWindow))
        _state.value = _state.value.copy(segments = segments, selectedSegmentIndex = segmentIndex + 1,
            reviewAcknowledged = false, saveError = null, analysis = null, flaggedPerSegment = emptyMap())
    }

    fun acknowledgeReview(checked: Boolean) {
        if (!_state.value.isSaving) _state.value = _state.value.copy(reviewAcknowledged = checked, saveError = null)
    }

    fun saveLabels(confirm: Boolean = true) {
        val snapshot = _state.value
        if (snapshot.isSaving || snapshot.isLoading || snapshot.loadError != null) return
        val check = assessPrayerReview(
            snapshot.segments,
            snapshot.totalSamples,
            if (confirm) snapshot.targetRakahCount else null,
            requireCompleteLabels = confirm,
        )
        if (!check.canConfirm || (confirm && !snapshot.reviewAcknowledged)) {
            _state.value = snapshot.copy(saveError = check.errors.firstOrNull()
                ?: "Check the labels against the actual movements before confirming review.")
            return
        }
        val lines = rawLines.toList()
        _state.value = snapshot.copy(isSaving = true, saveError = null)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    val segments = snapshot.segments
                    val file = File(snapshot.filePath)
                    val isLegacy = lines.any { line ->
                        JSONObject(line).optString("collection_mode", "") !in
                            setOf("manual", "guided", "live")
                    }

                    writePrayerReview(file, lines, segments, verified = confirm, reviewedAt = System.currentTimeMillis())

                    // Reviewed live recordings graduate into the aggregate pool under a
                    // distinct prefix. Their JSON metadata remains the authoritative guard.
                    var savedPath = file.absolutePath
                    if (confirm && (file.name.startsWith(SalahDataCollectionService.LIVE_FILE_PREFIX) || isLegacy)) {
                        val suffix = when {
                            file.name.startsWith(SalahDataCollectionService.LIVE_FILE_PREFIX) ->
                                file.name.removePrefix(SalahDataCollectionService.LIVE_FILE_PREFIX)
                            file.name.startsWith(SalahDataCollectionService.MANUAL_FILE_PREFIX) ->
                                file.name.removePrefix(SalahDataCollectionService.MANUAL_FILE_PREFIX)
                            else -> "legacy_${file.name}"
                        }
                        val renamed = File(
                            file.parentFile,
                            SalahDataCollectionService.REVIEWED_FILE_PREFIX + suffix,
                        )
                        if (file.renameTo(renamed)) {
                            savedPath = renamed.absolutePath
                            Log.i(TAG, "Reviewed live recording renamed to ${renamed.name} — now counted in dataset totals")
                        } else {
                            _state.value = _state.value.copy(isSaving = false,
                                saveError = "Labels were saved, but the recording couldn't be moved into the reviewed dataset. Please retry.")
                            return@withContext
                        }
                    }

                    Log.i(TAG, "Labels saved to $savedPath")
                    _state.value = _state.value.copy(isSaving = false, isSaved = true, filePath = savedPath)
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving labels", e)
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    _state.value = _state.value.copy(isSaving = false,
                        saveError = "Couldn't save labels. The original recording was preserved. ${e.message.orEmpty()}")
                }
            }
        }
    }

    fun discardRecording() {
        if (_state.value.isSaving) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    File(_state.value.filePath).delete()
                    Log.i(TAG, "Discarded recording: ${_state.value.filePath}")
                } catch (e: Exception) {
                    Log.e(TAG, "Error discarding recording", e)
                }
            }
        }
    }
}
