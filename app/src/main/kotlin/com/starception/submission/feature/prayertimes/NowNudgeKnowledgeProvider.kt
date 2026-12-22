/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package com.starception.submission.feature.prayertimes

import com.starception.submission.core.model.deenly.InsightSearchProgress
import android.content.Context
import android.content.SharedPreferences
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.duadatabase.DuaRepository
import com.starception.submission.core.hadithdatabase.HadithCollectionMetadata
import com.starception.submission.core.hadithdatabase.HadithDatabase
import com.starception.submission.core.hadithdatabase.HadithEntity
import com.starception.submission.core.hadithdatabase.HadithRepository
import com.starception.submission.core.model.data.BukhariBooks
import com.starception.submission.core.model.data.ShamayelBooks
import com.starception.submission.core.model.deenly.DeenlyActionIds
import com.starception.submission.core.model.deenly.DeenlyActivity
import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import com.starception.submission.core.model.deenly.DeenlyNudgeCandidate
import com.starception.submission.core.model.deenly.DeenlyRankingContext
import com.starception.submission.core.model.deenly.DeenlyRankingSignals
import com.starception.submission.core.model.deenly.IslamicContentSource
import com.starception.submission.core.model.deenly.IslamicQuizDifficulty
import com.starception.submission.core.model.deenly.IslamicQuizQuestion
import com.starception.submission.core.model.deenly.rankDeenlyNudges
import com.starception.submission.core.qurandatabase.QuranTranslationRepository
import com.starception.submission.download.AssetRepository
import androidx.sqlite.db.SimpleSQLiteQuery
import com.starception.submission.ml.DeenlyKnowledgeDecision
import com.starception.submission.ml.DeenlyKnowledgeModel
import com.starception.submission.ml.DeenlyKnowledgeTask
import com.starception.submission.ml.DeenlySourceEnvelope
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.starception.submission.core.model.deenly.GroundedReadingChoice

internal sealed interface NowNudgeKnowledgeTarget {
    data class QuranAyah(
        val surahNumber: Int,
        val ayahNumber: Int,
    ) : NowNudgeKnowledgeTarget

    data class Hadith(
        val collectionName: String,
        val databaseFile: String,
        val hadithNumber: Int,
    ) : NowNudgeKnowledgeTarget

    data class FortressDua(val dua: Dua) : NowNudgeKnowledgeTarget
}

internal enum class KnowledgeSourceKind(val label: String) {
    SURAH("Surah"),
    HADITH("Hadith"),
    DUA("Dua");

    fun matches(target: NowNudgeKnowledgeTarget): Boolean = when (this) {
        SURAH -> target is NowNudgeKnowledgeTarget.QuranAyah
        HADITH -> target is NowNudgeKnowledgeTarget.Hadith
        DUA -> target is NowNudgeKnowledgeTarget.FortressDua
    }
}

internal data class GroundedKnowledgeSource(
    val id: String,
    val collection: String,
    val reference: String,
    val topic: String,
    val sourceText: String,
    val target: NowNudgeKnowledgeTarget,
)

internal data class NowNudgeKnowledgeCandidate(
    val nudge: DeenlyNudge,
    val target: NowNudgeKnowledgeTarget,
    val sourceId: String,
    val collection: String,
    val topic: String,
    val rankingScore: Float,
    val quizQuestion: IslamicQuizQuestion? = null,
    val modelGenerated: Boolean = false,
    val hadithExcerpt: String? = null,
    val interestRoutine: HomeInterestRoutine? = null,
    val modelRanked: Boolean = false,
)

internal data class NowNudgeKnowledgeRankingContext(
    val nowMinute: Int = 0,
    val nowEpochMillis: Long = System.currentTimeMillis(),
    val currentPrayer: String? = null,
    val nextPrayer: String? = null,
    val completedPrayerCount: Int = 0,
    val activity: DeenlyActivity = DeenlyActivity.UNKNOWN,
    val isMediaPlaying: Boolean = false,
    val hasVerifiedLocation: Boolean = false,
    val dismissedNudgeIds: Set<String> = emptySet(),
    val routinePrayerSchedule: HomeRoutinePrayerSchedule? = null,
)

internal data class KnowledgeEngagementSnapshot(
    val impressionsToday: Int = 0,
    val minutesSinceLastShown: Int? = null,
    val collectionOpenedCount: Int = 0,
    val collectionDismissedCount: Int = 0,
) {
    val affinity: Float
        get() = (collectionOpenedCount + 1f) /
            (collectionOpenedCount + collectionDismissedCount + 2f)
}

internal interface KnowledgeEngagementStore {
    fun snapshot(
        source: GroundedKnowledgeSource,
        date: LocalDate,
        nowEpochMillis: Long,
    ): KnowledgeEngagementSnapshot

    fun recordImpression(candidate: NowNudgeKnowledgeCandidate, date: LocalDate, nowEpochMillis: Long)
    fun recordOpened(candidate: NowNudgeKnowledgeCandidate)
    fun recordDismissed(candidate: NowNudgeKnowledgeCandidate)
}

private object EmptyKnowledgeEngagementStore : KnowledgeEngagementStore {
    override fun snapshot(
        source: GroundedKnowledgeSource,
        date: LocalDate,
        nowEpochMillis: Long,
    ) = KnowledgeEngagementSnapshot()

    override fun recordImpression(
        candidate: NowNudgeKnowledgeCandidate,
        date: LocalDate,
        nowEpochMillis: Long,
    ) = Unit

    override fun recordOpened(candidate: NowNudgeKnowledgeCandidate) = Unit
    override fun recordDismissed(candidate: NowNudgeKnowledgeCandidate) = Unit
}

internal fun interface GroundedKnowledgeSourceLoader {
    suspend fun load(date: LocalDate, variation: Int): GroundedKnowledgeSource?

    suspend fun rankedHomeSources(entries: List<HomeSemanticRankings.Entry>): List<GroundedKnowledgeSource> = emptyList()

    suspend fun quranSurah(surahNumber: Int): GroundedKnowledgeSource? = null

    suspend fun interestDuas(chapterId: Int): List<GroundedKnowledgeSource> = emptyList()

    suspend fun search(query: String, limit: Int): List<GroundedKnowledgeSource> = emptyList()

    suspend fun searchForKind(
        query: String,
        limit: Int,
        kind: KnowledgeSourceKind,
        accept: (GroundedKnowledgeSource) -> Boolean = { true },
    ): List<GroundedKnowledgeSource> =
        search(query, limit).filter { kind.matches(it.target) && accept(it) }
}

internal fun interface KnowledgeDecisionGenerator {
    suspend fun generate(
        task: DeenlyKnowledgeTask,
        source: DeenlySourceEnvelope,
    ): DeenlyKnowledgeDecision?
    suspend fun selectReading(situation: String, candidates: List<GroundedReadingChoice>): String? = null
}

/**
 * Turns one immutable database record into a grounded Now Nudge.
 *
 * The model may supply the title. If it is unavailable or invalid, a neutral title is built from
 * database metadata. The model never supplies the body, citation, identifier, or destination;
 * those values stay attached to the exact record selected by [GroundedKnowledgeSourceLoader].
 */
