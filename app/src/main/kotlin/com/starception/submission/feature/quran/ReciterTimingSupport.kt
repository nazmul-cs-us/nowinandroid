package com.starception.submission.feature.quran

internal data class ReciterTimingSupport(val available: Boolean, val label: String)

/** Capability belongs to a recording ID and Surah, never inferred from a person's name. */
internal fun reciterTimingSupport(reciter: ReciterCatalog.Reciter, coverage: Map<Int, Set<Int>>?, surah: Int?): ReciterTimingSupport {
    val id = reciter.qdcRecordingId ?: return ReciterTimingSupport(false, "Audio only · no ayah highlighting")
    if (coverage == null) return ReciterTimingSupport(false, "Timing availability unverified")
    val timed = coverage[id].orEmpty().intersect(reciter.surahs)
    val available = if (surah == null) timed.isNotEmpty() else surah in timed
    val label = when {
        available && surah != null -> "Ayah-synced for this Surah · ${timed.size}/114 supported"
        available -> "Ayah-synced · ${timed.size}/114 surahs supported"
        surah != null && timed.isNotEmpty() -> "No verified timings for this Surah"
        else -> "No verified ayah timings"
    }
    return ReciterTimingSupport(available, label)
}
