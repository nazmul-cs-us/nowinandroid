package com.starception.submission.feature.prayertimes

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.starception.submission.core.model.deenly.packInsightFields
import com.starception.submission.core.model.deenly.unpackInsightFields
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal object HomeRecommendationSession : DefaultLifecycleObserver {
    private val current = MutableStateFlow(UUID.randomUUID().toString())
    val id: StateFlow<String> by lazy {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        current
    }

    override fun onStart(owner: LifecycleOwner) {
        current.value = UUID.randomUUID().toString()
    }
}

/** Last grounded recommendation for each Home cover page, retained across app launches. */
internal class HomePageRecommendationStore(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("home_page_recommendations_local_record_v2", Context.MODE_PRIVATE),
    )

    fun restore(day: String, state: HomePageGenerationState, contextKey: String = "default", sessionId: String = "",
        rankingContext: NowNudgeKnowledgeRankingContext? = null) {
        (0 until 5 + 5 * KnowledgeSourceKind.entries.size).forEach { slot ->
            val stored = runCatching {
                val fields = unpackInsightFields(preferences.getString("page_$slot", null) ?: return@runCatching null)
                if (fields.size !in 2..3) return@runCatching null
                Triple(fields[0], if (fields.size == 3) fields[1] else "legacy",
                    PreparedInsightReadings.decodeAiCandidate(fields.last()))
            }.getOrNull() ?: return@forEach
            val page = if (slot < 5) slot else (slot - 5) / KnowledgeSourceKind.entries.size
            if (!canRestore(page, stored.third, rankingContext)) return@forEach
            if (state.generated[slot] == null) state.generated[slot] = stored.third
            state.staleSlots[slot] = stored.first != day ||
                stored.second != recommendationContext(slot, contextKey, sessionId)
            // Yesterday's recommendation stays visible while today's turn runs.
            if (stored.first == day && stored.second == recommendationContext(slot, contextKey, sessionId)) {
                state.resolvedSlots[slot] = true
                if (preferences.getBoolean("ranked_$slot", false)) state.rerankAttempted[slot] = true
                if (stored.third.modelGenerated) state.attempted[slot] = true
            }
        }
        for (page in 0..4) {
            if (state.additionalRecommendations[page] != null) continue
            val fields = runCatching { unpackInsightFields(preferences.getString("more_$page", "").orEmpty()) }
                .getOrNull() ?: continue
            if (fields.getOrNull(0) != day || fields.getOrNull(1) != contextKey) continue
            val readings = fields.drop(2).mapNotNull {
                runCatching { PreparedInsightReadings.decodeAiCandidate(it) }.getOrNull()
            }.filter { canRestore(page, it, rankingContext) }.distinctBy(NowNudgeKnowledgeCandidate::sourceId)
            if (readings.isNotEmpty()) state.additionalRecommendations[page] = readings
        }
    }

    private fun canRestore(page: Int, candidate: NowNudgeKnowledgeCandidate,
        rankingContext: NowNudgeKnowledgeRankingContext?): Boolean =
        !HomeRecommendationTopic.forPage(page).excludes("${candidate.topic} ${candidate.nudge.supportingText.orEmpty()}") &&
            (rankingContext == null || candidate.isCurrentInterestRoutine(rankingContext))

    fun save(
        day: String,
        page: Int,
        candidate: NowNudgeKnowledgeCandidate,
        contextKey: String = "default",
        sessionId: String = "",
        rerankAttempted: Boolean = false,
    ) {
        require(page in 0 until 5 + 5 * KnowledgeSourceKind.entries.size)
        val value = packInsightFields(listOf(day, recommendationContext(page, contextKey, sessionId), PreparedInsightReadings.encodeAiCandidate(candidate)))
        val editor = preferences.edit().putString("page_$page", value)
            .putBoolean("ranked_$page", rerankAttempted)
        if (isHomeFeaturedRecommendation(page)) {
            val recent = (listOf(candidate.sourceId) + recentSourceIds(page)).distinct().take(12)
            editor.putString("recent_$page", packInsightFields(recent))
        }
        editor.apply()
    }

    fun recentSourceIds(slot: Int): List<String> = runCatching {
        unpackInsightFields(preferences.getString("recent_$slot", "").orEmpty())
    }.getOrDefault(emptyList())

    fun dismissedReadings(day: String): Set<String> =
        preferences.getStringSet("dismissed_readings", emptySet()).orEmpty().toSet()
            .takeIf { preferences.getString("dismissed_readings_day", null) == day }.orEmpty()

    fun dismissReading(day: String, sourceId: String): Set<String> {
        val dismissed = dismissedReadings(day) + sourceId
        preferences.edit()
            .putString("dismissed_readings_day", day)
            .putStringSet("dismissed_readings", dismissed)
            .apply()
        return dismissed
    }

    fun saveAdditional(day: String, page: Int, readings: List<NowNudgeKnowledgeCandidate>, contextKey: String) {
        require(page in 0..4)
        val value = packInsightFields(listOf(day, contextKey) + readings.map(PreparedInsightReadings::encodeAiCandidate))
        preferences.edit().putString("more_$page", value).apply()
    }

    private fun recommendationContext(slot: Int, contextKey: String, sessionId: String): String =
        if (isHomeFeaturedRecommendation(slot)) "$contextKey|home-session:$sessionId" else contextKey
}
