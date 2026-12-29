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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.starception.submission.prayer.model.DayPrayerTimes
import com.starception.submission.prayer.model.Location
import com.starception.submission.prayer.model.PrayerTimeOffsets
import org.junit.Assert.assertEquals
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
class PrayerValleyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pettingCatShowsHeartWithoutOpeningSuggestion() {
        var opened = -1
        lateinit var root: android.view.View
        val cat = ValleyCatState()
        val sky = valleySky(10 * 3600)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                root = LocalView.current
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    PrayerValley(sky, moving = false, pagePosition = 4f, catState = cat)
                    ImmersiveHomeCover(4, false, false, "Asr", "", onSelectionChanged = {},
                        skyDisc = sky, catState = cat, onOpen = { opened = it })
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        fun snapshot() = compose.runOnIdle { root.drawToBitmap() }
        val before = snapshot()
        compose.onNodeWithContentDescription("Pet the cat").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(450)
        val after = snapshot()
        val catButton = compose.onNodeWithContentDescription("Pet the cat")
        catButton.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Curious"))
        catButton.performTouchInput {
            down(center)
            moveBy(Offset(10f, 0f), 130)
            moveBy(Offset(-18f, 0f), 160)
            up()
        }
        compose.mainClock.advanceTimeBy(400)
        catButton.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Content"))
        assertTrue(!after.sameAs(snapshot()))
        catButton.performTouchInput {
            down(center)
            moveBy(Offset(10f, 0f), 120)
            moveBy(Offset(-20f, 0f), 120)
            moveBy(Offset(20f, 0f), 120)
            up()
        }
        compose.mainClock.advanceTimeBy(400)
        catButton.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Playful"))
        val playful = snapshot()
        assertTrue(!after.sameAs(playful))
        assertEquals(-1, opened)
        assertTrue(!before.sameAs(after))
        val file = File("build/outputs/valley/pet.png")
        file.parentFile.mkdirs()
        File(file.parentFile, "playful-cat.png").outputStream().use { playful.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.outputStream().use { after.compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.mainClock.advanceTimeBy(3100)
        catButton.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Exploring"))
        compose.mainClock.autoAdvance = true
        compose.onRoot().performTouchInput { click(Offset(90f, 230f)) }
        compose.runOnIdle { assertEquals(4, opened) }
    }

    @Test fun holdingCatRelaxesItAndQuickSwipeStillPages() {
        val cat = ValleyCatState()
        var selected = 4
        var opens = 0
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    ImmersiveHomeCover(4, false, false, "Asr", "", onSelectionChanged = { selected = it },
                        skyDisc = valleySky(10 * 3600), catState = cat, onOpen = { opens++ })
                }
            }
        }
        compose.waitForIdle()
        val button = compose.onNodeWithContentDescription("Pet the cat")
        compose.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(550)
        button.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Relaxed"))
        button.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(2500)
        compose.mainClock.autoAdvance = true
        button.performTouchInput { swipe(center, center - Offset(295f, 0f), durationMillis = 220) }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(0, opens)
            assertEquals(0, selected)
        }
    }

    @Test fun doubleTapCourtyardFindsTawafLightAndReturnsToDoor() {
        val camera = HaramPanorama()
        compose.setContent {
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                ImmersiveHomeCover(
                    3, true, false, "Fajr", "", valleyOffsets = PrayerTimeOffsets(),
                    panorama = camera, onSelectionChanged = {}, onOpen = {},
                )
            }
        }
        fun toggle() {
            compose.onRoot().performTouchInput { doubleClick(androidx.compose.ui.geometry.Offset(195f, 320f)) }
            compose.mainClock.advanceTimeBy(1200)
            compose.waitForIdle()
        }
        toggle()
        assertEquals(46f / 96f, camera.turns, .001f)
        assertTrue(camera.tilt > .3f)
        toggle()
        assertEquals(0f, camera.turns, .001f)
        assertEquals(0f, camera.tilt, .001f)
    }

    @Test fun shadowFallsAwayFromSunAfterRotatingCourtyard() {
        val hour = mutableFloatStateOf(10f)
        val camera = HaramPanorama().apply { lift(.46f) }
        lateinit var root: android.view.View
        compose.setContent {
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(valleySky(hour.floatValue.toInt() * 3600), moving = false, pagePosition = 3f, panorama = camera)
            }
        }
        for (view in 0..3) {
            for (h in listOf(8, 16)) {
                hour.floatValue = h.toFloat()
                compose.waitForIdle()
                val image = compose.runOnIdle { root.drawToBitmap() }
                // Compare symmetric marble patches outside the Kaaba footprint.
                fun brightness(x: Int) = (x until x + 12).sumOf { column ->
                    (365..380).sumOf { row -> android.graphics.Color.red(image.getPixel(column, row)) }
                }
                val difference = brightness(111) - brightness(270)
                assertTrue("Shadow direction at $h, view $view", if (h == 8) difference > 0 else difference < 0)
            }
            camera.pan(.25f)
        }
    }

    @Test fun tawafLightIsVisibleAboveKaabaDayAndNight() {
        val hour = mutableFloatStateOf(10f)
        val camera = HaramPanorama().apply { pan(46f / 96f); lift(.46f) }
        lateinit var root: android.view.View
        compose.setContent {
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(valleySky(hour.floatValue.toInt() * 3600), moving = false, pagePosition = 3f, panorama = camera)
            }
        }
        for (h in listOf(10, 22)) {
            hour.floatValue = h.toFloat()
            compose.waitForIdle()
            val image = compose.runOnIdle { root.drawToBitmap() }
            val tubes = (185..206).filter { x ->
                (190..235).count { y ->
                    val rgb = image.getPixel(x, y)
                    android.graphics.Color.green(rgb) > 200 && android.graphics.Color.red(rgb) < 100
                } >= 16
            }
            assertTrue("Missing left tube at hour $h", tubes.any { it in 192..194 })
            assertTrue("Missing right tube at hour $h", tubes.any { it in 198..200 })
            assertTrue("Missing gap at hour $h", 196 !in tubes)
        }
    }

    @Test fun zoomedMinaretsKeepTheirCrescentsAboveTheBalconies() {
        val camera = HaramPanorama()
        lateinit var root: android.view.View
        val sky = valleySky(10 * 3600)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                root = LocalView.current
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    PrayerValley(sky, moving = false, pagePosition = 3f, panorama = camera)
                    ImmersiveHomeCover(3, false, false, "Asr", "", onSelectionChanged = {},
                        skyDisc = sky, panorama = camera, onOpen = {})
                }
            }
        }
        compose.onRoot().performTouchInput {
            down(0, Offset(263f, 241f))
            down(1, Offset(313f, 241f))
            updatePointerTo(0, Offset(213f, 241f))
            updatePointerTo(1, Offset(363f, 241f))
            move()
            up(1)
            up(0)
        }
        compose.waitForIdle()
        assertEquals(3f, camera.zoom, .001f)
        val image = compose.runOnIdle { root.drawToBitmap() }
        val file = File("build/outputs/valley/minaret.png")
        file.parentFile.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // The gold finial has a sky opening between its two tips at 3x.
        fun gold(x: Int, y: Int): Boolean {
            val color = image.getPixel(x, y)
            return android.graphics.Color.red(color) in 165..212 &&
                android.graphics.Color.green(color) in 96..157 && android.graphics.Color.blue(color) < 92
        }
        assertTrue((165..220).any { y ->
            (278..290).any { x ->
                !gold(x, y) && (12..16).any { r -> gold(x - r, y) && gold(x + r, y) } &&
                    (8..21).any { dy -> gold(x, y + dy) }
            }
        })
    }

    @Test fun historyOpensSeparatelyFromCompass() {
        var opened = -1
        val camera = HaramPanorama()
        compose.setContent {
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                ImmersiveHomeCover(
                    3, true, false, "Fajr", "", valleyOffsets = PrayerTimeOffsets(),
                    panorama = camera, onSelectionChanged = {}, onOpen = { opened = it },
                )
            }
        }
        compose.onNodeWithText("History").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Close history").assertIsDisplayed().performClick()
        assertEquals(-1, opened)
        compose.onNodeWithContentDescription("Close history").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(196f, 445f)) }
        compose.waitForIdle()
        assertEquals(3, opened)
    }

    @Test fun pinchZoomsWithoutTurningOrPagingAndDoubleTapResets() {
        val camera = HaramPanorama()
        compose.setContent {
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                ImmersiveHomeCover(
                    3, true, false, "Fajr", "", valleyOffsets = PrayerTimeOffsets(),
                    panorama = camera, onSelectionChanged = {}, onOpen = {},
                )
            }
        }
        fun pinch(start: Float, end: Float) {
            compose.onRoot().performTouchInput {
                down(0, Offset(220f - start, 220f))
                down(1, Offset(220f + start, 320f))
                updatePointerTo(0, Offset(220f - end, 220f))
                updatePointerTo(1, Offset(220f + end, 320f))
                move()
                up(1)
                up(0)
            }
            compose.waitForIdle()
        }
        pinch(20f, 170f)
        assertEquals(3f, camera.zoom, .001f)
        pinch(170f, 100f)
        assertTrue(camera.zoom in 1.5f..2.5f)
        assertEquals(0f, camera.turns)
        assertEquals(0f, camera.tilt)
        compose.onNodeWithText("QIBLA DIRECTION").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().performTouchInput { doubleClick(Offset(195f, 320f)) }
        compose.waitForIdle()
        assertEquals(1f, camera.zoom)
        assertEquals(0f, camera.turns)
    }

    @Test fun courtyardDragTurnsViewAndSkyDragChangesTile() {
        val camera = HaramPanorama()
        compose.setContent {
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                ImmersiveHomeCover(
                    3, true, false, "Fajr", "", valleyOffsets = PrayerTimeOffsets(),
                    panorama = camera, onSelectionChanged = {}, onOpen = {},
                )
            }
        }
        compose.onRoot().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(350f, 320f), androidx.compose.ui.geometry.Offset(44f, 320f), 400)
        }
        compose.waitForIdle()
        assertTrue(camera.turns in .68f.. .82f)
        compose.onNodeWithText("QIBLA DIRECTION").assertIsDisplayed()
        val angle = camera.turns
        compose.onRoot().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(195f, 390f), androidx.compose.ui.geometry.Offset(195f, 170f), 400)
        }
        compose.waitForIdle()
        assertEquals(1f, camera.tilt)
        assertEquals(angle, camera.turns)
        compose.onRoot().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(195f, 265f), androidx.compose.ui.geometry.Offset(195f, 470f), 400)
        }
        compose.waitForIdle()
        assertEquals(0f, camera.tilt)
        compose.onRoot().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(350f, 100f), androidx.compose.ui.geometry.Offset(44f, 100f), 400)
        }
        compose.onNodeWithText("AI SUGGESTED").assertIsDisplayed()
        assertEquals(angle, camera.turns)
    }

    @Test fun palmSeasonsFollowThePrayerLocation() {
        assertEquals(ValleySeason.Winter, valleySeason(12, 25.0))
        assertEquals(ValleySeason.Summer, valleySeason(12, -33.0))
        assertEquals(ValleySeason.Spring, valleySeason(3, 25.0))
        assertEquals(ValleySeason.Autumn, valleySeason(3, -33.0))
        for (month in 1..12) {
            assertEquals(valleySeason(month, -33.0), valleySeason((month + 5) % 12 + 1, 25.0))
        }
    }

    @Test fun seasonalFoliageChangesAcrossHomeLandscapes() {
        val page = mutableFloatStateOf(0f)
        val season = mutableStateOf(ValleySeason.Spring)
        lateinit var root: android.view.View
        compose.setContent {
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(valleySky(36000, season = season.value), moving = false, pagePosition = page.floatValue)
            }
        }
        fun foliage(value: ValleySeason, x: Int, y: Int): Bitmap {
            season.value = value
            compose.waitForIdle()
            return Bitmap.createBitmap(compose.runOnIdle { root.drawToBitmap() }, x, y, 40, 45)
        }
        fun checkTrees(index: Int, x: Int, y: Int) {
            page.floatValue = index.toFloat()
            val frames = ValleySeason.entries.map { foliage(it, x, y) }
            frames.forEachIndexed { i, image ->
                assertTrue("Tile $index needs distinct seasonal foliage", frames.take(i).none { it.sameAs(image) })
            }
        }
        checkTrees(0, 14, 345)
        checkTrees(1, 72, 324)
        checkTrees(2, 8, 272)
        checkTrees(4, 82, 278)
    }

    @Test fun durationIncludesHoursOnlyWhenNeeded() {
        assertEquals("00:00", valleyDuration(-1))
        assertEquals("00:09", valleyDuration(9))
        assertEquals("59:59", valleyDuration(3599))
        assertEquals("1:00:00", valleyDuration(3600))
        assertEquals("10:01:01", valleyDuration(36061))
    }

    @Test fun scheduledSkyTracksPrayerTimesAndCrossesMidnight() {
        fun sky(hour: Int) = valleySky(hour * 3600, 5 * 3600, 12 * 3600, 16 * 3600, 19 * 3600)
        assertEquals(0f, sky(5).progress)
        assertEquals(.5f, sky(12).progress)
        assertEquals(.75f, sky(16).progress)
        assertTrue(sky(12).y < sky(16).y && sky(16).y < sky(18).y)
        assertTrue(!sky(18).night && sky(19).night)
        assertEquals(0f, sky(19).progress)
        assertEquals(.5f, sky(0).progress)
        assertTrue(sky(23).y > sky(0).y && sky(0).y < sky(1).y)
        assertTrue(sky(4).night && !sky(5).night)
    }

    @Test fun longPressOnSunAndMoonSwitchesSkyWithoutOpeningTile() {
        val day = valleySky(10 * 3600)
        val preview = mutableStateOf(false)
        var toggles = 0
        var opens = 0
        compose.setContent {
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                SkyDiscToggle(day.withSkyPreview(preview.value), Modifier.matchParentSize(),
                    onToggle = { toggles++; preview.value = !preview.value }, onOpen = { opens++ })
            }
        }
        val disc = Offset(393f * day.x, 500f * day.y)
        compose.onRoot().performTouchInput { longClick(disc) }
        compose.onNodeWithContentDescription("Moon").assertIsDisplayed()
        compose.onRoot().performTouchInput { longClick(disc) }
        compose.onNodeWithContentDescription("Sun").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(2, toggles)
            assertEquals(0, opens)
            assertEquals(day, day.withSkyPreview(preview.value))
        }
    }

    @Test fun doubleTapOnMoonTogglesDaylightWithoutOpeningTile() {
        val moon = valleySky(22 * 3600)
        val enabled = mutableStateOf(false)
        var opened = -1
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            val sky = moon.withSkyPreview(enabled.value)
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                ImmersiveHomeCover(
                    0, true, sky.night, "Fajr", "", valleyOffsets = PrayerTimeOffsets(),
                    skyDisc = sky,
                    onToggleSky = { enabled.value = !enabled.value },
                    onSelectionChanged = {},
                    onOpen = { opened = it },
                )
            }
        }
        val disc = androidx.compose.ui.geometry.Offset(393f * moon.x, moon.y * 500f)
        compose.onRoot().performTouchInput { doubleClick(disc) }
        compose.runOnIdle {
            assertTrue(enabled.value)
            assertTrue(!moon.withSkyPreview(enabled.value).night)
            assertEquals(-1, opened)
        }
        compose.onRoot().performTouchInput { swipe(disc, disc.copy(x = 0f), 200) }
        compose.onNodeWithText("TODAY'S SALAH").assertIsDisplayed()
        compose.onRoot().performTouchInput { doubleClick(disc) }
        compose.runOnIdle {
            assertTrue(!enabled.value)
            assertEquals(moon, moon.withSkyPreview(enabled.value))
            assertEquals(-1, opened)
        }
    }

    @Test fun manualSkyChangesRenderOnAllFiveTiles() {
        val page = mutableFloatStateOf(0f)
        val day = valleySky(10 * 3600)
        val sky = mutableStateOf(day)
        lateinit var root: android.view.View
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(sky.value, moving = true, pagePosition = page.floatValue)
            }
        }
        fun frame(delay: Long): Bitmap {
            compose.mainClock.advanceTimeBy(delay)
            return compose.runOnIdle { root.drawToBitmap() }
        }
        // Gesture handling has its own long-press and double-tap tests. Capture
        // the animation at a consistent point after the same preview change.
        repeat(5) { index ->
            page.floatValue = index.toFloat()
            sky.value = day
            val before = frame(120)
            sky.value = day.withSkyPreview(true)
            val bitmap = frame(1500)
            val file = File("build/outputs/valley/discovery-$index.png")
            file.parentFile.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val dayRed = android.graphics.Color.red(before.getPixel(10, 150))
            val nightRed = android.graphics.Color.red(bitmap.getPixel(10, 150))
            assertTrue("Tile $index should switch to night", nightRed < dayRed)
        }
    }

    @Test fun skyCrossesTheCoverDuringEachLocalDayAndNight() {
        fun at(hour: Int) = valleySky(hour * 3600, 5 * 3600, 13 * 3600, 16 * 3600, 19 * 3600)
        assertTrue(at(5).x < at(9).x && at(9).x < at(13).x)
        assertEquals(.5f, at(13).x)
        assertTrue(at(13).x < at(16).x && at(16).x < at(18).x)
        assertTrue(at(19).x < at(23).x && at(23).x < at(0).x)
        assertEquals(.5f, at(0).x)
        assertTrue(at(0).x < at(4).x)
        assertEquals(at(23).x, at(23).withSkyPreview(true).x)
    }

    @Test fun sunAndMoonClearTheHeadingAllDay() {
        for (minute in 0 until 1440) {
            val y = valleySky(minute * 60).y
            assertTrue(y - .032f >= .19f && y + .032f < .30f)
        }
    }

    @Test fun twilightIsContinuousAndInvalidSchedulesHaveAFallback() {
        for (boundary in listOf(6 * 3600, 18 * 3600)) {
            val before = valleySky(boundary - 1)
            val after = valleySky(boundary)
            assertEquals(before.daylight, after.daylight, .001f)
            assertEquals(before.y, after.y, .001f)
        }
        assertEquals(valleySky(36000), valleySky(36000, sunrise = 65000, maghrib = 20000))
    }

    @Test fun dayCoverOpensSchedule() = render(false)
    @Test fun nightCoverOpensSchedule() = render(true)

    @Test fun fixedArtworkTracksTheInsetCoverOrigin() {
        val top = mutableFloatStateOf(0f)
        lateinit var root: android.view.View
        compose.setContent {
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(valleySky(12 * 3600), moving = false, pagePosition = 1f,
                    coverHeightPx = 400, coverTopPx = top.floatValue, captionHeightPx = 82)
            }
        }
        fun snapshot(): Bitmap {
            compose.waitForIdle()
            return compose.runOnIdle { root.drawToBitmap() }
        }
        val edgeToEdge = snapshot()
        top.floatValue = 100f
        val inset = snapshot()
        // The opaque centre of the sun and the dome should move together.
        for (y in listOf(93, 238)) {
            assertEquals(edgeToEdge.getPixel(196, y), inset.getPixel(196, y + 100))
            assertTrue(edgeToEdge.getPixel(196, y) != inset.getPixel(196, y))
        }
    }

    @Test fun courtyardShadowMovesAcrossTheFloor() {
        val sky = mutableStateOf(valleySky(7 * 3600))
        lateinit var root: android.view.View
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(sky.value, moving = false, pagePosition = 3f)
            }
        }
        // The camera, courtyard palette and lights are identical at these hours.
        // Crop outside the building so only the projected shadow can change.
        fun floor(): Bitmap {
            compose.waitForIdle()
            val view = compose.runOnIdle { root.drawToBitmap() }
            File("build/outputs/valley/shadow-${sky.value.night}-${sky.value.progress}.png").outputStream().use {
                view.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            return Bitmap.createBitmap(view, 260, 375, 88, 32)
        }
        val morning = floor()
        sky.value = valleySky(17 * 3600)
        assertTrue("Shadow should shift with the sun", !morning.sameAs(floor()))
        sky.value = valleySky(19 * 3600)
        val evening = floor()
        sky.value = valleySky(5 * 3600)
        assertTrue("Shadow should shift with the moon", !evening.sameAs(floor()))
    }

    @Test fun eachTileMovesAndCanPause() {
        val page = mutableFloatStateOf(0f)
        val moving = mutableStateOf(true)
        lateinit var root: android.view.View
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            root = LocalView.current
            Box(Modifier.fillMaxWidth().height(500.dp)) {
                PrayerValley(valleySky(12 * 3600), moving = moving.value, pagePosition = page.floatValue)
            }
        }
        fun frame(delay: Long): Bitmap {
            compose.mainClock.advanceTimeBy(delay)
            return compose.runOnIdle { root.drawToBitmap() }
        }
        fun checkTile(index: Int, x: Int, y: Int, width: Int, height: Int) {
            fun detail(delay: Long) = Bitmap.createBitmap(frame(delay), x, y, width, height)
            page.floatValue = index.toFloat()
            moving.value = true
            fun difference(a: Bitmap, b: Bitmap): Long {
                var total = 0L
                for (y in 0 until height) for (x in 0 until width) {
                    val first = a.getPixel(x, y)
                    val second = b.getPixel(x, y)
                    for (shift in 0..16 step 8) {
                        total += kotlin.math.abs(((first shr shift) and 255) - ((second shr shift) and 255))
                    }
                }
                return total
            }
            val travel = difference(detail(240), detail(1200))
            assertTrue("Tile $index should move", travel > 0)
            val beforePause = detail(16)
            moving.value = false
            val paused = detail(240)
            // Compose can deliver the pending frame before applying the pause.
            // Allow sub-frame rounding but reject a jump to the starting pose.
            val jump = difference(beforePause, paused)
            assertTrue("Tile $index pause jump $jump vs travel $travel", jump <= travel / 4 + 3)
            assertTrue("Tile $index should pause", paused.sameAs(detail(1200)))
        }
        // At noon the third bird crosses the sun about 20.46s into the loop.
        // Sample inside the disc, away from the moving landscape and clouds.
        fun sun(frame: Bitmap) = Bitmap.createBitmap(frame, 191, 107, 11, 12)
        val start = frame(240)
        val crossing = frame(20_240)
        assertTrue("Birds should remain visible across the sun", !sun(start).sameAs(sun(crossing)))
        // Native rasterization rounds a few anti-aliased pine edges by one color level.
        for (y in 406 until 436) for (x in 20 until 370) {
            val a = start.getPixel(x, y)
            val b = crossing.getPixel(x, y)
            for (shift in 0..16 step 8) {
                val delta = ((a shr shift) and 255) - ((b shr shift) and 255)
                assertTrue("Prayer Now terrain should stay anchored", delta in -1..1)
            }
        }
        checkTile(0, 20, 300, 350, 80) // Mist between stationary ridges
        checkTile(1, 72, 308, 40, 67) // Cypresses
        checkTile(2, 98, 282, 95, 20) // Distant ship above the waterline
        checkTile(2, 82, 308, 45, 30) // Lake
        checkTile(2, 164, 310, 66, 42) // Reflected sunlight
        checkTile(3, 80, 323, 43, 33) // Arcade
        checkTile(3, 165, 300, 60, 72) // Orbiting view of the Kaaba
        checkTile(4, 150, 240, 200, 55) // Sand
    }

    private fun render(night: Boolean) {
        val times = DayPrayerTimes(LocalDate.now().atStartOfDay(), LocalTime.of(5, 30), LocalTime.of(6, 45),
            LocalTime.of(12, 10), LocalTime.of(15, 9), LocalTime.of(17, 29), LocalTime.of(18, 51),
            Location(25.2, 55.3, 4.0, city = "Dubai"))
        var opened = -1
        lateinit var root: android.view.View
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                root = LocalView.current
                val position = remember { mutableFloatStateOf(0f) }
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    HomeCoverArtworkBackdrop(position, night, night, false,
                        valleySky = valleySky(if (night) 22 * 3600 else 10 * 3600),
                        coverHeightPx = with(LocalDensity.current) { 500.dp.roundToPx() })
                    Box(Modifier.fillMaxSize()) {
                        ImmersiveHomeCover(0, night, night, "Fajr", "", times, PrayerTimeOffsets(),
                            currentPrayerName = "Isha", onSelectionChanged = {},
                            onScrollPositionChanged = { position.floatValue = it },
                            skyInformation = HomeCoverSkyInformation(
                                prayerTeaching = "What will help you focus in your next prayer?",
                                salahTeaching = "What intention will you bring to your prayer?",
                                readingSurahName = "An-Naml",
                                readingResumeAyah = 12,
                                qiblaBearing = 260.0,
                                suggestionTopic = "A moment of gratitude",
                            ),
                            onOpen = { opened = it })
                    }
                }
            }
        }
        compose.onNodeWithText("Until ", substring = true).assertIsDisplayed()
        val file = File("build/outputs/valley/${if (night) "night" else "day"}.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { compose.runOnIdle { root.drawToBitmap() }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNodeWithText("Until ", substring = true).performClick()
        assertEquals(0, opened)
        val titles = listOf("Hadith for Isha", "Read An-Naml", "Find the Qibla", "A verified reading")
        titles.forEachIndexed { index, title ->
            compose.onRoot().performTouchInput { swipeLeft() }
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithText("Until ", substring = true).assertDoesNotExist()
            File(file.parentFile, "${file.nameWithoutExtension}-${index + 1}.png").outputStream().use {
                compose.runOnIdle { root.drawToBitmap() }.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            compose.onNodeWithText(title).performClick()
            assertEquals(index + 1, opened)
        }
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("Until ", substring = true).assertIsDisplayed()
    }
}
