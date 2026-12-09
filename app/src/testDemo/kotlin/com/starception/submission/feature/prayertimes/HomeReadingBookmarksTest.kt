package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.room.Room
import com.starception.submission.core.contentdatabase.NewsDatabase
import com.starception.submission.core.contentdatabase.NewsResourceEntity
import com.starception.submission.core.duadatabase.Dua
import com.starception.submission.core.hadithdatabase.Hadith
import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import com.starception.submission.core.testing.repository.TestUserDataRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeReadingBookmarksTest {
    private lateinit var database: NewsDatabase
    private lateinit var userData: TestUserDataRepository
    private lateinit var store: HomeReadingBookmarks
    private val target = NowNudgeKnowledgeTarget.Hadith("Muwatta Malik", "muwatta_malik.db", 316)
    private val url = "hadith-local://muwatta_malik/316"

    @Before fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), NewsDatabase::class.java)
            .allowMainThreadQueries().build()
        userData = TestUserDataRepository()
        store = HomeReadingBookmarks(database, userData)
    }

    @After fun tearDown() = database.close()

    private fun candidate(target: NowNudgeKnowledgeTarget = this.target) = NowNudgeKnowledgeCandidate(
        DeenlyNudge("home-reading", DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
            "A source reading", supportingText = "The complete verified source text."),
        target, "model-source-not-a-news-id", "Collection", "Prayer", 1f,
    )

    private fun row(id: Int, title: String = "Existing source", url: String = this.url, type: String = "Hadith 📖") =
        NewsResourceEntity(id, title, "Original content and audio", url, "original-artwork", "2026-01-01T00:00:00Z",
            type, 1, 0, "original-source", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z")

    @Test fun savingReusesTheExistingFeedRecordAndTheSavedPageBookmarkStore() = runTest {
        val original = row(9876)
        database.newsDao().insertNewsResource(original)
        userData.setNewsResourceBookmarked("another-saved-item", true)
        assertEquals("9876", store.setSaved(candidate(), true))
        assertEquals(setOf("9876", "another-saved-item"), userData.userData.first().bookmarkedNewsResources)
        val savedRow = database.newsDao().getNewsResourceById(9876)!!
        assertEquals(original.content, savedRow.content)
        assertEquals(original.headerImageUrl, savedRow.headerImageUrl)
        assertEquals(original.publishDate, savedRow.publishDate)
        assertEquals(1, database.newsDao().getNewsResourceCount())
    }

    @Test fun aReadingMissingFromTheFeedGetsARealRecordVisibleToTheSavedQuery() = runTest {
        val id = store.setSaved(candidate(), true)!!
        val ids = userData.userData.first().bookmarkedNewsResources.map(String::toInt)
        val saved = database.newsDao().getNewsResourcesByIdsFlow(ids).first().single()
        assertEquals(id.toInt(), saved.id)
        assertEquals(url, saved.url)
        assertEquals("The complete verified source text.", saved.content)
        assertTrue(saved.type.orEmpty().contains("Hadith"))
        assertEquals(1, saved.isUserCreated)
    }

    @Test fun repeatedAndConcurrentSavesDoNotCreateDuplicateRecords() = runTest {
        val ids = coroutineScope {
            List(4) { async { store.setSaved(candidate(), true) } }.map { it.await() }
        }
        assertEquals(1, ids.distinct().size)
        assertEquals(1, database.newsDao().getNewsResourceCount())
        assertEquals(1, userData.userData.first().bookmarkedNewsResources.size)
        val reopened = HomeReadingBookmarks(database, userData)
        assertEquals(ids.first(), reopened.existingId(candidate()))
    }

    @Test fun newlySavedHadithUsesTheCanonicalSourceInsteadOfTheGeneratedPreview() = runTest {
        val source = "The complete canonical narration, not the shortened Home preview."
        val canonicalStore = HomeReadingBookmarks(database, userData) { requested ->
            assertEquals(target, requested)
            Hadith(316, "عربي", "Other source field", null, englishText = source)
        }
        val id = canonicalStore.setSaved(candidate(), true)!!.toInt()
        assertEquals(source, database.newsDao().getNewsResourceById(id)?.content)
        assertEquals(url, database.newsDao().getNewsResourceById(id)?.url)
    }

    @Test fun removingFromSavedDoesNotDeleteTheCanonicalReading() = runTest {
        val id = store.setSaved(candidate(), true)!!
        assertEquals(id, store.setSaved(candidate(), false))
        assertTrue(userData.userData.first().bookmarkedNewsResources.isEmpty())
        assertNotNull(database.newsDao().getNewsResourceById(id.toInt()))
        assertEquals(id, store.setSaved(candidate(), true))
        assertEquals(1, database.newsDao().getNewsResourceCount())
    }

    @Test fun fortressSaveUsesItsActualInvocationInsteadOfGuessingTheNewsId() = runTest {
        val dua = Dua(999, 80, "During prayer", 2, "عربي", null, "Source translation", null, null, null, null, null)
        val reading = candidate(NowNudgeKnowledgeTarget.FortressDua(dua))
        database.newsDao().insertNewsResource(row(6321, "During prayer: Dua 2", "", "Dua 🤲"))
        assertEquals("6321", store.setSaved(reading, true))
        assertEquals(setOf("6321"), userData.userData.first().bookmarkedNewsResources)
        assertEquals("Original content and audio", database.newsDao().getNewsResourceById(6321)?.content)
    }

    @Test fun surahSaveUsesTheSameIdentityAsTheExistingSurahBookmark() = runTest {
        database.newsDao().insertNewsResource(row(2114, "Surah 114: An-Nas", "", "Surah 📖"))
        assertEquals("2114", store.setSaved(candidate(NowNudgeKnowledgeTarget.QuranAyah(114, 2)), true))
        assertEquals(setOf("2114"), userData.userData.first().bookmarkedNewsResources)
    }

    @Test fun aMatchingTitleFromAnotherTypeCannotRedirectTheFortressBookmark() = runTest {
        val dua = Dua(999, 80, "During prayer", 2, "عربي", null, "Source translation", null, null, null, null, null,
            audioUrl = "https://example.test/recitation.mp3")
        database.newsDao().insertNewsResource(row(42, "During prayer: Dua 2"))
        val id = store.setSaved(candidate(NowNudgeKnowledgeTarget.FortressDua(dua)), true)!!.toInt()
        assertNotEquals(42, id)
        val reading = database.newsDao().getNewsResourceById(id)!!
        assertTrue(reading.content.orEmpty().contains("Source translation"))
        assertTrue(reading.content.orEmpty().contains("**Audio:**\nhttps://example.test/recitation.mp3"))
        assertEquals("Original content and audio", database.newsDao().getNewsResourceById(42)?.content)
    }

    @Test fun newlyRegisteredSavedReadingsSurviveGeneratedFeedRefreshes() = runTest {
        val id = store.setSaved(candidate(), true)!!.toInt()
        database.newsDao().replaceGeneratedNews(listOf(row(42, "Other reading", "hadith-local://sahih_bukhari/42")), emptyList())
        assertEquals(url, database.newsDao().getNewsResourceById(id)?.url)
        assertEquals(setOf(id.toString()), userData.userData.first().bookmarkedNewsResources)
    }

    @Test fun removingAnUnknownReadingDoesNotCreateAPhantomSavedEntry() = runTest {
        assertNull(store.setSaved(candidate(), false))
        assertEquals(0, database.newsDao().getNewsResourceCount())
    }
}
