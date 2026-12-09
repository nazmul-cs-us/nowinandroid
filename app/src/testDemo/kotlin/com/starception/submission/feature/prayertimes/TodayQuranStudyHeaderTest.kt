package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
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
class TodayQuranStudyHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun headingExplainsTheStudyDestinationAndExposesOneAccessibleAction() {
        var opened = 0
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.size(393.dp, 100.dp).background(Color(0xFF263442)).padding(horizontal = 22.dp)) {
                    TodayQuranStudyHeader("An-Nas", "114 · 6 AYAT", { opened++ })
                }
            }
        }
        compose.onNodeWithText("An-Nas").assertIsDisplayed()
        compose.onNodeWithText("Word meanings · Tafsir").assertIsDisplayed()
        compose.onNodeWithText("114 · 6 AYAT").assertIsDisplayed()
        val header = compose.onNodeWithTag("todayQuranStudyHeader").assertHasClickAction()
        val semantics = header.fetchSemanticsNode().config
        assertEquals(Role.Button, semantics[SemanticsProperties.Role])
        assertEquals("Study An-Nas", semantics[SemanticsActions.OnClick].label)
        assertTrue(header.fetchSemanticsNode().boundsInRoot.height >= 56f)
        header.performClick()
        assertEquals(1, opened)
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/today_quran_study_header.png")
    }

    @Test fun tappingTheHeaderDoesNotAlsoTriggerTheReaderContainersClick() {
        var opened = 0
        var parentClicks = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(393.dp, 120.dp).clickable { parentClicks++ }) {
                    TodayQuranStudyHeader("An-Nas", "114 · 6 AYAT", { opened++ })
                }
            }
        }
        compose.onNodeWithTag("todayQuranStudyHeader").performTouchInput { click(center) }
        assertEquals(1, opened)
        assertEquals("The navigation callback must only run once", 0, parentClicks)
    }

    @Test fun narrowLayoutsAndLargeFontsKeepTheMetadataBelowTheStudyHint() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                MaterialTheme {
                    Box(Modifier.size(260.dp, 200.dp)) {
                        TodayQuranStudyHeader("Al-Muddathir", "74 · 56 AYAT", {})
                    }
                }
            }
        }
        val name = compose.onNodeWithText("Al-Muddathir", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val hint = compose.onNodeWithText("Word meanings · Tafsir", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val metadata = compose.onNodeWithText("74 · 56 AYAT", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(name.bottom <= hint.top)
        assertTrue(hint.bottom <= metadata.top)
    }

    @Test fun playbackStatusAndRtlLayoutPreserveTheStudyAction() {
        val status = mutableStateOf("114 · 6 AYAT")
        var opened = 0
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    Box(Modifier.size(393.dp, 120.dp)) {
                        TodayQuranStudyHeader("An-Nas", status.value, { opened++ })
                    }
                }
            }
        }
        compose.runOnIdle { status.value = "PLAYING" }
        compose.onNodeWithText("PLAYING").assertIsDisplayed()
        compose.onNodeWithTag("todayQuranStudyHeader").performClick()
        assertEquals(1, opened)
    }
}