internal class NowNudgeKnowledgeProvider(
    private val sourceLoader: GroundedKnowledgeSourceLoader,
    private val decisionGenerator: KnowledgeDecisionGenerator,
    private val engagementStore: KnowledgeEngagementStore = EmptyKnowledgeEngagementStore,
    private val semantic: Lazy<HomeSemanticRankings>? = null,
) {
    suspend fun load(
        date: LocalDate,
        variation: Int = 0,
        appSituation: String? = null,
        query: String? = null,
        rankingContext: NowNudgeKnowledgeRankingContext = NowNudgeKnowledgeRankingContext(),
        task: DeenlyKnowledgeTask = DeenlyKnowledgeTask.KNOWLEDGE,
        requiredSurahNumber: Int? = null,
        sourceKind: KnowledgeSourceKind? = null,
        excludedSourceIds: Set<String> = emptySet(),
        generateHeading: Boolean = true,
        requiredTopic: HomeRecommendationTopic? = null,
        recentHomeSourceIds: List<String> = emptyList(),
        preferTimelyInterests: Boolean = false,
        rerankForHome: Boolean = false,
        homePage: Int? = null,
        onProgress: suspend (InsightSearchProgress) -> Unit = {},
    ): NowNudgeKnowledgeCandidate? {
        val requestedRoutine = rankingContext.interestRoutine.takeIf {
            preferTimelyInterests && task == DeenlyKnowledgeTask.KNOWLEDGE &&
                requiredSurahNumber == null && (sourceKind == null || sourceKind == KnowledgeSourceKind.DUA)
        }
        var selectedRoutine: HomeInterestRoutine? = null
        var semanticOrder = emptyMap<String, Int>()
        val sources = withContext(Dispatchers.IO) {
            if (homePage != null && semantic != null && sourceKind != null && requiredSurahNumber == null &&
                task == DeenlyKnowledgeTask.KNOWLEDGE && !generateHeading
            ) {
                val index = semantic.value
                val route = index.route(homePage, date, rankingContext, sourceKind)
                val entries = route?.let { index.forKind(it, sourceKind) }.orEmpty()
                if (entries.isNotEmpty()) {
                    val available = entries.filterNot { entry ->
                        entry.id in excludedSourceIds || "model-knowledge-$date-${entry.id}" in rankingContext.dismissedNudgeIds
                    }.sortedBy { it.id in recentHomeSourceIds }
                    semanticOrder = available.mapIndexed { position, entry -> entry.id to position }.toMap()
                    val options = requestedRoutine?.let { routine ->
                        selectedRoutine = routine
                        sourceLoader.interestDuas(routine.chapterId).filter { source ->
                            val dua = (source.target as? NowNudgeKnowledgeTarget.FortressDua)?.dua
                            dua != null && routine.accepts(dua)
                        }
                    } ?: sourceLoader.rankedHomeSources(available)
                    val hashes = available.associate { it.id to it.fingerprint }
                    return@withContext options.filter { source ->
                        sourceKind.matches(source.target) && hashes[source.id] == source.sourceText.sha256()
                    }
                }
            }
            val routineSources = requestedRoutine?.let { routine ->
                val available = try { sourceLoader.interestDuas(routine.chapterId) }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { emptyList() }
                available.filter { source ->
                    val dua = (source.target as? NowNudgeKnowledgeTarget.FortressDua)?.dua
                    dua != null && routine.accepts(dua) && source.id !in excludedSourceIds
                }.distinctBy(GroundedKnowledgeSource::id)
            }.orEmpty()
            if (routineSources.isNotEmpty()) {
                selectedRoutine = requestedRoutine
                routineSources
            } else if (requiredSurahNumber != null) {
                listOfNotNull(sourceLoader.quranSurah(requiredSurahNumber)).filter {
                    (it.target as? NowNudgeKnowledgeTarget.QuranAyah)?.surahNumber == requiredSurahNumber
                }
            } else if (requiredTopic != null && sourceKind != null) {
                val contextualQueries = requiredTopic.contextualQueries(date, rankingContext)
                suspend fun searchTopic(skippedSources: Set<String>): List<GroundedKnowledgeSource> {
                    val collected = mutableListOf<GroundedKnowledgeSource>()
                    var foundContextual = false
                    for (topicQuery in (contextualQueries + requiredTopic.queries).distinct()) {
                        if (topicQuery !in contextualQueries && foundContextual) break
                        val matches = sourceLoader.searchForKind(topicQuery, QUERY_SEARCH_LIMIT, sourceKind) {
                            it.id !in skippedSources && it.id !in excludedSourceIds && requiredTopic.matchesNow(it, date, rankingContext) &&
                                (!preferTimelyInterests || timelyDuaEligible(it, rankingContext)) &&
                                (topicQuery !in contextualQueries ||
                                    containsWordBoundary("${it.topic} ${it.sourceText}".lowercase().replace('’', '\''), topicQuery))
                        }
                        // Prayer query order encodes priority (Friday before
                        // generic Dhuhr). Don't let a later fallback dilute it.
                        if (requiredTopic == HomeRecommendationTopic.PRAYER && topicQuery in contextualQueries && matches.isNotEmpty()) return matches
                        collected += matches
                        // Prefer an exact timely pool. Otherwise compare all
                        // eligible topic queries instead of the first SQL hit list.
                        if (topicQuery in contextualQueries && matches.isNotEmpty()) foundContextual = true
                    }
                    return collected.distinctBy(GroundedKnowledgeSource::id).take(48)
                }
                val exclusions = listOf(recentHomeSourceIds.toSet(), recentHomeSourceIds.take(1).toSet(), emptySet())
                var matches = emptyList<GroundedKnowledgeSource>()
                for (excluded in exclusions.distinct()) {
                    matches = searchTopic(excluded)
                    if (matches.isNotEmpty()) break
                }
                matches
            } else buildList {
                query?.takeIf(String::isNotBlank)?.let { searchQuery ->
                    if (sourceKind == null) addAll(sourceLoader.search(searchQuery, QUERY_SEARCH_LIMIT))
                    else {
                        val matches = sourceLoader.searchForKind(searchQuery, QUERY_SEARCH_LIMIT, sourceKind)
                            .filterNot { it.id in excludedSourceIds }
                        addAll(if (matches.isEmpty() && sourceKind == KnowledgeSourceKind.DUA) {
                            sourceLoader.searchForKind("Allah", QUERY_SEARCH_LIMIT, sourceKind)
                        } else matches)
                    }
                }
                val poolSize = if (query.isNullOrBlank()) {
                    KNOWLEDGE_CANDIDATE_POOL_SIZE
                } else {
                    QUERY_CANDIDATE_POOL_SIZE
                }
                val needsDailySources = sourceKind == null || (isEmpty() && sourceKind != KnowledgeSourceKind.DUA)
                repeat(if (needsDailySources) poolSize else 0) { offset ->
                    onProgress(InsightSearchProgress(
                        title = "Finding your next reading",
                        detail = "Reading downloaded Quran and Hadith passages…",
                        completed = offset,
                        total = poolSize,
                        sources = map { it.collection }.distinct(),
                        determinate = true,
                    ))
                    sourceLoader.load(date, variation + offset)?.let(::add)
                    onProgress(InsightSearchProgress(
                        title = "Comparing source passages",
                        detail = "${distinctBy(GroundedKnowledgeSource::id).size} unique source candidates found so far.",
                        completed = offset + 1,
                        total = poolSize,
                        sources = map { it.collection }.distinct(),
                        determinate = true,
                    ))
                }
            }.filter { it.id !in excludedSourceIds && (sourceKind == null || sourceKind.matches(it.target)) &&
                (!preferTimelyInterests || timelyDuaEligible(it, rankingContext)) }
                .distinctBy(GroundedKnowledgeSource::id)
        }
        fun rank(context: NowNudgeKnowledgeRankingContext): List<RankedKnowledgeSource> {
            val matches = rankSources(date, sources, context, query.takeIf { selectedRoutine == null && requiredTopic == null })
            return if (matches.isEmpty() && (sourceKind != null || requiredSurahNumber != null)) {
                rankSources(date, sources, context)
            } else matches
        }
        val rankedSources = rank(rankingContext).let { ranked ->
            if (semanticOrder.isEmpty()) ranked else ranked.sortedBy { semanticOrder.getValue(it.source.id) }
        }
        fun select(ranked: List<RankedKnowledgeSource>) =
            ranked.firstOrNull { it.source.id !in recentHomeSourceIds }
                ?: ranked.maxByOrNull { recentHomeSourceIds.indexOf(it.source.id) }
        val deterministic = select(rankedSources)
            // Dismissals are honored until the current candidate window is
            // exhausted. At that point prefer a fresh ranking over returning
            // no model turn and leaving the bot with nothing to present.
            ?: rankingContext.dismissedNudgeIds
                .takeIf { requiredTopic == null && it.isNotEmpty() }
                ?.let {
                    select(rank(rankingContext.copy(dismissedNudgeIds = emptySet())))
                }
            ?: return null
        val eligible = rankedSources.filter { it.source.id !in recentHomeSourceIds }
            .ifEmpty { rankedSources.sortedByDescending { recentHomeSourceIds.indexOf(it.source.id) } }.take(3)
        val selection = if (semanticOrder.isEmpty() && rerankForHome && task == DeenlyKnowledgeTask.KNOWLEDGE && selectedRoutine == null &&
            requiredSurahNumber == null && eligible.size > 1) {
            try {
                withTimeoutOrNull(15_000L) { decisionGenerator.selectReading(appSituation.orEmpty(), eligible.map {
                    GroundedReadingChoice(it.source.id, it.source.reference, it.source.topic, it.source.sourceText)
                }) }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { null }
        } else null
        val rankedSource = eligible.firstOrNull { it.source.id == selection } ?: deterministic
        val modelSelected = selection != null && eligible.any { it.source.id == selection }
        val source = rankedSource.source
        if (task == DeenlyKnowledgeTask.KNOWLEDGE && !generateHeading) {
            if (semanticOrder.isNotEmpty()) android.util.Log.d("HomeSemantic", "page=$homePage source=${source.id}")
            return buildCandidate(date, source, decision = null, rankingScore = rankedSource.score,
                interestRoutine = selectedRoutine).copy(modelRanked = modelSelected || semanticOrder.isNotEmpty())
        }
        val envelope = DeenlySourceEnvelope(
            collection = source.collection,
            reference = source.reference,
            topic = source.topic,
            appSituation = appSituation,
            sourceText = source.sourceText,
            sourceTextSha256 = source.sourceText.sha256(),
        )
        if (task == DeenlyKnowledgeTask.ANSWER) {
            rankedSources.take(14).forEach { ranked ->
                android.util.Log.i(
                    "NowNudgeAnswer",
                    "cand=${ranked.source.id} overlap=${ranked.source.queryMatch(query)} " +
                        "score=${ranked.score} len=${ranked.sourceTextLength}",
                )
            }
            // A typed question is answered best by the source that actually
            // overlaps the question's terms; the general ranker score cannot
            // tell a matching narration from the daily rotation. Within a tier
            // the CONCISE source goes first: the answering model only ever
            // sees a passage's opening, so a one-sentence hadith extracts far
            // better than a 14k-char narration.
            //
            // For Prophet-attribute questions, sources that STATE a
            // preference directly ("The food the Messenger of Allah liked
            // best was tharid") outrank the overlap tiers entirely: the
            // shortest full-overlap sources are usually food-etiquette
            // narrations ("never criticized any food ... if he liked it"),
            // and letting them win the length tie-breaker fills every
            // attempt slot before the real preference narrations are tried.
            val preferenceQuestion = isProphetAttributeQuestion(query)
            val overlapOrdered = rankedSources
                .sortedWith(
                    compareByDescending<RankedKnowledgeSource> { ranked ->
                        if (
                            preferenceQuestion &&
                            containsDirectPreferenceStatement(ranked.source.sourceText) &&
                            ranked.source.queryMatch(query) >= DIRECT_PREFERENCE_PROMOTION_MIN_OVERLAP
                        ) {
                            1
                        } else {
                            0
                        }
                    }.thenByDescending { it.source.queryMatch(query) }
                        .thenBy { it.sourceTextLength }
                        .thenByDescending { it.score },
                )
            // Stratified coverage: literal full-overlap matches go first, but
            // the strongest PARTIAL matches always keep their own attempts.
            // Lexical overlap cannot tell "liked the food" (etiquette) from
            // "loved halwa and honey" (the actual answer, which never says
            // "food"); reserving partial-match slots is what guarantees the
            // answer family is tried instead of four near-miss literal hits.
            val topOverlap = overlapOrdered.firstOrNull()?.source?.queryMatch(query) ?: 0f
            val fullMatches = overlapOrdered
                .filter { it.source.queryMatch(query) >= topOverlap - 0.01f }
                .take(ANSWER_SOURCE_ATTEMPTS)
            val partialMatches = overlapOrdered
                .filter { it.source.queryMatch(query) < topOverlap - 0.01f }
                .take(ANSWER_PARTIAL_ATTEMPTS)
            // Prophet-attribute questions ("the Prophet's favourite food") try
            // sources that state preferences directly — from any hadith
            // collection — before narrations that merely match the query
            // tokens.
            val answerAttempts = orderAnswerAttempts(fullMatches + partialMatches, query)
            android.util.Log.i(
                "NowNudgeAnswer",
                "attempts=" + answerAttempts.joinToString {
                    "${it.source.id}(${it.source.queryMatch(query)})"
                },
            )
            return answerFromSources(
                date = date,
                // The answering model quotes short passages reliably (92% on
                // concise sources) and degrades on long ones. Keep the ranked
                // relevance order first and use brevity only as a tie-breaker,
                // so a more relevant hadith beats a short generic ayah.
                sources = answerAttempts,
                userQuestion = query.orEmpty(),
                fallback = {
                    buildCandidate(
                        date = date,
                        source = source,
                        decision = decisionGenerator.generate(DeenlyKnowledgeTask.KNOWLEDGE, envelope),
                        rankingScore = rankedSource.score,
                    )
                },
            )
        }
        onProgress(InsightSearchProgress(
            title = "Preparing your suggestion",
            detail = "Working from ${source.reference}. The passage and citation come directly from your downloaded source.",
            sources = listOf(source.collection),
            previewText = source.sourceText,
        ))
        val decision = decisionGenerator.generate(task, envelope)
        return when {
            task == DeenlyKnowledgeTask.QUESTION && decision is DeenlyKnowledgeDecision.GroundedQuestion &&
                decision.isGroundedIn(source.sourceText) -> buildGroundedQuestionCandidate(
                date = date,
                source = source,
                decision = decision,
                rankingScore = rankedSource.score,
            )
            // When the model's question does not validate, present the source
            // itself as a knowledge card instead of the old "which collection
            // records this" quiz fallback — asking where a passage comes from
            // is rarely interesting and reads as a trivia chore.
            task == DeenlyKnowledgeTask.QUESTION -> buildCandidate(
                date = date,
                source = source,
                decision = null,
                rankingScore = rankedSource.score,
            )
            else -> buildCandidate(
                date = date,
                source = source,
                decision = decision,
                rankingScore = rankedSource.score,
                interestRoutine = selectedRoutine,
            )
        }
    }

    /** Add presentation text to an already-ranked reading without retrieving its source again. */
    suspend fun addHeading(candidate: NowNudgeKnowledgeCandidate, appSituation: String?): NowNudgeKnowledgeCandidate {
        val isHadith = candidate.target is NowNudgeKnowledgeTarget.Hadith
        if (candidate.modelGenerated && (!isHadith || candidate.hadithExcerpt != null)) return candidate
        val text = candidate.nudge.supportingText?.takeIf(String::isNotBlank) ?: return candidate
        val reference = candidate.nudge.sourceLabel ?: return candidate
        val modelText = if (isHadith) (homeHadithTeachingPreview(text) ?: homeHadithBody(text))
            .replace(Regex("\\s+"), " ") else text
        if (modelText.isBlank()) return candidate
        val decision = decisionGenerator.generate(
            DeenlyKnowledgeTask.KNOWLEDGE,
            DeenlySourceEnvelope(
                collection = candidate.collection,
                reference = reference,
                topic = candidate.topic,
                appSituation = appSituation,
                userQuestion = if (isHadith) "Which exact words express the main teaching or reported action? Use a complete thought. Omit the narrator chain, introduction, and compiler commentary." else null,
                sourceText = modelText,
                sourceTextSha256 = modelText.sha256(),
            ),
        ) as? DeenlyKnowledgeDecision.Knowledge ?: return candidate
        val heading = decision.title.replace(Regex("\\s+"), " ").trim().take(MAX_TITLE_CHARS).trim()
        if (heading.isEmpty()) return candidate
        val excerpt = if (isHadith) decision.evidence?.let { verifiedHomeHadithExcerpt(text, it) } else null
        return candidate.copy(
            nudge = if (candidate.modelGenerated) candidate.nudge else candidate.nudge.copy(label = heading),
            modelGenerated = true,
            hadithExcerpt = excerpt,
        )
    }

    /**
     * Answers the typed question from the ordered retrieved sources.
     *
     * Each attempt hands the model one immutable source and accepts only an exact
     * quote. A low-quality grounded answer (a verbose clause grasped from a
     * merely token-matching source) does NOT stop the search: the turn keeps
     * trying and remembers the best answer by [groundedAnswerQuality]. A good
     * answer — a compact span that a preference verb directly introduces — stops
     * immediately so the turn still costs one model run in the common case.
     * When every attempt is exhausted without a grounded answer the caller falls
     * back to the verbatim source card so the user always sees a grounded result.
     */
    private suspend fun answerFromSources(
        date: LocalDate,
        sources: List<RankedKnowledgeSource>,
        userQuestion: String,
        fallback: suspend () -> NowNudgeKnowledgeCandidate?,
    ): NowNudgeKnowledgeCandidate? {
        val question = userQuestion.trim()
        if (question.isEmpty()) return fallback()
        var bestRanked: RankedKnowledgeSource? = null
        var bestDecision: DeenlyKnowledgeDecision.GroundedAnswer? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (ranked in sources) {
            val source = ranked.source
            val decision = decisionGenerator.generate(
                task = DeenlyKnowledgeTask.ANSWER,
                source = DeenlySourceEnvelope(
                    collection = source.collection,
                    reference = source.reference,
                    topic = source.topic,
                    userQuestion = question,
                    sourceText = source.sourceText,
                    sourceTextSha256 = source.sourceText.sha256(),
                ),
            )
            if (decision is DeenlyKnowledgeDecision.GroundedAnswer) {
                val score = groundedAnswerQuality(
                    answer = decision.answer,
                    evidence = decision.evidence,
                    source = source,
                    query = question,
                )
                android.util.Log.i(
                    "NowNudgeAnswer",
                    "grounded=${source.id} score=$score answer=${decision.answer.take(48)}",
                )
                if (score > bestScore) {
                    bestScore = score
                    bestRanked = ranked
                    bestDecision = decision
                }
                // A compact span alone is not enough for a preference
                // question: "if he liked it" quotes cleanly from an etiquette
                // narration while answering nothing. The early stop requires
                // a preference verb to introduce the answer span; anything
                // else keeps the turn searching for a source that actually
                // states the preference.
                val earlyStopWorthy = score >= GOOD_ANSWER_SCORE &&
                    (
                        !isProphetAttributeQuestion(question) ||
                            isPreferenceAdjacentAnswer(decision.answer, decision.evidence)
                        )
                if (earlyStopWorthy) {
                    return buildAnswerCandidate(
                        date = date,
                        source = source,
                        decision = decision,
                        rankingScore = ranked.score,
                    )
                }
            }
        }
        val ranked = bestRanked ?: return fallback()
        val decision = bestDecision ?: return fallback()
        return buildAnswerCandidate(
            date = date,
            source = ranked.source,
            decision = decision,
            rankingScore = ranked.score,
        )
    }

    fun recordImpression(
        candidate: NowNudgeKnowledgeCandidate,
        date: LocalDate,
        nowEpochMillis: Long = System.currentTimeMillis(),
    ) = engagementStore.recordImpression(candidate, date, nowEpochMillis)

    fun recordOpened(candidate: NowNudgeKnowledgeCandidate) =
        engagementStore.recordOpened(candidate)

    fun recordDismissed(candidate: NowNudgeKnowledgeCandidate) =
        engagementStore.recordDismissed(candidate)

    private fun rankSources(
        date: LocalDate,
        sources: List<GroundedKnowledgeSource>,
        context: NowNudgeKnowledgeRankingContext,
        query: String? = null,
    ): List<RankedKnowledgeSource> {
        val typedQuery = query?.takeIf(String::isNotBlank)
        val eligibleSources = if (typedQuery == null) {
            sources
        } else {
            sources.filter { it.queryMatch(typedQuery) > 0f }
        }
        val byNudgeId = eligibleSources.associateBy { source -> source.nudgeId(date) }
        return rankDeenlyNudges(
            candidates = eligibleSources.map { source ->
                val engagement = engagementStore.snapshot(
                    source = source,
                    date = date,
                    nowEpochMillis = context.nowEpochMillis,
                )
                DeenlyNudgeCandidate(
                    nudge = DeenlyNudge(
                        id = source.nudgeId(date),
                        action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                        label = source.topic,
                        actionId = DeenlyActionIds.LEARNING_OPEN_KNOWLEDGE,
                    ),
                    signals = DeenlyRankingSignals(
                        basePriority = 0.5f,
                        contextMatch = typedQuery
                            ?.let(source::queryMatch)
                            ?: source.contextMatch(context),
                        userAffinity = engagement.affinity,
                        freshness = engagement.minutesSinceLastShown
                            ?.let { (it / MINUTES_FOR_FULL_FRESHNESS).coerceIn(0f, 1f) }
                            ?: 1f,
                        expectedCompletion = source.expectedCompletion(),
                    ),
                    minutesSinceLastShown = engagement.minutesSinceLastShown,
                    impressionsToday = engagement.impressionsToday,
                )
            },
            context = DeenlyRankingContext(
                isMediaPlaying = context.isMediaPlaying,
                dismissedNudgeIds = context.dismissedNudgeIds,
            ),
        ).mapNotNull { ranked ->
            byNudgeId[ranked.candidate.nudge.id]?.let { source ->
                RankedKnowledgeSource(source = source, score = ranked.score)
            }
        }
    }

    companion object {
        fun create(
            context: Context,
            assetRepository: AssetRepository,
            duaRepository: DuaRepository,
        ): NowNudgeKnowledgeProvider {
            val appContext = context.applicationContext
            val model = DeenlyKnowledgeModel(appContext)
            return NowNudgeKnowledgeProvider(
                sourceLoader = AndroidGroundedKnowledgeSourceLoader(
                    context = appContext,
                    assetRepository = assetRepository,
                    duaRepository = duaRepository,
                ),
                decisionGenerator = object : KnowledgeDecisionGenerator {
                    override suspend fun generate(task: DeenlyKnowledgeTask, source: DeenlySourceEnvelope) = model.generate(task, source)
                    override suspend fun selectReading(situation: String, candidates: List<GroundedReadingChoice>) = model.selectHomeReading(situation, candidates)
                },
                engagementStore = AndroidKnowledgeEngagementStore(appContext),
                semantic = if (HomeSemanticRankings.enabled) lazy { HomeSemanticRankings.read(appContext) } else null,
            )
        }

        internal fun buildCandidate(
            date: LocalDate,
            source: GroundedKnowledgeSource,
            decision: DeenlyKnowledgeDecision?,
            rankingScore: Float = 0f,
            interestRoutine: HomeInterestRoutine? = null,
        ): NowNudgeKnowledgeCandidate {
            val title = (decision as? DeenlyKnowledgeDecision.Knowledge)
                ?.title
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.take(MAX_TITLE_CHARS)
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: interestRoutine?.title ?: source.fallbackTitle()
            return NowNudgeKnowledgeCandidate(
                nudge = DeenlyNudge(
                    id = source.nudgeId(date),
                    action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                    label = title,
                    actionId = DeenlyActionIds.LEARNING_OPEN_KNOWLEDGE,
                    supportingText = source.sourceText,
                    sourceLabel = source.reference,
                ),
                target = source.target,
                sourceId = source.id,
                collection = source.collection,
                topic = source.topic,
                rankingScore = rankingScore,
                modelGenerated = decision is DeenlyKnowledgeDecision.Knowledge,
                interestRoutine = interestRoutine,
            )
        }

        internal fun buildGroundedQuestionCandidate(
            date: LocalDate,
            source: GroundedKnowledgeSource,
            decision: DeenlyKnowledgeDecision.GroundedQuestion,
            rankingScore: Float = 0f,
        ): NowNudgeKnowledgeCandidate {
            require(decision.isGroundedIn(source.sourceText)) {
                "A generated question must be grounded in the immutable source text"
            }
            val correctOption = decision.options.indexOf(decision.answer)
            val question = IslamicQuizQuestion(
                id = "model-global-question-$date-${source.id}",
                prompt = decision.question,
                options = decision.options,
                correctOption = correctOption,
                explanation = "${decision.answer}. Evidence: \u201c${decision.evidence}\u201d",
                sourceLabel = source.reference,
                sourceUrl = source.sourceUrl(),
                sourceCollection = source.contentSource(),
                sourceReference = source.reference,
                difficulty = decision.questionKind.toDifficulty(),
                topic = source.topic,
                sourceText = source.sourceText,
                sourceTextSha256 = source.sourceText.sha256(),
            )
            return NowNudgeKnowledgeCandidate(
                nudge = DeenlyNudge(
                    id = "model-global-question-$date-${source.id}",
                    action = DeenlyNudgeAction.PLAY_QUIZ,
                    label = decision.question,
                    actionId = DeenlyActionIds.LEARNING_START_QUIZ,
                    supportingText = decision.options.joinToString(separator = "  \u2022  "),
                    sourceLabel = "Tap to answer",
                ),
                target = source.target,
                sourceId = source.id,
                collection = source.collection,
                topic = source.topic,
                rankingScore = rankingScore,
                quizQuestion = question,
                modelGenerated = true,
            )
        }

        /**
         * A grounded direct answer: the label is neutral metadata (never model
         * generated), the supporting text leads with the verified quote and
         * follows with the complete verbatim source, and the citation remains
         * the exact database reference so the card opens the real record.
         */
        internal fun buildAnswerCandidate(
            date: LocalDate,
            source: GroundedKnowledgeSource,
            decision: DeenlyKnowledgeDecision.GroundedAnswer,
            rankingScore: Float = 0f,
        ): NowNudgeKnowledgeCandidate {
            val answerTopic = source.topic
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(MAX_TITLE_CHARS)
                .trim()
            return NowNudgeKnowledgeCandidate(
                nudge = DeenlyNudge(
                    id = "model-answer-$date-${source.id}",
                    action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                    label = if (answerTopic.isNotEmpty()) "About $answerTopic" else "Your question",
                    actionId = DeenlyActionIds.LEARNING_OPEN_KNOWLEDGE,
                    supportingText = "\u201c${decision.answer}\u201d\n\n${source.sourceText}",
                    sourceLabel = source.reference,
                ),
                target = source.target,
                sourceId = source.id,
                collection = source.collection,
                topic = source.topic,
                rankingScore = rankingScore,
                modelGenerated = true,
            )
        }

        private const val MAX_TITLE_CHARS = 84
        private const val KNOWLEDGE_CANDIDATE_POOL_SIZE = 22
        private const val QUERY_CANDIDATE_POOL_SIZE = 64
        // The typed-question search spans Fortress duas, Quran ayahs, and every
        // Hadith collection; ranking happens after retrieval, so the cap only
        // bounds how many verified sources are worth ranking at all.
        private const val QUERY_SEARCH_LIMIT = 32
        private const val ANSWER_SOURCE_ATTEMPTS = 4
        private const val ANSWER_PARTIAL_ATTEMPTS = 2
        private const val ANSWER_CANDIDATE_WINDOW = 8
        private const val MINUTES_FOR_FULL_FRESHNESS = 24f * 60f
    }
}

private fun DeenlyKnowledgeDecision.GroundedQuestion.isGroundedIn(sourceText: String): Boolean =
    question.isNotBlank() &&
        answer.isNotBlank() &&
        evidence.isNotBlank() &&
        answer in sourceText &&
        evidence in sourceText &&
        answer in evidence &&
        options.size == 4 &&
        options.distinctBy(String::lowercase).size == 4 &&
        options.count { it == answer } == 1

private fun String.toDifficulty(): IslamicQuizDifficulty = when (this) {
    "person", "place", "food", "color", "number", "object", "time" ->
        IslamicQuizDifficulty.BEGINNER
    "action", "description" -> IslamicQuizDifficulty.INTERMEDIATE
    else -> IslamicQuizDifficulty.ADVANCED
}

private fun GroundedKnowledgeSource.sourceUrl(): String = when (val destination = target) {
    is NowNudgeKnowledgeTarget.QuranAyah ->
        "https://quran.com/${destination.surahNumber}/${destination.ayahNumber}"
    is NowNudgeKnowledgeTarget.Hadith ->
        "hadith-local://${destination.databaseFile.removeSuffix(".db")}/${destination.hadithNumber}"
    is NowNudgeKnowledgeTarget.FortressDua -> "deenly://dua/${destination.dua.id}"
}

private fun GroundedKnowledgeSource.contentSource(): IslamicContentSource = when {
    target is NowNudgeKnowledgeTarget.QuranAyah -> IslamicContentSource.QURAN
    target is NowNudgeKnowledgeTarget.FortressDua -> IslamicContentSource.GENERAL
    collection == "sahih_al_bukhari" -> IslamicContentSource.SAHIH_AL_BUKHARI
    collection == "shamayel_at_tirmidhi" -> IslamicContentSource.SHAMAYEL_AT_TIRMIDHI
    else -> IslamicContentSource.GENERAL
}

private fun GroundedKnowledgeSource.fallbackTitle(): String {
    val groundedTopic = topic
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_FALLBACK_TOPIC_CHARS)
        .trim()
    return if (groundedTopic.isNotEmpty()) {
        "From $groundedTopic"
    } else {
        "Grounded knowledge"
    }
}

