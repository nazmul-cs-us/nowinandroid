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

package com.starception.submission.ui

import com.starception.submission.core.model.data.BukhariSearchReference
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.sqlite.db.SimpleSQLiteQuery
import com.starception.submission.core.data.model.RecentSearchQuery
import com.starception.submission.core.data.repository.RecentSearchRepository
import com.starception.submission.core.domain.GetRecentSearchQueriesUseCase
import com.starception.submission.core.domain.GetSearchContentsUseCase
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.duadatabase.DuaRepository
import com.starception.submission.core.hadithdatabase.HadithDatabase
import com.starception.submission.core.hadithdatabase.HadithEntity
import com.starception.submission.core.model.data.UserSearchResult
import com.starception.submission.core.qurandatabase.AyahEntity
import com.starception.submission.core.qurandatabase.QuranDao
import com.starception.submission.download.AssetDownloadManager
import com.starception.submission.download.AssetRepository
import com.starception.submission.feature.quran.ReciterCatalog
import com.starception.submission.ui.search.InMemorySearchResult
import com.starception.submission.ui.search.InMemorySearchService
import com.starception.submission.ui.search.SearchTokenizer
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class TopBarSearchViewModel @Inject constructor(
    getRecentSearchQueriesUseCase: GetRecentSearchQueriesUseCase,
    private val recentSearchRepository: RecentSearchRepository,
    getSearchContentsUseCase: GetSearchContentsUseCase,
    private val duaRepository: DuaRepository,
    private val quranDao: QuranDao,
    private val inMemorySearchService: InMemorySearchService,
    private val assetDownloadManager: AssetDownloadManager,
    @ApplicationContext private val appContext: Context,
    private val assetRepository: AssetRepository,
) : ViewModel() {

    /** For the mic's missing-voice-model download card ([MissingContentCard]). */
    fun getDownloadManager(): AssetDownloadManager = assetDownloadManager

    val recentSearches: StateFlow<List<RecentSearchQuery>> =
        getRecentSearchQueriesUseCase(limit = 20)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val reciterCatalog = MutableStateFlow<List<ReciterCatalog.Reciter>>(emptyList())
    private var reciterLoadJob: kotlinx.coroutines.Job? = null
    private var recitersRefreshed = false

    /** Cache-first, loaded on opening search rather than on every keystroke. */
    fun loadReciters() {
        if (recitersRefreshed || reciterLoadJob?.isActive == true) return
        reciterLoadJob = viewModelScope.launch {
            try {
                if (reciterCatalog.value.isEmpty()) {
                    reciterCatalog.value = ReciterCatalog.cached(appContext).orEmpty()
                }
                reciterCatalog.value = ReciterCatalog.fetch(appContext)
                recitersRefreshed = true
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Retain cached matches; reopening search retries the catalogue.
                android.util.Log.w("ReciterSearch", "Could not refresh reciters", failure)
            }
        }
    }

    val reciterResults: StateFlow<List<ReciterCatalog.Reciter>> =
        combine(_searchQuery, reciterCatalog) { query, catalog ->
            if (query.trim().length < SEARCH_QUERY_MIN_LENGTH) emptyList()
            else catalog.filter { com.starception.submission.feature.quran.hasCompleteQuran(it.surahs) && ReciterCatalog.matchesSearch(it, query) }
                .distinctBy { com.starception.submission.core.images.reciterPersonKey(it.name) }.take(8)
        }.flowOn(Dispatchers.Default).stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
        )

    /**
     * Fast path: surahs, Quranic duas, popular verses, and Fortress chapter
     * titles — all tokenized + ranked in-memory. Runs at 50ms debounce so
     * results materialise almost as fast as the user types.
     */
    val inMemoryResults: StateFlow<InMemorySearchResult> =
        _searchQuery
            .debounce(50)
            .flatMapLatest { query ->
                val trimmed = query.trim()
                if (trimmed.length < SEARCH_QUERY_MIN_LENGTH) {
                    flowOf(InMemorySearchResult())
                } else {
                    flow {
                        val t0 = System.nanoTime()
                        val r = inMemorySearchService.search(trimmed, limitPerSource = 5)
                        android.util.Log.d(
                            "SearchPerf",
                            "VM inMemory emit('$trimmed') after ${(System.nanoTime() - t0) / 1_000_000}ms",
                        )
                        emit(r)
                    }
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = InMemorySearchResult(),
            )

    /** Topics + News FTS, unchanged. SQL-backed, 120ms debounce. */
    val searchResults: StateFlow<UserSearchResult> =
        _searchQuery
            .debounce(120)
            .flatMapLatest { query ->
                val trimmed = query.trim()
                if (trimmed.length < SEARCH_QUERY_MIN_LENGTH) {
                    flowOf(UserSearchResult())
                } else {
                    getSearchContentsUseCase(trimmed)
                        .catch { emit(UserSearchResult()) }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = UserSearchResult(),
            )

    /**
     * Ayah text search — every tokenized word must appear in the ayah text via
     * a multi-LIKE AND. Falls back to the raw trimmed query if tokenization
     * yields nothing (1-char queries, all-stop-word queries) so users still
     * get something.
     */
    val ayahResults: StateFlow<List<AyahEntity>> =
        _searchQuery
            .debounce(120)
            .flatMapLatest { query ->
                val trimmed = query.trim()
                if (trimmed.length < SEARCH_QUERY_MIN_LENGTH) {
                    flowOf(emptyList())
                } else {
                    flow {
                        val tokens = pickQueryTokens(trimmed)
                        if (tokens.isEmpty()) {
                            emit(emptyList())
                            return@flow
                        }
                        val t0 = System.nanoTime()
                        val result = runCatching {
                            quranDao.searchAyahsMultiToken(
                                t0 = tokens[0],
                                t1 = tokens.getOrElse(1) { "" },
                                t2 = tokens.getOrElse(2) { "" },
                                limit = 12,
                            )
                        }.getOrDefault(emptyList())
                        android.util.Log.d(
                            "SearchPerf",
                            "VM ayah emit('$trimmed') sql=${(System.nanoTime() - t0) / 1_000_000}ms n=${result.size}",
                        )
                        emit(result)
                    }
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /**
     * Fortress of the Muslim invocation search — multi-token AND across arabic,
     * transliteration, translation, context AND the chapter title via JOIN.
     * Chapter-title hits float to the top so typing "anxiety" surfaces the
     * Distress & Anxiety chapter's invocations first.
     */
    val fortressDuaResults: StateFlow<List<Dua>> =
        _searchQuery
            .debounce(120)
            .flatMapLatest { query ->
                val trimmed = query.trim()
                if (trimmed.length < SEARCH_QUERY_MIN_LENGTH) {
                    flowOf(emptyList())
                } else {
                    flow {
                        val tokens = pickQueryTokens(trimmed)
                        if (tokens.isEmpty()) {
                            emit(emptyList())
                            return@flow
                        }
                        val t0 = System.nanoTime()
                        val result = runCatching {
                            duaRepository.searchDuasMultiToken(tokens, limit = 20)
                        }.getOrDefault(emptyList())
                        android.util.Log.d(
                            "SearchPerf",
                            "VM fortress emit('$trimmed') sql=${(System.nanoTime() - t0) / 1_000_000}ms n=${result.size}",
                        )
                        emit(result)
                    }
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /**
     * Searches the downloaded Bukhari database directly. The general FTS database is a
     * generated snapshot, so it can be older than a collection downloaded later.
     */
    val bukhariHadithResults: StateFlow<List<HadithEntity>> =
        _searchQuery
            .debounce(120)
            .flatMapLatest { query ->
                val trimmed = query.trim()
                if (trimmed.length < SEARCH_QUERY_MIN_LENGTH) {
                    flowOf(emptyList())
                } else {
                    flow {
                        if (!HadithDatabase.isDatabaseAvailable(appContext, BUKHARI_DATABASE)) {
                            emit(emptyList())
                            return@flow
                        }
                        val normalizedQuery = SearchTokenizer.normalize(trimmed)
                        val hasBukhariIntent = BUKHARI_INTENT_WORDS.any { intent ->
                            Regex("(?:^|\\s)$intent(?:\\s|$)").containsMatchIn(normalizedQuery)
                        }
                        val explicitId = when {
                            trimmed.all(Char::isDigit) -> trimmed.toIntOrNull()
                            hasBukhariIntent -> Regex("\\d{1,4}").find(normalizedQuery)
                                ?.value?.toIntOrNull()
                            else -> null
                        }?.takeIf { it in 1..BUKHARI_HADITH_COUNT }
                        val tokens = SearchTokenizer.tokenize(trimmed)
                            .filterNot { it in BUKHARI_INTENT_WORDS }
                            .take(3)
                        val numericId = explicitId ?: tokens.singleOrNull()?.toIntOrNull()
                            ?.takeIf { it in 1..BUKHARI_HADITH_COUNT }
                        val dao = HadithDatabase.getInstance(
                            appContext,
                            BUKHARI_DATABASE,
                            assetRepository,
                        ).hadithDao()
                        val results = when {
                            BukhariSearchReference.matchesQuery(trimmed) -> listOfNotNull(
                                dao.getHadithById(BukhariSearchReference.localId)?.takeIf {
                                    BukhariSearchReference.verifies(it.id, it.textArabic)
                                },
                            )
                            numericId != null -> listOfNotNull(dao.getHadithById(numericId))
                            tokens.isEmpty() -> emptyList()
                            else -> searchBukhariWithSearchTerms(dao, tokens)
                        }
                        emit(results)
                    }.catch { emit(emptyList()) }
                }
            }
            .flowOn(Dispatchers.IO)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** Search indexed book/chapter aliases when the downloaded Bukhari DB has them. */
    private suspend fun searchBukhariWithSearchTerms(
        dao: com.starception.submission.core.hadithdatabase.HadithDao,
        tokens: List<String>,
    ): List<HadithEntity> {
        val slots = (0 until 3).map { tokens.getOrElse(it) { "" } }
        val slotSql = slots.joinToString(" AND ") {
            "(? = '' OR h.text_plain LIKE '%' || ? || '%' " +
                "OR h.text_arabic LIKE '%' || ? || '%' OR EXISTS (" +
                "SELECT 1 FROM hadith_search_terms s " +
                "WHERE s.hadith_id = h.id AND s.term LIKE '%' || ? || '%'" +
                "))"
        }
        val arguments = buildList<Any?> {
            slots.forEach { token -> repeat(4) { add(token) } }
            add(BUKHARI_RESULT_LIMIT)
        }.toTypedArray()
        val query = SimpleSQLiteQuery(
            "SELECT h.* FROM hadiths h WHERE $slotSql ORDER BY h.id ASC LIMIT ?",
            arguments,
        )
        return try {
            dao.searchHadithsWithSearchTerms(query)
        } catch (_: Exception) {
            // Existing installations may still have the pre-metadata Room copy until the
            // updated collection asset is downloaded. Keep ordinary text search working there.
            dao.searchHadithsMultiToken(
                t0 = slots[0],
                t1 = slots[1],
                t2 = slots[2],
                limit = BUKHARI_RESULT_LIMIT,
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun saveSearchQuery(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            recentSearchRepository.insertOrReplaceRecentSearch(query.trim())
        }
    }

    /**
     * Return the up-to-3 most informative tokens for an SQL multi-LIKE query.
     * Stop words are dropped; if every word is a stop word, keep the longest
     * so a bare "dua" / "surah" still searches.
     */
    private fun pickQueryTokens(trimmed: String): List<String> {
        val tokens = SearchTokenizer.tokenize(trimmed)
        if (tokens.isNotEmpty()) return tokens.take(3)
        return listOf(trimmed.lowercase()).filter { it.length >= SEARCH_QUERY_MIN_LENGTH }
    }

    private companion object {
        const val SEARCH_QUERY_MIN_LENGTH = 2
        const val BUKHARI_DATABASE = "sahih_bukhari.db"
        const val BUKHARI_HADITH_COUNT = 7_277
        const val BUKHARI_RESULT_LIMIT = 8
        val BUKHARI_INTENT_WORDS = setOf(
            "bukhari",
            "bukari",
            "sahih",
            "hadith",
            "hadis",
            "hadeeth",
            "number",
            "no",
        )
    }
}
