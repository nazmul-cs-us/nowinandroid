package com.starception.submission.core.contentdatabase

import android.app.Application
import com.starception.submission.core.model.data.NewsResource
import com.starception.submission.core.model.data.UserNewsResource
import com.starception.submission.core.testing.data.userNewsResourcesTestData
import com.starception.submission.core.testing.repository.emptyUserData
import com.starception.submission.core.ui.ChapterAudioController
import com.starception.submission.core.ui.ChapterAudioTrack
import com.starception.submission.core.ui.newsRecitationPlaylist
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class TopicRecitationPlaylistTest {
    private val controller = ChapterAudioController
    private var previousDelegate: ChapterAudioController.PlaybackDelegate? = null
    private val player = RecordingPlayer()
    private val one = ChapterAudioTrack("https://example.test/one.mp3", "First: Dua 1")
    private val two = ChapterAudioTrack("https://example.test/two.mp3", "Second: Dua 1")

    @Before fun setUp() {
        previousDelegate = controller.playbackDelegate
        controller.playbackDelegate = player
        controller.stop()
        player.started.clear()
    }

    @After fun tearDown() {
        controller.stop()
        controller.playbackDelegate = previousDelegate
    }

    private fun resource(id: String, url: String?, type: String = "Dua 🤲") = UserNewsResource(
        NewsResource(id, "Chapter: Dua $id", "**Translation:**\nA source passage." +
            (url?.let { "\n\n**Audio:**\n$it" } ?: ""), "", null,
            userNewsResourcesTestData.first().publishDate, type, emptyList()), emptyUserData)

    private fun complete(): Boolean {
        controller.updateExternalState(false, controller.currentTitle.orEmpty())
        return controller.advancePlaylistOnCompletion()
    }

    @Test fun queueKeepsTopicOrderAndSkipsMissingAudioOtherTypesAndDuplicateChapterUrls() {
        val tracks = newsRecitationPlaylist(listOf(resource("8", one.url), resource("2", null),
            resource("3", one.url), resource("4", "https://example.test/hadith.mp3", "Hadith"), resource("1", two.url)))
        assertEquals(listOf(one.url, two.url), tracks.map { it.url })
        assertEquals("Chapter: Dua 8", tracks.first().title)
    }

    @Test fun playAllStartsTheFirstRecordingAndAdvancesOnlyWithinTheExplicitQueue() {
        controller.playAll("topic:34", "Guidance & Faith", listOf(one, two))
        assertEquals(listOf(one), player.started)
        assertEquals("Guidance & Faith", controller.currentTopic)
        assertTrue("The foreground service must stay alive for the next-clip handoff", controller.canAdvancePlaylist)
        assertTrue(complete())
        assertEquals(listOf(one, two), player.started)
        assertEquals(two.url, controller.currentUrl)
        assertFalse(controller.canAdvancePlaylist)
    }

    @Test fun endOfQueueIsConsumedRatherThanFallingThroughToUnrelatedBookAudio() {
        controller.playAll("topic:34", "Guidance & Faith", listOf(one, two))
        controller.playlistTitles = listOf(two.title, "Unrelated: Dua 1")
        assertTrue(complete())
        assertTrue(complete())
        assertNull(controller.activePlaylistId)
        assertTrue("Repeated end notifications must not escape the completed queue", complete())
        assertEquals(2, player.started.size)
    }

    @Test fun pauseAndResumeKeepTheCurrentTrackAndQueue() {
        controller.playAll("topic:34", "Guidance & Faith", listOf(one, two))
        controller.togglePlayPause()
        assertFalse(controller.isPlaying)
        assertEquals("topic:34", controller.activePlaylistId)
        controller.togglePlayPause()
        assertTrue(controller.isPlaying)
        assertEquals(listOf(one), player.started)
        assertTrue(complete())
        assertEquals(two.url, controller.currentUrl)
    }

    @Test fun playingAnIndividualDifferentCardLeavesTheTopicQueue() {
        controller.playAll("topic:34", "Guidance & Faith", listOf(one, two))
        controller.currentTitle = "A different card"
        controller.toggle("https://example.test/different.mp3")
        assertNull(controller.activePlaylistId)
        assertNull(controller.playlistTopic)
        assertFalse(complete())
        assertEquals("https://example.test/different.mp3", controller.currentUrl)
    }

    @Test fun switchingTopicsReplacesTheQueueAndItsOwnership() {
        controller.playAll("topic:34", "Guidance & Faith", listOf(one, two))
        val other = ChapterAudioTrack("https://example.test/other.mp3", "Other topic: Dua 1")
        controller.playAll("topic:33", "Forgiveness", listOf(other))
        assertEquals("topic:33", controller.activePlaylistId)
        assertEquals("Forgiveness", controller.currentTopic)
        assertTrue(complete())
        assertEquals(listOf(one, other), player.started)
    }

    @Test fun playAllRestartsInsteadOfPausingWhenTheFirstClipWasAlreadyLoaded() {
        controller.currentTitle = one.title
        controller.playFromStart(one.url)
        controller.playAll("topic:34", "Guidance & Faith", listOf(one, two))
        assertEquals(listOf(one, one), player.started)
        assertEquals(0, player.toggles)
    }

    @Test fun emptyQueuesDoNotInterruptPlaybackAndStopClearsQueueOwnership() {
        controller.playAll("topic:34", "Guidance & Faith", listOf(one))
        controller.playAll("empty", "Empty", emptyList())
        assertEquals("topic:34", controller.activePlaylistId)
        controller.stop("not-the-current-url")
        assertEquals("topic:34", controller.activePlaylistId)
        controller.stop()
        assertNull(controller.activePlaylistId)
        assertFalse(controller.advancePlaylistOnCompletion())
    }

    private class RecordingPlayer : ChapterAudioController.PlaybackDelegate {
        val started = mutableListOf<ChapterAudioTrack>()
        var toggles = 0
        override fun play(url: String, title: String, announceTitle: Boolean) {
            started += ChapterAudioTrack(url, title)
            ChapterAudioController.updateExternalState(true, title)
        }
        override fun togglePlayPause() {
            toggles++
            ChapterAudioController.updateExternalState(!ChapterAudioController.isPlaying, ChapterAudioController.currentTitle.orEmpty())
        }
        override fun seekTo(positionMs: Int) = Unit
        override fun stop() = Unit
    }
}
