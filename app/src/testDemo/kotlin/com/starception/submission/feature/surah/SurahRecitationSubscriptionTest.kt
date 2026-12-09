package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.starception.submission.core.qurandatabase.AyahTiming
import com.starception.submission.core.qurandatabase.QuranRecitationSnapshot
import com.starception.submission.core.qurandatabase.QuranRecitationTrack
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
class SurahRecitationSubscriptionTest {
    @get:Rule val compose = createComposeRule()
    private class VisibleOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.STARTED }
    }
    private val timings = listOf(AyahTiming(1, 0, 2000), AyahTiming(2, 2000, 4000))

    private fun awaitAyah(number: Int) {
        compose.waitUntil(5000) { compose.onAllNodesWithText("Ayah $number").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aVisibleStartedReaderLoadsTheRenderedChapterAndStopsWhenHidden() {
        val owner = VisibleOwner()
        val snapshot = AtomicReference(QuranRecitationSnapshot(QuranRecitationTrack(3, 1, timingReciterId = 7), 2500, 4000))
        val loaded = CopyOnWriteArrayList<Int>()
        compose.setContent {
            val selected = rememberReaderRecitationSelection(Unit, 3, owner.lifecycle,
                snapshot = snapshot::get, loadTimings = { chapter, _ -> loaded += chapter; timings }).value
            Text("Ayah ${selected.ayah ?: 0}")
        }
        awaitAyah(2)
        assertEquals(listOf(3), loaded.toList())
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        snapshot.set(snapshot.get().copy(positionMs = 500))
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Ayah 2").fetchSemanticsNodes().isNotEmpty())
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        awaitAyah(1)
    }

    @Test fun changingFromBaqarahToAliImranCannotKeepThePreviousChaptersSubscription() {
        val owner = VisibleOwner()
        val chapter = mutableIntStateOf(2)
        val snapshot = AtomicReference(QuranRecitationSnapshot(QuranRecitationTrack(2, 1, timingReciterId = 7), 500, 4000))
        val loaded = CopyOnWriteArrayList<Int>()
        compose.setContent {
            val selected = rememberReaderRecitationSelection(Unit, chapter.intValue, owner.lifecycle,
                snapshot = snapshot::get, loadTimings = { requested, _ -> loaded += requested; timings }).value
            Text("Ayah ${selected.ayah ?: 0}")
        }
        awaitAyah(1)
        snapshot.set(QuranRecitationSnapshot(QuranRecitationTrack(3, 2, timingReciterId = 7), 2500, 4000))
        compose.runOnIdle { chapter.intValue = 3 }
        awaitAyah(2)
        assertEquals(listOf(2, 3), loaded.toList())
    }
}