private const val MAX_FALLBACK_TOPIC_CHARS = 72

private fun GroundedKnowledgeSource.nudgeId(date: LocalDate): String =
    "model-knowledge-$date-$id"

private fun GroundedKnowledgeSource.expectedCompletion(): Float = when {
    sourceText.length <= 320 -> 1f
    sourceText.length <= 700 -> 0.82f
    sourceText.length <= 1_200 -> 0.65f
    sourceText.length <= 1_800 -> 0.48f
    else -> 0.32f
}

private fun GroundedKnowledgeSource.contextMatch(
    context: NowNudgeKnowledgeRankingContext,
): Float {
    val searchable = "$topic $sourceText".lowercase()
    val signalGroups = buildList {
        add(
            when (context.homeReadingTime) {
                "morning" -> listOf("morning", "dawn", "fajr", "sunrise")
                "midday" -> listOf("noon", "midday", "dhuhr", "asr")
                "evening" -> listOf("evening", "sunset", "maghrib")
                else -> listOf("night", "isha", "sleep")
            },
        )
        (context.currentPrayer ?: context.nextPrayer)?.let { prayer ->
            add(prayer.contextKeywords())
            add(listOf("prayer", "pray", "salah", "mosque", "masjid", "worship"))
        }
        when (context.activity) {
            DeenlyActivity.DRIVING ->
                add(listOf("travel", "journey", "road", "ride", "mount"))
            DeenlyActivity.PRAYING ->
                add(listOf("prayer", "pray", "salah", "prostration", "worship"))
            DeenlyActivity.OTHER,
            DeenlyActivity.UNKNOWN,
            -> Unit
        }
        if (context.completedPrayerCount < 5) {
            add(listOf("prayer", "pray", "salah", "worship"))
        }
        if (context.isMediaPlaying) {
            add(listOf("listen", "recite", "recitation", "voice", "heard"))
        }
        if (context.hasVerifiedLocation) {
            add(listOf("mosque", "masjid", "qibla", "makkah", "journey"))
        }
    }
    if (signalGroups.isEmpty()) return 0f
    val matchingGroups = signalGroups.count { keywords ->
        keywords.any(searchable::contains)
    }
    return matchingGroups.toFloat() / signalGroups.size
}

