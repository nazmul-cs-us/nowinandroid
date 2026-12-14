package com.starception.submission.feature.quran

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.ui.FlaticonIcons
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
@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
class ReciterGroupFiltersTest {
    @get:Rule val compose = createComposeRule()

    @Test fun everyCategoryIsVisibleWithoutHorizontalScrolling() {
        compose.setContent { CategoryTheme { Surface {
            Column(Modifier.fillMaxWidth().padding(16.dp)) { ReciterGroupFilters(null) {} }
        } } }
        compose.onNodeWithText("All").assertIsDisplayed().assertIsSelected()
        ReciterGroup.entries.forEach { group ->
            compose.onNodeWithText(group.label).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        }
        compose.onNodeWithTag("reciter-category-filters")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.HorizontalScrollAxisRange))
        listOf(FlaticonIcons.CHECK, FlaticonIcons.AWARD, FlaticonIcons.QURAN,
            FlaticonIcons.STAR, FlaticonIcons.VOICE, FlaticonIcons.MORE).forEach { glyph ->
            compose.onAllNodesWithText(glyph).assertCountEquals(0)
        }
        compose.onNodeWithTag("reciter-category-filters").captureRoboImage("build/outputs/reciter-ui/category-filters.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun categoriesStaySingleSelectionAndAllResetsTheFilter() {
        val selected = mutableStateOf<ReciterGroup?>(null)
        val changes = mutableListOf<ReciterGroup?>()
        compose.setContent { CategoryTheme {
            ReciterGroupFilters(selected.value) { changes += it; selected.value = it }
        } }
        ReciterGroup.entries.forEach { group ->
            compose.onNodeWithText(group.label).performClick().assertIsSelected()
            compose.onNodeWithText("All").assertIsNotSelected()
            ReciterGroup.entries.filter { it != group }.forEach { other ->
                compose.onNodeWithText(other.label).assertIsNotSelected()
            }
        }
        compose.onNodeWithText("All").performClick().assertIsSelected()
        assertEquals(ReciterGroup.entries.toList() + listOf(null), changes)
    }

    @Test @Config(qualifiers = "w320dp-h640dp")
    fun largeTextAndDarkThemeKeepEveryCategoryReachableAndWithinTheViewport() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                CategoryTheme(dark = true) { Surface {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        ReciterGroupFilters(ReciterGroup.CONTEMPORARY) {}
                    }
                } }
            }
        }
        val viewport = compose.onRoot().fetchSemanticsNode().boundsInRoot
        ReciterGroup.entries.forEach { group ->
            val bounds = compose.onNodeWithText(group.label).performScrollTo().assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            assertTrue("Category must not require horizontal scrolling", bounds.left >= viewport.left && bounds.right <= viewport.right)
        }
    }

    @Composable
    private fun CategoryTheme(dark: Boolean = false, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
        }
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme(), content = content)
    }
}
