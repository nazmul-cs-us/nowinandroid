package com.starception.submission.feature.prayertimes

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class FurtherReadingQuranPassageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun reset() { cleanUp() }
    @After fun cleanUp() {
        for (language in listOf("bn", "en")) context.deleteDatabase("quran_${language}_instance")
    }

    @Test fun shortAyahsExpandIntoAConsecutivePassageWithAnAccurateRange() {
        val result = selectQuranReadingPassage((1..6).associateWith { "Stored verse $it." }, 1, "en")!!
        assertEquals("1–4", result.ayahRange)
        assertEquals("Stored verse 1. Stored verse 2. Stored verse 3. Stored verse 4.", result.text)
    }

    @Test fun longVersesAreKeptWholeAndDoNotNeedUnrelatedPadding() {
        val original = "A complete stored translation. ".repeat(15).trim()
        val result = selectQuranReadingPassage(mapOf(4 to original, 5 to "Next verse"), 4, "en")!!
        assertEquals(original, result.text)
        assertEquals("4", result.ayahRange)
    }

    @Test fun missingVersesAreNotSkipped() {
        val result = selectQuranReadingPassage(mapOf(1 to "First verse", 3 to "Third verse"), 1, "en")!!
        assertEquals("First verse", result.text)
        assertEquals("1", result.ayahRange)
        assertNull(selectQuranReadingPassage(mapOf(3 to "Third verse"), 1, "en"))
    }

    @Test fun requestedAyahRemainsTheStartOfTheReading() {
        val result = selectQuranReadingPassage((1..8).associateWith { "Stored verse $it." }, 4, "bn")!!
        assertEquals(4, result.firstAyah)
        assertEquals(7, result.lastAyah)
        assertEquals("bn", result.languageCode)
    }

    @Test fun loaderUsesTheSelectedLocalTranslation() {
        install("bn", 107, mapOf(1 to "প্রথম আয়াত।", 2 to "দ্বিতীয় আয়াত।", 3 to "তৃতীয় আয়াত।", 4 to "চতুর্থ আয়াত।"))
        install("en", 107, mapOf(1 to "English source"))
        val result = loadFurtherReadingQuranPassage(context, 107, 1, "bn")!!
        assertEquals("bn", result.languageCode)
        assertEquals("1–4", result.ayahRange)
        assertEquals("প্রথম আয়াত। দ্বিতীয় আয়াত। তৃতীয় আয়াত। চতুর্থ আয়াত।", result.text)
    }

    @Test fun unavailableTranslationFallsBackAsOneEnglishPassage() {
        install("en", 107, mapOf(1 to "First source verse", 2 to "Second source verse"))
        val result = loadFurtherReadingQuranPassage(context, 107, 1, "bn")!!
        assertEquals("en", result.languageCode)
        assertEquals("1–2", result.ayahRange)
        assertEquals("First source verse Second source verse", result.text)
    }

    @Test fun loaderNeverContinuesIntoAnotherSurah() {
        install("en", 107, mapOf(7 to "Last verse in selected surah"))
        install("en", 108, mapOf(1 to "A different surah"))
        val result = loadFurtherReadingQuranPassage(context, 107, 7, "en")!!
        assertEquals("7", result.ayahRange)
        assertEquals("Last verse in selected surah", result.text)
        assertTrue(!result.text.contains("different"))
    }

    private fun install(language: String, surah: Int, verses: Map<Int, String>) {
        val file = context.getDatabasePath("quran_${language}_instance").apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL("CREATE TABLE IF NOT EXISTS surahs(id INTEGER PRIMARY KEY, number INTEGER)")
            database.execSQL("CREATE TABLE IF NOT EXISTS ayahs(surah_id INTEGER, number_in_surah INTEGER, text TEXT)")
            database.execSQL("INSERT OR IGNORE INTO surahs VALUES(?, ?)", arrayOf(surah + 1000, surah))
            for ((number, text) in verses) database.execSQL("INSERT INTO ayahs VALUES(?, ?, ?)", arrayOf(surah + 1000, number, text))
        }
    }
}
