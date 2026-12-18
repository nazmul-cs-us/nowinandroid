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

package com.starception.submission.feature.prayertimes

import android.content.Context
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import com.starception.submission.core.model.deenly.InsightReadAhead
import com.starception.submission.core.model.deenly.PrayerHadithCandidate
import com.starception.submission.core.model.deenly.packInsightFields
import com.starception.submission.core.model.deenly.unpackInsightFields
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Application-owned preparation; preferences retain both readings across process restarts. */
internal object PreparedInsightReadings {
    private val scope = CoroutineScope(
        SupervisorJob() +
            Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error ->
                // A failed read-ahead must never crash the app; the UI keeps
                // showing the last successful reading or the fallback bank.
                android.util.Log.w("PreparedInsightReadings", "Insight read-ahead failed", error)
            },
    )
    private var prayerCache: InsightReadAhead<PrayerHadithRecommendation>? = null
    private var aiCache: InsightReadAhead<NowNudgeKnowledgeCandidate>? = null

    private fun <T : Any> cache(context: Context, name: String, encode: (T) -> List<String>, decode: (List<String>) -> T): InsightReadAhead<T> {
        val prefs = context.applicationContext.getSharedPreferences("prepared_insight_readings_local_record_v2", Context.MODE_PRIVATE)
        return InsightReadAhead(scope, { packInsightFields(encode(it)) }, { decode(unpackInsightFields(it)) },
            { prefs.getString(name, null) }, { prefs.edit().putString(name, it).apply() })
    }

    fun prayer(context: Context): InsightReadAhead<PrayerHadithRecommendation> = prayerCache ?: cache(context, "prayer_v2", { item: PrayerHadithRecommendation ->
        listOf(item.source.databaseFile, item.source.collection, item.source.hadithNumber.toString(), item.source.text, item.selectedByModel.toString())
    }, { fields ->
        PrayerHadithRecommendation(PrayerHadithCandidate(fields[0], fields[1], fields[2].toInt(), fields[3]), fields[4].toBooleanStrict())
    }).also { prayerCache = it }

    fun ai(context: Context): InsightReadAhead<NowNudgeKnowledgeCandidate> = aiCache ?:
        cache(context, "ai", ::encodeAiFields, ::decodeAiFields).also { aiCache = it }

    /** The Home pager reuses the reader's versioned candidate format. */
    fun encodeAiCandidate(item: NowNudgeKnowledgeCandidate): String = packInsightFields(encodeAiFields(item))

    fun decodeAiCandidate(value: String): NowNudgeKnowledgeCandidate = decodeAiFields(unpackInsightFields(value))

    private fun encodeAiFields(item: NowNudgeKnowledgeCandidate): List<String> {
        val nudge = item.nudge
        return listOf(nudge.id, nudge.action.name, nudge.label, nudge.prayerName.orEmpty(), nudge.actionId,
            nudge.supportingText.orEmpty(), nudge.sourceLabel.orEmpty(), item.sourceId, item.collection, item.topic, item.rankingScore.toString()) +
            when (val target = item.target) {
                is NowNudgeKnowledgeTarget.QuranAyah -> listOf("quran", target.surahNumber.toString(), target.ayahNumber.toString())
                is NowNudgeKnowledgeTarget.Hadith -> listOf("hadith", target.collectionName, target.databaseFile, target.hadithNumber.toString())
                is NowNudgeKnowledgeTarget.FortressDua -> with(target.dua) {
                    listOf("dua", id.toString(), chapterId.toString(), chapterTitle, position.toString(), arabic.orEmpty(),
                        transliteration.orEmpty(), translation.orEmpty(), this.context.orEmpty(), instruction.orEmpty(), note.orEmpty(),
                        postContext.orEmpty(), description.orEmpty(), audioUrl.orEmpty())
                }
            } + listOf("model-generated-v1", item.modelGenerated.toString()) +
            listOfNotNull(item.hadithExcerpt?.let { "hadith-excerpt:$it" },
                item.interestRoutine?.let { "home-interest-routine:${it.name}" },
                "model-ranked-v1".takeIf { item.modelRanked }) +
            com.starception.submission.core.model.data.HadithSourceIdentity.CACHE_REVISION
    }

    private fun decodeAiFields(fields: List<String>): NowNudgeKnowledgeCandidate {
        require(fields.lastOrNull() == com.starception.submission.core.model.data.HadithSourceIdentity.CACHE_REVISION) {
            "Unverified legacy insight cache must be regenerated"
        }
        val target = when (fields[11]) {
            "quran" -> NowNudgeKnowledgeTarget.QuranAyah(fields[12].toInt(), fields[13].toInt())
            "hadith" -> NowNudgeKnowledgeTarget.Hadith(fields[12], fields[13], fields[14].toInt())
            "dua" -> NowNudgeKnowledgeTarget.FortressDua(Dua(fields[12].toInt(), fields[13].toInt(), fields[14], fields[15].toInt(),
                fields[16], fields[17], fields[18], fields[19], fields[20], fields[21], fields[22], fields[23], fields[24].ifEmpty { null }))
            else -> error("Unknown insight destination")
        }
        val metadataIndex = when (target) {
            is NowNudgeKnowledgeTarget.QuranAyah -> 14
            is NowNudgeKnowledgeTarget.Hadith -> 15
            is NowNudgeKnowledgeTarget.FortressDua -> 25
        }
        val excerpt = fields.getOrNull(metadataIndex + 2)?.takeIf { it.startsWith("hadith-excerpt:") }
            ?.removePrefix("hadith-excerpt:")?.takeIf { it.isNotBlank() && it in fields[5] }
        val routine = fields.drop(metadataIndex + 2).firstOrNull { it.startsWith("home-interest-routine:") }
            ?.removePrefix("home-interest-routine:")?.let { name ->
                requireNotNull(HomeInterestRoutine.entries.firstOrNull { it.name == name }) { "Unsupported Interests routine" }
            }
        return NowNudgeKnowledgeCandidate(DeenlyNudge(fields[0], DeenlyNudgeAction.valueOf(fields[1]), fields[2],
            fields[3].ifEmpty { null }, fields[4], fields[5].ifEmpty { null }, fields[6].ifEmpty { null }),
            target, fields[7], fields[8], fields[9], fields[10].toFloat(),
            modelGenerated = fields.getOrNull(metadataIndex) == "model-generated-v1" && fields.getOrNull(metadataIndex + 1) == "true",
            hadithExcerpt = excerpt, interestRoutine = routine,
            modelRanked = "model-ranked-v1" in fields.drop(metadataIndex + 2),
        )
    }
}