private fun GroundedKnowledgeSource.queryMatch(query: String?): Float {
    val terms = query
        ?.lowercase()
        ?.split(Regex("[^a-z0-9]+"))
        ?.filter { it.length >= 3 && it !in QUERY_STOP_WORDS }
        ?.map(::stemSearchToken)
        ?.distinct()
        .orEmpty()
    if (terms.isEmpty()) return 0f

    val searchable = "$topic $reference $sourceText".lowercase()
    var matchedWeight = 0f
    var totalWeight = 0f
    for (term in terms) {
        // A term with corpus synonyms ("favorite" → loved/preferred/liked)
        // expresses the question's specific intent; matching it weighs more
        // than the plain co-occurrence of a generic noun like "food". Without
        // this, "prophet's favorite food" ties between "The Prophet loved
        // honey" and an unrelated verse that merely mentions prophets eating.
        val weight = if (term in QUERY_SYNONYMS) 1.5f else 1f
        totalWeight += weight
        val isDuaTerm = term == "dua" && target is NowNudgeKnowledgeTarget.FortressDua
        // Whole-word matching: substring hits are false overlap — "disliked"
        // is not "liked", and the "heat" of Hellfire is not "eat". A verse
        // that only substring-matches the question must not outrank real
        // preference narrations.
        val matched = isDuaTerm ||
            containsWordBoundary(searchable, term) ||
            QUERY_SYNONYMS[term].orEmpty().any { containsWordBoundary(searchable, it) }
        if (matched) matchedWeight += weight
    }
    return if (totalWeight <= 0f) 0f else matchedWeight / totalWeight
}

