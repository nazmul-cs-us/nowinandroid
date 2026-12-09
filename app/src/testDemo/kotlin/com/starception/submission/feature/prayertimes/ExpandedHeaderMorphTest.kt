package com.starception.submission.feature.prayertimes

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.insight_quran_background
import com.starception.submission.ui.AppActionSurround
import com.starception.submission.ui.HeaderActionIcon
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExpandedHeaderMorphTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()

    @Test fun swipeProgressRunsInBothDirectionsAndRetracesACancelledDrag() {
        assertEquals(1f, expandedHeaderSwipeProgress(0f), 0f)
        assertEquals(0f, expandedHeaderSwipeProgress(.5f), 0f)
        assertEquals(0f, expandedHeaderSwipeProgress(-.5f), 0f)
        assertEquals(1f, expandedHeaderLabelVisibility(0f), .001f)
        assertEquals(0f, expandedHeaderLabelVisibility(.2f), .001f)
        assertEquals(0f, expandedHeaderLabelVisibility(-.2f), .001f)
        for (step in 0..50) {
            val offset = step / 100f
            assertEquals(expandedHeaderSwipeProgress(offset), expandedHeaderSwipeProgress(-offset), 0f)
            assertTrue(expandedHeaderSwipeProgress(offset) in 0f..1f)
        }
    }

    @Test fun everyReaderGlyphMorphsToTheSameChevronAndRestoresItsExactRestingIcon() {
        val offset = mutableFloatStateOf(0f)
        val icons = listOf(Icons.Default.PlayArrow, Icons.Default.Navigation, Icons.Default.ChevronRight, Icons.Default.Clear)
        val icon = mutableStateOf(icons.first())
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(48.dp).background(Color(0xFF455A64)), contentAlignment = Alignment.Center) {
                    HeaderActionIcon(icon.value, "Reader action",
                        morphProgress = { expandedHeaderSwipeProgress(offset.floatValue) })
                }
            }
        }
        val file = temporary.newFile("glyph.png")
        fun frame(): IntArray {
            compose.onNodeWithContentDescription("Reader action").captureRoboImage(file.path,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            return pixels(file)
        }
        var chevron: IntArray? = null
        for (target in icons) {
            compose.runOnIdle { icon.value = target; offset.floatValue = 0f }
            val settled = frame()
            compose.runOnIdle { offset.floatValue = .5f }
            val middle = frame()
            if (chevron == null) chevron = middle else assertArrayEquals("All actions share Home's morph origin", chevron, middle)
            assertFalse("${target.name} must actually change shape during a swipe", settled.contentEquals(middle))
            compose.runOnIdle { offset.floatValue = -.5f }
            assertArrayEquals(middle, frame())
            compose.runOnIdle { offset.floatValue = 0f }
            assertArrayEquals("Cancelling must restore ${target.name}", settled, frame())
        }
    }

    @Test fun thePairedRecessFollowsTheSwipeWithoutWaitingForANewEntranceAnimation() {
        val offset = mutableFloatStateOf(0f)
        compose.setContent {
            Box(Modifier.size(96.dp, 48.dp).background(Color(0xFF455A64)).testTag("recess")) {
                AppActionSurround(true, Modifier.size(96.dp, 48.dp),
                    separationFractionProvider = { expandedHeaderSwipeProgress(offset.floatValue) })
            }
        }
        val file = temporary.newFile("recess.png")
        fun frame(): IntArray {
            compose.onNodeWithTag("recess").captureRoboImage(file.path,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            return pixels(file)
        }
        val settled = frame()
        compose.runOnIdle { offset.floatValue = .5f }
        assertFalse(settled.contentEquals(frame()))
        compose.runOnIdle { offset.floatValue = 0f }
        assertArrayEquals(settled, frame())
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun playbackKeepsItsLabelAndActionButCannotTriggerDuringASwipe() {
        val offset = mutableFloatStateOf(0f)
        var plays = 0
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                Box(Modifier.size(393.dp, 720.dp)) {
                    InsightPreviewCard(label = "Today's reading", title = "", compactProgress = 0f,
                        backgroundPainterRes = Res.drawable.insight_quran_background,
                        expansionProgress = 1f, isExpanded = true, fluidFullBleed = true,
                        useEditorialExpandedLayout = true, readingSurahIndex = 0,
                        onReadingPlayPause = { plays++ }, backgroundPageOffset = { offset.floatValue }, onClick = {})
                }
            }
        }
        compose.onNodeWithContentDescription("Listen to daily Surah").assertIsEnabled().performClick()
        assertEquals(1, plays)
        compose.runOnIdle { offset.floatValue = .25f }
        compose.onNodeWithContentDescription("Listen to daily Surah").assertIsNotEnabled()
        compose.runOnIdle { offset.floatValue = 0f }
        compose.onNodeWithContentDescription("Listen to daily Surah").assertIsEnabled().performClick()
        assertEquals(2, plays)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun hostedActionsStayStationaryAndAreNotDuplicatedInsideTheMovingPage() {
        val offset = mutableFloatStateOf(0f)
        var plays = 0
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val action = remember { mutableStateOf<ExpandedHeaderAction?>(null) }
                val register = remember { { value: ExpandedHeaderAction? -> action.value = value } }
                Box(Modifier.size(393.dp, 720.dp)) {
                    Box(Modifier.testTag("moving-page").graphicsLayer {
                        translationX = -offset.floatValue * size.width
                    }) {
                        InsightPreviewCard(label = "Today's reading", title = "", compactProgress = 0f,
                            backgroundPainterRes = Res.drawable.insight_quran_background,
                            expansionProgress = 1f, isExpanded = true, fluidFullBleed = true,
                            useEditorialExpandedLayout = true, readingSurahIndex = 0,
                            onReadingPlayPause = { plays++ }, backgroundPageOffset = { offset.floatValue },
                            onHeaderActionContent = register, onClick = {})
                    }
                    Box(Modifier.align(Alignment.TopEnd).size(48.dp).testTag("fixed-header")) {
                        action.value?.invoke()
                    }
                }
            }
        }
        val description = hasContentDescription("Listen to daily Surah")
        val fixed = compose.onNode(hasAnyAncestor(hasTestTag("fixed-header")) and description)
        fixed.assertExists().performClick()
        val settled = fixed.getUnclippedBoundsInRoot()
        compose.onNode(hasAnyAncestor(hasTestTag("moving-page")) and description).assertDoesNotExist()
        compose.runOnIdle { offset.floatValue = .3f }
        assertEquals("The icon must not slide with its reader page", settled, fixed.getUnclippedBoundsInRoot())
        fixed.assertIsNotEnabled()
        compose.runOnIdle { offset.floatValue = 0f }
        fixed.assertIsEnabled().performClick()
        assertEquals(2, plays)
    }

    @Test fun retiringALoopCopyCannotRemoveTheActiveCopyOfTheSameTile() {
        val registry = ExpandedHeaderActionRegistry()
        val oldOwner = Any()
        val currentOwner = Any()
        val oldAction: ExpandedHeaderAction = {}
        val currentAction: ExpandedHeaderAction = {}
        registry.update(4, oldOwner, oldAction)
        registry.update(9, currentOwner, currentAction)
        registry.update(4, oldOwner, null)
        assertNull(registry[4])
        assertSame("Both positions are AI suggested, but only the old physical page was disposed", currentAction, registry[9])
    }

    @Test fun staleCleanupCannotRemoveANewerRegistrationForTheSamePosition() {
        val registry = ExpandedHeaderActionRegistry()
        val oldOwner = Any()
        val currentOwner = Any()
        val action: ExpandedHeaderAction = {}
        registry.update(9, oldOwner, action)
        registry.update(9, currentOwner, action)
        registry.update(9, oldOwner, null)
        assertSame(action, registry[9])
        registry.update(9, currentOwner, null)
        assertNull(registry[9])
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun hostedSourceActionRemainsVisibleAndClickableAfterTheOldLoopPageIsDisposed() {
        val keepOldPage = mutableStateOf(true)
        var oldOpens = 0
        var currentOpens = 0
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val registry = remember { ExpandedHeaderActionRegistry() }
                val oldOwner = remember { Any() }
                val currentOwner = remember { Any() }
                val registerOld = remember { { action: ExpandedHeaderAction? -> registry.update(4, oldOwner, action) } }
                val registerCurrent = remember { { action: ExpandedHeaderAction? -> registry.update(9, currentOwner, action) } }
                Box(Modifier.size(393.dp, 720.dp)) {
                    if (keepOldPage.value) key(4) {
                        InsightPreviewCard(label = "AI suggested", title = "", compactProgress = 0f,
                            backgroundPainterRes = Res.drawable.insight_quran_background,
                            expansionProgress = 1f, isExpanded = true, fluidFullBleed = true,
                            useEditorialExpandedLayout = true, actionDescription = "Open verified source",
                            onHeaderActionContent = registerOld, onClick = { oldOpens++ })
                    }
                    key(9) {
                        InsightPreviewCard(label = "AI suggested", title = "", compactProgress = 0f,
                            backgroundPainterRes = Res.drawable.insight_quran_background,
                            expansionProgress = 1f, isExpanded = true, fluidFullBleed = true,
                            useEditorialExpandedLayout = true, actionDescription = "Open verified source",
                            onHeaderActionContent = registerCurrent, onClick = { currentOpens++ })
                    }
                    Box(Modifier.align(Alignment.TopEnd).size(48.dp)) { registry[9]?.invoke() }
                }
            }
        }
        compose.onNodeWithContentDescription("Open verified source").assertIsEnabled().performClick()
        compose.runOnIdle { keepOldPage.value = false }
        compose.onNodeWithContentDescription("Open verified source").assertIsEnabled().performClick()
        assertEquals(2, currentOpens)
        assertEquals(0, oldOpens)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun undoOnlyCardsDoNotRegisterAnEmptyPrimaryAction() {
        var published: ExpandedHeaderAction? = {}
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                Box(Modifier.size(393.dp, 720.dp)) {
                    InsightPreviewCard(label = "Today's salah", title = "", compactProgress = 0f,
                        backgroundPainterRes = Res.drawable.insight_quran_background,
                        expansionProgress = 1f, isExpanded = true, fluidFullBleed = true,
                        useEditorialExpandedLayout = true, undoPrayerName = "Fajr", onPrayerUndo = {},
                        onHeaderActionContent = { published = it })
                }
            }
        }
        compose.runOnIdle { assertNull(published) }
    }

    private fun pixels(file: File): IntArray {
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path))
        return try {
            IntArray(bitmap.width * bitmap.height).also {
                bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            }
        } finally { bitmap.recycle() }
    }
}
