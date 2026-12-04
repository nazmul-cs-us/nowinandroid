package com.starception.submission.shared.ui

import androidx.compose.runtime.mutableStateMapOf
import com.starception.submission.shared.ml.DeenlyKnowledgeRuntime
import com.starception.submission.shared.storage.platformKeyValueStore
import kotlinx.coroutines.*
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Keep yesterday's grounded evidence visible until today's page turn is ready. */
internal object HomePageReflections {
    val evidence = mutableStateMapOf<Int, HomeReflectionEvidence>()
    val cards = mutableStateMapOf<Int, DeenlyKnowledgeCard>()
    private val attempts = mutableSetOf<String>()
    private val requestedDays = mutableMapOf<Int, LocalDate>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val store by lazy { platformKeyValueStore() }
    @Serializable private data class Stored(
        val day: String,
        val evidence: HomeReflectionEvidence,
        val card: DeenlyKnowledgeCard? = null,
        val modelAttempted: Boolean = false,
    )

    val readings = mutableStateMapOf<Int, List<DeenlyKnowledgeCard>>()
    val loadingReadings = mutableStateMapOf<Int, Boolean>()
    private val readingAttempts = mutableSetOf<String>()
    private val readingContexts = mutableMapOf<Int, String>()
    private var readingDay: LocalDate? = null
    @Serializable private data class StoredReadings(val context: String, val cards: List<DeenlyKnowledgeCard>)
    @Serializable private data class DismissedReadings(val day: LocalDate, val targets: Set<DeenlyKnowledgeTarget>)

    fun dismissedReadings(day: LocalDate): Set<DeenlyKnowledgeTarget> = runCatching {
        Json.decodeFromString<DismissedReadings>(store.getString("dismissed_further_readings").orEmpty())
    }.getOrNull()?.takeIf { it.day == day }?.targets.orEmpty()

    fun dismissReading(day: LocalDate, target: DeenlyKnowledgeTarget): Set<DeenlyKnowledgeTarget> {
        val targets = dismissedReadings(day) + target
        store.putString("dismissed_further_readings", Json.encodeToString(DismissedReadings(day, targets)))
        return targets
    }

    suspend fun prepareReadings(
        day: LocalDate,
        page: Int,
        context: HomeReadingContext,
        modelAvailable: Boolean = false,
        more: Boolean = false,
        awaitIdle: suspend () -> Unit = {},
    ) {
        if (readingDay != day) {
            readingDay = day
            readings.clear()
            loadingReadings.clear()
            readingAttempts.clear()
            readingContexts.clear()
        }
        if (page !in 0..4) return
        val readingKey = "$day:$page:$context:$modelAvailable"
        if (readingContexts.put(page, readingKey) != readingKey) {
            readings.remove(page)
            loadingReadings.remove(page)
            readingAttempts.removeAll { it.startsWith("$day:$page:") }
        }
        if (loadingReadings[page] == true) return
        val storageKey = "home_further_readings_context_v1_$page"
        if (readings[page] == null) runCatching {
            Json.decodeFromString<StoredReadings>(store.getString(storageKey).orEmpty())
        }.getOrNull()?.takeIf { it.context == readingKey }?.let { readings[page] = it.cards }
        val current = readings[page].orEmpty()
        if ((!more && current.isNotEmpty()) || current.size >= 18) return
        val key = "$readingKey:${current.size}"
        if (!readingAttempts.add(key)) return
        loadingReadings[page] = true
        try {
            val excluded = current.mapTo(mutableSetOf()) { it.target } + dismissedReadings(day)
            val batch = HomeReadingKind.entries.mapNotNull { kind ->
                awaitIdle()
                if (readingContexts[page] != readingKey) return
                withContext(Dispatchers.Default) {
                    try { contextualHomeReading(day, page, context, kind, excluded, modelAvailable) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { null }
                }
            }
            val updated = (current + batch).distinctBy { it.target }.take(18)
            val encoded = withContext(Dispatchers.Default) {
                Json.encodeToString(StoredReadings(readingKey, updated))
            }
            awaitIdle()
            if (readingContexts[page] == readingKey && updated != current) {
                readings[page] = updated
                store.putString(storageKey, encoded)
            }
        } catch (cancelled: CancellationException) {
            readingAttempts.remove(key)
            throw cancelled
        } catch (_: Exception) {
            readingAttempts.remove(key)
            awaitIdle()
        } finally {
            if (readingContexts[page] == readingKey) loadingReadings[page] = false
        }
    }

    fun prepare(day: LocalDate, page: Int) {
        if (page !in 0..4) return
        requestedDays[page] = day
        val modelAvailable = DeenlyKnowledgeRuntime.isKnowledgeModelAvailable()
        val key = "$day:$page:$modelAvailable"
        val modelKey = "$day:$page:true"
        val storageKey = "home_reflection_local_record_v2_$page"
        val saved = runCatching {
            Json.decodeFromString<Stored>(store.getString(storageKey).orEmpty())
        }.getOrNull()
        if (evidence[page] == null && saved != null) evidence[page] = saved.evidence
        saved?.card?.let { if (cards[page] == null) cards[page] = it }
        val hasSourceToday = saved?.day == day.toString() && saved.card != null
        if (hasSourceToday && (!modelAvailable || saved?.modelAttempted == true)) return
        if (!attempts.add(key)) return

        fun publish(card: DeenlyKnowledgeCard, modelAttempted: Boolean) {
            if (requestedDays[page] != day || (!modelAvailable && modelKey in attempts)) return
            val result = HomeReflectionEvidence(card.sourceText, card.reference, card.title,
                (card.target as? DeenlyKnowledgeTarget.Surah)?.number)
            evidence[page] = result
            cards[page] = card
            store.putString(storageKey, Json.encodeToString(Stored(day.toString(), result, card, modelAttempted)))
        }

        scope.launch {
            try {
                val card = generateInsightKnowledgeCard(
                    day, homeFeedKnowledgeQuery(page), emptyMap(), variation = page,
                    sourceKind = if (page == 2) HomeReadingKind.Quran else null,
                    readingSurah = if (page == 2) com.starception.submission.feature.quran.dailyReading(day).number else null,
                    generateHeading = modelAvailable,
                    onSourceReady = { if (!hasSourceToday) publish(it, modelAttempted = false) },
                )
                if (card == null) attempts.remove(key)
                else if (modelAvailable) publish(card, modelAttempted = true)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { attempts -= key }
        }
    }
}
