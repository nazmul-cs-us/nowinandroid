package com.starception.submission.feature.prayertimes

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.hadithdatabase.HadithDatabase
import com.starception.submission.core.translation.TranslationService
import com.starception.submission.ml.DeenlyKnowledgeDecision
import com.starception.submission.ml.DeenlyKnowledgeModel
import com.starception.submission.ml.DeenlyKnowledgeTask
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeHadithPassageTranslationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val target = NowNudgeKnowledgeTarget.Hadith("Sahih al-Bukhari", "sahih_bukhari.db", 615)
    private val abuDawud = target.copy(collectionName = "Sunan Abu Dawud", databaseFile = "sunan_abu_dawud.db")
    private val english = "Narrated Malik: Two men came with the intention of a journey."
    private val bengali = "সফরের উদ্দেশ্যে দুজন ব্যক্তি এসেছিলেন।"

    @Before
    fun setUp() {
        resetTranslationService()
        TranslationService.getInstance(context).clearCache()
    }

    @After
    fun cleanUp() {
        HadithDatabase.closeAll()
        context.deleteDatabase("hadith_${target.databaseFile}")
        context.deleteDatabase("hadith_${abuDawud.databaseFile}")
        TranslationService.getInstance(context).clearCache()
        resetTranslationService()
    }

    @Test
    fun homeReusesReadersBengaliTranslationOfTheExactEnglishRow() = runBlocking {
        installCollection(english)
        cacheReaderTranslation(english, bengali)

        val reading = loadHomePassageTranslation(context, target, "bn")!!

        assertEquals(bengali, reading.text)
        assertTrue(reading.machineTranslated)
        assertTrue(reading.notice.contains("May contain errors"))
    }

    @Test
    fun storedBengaliIsPreferredOverMachineTranslation() = runBlocking {
        installCollection(bengali)
        cacheReaderTranslation(bengali, "Incorrect cached translation")

        val reading = loadHomePassageTranslation(context, target, "bn")!!

        assertEquals(bengali, reading.text)
        assertFalse(reading.machineTranslated)
    }

    @Test
    fun abuDawudHomePreviewUsesTheBengaliTranslationSectionFromHadithDetail() = runBlocking {
        val plain = "The Prophet kissed one of his wives and went out to pray."
        val teaching = "নবী তাঁর একজন স্ত্রীকে চুম্বন করে নামাজ পড়তে গেলেন।"
        installCollection(plain, abuDawud)
        cacheReaderTranslation("نص عربي", "আরবি অংশের অনুবাদ।", fromEnglish = false)
        cacheReaderTranslation(plain, "আয়িশা থেকে বর্ণিত, $teaching", fromEnglish = false)

        val reading = loadHomePassageTranslation(context, abuDawud, "bn")!!

        assertTrue(reading.machineTranslated)
        assertEquals(teaching, homePreviewText(abuDawud, reading.text, "bn"))
    }

    @Test
    fun abuDawudReusesTheCachedBengaliTranslationOfTheArabicWhenNeeded() = runBlocking {
        installCollection(english, abuDawud)
        cacheReaderTranslation(english, "Untranslated response", fromEnglish = false)
        cacheReaderTranslation("نص عربي", bengali, fromEnglish = false)

        assertEquals(bengali, loadHomePassageTranslation(context, abuDawud, "bn")?.text)
    }

    @Test
    fun abuDawudSkipsACompilerOpeningAndNarratorChainWhenAnotherBengaliVersionIsAvailable() = runBlocking {
        val chain = "আবু দাউদ বলেন: এটি ইবনে ওয়াহব থেকে বর্ণিত হয়েছে। " +
            "তিনি বললেনঃ জারীর ইবনু হাযিম আমাদের কাছে নাফির সূত্রে বর্ণনা করেছেন।"
        installCollection(english, abuDawud)
        cacheReaderTranslation(english, chain, fromEnglish = false)
        cacheReaderTranslation("نص عربي", bengali, fromEnglish = false)

        assertNull(homePreviewText(abuDawud, chain, "bn"))
        assertEquals(bengali, loadHomePassageTranslation(context, abuDawud, "bn")?.text)
    }

    @Test
    fun homeUsesTheModelToRecoverAnExactBengaliTeachingFromAnAmbiguousTranslation() = runBlocking {
        val chain = "আবু দাউদ বলেন: এটি ইবনে ওয়াহব থেকে বর্ণিত হয়েছে। নাফির সূত্রে বর্ণনা করেছেন।"
        val teaching = "নামাজের সময় হলে তোমাদের একজন আজান দেবে।"
        val translation = "$chain $teaching"
        installCollection(english, abuDawud)
        cacheReaderTranslation(english, translation, fromEnglish = false)
        cacheReaderTranslation("نص عربي", "Untranslated response", fromEnglish = false)

        val reading = loadHomePassageTranslation(context, abuDawud, "bn", extractBengaliTeaching = { text ->
            assertEquals(translation, text)
            val response = """{"contentType":"answer","answer":"আজান দেবে","evidence":"$teaching"}"""
            (DeenlyKnowledgeModel.parseDecision(response, DeenlyKnowledgeTask.ANSWER, text)
                as? DeenlyKnowledgeDecision.GroundedAnswer)?.evidence
        })!!

        assertEquals(teaching, reading.verifiedExcerpt)
        assertEquals(translation, reading.text)
        assertTrue(reading.machineTranslated)
    }

    @Test
    fun homeRejectsTheModelsNarratorChainOrParaphrase() = runBlocking {
        val chain = "আবু দাউদ বলেন: এটি ইবনে ওয়াহব থেকে বর্ণিত হয়েছে।"
        val translation = "$chain নামাজের সময় হলে তোমাদের একজন আজান দেবে।"
        assertNull(extractBengaliHomeHadithTeaching(translation) { chain })
        assertNull(extractBengaliHomeHadithTeaching(translation) { "নামাজের সময় সবাই আজান দেবে।" })
    }

    @Test
    fun bengaliPreviewRecognizesInlineAttributionBeforeTheTeaching() {
        val text = "আবু হুরায়রা বর্ণনা করেন যে, রাসুল (সাঃ) বলেছেনঃ \"$bengali\""

        assertEquals(bengali, homePreviewText(abuDawud, text, "bn"))
    }

    @Test
    fun bengaliPreviewKeepsTheTranslationWhenAttributionHasNoClearBoundary() {
        val text = "মালিকের সূত্রে দুজন ব্যক্তি সফরের উদ্দেশ্যে এসেছিলেন।"

        assertEquals(text, homePreviewText(abuDawud, text, "bn"))
    }

    @Test
    fun unchangedEnglishResponseIsNotPresentedAsBengali() = runBlocking {
        installCollection(english)
        cacheReaderTranslation(english, english)

        assertNull(loadHomePassageTranslation(context, target, "bn"))
    }

    @Test
    fun anotherRecordCannotSupplyAMissingRecordsTranslation() = runBlocking {
        installCollection(english)
        cacheReaderTranslation(english, bengali)

        assertNull(loadHomePassageTranslation(context, target.copy(hadithNumber = 630), "bn"))
    }

    @Test
    fun englishAndTransliterationDoNotRequestAMachineTranslation() = runBlocking {
        installCollection(english)

        assertNull(loadHomePassageTranslation(context, target, "en"))
        assertNull(loadHomePassageTranslation(context, target, "transliteration"))
    }

    private fun cacheReaderTranslation(source: String, translation: String, fromEnglish: Boolean = true) {
        val cacheSource = if (fromEnglish) "en_$source" else source
        context.getSharedPreferences("translation_cache", Context.MODE_PRIVATE).edit()
            .putString("${cacheSource.hashCode()}_bn", translation).commit()
    }

    private fun resetTranslationService() {
        // Robolectric recreates Application/preferences between tests, but this
        // process singleton otherwise retains a previous test's preferences.
        TranslationService::class.java.getDeclaredField("instance").apply {
            isAccessible = true
            set(null, null)
        }
    }

    private fun installCollection(text: String, collection: NowNudgeKnowledgeTarget.Hadith = target) {
        HadithDatabase.closeAll()
        val file = context.getDatabasePath("hadith_${collection.databaseFile}")
        file.parentFile!!.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            database.execSQL("CREATE TABLE hadiths (id INTEGER NOT NULL PRIMARY KEY, text_arabic TEXT NOT NULL, text_plain TEXT, elaboration TEXT)")
            database.execSQL("INSERT INTO hadiths VALUES (615, 'نص عربي', ?, NULL)", arrayOf(text))
            database.version = 2
        }
    }
}