/** One retrieved source with its ranker score. */
internal data class RankedKnowledgeSource(
    val source: GroundedKnowledgeSource,
    val score: Float,
) {
    val sourceTextLength: Int get() = source.sourceText.length
}
/**
 * True when the question asks about the Prophet's person — his preferences,
 * food, appearance, dress, or habits. Only these attribute-intent questions
 * route through the Shama'il characteristics corpus; questions about what the
 * Prophet *said* or *taught* ("say about patience", "dua for travel") keep the
 * general hadith, Quran, and Fortress order, so answers keep coming from every
 * source instead of always Shama'il.
 */
internal fun isProphetAttributeQuestion(query: String?): Boolean {
    val terms = query
        ?.lowercase()
        ?.split(Regex("[^a-z0-9]+"))
        .orEmpty()
        .filter { it.length >= 3 }
    if (terms.none { it in PROPHET_QUESTION_TERMS }) return false
    return terms.any { it in PROPHET_ATTRIBUTE_INTENT_TERMS }
}

private val PROPHET_QUESTION_TERMS = setOf(
    "prophet",
    "messenger",
    "apostle",
    "muhammad",
    "rasulullah",
)

/** Words that signal a question about the Prophet's own person, not his teachings. */
private val PROPHET_ATTRIBUTE_INTENT_TERMS = setOf(
    "how",
    // preferences and favourites
    "favourite", "favourites", "favorite", "favorites", "prefer", "prefers",
    "preferred", "preference", "love", "loves", "loved", "like", "likes", "liked",
    // food and drink
    "food", "foods", "eat", "eats", "eating", "ate", "meal", "meals",
    "drink", "drinks", "drinking", "drank",
    // appearance and dress
    "wear", "wears", "wore", "wearing", "dress", "dressed", "clothes", "clothing",
    "appearance", "look", "looks", "looked", "height", "hair", "beard", "face",
    // daily habits and personal worship practice
    "walk", "walked", "walking", "sleep", "sleeps", "slept", "habit", "habits",
    "routine", "daily", "pray", "prays", "prayed", "prayer", "prayers",
)

/** Whole-word containment: substring hits like "dis|liked" or "h|eat|" never match. */
internal fun containsWordBoundary(text: String, term: String): Boolean {
    if (term.isEmpty()) return false
    val pattern = WORD_BOUNDARY_REGEXES.getOrPut(term) {
        Regex("\\b${Regex.escape(term)}\\b")
    }
    return pattern.containsMatchIn(text)
}

private val WORD_BOUNDARY_REGEXES = ConcurrentHashMap<String, Regex>()

/**
 * True when the source states a preference directly — "Rasulullah loved halwa
 * and honey", "I have loved to eat gourd" — from ANY collection. Conditional
 * or negated constructions ("he used to eat if he liked the food", "never
 * criticized any food") are deliberately excluded: they describe behavior with
 * food, not what was loved. Whole-word verb matching keeps "disliked" out of
 * "liked" hits while "disliked X" still counts as its own (negative)
 * preference statement.
 */
internal fun containsDirectPreferenceStatement(text: String): Boolean {
    val lower = text.lowercase()
    for (verb in DIRECT_PREFERENCE_VERBS) {
        val pattern = WORD_BOUNDARY_REGEXES.getOrPut(verb) {
            Regex("\\b${Regex.escape(verb)}\\b")
        }
        for (match in pattern.findAll(lower)) {
            val index = match.range.first
            val prefixStart = (index - PREFERENCE_CONDITIONAL_WINDOW_CHARS).coerceAtLeast(0)
            val prefix = lower.substring(prefixStart, index)
            val after = lower.substring(index + verb.length)
            val isPassive = after.startsWith(" by ")
            if (!isPassive && PREFERENCE_CONDITIONAL_MARKERS.none(prefix::contains)) {
                return true
            }
        }
    }
    return false
}

private val DIRECT_PREFERENCE_VERBS = listOf(
    "loved",
    "loves",
    "liked",
    "likes",
    "disliked",
    "dislikes",
    "preferred",
    "prefers",
    "favourite",
    "favorite",
)

private val PREFERENCE_CONDITIONAL_MARKERS = listOf(
    "never",
    " not",
    "if ",
    "unless",
    "without",
    "whether",
    "even",
)

private const val PREFERENCE_CONDITIONAL_WINDOW_CHARS = 28

/**
 * Re-orders the answer attempts for the typed question. Prophet-attribute
 * questions lift every source that states a preference DIRECTLY — from any of
 * the hadith collections, not just Shama'il — above sources that merely match
 * the query tokens, so "the Prophet's favourite food" tries Bukhari's
 * "I have loved to eat gourd" and Shama'il's "loved halwa and honey" before
 * the food-etiquette narrations that only mention food incidentally.
 * Weak matches stay in their overlap position: a promotion must still carry
 * at least half of the question's terms.
 */
internal fun orderAnswerAttempts(
    attempts: List<RankedKnowledgeSource>,
    query: String?,
): List<RankedKnowledgeSource> {
    if (!isProphetAttributeQuestion(query)) return attempts
    return attempts.sortedByDescending { ranked ->
        if (
            containsDirectPreferenceStatement(ranked.source.sourceText) &&
            ranked.source.queryMatch(query) >= DIRECT_PREFERENCE_PROMOTION_MIN_OVERLAP
        ) {
            1
        } else {
            0
        }
    }
}

/**
 * Deterministic quality score for one accepted grounded answer. A compact
 * entity-like span ("honey") that a preference verb directly introduces beats
 * a verbose clause quote ("but he used to eat if he liked the food") grasped
 * from a merely token-matching source; a source that states a preference
 * directly adds its own signal, from any collection.
 */
internal fun groundedAnswerQuality(
    answer: String,
    evidence: String,
    source: GroundedKnowledgeSource,
    query: String?,
): Float {
    val preferenceSourceBonus = if (containsDirectPreferenceStatement(source.sourceText)) {
        DIRECT_PREFERENCE_SOURCE_BONUS
    } else {
        0f
    }
    return answerCompactness(answer) +
        (if (isPreferenceAdjacentAnswer(answer, evidence)) PREFERENCE_ADJACENCY_BONUS else 0f) +
        preferenceSourceBonus +
        source.queryMatch(query)
}

/** Short entity-like answers quote cleanly; long verbal clauses read as grasping. */
internal fun answerCompactness(answer: String): Float {
    val words = answer.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    return when {
        words <= 2 -> 1f
        words <= 4 -> 0.6f
        else -> 0f
    }
}

/** True when a preference verb directly precedes the answer span in the evidence. */
internal fun isPreferenceAdjacentAnswer(answer: String, evidence: String): Boolean {
    val trimmed = answer.trim()
    if (trimmed.isEmpty()) return false
    val lowered = trimmed.lowercase()
    // A conditional clause ("if he liked the food") is not a preference
    // object: "he used to eat if he liked the food" is etiquette, not a
    // stated favourite, so the clause must not read as verb-introduced.
    if (PREFERENCE_CONDITIONAL_MARKERS.any(lowered::contains) ||
        PREFERENCE_VERBS.any { containsWordBoundary(lowered, it) }
    ) {
        return false
    }
    val answerStart = evidence.indexOf(trimmed)
    if (answerStart <= 0) return false
    val windowStart = (answerStart - PREFERENCE_WINDOW_CHARS).coerceAtLeast(0)
    val prefix = evidence.substring(windowStart, answerStart).lowercase()
    return PREFERENCE_VERBS.any { containsWordBoundary(prefix, it) }
}

/** Answers at or above this score stop the attempt loop immediately. */
internal const val GOOD_ANSWER_SCORE = 1.6f

private const val PREFERENCE_WINDOW_CHARS = 48
private const val PREFERENCE_ADJACENCY_BONUS = 0.6f
private const val DIRECT_PREFERENCE_SOURCE_BONUS = 0.4f
private const val DIRECT_PREFERENCE_PROMOTION_MIN_OVERLAP = 0.5f
private val PREFERENCE_VERBS = listOf(
    "loved",
    "liked",
    "loves",
    "likes",
    "disliked",
    "dislikes",
    "preferred",
    "prefers",
    "used to eat",
    "used to drink",
)

