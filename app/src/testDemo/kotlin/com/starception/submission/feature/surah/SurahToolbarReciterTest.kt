package com.starception.submission.feature.surah

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.starception.submission.feature.quran.QuranPlaybackService
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SurahToolbarReciterTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Before fun reset() {
        context.getSharedPreferences("quran_reciter", 0).edit().clear().commit()
        context.getSharedPreferences("quran_prefs", 0).edit().clear().commit()
        context.getSharedPreferences("deenly_app_guide", 0).edit().putBoolean("tips_enabled", false).commit()
        shadowOf(context.getSystemService(android.net.ConnectivityManager::class.java)).setActiveNetworkInfo(null)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun reciterChooserIsAvailableBeforeAnySurahHasStartedPlaying() {
        compose.setTafsirContent { MaterialTheme { Box(Modifier.fillMaxSize()) {
            AlbumPlayerTopBar(0f, false, "Al-Kahf", "الكهف", "ar", false, "indopak_script", false,
                onBackClick = {}, reciterSurahNumber = 18, resumeReciterPlayback = false)
        } } }
        compose.onNodeWithContentDescription("Change reciter").assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Choose reciter").assertIsDisplayed()
        assertNull("Opening the chooser must not start playback", shadowOf(context).nextStartedService)
        compose.onNodeWithText("Standard audio · no ayah highlighting")
            .performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Choose reciter").assertDoesNotExist()
        val request = requireNotNull(shadowOf(context).nextStartedService)
        assertEquals(QuranPlaybackService.ACTION_CHANGE_RECITER, request.action)
        assertEquals(18, request.getIntExtra(QuranPlaybackService.EXTRA_SURAH_NUMBER, 0))
        assertFalse("An idle reader must not auto-start playback after choosing a voice",
            request.getBooleanExtra(QuranPlaybackService.EXTRA_AUTO_PLAY, true))
    }

    @Test fun reciterKeepsItsOwnSpaceAlongsideTheOtherToolbarActions() = assertToolbarBounds(320)

    @Test fun narrowLargeTextKeepsReciterAndReaderControlsReachable() = assertToolbarBounds(280, 1.8f)

    private fun assertToolbarBounds(width: Int, fontScale: Float = 1f) {
        compose.setTafsirContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme { Box(Modifier.width(width.dp).testTag("toolbar-host")) {
                    AlbumPlayerTopBar(1f, true, "Al-Kahf", "الكهف", "ar", false, "indopak_script", false,
                        onBackClick = {}, reciterSurahNumber = 18, resumeReciterPlayback = false,
                        onTafsirClick = {})
                } }
            }
        }
        val host = compose.onNodeWithTag("toolbar-host").fetchSemanticsNode().boundsInRoot
        val actions = listOf("Back", "Change reciter", "Add bookmark", "Tafsir", "More options").map {
            compose.onNodeWithContentDescription(it).assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        }
        actions.forEachIndexed { index, bounds ->
            assertTrue("Every action must fit inside the toolbar", bounds.left >= host.left && bounds.right <= host.right &&
                bounds.top >= host.top && bounds.bottom <= host.bottom)
            actions.drop(index + 1).forEach { assertFalse("Toolbar actions overlap", bounds.overlaps(it)) }
        }
    }
}
