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

package com.starception.submission.shared.quran

import cnames.structs.sqlite3
import cnames.structs.sqlite3_stmt
import com.starception.submission.core.assets.AssetPlatform
import com.starception.submission.shared.database.resolveDatabaseAsset
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import sqlite3.SQLITE_DONE
import sqlite3.SQLITE_OK
import sqlite3.SQLITE_OPEN_READONLY
import sqlite3.SQLITE_ROW
import sqlite3.sqlite3_bind_int
import sqlite3.sqlite3_bind_text
import sqlite3.sqlite3_close
import sqlite3.sqlite3_column_int
import sqlite3.sqlite3_column_text
import sqlite3.sqlite3_errmsg
import sqlite3.sqlite3_finalize
import sqlite3.sqlite3_open_v2
import sqlite3.sqlite3_prepare_v2
import sqlite3.sqlite3_step

private val iosQuranVerseRepository: QuranVerseRepository by lazy { IosQuranVerseRepository() }

actual fun createQuranVerseRepository(): QuranVerseRepository = iosQuranVerseRepository

private class IosQuranVerseRepository : QuranVerseRepository {
    private val cacheMutex = Mutex()
    private val versesBySurah = mutableMapOf<Pair<Int, QuranTranslationLanguage>, List<QuranVerse>>()
    private val metadataBySurah = mutableMapOf<Int, QuranSurahMetadata?>()

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun shortLocalTranslations(
        language: QuranTranslationLanguage,
    ): List<QuranAyahTranslation> = withContext(Dispatchers.Default) {
        if (language == QuranTranslationLanguage.None) return@withContext emptyList()
        val key = "databases/quran/quran_${language.code}.db"
        val path = AssetPlatform.cachedPath(key) ?: AssetPlatform.bundledPath(key)
            ?: return@withContext emptyList()
        val whitespace = Regex("\\s+")
        memScoped {
            val database = alloc<CPointerVar<sqlite3>>()
            try {
                check(sqlite3_open_v2(path, database.ptr, SQLITE_OPEN_READONLY, null) == SQLITE_OK) {
                    "Unable to open the local Quran translation"
                }
                val statement = alloc<CPointerVar<sqlite3_stmt>>()
                val sql = """
                    SELECT s.number, a.number_in_surah, a.text FROM ayahs a
                    JOIN surahs s ON s.id = a.surah_id
                    WHERE s.number BETWEEN 1 AND 114 AND a.number_in_surah > 0
                        AND length(trim(a.text)) BETWEEN 12 AND 180
                """.trimIndent()
                check(sqlite3_prepare_v2(database.value, sql, -1, statement.ptr, null) == SQLITE_OK) {
                    "Unable to prepare the local Quran translation query"
                }
                try {
                    buildList {
                        while (true) {
                            when (sqlite3_step(statement.value)) {
                                SQLITE_ROW -> {
                                    val text = sqlite3_column_text(statement.value, 2)
                                        ?.reinterpret<ByteVar>()?.toKString()
                                        ?.let(::cleanQuranText)?.replace(whitespace, " ")?.trim().orEmpty()
                                    if (text.length in 12..100) add(QuranAyahTranslation(
                                        surahNumber = sqlite3_column_int(statement.value, 0),
                                        ayahNumber = sqlite3_column_int(statement.value, 1),
                                        text = text,
                                    ))
                                }
                                SQLITE_DONE -> break
                                else -> error("Unable to read the local Quran translation")
                            }
                        }
                    }
                } finally {
                    statement.value?.let(::sqlite3_finalize)
                }
            } finally {
                database.value?.let(::sqlite3_close)
            }
        }
    }

    override suspend fun getVersesBySurah(
        surahNumber: Int,
        language: QuranTranslationLanguage,
    ): List<QuranVerse> {
        require(surahNumber in 1..114) { "Surah number must be between 1 and 114" }
        val key = surahNumber to language
        cacheMutex.withLock { versesBySurah[key] }?.let { return it }
        val verses = withContext(Dispatchers.Default) { readVerses(surahNumber, language) }
        cacheMutex.withLock { versesBySurah[key] = verses }
        return verses
    }

    override suspend fun getSurahMetadata(surahNumber: Int): QuranSurahMetadata? {
        require(surahNumber in 1..114) { "Surah number must be between 1 and 114" }
        cacheMutex.withLock {
            if (surahNumber in metadataBySurah) return metadataBySurah[surahNumber]
        }
        val metadata = withContext(Dispatchers.Default) { readSurahMetadata(surahNumber) }
        cacheMutex.withLock { metadataBySurah[surahNumber] = metadata }
        return metadata
    }