private val QUERY_SYNONYMS = mapOf(
    "dua" to listOf("supplication", "invoke", "call upon", "prayer"),
    "fast" to listOf("fasting", "ramadan"),
    "fasting" to listOf("fast", "ramadan"),
    "mercy" to listOf("merciful", "forgive", "forgiveness"),
    "pray" to listOf("prayer", "salah", "worship"),
    "prayer" to listOf("pray", "salah", "worship"),
    "favorite" to listOf("loved", "preferred", "liked", "best"),
    "favourite" to listOf("loved", "preferred", "liked", "best"),
    // The narrations name him "Allah's Messenger" and "Allah's Apostle";
    // a typed "prophet" must match those phrasings when scoring overlap.
    "prophet" to listOf("messenger", "apostle", "rasulullah"),
    "messenger" to listOf("prophet", "apostle", "rasulullah"),
    "apostle" to listOf("prophet", "messenger", "rasulullah"),
    "muhammad" to listOf("prophet", "messenger", "rasulullah"),
    "food" to listOf("eat", "drink", "meal"),
    "drink" to listOf("food", "eat"),
)

/**
 * Words users type that hadith and Quran translations word differently. The
 * retrieval embeds each corpus phrasing as a SQL alternative inside the typed
 * token's slot, so "the Prophet's favorite food" reaches the narrations about
 * what the Prophet loved to eat in a single query.
 */
private val CORPUS_SEARCH_SYNONYMS = mapOf(
    "favorite" to listOf("loved", "liked"),
    "favourite" to listOf("loved", "liked"),
    "love" to listOf("liked", "beloved"),
    "hate" to listOf("disliked", "detested"),
    // The collections name him "Allah's Messenger", "Allah's Apostle" and —
    // throughout Shama'il and the translated narrations — "Rasulullah".
    // All three phrasings must match a typed "prophet".
    "prophet" to listOf("messenger", "apostle", "rasulullah"),
    "messenger" to listOf("prophet", "apostle", "rasulullah"),
    "apostle" to listOf("prophet", "messenger", "rasulullah"),
    "muhammad" to listOf("prophet", "messenger", "rasulullah"),
    // Narrations about food rarely say "food": they say the Prophet "used to
    // eat" gourd, "drink" honey, or was offered a meal.
    "food" to listOf("eat", "drink", "meal"),
    "drink" to listOf("food", "eat"),
)

/**
 * Simple plural stemming so "prophets" matches "Prophet" and "Prophet's" in
 * the SQL LIKE search, and "foods" matches "food".
 */
private fun stemSearchToken(token: String): String = when {
    token == "fasting" -> "fast"
    token.length > 3 && token.endsWith("s") && !token.endsWith("ss") -> token.dropLast(1)
    else -> token
}

private val QUERY_STOP_WORDS = setOf(
    "about",
    "does",
    "did",
    "from",
    "have",
    "had",
    "has",
    "please",
    "tell",
    "that",
    "the",
    "this",
    "was",
    "were",
    "what",
    "when",
    "where",
    "which",
    "who",
    "why",
    "with",
)

private fun String.contextKeywords(): List<String> = when (lowercase()) {
    "fajr" -> listOf("fajr", "dawn", "morning")
    "dhuhr", "zuhr" -> listOf("dhuhr", "zuhr", "noon", "midday")
    "asr" -> listOf("asr", "afternoon")
    "maghrib" -> listOf("maghrib", "sunset", "evening")
    "isha" -> listOf("isha", "night")
    else -> listOf(lowercase())
}

private class AndroidKnowledgeEngagementStore(context: Context) : KnowledgeEngagementStore {
    private val preferences: SharedPreferences = context.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    @Synchronized
    override fun snapshot(
        source: GroundedKnowledgeSource,
        date: LocalDate,
        nowEpochMillis: Long,
    ): KnowledgeEngagementSnapshot {
        prepareDay(date)
        val sourceKey = source.id.storageKey()
        val collectionKey = source.collection.storageKey()
        val lastShown = preferences.getLong("$LAST_SHOWN_PREFIX$sourceKey", 0L)
            .takeIf { it > 0L }
        val minutesSinceLastShown = lastShown?.let { timestamp ->
            ((nowEpochMillis - timestamp).coerceAtLeast(0L) / MILLIS_PER_MINUTE)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
        }
        return KnowledgeEngagementSnapshot(
            impressionsToday = preferences.getInt("$IMPRESSION_PREFIX$sourceKey", 0),
            minutesSinceLastShown = minutesSinceLastShown,
            collectionOpenedCount = preferences.getInt("$OPENED_PREFIX$collectionKey", 0),
            collectionDismissedCount = preferences.getInt("$DISMISSED_PREFIX$collectionKey", 0),
        )
    }

    @Synchronized
    override fun recordImpression(
        candidate: NowNudgeKnowledgeCandidate,
        date: LocalDate,
        nowEpochMillis: Long,
    ) {
        prepareDay(date)
        val sourceKey = candidate.sourceId.storageKey()
        val impressionKey = "$IMPRESSION_PREFIX$sourceKey"
        preferences.edit()
            .putInt(
                impressionKey,
                (preferences.getInt(impressionKey, 0) + 1).coerceAtMost(MAX_COUNTER),
            )
            .putLong("$LAST_SHOWN_PREFIX$sourceKey", nowEpochMillis)
            .apply()
    }

    @Synchronized
    override fun recordOpened(candidate: NowNudgeKnowledgeCandidate) {
        incrementCollectionCounter(OPENED_PREFIX, candidate.collection)
    }

    @Synchronized
    override fun recordDismissed(candidate: NowNudgeKnowledgeCandidate) {
        incrementCollectionCounter(DISMISSED_PREFIX, candidate.collection)
    }

    private fun incrementCollectionCounter(prefix: String, collection: String) {
        val key = "$prefix${collection.storageKey()}"
        preferences.edit()
            .putInt(key, (preferences.getInt(key, 0) + 1).coerceAtMost(MAX_COUNTER))
            .apply()
    }

    private fun prepareDay(date: LocalDate) {
        val day = date.toString()
        if (preferences.getString(DAY_KEY, null) == day) return
        val editor = preferences.edit().putString(DAY_KEY, day)
        preferences.all.keys
            .filter { it.startsWith(IMPRESSION_PREFIX) }
            .forEach(editor::remove)
        editor.apply()
    }

    private fun String.storageKey(): String = sha256().take(STORAGE_KEY_CHARS)

    private companion object {
        const val PREFERENCES_NAME = "now_nudge_knowledge_ranker"
        const val DAY_KEY = "impression_day"
        const val IMPRESSION_PREFIX = "impression."
        const val LAST_SHOWN_PREFIX = "last_shown."
        const val OPENED_PREFIX = "opened."
        const val DISMISSED_PREFIX = "dismissed."
        const val MILLIS_PER_MINUTE = 60_000L
        const val STORAGE_KEY_CHARS = 16
        const val MAX_COUNTER = 10_000
    }
}

