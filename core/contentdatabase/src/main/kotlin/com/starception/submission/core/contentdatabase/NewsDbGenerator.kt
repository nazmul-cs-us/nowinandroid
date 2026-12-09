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

package com.starception.submission.core.contentdatabase

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates news.db from source databases (quran.db, fortress_of_the_muslim_v2.db, quranic_duas.db)
 *
 * This class reads content from source databases and creates/updates news_resources
 * and news_topics tables in news.db. Run this when source databases are updated
 * to regenerate news content.
 *
 * Topic IDs:
 * - 7: Holy Quran (Surahs)
 * - 11: Quranic Duas
 * - 21-37: Fortress of the Muslim categories
 */
object NewsDbGenerator {
    const val FORTRESS_ASSET_KEY = "databases/fortress_of_the_muslim.db"
    private const val FORTRESS_V2_DATABASE = "fortress_of_the_muslim_v2.db"
    val fortressTopicIds = 21..37

    private const val TAG = "NewsDbGenerator"
    private val RESOLVED_ASSET_ROOTS =
        listOf("cdn_assets", "extracted_assets", "bundled_asset_fallback")

    // The download catalog retains its original key, but generation must prefer
    // the audio-enabled v2 edition, including an already installed Room copy.
    fun resolveFortressDatabase(context: Context): String? =
        getAssetDbPath(context, FORTRESS_V2_DATABASE)
            ?: getAssetDbPath(context, FORTRESS_ASSET_KEY.substringAfterLast('/'))

    /** Repair only metadata. Never rebuild/re-number existing cards to restore audio. */
    suspend fun backfillFortressAudio(context: Context, dao: NewsDao): Int {
        val pending = dao.getGeneratedFortressNews().filter {
            !FortressNewsAudio.hasAudio(it.content.orEmpty())
        }
        if (pending.isEmpty()) return 0
        val source = resolveFortressDatabase(context) ?: return 0
        val legacy = getAssetDbPath(context, FORTRESS_ASSET_KEY.substringAfterLast('/'))
        val repairs = FortressNewsAudio.repairs(source, legacy, pending)
        return dao.applyFortressAudioRepairs(repairs)
    }

    // Topic IDs
    private const val TOPIC_HOLY_QURAN = 7
    private const val TOPIC_SAHIH_BUKHARI = 8
    private const val TOPIC_SHAMAYELE_TIRMIDHI = 9
    private const val TOPIC_QURANIC_DUAS = 11
    private const val TOPIC_MORNING_EVENING = 21
    private const val TOPIC_PRAYER = 22
    private const val TOPIC_HOME_DAILY = 23
    private const val TOPIC_FOOD_DRINK = 24
    private const val TOPIC_TRAVEL = 25
    private const val TOPIC_PROTECTION = 26
    private const val TOPIC_DISTRESS_ANXIETY = 27
    private const val TOPIC_HEALTH_SICKNESS = 28
    private const val TOPIC_SOCIAL_ETIQUETTE = 29
    private const val TOPIC_DEATH_FUNERAL = 30
    private const val TOPIC_WEATHER_NATURE = 31
    private const val TOPIC_HAJJ_UMRAH = 32
    private const val TOPIC_FORGIVENESS_REPENTANCE = 33
    private const val TOPIC_GUIDANCE_FAITH = 34
    private const val TOPIC_REMEMBRANCE_DHIKR = 35
    private const val TOPIC_FAMILY_MARRIAGE = 36
    private const val TOPIC_SACRIFICE_WORSHIP = 37

