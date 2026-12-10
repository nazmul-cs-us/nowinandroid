package com.starception.submission.feature.dua

import android.app.Application
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DuaPageSelectionTest {
    @get:Rule val compose = createComposeRule()
    private val first = dua("101", "Quranic Dua 1: Accept from us (2:127)", 1, "2:127")
    private val father = dua("133", "Quranic Dua 33: Forgive my father (26:86)", 33, "26:86")
    private val parents = dua("140", "Quranic Dua 40: Forgive me and my parents (14:41)", 40, "14:41")
    private val fortress = dua("1017", "While bowing: Dua 1", 1)
    private val searchTarget = DuaPageTarget("Dua 33: Forgive my father", 33, quranReference = "26:86")

    @Test fun searchUsesTheVerseAndNumberNotAnAssumedListPositionOrSourceDatabaseId() {
        val conflicting = dua("160", "A different chapter: Dua 33", 33)
        val list = listOf(conflicting, parents, father, first)
        assertEquals(2, resolveDuaPageIndex(list, searchTarget))
        // The Quranic source row has id 160; that is NOT its news-resource id 133.
        assertEquals(2, resolveDuaPageIndex(list, searchTarget.copy(newsResourceId = "160")))
    }

    @Test fun everyQuranicSearchHitResolvesInAMixedReorderedCollection() {
        val list = listOf(fortress, parents, first, father)
        listOf(first, father, parents).forEach { item ->
            val target = DuaPageTarget(item.title.removePrefix("Quranic "), item.duaNumber,
                quranReference = item.quranReference)
            assertEquals(item.id, resolveDuaPageIndex(list, target)?.let { list[it].id })
        }
    }

    @Test fun exactFortressTitlesAndRealNewsIdsStillWork() {
        val list = listOf(first, father, fortress)
        assertEquals(2, resolveDuaPageIndex(list, DuaPageTarget(fortress.title, 1)))
        assertEquals(1, resolveDuaPageIndex(list, DuaPageTarget("Legacy title", 1, newsResourceId = father.id)))
    }

    @Test fun missingOrAmbiguousTargetsNeverSilentlySelectADifferentDua() {
        assertNull(resolveDuaPageIndex(listOf(first, fortress), DuaPageTarget("Unknown dua", 1)))
        assertNull(resolveDuaPageIndex(listOf(first), DuaPageTarget("Missing chapter: Dua 1", 1)))
        assertNull(resolveDuaPageIndex(listOf(first, parents), searchTarget))
        assertNull(resolveDuaPageIndex(listOf(father), searchTarget.copy(quranReference = "14:41")))
        assertNull(resolveDuaPageIndex(emptyList(), searchTarget))
    }

    @Test fun retainedAudioTitleCannotOverrideTheTappedSearchResult() {
        var selection: DuaPagerSelection? = null
        compose.setContent {
            PagerHarness(listOf(first, father, parents), searchTarget, first.title) { selection = it }
        }
        compose.waitForIdle()
        compose.onNodeWithText(father.title).assertIsDisplayed()
        assertEquals(1, selection!!.pagerState.currentPage)
        assertTrue(selection!!.isResolved)
    }

    @Test fun theSelectedSearchResultResolvesAfterAsyncLoadingWithoutFollowingOldPlayback() {
        val list = mutableStateOf(emptyList<DuaItem>())
        var selection: DuaPagerSelection? = null
        compose.setContent { PagerHarness(list.value, searchTarget, first.title) { selection = it } }
        compose.waitForIdle()
        assertFalse(selection!!.isResolved)
        compose.runOnIdle { list.value = listOf(first, parents, father) }
        compose.waitForIdle()
        compose.onNodeWithText(father.title).assertIsDisplayed()
        assertEquals(2, selection!!.pagerState.currentPage)
    }

    @Test fun translationUpdatesDoNotResetTheReadersPageOrApplyAnOldAudioSelection() {
        val list = mutableStateOf(listOf(first, father, parents))
        var selection: DuaPagerSelection? = null
        compose.setContent { PagerHarness(list.value, searchTarget, first.title) { selection = it } }
        compose.waitForIdle()
        compose.runOnIdle { runBlocking { selection!!.pagerState.scrollToPage(2) } }
        compose.runOnIdle { list.value = list.value.map { it.copy(translation = "Updated translation") } }
        compose.waitForIdle()
        compose.onNodeWithText(parents.title).assertIsDisplayed()
        assertEquals(2, selection!!.pagerState.currentPage)
    }

    @Test fun subsequentPlaybackChangesStillAdvanceTheOpenReader() {
        val playing = mutableStateOf<String?>(first.title)
        var selection: DuaPagerSelection? = null
        compose.setContent { PagerHarness(listOf(first, father, parents), searchTarget, playing.value) { selection = it } }
        compose.waitForIdle()
        compose.onNodeWithText(father.title).assertIsDisplayed()
        compose.runOnIdle {
            selection!!.onPlaybackRequested()
            playing.value = parents.title
        }
        compose.waitForIdle()
        compose.onNodeWithText(parents.title).assertIsDisplayed()
        // Returning to the title that was stale on entry must also work later.
        compose.runOnIdle { playing.value = first.title }
        compose.waitForIdle()
        compose.onNodeWithText(first.title).assertIsDisplayed()
    }

    @Test fun anUnrelatedBackgroundPlaylistCannotPullTheReaderAwayLaterEither() {
        val playing = mutableStateOf<String?>(first.title)
        compose.setContent { PagerHarness(listOf(first, father, parents), searchTarget, playing.value) {} }
        compose.waitForIdle()
        compose.runOnIdle { playing.value = parents.title }
        compose.waitForIdle()
        compose.onNodeWithText(father.title).assertIsDisplayed()
    }

    @Test fun openingTheDuaThatIsAlreadyPlayingStillFollowsItsOwnAutoAdvance() {
        val playing = mutableStateOf<String?>(father.title)
        compose.setContent { PagerHarness(listOf(first, father, parents), searchTarget, playing.value) {} }
        compose.waitForIdle()
        compose.runOnIdle { playing.value = parents.title }
        compose.waitForIdle()
        compose.onNodeWithText(parents.title).assertIsDisplayed()
    }

    @Test fun aDifferentSearchTapWinsOverThePreviouslyVisiblePage() {
        val target = mutableStateOf(searchTarget)
        compose.setContent { PagerHarness(listOf(first, father, parents), target.value, null) {} }
        compose.waitForIdle()
        compose.runOnIdle {
            target.value = DuaPageTarget("Dua 40: Forgive me and my parents", 40, quranReference = "14:41")
        }
        compose.waitForIdle()
        compose.onNodeWithText(parents.title).assertIsDisplayed()
    }

    @Composable
    private fun PagerHarness(
        list: List<DuaItem>, target: DuaPageTarget, playbackTitle: String?,
        onSelection: (DuaPagerSelection) -> Unit,
    ) {
        val selection = rememberDuaPagerSelection(list, target, playbackTitle)
        SideEffect { onSelection(selection) }
        if (list.isNotEmpty() && selection.requestedIndex != null) {
            HorizontalPager(state = selection.pagerState) { page ->
                Text(if (selection.isResolved) list.getOrNull(page)?.title.orEmpty() else "Loading selected dua")
            }
        }
    }

    private fun dua(id: String, title: String, number: Int, reference: String? = null) = DuaItem(
        id = id, title = title, arabicText = "Arabic", transliteration = "",
        translation = "Translation", explanation = "", quranReference = reference, duaNumber = number,
    )
}
