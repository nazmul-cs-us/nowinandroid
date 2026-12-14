package com.starception.submission.feature.prayertimes

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.core.duadatabase.Dua
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeInterestRoutineCatalogTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun realInterestsRecordsProvideMorningEveningAndBedtimeSuggestionsWithoutInventedContent() = runBlocking {
        val file = files.newFile("fortress-v2.db")
        ApplicationProvider.getApplicationContext<Application>().assets
            .open("databases/fortress_of_the_muslim_v2.db").use { input -> file.outputStream().use { output -> input.copyTo(output) } }
        val duas = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { database ->
            database.rawQuery("SELECT i.*, c.title AS chapter_title FROM invocations i JOIN chapters c ON c.id=i.chapter_id WHERE i.chapter_id IN (27,28)", null).use { cursor ->
                buildList {
                    fun text(name: String): String? = cursor.getColumnIndex(name).takeIf { it >= 0 }
                        ?.let { index -> if (cursor.isNull(index)) null else cursor.getString(index) }
                    while (cursor.moveToNext()) add(Dua(
                        id = cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                        chapterId = cursor.getInt(cursor.getColumnIndexOrThrow("chapter_id")),
                        chapterTitle = requireNotNull(text("chapter_title")),
                        position = cursor.getInt(cursor.getColumnIndexOrThrow("position")),
                        arabic = text("arabic"), transliteration = text("transliteration"), translation = text("translation"),
                        context = text("context"), instruction = text("instruction"), note = text("note"),
                        postContext = text("post_context"), description = text("description"), audioUrl = text("audio_url"),
                    ))
                }
            }
        }
        val provider = NowNudgeKnowledgeProvider(object : GroundedKnowledgeSourceLoader {
            override suspend fun load(date: LocalDate, variation: Int) = error("Use the real Interests records")
            override suspend fun interestDuas(chapterId: Int) = duas.filter { it.chapterId == chapterId }
                .mapNotNull(Dua::asGroundedInterestSource)
        }, KnowledgeDecisionGenerator { _, _ -> error("Source preparation must not require a model") })
        for ((routine, minute) in listOf(HomeInterestRoutine.MORNING to 360,
            HomeInterestRoutine.EVENING to 1080, HomeInterestRoutine.BEDTIME to 1380)) {
            val eligible = duas.filter(routine::accepts).mapNotNull(Dua::asGroundedInterestSource)
            assertTrue("Bundled Interests chapter has no eligible ${routine.name} records", eligible.isNotEmpty())
            val result = requireNotNull(provider.load(LocalDate.of(2026, 12, 14), query = "guidance faith",
                rankingContext = NowNudgeKnowledgeRankingContext(nowMinute = minute), sourceKind = KnowledgeSourceKind.DUA,
                requiredTopic = HomeRecommendationTopic.GUIDANCE, preferTimelyInterests = true, generateHeading = false))
            val target = (result.target as NowNudgeKnowledgeTarget.FortressDua).dua
            assertEquals(routine, result.interestRoutine)
            assertSame(duas.single { it.id == target.id }, target)
            assertEquals(target.translation, result.nudge.supportingText)
            assertEquals("fortress-dua-${target.id}", result.sourceId)
        }
    }
}
