package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QiblaTextLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun render(bearing: Int? = 258, heading: Float? = 49f, height: Int = 700, fontScale: Float = 1f, width: Int = 360) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.size(width.dp, height.dp).background(Color(0xFF263442)).padding(16.dp)) {
                        QiblaBearingExpandedStage(bearing, heading, 0f)
                    }
                }
            }
        }
    }

    @Test fun naturalHeadingGroupsBearingAndDirectionWhileKeepingStatusAndGuidanceDistinct() {
        render()
        compose.onNodeWithText("Toward Makkah").assertIsDisplayed()
        compose.onNodeWithText("258°").assertIsDisplayed()
        compose.onNodeWithText("West").assertIsDisplayed()
        compose.onNodeWithText("Live").assertIsDisplayed()
        compose.onNodeWithText("Turn 151° left").assertIsDisplayed()
        compose.onNodeWithText("Phone heading 49°").assertIsDisplayed()
        compose.onNodeWithText("3D globe").assertIsDisplayed()
        val header = compose.onNodeWithTag("qiblaBearingText").fetchSemanticsNode().boundsInRoot
        val instrument = compose.onNodeWithTag("qiblaInstrument").fetchSemanticsNode().boundsInRoot
        val guidance = compose.onNodeWithTag("qiblaGuidanceText").fetchSemanticsNode().boundsInRoot
        assertTrue(header.bottom <= instrument.top)
        assertTrue(instrument.bottom <= guidance.top)
        val value = compose.onNodeWithText("258°").fetchSemanticsNode().boundsInRoot
        val direction = compose.onNodeWithText("West").fetchSemanticsNode().boundsInRoot
        assertTrue("Bearing and cardinal direction belong on the same row", value.right < direction.left &&
            value.top < direction.bottom && direction.top < value.bottom)
        val title = compose.onNodeWithText("Toward Makkah").fetchSemanticsNode().boundsInRoot
        assertEquals("The heading and bearing should share the same left margin", title.left, value.left, 1f)
        assertEquals("The bottom guidance should use the same text grid", title.left, guidance.left, 1f)
    }

    @Test fun missingSensorsDoNotPretendToBeLiveOrShowAnInventedBearing() {
        render(bearing = null, heading = null)
        compose.onNodeWithText("Locating Qibla").assertIsDisplayed()
        compose.onNodeWithTag("qiblaLiveStatus").assertDoesNotExist()
        compose.onNodeWithText("Finding your direction").assertIsDisplayed()
        compose.onNodeWithText("Open the compass for live guidance").assertIsDisplayed()
    }

    @Test fun alignedStateRetainsItsMeaning() {
        render(bearing = 258, heading = 258f)
        compose.onNodeWithText("Aligned").assertIsDisplayed()
        compose.onNodeWithText("You are facing the Qibla").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Aligned with Qibla").assertCountEquals(2)
    }

    @Test fun shortViewportsAndLargeTextKeepTheBearingAndGuidanceReachable() {
        render(height = 360, fontScale = 1.8f)
        compose.onNodeWithText("258°").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Turn 151° left").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Phone heading 49°").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("3D globe").performScrollTo().assertIsDisplayed()
    }

    @Test fun changingDeviceHeadingDoesNotReplaceTheLocationBasedBearing() {
        val heading = mutableStateOf(49f)
        compose.setContent { MaterialTheme {
            Box(Modifier.size(360.dp, 700.dp)) { QiblaBearingExpandedStage(258, heading.value, 0f) }
        } }
        compose.runOnIdle { heading.value = 100f }
        compose.onNodeWithText("258°").assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("qiblaBearingValue").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals(28f, results.single().layoutInput.style.fontSize.value, .01f)
    }

    @Test fun aLongCardinalLabelAtDoubleTextSizeStacksWithoutClipping() {
        render(bearing = 315, heading = null, height = 360, fontScale = 2f, width = 280)
        compose.onNodeWithText("315°").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Northwest").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("3D globe").performScrollTo().assertIsDisplayed()
    }

    @Test fun liveStatusIsGroupedWithTheGlobeInsteadOfThePhoneHeading() {
        render()
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Live").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertEquals(12f, results.single().layoutInput.style.fontSize.value, .01f)
        val title = compose.onNodeWithText("Toward Makkah").fetchSemanticsNode().boundsInRoot
        val status = compose.onNodeWithTag("qiblaLiveStatus").fetchSemanticsNode().boundsInRoot
        assertFalse(title.overlaps(status))
        val guidance = compose.onNodeWithTag("qiblaGuidanceText").fetchSemanticsNode().boundsInRoot
        val group = compose.onNodeWithTag("qiblaGlobeStatus").fetchSemanticsNode().boundsInRoot
        val globe = compose.onNodeWithText("3D globe").fetchSemanticsNode().boundsInRoot
        assertTrue(status.left >= group.left && status.right <= group.right &&
            status.top >= group.top && status.bottom <= group.bottom)
        assertTrue(globe.left >= group.left && globe.right <= group.right)
        assertFalse(guidance.overlaps(group))
    }

    @Test fun liveAndGlobeStayTogetherWhenTheFooterStacksAtLargeTextSizes() {
        render(height = 430, fontScale = 1.8f, width = 320)
        compose.onNodeWithText("3D globe").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Live").assertIsDisplayed()
        val group = compose.onNodeWithTag("qiblaGlobeStatus").fetchSemanticsNode().boundsInRoot
        val status = compose.onNodeWithTag("qiblaLiveStatus").fetchSemanticsNode().boundsInRoot
        assertTrue(status.left >= group.left && status.right <= group.right && status.bottom <= group.bottom)
    }
}
