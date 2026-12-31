package com.starception.submission.feature.prayertimes

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.core.view.drawToBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.Location
import com.starception.submission.prayer.model.PrayerTimeOffsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
class PrayerLakeInteractionTest {
    @get:Rule val compose = createComposeRule()

    private fun sampleTimes() = DayPrayerTimes(LocalDate.now().atStartOfDay(), LocalTime.of(5, 30), LocalTime.of(6, 45),
            LocalTime.of(12, 10), LocalTime.of(15, 9), LocalTime.of(17, 29), LocalTime.of(18, 51),
            Location(25.2, 55.3, 4.0, city = "Dubai"))

    @Test fun lakeAndSunKeepPagerAndCompassAvailable() {
        lateinit var root: android.view.View
        var opened = -1
        val sky = mutableStateOf(valleySky(10 * 3600))
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                root = LocalView.current
                val position = remember { mutableFloatStateOf(3f) }
                val lake = rememberPrayerLake()
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    HomeCoverArtworkBackdrop(position, sky.value.night, sky.value.night, false,
                        valleySky = sky.value, lake = lake, coverHeightPx = 500)
                    ImmersiveHomeCover(3, false, false, "Fajr", "", sampleTimes(), PrayerTimeOffsets(),
                        currentPrayerName = "Isha", onSelectionChanged = {},
                        onScrollPositionChanged = { position.floatValue = it },
                        skyInformation = HomeCoverSkyInformation(qiblaBearing = 258.0, qiblaDistanceKm = 1630.0),
                        skyDisc = sky.value, lake = lake, onOpen = { opened = it })
                }
            }
        }
        val folder = File("build/outputs/lake").apply { mkdirs() }
        fun snapshot(name: String): Bitmap {
            val image = compose.runOnIdle { root.drawToBitmap() }
            File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return image
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(600)
        val before = snapshot("day")
        compose.onNodeWithText("Find the Qibla").assertIsDisplayed()
        compose.onNodeWithText("Face west").assertIsDisplayed()
        compose.onNodeWithContentDescription("Choose era").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(189f, 379f)) }
        compose.mainClock.advanceTimeBy(440)
        val after = snapshot("ripple")
        assertEquals(-1, opened)
        assertFalse(before.sameAs(after))
        compose.onRoot().performTouchInput {
            down(Offset(sky.value.x * width, sky.value.y * 500))
            moveBy(Offset(90f, 0f))
        }
        compose.mainClock.advanceTimeBy(100)
        snapshot("light")
        compose.onRoot().performTouchInput { up() }
        sky.value = valleySky(22 * 3600)
        compose.mainClock.advanceTimeBy(2000)
        snapshot("night")
        compose.mainClock.autoAdvance = true
        compose.onRoot().performTouchInput { click(Offset(185f, 446f)) }
        compose.waitForIdle()
        assertEquals(3, opened)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("AI SUGGESTED").assertIsDisplayed()
    }

    @Test fun historyChangesInPlaceAndKeepsPrayerActionAvailable() {
        lateinit var root: android.view.View
        lateinit var camera: HaramPanorama
        val hour = mutableStateOf(11)
        var opened = -1
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                root = LocalView.current
                val sky = valleySky(hour.value * 3600)
                // Install the preview resource context before the camera starts reading bundled assets.
                val ready = remember { mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(Unit) { ready.value = true }
                if (!ready.value) return@MaterialTheme
                camera = rememberMakkahPanorama()
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    PrayerValley(sky, false, 0f, coverHeightPx = 500, panorama = camera)
                    ImmersiveHomeCover(0, false, false, "Fajr", "", valleyTimes = sampleTimes(), valleyOffsets = PrayerTimeOffsets(),
                        panorama = camera, lake = null, onSelectionChanged = {}, onOpen = { opened = it }, skyDisc = sky)
                }
            }
        }
        compose.waitForIdle()
        compose.waitUntil(30000) { compose.onAllNodesWithContentDescription("Choose era").fetchSemanticsNodes().isNotEmpty() }
        val folder = File("build/outputs/lake").apply { mkdirs() }
        var previous: Bitmap? = null
        listOf("~2000 BCE", "630 CE", "~750 CE", "1700 CE", "Now").forEachIndexed { index, year ->
            compose.onNodeWithContentDescription("Choose era").performClick()
            compose.onNodeWithText("Until ", substring = true).assertDoesNotExist()
            compose.onAllNodesWithText(year).onLast().performClick()
            compose.onNodeWithContentDescription("Hide eras").assertDoesNotExist()
            compose.onNodeWithText("Until ", substring = true).assertIsDisplayed()
            val image = compose.runOnIdle { root.drawToBitmap() }
            File(folder, "era$index.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            previous?.let { assertFalse(image.sameAs(it)) }
            if (index == 0) {
                // Isolate the distant mountains above the camp and away from the clock.
                fun ridge(frame: Bitmap) = Bitmap.createBitmap(frame, 0, 105, 84, 54)
                compose.runOnIdle { camera.pan(.25f) }
                val rotated = compose.runOnIdle { root.drawToBitmap() }
                assertFalse("Mountains should pan with the city", ridge(image).sameAs(ridge(rotated)))
                compose.runOnIdle { camera.pan(.75f) }
                val restored = compose.runOnIdle { root.drawToBitmap() }
                assertTrue("Full turn should restore the ridge", ridge(image).sameAs(ridge(restored)))
                compose.runOnIdle {
                    camera.pan(.5f)
                    camera.lift(.42f)
                }
                val reverse = compose.runOnIdle { root.drawToBitmap() }
                assertFalse(image.sameAs(reverse))
                File(folder, "ancient-reverse.png").outputStream().use {
                    reverse.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                compose.runOnIdle {
                    camera.pan(-camera.turns)
                    camera.lift(-1f)
                }
            }
            if (year == "Now") {
                // Sample the city below the horizon, excluding the header and controls.
                fun cityLight(frame: Bitmap): Double {
                    var total = 0L
                    var count = 0
                    for (y in 180 until 310 step 3) {
                        for (x in 0 until frame.width step 3) {
                            total += android.graphics.Color.green(frame.getPixel(x, y))
                            count++
                        }
                    }
                    return total.toDouble() / count
                }
                compose.runOnIdle { hour.value = 23 }
                val night = compose.runOnIdle { root.drawToBitmap() }
                // Check the unlit ridge separately so the sanctuary lights cannot
                // hide a second dark overlay over the rest of the city.
                val ridgeLight = (55 until 100 step 3).flatMap { y ->
                    (0 until 84 step 3).map { x -> android.graphics.Color.green(night.getPixel(x, y)) }
                }.average()
                assertTrue("Night ridge lost its detail ($ridgeLight)", ridgeLight > 30)
                assertTrue("The paused modern city should follow daylight", cityLight(image) > cityLight(night) + 35)
                File(folder, "modern-night.png").outputStream().use {
                    night.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                compose.runOnIdle { hour.value = 11 }
            }
            previous = image
        }
        compose.onRoot().performTouchInput { swipe(Offset(350f, 320f), Offset(44f, 320f), 400) }
        compose.runOnIdle { assertFalse(camera.turns == 0f) }
        assertEquals(-1, opened)
        compose.onRoot().performTouchInput { click(Offset(195f, 445f)) }
        compose.waitForIdle()
        assertEquals(0, opened)
    }
}