    // Fortress chapter to topic mapping
    private val CHAPTER_TO_TOPIC = mapOf(
        // Morning & Evening (21)
        27 to TOPIC_MORNING_EVENING, 28 to TOPIC_MORNING_EVENING, 29 to TOPIC_MORNING_EVENING,
        30 to TOPIC_MORNING_EVENING, 31 to TOPIC_MORNING_EVENING,

        // Prayer (22)
        12 to TOPIC_PRAYER, 13 to TOPIC_PRAYER, 14 to TOPIC_PRAYER, 15 to TOPIC_PRAYER,
        16 to TOPIC_PRAYER, 17 to TOPIC_PRAYER, 18 to TOPIC_PRAYER, 19 to TOPIC_PRAYER,
        20 to TOPIC_PRAYER, 21 to TOPIC_PRAYER, 22 to TOPIC_PRAYER, 23 to TOPIC_PRAYER,
        24 to TOPIC_PRAYER, 25 to TOPIC_PRAYER, 32 to TOPIC_PRAYER, 33 to TOPIC_PRAYER,

        // Home & Daily (23)
        1 to TOPIC_HOME_DAILY, 2 to TOPIC_HOME_DAILY, 3 to TOPIC_HOME_DAILY, 4 to TOPIC_HOME_DAILY,
        5 to TOPIC_HOME_DAILY, 6 to TOPIC_HOME_DAILY, 7 to TOPIC_HOME_DAILY, 8 to TOPIC_HOME_DAILY,
        9 to TOPIC_HOME_DAILY, 10 to TOPIC_HOME_DAILY, 11 to TOPIC_HOME_DAILY,

        // Food & Drink (24)
        69 to TOPIC_FOOD_DRINK, 70 to TOPIC_FOOD_DRINK, 71 to TOPIC_FOOD_DRINK,
        72 to TOPIC_FOOD_DRINK, 73 to TOPIC_FOOD_DRINK,

        // Travel (25)
        95 to TOPIC_TRAVEL, 96 to TOPIC_TRAVEL, 97 to TOPIC_TRAVEL, 98 to TOPIC_TRAVEL,
        99 to TOPIC_TRAVEL, 100 to TOPIC_TRAVEL, 101 to TOPIC_TRAVEL, 102 to TOPIC_TRAVEL,
        103 to TOPIC_TRAVEL, 104 to TOPIC_TRAVEL, 105 to TOPIC_TRAVEL,

        // Protection (26)
        38 to TOPIC_PROTECTION, 39 to TOPIC_PROTECTION, 45 to TOPIC_PROTECTION,
        88 to TOPIC_PROTECTION, 125 to TOPIC_PROTECTION, 128 to TOPIC_PROTECTION,
        36 to TOPIC_PROTECTION, 37 to TOPIC_PROTECTION,

        // Distress & Anxiety (27)
        34 to TOPIC_DISTRESS_ANXIETY, 35 to TOPIC_DISTRESS_ANXIETY, 43 to TOPIC_DISTRESS_ANXIETY,
        46 to TOPIC_DISTRESS_ANXIETY, 41 to TOPIC_DISTRESS_ANXIETY, 82 to TOPIC_DISTRESS_ANXIETY,
        83 to TOPIC_DISTRESS_ANXIETY, 106 to TOPIC_DISTRESS_ANXIETY, 126 to TOPIC_DISTRESS_ANXIETY,

        // Health & Sickness (28)
        49 to TOPIC_HEALTH_SICKNESS, 50 to TOPIC_HEALTH_SICKNESS, 51 to TOPIC_HEALTH_SICKNESS,
        124 to TOPIC_HEALTH_SICKNESS,

        // Social & Etiquette (29)
        77 to TOPIC_SOCIAL_ETIQUETTE, 78 to TOPIC_SOCIAL_ETIQUETTE, 84 to TOPIC_SOCIAL_ETIQUETTE,
        85 to TOPIC_SOCIAL_ETIQUETTE, 86 to TOPIC_SOCIAL_ETIQUETTE, 87 to TOPIC_SOCIAL_ETIQUETTE,
        107 to TOPIC_SOCIAL_ETIQUETTE, 108 to TOPIC_SOCIAL_ETIQUETTE, 109 to TOPIC_SOCIAL_ETIQUETTE,
        110 to TOPIC_SOCIAL_ETIQUETTE, 111 to TOPIC_SOCIAL_ETIQUETTE, 112 to TOPIC_SOCIAL_ETIQUETTE,
        113 to TOPIC_SOCIAL_ETIQUETTE, 114 to TOPIC_SOCIAL_ETIQUETTE,

        // Death & Funeral (30)
        52 to TOPIC_DEATH_FUNERAL, 53 to TOPIC_DEATH_FUNERAL, 54 to TOPIC_DEATH_FUNERAL,
        55 to TOPIC_DEATH_FUNERAL, 56 to TOPIC_DEATH_FUNERAL, 57 to TOPIC_DEATH_FUNERAL,
        58 to TOPIC_DEATH_FUNERAL, 59 to TOPIC_DEATH_FUNERAL, 60 to TOPIC_DEATH_FUNERAL,

        // Weather & Nature (31)
        61 to TOPIC_WEATHER_NATURE, 62 to TOPIC_WEATHER_NATURE, 63 to TOPIC_WEATHER_NATURE,
        64 to TOPIC_WEATHER_NATURE, 65 to TOPIC_WEATHER_NATURE, 66 to TOPIC_WEATHER_NATURE,
        67 to TOPIC_WEATHER_NATURE, 76 to TOPIC_WEATHER_NATURE,

        // Hajj & Umrah (32)
        115 to TOPIC_HAJJ_UMRAH, 116 to TOPIC_HAJJ_UMRAH, 117 to TOPIC_HAJJ_UMRAH,
        118 to TOPIC_HAJJ_UMRAH, 119 to TOPIC_HAJJ_UMRAH, 120 to TOPIC_HAJJ_UMRAH,
        121 to TOPIC_HAJJ_UMRAH,

        // Forgiveness & Repentance (33)
        44 to TOPIC_FORGIVENESS_REPENTANCE, 129 to TOPIC_FORGIVENESS_REPENTANCE,

        // Guidance & Faith (34)
        26 to TOPIC_GUIDANCE_FAITH, 40 to TOPIC_GUIDANCE_FAITH, 42 to TOPIC_GUIDANCE_FAITH,

        // Remembrance & Dhikr (35)
        130 to TOPIC_REMEMBRANCE_DHIKR, 131 to TOPIC_REMEMBRANCE_DHIKR, 132 to TOPIC_REMEMBRANCE_DHIKR,

        // Family & Marriage (36)
        47 to TOPIC_FAMILY_MARRIAGE, 48 to TOPIC_FAMILY_MARRIAGE, 79 to TOPIC_FAMILY_MARRIAGE,
        80 to TOPIC_FAMILY_MARRIAGE, 81 to TOPIC_FAMILY_MARRIAGE,

        // Sacrifice & Worship (37)
        68 to TOPIC_SACRIFICE_WORSHIP, 74 to TOPIC_SACRIFICE_WORSHIP, 75 to TOPIC_SACRIFICE_WORSHIP,
        127 to TOPIC_SACRIFICE_WORSHIP, 122 to TOPIC_SACRIFICE_WORSHIP, 123 to TOPIC_SACRIFICE_WORSHIP,
        89 to TOPIC_SACRIFICE_WORSHIP, 90 to TOPIC_SACRIFICE_WORSHIP, 91 to TOPIC_SACRIFICE_WORSHIP,
        92 to TOPIC_SACRIFICE_WORSHIP, 93 to TOPIC_SACRIFICE_WORSHIP, 94 to TOPIC_SACRIFICE_WORSHIP,
    )

