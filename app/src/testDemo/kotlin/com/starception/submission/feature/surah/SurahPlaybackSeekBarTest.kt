package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.starception.submission.core.qurandatabase.QuranRecitationSnapshot
import com.starception.submission.core.qurandatabase.QuranRecitationTrack
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w393dp-h852dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SurahPlaybackSeekBarTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aPausedRecordingCanBeSoughtWithoutStartingPlayback() {
        val positions = mutableListOf<Int>()
        var playPauseClicks = 0
        val position = mutableStateOf(SurahPlaybackPosition(60_000, 600_000))
        compose.setContent { MaterialTheme {
            SurahPlaybackSeekBar(QuranRecitationTrack(18, 1), position, false,
                onSeekTo = { positions += it }, onPlayPause = { playPauseClicks++ })
        } }
        compose.onNodeWithText("1:00").assertIsDisplayed()
        compose.onNodeWithText("10:00").assertIsDisplayed()
        compose.onNodeWithContentDescription("Seek Surah audio")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        compose.waitForIdle()
        assertEquals(listOf(300_000), positions)
        assertEquals("Seeking must not start or pause audio", 0, playPauseClicks)
        compose.onNodeWithContentDescription("Resume Surah audio").assertIsDisplayed().performClick()
        assertEquals(1, playPauseClicks)
    }

    @Test fun draggingCommitsOnceAndDoesNotSwipeToAnotherSurah() {
        val positions = mutableListOf<Int>()
        var pageChanges = 0
        val position = mutableStateOf(SurahPlaybackPosition(60_000, 600_000))
        compose.setContent { MaterialTheme {
            SurahSwipeContainer(18, { pageChanges++ }, { pageChanges++ }) {
                Box(Modifier.fillMaxSize()) {
                    SurahPlaybackSeekBar(QuranRecitationTrack(18, 1), position, true,
                        onSeekTo = { positions += it }, onPlayPause = {},
                        modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
        } }
        compose.onNodeWithContentDescription("Seek Surah audio").performTouchInput {
            down(center.copy(x = width * .2f))
            moveTo(center.copy(x = width * .6f))
        }
        compose.runOnIdle {
            assertTrue("Previewing a drag must not seek repeatedly", positions.isEmpty())
            position.value = SurahPlaybackPosition(65_000, 600_000)
        }
        compose.onNodeWithContentDescription("Seek Surah audio").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(1, positions.size)
        assertTrue(positions.single() in 300_000..420_000)
        assertEquals(0, pageChanges)
    }

    @Test fun theThumbDoesNotSnapBackWhileThePlayerFinishesSeeking() {
        val preview = SurahSeekPreview()
        preview.dragTo(300_000)
        assertEquals(300_000, preview.shownPosition(SurahPlaybackPosition(60_000, 600_000)))
        assertEquals(300_000, preview.commit())
        assertNull("Committing twice must not issue another seek", preview.commit())
        preview.confirm(61_000)
        assertEquals(300_000, preview.shownPosition(SurahPlaybackPosition(61_000, 600_000)))
        preview.confirm(300_200)
        assertNull(preview.pendingSeek)
        assertEquals(300_200, preview.shownPosition(SurahPlaybackPosition(300_200, 600_000)))
        preview.dragTo(400_000)
        preview.commit()
        preview.clearPending()
        assertEquals(300_200, preview.shownPosition(SurahPlaybackPosition(300_200, 600_000)))
    }

    @Test fun switchingRecordingsCancelsAnUnfinishedSeek() {
        val requests = mutableListOf<Int>()
        val track = mutableStateOf(QuranRecitationTrack(18, 1))
        val position = mutableStateOf(SurahPlaybackPosition(60_000, 600_000))
        compose.setContent { MaterialTheme {
            SurahPlaybackSeekBar(track.value, position, true, { requests += it }, {})
        } }
        compose.onNodeWithText("1:00").assertIsDisplayed()
        compose.onNodeWithContentDescription("Seek Surah audio").performTouchInput {
            down(center.copy(x = width * .2f))
            moveTo(center.copy(x = width * .6f))
        }
        compose.runOnIdle {
            track.value = QuranRecitationTrack(18, 2)
            position.value = SurahPlaybackPosition(0, 800_000)
        }
        compose.onNodeWithText("0:00").assertIsDisplayed()
        compose.onNodeWithText("13:20").assertIsDisplayed()
        compose.onNodeWithContentDescription("Seek Surah audio").performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("The old drag must not seek the new recording", requests.isEmpty())
    }

    @Test fun missingDurationDisablesSeeking() {
        compose.setContent { MaterialTheme {
            SurahPlaybackSeekBar(QuranRecitationTrack(18, 1), mutableStateOf(SurahPlaybackPosition()), false, {}, {})
        } }
        compose.onNodeWithContentDescription("Seek Surah audio").assertIsNotEnabled()
    }

    @Test fun readinessUsesTheActualLoadedTrackNotThePageBeingBrowsed() {
        val state = SurahPlaybackState()
        assertFalse(state.isSeekableFor(18))
        state.update(QuranRecitationSnapshot(QuranRecitationTrack(18, 1), 90_000, 600_000))
        assertTrue(state.isSeekableFor(18))
        assertFalse(state.isSeekableFor(19))
        state.update(QuranRecitationSnapshot(QuranRecitationTrack(18, 2, singleAyah = 5), 0, 30_000))
        assertFalse("A single ayah must not look like a full Surah timeline", state.isSeekableFor(18))
        state.update(null)
        assertFalse(state.isSeekableFor(18))
    }

    @Test fun seekTargetsAndTimeLabelsAreClampedAndUseTheRealDuration() {
        assertEquals(0, surahSeekPosition(Float.NaN, 600_000))
        assertEquals(0, surahSeekPosition(-.2f, 600_000))
        assertEquals(600_000, surahSeekPosition(1.2f, 600_000))
        assertEquals(300_000, surahSeekPosition(.5f, 600_000))
        assertEquals(0, surahSeekPosition(.5f, 0))
        assertEquals("0:00", formatSurahPlaybackTime(-1))
        assertEquals("1:05", formatSurahPlaybackTime(65_000))
        assertEquals("1:01:01", formatSurahPlaybackTime(3_661_000))
    }
}
