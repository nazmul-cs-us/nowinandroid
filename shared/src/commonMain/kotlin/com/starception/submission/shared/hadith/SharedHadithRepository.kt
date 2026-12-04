/*
 * Copyright 2021 The Android Open Source Project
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

package com.starception.submission.shared.hadith

data class SharedHadith(
    val id: Int,
    val arabic: String,
    val english: String,
    val explanation: String = "",
)

interface SharedHadithRepository {
    suspend fun getHadith(id: Int): SharedHadith?
    suspend fun getHadiths(firstId: Int, lastId: Int): List<SharedHadith>

    /**
     * Shama'il At-Tirmidhi. Same [SharedHadith] shape, read from the
     * shamayele_tirmidhi_complete database; the English field prefers the
     * curated hadith_details translation when present.
     */
    suspend fun getShamayelHadith(id: Int): SharedHadith? = getShamayelHadiths(id, id).firstOrNull()
    suspend fun getShamayelHadiths(firstId: Int, lastId: Int): List<SharedHadith>

    /**
     * Any [com.starception.submission.core.model.data.HadithCollections]
     * registry collection, resolved from `databases/hadith/<databaseFile>`.
     * Rows whose translation column is null (Arabic-only editions) return an
     * empty English string.
     */
    suspend fun getCollectionHadith(
        databaseFile: String,
        id: Int,
    ): SharedHadith? = getCollectionHadiths(databaseFile, id, id).firstOrNull()

    suspend fun getCollectionHadiths(
        databaseFile: String,
        firstId: Int,
        lastId: Int,
    ): List<SharedHadith> = emptyList()

    /** Ordered IDs from the installed collection, including any gaps in its numbering. */
    suspend fun getCollectionHadithIds(databaseFile: String): List<Int> = emptyList()

    /** The evenly spread sample ids the AI book generator classifies. */
    suspend fun getCollectionHadithsByIds(
        databaseFile: String,
        ids: List<Int>,
    ): List<SharedHadith> = emptyList()

    /** Only locally available books; opening the tile must not download the corpus. */
    suspend fun availableCollectionDatabaseFiles(): List<String> = emptyList()

    suspend fun searchCollectionHadiths(databaseFile: String, queries: List<String>, limit: Int = 12): List<SharedHadith> = emptyList()

    /** Full-text Bukhari search over the English text, for search suggestions. */
    suspend fun searchBukhari(query: String, limit: Int = 10): List<SharedHadith> = emptyList()
}

expect fun createSharedHadithRepository(): SharedHadithRepository
