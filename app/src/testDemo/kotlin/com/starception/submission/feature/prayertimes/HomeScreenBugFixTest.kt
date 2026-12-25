package com.starception.submission.feature.prayertimes

import android.app.Application
import android.graphics.BitmapFactory
import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.starception.submission.core.model.deenly.DeenlyNudge
import com.starception.submission.core.model.deenly.DeenlyNudgeAction
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenBugFixTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporary = TemporaryFolder()

    @Test fun sunsetOverridesTheFixedAfternoonHourRange() {
        assertEquals("Salam, evening", homeGreetingForHour(17, isDaylight = false))
        assertEquals("Salam, afternoon", homeGreetingForHour(17, isDaylight = true))
        assertEquals("Salam, morning", homeGreetingForHour(9, isDaylight = true))
    }

    @Test fun sceneLightingDoesNotStartANewAnimationEveryClockSecond() {
        val first = java.time.LocalTime.of(15, 5, 0)
        assertEquals(insightArtworkTime(first), insightArtworkTime(first.plusSeconds(59)))
        assertNotEquals(insightArtworkTime(first), insightArtworkTime(first.plusMinutes(1)))
        assertFalse(shouldAnimateInsightScene(focused = false, expanded = false, fullBleed = false))
        assertFalse(shouldAnimateInsightScene(focused = true, expanded = true, fullBleed = false))
        assertFalse(shouldAnimateInsightScene(focused = true, expanded = false, fullBleed = true))
        assertTrue(shouldAnimateInsightScene(focused = true, expanded = false, fullBleed = false))
    }

    @Test fun swipeNeverFadesBothCopiesToZeroAtTheMidpoint() {
        for (step in 0..100) {
            val position = step / 100f
            assertEquals("Crossfade must not flash an empty text frame", 1f,
                homeCoverCopyOpacity(position) + homeCoverCopyOpacity(position - 1f), .001f)
        }
    }

    @Test fun reflectionFitsItsMeasuredContentWithoutChangingTheCoverBudget() {
        val position = mutableFloatStateOf(0f)
        val page = mutableIntStateOf(0)
        val short = "পরীক্ষার জন্য একটি ছোট বাংলা বাক্য।"
        val long = "পরীক্ষার জন্য বাংলা লেখা, যা ছোট অনুচ্ছেদের চেয়ে বেশি জায়গা নেয়। ".repeat(5).trim()
        fun candidate(id: Int, text: String) = NowNudgeKnowledgeCandidate(
            DeenlyNudge(id = "stable-$id", action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                label = "Source", supportingText = text, sourceLabel = "Quran 94:5"),
            NowNudgeKnowledgeTarget.QuranAyah(94, 5), "source-$id", "quran", "Reading", 1f,
        )
        val candidates = mapOf(0 to candidate(0, short), 1 to candidate(1, long))
        val coverBudgets = mutableListOf<Int>()
        compose.setContent {
            MaterialTheme { HomeReflectionPrompt(focusedPage = page.intValue,
                scrollPosition = position.floatValue, generatedInsights = candidates,
                onCoverHeightMeasured = { coverBudgets += it },
                modifier = Modifier.testTag("stable-reflection"), onClick = {}) }
        }
        val initialHeight = compose.onNodeWithTag("stable-reflection").fetchSemanticsNode().boundsInRoot.height
        assertTrue("The independently measured cover budget must be reported", coverBudgets.isNotEmpty())
        val coverBudget = coverBudgets.last()
        fun assertStableCover() = assertEquals("Fitting the content below must not move the cover above",
            coverBudget, coverBudgets.last())
        compose.onNodeWithText(long).assertDoesNotExist()
        for (next in listOf(.01f, .25f, .5f, .99f)) {
            compose.runOnIdle { position.floatValue = next }
            val height = compose.onNodeWithTag("stable-reflection").fetchSemanticsNode().boundsInRoot.height
            assertTrue("The following content should make room for the taller incoming passage", height >= initialHeight)
            assertStableCover()
        }
        compose.runOnIdle { page.intValue = 1; position.floatValue = 1f }
        compose.waitForIdle()
        val longHeight = compose.onNodeWithTag("stable-reflection").fetchSemanticsNode().boundsInRoot.height
        assertTrue("A long passage must receive its measured space", longHeight > initialHeight)
        assertStableCover()
        for (next in listOf(.99f, .75f, .5f, .01f)) {
            compose.runOnIdle { position.floatValue = next }
            val height = compose.onNodeWithTag("stable-reflection").fetchSemanticsNode().boundsInRoot.height
            assertTrue("Fitting must stay within the two actual measured sizes", height >= initialHeight && height <= longHeight)
            assertStableCover()
        }
        compose.runOnIdle { page.intValue = 0; position.floatValue = 0f }
        compose.waitForIdle()
        val fittedHeight = compose.onNodeWithTag("stable-reflection").fetchSemanticsNode().boundsInRoot.height
        assertEquals("A short passage must not retain the tall passage's blank space", initialHeight, fittedHeight, .5f)
        assertStableCover()
    }

    @Test fun navigationClearanceUsesMeasuredOverlapWithoutReservingItTwice() {
        assertEquals(64f, homeNavigationOverlapPx(840f, 776f))
        assertEquals(0f, homeNavigationOverlapPx(770f, 776f))
        assertNull(homeNavigationOverlapPx(Float.NaN, 776f))
        assertNull(homeNavigationOverlapPx(840f, null))
    }

    @Test fun coverShrinksToKeepReflectionAndWrappedCitationAboveNavigation() {
        assertEquals(428f, homeRestingCoverHeight(660f, 560f, 200f, 32f), .01f)
        for (reflection in listOf(148f, 180f, 240f, 300f)) {
            val height = homeRestingCoverHeight(660f, 560f, reflection, 32f)
            assertTrue("Reflection and its full source must fit in the available viewport",
                height + reflection + 32f <= 660f)
        }
        assertEquals(560f, homeRestingCoverHeight(0f, 560f, 200f, 32f), .01f)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingTerrainMatteMatchesThePhotographedPrayerSummitAtSourceResolution() {
        val directory = File("../core/images/src/commonMain/composeResources/drawable")
        val photo = requireNotNull(BitmapFactory.decodeFile(File(directory, "home_cover_prayer_sunrise_lake.webp").path))
        val foreground = requireNotNull(BitmapFactory.decodeFile(File(directory, "home_cover_prayer_sunrise_lake_foreground.webp").path))
        try {
            assertEquals("The matte must not be rescaled independently of its photograph", photo.width, foreground.width)
            assertEquals(photo.height, foreground.height)
            // Reviewed source-image landmarks, independent of the old sampled contour.
            // These straddle the summit behind the word "at" in the reported screenshot.
            listOf(Triple(256, 573, 588), Triple(512, 531, 545), Triple(768, 617, 632)).forEach { (x, skyY, rockY) ->
                assertEquals("Sky must not occlude letters at source x=$x", 0, android.graphics.Color.alpha(foreground.getPixel(x, skyY)))
                assertEquals("Real rock must fully occlude letters at source x=$x", 255, android.graphics.Color.alpha(foreground.getPixel(x, rockY)))
            }
        } finally {
            photo.recycle()
            foreground.recycle()
        }
    }

    @Test fun engravingReadingUsesAnExactWholeVerseWithItsOwnCitation() {
        val directory = temporary.newFolder("engraving-source")
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir() = directory
        }
        val file = File(directory, "cdn_assets/databases/quran/quran_en.db")
        file.parentFile!!.mkdirs()
        val verse = "The Sovereign of mankind,"
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE surahs (id INTEGER, number INTEGER)")
            it.execSQL("CREATE TABLE ayahs (surah_id INTEGER, number_in_surah INTEGER, text TEXT)")
            it.execSQL("INSERT INTO surahs VALUES (1,114)")
            it.execSQL("INSERT INTO ayahs VALUES (1,1,?)", arrayOf("A long source verse that must not be cut into an invented shortened quotation. ".repeat(3)))
            it.execSQL("INSERT INTO ayahs VALUES (1,2,?)", arrayOf(verse))
        }
        assertEquals(HomeCoverSkyDetail(verse, "Quran 114:2", headlineMaxLines = 2),
            loadHomeReadingEngraving(context, 114, "en"))
        assertNull("Do not replace a missing source with a meaningless instruction",
            loadHomeReadingEngraving(context, 113, "en"))
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingIsClippedByTheArtworkSkylineWhileSwiping() {
        val page = mutableIntStateOf(0)
        val swipe = mutableFloatStateOf(0f)
        val showInk = mutableStateOf(true)
        val incomingMask = mutableStateOf(false)
        val verticalOffset = mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val scene = remember { HomeCoverSkyScene() }
                Box(Modifier.size(240.dp, 480.dp).testTag("skyline-scene")) {
                    HomeCoverArtworkImages(lowerPage = page.intValue, swipeProgress = swipe.floatValue,
                        useNightArtwork = false, skyScene = scene)
                    Box(Modifier.fillMaxSize().background(Color.Yellow.copy(alpha = .24f)))
                    if (showInk.value) {
                        // Solid ink makes the matte edge measurable without depending on a glyph.
                        Box(Modifier.fillMaxSize().offset { IntOffset(0, verticalOffset.intValue) }
                             .homeCoverForeground(scene, if (incomingMask.value) (page.intValue + 1) % 5 else page.intValue)
                             .background(Color.Magenta))
                    }
                }
            }
        }
        val file = temporary.newFile("skyline.png")
        fun sample(check: (android.graphics.Bitmap) -> Unit) {
            compose.onNodeWithTag("skyline-scene").captureRoboImage(file.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            val pixels = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
            try {
                check(pixels)
            } finally {
                pixels.recycle()
            }
        }
        val ink = android.graphics.Color.MAGENTA
        fun silhouette(pixels: android.graphics.Bitmap): List<Int> = List(pixels.width) { x ->
            (0 until pixels.height).first { y -> pixels.getPixel(x, y) != ink }
        }

        val skylines = (0..4).map { tile ->
            compose.runOnIdle { page.intValue = tile }
            var ridge = emptyList<Int>()
            sample { pixels ->
                ridge = silhouette(pixels)
                val center = ridge.subList(pixels.width / 5, pixels.width * 4 / 5)
                val skyFraction = center.min().toFloat() / pixels.height
                assertTrue("Tile $tile needs about one quarter sky, got $skyFraction", skyFraction in 0.22f..0.28f)
            }
            ridge
        }

        compose.runOnIdle {
            page.intValue = 1
            verticalOffset.intValue = -40
        }
        sample { pixels ->
            assertEquals("Scrolling the caption must keep the skyline in place", skylines[1], silhouette(pixels))
        }

        compose.runOnIdle { swipe.floatValue = .5f }
        var outgoingRidge = emptyList<Int>()
        sample { pixels ->
            val x = pixels.width / 2
            outgoingRidge = silhouette(pixels)
            val edge = outgoingRidge[x]
            assertEquals("The outgoing caption must follow only its own ridge", skylines[1][x].toFloat(), edge.toFloat(), 8f)
            assertEquals(ink, pixels.getPixel(x, edge - 3))
            assertNotEquals(ink, pixels.getPixel(x, edge + 3))
        }
        compose.runOnIdle { incomingMask.value = true }
        sample { pixels ->
            val incomingRidge = silhouette(pixels)
            assertTrue("The incoming caption must have its own matte, not the intersection of both mountains",
                incomingRidge.indices.any { incomingRidge[it] > outgoingRidge[it] + 4 })
        }

        compose.runOnIdle {
            page.intValue = 3
            swipe.floatValue = 0f
            verticalOffset.intValue = 0
            showInk.value = false
            incomingMask.value = false
        }
        sample { pixels ->
            listOf(.16f, .50f, .74f).forEach { fraction ->
                val x = (pixels.width * fraction).toInt()
                val mask = skylines[3][x]
                val photoEdge = (mask - 4..mask + 4).maxBy { y ->
                    android.graphics.Color.blue(pixels.getPixel(x, y - 2)) -
                        android.graphics.Color.blue(pixels.getPixel(x, y + 2))
                }
                assertTrue("The Qibla mask must follow the reframed photo at x=$x: mask=$mask, photo=$photoEdge",
                    kotlin.math.abs(mask - photoEdge) <= 3)
            }
        }
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun everyEngravingRisesAndSettlesSlightlyInsideItsOwnForeground() {
        val page = mutableIntStateOf(0)
        val offset = mutableFloatStateOf(-.85f)
        val showMask = mutableStateOf(false)
        val details = listOf(
            HomeCoverSkyDetail("Fajr began at 5:27 AM", "Dhuhr starts at 12:16 PM"),
            HomeCoverSkyDetail("0 of 5 completed", "Next to log · Fajr"),
            HomeCoverSkyDetail("Meccan revelation", "المسد"),
            HomeCoverSkyDetail("258° from true north", "1630 km to the Kaaba"),
            HomeCoverSkyDetail("Evening guidance", "Mercy and forgiveness"),
        )
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val scene = remember { HomeCoverSkyScene() }
                Box(Modifier.size(360.dp, 540.dp).testTag("foreground-reveal")) {
                    val drag = offset.floatValue
                    val tile = page.intValue
                    HomeCoverArtworkImages(
                        lowerPage = if (drag < 0f) (tile + 4) % 5 else tile,
                        swipeProgress = if (drag < 0f) 1f + drag else 0f,
                        useNightArtwork = false,
                        skyScene = scene,
                    )
                    if (showMask.value) {
                        Box(Modifier.fillMaxSize().homeCoverForeground(scene, tile).background(Color.Magenta))
                    } else {
                        Box(Modifier.fillMaxSize().homeCoverForeground(scene, tile).padding(top = 84.dp)) {
                            HomeForegroundEngraving(
                                detail = details[tile],
                                scene = scene,
                                page = tile,
                                pageOffset = { offset.floatValue },
                                opacity = ::homeCoverCopyOpacity,
                                swipeDirection = 1f,
                                maxBottomFromTextTop = 210.dp,
                            )
                        }
                    }
                }
            }
        }

        val file = temporary.newFile("foreground-reveal.png")
        details.forEachIndexed { index, detail ->
            compose.runOnIdle {
                page.intValue = index
                offset.floatValue = -.85f
                showMask.value = false
            }
            val lastLine = compose.onNodeWithText(requireNotNull(detail.supporting), useUnmergedTree = true)
            val entering = lastLine.getUnclippedBoundsInRoot().bottom.value
            compose.runOnIdle { offset.floatValue = -.4f }
            val halfway = lastLine.getUnclippedBoundsInRoot().bottom.value
            compose.runOnIdle { offset.floatValue = 0f }
            val settled = lastLine.getUnclippedBoundsInRoot()
            assertTrue("Tile $index must keep rising as it arrives: $entering, $halfway, $settled",
                entering > halfway && halfway > settled.bottom.value + 4f)
            compose.runOnIdle { offset.floatValue = -.4f }
            assertEquals("Tile $index must reverse its motion", halfway, lastLine.getUnclippedBoundsInRoot().bottom.value, 1f)

            compose.runOnIdle {
                offset.floatValue = 0f
                showMask.value = true
            }
            compose.onNodeWithTag("foreground-reveal").captureRoboImage(file.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            val pixels = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
            val left = settled.left.value.toInt()
            val right = settled.right.value.toInt()
            val highestEdge = (left until right).minOf { x ->
                (0 until pixels.height).first { y -> pixels.getPixel(x, y) != android.graphics.Color.MAGENTA }
            }
            pixels.recycle()
            val gap = highestEdge - settled.bottom.value
            assertTrue("Tile $index should tuck only its lower rim into the foreground: gap=$gap", gap in -10f..-5f)
        }
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingStartsCompletelyBehindTheMountainBeforeItRises() {
        val offset = mutableFloatStateOf(-.99f)
        val drawText = mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val scene = remember { HomeCoverSkyScene() }
                Box(Modifier.size(360.dp, 540.dp).testTag("mountain-reveal")) {
                    HomeCoverArtworkImages(lowerPage = 2, swipeProgress = 0f, useNightArtwork = false, skyScene = scene)
                    if (drawText.value) {
                        Box(Modifier.fillMaxSize().homeCoverForeground(scene).padding(top = 84.dp)) {
                            HomeForegroundEngraving(
                                detail = HomeCoverSkyDetail("Meccan revelation", "المسد"),
                                scene = scene,
                                page = 2,
                                pageOffset = { offset.floatValue },
                                opacity = { 1f }, // Measure concealment by the terrain itself.
                                swipeDirection = 1f,
                                maxBottomFromTextTop = 210.dp,
                            )
                        }
                    }
                }
            }
        }
        val file = temporary.newFile("mountain-reveal.png")
        fun capture(): IntArray {
            compose.onNodeWithTag("mountain-reveal").captureRoboImage(file.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
            return try {
                IntArray(bitmap.width * bitmap.height).also {
                    bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                }
            } finally {
                bitmap.recycle()
            }
        }

        val landscape = capture()
        compose.runOnIdle { drawText.value = true }
        assertArrayEquals("Even a wide headline must start fully hidden by the mountain", landscape, capture())
        compose.runOnIdle { offset.floatValue = -.25f }
        assertFalse("The text should be visible as it rises from the ridge", landscape.contentEquals(capture()))
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingWaitsBehindTheRidgeUntilItsHalfOfTheSwipeThenRisesGently() {
        val offset = mutableFloatStateOf(-.85f)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val scene = remember { HomeCoverSkyScene() }
                Box(Modifier.size(360.dp, 720.dp)) {
                    HomeCoverArtworkImages(lowerPage = 2, swipeProgress = 0f,
                        useNightArtwork = false, skyScene = scene)
                    HomeCoverSkyEngravings(
                        information = HomeCoverSkyInformation(readingSurahName = "An-Nas",
                            readingInsight = HomeCoverSkyDetail("The Lord of mankind", "Quran 114:1", headlineMaxLines = 2)),
                        scene = scene,
                        coverHeight = 720.dp,
                        currentPage = 2,
                        pageOffset = { page -> homeSwipePageOffset(2f + offset.floatValue, page) },
                        opacity = ::homeCoverCopyOpacity,
                        swipeDirection = 1f,
                    )
                }
            }
        }
        val headline = compose.onNodeWithText("The Lord of mankind", useUnmergedTree = true)
        fun top() = headline.getUnclippedBoundsInRoot().top.value
        val hidden = top()
        compose.runOnIdle { offset.floatValue = -.5f }
        assertEquals("The incoming caption must not rise during the outgoing caption's half", hidden, top(), .5f)
        compose.runOnIdle { offset.floatValue = -.25f }
        val rising = top()
        assertTrue("The caption must rise during its visible half", rising < hidden)
        compose.runOnIdle { offset.floatValue = 0f }
        val settled = top()
        assertTrue("The caption must keep rising to its resting position", settled < rising)
        compose.runOnIdle { offset.floatValue = -.25f }
        assertEquals("Cancelling the swipe must retrace the same gentle reveal", rising, top(), .5f)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingShowsOpaqueGlyphsAsItsOwnMountainRevealsThemDuringTheCrossfade() {
        val position = mutableFloatStateOf(2.5f)
        val applyMask = mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val scene = remember { HomeCoverSkyScene() }
                Box(Modifier.size(393.dp, 852.dp).testTag("complete-ridge-reveal")) {
                    val lower = position.floatValue.toInt()
                    HomeCoverArtworkImages(lowerPage = lower, swipeProgress = position.floatValue - lower,
                        useNightArtwork = false, skyScene = scene)
                    // A uniform surface isolates glyph opacity from the crossfading photos,
                    // while keeping their real skyline geometry and different layout origins.
                    Box(Modifier.fillMaxSize().background(Color.White))
                    Box(Modifier.padding(top = 80.dp).size(393.dp, 588.dp)) {
                        HomeCoverSkyEngravings(
                            information = HomeCoverSkyInformation(qiblaBearing = 258.0),
                            scene = if (applyMask.value) scene else null,
                            coverHeight = 588.dp,
                            currentPage = 3,
                            pageOffset = { page -> homeSwipePageOffset(position.floatValue, page) },
                            opacity = ::homeCoverCopyOpacity,
                            swipeDirection = 1f,
                        )
                    }
                }
            }
        }
        val output = File("build/outputs/home-reveal-regression").apply { mkdirs() }
        fun frame(name: String): IntArray {
            val file = File(output, "$name.png")
            compose.onNodeWithTag("complete-ridge-reveal").captureRoboImage(file.absolutePath,
                roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
            return try {
                IntArray(bitmap.width * bitmap.height).also {
                    bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                }
            } finally { bitmap.recycle() }
        }
        fun ink(pixels: IntArray) = pixels.count { android.graphics.Color.red(it) < 250 }
        fun darkest(pixels: IntArray) = pixels.minOf { android.graphics.Color.red(it) }
        val hidden = frame("hidden")
        assertEquals("The caption starts completely behind its own ridge", 0, ink(hidden))
        compose.runOnIdle { position.floatValue = 2.8f }
        val rising = frame("rising")
        assertTrue("The mountain must expose visible glyphs during the swipe", ink(rising) > 0)
        compose.runOnIdle { position.floatValue = 3f }
        val settled = frame("settled")
        assertTrue("More of the caption must become visible as it rises", ink(settled) > ink(rising))
        assertEquals("Visible glyphs must retain their opacity instead of fading above the ridge",
            darkest(settled).toFloat(), darkest(rising).toFloat(), 4f)
        compose.runOnIdle { applyMask.value = false }
        val unmasked = frame("unmasked-reference")
        val visibleInk = ink(settled).toFloat() / ink(unmasked)
        assertTrue("Most of the caption must remain readable at rest: visible=$visibleInk", visibleInk >= .90f)
        compose.runOnIdle { applyMask.value = true }
        compose.runOnIdle { position.floatValue = 2.8f }
        assertArrayEquals("Reversing the swipe must retrace the exact same reveal", rising, frame("reversed"))
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingStaysAgainstTheRidgeWhenLiveTurningInstructionsChange() {
        val heading = mutableStateOf(20.0)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                val scene = remember { HomeCoverSkyScene() }
                Box(Modifier.size(360.dp, 720.dp)) {
                    HomeCoverArtworkImages(lowerPage = 3, swipeProgress = 0f,
                        useNightArtwork = false, skyScene = scene)
                    HomeCoverSkyEngravings(
                        information = HomeCoverSkyInformation(qiblaBearing = 258.0, qiblaHeading = heading.value),
                        scene = scene, coverHeight = 720.dp, currentPage = 3,
                        pageOffset = { page -> homeSwipePageOffset(3f, page) },
                        opacity = ::homeCoverCopyOpacity, swipeDirection = 1f,
                    )
                }
            }
        }
        val supporting = compose.onNodeWithText("Keep your phone flat", useUnmergedTree = true)
        val restingBottom = supporting.getUnclippedBoundsInRoot().bottom.value
        for (next in listOf(21.0, 22.0, 250.0, 258.0)) {
            compose.runOnIdle { heading.value = next }
            assertEquals("A new heading must not reset the unchanged supporting line's measured width",
                restingBottom, supporting.getUnclippedBoundsInRoot().bottom.value, .5f)
        }
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingNeverExceedsTwoLinesAndFitsTypicalHeadlines() {
        val headline = "258° from true north"
        val supporting = "Makkah is 1630 km away from your current location"
        val standalone = "A longer reflection headline with enough words for more than two lines"
        val availableWidth = mutableIntStateOf(329)
        val detail = mutableStateOf(HomeCoverSkyDetail(headline, supporting))
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                Box(Modifier.size(availableWidth.intValue.dp, 140.dp)) {
                    HomeCoverEngraving(detail.value)
                }
            }
        }

        fun textLayout(text: String): TextLayoutResult {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            return results.single()
        }
        val fittedHeadline = textLayout(headline)
        assertEquals(1, fittedHeadline.lineCount)
        assertFalse("A typical headline should fit in full on a phone", fittedHeadline.isLineEllipsized(0))
        assertTrue("The engraving should stay compact on a phone",
            fittedHeadline.layoutInput.style.fontSize.value in 16f..23f)
        assertTrue(textLayout(supporting).layoutInput.style.fontSize.value in 13f..14f)
        assertEquals(1, textLayout(supporting).lineCount)

        compose.runOnIdle { availableWidth.intValue = 180 }
        assertEquals(1, textLayout(headline).lineCount)
        assertEquals(1, textLayout(supporting).lineCount)

        compose.runOnIdle { detail.value = HomeCoverSkyDetail(standalone) }
        assertEquals(2, textLayout(standalone).lineCount)
    }

    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    @Test fun engravingKeepsTheSkysColorAtRestAndWhileFading() {
        val sky = mutableStateOf(Color(0xFFE0B578))
        val fade = mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            MaterialTheme {
                Box(Modifier.size(160.dp, 72.dp).background(sky.value).testTag("engraving-sky"),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    HomeCoverEngraving(
                        HomeCoverSkyDetail("H"),
                        drawOpacity = { fade.floatValue },
                    )
                }
            }
        }

        fun brightness(pixel: Int): Int = android.graphics.Color.red(pixel) +
            android.graphics.Color.green(pixel) + android.graphics.Color.blue(pixel)
        fun warmth(pixel: Int): Float = (android.graphics.Color.red(pixel) -
            android.graphics.Color.blue(pixel)).toFloat() / brightness(pixel)

        val file = temporary.newFile("engraving-sky.png")
        for (backdrop in listOf(Color(0xFFE0B578), Color(0xFF4E6F9C))) {
            for (opacity in listOf(0f, .5f, 1f)) {
                compose.runOnIdle {
                    sky.value = backdrop
                    fade.floatValue = opacity
                }
                compose.onNodeWithTag("engraving-sky").captureRoboImage(file.absolutePath,
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
                val pixels = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
                val width = pixels.width
                val height = pixels.height
                val argb = IntArray(width * height)
                pixels.getPixels(argb, 0, width, 0, 0, width, height)
                pixels.recycle()

                val background = backdrop.toArgb()
                if (opacity == 0f) {
                    assertTrue("A hidden engraving must leave every pixel untouched", argb.all { it == background })
                    continue
                }
                val face = argb.minBy(::brightness)
                val shade = brightness(face).toFloat() / brightness(background)
                assertTrue("The inner shadow must darken the sky at alpha $opacity: $shade",
                    shade in (1f - opacity * .70f)..(1f - opacity * .23f))
                assertEquals("The engraving must take its color from the sky at alpha $opacity",
                    warmth(background), warmth(face), .055f)
                val centerStroke = List(height) { y -> brightness(argb[y * width + width / 2]) }
                val darkEdge = centerStroke.indices.minBy { centerStroke[it] }
                val litEdge = centerStroke.indices.maxBy { centerStroke[it] }
                assertTrue("The lower edge of the recess should reflect light",
                    centerStroke[litEdge] > brightness(background) + 3)
                assertTrue("The middle bar should have a shadow above its lit edge", darkEdge < litEdge)
            }
        }
    }

    @Test fun brightSkyIsDarkenedOnlyWhereHeaderNeedsReadableWhiteInk() {
        compose.setContent {
            Box(Modifier.size(256.dp).background(Color.White).testTag("header-contrast")) {
                Box(Modifier.fillMaxSize().background(homeHeaderArtworkScrim()))
            }
        }
        val file = temporary.newFile("header.png")
        compose.onNodeWithTag("header-contrast").captureRoboImage(file.absolutePath,
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val pixels = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        assertTrue(android.graphics.Color.red(pixels.getPixel(5, 5)) < 102)
        assertTrue(android.graphics.Color.red(pixels.getPixel(5, (pixels.height * .39f).toInt())) < 120)
        assertTrue(android.graphics.Color.red(pixels.getPixel(5, pixels.height - 2)) > 242)
        pixels.recycle()
    }

    @Test fun readingReflectionRejectsOtherSurahsAndUnrelatedDua() {
        assertTrue(homeReflectionMatchesReading(2, 99, NowNudgeKnowledgeTarget.QuranAyah(99, 4)))
        assertFalse(homeReflectionMatchesReading(2, 99, NowNudgeKnowledgeTarget.QuranAyah(18, 1)))
        assertFalse(homeReflectionMatchesReading(2, 99, NowNudgeKnowledgeTarget.Hadith("Bukhari", "bukhari.db", 1)))
    }

    @Test fun passageAndCitationAreNotCutToOneLineOrNinetySixCharacters() {
        val body = "A source-backed passage should remain fully readable rather than disappearing behind an ellipsis. " +
            "The complete passage stays available as the user scrolls the Home feed."
        val reference = "A complete source reference with its collection name, book title, narration number and citation details"
        val candidate = NowNudgeKnowledgeCandidate(
            DeenlyNudge(id = "long-source", action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                label = "A grounded passage", supportingText = body, sourceLabel = reference),
            NowNudgeKnowledgeTarget.QuranAyah(99, 4), "quran-99-4", "quran", "Az-Zalzalah", 1f,
        )
        assertEquals(body, homeEvidencePreview(body))
        compose.setContent {
            MaterialTheme { HomeReflectionPrompt(focusedPage = 2, readingSurahNumber = 99,
                generatedInsights = mapOf(2 to candidate), onClick = {}) }
        }
        compose.onNodeWithText(body).assertExists()
        compose.onNodeWithText(reference).assertExists()
    }

    @Test fun readingProviderOnlyLoadsTheRequestedSurah() = runTest {
        val exact = GroundedKnowledgeSource("quran-99-4", "quran", "Quran 99:4", "Az-Zalzalah",
            "On that Day it will report its news.", NowNudgeKnowledgeTarget.QuranAyah(99, 4))
        val loader = object : GroundedKnowledgeSourceLoader {
            override suspend fun load(date: LocalDate, variation: Int): GroundedKnowledgeSource? =
                error("Daily reading must not draw from the unrelated general pool")
            override suspend fun quranSurah(surahNumber: Int): GroundedKnowledgeSource {
                assertEquals(99, surahNumber)
                return exact
            }
        }
        val provider = NowNudgeKnowledgeProvider(loader, KnowledgeDecisionGenerator { _, _ -> null })
        val candidate = provider.load(LocalDate.of(2026, 11, 23), requiredSurahNumber = 99)
        assertEquals(exact.target, candidate?.target)
        assertEquals(exact.sourceText, candidate?.nudge?.supportingText)
    }

    @Test fun readingPlaceholderMovesTheLocationRowGraduallyInBothDirections() {
        val loading = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme {
                Column {
                    HomeReadingRecommendations(
                        day = "2026-12-22", page = if (loading.value) 1 else 0,
                        candidates = emptyMap(), additionalRecommendations = emptyList(),
                        readingSurahNumber = 1, translationLanguage = "en", preparing = loading.value,
                        loadingMore = false, isScrolling = { false }, cardOutset = 16.dp, onOpen = {},
                    )
                    Box(Modifier.size(52.dp).testTag("location"))
                }
            }
        }
        fun top() = compose.onNodeWithTag("location").fetchSemanticsNode().boundsInRoot.top
        val start = top()
        compose.runOnIdle { loading.value = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(160)
        val entering = top()
        compose.mainClock.advanceTimeBy(450)
        val loaded = top()
        assertTrue("$start -> $entering -> $loaded", entering > start && entering < loaded)
        compose.runOnIdle { loading.value = false }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(160)
        val leaving = top()
        assertTrue("$loaded -> $leaving -> $start", leaving > start && leaving < loaded)
        compose.mainClock.advanceTimeBy(450)
        assertEquals(start, top(), 1f)
    }

    @Test fun furtherReadingRowsUseAvailableWidthAndShowLongerExcerpts() {
        val shortTitleExcerpt = "Those who are mindful of their prayer make time for it and keep returning to it " +
            "throughout their day. They remember what matters even when the rest of their day is busy."
        val first = NowNudgeKnowledgeCandidate(
            DeenlyNudge(id = "short-reading", action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                label = "Short", supportingText = shortTitleExcerpt),
            NowNudgeKnowledgeTarget.QuranAyah(107, 4), "quran-107-4", "Quran", "Reading", 1f,
        )
        val topic = "A longer heading for a hadith about the regular practice of prayer"
        val second = first.copy(
            nudge = first.nudge.copy(id = "long-reading", supportingText =
                "A more detailed excerpt that takes two lines on Home before the source opens. ".repeat(3)),
            target = NowNudgeKnowledgeTarget.Hadith("Sunan Abu Dawud", "sunan_abu_dawud.db", 100),
            sourceId = "hadith-100",
            topic = topic,
        )
        var opened: NowNudgeKnowledgeCandidate? = null
        // Native Hadith rows render the complete inline passage, not the old
        // chapter heading. Keep this test about width, wrapping and navigation.
        val renderedHadithPassage = requireNotNull(homePreviewText(second.target, second.nudge.supportingText.orEmpty(), "en"))
        compose.setContent {
            MaterialTheme {
                HomeReadingRecommendations(
                    day = "2026-12-04",
                    page = 0, candidates = emptyMap(), additionalRecommendations = listOf(first, second),
                    readingSurahNumber = 107, translationLanguage = "en", preparing = false, loadingMore = false,
                    isScrolling = { false }, cardOutset = 0.dp,
                    onOpen = { opened = it },
                )
            }
        }
        fun nativeText(text: String, id: Int? = null): android.widget.TextView {
            var result: android.widget.TextView? = null
            val matcher = androidx.test.espresso.matcher.ViewMatchers.withText(text)
            androidx.test.espresso.Espresso.onView(if (id == null) matcher else org.hamcrest.Matchers.allOf(
                matcher, androidx.test.espresso.matcher.ViewMatchers.withId(id)))
                .check { view, error ->
                    if (error != null) throw error
                    result = view as android.widget.TextView
                }
            return requireNotNull(result)
        }
        fun row(view: android.view.View): com.google.android.material.listitem.ListItemLayout {
            var parent = view.parent
            while (parent !is com.google.android.material.listitem.ListItemLayout) parent = parent.parent
            return parent
        }
        val firstTitle = nativeText("Surah Al-Maun")
        val secondTitle = nativeText(renderedHadithPassage)
        assertTrue(row(secondTitle).height >= row(firstTitle).height)
        assertEquals(3, firstTitle.maxLines)
        val source = nativeText("Quran", com.starception.submission.R.id.reading_source)
        val reference = nativeText("107:4")
        val sourcePosition = IntArray(2).also(source::getLocationOnScreen)
        val referencePosition = IntArray(2).also(reference::getLocationOnScreen)
        assertEquals(sourcePosition[1], referencePosition[1])
        assertTrue(sourcePosition[0] + source.width <= referencePosition[0])
        val card = row(firstTitle)
        val cardPosition = IntArray(2).also(card::getLocationOnScreen)
        assertEquals(sourcePosition[0] - cardPosition[0],
            cardPosition[0] + card.width - referencePosition[0] - reference.width)
        val excerpt = nativeText(shortTitleExcerpt)
        val titlePosition = IntArray(2).also(firstTitle::getLocationOnScreen)
        val excerptPosition = IntArray(2).also(excerpt::getLocationOnScreen)
        assertEquals(titlePosition[0], excerptPosition[0])
        assertTrue(excerpt.lineCount in 3..6)
        assertEquals(6, excerpt.maxLines)
        androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(renderedHadithPassage))
            .perform(androidx.test.espresso.action.ViewActions.click())
        compose.runOnIdle { assertEquals(second, opened) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun homeLayoutWaitsThroughTheDragToFlingHandoff() = runTest {
        val scrolling = mutableStateOf(true)
        var applied = false
        launch {
            awaitHomeLayoutIdle(isScrolling = { scrolling.value })
            applied = true
        }
        runCurrent()
        scrolling.value = false
        Snapshot.sendApplyNotifications()
        runCurrent()
        advanceTimeBy(40)
        scrolling.value = true
        Snapshot.sendApplyNotifications()
        advanceTimeBy(200)
        assertFalse(applied)
        scrolling.value = false
        Snapshot.sendApplyNotifications()
        advanceTimeBy(101)
        assertTrue(applied)
    }

    @Test fun dailyReflectionShowsOnlyTheAssignedQuranReadingWhenAHadithIsAvailable() {
        val directory = temporary.newFolder("daily-reflection-home")
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir() = directory
        }
        val file = File(directory, "cdn_assets/databases/quran/quran_bn.db")
        file.parentFile!!.mkdirs()
        val ayah = "নির্ধারিত কুরআন পাঠ"
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE surahs (id INTEGER, number INTEGER)")
            it.execSQL("CREATE TABLE ayahs (surah_id INTEGER, number_in_surah INTEGER, text TEXT)")
            it.execSQL("INSERT INTO surahs VALUES (1,99)")
            it.execSQL("INSERT INTO ayahs VALUES (1,1,?)", arrayOf(ayah))
        }
        val source = NowNudgeKnowledgeTarget.Hadith("Sunan Abu Dawud", "sunan_abu_dawud.db", 100)
        val excerpt = "Recite the Quran with care."
        val candidate = NowNudgeKnowledgeCandidate(
            DeenlyNudge(id = "reflection-source", action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                label = "Recitation", supportingText = excerpt),
            source, "hadith-100", "Sunan Abu Dawud", "Recitation", 1f,
        )
        var opened = false
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme {
                    HomeReflectionPrompt(
                        focusedPage = 2, readingSurahNumber = 99, translationLanguage = "bn",
                        generatedInsights = mapOf(2 to candidate), onClick = { opened = true },
                    )
                }
            }
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText(ayah).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(excerpt).assertDoesNotExist()
        compose.onNodeWithText("Sunan Abu Dawud").assertDoesNotExist()
        compose.onNodeWithText(ayah).performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test fun bengaliSelectionReplacesCachedEnglishSourceTextOnHome() {
        val directory = temporary.newFolder("translated-home")
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir() = directory
        }
        val file = File(directory, "cdn_assets/databases/quran/quran_bn.db")
        file.parentFile!!.mkdirs()
        val bengali = "বাংলা উৎসের লেখা"
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("CREATE TABLE surahs (id INTEGER, number INTEGER)")
            it.execSQL("CREATE TABLE ayahs (surah_id INTEGER, number_in_surah INTEGER, text TEXT)")
            it.execSQL("INSERT INTO surahs VALUES (1,99)")
            it.execSQL("INSERT INTO ayahs VALUES (1,4,?)", arrayOf(bengali))
        }
        val english = "On that Day it will report its news."
        val candidate = NowNudgeKnowledgeCandidate(
            DeenlyNudge(id = "translated-source", action = DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                label = "A grounded passage", supportingText = english, sourceLabel = "Quran 99:4"),
            NowNudgeKnowledgeTarget.QuranAyah(99, 4), "quran-99-4", "quran", "Az-Zalzalah", 1f,
        )
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme { HomeReflectionPrompt(focusedPage = 2, readingSurahNumber = 99,
                    translationLanguage = "bn", generatedInsights = mapOf(2 to candidate), onClick = {}) }
            }
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText(bengali).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(english).assertDoesNotExist()
        compose.onNodeWithText("কুরআন ৯৯:৪").assertExists()
    }
}
