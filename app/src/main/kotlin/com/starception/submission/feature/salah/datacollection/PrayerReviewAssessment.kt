package com.starception.submission.feature.salah.datacollection

import android.util.AtomicFile
import com.starception.submission.ml.LabeledPrayerStructure
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter

internal data class PrayerReviewAssessment(val completedCycles: Int, val errors: List<String>, val warnings: List<String>) {
    val canConfirm: Boolean get() = errors.isEmpty()
}

/** Structural label check, not a model prediction or proof that a prayer was performed. */
internal fun assessPrayerReview(
    segments: List<PostureSegment>,
    totalSamples: Int,
    target: Int?,
    requireCompleteLabels: Boolean = true,
): PrayerReviewAssessment {
    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    var expected = 0
    for (segment in segments) {
        if (segment.startIndex != expected || segment.endIndex < segment.startIndex) {
            errors += "The timeline has a gap or overlap. Every recorded window must be reviewed."
            break
        }
        expected = segment.endIndex + 1
    }
    if (totalSamples <= 0 || segments.isEmpty() || expected != totalSamples) errors += "The timeline doesn't cover the complete recording."
    if (requireCompleteLabels && segments.any { it.unclassified }) {
        errors += "Assign a posture to each unclassified segment before confirming."
    }
    if (segments.any { it.endIndex - it.startIndex + 1 < 20 })
        warnings += "Some labels are shorter than the model's 2-second input. Keep true movement timings; don't stretch labels to fill it."
    if (target == null) return PrayerReviewAssessment(0, errors.distinct(), warnings)

    val structure = LabeledPrayerStructure.assess(segments.map { it.posture })
    if (structure.invalidOrder) errors += "Prayer labels are out of order. Check bowing, returning upright, and the sitting between two prostrations."
    if (structure.completedRakahs != target) errors += "Labels contain ${structure.completedRakahs} complete rak'ah cycles; the recording target is $target. Each needs bowing and two distinct prostrations."
    if (!structure.finalSitting) errors += "The labelled prayer doesn't end with a seated finish after its last prostration."
    return PrayerReviewAssessment(structure.completedRakahs, errors.distinct(), warnings)
}

/** Atomic updates preserve sensors/context and leave the original intact after a failed save. */
internal fun writePrayerReview(file: File, rawLines: List<String>, segments: List<PostureSegment>,
    verified: Boolean, reviewedAt: Long, beforeCommit: () -> Unit = {}) {
    require(assessPrayerReview(segments, rawLines.size, null, requireCompleteLabels = false).canConfirm) {
        "Timeline gaps/overlaps cannot be saved"
    }
    val rows = rawLines.map(::JSONObject) // Parse before opening a write transaction.
    if (verified) {
        val targets = rows.mapNotNull { it.optInt("target_rakah_count", 0).takeIf { count -> count in 2..4 } }.distinct()
        require(targets.size <= 1 && assessPrayerReview(segments, rows.size, targets.singleOrNull()).canConfirm) {
            "Full-prayer labels must match the target before confirmation"
        }
    }
    val legacy = rows.any { it.optString("collection_mode") !in setOf("manual", "guided", "live") }
    val atomic = AtomicFile(file)
    val stream = atomic.startWrite()
    try {
        val writer = BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8))
        for (segment in segments) for (index in segment.startIndex..segment.endIndex) {
            val row = rows[index]
            val original = row.optString("posture")
            row.put("posture", segment.posture.name)
            row.put("schema_version", 2)
            row.put("human_reviewed", verified)
            row.put("review_status", if (verified) "confirmed" else "draft")
            row.put("label_source", when {
                verified -> "human_reviewed"
                segment.unclassified -> "unclassified"
                else -> "review_draft"
            })
            if (verified) row.put("reviewed_at", reviewedAt) else row.remove("reviewed_at")
            if (legacy) row.put("collection_mode", "live")
            if (segment.wasEdited) {
                if (!row.has("original_posture")) row.put("original_posture", original)
                row.put("manually_labeled", true)
            }
            writer.write(row.toString())
            writer.newLine()
        }
        writer.flush()
        beforeCommit()
        atomic.finishWrite(stream)
    } catch (error: Throwable) {
        atomic.failWrite(stream)
        throw error
    }
}