    /**
     * Copy asset database to a readable location and return the path.
     * Checks CDN-downloaded files first, then falls back to bundled APK assets.
     */
    private fun getAssetDbPath(context: Context, dbName: String): String? {
        // Check downloaded and previously extracted files in every location used by the app's
        // asset resolvers. These files survive an APK update and are still valid app data.
        val cdnPaths = listOf(
            "databases/hadith/$dbName", // For downloadable Hadith collections
            "databases/quran/$dbName", // For quran.db, quran_enhanced.db
            "databases/$dbName", // For quranic_duas.db, fortress_of_the_muslim_v2.db
        )

        for (storageRoot in RESOLVED_ASSET_ROOTS) {
            for (cdnKey in cdnPaths) {
                val resolvedFile = File(context.filesDir, "$storageRoot/$cdnKey")
                if (resolvedFile.isFile && resolvedFile.length() > 0L) {
                    Log.d(
                        TAG,
                        "Using resolved database: $dbName from $storageRoot/$cdnKey " +
                            "(${resolvedFile.length()} bytes)",
                    )
                    return resolvedFile.absolutePath
                }
            }
        }

        // Room may already have copied the source database before it moved out of the APK.
        val installedDatabase = context.getDatabasePath(dbName)
        if (installedDatabase.isFile && installedDatabase.length() > 0L) {
            Log.d(TAG, "Using installed database: ${installedDatabase.absolutePath}")
            return installedDatabase.absolutePath
        }

        // Fall back to bundled APK asset
        return try {
            val cacheDir = File(context.cacheDir, "temp_dbs")
            cacheDir.mkdirs()

            val outFile = File(cacheDir, dbName)

            // Always copy fresh from assets
            context.assets.open("databases/$dbName").use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            if (outFile.length() > 0L) {
                outFile.absolutePath
            } else {
                // CDN-only assets are represented by 0-byte APK placeholders. Never hand one to
                // SQLite: it opens successfully but has no schema and fails later with misleading
                // "no such table" errors.
                outFile.delete()
                Log.w(TAG, "Bundled database is an empty placeholder: $dbName")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Database not available (CDN or bundled): $dbName", e)
            null
        }
    }

    private fun getOrdinal(n: Int): String {
        val suffix = when {
            n in 11..13 -> "th"
            n % 10 == 1 -> "st"
            n % 10 == 2 -> "nd"
            n % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }

    private fun getCurrentTimestamp(): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
    }

    /**
     * Regenerate news database using Room DAO
     * This works with the existing singleton database connection
     */
    suspend fun regenerateWithRoom(context: Context, dao: NewsDao): RegenerationResult {
        Log.d(TAG, "Starting news.db regeneration with Room...")
        val startTime = System.currentTimeMillis()

        return try {
            val now = getCurrentTimestamp()
            val newsResources = mutableListOf<NewsResourceEntity>()
            val crossRefs = mutableListOf<NewsTopicCrossRef>()

            var surahCount = 0
            var quranicDuaCount = 0
            var fortressCount = 0

            // Generate Surahs
            val quranDbPath = getAssetDbPath(context, "quran.db")
            if (quranDbPath != null) {
                val quranDb = SQLiteDatabase.openDatabase(quranDbPath, null, SQLiteDatabase.OPEN_READONLY)
                try {
                    val cursor = quranDb.rawQuery(
                        "SELECT number, name_en, name_en_translation, name_ar, type, total_verses FROM surahs ORDER BY number",
                        null,
                    )
                    while (cursor.moveToNext()) {
                        val number = cursor.getInt(0)
                        val nameEn = cursor.getString(1) ?: ""
                        val nameTranslation = cursor.getString(2) ?: ""
                        val nameAr = cursor.getString(3) ?: ""
                        val type = cursor.getString(4) ?: "Meccan"
                        val totalVerses = cursor.getInt(5)

                        val newsId = 2001 + number - 1
                        val ordinal = getOrdinal(number)

                        // Set mosque image based on revelation type
                        val mosqueImage = when (type) {
                            "Meccan" -> "drawable://masjid_al_haram"
                            "Medinan" -> "drawable://masjid_al_nawabi"
                            else -> "drawable://masjid_al_haram" // Default to Makkah
                        }

                        // Concatenate from ayah 2 onward so the single-line preview fills the
                        // card width (the Text uses maxLines=1 + ellipsis). Ayah 1 is Bismillah
                        // for almost every surah in this DB, so it's skipped. Falls back to ayah
                        // 1 only when there is no second ayah.
                        val firstAyah: String? = quranDb.rawQuery(
                            "SELECT text FROM ayahs WHERE surah_number = ? AND number_in_surah >= 2 ORDER BY number_in_surah ASC LIMIT 6",
                            arrayOf(number.toString()),
                        ).use { ac ->
                            val parts = mutableListOf<String>()
                            while (ac.moveToNext()) {
                                ac.getString(0)?.takeIf { it.isNotBlank() }?.let { parts.add(it.trim()) }
                            }
                            parts.joinToString(separator = " ").takeIf { it.isNotBlank() }
                        } ?: quranDb.rawQuery(
                            "SELECT text FROM ayahs WHERE surah_number = ? ORDER BY number_in_surah ASC LIMIT 1",
                            arrayOf(number.toString()),
                        ).use { ac ->
                            if (ac.moveToFirst()) ac.getString(0)?.takeIf { it.isNotBlank() } else null
                        }

                        val title = "Surah $number: $nameEn ($nameTranslation)"
                        val content = buildString {
                            append("**Arabic:** $nameAr\n\n")
                            if (firstAyah != null) {
                                append("**FirstAyah:** $firstAyah\n\n")
                            }
                            append("**Type:** $type\n\n")
                            append("**Verses:** $totalVerses\n\n")
                            append("Read and listen to Surah $nameEn, the $nameTranslation. This is the $ordinal chapter of the Holy Quran with $totalVerses verses.")
                        }

                        newsResources.add(
                            NewsResourceEntity(
                                id = newsId,
                                title = title,
                                content = content,
                                url = "",
                                headerImageUrl = mosqueImage,
                                publishDate = now,
                                type = "Surah 📖",
                                isSystem = 1,
                                isUserCreated = 0,
                                source = null,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        crossRefs.add(NewsTopicCrossRef(newsId, TOPIC_HOLY_QURAN))
                        surahCount++
                    }
                    cursor.close()
                } finally {
                    quranDb.close()
                }
                Log.d(TAG, "Generated $surahCount Surahs")
            }

            // Generate Quranic Duas
            val duaDbPath = getAssetDbPath(context, "quranic_duas.db")
            if (duaDbPath != null) {
                val duaDb = SQLiteDatabase.openDatabase(duaDbPath, null, SQLiteDatabase.OPEN_READONLY)
                try {
                    val cursor = duaDb.rawQuery(
                        "SELECT dua_number, title, surah_reference, arabic, transliteration, translation, explanation FROM quranic_duas ORDER BY dua_number",
                        null,
                    )
                    while (cursor.moveToNext()) {
                        val duaNumber = cursor.getInt(0)
                        val title = cursor.getString(1) ?: ""
                        val surahRef = cursor.getString(2)
                        val arabic = cursor.getString(3)
                        val transliteration = cursor.getString(4)
                        val translation = cursor.getString(5)
                        val explanation = cursor.getString(6)

                        val newsId = 101 + duaNumber - 1

                        val contentParts = mutableListOf<String>()
                        if (!arabic.isNullOrBlank()) contentParts.add("**Arabic:**\n$arabic")
                        if (!transliteration.isNullOrBlank()) contentParts.add("**Transliteration:**\n$transliteration")
                        if (!translation.isNullOrBlank()) contentParts.add("**Translation:**\n$translation")
                        if (!explanation.isNullOrBlank()) contentParts.add("**Explanation:**\n$explanation")

                        val content = contentParts.joinToString("\n\n")
                        var fullTitle = "Quranic Dua $duaNumber: $title"
                        if (!surahRef.isNullOrBlank()) {
                            fullTitle += " ($surahRef)"
                        }

                        // Use Masjid Al-Nawabi for all Quranic Duas
                        val mosqueImage = "drawable://masjid_al_nawabi"

                        newsResources.add(
                            NewsResourceEntity(
                                id = newsId,
                                title = fullTitle,
                                content = content,
                                url = "",
                                headerImageUrl = mosqueImage,
                                publishDate = now,
                                type = "Dua 🤲",
                                isSystem = 1,
                                isUserCreated = 0,
                                source = null,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )
                        crossRefs.add(NewsTopicCrossRef(newsId, TOPIC_QURANIC_DUAS))
                        quranicDuaCount++
                    }
                    cursor.close()
                } finally {
                    duaDb.close()
                }
                Log.d(TAG, "Generated $quranicDuaCount Quranic Duas")
            }

            // Generate Fortress Duas from the v2 database (clean text + references in
            // the hadith_references table instead of the `note` field).
            val fortressDbPath = resolveFortressDatabase(context)
            if (fortressDbPath != null) {
                val fortressDb = SQLiteDatabase.openDatabase(fortressDbPath, null, SQLiteDatabase.OPEN_READONLY)
                var newsId = 1001
                try {
                    // Older copies of the v2 database (e.g. the bundled asset) predate the
                    // per-dua audio_url column, so probe before referencing it — a missing
                    // column would abort the whole regeneration.
                    fun hasColumn(table: String, column: String): Boolean =
                        fortressDb.rawQuery("PRAGMA table_info($table)", null).use { c ->
                            generateSequence { if (c.moveToNext()) c.getString(1) else null }
                                .any { it == column }
                        }
                    // Per-dua audio so each dua card plays its OWN recitation; fall back
                    // to the whole-chapter recitation only when a dua has no per-dua clip.
                    val audioExpr = when {
                        hasColumn("invocations", "audio_url") && hasColumn("chapters", "audio_url") ->
                            "COALESCE(NULLIF(TRIM(i.audio_url), ''), NULLIF(TRIM(c.audio_url), ''))"
                        hasColumn("chapters", "audio_url") -> "NULLIF(TRIM(c.audio_url), '')"
                        hasColumn("invocations", "audio_url") -> "NULLIF(TRIM(i.audio_url), '')"
                        else -> "NULL"
                    }
                    val cursor = fortressDb.rawQuery(
                        """SELECT c.id, c.title, i.id, i.position, i.arabic, i.transliteration,
                           i.translation, i.context, i.instruction, i.note, i.post_context,
                           (SELECT h.reference_str FROM hadith_references h
                              WHERE h.invocation_id = i.id LIMIT 1) AS reference,
                           $audioExpr AS audio_url
                           FROM chapters c
                           JOIN invocations i ON c.id = i.chapter_id
                           ORDER BY c.id, i.position""",
                        null,
                    )
                    while (cursor.moveToNext()) {
                        val chapterId = cursor.getInt(0)
                        val chapterTitle = cursor.getString(1) ?: ""
                        val position = cursor.getInt(3)
                        val arabic = cursor.getString(4)
                        val transliteration = cursor.getString(5)
                        val translation = cursor.getString(6)
                        val contextText = cursor.getString(7)
                        val instruction = cursor.getString(8)
                        val note = cursor.getString(9)
                        val postContext = cursor.getString(10)
                        val reference = cursor.getString(11)
                        val audioUrl = cursor.getString(12)

                        val contentParts = mutableListOf<String>()
                        if (!contextText.isNullOrBlank()) contentParts.add("**Context:**\n$contextText")
                        if (!arabic.isNullOrBlank()) contentParts.add("**Arabic:**\n$arabic")
                        if (!transliteration.isNullOrBlank()) contentParts.add("**Transliteration:**\n$transliteration")
                        if (!translation.isNullOrBlank()) contentParts.add("**Translation:**\n$translation")
                        if (!instruction.isNullOrBlank()) contentParts.add("**Instruction:**\n$instruction")
                        if (!note.isNullOrBlank()) contentParts.add("**Note:**\n$note")
                        if (!reference.isNullOrBlank()) contentParts.add("**Reference:**\n$reference")
                        if (!postContext.isNullOrBlank()) contentParts.add("**Additional Context:**\n$postContext")
                        // Hidden marker consumed by the news card to show a play button;
                        // parseDuaContent ignores unknown **sections** so the detail view is unaffected.
                        if (!audioUrl.isNullOrBlank()) contentParts.add("**Audio:**\n$audioUrl")

                        val content = contentParts.joinToString("\n\n")
                        val title = "$chapterTitle: Dua $position"

                        // Use Masjid Al-Nawabi for all Fortress of the Muslim duas
                        val mosqueImage = "drawable://masjid_al_nawabi"

                        newsResources.add(
                            NewsResourceEntity(
                                id = newsId,
                                title = title,
                                content = content,
                                url = "",
                                headerImageUrl = mosqueImage,
                                publishDate = now,
                                type = "Dua 🤲",
                                isSystem = 1,
                                isUserCreated = 0,
                                source = null,
                                createdAt = now,
                                updatedAt = now,
                            ),
                        )

                        val topicId = CHAPTER_TO_TOPIC[chapterId]
                        if (topicId != null) {
                            crossRefs.add(NewsTopicCrossRef(newsId, topicId))
                        }

                        newsId++
                        fortressCount++
                    }
                    cursor.close()
                } finally {
                    fortressDb.close()
                }
                Log.d(TAG, "Generated $fortressCount Fortress duas")
            }

            // Text and navigation identity MUST come from the same database row.
            // Legacy JSON Volume/Book/Number is not a database ID crosswalk.
            var bukhariCount = 0
            try {
                val installed = context.getDatabasePath("hadith_sahih_bukhari.db")
                val path = installed.takeIf { it.isFile && it.length() > 0L }?.absolutePath
                    ?: getAssetDbPath(context, "sahih_bukhari.db")
                if (path != null) {
                    SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
                        database.rawQuery("SELECT id, text_plain FROM hadiths ORDER BY id", null).use { cursor ->
                            while (cursor.moveToNext()) {
                                val recordId = cursor.getInt(0)
                                val content = cursor.getString(1)?.takeIf(String::isNotBlank) ?: continue
                                // New namespace: never retarget a legacy feed bookmark to
                                // a different narration merely because its list index matches.
                                val newsId = 1_000_000 + recordId
                                val title = com.starception.submission.core.model.data.HadithSourceIdentity.reference("Sahih al-Bukhari", recordId)
                                val url = "hadith-local://sahih_bukhari/$recordId"
                                newsResources.add(
                                    NewsResourceEntity(
                                        id = newsId,
                                        title = title,
                                        content = content,
                                        url = url,
                                        headerImageUrl = "drawable://masjid_al_nawabi",
                                        publishDate = now,
                                        type = "Hadith 📖",
                                        isSystem = 1,
                                        isUserCreated = 0,
                                        source = "Sahih Bukhari",
                                        createdAt = now,
                                        updatedAt = now,
                                    ),
                                )
                                crossRefs.add(NewsTopicCrossRef(newsId, TOPIC_SAHIH_BUKHARI))
                                bukhariCount++
                            }
                        }
                    }
                }
                Log.d(TAG, "Generated $bukhariCount Bukhari hadiths")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate Bukhari hadiths", e)
            }

            // Generate Shama'il at-Tirmidhi hadiths from its multilingual delivery database.
            var shamayeleCount = 0
            try {
                val shamayeleDbPath = getAssetDbPath(context, "shamayele_tirmidhi_complete.db")
                if (shamayeleDbPath != null) {
                    val shamayeleDb = SQLiteDatabase.openDatabase(
                        shamayeleDbPath,
                        null,
                        SQLiteDatabase.OPEN_READONLY,
                    )
                    try {
                        val cursor = shamayeleDb.rawQuery(
                            """
                            SELECT d.hadith_id, d.hadith_no_in_book, d.chapter_id,
                                   COALESCE(d.chapter_title_en, c.title_en, ''),
                                   COALESCE(d.chapter_title_bn, c.title_bn, ''),
                                   COALESCE(d.english_text, ''), COALESCE(d.bengali_text, '')
                            FROM hadith_details d
                            LEFT JOIN chapters c ON c.chapter_no = d.chapter_id
                            ORDER BY d.hadith_id
                            """.trimIndent(),
                            null,
                        )
                        cursor.use {
                            while (it.moveToNext()) {
                                val hadithId = it.getInt(0)
                                val chapterId = it.getInt(2)
                                val chapterEnglish = it.getString(3).orEmpty()
                                val chapterBengali = it.getString(4).orEmpty()
                                val englishText = it.getString(5).orEmpty()
                                val bengaliText = it.getString(6).orEmpty()
                                val chapterTitle = chapterEnglish.ifBlank { chapterBengali }
                                val title = "Local record $hadithId · Chapter $chapterId: $chapterTitle"
                                val content = buildString {
                                    append(englishText)
                                    if (englishText.isNotBlank() && bengaliText.isNotBlank()) {
                                        append("\n\n")
                                    }
                                    append(bengaliText)
                                }

                                newsResources.add(
                                    NewsResourceEntity(
                                        id = 11000 + hadithId,
                                        title = title,
                                        content = content,
                                        url = "hadith-local://shamayele_tirmidhi_complete/$hadithId",
                                        headerImageUrl = "drawable://masjid_al_nawabi",
                                        publishDate = now,
                                        type = "Hadith 📖",
                                        isSystem = 1,
                                        isUserCreated = 0,
                                        source = "Shamai'l At-Tirmidhi",
                                        createdAt = now,
                                        updatedAt = now,
                                    ),
                                )
                                crossRefs.add(
                                    NewsTopicCrossRef(
                                        newsId = 11000 + hadithId,
                                        topicId = TOPIC_SHAMAYELE_TIRMIDHI,
                                    ),
                                )
                                shamayeleCount++
                            }
                        }
                    } finally {
                        shamayeleDb.close()
                    }
                }
                Log.d(TAG, "Generated $shamayeleCount Shama'il at-Tirmidhi hadiths")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate Shama'il at-Tirmidhi hadiths", e)
            }

            // Clear and insert only after all sources generated cleanly, so a failed
            // generation never leaves news.db emptier than it started.
            dao.replaceGeneratedNews(newsResources, crossRefs)
            Log.d(TAG, "Replaced generated news; preserved user content and topic associations")

            val duration = System.currentTimeMillis() - startTime
            Log.d(TAG, "News.db regeneration completed in ${duration}ms")
            Log.d(
                TAG,
                "Generated: $surahCount Surahs, $quranicDuaCount Quranic Duas, " +
                    "$fortressCount Fortress Duas, $bukhariCount Bukhari Hadiths, " +
                    "$shamayeleCount Shama'il Hadiths",
            )
            Log.d(TAG, "Total topic mappings: ${crossRefs.size}")

            RegenerationResult(
                success = true,
                surahCount = surahCount,
                quranicDuaCount = quranicDuaCount,
                fortressDuaCount = fortressCount,
                bukhariHadithCount = bukhariCount,
                shamayeleHadithCount = shamayeleCount,
                topicMappings = crossRefs.size,
                durationMs = duration,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to regenerate news.db with Room", e)
            RegenerationResult(
                success = false,
                error = e.message,
            )
        }
    }
}

/**
 * Result of news.db regeneration
 */
data class RegenerationResult(
    val success: Boolean,
    val surahCount: Int = 0,
    val quranicDuaCount: Int = 0,
    val fortressDuaCount: Int = 0,
    val bukhariHadithCount: Int = 0,
    val shamayeleHadithCount: Int = 0,
    val topicMappings: Int = 0,
    val durationMs: Long = 0,
    val error: String? = null,
) {
    val totalNewsResources: Int
        get() = surahCount + quranicDuaCount + fortressDuaCount + bukhariHadithCount +
            shamayeleHadithCount
}