    @OptIn(ExperimentalForeignApi::class)
    private suspend fun readSurahMetadata(surahNumber: Int): QuranSurahMetadata? {
        val databasePath = resolveDatabaseAsset(
            bundledPath = NSBundle.mainBundle.pathForResource("quran", ofType = "db"),
            remotePath = "databases/quran/quran.db",
            cacheName = "quran.db",
        )
        return memScoped {
            val database = alloc<CPointerVar<sqlite3>>()
            val openResult = sqlite3_open_v2(databasePath, database.ptr, SQLITE_OPEN_READONLY, null)
            if (openResult != SQLITE_OK) {
                val message = database.value.errorMessage()
                database.value?.let(::sqlite3_close)
                error("Unable to open Quran database: $message")
            }
            try {
                val statement = alloc<CPointerVar<sqlite3_stmt>>()
                val sql = "SELECT name_en_translation, total_verses FROM surahs WHERE number = ?"
                check(sqlite3_prepare_v2(database.value, sql, -1, statement.ptr, null) == SQLITE_OK) {
                    "Unable to prepare surah metadata query: ${database.value.errorMessage()}"
                }
                try {
                    check(sqlite3_bind_int(statement.value, 1, surahNumber) == SQLITE_OK) {
                        "Unable to bind surah number: ${database.value.errorMessage()}"
                    }
                    if (sqlite3_step(statement.value) == SQLITE_ROW) {
                        QuranSurahMetadata(
                            nameTranslation = sqlite3_column_text(statement.value, 0)
                                ?.reinterpret<ByteVar>()
                                ?.toKString()
                                .orEmpty(),
                            totalVerses = sqlite3_column_int(statement.value, 1),
                        )
                    } else {
                        null
                    }
                } finally {
                    statement.value?.let(::sqlite3_finalize)
                }
            } finally {
                database.value?.let(::sqlite3_close)
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    override suspend fun searchAyahs(query: String, limit: Int): List<QuranVerse> =
        withContext(Dispatchers.Default) {
            val term = query.trim()
            if (term.isEmpty()) {
                emptyList()
            } else {
                val databasePath = resolveDatabaseAsset(
                    bundledPath = NSBundle.mainBundle.pathForResource("quran", ofType = "db"),
                    remotePath = "databases/quran/quran.db",
                    cacheName = "quran.db",
                )
                memScoped {
                    val database = alloc<CPointerVar<sqlite3>>()
                    val openResult = sqlite3_open_v2(databasePath, database.ptr, SQLITE_OPEN_READONLY, null)
                    if (openResult != SQLITE_OK) {
                        val message = database.value.errorMessage()
                        database.value?.let(::sqlite3_close)
                        error("Unable to open Quran database: $message")
                    }
                    try {
                        val statement = alloc<CPointerVar<sqlite3_stmt>>()
                        val sql = """
                        SELECT id, surah_number, number_in_surah, text, page, juz_id
                        FROM ayahs
                        WHERE text LIKE ?
                        ORDER BY id ASC
                        LIMIT ?
                        """.trimIndent()
                        val prepareResult = sqlite3_prepare_v2(database.value, sql, -1, statement.ptr, null)
                        if (prepareResult != SQLITE_OK) {
                            error("Unable to prepare ayah search: ${database.value.errorMessage()}")
                        }
                        try {
                            sqlite3_bind_text(statement.value, 1, "%$term%", -1, SQLITE_TRANSIENT)
                            sqlite3_bind_int(statement.value, 2, limit)
                            buildList {
                                while (true) {
                                    when (sqlite3_step(statement.value)) {
                                        SQLITE_ROW -> add(
                                            QuranVerse(
                                                id = sqlite3_column_int(statement.value, 0),
                                                surahNumber = sqlite3_column_int(statement.value, 1),
                                                numberInSurah = sqlite3_column_int(statement.value, 2),
                                                arabicText = cleanQuranText(
                                                    sqlite3_column_text(statement.value, 3)
                                                        ?.reinterpret<ByteVar>()?.toKString().orEmpty(),
                                                ),
                                                page = sqlite3_column_int(statement.value, 4),
                                                juz = sqlite3_column_int(statement.value, 5),
                                                translation = "",
                                            ),
                                        )
                                        SQLITE_DONE -> break
                                        else -> error("Unable to step through ayah search")
                                    }
                                }
                            }
                        } finally {
                            sqlite3_finalize(statement.value)
                        }
                    } finally {
                        sqlite3_close(database.value)
                    }
                }
            }
        }

    @OptIn(ExperimentalForeignApi::class)
    private suspend fun readVerses(
        surahNumber: Int,
        language: QuranTranslationLanguage,
    ): List<QuranVerse> {
        val databasePath = resolveDatabaseAsset(
            bundledPath = NSBundle.mainBundle.pathForResource("quran", ofType = "db"),
            remotePath = "databases/quran/quran.db",
            cacheName = "quran.db",
        )
        val translations = if (language == QuranTranslationLanguage.None) {
            emptyMap()
        } else {
            runCatching { readTranslations(surahNumber, language) }.getOrDefault(emptyMap())
        }
        return memScoped {
            val database = alloc<CPointerVar<sqlite3>>()
            val openResult = sqlite3_open_v2(databasePath, database.ptr, SQLITE_OPEN_READONLY, null)
            if (openResult != SQLITE_OK) {
                val message = database.value.errorMessage()
                database.value?.let(::sqlite3_close)
                error("Unable to open Quran database: $message")
            }

            try {
                val statement = alloc<CPointerVar<sqlite3_stmt>>()
                val sql = """
                SELECT id, surah_number, number_in_surah, text, page, juz_id
                FROM ayahs
                WHERE surah_number = ?
                ORDER BY number_in_surah ASC
                """.trimIndent()
                val prepareResult = sqlite3_prepare_v2(database.value, sql, -1, statement.ptr, null)
                if (prepareResult != SQLITE_OK) {
                    error("Unable to prepare Quran query: ${database.value.errorMessage()}")
                }

                try {
                    check(sqlite3_bind_int(statement.value, 1, surahNumber) == SQLITE_OK) {
                        "Unable to bind surah number: ${database.value.errorMessage()}"
                    }
                    buildList {
                        while (true) {
                            when (sqlite3_step(statement.value)) {
                                SQLITE_ROW -> add(
                                    QuranVerse(
                                        id = sqlite3_column_int(statement.value, 0),
                                        surahNumber = sqlite3_column_int(statement.value, 1),
                                        numberInSurah = sqlite3_column_int(statement.value, 2),
                                        arabicText = cleanQuranText(
                                            sqlite3_column_text(statement.value, 3)
                                                ?.reinterpret<ByteVar>()
                                                ?.toKString()
                                                ?: error("Ayah text is missing"),
                                        ),
                                        page = sqlite3_column_int(statement.value, 4),
                                        juz = sqlite3_column_int(statement.value, 5),
                                        translation = translations[sqlite3_column_int(statement.value, 2)].orEmpty(),
                                    ),
                                )
                                SQLITE_DONE -> break
                                else -> error("Unable to read Quran ayahs: ${database.value.errorMessage()}")
                            }
                        }
                    }
                } finally {
                    statement.value?.let(::sqlite3_finalize)
                }
            } finally {
                database.value?.let(::sqlite3_close)
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private suspend fun readTranslations(
        surahNumber: Int,
        language: QuranTranslationLanguage,
    ): Map<Int, String> {
        // English ships in the app bundle; every other language resolves from
        // the CDN (databases/quran/quran_XX.db) and downloads on demand.
        val databasePath = resolveDatabaseAsset(
            bundledPath = if (language == QuranTranslationLanguage.English) {
                NSBundle.mainBundle.pathForResource("quran_en", ofType = "db")
            } else {
                null
            },
            remotePath = "databases/quran/quran_${language.code}.db",
            cacheName = "quran_${language.code}.db",
        )
        return memScoped {
            val database = alloc<CPointerVar<sqlite3>>()
            val openResult = sqlite3_open_v2(databasePath, database.ptr, SQLITE_OPEN_READONLY, null)
            if (openResult != SQLITE_OK) {
                val message = database.value.errorMessage()
                database.value?.let(::sqlite3_close)
                error("Unable to open Quran translation database: $message")
            }
            try {
                val statement = alloc<CPointerVar<sqlite3_stmt>>()
                val sql = """
                SELECT number_in_surah, text
                FROM ayahs
                WHERE surah_number = ?
                ORDER BY number_in_surah ASC
                """.trimIndent()
                check(sqlite3_prepare_v2(database.value, sql, -1, statement.ptr, null) == SQLITE_OK) {
                    "Unable to prepare Quran translation query: ${database.value.errorMessage()}"
                }
                try {
                    check(sqlite3_bind_int(statement.value, 1, surahNumber) == SQLITE_OK)
                    buildMap {
                        while (true) {
                            when (sqlite3_step(statement.value)) {
                                SQLITE_ROW -> put(
                                    sqlite3_column_int(statement.value, 0),
                                    cleanQuranText(
                                        sqlite3_column_text(statement.value, 1)
                                            ?.reinterpret<ByteVar>()
                                            ?.toKString()
                                            .orEmpty(),
                                    ),
                                )
                                SQLITE_DONE -> break
                                else -> error(
                                    "Unable to read Quran translations: ${database.value.errorMessage()}",
                                )
                            }
                        }
                    }
                } finally {
                    statement.value?.let(::sqlite3_finalize)
                }
            } finally {
                database.value?.let(::sqlite3_close)
            }
        }
    }
}

/** Tells SQLite to copy bound text before the Kotlin-managed bytes are freed. */
@OptIn(ExperimentalForeignApi::class)
private val SQLITE_TRANSIENT: CPointer<CFunction<(COpaquePointer?) -> Unit>>? =
    (-1L).toCPointer()

@OptIn(ExperimentalForeignApi::class)
private fun CPointer<sqlite3>?.errorMessage(): String =
    this?.let { sqlite3_errmsg(it)?.toKString() } ?: "Unknown SQLite error"
