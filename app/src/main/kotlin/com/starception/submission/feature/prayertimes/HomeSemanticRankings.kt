package com.starception.submission.feature.prayertimes

import android.content.Context
import com.starception.submission.BuildConfig
import java.time.DayOfWeek
import java.time.LocalDate

/** Offline order exported from the audited semantic head. No model-authored passage text. */
internal class HomeSemanticRankings private constructor(private val entries: Map<String, List<Entry>>) {
    data class Entry(val id: String, val fingerprint: String) {
        val kind = when {
            id.startsWith("fortress-dua-") -> KnowledgeSourceKind.DUA
            id.startsWith("quran-") -> KnowledgeSourceKind.SURAH
            else -> KnowledgeSourceKind.HADITH
        }
    }

    fun route(page: Int, day: LocalDate, context: NowNudgeKnowledgeRankingContext, kind: KnowledgeSourceKind): String? {
        val routine = context.interestRoutine
        if (kind == KnowledgeSourceKind.DUA && routine != null && page in setOf(0, 1, 4)) {
            return "guidance/${routine.name.lowercase()}"
        }
        return when (page) {
            0, 1 -> {
                val prayer = when (val name = context.homePrayerName) {
                    "zuhr", "dhuhr", "jummah" -> if (day.dayOfWeek == DayOfWeek.FRIDAY) "friday" else "dhuhr"
                    "fajr", "asr", "maghrib", "isha" -> name
                    else -> return null
                }
                if (page == 0) "prayer/$prayer" else "salah/$prayer"
            }
            3 -> "qibla/qibla"
            4 -> if (routine == null) "guidance/midday" else "guidance/${routine.name.lowercase()}"
            else -> null // Today's Reading stays bound to the saved Surah.
        }
    }

    fun forKind(route: String, kind: KnowledgeSourceKind) = entries[route].orEmpty().filter { it.kind == kind }

    companion object {
        val enabled = BuildConfig.DEBUG && BuildConfig.FLAVOR == "demo"
        const val VERSION = "semantic-b1be1fb819fd"

        fun read(context: Context): HomeSemanticRankings {
            val rows = context.assets.open("home_semantic.tsv").bufferedReader().useLines { lines ->
                lines.map { line ->
                    val (route, id, hash) = line.split('\t')
                    route to Entry(id, hash)
                }.groupBy({ it.first }, { it.second })
            }
            return HomeSemanticRankings(rows)
        }
    }
}
