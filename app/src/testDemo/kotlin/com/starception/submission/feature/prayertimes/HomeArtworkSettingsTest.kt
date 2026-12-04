/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.starception.submission.core.images.rememberHomeArtworkState
import kotlin.time.Clock
import kotlin.time.Instant
import com.github.takahirom.roborazzi.captureRoboImage
import com.starception.submission.core.images.ArtworkFrequency
import com.starception.submission.core.images.ArtworkTheme
import com.starception.submission.core.images.HomeArtworkSchedule
import com.starception.submission.core.images.HomeArtworkSettings
import com.starception.submission.core.images.HomeArtworkRepository
import com.starception.submission.core.images.LocalHomeArtworkRepository
import com.starception.submission.core.images.rememberHomeArtworkCollection
import kotlinx.coroutines.Dispatchers
import com.starception.submission.settings.components.HomeArtworkSettingsSection
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeArtworkSettingsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun frequencyControlPersistsAndCanFreezeTheCurrentSet() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = context.getSharedPreferences("home_artwork", 0)
        compose.setContent { ArtworkSettingsScene() }
        compose.onNodeWithText("Every week").assertDoesNotExist()
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every week").performClick()
        compose.runOnIdle {
            assertEquals(ArtworkFrequency.WEEKLY,
                HomeArtworkSchedule.decode(prefs.getString("schedule", null)).frequency)
        }
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Keep current").performClick()
        compose.runOnIdle {
            val restored = HomeArtworkSettings(prefs.getString("schedule", null)) {}
            assertEquals(ArtworkFrequency.FIXED, restored.schedule.frequency)
        }
        val beforeRefresh = HomeArtworkSchedule.decode(prefs.getString("schedule", null))
        compose.onNodeWithTag("homeArtworkRefreshNow").assertIsDisplayed().performClick()
        compose.runOnIdle {
            val restored = HomeArtworkSettings(prefs.getString("schedule", null)) {}.schedule
            assertEquals(beforeRefresh.rotation + 1, restored.rotation)
            assertEquals(beforeRefresh.anchor, restored.anchor)
            assertEquals(ArtworkFrequency.FIXED, restored.frequency)
        }
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/home_artwork_settings.png")
        // Leave the shared singleton at the normal default for other component tests.
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every day").performClick()
    }

    @Test fun hourlyChoiceShowsItsNextDueTime() {
        compose.setContent { ArtworkSettingsScene() }
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every hour").performClick()
        compose.onNodeWithText("Next update at", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every day").performClick()
    }

    @Test fun artworkGalleryAndExistingControlsRemainReachable() {
        compose.setContent { ArtworkSettingsScene() }
        compose.onNodeWithTag("homeArtworkRestrictedMode").assertDoesNotExist()
        compose.onNodeWithTag("homeArtworkReviewOpen").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkRefreshNow").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkTheme").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkFrequency").performScrollTo().assertIsDisplayed()
    }

    @Test fun refreshSettingsAndHomeShareTheSameDownloadedCollection() {
        compose.setContent { ArtworkSettingsScene(showHomeCollection = true) }
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every day").performClick()
        compose.onNodeWithText("Home shows Quiet Valley 1").assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Keep current").performClick()
        compose.onNodeWithTag("homeArtworkRefreshNow").performClick()
        compose.onNodeWithText("Home shows Quiet Valley 6").assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkDetails").performClick()
        compose.onNodeWithText("Quiet Valley 6").assertIsDisplayed()
    }

    @Test fun refreshNowExplainsWhenNewImagesAwaitApproval() {
        compose.setContent { ArtworkSettingsScene(showHomeCollection = true, approvedCount = 5) }
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every day").performClick()
        compose.onNodeWithText("Home shows Quiet Valley 1").assertExists()
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Keep current").performClick()
        compose.onNodeWithTag("homeArtworkRefreshNow").performClick()
        compose.onNodeWithText("No new reviewed", substring = true).assertExists()
        compose.onNodeWithText("Home shows Quiet Valley 1").assertExists()
    }

    @Test fun resumingAndroidImmediatelyCatchesUpMissedHourlyChanges() {
        var wallTime = Instant.parse("2026-11-09T08:12:17Z")
        val clock = object : Clock { override fun now() = wallTime }
        val settings = HomeArtworkSettings(HomeArtworkSchedule(ArtworkFrequency.HOURLY, wallTime).encode()) {}
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                Text("Artwork rotation ${rememberHomeArtworkState(settings, clock).rotation}")
            }
        }
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.onNodeWithText("Artwork rotation 0").assertIsDisplayed()
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        compose.runOnIdle { wallTime = Instant.parse("2026-11-09T11:12:17Z") }
        compose.onNodeWithText("Artwork rotation 0").assertIsDisplayed()
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.onNodeWithText("Artwork rotation 3").assertIsDisplayed()
    }

    @Test fun lightArtworkSettingsStayCompactAndHideCreditsUntilRequested() {
        compose.setContent { ArtworkSettingsScene(dark = false) }
        compose.onNodeWithText("Today's collection").assertDoesNotExist()
        compose.onNodeWithTag("homeArtworkPreview").assertIsDisplayed()
        val bounds = compose.onNodeWithTag("homeArtworkSettings").getUnclippedBoundsInRoot()
        // Include the theme picker and direct gallery action in the compact section budget.
        assertTrue("Artwork settings should fit within 540dp: $bounds", bounds.bottom - bounds.top < 540.dp)
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/home_artwork_settings_light.png")
        compose.onNodeWithTag("homeArtworkDetails").performClick()
        compose.onNodeWithText("Today's collection").assertIsDisplayed()
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/home_artwork_details.png")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Today's collection").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w320dp-h852dp")
    fun largeTextKeepsFrequencyAndDetailsReachable() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1.5f)) {
                ArtworkSettingsScene()
            }
        }
        compose.onNodeWithTag("homeArtworkFrequency").assertIsDisplayed().performClick()
        compose.onNodeWithText("Keep current").performClick()
        compose.onNodeWithTag("homeArtworkDetails").assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkRefreshNow").assertIsDisplayed()
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/home_artwork_settings_large_text.png")
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every day").performClick()
    }

    @Test fun collectionSelectionAndSwipingUpdateThePreviewAndCreditLinks() {
        val opened = mutableListOf<String>()
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) { opened += uri }
            }) { ArtworkSettingsScene(showHomeCollection = true) }
        }
        compose.onNodeWithTag("homeArtworkFrequency").performClick()
        compose.onNodeWithText("Every day").performClick()
        compose.onNodeWithText("Home shows Quiet Valley 1").assertExists()
        compose.onNodeWithTag("homeArtworkDetails").performClick()
        compose.onNodeWithTag("homeArtworkCollectionTitle").assertTextEquals("Quiet Valley 1")
        compose.onNodeWithTag("homeArtworkCollectionItem1").performClick().assertIsSelected()
        compose.onNodeWithTag("homeArtworkCollectionTitle").assertTextEquals("Quiet Valley 2")
        compose.onNodeWithTag("homeArtworkCollectionPager").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("homeArtworkCollectionItem2").assertIsSelected()
        compose.onNodeWithTag("homeArtworkCollectionTitle").assertTextEquals("Quiet Valley 3")
        compose.onNodeWithTag("homeArtworkCollectionSource").performScrollTo().performClick()
        compose.onNodeWithTag("homeArtworkCollectionLicense").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("https://www.metmuseum.org/art/collection/search/3",
                "https://creativecommons.org/publicdomain/zero/1.0/"), opened)
        }
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("homeArtworkCollection").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w320dp-h852dp")
    fun collectionCreditsStayReachableWithLargeText() {
        // Dialogs use the window configuration, so exercise the real system font scale.
        RuntimeEnvironment.setFontScale(1.5f)
        compose.setContent { ArtworkSettingsScene(showHomeCollection = true) }
        compose.onNodeWithTag("homeArtworkFrequency").performScrollTo().performClick()
        compose.onNodeWithText("Every day").performClick()
        compose.onNodeWithText("Home shows Quiet Valley 1").assertExists()
        compose.onNodeWithTag("homeArtworkDetails").performScrollTo().performClick()
        compose.onNodeWithText("Today's collection").assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkCollectionItem4").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("homeArtworkCollectionSource").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("homeArtworkCollectionLicense").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("src/testDemo/screenshots/home_artwork_details_large_text.png")
        compose.onNodeWithText("Done").assertIsDisplayed().performClick()
    }

}


@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
@Composable
private fun ArtworkSettingsScene(dark: Boolean = true, showHomeCollection: Boolean = false, approvedCount: Int = 40) {
    val scope = rememberCoroutineScope()
    val repository = remember {
        val platform = OnlineHomeArtworkTest.Platform()
        HomeArtworkRepository(platform, scope, chooseOffset = { 0 },
            ioDispatcher = Dispatchers.Main.immediate, catalog = platform.catalog.take(approvedCount).map { it.copy(theme = ArtworkTheme.NATURE) })
    }
    CompositionLocalProvider(LocalInspectionMode provides true) {
        org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
    }
    CompositionLocalProvider(LocalHomeArtworkRepository provides repository) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState()).padding(16.dp)) {
            HomeArtworkSettingsSection()
            if (showHomeCollection) {
                Text("Home shows ${rememberHomeArtworkCollection().artworks.firstOrNull()?.title.orEmpty()}")
            }
        }
    }
    }
}