private class AndroidGroundedKnowledgeSourceLoader(
    context: Context,
    private val assetRepository: AssetRepository,
    private val duaRepository: DuaRepository,
) : GroundedKnowledgeSourceLoader {
    private val appContext = context.applicationContext
    private val quranRepository by lazy {
        QuranTranslationRepository(appContext, "en", assetRepository)
    }
    private val hadithRepository by lazy {
        HadithRepository(appContext, assetRepository)
    }

    override suspend fun rankedHomeSources(entries: List<HomeSemanticRankings.Entry>): List<GroundedKnowledgeSource> {
        val available = if (entries.firstOrNull()?.kind == KnowledgeSourceKind.HADITH) {
            HADITH_COLLECTIONS.filter { HadithDatabase.isDatabaseAvailable(appContext, it.databaseFile) }
                .associateBy { it.databaseFile.removeSuffix(".db") }
        } else emptyMap()
        val options = mutableListOf<GroundedKnowledgeSource>()
        for (entry in entries) {
            val number = entry.id.substringAfterLast('-').toInt()
            val source = when (entry.kind) {
                KnowledgeSourceKind.HADITH -> {
                    val spec = available[entry.id.substringBeforeLast('-')] ?: continue
                    mapHadithToGroundedSource(spec, number, HadithDatabase.getCollectionMetadata(appContext, spec.databaseFile))
                }
                KnowledgeSourceKind.SURAH -> {
                    val surah = entry.id.split('-')[1].toInt()
                    val verse = quranRepository.getAyahsBySurahNumber(surah).firstOrNull { it.numberInSurah == number } ?: continue
                    GroundedKnowledgeSource(entry.id, "quran", "Quran $surah:$number",
                        quranRepository.getSurahByNumber(surah)?.nameEnglish ?: "Surah $surah",
                        verse.text, NowNudgeKnowledgeTarget.QuranAyah(surah, number))
                }
                KnowledgeSourceKind.DUA -> duaRepository.getDuaById(number)?.asGroundedInterestSource()
            }
            if (source != null) options.add(source)
            if (options.size == 4) break
        }
        return options
    }

    override suspend fun interestDuas(chapterId: Int): List<GroundedKnowledgeSource> =
        duaRepository.getDuasByChapter(chapterId).mapNotNull(Dua::asGroundedInterestSource)

    override suspend fun load(date: LocalDate, variation: Int): GroundedKnowledgeSource? {
        val selectionDate = date.plusDays(variation.coerceAtLeast(0).toLong())
        val sourceCount = HADITH_COLLECTIONS.size + 1
        val firstSource = Math.floorMod(selectionDate.toEpochDay(), sourceCount.toLong()).toInt()
        repeat(sourceCount) { offset ->
            val sourceIndex = (firstSource + offset) % sourceCount
            val source = runCatching {
                if (sourceIndex == 0) {
                    loadQuran(selectionDate)
                } else {
                    loadHadith(selectionDate, HADITH_COLLECTIONS[sourceIndex - 1])
                }
            }.getOrNull()
            if (source != null) return source
        }
        return null
    }

    /** One query token plus its corpus-synonym alternatives, as SQL patterns. */
    private data class SearchSlot(
        val primary: String,
        val firstAlternative: String = "",
        val secondAlternative: String = "",
        val thirdAlternative: String = "",
    ) {
        constructor(token: String) : this(
            primary = "%$token%",
            firstAlternative = CORPUS_SEARCH_SYNONYMS[token]?.getOrNull(0)?.let { "%$it%" }.orEmpty(),
            secondAlternative = CORPUS_SEARCH_SYNONYMS[token]?.getOrNull(1)?.let { "%$it%" }.orEmpty(),
            thirdAlternative = CORPUS_SEARCH_SYNONYMS[token]?.getOrNull(2)?.let { "%$it%" }.orEmpty(),
        )
    }

    override suspend fun search(query: String, limit: Int): List<GroundedKnowledgeSource> =
        search(query, limit, null)

    override suspend fun searchForKind(
        query: String,
        limit: Int,
        kind: KnowledgeSourceKind,
        accept: (GroundedKnowledgeSource) -> Boolean,
    ): List<GroundedKnowledgeSource> = search(query, limit, kind, accept)

    private suspend fun search(
        query: String,
        limit: Int,
        kind: KnowledgeSourceKind?,
        accept: (GroundedKnowledgeSource) -> Boolean = { true },
    ): List<GroundedKnowledgeSource> {
        val tokens = query
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in QUERY_STOP_WORDS && it != "dua" }
            .map(::stemSearchToken)
            .distinct()
            .take(3)
        if (tokens.isEmpty()) return emptyList()

        // Search plan, strictest first. The synonym alternatives live INSIDE
        // each SQL slot, so "prophet's favorite food" runs one query for
        // prophet AND (favorite|loved|liked) AND food instead of re-scanning
        // every collection per synonym. Each fallback step only runs when the
        // previous found nothing, and the pair steps keep the synonyms —
        // "prophet AND loved" finds the narrations about what the Prophet
        // loved to eat, which is the question's real intent.
        val slots = tokens.map(::SearchSlot)
        val plans = buildList {
            add(slots)
            when (slots.size) {
                3 -> {
                    add(listOf(slots[0], slots[1]))
                    add(listOf(slots[0], slots[2]))
                    add(listOf(slots[1], slots[2]))
                    add(listOf(slots[0]))
                }
                2 -> {
                    add(listOf(slots[0]))
                    add(listOf(slots[1]))
                }
            }
        }.distinct()

        for (plan in plans) {
            val results = searchCorpora(plan, limit, kind).filter(accept)
            // The strict plan can crowd out the real answer: "prophet favourite
            // food" matches food-etiquette narrations on all three tokens while
            // "Rasulullah loved halwa and honey" never says "food". Merge the
            // two most specific pair plans into the strict results (marked so
            // answer-source selection can give them their own attempts) and let
            // ranking see both families instead of stopping at the first hit.
            if (results.isNotEmpty()) {
                val merged = if (plan.size == 3) {
                    val strictIds = results.map(GroundedKnowledgeSource::id).toSet()
                    val pairA = runCatching {
                        searchCorpora(listOf(slots[0], slots[1]), limit, kind).filter(accept)
                    }.getOrDefault(emptyList())
                    val pairB = runCatching {
                        searchCorpora(listOf(slots[1], slots[2]), limit, kind).filter(accept)
                    }.getOrDefault(emptyList())
                    val pairOnly = (pairA + pairB)
                        .distinctBy(GroundedKnowledgeSource::id)
                        .filter { it.id !in strictIds }
                    (results + pairOnly).distinctBy(GroundedKnowledgeSource::id)
                } else {
                    results
                }
                android.util.Log.i(
                    "NowNudgeSearch",
                    "plan=${plan.map { it.primary }} hits=${results.size} " +
                        "merged=${merged.size} " +
                        "ids=${merged.take(48).joinToString { it.id }}",
                )
                return merged.take(limit)
            }
        }
        return emptyList()
    }

    private suspend fun searchCorpora(
        slots: List<SearchSlot>,
        limit: Int,
        kind: KnowledgeSourceKind?,
    ): List<GroundedKnowledgeSource> {
        val results = mutableListOf<GroundedKnowledgeSource>()
        val slot = { index: Int -> slots.getOrElse(index) { SearchSlot("") } }

        /**
         * Build an FTS5 MATCH query from the SearchSlot token groups.
         * Each slot becomes an OR group of prefix-matched terms; groups are
         * AND'ed together. bm25() then ranks results by inverse document
         * frequency × term frequency ÷ length — short dense passages win.
         */
        fun buildFtsMatchQuery(slots: List<SearchSlot>): String {
            return slots.mapNotNull { searchSlot ->
                val terms = listOfNotNull(
                    searchSlot.primary.removeSurrounding("%").takeIf { it.isNotBlank() },
                    searchSlot.firstAlternative.removeSurrounding("%").takeIf { it.isNotBlank() },
                    searchSlot.secondAlternative.removeSurrounding("%").takeIf { it.isNotBlank() },
                    searchSlot.thirdAlternative.removeSurrounding("%").takeIf { it.isNotBlank() },
                )
                    .filter { it.length >= 2 }
                    .distinct()
                when {
                    terms.isEmpty() -> null
                    terms.size == 1 -> "\"${terms[0]}*\""
                    else -> "(" + terms.joinToString(" OR ") { "\"$it*\"" } + ")"
                }
            }.joinToString(" AND ")
        }

        // Fortress of the Muslim invocations (primary tokens only).
        if (kind == null || kind == KnowledgeSourceKind.DUA) runCatching {
            duaRepository.searchDuasMultiToken(
                slots.map { it.primary.removeSurrounding("%") },
                DUA_SEARCH_LIMIT,
            ).mapNotNull { dua ->
                val sourceText = dua.translation?.takeIf(String::isEnglishGroundedText)
                    ?: return@mapNotNull null
                GroundedKnowledgeSource(
                    id = "fortress-dua-${dua.id}",
                    collection = "fortress_of_the_muslim",
                    reference = "Fortress of the Muslim, ${dua.chapterTitle}",
                    topic = dua.chapterTitle,
                    sourceText = sourceText,
                    target = NowNudgeKnowledgeTarget.FortressDua(dua),
                )
            }
        }.getOrDefault(emptyList()).let(results::addAll)

        // Quran translation ayahs.
        if (kind == null || kind == KnowledgeSourceKind.SURAH) runCatching {
            quranRepository.searchAyahsMultiTokenAny(
                p0 = slot(0).primary,
                a0 = slot(0).firstAlternative,
                b0 = slot(0).secondAlternative,
                p1 = slot(1).primary,
                a1 = slot(1).firstAlternative,
                b1 = slot(1).secondAlternative,
                p2 = slot(2).primary,
                a2 = slot(2).firstAlternative,
                b2 = slot(2).secondAlternative,
                limit = QURAN_SEARCH_LIMIT,
            )
        }.getOrDefault(emptyList()).forEach { (surah, ayah) ->
            val sourceText = ayah.text.takeIf(String::isEnglishGroundedText) ?: return@forEach
            val topic = surah.nameTranslation?.takeIf(String::isNotBlank)
                ?: surah.nameEnglish?.takeIf(String::isNotBlank)
                ?: "Surah ${surah.number}"
            results += GroundedKnowledgeSource(
                id = "quran-${surah.number}-${ayah.numberInSurah}",
                collection = "quran",
                reference = "Quran ${surah.number}:${ayah.numberInSurah}",
                topic = topic,
                sourceText = sourceText,
                target = NowNudgeKnowledgeTarget.QuranAyah(
                    surahNumber = surah.number,
                    ayahNumber = ayah.numberInSurah,
                ),
            )
        }

        // Every downloaded Hadith collection, ranked by FTS5 bm25 when the
        // index exists, with the LIKE multi-token fallback for databases
        // that lack the FTS index (e.g. Shama'il).
        if (kind == null || kind == KnowledgeSourceKind.HADITH) HADITH_COLLECTIONS.forEach { collection ->
            if (!HadithDatabase.isDatabaseAvailable(appContext, collection.databaseFile)) {
                return@forEach
            }
            runCatching {
                val dao = HadithDatabase
                    .getInstance(appContext, collection.databaseFile, assetRepository)
                    .hadithDao()
                val metadata = HadithDatabase.getCollectionMetadata(
                    appContext,
                    collection.databaseFile,
                )
                val likeFallback: suspend () -> List<HadithEntity> = {
                    dao.searchHadithsMultiTokenAny(
                        p0 = slot(0).primary,
                        a0 = slot(0).firstAlternative,
                        b0 = slot(0).secondAlternative,
                        c0 = slot(0).thirdAlternative,
                        p1 = slot(1).primary,
                        a1 = slot(1).firstAlternative,
                        b1 = slot(1).secondAlternative,
                        c1 = slot(1).thirdAlternative,
                        p2 = slot(2).primary,
                        a2 = slot(2).firstAlternative,
                        b2 = slot(2).secondAlternative,
                        c2 = slot(2).thirdAlternative,
                        limit = HADITH_SEARCH_LIMIT_PER_COLLECTION,
                    )
                }
                val hits = if (runCatching { dao.hasFtsTable() }.getOrDefault(0) > 0) {
                    // FTS5 bm25 ranking: short, dense passages that match
                    // the query intent naturally rise above long narrations
                    // that merely contain the literal tokens. "Rasulullah
                    // loved halwa and honey" (198 chars) outscores a 4,000
                    // -char hadith that incidentally mentions food.
                    val ftsQuery = buildFtsMatchQuery(slots)
                    if (ftsQuery.isNotBlank()) {
                        // Some devices ship system SQLite without the FTS5
                        // module (observed: Samsung Android 16, "no such
                        // module: fts5"). Fall back to the multi-token LIKE
                        // search so those collections still answer instead
                        // of silently dropping out of the pool.
                        runCatching {
                            dao.searchHadithsRanked(
                                SimpleSQLiteQuery(
                                    """
                                    SELECT h.* FROM hadiths h
                                    JOIN hadiths_fts ON hadiths_fts.rowid = h.id
                                    WHERE hadiths_fts MATCH ?
                                    ORDER BY bm25(hadiths_fts)
                                    LIMIT ?
                                    """,
                                    arrayOf(ftsQuery, HADITH_SEARCH_LIMIT_PER_COLLECTION),
                                ),
                            )
                        }.getOrElse { error ->
                            android.util.Log.w(
                                "NowNudgeSearch",
                                "FTS unavailable for ${collection.databaseFile}; " +
                                    "using the LIKE fallback",
                                error,
                            )
                            likeFallback()
                        }
                    } else {
                        emptyList()
                    }
                } else {
                    likeFallback()
                }
                hits.mapNotNull { hit ->
                    mapHadithToGroundedSource(collection, hit.id, metadata)
                }
            }.onFailure { error ->
                // A collection that silently drops out of the search pool makes
                // answers look wrong with no trace; surface the cause.
                android.util.Log.w(
                    "NowNudgeSearch",
                    "collection search failed: ${collection.databaseFile}",
                    error,
                )
            }.getOrDefault(emptyList()).let(results::addAll)
        }

        return results.distinctBy(GroundedKnowledgeSource::id)
    }

    override suspend fun quranSurah(surahNumber: Int): GroundedKnowledgeSource? {
        if (surahNumber !in 1..114) return null
        val ayah = quranRepository.getAyahsBySurahNumber(surahNumber)
            .firstOrNull { it.text.isGroundedText() } ?: return null
        val surah = quranRepository.getSurahByNumber(surahNumber)
        return GroundedKnowledgeSource(
            id = "quran-$surahNumber-${ayah.numberInSurah}", collection = "quran",
            reference = "Quran $surahNumber:${ayah.numberInSurah}",
            topic = surah?.nameEnglish?.takeIf(String::isNotBlank) ?: "Surah $surahNumber",
            sourceText = ayah.text,
            target = NowNudgeKnowledgeTarget.QuranAyah(surahNumber, ayah.numberInSurah),
        )
    }

    private suspend fun loadQuran(date: LocalDate): GroundedKnowledgeSource? {
        val firstReference = Math.floorMod(
            date.toEpochDay() * 37L,
            QURAN_REFERENCES.size.toLong(),
        ).toInt()
        repeat(QURAN_REFERENCES.size) { offset ->
            val reference = QURAN_REFERENCES[(firstReference + offset) % QURAN_REFERENCES.size]
            val ayah = quranRepository.getAyahsBySurahNumber(reference.surahNumber)
                .firstOrNull { it.numberInSurah == reference.ayahNumber }
                ?: return@repeat
            val sourceText = ayah.text.takeIf(String::isGroundedText) ?: return@repeat
            val surah = quranRepository.getSurahByNumber(reference.surahNumber)
            val topic = surah?.nameTranslation
                ?.takeIf(String::isNotBlank)
                ?: surah?.nameEnglish?.takeIf(String::isNotBlank)
                ?: "Surah ${reference.surahNumber}"
            return GroundedKnowledgeSource(
                id = "quran-${reference.surahNumber}-${reference.ayahNumber}",
                collection = "quran",
                reference = "Quran ${reference.surahNumber}:${reference.ayahNumber}",
                topic = topic,
                sourceText = sourceText,
                target = NowNudgeKnowledgeTarget.QuranAyah(
                    surahNumber = reference.surahNumber,
                    ayahNumber = reference.ayahNumber,
                ),
            )
        }
        return null
    }

    private suspend fun loadHadith(
        date: LocalDate,
        collection: HadithCollectionSpec,
    ): GroundedKnowledgeSource? {
        if (!HadithDatabase.isDatabaseAvailable(appContext, collection.databaseFile)) return null
        val metadata = HadithDatabase.getCollectionMetadata(appContext, collection.databaseFile)
        val lastHadithId = collection.lastHadithId
            ?: metadata?.hadithCount?.takeIf { it > 0 }
            ?: return null
        val firstId = Math.floorMod(
            date.toEpochDay() * 53L + collection.databaseFile.hashCode(),
            lastHadithId.toLong(),
        ).toInt() + 1

        repeat(minOf(lastHadithId, MAX_HADITH_ATTEMPTS)) { attempt ->
            val hadithId = Math.floorMod(
                firstId - 1 + (attempt * HADITH_PROBE_STEP),
                lastHadithId,
            ) + 1
            mapHadithToGroundedSource(collection, hadithId, metadata)?.let { return it }
        }
        return null
    }

    /**
     * One immutable hadith record as a grounded source. Shared by the daily
     * rotation and the typed-question search so both flows present the exact
     * same text, topic, reference, and navigation target for a hadith ID.
     */
    private suspend fun mapHadithToGroundedSource(
        collection: HadithCollectionSpec,
        hadithId: Int,
        metadata: HadithCollectionMetadata?,
    ): GroundedKnowledgeSource? {
        val hadith = runCatching {
            hadithRepository.getHadith(collection.databaseFile, hadithId)
        }.getOrNull() ?: return null

        // Bind the quote to its database record. Neither these row IDs nor the
        // legacy JSON Volume/Book/Number are verified external citation numbers.
        val sourceText = when (collection.databaseFile) {
            SHAMAYEL_DATABASE -> hadith.englishText
            else -> hadith.englishText ?: hadith.textPlain
        }?.takeIf(String::isEnglishGroundedText) ?: return null

        val displayName = metadata?.nameEnglish
            ?.takeIf(String::isNotBlank)
            ?: collection.displayName
        val topic = when (collection.databaseFile) {
            BUKHARI_DATABASE -> BukhariBooks.findByHadithId(hadithId)?.nameEnglish
            SHAMAYEL_DATABASE -> ShamayelBooks.findByHadithId(hadithId)?.nameEnglish
            else -> displayName
        }?.takeIf(String::isNotBlank) ?: displayName
        val reference = com.starception.submission.core.model.data.HadithSourceIdentity.reference(displayName, hadithId)
        return GroundedKnowledgeSource(
            id = "${collection.databaseFile.removeSuffix(".db")}-$hadithId",
            collection = collection.modelCollection,
            reference = reference,
            topic = topic,
            sourceText = sourceText,
            target = NowNudgeKnowledgeTarget.Hadith(
                collectionName = displayName,
                databaseFile = collection.databaseFile,
                hadithNumber = hadithId,
            ),
        )
    }

    private data class QuranReference(val surahNumber: Int, val ayahNumber: Int)

    private data class HadithCollectionSpec(
        val databaseFile: String,
        val displayName: String,
        val modelCollection: String,
        val lastHadithId: Int? = null,
    )

    private companion object {
        const val BUKHARI_DATABASE = "sahih_bukhari.db"
        const val SHAMAYEL_DATABASE = "shamayele_tirmidhi_complete.db"
        const val MAX_HADITH_ATTEMPTS = 64
        const val HADITH_PROBE_STEP = 37
        const val DUA_SEARCH_LIMIT = 8
        const val QURAN_SEARCH_LIMIT = 4
        // Multi-token queries match few narrations per collection, but the
        // grounded-source mapper drops many raw hits, and the answering model
        // only sees a passage's opening. Return a generous shortest-first set
        // so ranking, not the SQL window, decides what reaches the model.
        const val HADITH_SEARCH_LIMIT_PER_COLLECTION = 48

        val QURAN_REFERENCES = listOf(
            QuranReference(1, 4),
            QuranReference(2, 115),
            QuranReference(2, 152),
            QuranReference(2, 183),
            QuranReference(2, 185),
            QuranReference(2, 186),
            QuranReference(2, 187),
            QuranReference(2, 286),
            QuranReference(3, 139),
            QuranReference(13, 28),
            QuranReference(16, 90),
            QuranReference(39, 53),
            QuranReference(49, 13),
            QuranReference(55, 13),
            QuranReference(94, 5),
            QuranReference(94, 6),
            QuranReference(103, 3),
        )

        val HADITH_COLLECTIONS = listOf(
            HadithCollectionSpec(BUKHARI_DATABASE, "Sahih al-Bukhari", "sahih_al_bukhari", 7_277),
            HadithCollectionSpec("sahih_muslim.db", "Sahih Muslim", "sahih_muslim"),
            HadithCollectionSpec("sunan_abu_dawud.db", "Sunan Abu Dawud", "sunan_abu_dawud"),
            HadithCollectionSpec("sunan_tirmidhi.db", "Jami' at-Tirmidhi", "jami'_at-tirmidhi"),
            HadithCollectionSpec("sunan_nasai.db", "Sunan an-Nasa'i", "sunan_an-nasa'i"),
            HadithCollectionSpec("sunan_ibn_majah.db", "Sunan Ibn Majah", "sunan_ibn_majah"),
            HadithCollectionSpec("muwatta_malik.db", "Muwatta Malik", "muwatta_malik"),
            HadithCollectionSpec("musnad_ahmad.db", "Musnad Ahmad", "musnad_ahmad"),
            HadithCollectionSpec("sunan_darimi.db", "Sunan ad-Darimi", "sunan_ad-darimi"),
            HadithCollectionSpec(SHAMAYEL_DATABASE, "Shama'il At-Tirmidhi", "shamayel_at_tirmidhi", 322),
        )
    }
}

private fun String.isGroundedText(): Boolean = isNotBlank() && length >= 12

/** Prevents Arabic-only legacy fields from being presented as an English bot suggestion. */
internal fun String.isEnglishGroundedText(): Boolean {
    if (!isGroundedText()) return false
    val latinLetters = count { it in 'A'..'Z' || it in 'a'..'z' }
    val arabicLetters = count { character ->
        character.code in 0x0600..0x06FF ||
            character.code in 0x0750..0x077F ||
            character.code in 0x08A0..0x08FF
    }
    return latinLetters >= 12 && latinLetters > arabicLetters
}

private fun String.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(toByteArray())
    .joinToString(separator = "") { "%02x".format(it) }
