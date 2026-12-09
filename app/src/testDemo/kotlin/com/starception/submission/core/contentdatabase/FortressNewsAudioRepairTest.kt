package com.starception.submission.core.contentdatabase

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class FortressNewsAudioRepairTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var context: Context
    private lateinit var database: NewsDatabase
    private lateinit var source: File
    private val clip = "https://example.test/audio/fortress/arabic/dua/1.mp3"
    private val chapter = "https://example.test/audio/fortress/arabic/001.mp3"
    private val arabic = "الحَمْـدُ لِلّهِ"

    @Before fun setUp() {
        val root = temporary.newFolder("app")
        context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
            override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }
            override fun getDatabasePath(name: String): File = File(root, "installed/$name").apply { parentFile!!.mkdirs() }
        }
        database = Room.inMemoryDatabaseBuilder(context, NewsDatabase::class.java).build()
        source = File(context.filesDir, "cdn_assets/databases/fortress_of_the_muslim_v2.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(source, null).use {
            it.execSQL("CREATE TABLE chapters (id INTEGER, title TEXT, audio_url TEXT)")
            it.execSQL("CREATE TABLE invocations (id INTEGER, chapter_id INTEGER, arabic TEXT, audio_url TEXT)")
            it.execSQL("INSERT INTO chapters VALUES (1, 'Supplications for when you wake up', ?)", arrayOf(chapter))
            it.execSQL("INSERT INTO invocations VALUES (1, 1, ?, ?)", arrayOf("الْحَمْدُ لِلَّهِ", clip))
        }
        val legacy = File(context.filesDir, "cdn_assets/databases/fortress_of_the_muslim.db")
        SQLiteDatabase.openOrCreateDatabase(legacy, null).use {
            it.execSQL("CREATE TABLE chapters (id INTEGER, title TEXT)")
            it.execSQL("INSERT INTO chapters VALUES (1, 'When waking up')")
        }
    }

    @After fun tearDown() { database.close() }

    private fun card(id: Int = 1144, title: String = "When waking up: Dua 1",
                     content: String = "**Arabic:**\n$arabic\n\n**Translation:**\nPraise belongs to Allah.") = NewsResourceEntity(
        id = id, title = title, content = content, url = "", headerImageUrl = "drawable://masjid_al_nawabi",
        publishDate = "2026-12-08", source = null, createdAt = "original", updatedAt = "original", type = "Dua 🤲",
    )

    @Test fun v2IsPreferredEvenWhenTheOldDatabaseIsAlsoPresent() {
        assertEquals(source.absolutePath, NewsDbGenerator.resolveFortressDatabase(context))
        assertEquals("The download catalog key is intentionally unchanged",
            "databases/fortress_of_the_muslim.db", NewsDbGenerator.FORTRESS_ASSET_KEY)
    }

    @Test fun existingCardsGainAudioWithoutChangingIdsTextDatesOrTopicMappings() = runBlocking {
        val dao = database.newsDao()
        val original = card()
        dao.insertNewsResourceWithTopics(original, listOf(21, 23))
        assertEquals(1, NewsDbGenerator.backfillFortressAudio(context, dao))
        val updated = dao.getGeneratedFortressNews().single()
        assertEquals(original.copy(content = original.content + "\n\n**Audio:**\n$clip"), updated)
        assertEquals(setOf(21, 23), dao.getTopicIdsForNews(original.id).toSet())
        assertEquals(1, dao.getNewsResourceCount())
        assertFalse("Never derive a clip number from news ID 1144", updated.content!!.contains("dua/144.mp3"))
    }

    @Test fun regeneratingNewsUsesV2AndKeepsTheChapterAudioFallback() = runBlocking {
        SQLiteDatabase.openOrCreateDatabase(source, null).use { db ->
            db.execSQL("ALTER TABLE invocations ADD COLUMN position INTEGER DEFAULT 1")
            for (name in listOf("transliteration", "translation", "context", "instruction", "note", "post_context")) {
                db.execSQL("ALTER TABLE invocations ADD COLUMN $name TEXT")
            }
            db.execSQL("CREATE TABLE hadith_references (invocation_id INTEGER, reference_str TEXT)")
            db.execSQL("UPDATE invocations SET audio_url = ' '")
        }
        val result = NewsDbGenerator.regenerateWithRoom(context, database.newsDao())
        assertTrue(result.error, result.success)
        assertEquals(1, result.fortressDuaCount)
        val generated = database.newsDao().getGeneratedFortressNews().single()
        assertEquals("Supplications for when you wake up: Dua 1", generated.title)
        assertTrue(generated.content!!.endsWith("**Audio:**\n$chapter"))
    }

    @Test fun repairIsIdempotentAndDoesNotOverwriteAnExistingAudioUrl() = runBlocking {
        val dao = database.newsDao()
        dao.insertNewsResource(card())
        assertEquals(1, NewsDbGenerator.backfillFortressAudio(context, dao))
        val once = dao.getGeneratedFortressNews()
        assertEquals(0, NewsDbGenerator.backfillFortressAudio(context, dao))
        assertEquals(once, dao.getGeneratedFortressNews())
    }

    @Test fun legacyEditionVariantsFallBackToTheCorrectChapterNotAnUnverifiedDuaNumber() = runBlocking {
        val dao = database.newsDao()
        dao.insertNewsResource(card(content = "**Arabic:**\nنَصٌّ آخَرُ\n\n**Reference:**\nOriginal source"))
        assertEquals(1, NewsDbGenerator.backfillFortressAudio(context, dao))
        val content = dao.getGeneratedFortressNews().single().content!!
        assertTrue(content.endsWith("**Audio:**\n$chapter"))
        assertTrue(content.contains("Original source"))
    }

    @Test fun ambiguousPerDuaMatchesUseTheChapterRecitation() = runBlocking {
        SQLiteDatabase.openOrCreateDatabase(source, null).use {
            it.execSQL("INSERT INTO invocations VALUES (2, 1, ?, ?)", arrayOf(arabic, "https://example.test/other.mp3"))
        }
        val dao = database.newsDao()
        dao.insertNewsResource(card())
        assertEquals(1, NewsDbGenerator.backfillFortressAudio(context, dao))
        assertTrue(dao.getGeneratedFortressNews().single().content!!.endsWith("**Audio:**\n$chapter"))
    }

    @Test fun blankPerDuaAudioUsesTheChapterRecitation() = runBlocking {
        SQLiteDatabase.openOrCreateDatabase(source, null).use { it.execSQL("UPDATE invocations SET audio_url = ' '") }
        val dao = database.newsDao()
        dao.insertNewsResource(card())
        assertEquals(1, NewsDbGenerator.backfillFortressAudio(context, dao))
        assertTrue(dao.getGeneratedFortressNews().single().content!!.endsWith("**Audio:**\n$chapter"))
    }

    @Test fun emptyAudioSectionDoesNotConsumeTheFollowingReferenceSection() = runBlocking {
        val dao = database.newsDao()
        dao.insertNewsResource(card(content = "**Arabic:**\n$arabic\n\n**Audio:**\n\n**Reference:**\nKeep this reference"))
        assertEquals(1, NewsDbGenerator.backfillFortressAudio(context, dao))
        val content = dao.getGeneratedFortressNews().single().content!!
        assertTrue(content.contains("**Reference:**\nKeep this reference"))
        assertTrue(content.endsWith("**Audio:**\n$clip"))
        assertEquals(1, Regex("\\*\\*Audio:").findAll(content).count())
    }

    @Test fun unrecognizedChaptersAndUserCreatedContentAreNotModified() = runBlocking {
        val dao = database.newsDao()
        dao.insertNewsResource(card(id = 1001, title = "Unknown chapter: Dua 1"))
        val user = card(id = 10002).copy(isUserCreated = 1)
        dao.insertNewsResource(user)
        assertEquals(0, NewsDbGenerator.backfillFortressAudio(context, dao))
        assertEquals(user.content, dao.getNewsResourceById(user.id)?.content)
        assertFalse(dao.getGeneratedFortressNews().single().content!!.contains("**Audio:**"))
    }

    @Test fun staleRepairCannotOverwriteContentChangedByAConcurrentRebuild() = runBlocking {
        val dao = database.newsDao()
        val original = card()
        dao.insertNewsResource(original)
        dao.updateNewsResource(original.copy(content = "Changed by another operation"))
        val repair = FortressNewsAudioUpdate(original.id, original.content!!, original.content + "\n\n**Audio:**\n$clip")
        assertEquals(0, dao.applyFortressAudioRepairs(listOf(repair)))
        assertEquals("Changed by another operation", dao.getNewsResourceById(original.id)?.content)
    }

    @Test fun theShippedLegacyCorpusCanBeRepairedWithoutReplacingAnyOfIts267Cards() = runBlocking {
        val legacy = File(context.filesDir, "cdn_assets/databases/fortress_of_the_muslim.db")
        for ((asset, destination) in listOf("fortress_of_the_muslim.db" to legacy, "fortress_of_the_muslim_v2.db" to source)) {
            context.assets.open("databases/$asset").use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val originals = SQLiteDatabase.openDatabase(legacy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT c.title, i.position, i.arabic FROM invocations i JOIN chapters c ON c.id = i.chapter_id ORDER BY c.id, i.position", null).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(card(id = 1001 + size,
                        title = "${cursor.getString(0)}: Dua ${cursor.getInt(1)}",
                        content = "**Arabic:**\n${cursor.getString(2)}\n\n**Translation:**\nOriginal translation"))
                }
            }
        }
        assertEquals(267, originals.size)
        val dao = database.newsDao()
        dao.insertNewsResources(originals)
        assertEquals(267, NewsDbGenerator.backfillFortressAudio(context, dao))
        val repaired = dao.getGeneratedFortressNews().associateBy { it.id }
        assertEquals(originals.size, repaired.size)
        for (original in originals) {
            val updated = requireNotNull(repaired[original.id])
            assertEquals("Only audio metadata may change for news ${original.id}", original.copy(content = updated.content), updated)
            assertTrue(updated.content!!.startsWith(original.content!!))
            assertTrue(updated.content!!.contains("**Audio:**\nhttps://"))
        }
        assertEquals(0, NewsDbGenerator.backfillFortressAudio(context, dao))
    }
}
