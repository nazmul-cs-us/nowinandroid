package com.starception.submission.feature.prayertimes

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w393dp-h852dp", sdk = [35])
class HomeSwipeTextTest {
    @get:Rule val compose = createComposeRule()

    @Test fun adjacentTextNeverOverlapsEvenAcrossTheWrapOrDuringAReversal() {
        for (page in 0..4) for (step in 0..100) {
            val position = page + step / 100f
            val outgoing = homeSwipeTextOpacity(homeSwipePageOffset(position, page))
            val incoming = homeSwipeTextOpacity(homeSwipePageOffset(position, (page + 1) % 5))
            assertEquals("Readable sentences must not be drawn on top of each other", 0f, outgoing * incoming, .0001f)
            assertTrue(outgoing in 0f..1f && incoming in 0f..1f)
            assertEquals(outgoing, homeSwipeTextOpacity(-homeSwipePageOffset(position, page)), .0001f)
        }
        assertEquals(1f, homeSwipeTextOpacity(0f), 0f)
        assertEquals(0f, homeSwipeTextOpacity(.5f), 0f)
        assertEquals(0f, homeSwipeTextOpacity(1f), 0f)
    }

    @Test fun captionRowsStayAnchoredWhileSwipingCancellingAndWrapping() = assertAnchoredRows(1f)

    @Test fun wrappedCaptionsAlsoStayAnchoredAtLargeTextSizes() = assertAnchoredRows(1.6f)

    @Test fun fadeUsesTheFullSwipeInsteadOfReachingFullOpacityEarly() {
        assertTrue(homeSwipeTextOpacity(.1f) < .99f)
        assertEquals(.5f, homeSwipeTextOpacity(.25f), .001f)
        assertTrue(homeSwipeTextOpacity(.4f) < .1f)
    }

    @Test fun textProgressTakesTheShortWayAcrossWrapsAndReversals() {
        assertEquals(5.1f, homeTextPositionTarget(4.9f, .1f, 4.9f), .001f)
        assertEquals(-.1f, homeTextPositionTarget(.1f, 4.9f, .1f), .001f)
        assertEquals(4.9f, homeTextPositionTarget(.1f, 4.9f, 5.1f), .001f)
        assertEquals(0f, homeTextPositionTarget(.4f, 0f, .4f), .001f)
        for (page in 0..4) for (turn in -5..5) {
            assertEquals(homeSwipePageOffset(.2f, page), homeSwipePageOffset(.2f + turn * 5, page), .001f)
        }
    }

    @Test fun aFastFlickFadesGentlyAndCanBeReversedWithoutSnapping() {
        val raw = mutableFloatStateOf(0f)
        var displayed = 0f
        compose.setContent {
            val position by rememberHomeTextPosition { raw.floatValue }
            val framePosition = position
            SideEffect { displayed = framePosition }
            Box(Modifier.size(1.dp))
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { raw.floatValue = 1f }
        repeat(3) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(96)
        compose.waitForIdle()
        assertTrue("Text must soften an instantaneous pager jump; displayed=$displayed", displayed > 0f && displayed < 1f)
        assertTrue("The next sentence must not suddenly become fully opaque",
            homeSwipeTextOpacity(homeSwipePageOffset(displayed, 1)) < .95f)
        val beforeReverse = displayed
        compose.runOnIdle { raw.floatValue = 0f }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        assertTrue("Reversing must not snap directly to the starting page", displayed > 0f)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        assertEquals(0f, displayed, .001f)
        assertTrue(beforeReverse > 0f)
        compose.mainClock.autoAdvance = true
    }

    @Test fun reflectionHeightComesFromTheActualPageMeasurementsIncludingTheWrap() {
        val heights = mapOf(0 to 83, 1 to 417, 2 to 216, 3 to 112, 4 to 289)
        heights.forEach { (page, measured) ->
            assertEquals(measured.toFloat(), homeReflectionBodyHeight(page.toFloat(), heights)!!, .001f)
            assertEquals(measured.toFloat(), homeReflectionBodyHeight(page + 5f, heights)!!, .001f)
        }
        assertEquals(83f, homeReflectionBodyHeight(5f, heights)!!, .001f)
        assertEquals(289f, homeReflectionBodyHeight(-1f, heights)!!, .001f)
    }

    @Test fun contentFitsBeforeItBecomesVisibleAndReversalsRetraceTheSameHeight() {
        val heights = mapOf(0 to 83, 1 to 417, 2 to 216, 3 to 112, 4 to 289)
        for (page in 0..4) for (step in 0..100) {
            val position = page + step / 100f
            val height = homeReflectionBodyHeight(position, heights)!!
            val from = heights.getValue(page).toFloat()
            val to = heights.getValue((page + 1) % 5).toFloat()
            assertTrue(height >= minOf(from, to) - .001f && height <= maxOf(from, to) + .001f)
            if (homeSwipeTextOpacity(homeSwipePageOffset(position, page)) > 0f)
                assertTrue("Outgoing copy must never be clipped", height >= from - .001f)
            if (homeSwipeTextOpacity(homeSwipePageOffset(position, (page + 1) % 5)) > 0f)
                assertTrue("Incoming copy must have its full space before appearing", height >= to - .001f)
            assertEquals(height, homeReflectionBodyHeight(position + 5f, heights)!!, .01f)
        }
    }

    private fun assertAnchoredRows(fontScale: Float) {
        val page = mutableIntStateOf(0)
        val position = mutableFloatStateOf(0f)
        val captions = listOf(
            HomeSwipeCaption("PRAYER NOW", "Make time for Isha", "Today's prayer times"),
            HomeSwipeCaption("TODAY'S READING", "Read Al-Mu'minun", "Surah 23 · today's ayahs"),
            HomeSwipeCaption("QIBLA", "Find the Qibla", "Live compass toward Makkah"),
            HomeSwipeCaption("TODAY'S SALAH", "Hadith for Maghrib", "Read a narration for this prayer"),
            HomeSwipeCaption("AI SUGGESTED", "A verified reading", "Quran, Hadith or dua for this moment"),
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                MaterialTheme {
                    Box(Modifier.size(320.dp, 500.dp)) {
                        HomeSwipeCaptions(captions, page.intValue,
                            pageOffset = { homeSwipePageOffset(position.floatValue, it) },
                            eyebrowStyle = TextStyle(fontSize = 11.sp, lineHeight = 16.sp),
                            titleStyle = TextStyle(fontSize = 26.sp, lineHeight = 32.sp),
                            detailStyle = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth())
                    }
                }
            }
        }
        fun centers(index: Int) = listOf(captions[index].eyebrow, captions[index].title, captions[index].detail)
            .map { text ->
                val bounds = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
                (bounds.top.value + bounds.bottom.value) / 2f
            }
        val initial = centers(0)
        for (index in listOf(0, 1, 2, 3, 4, 0)) {
            compose.runOnIdle { page.intValue = index; position.floatValue = index.toFloat() }
            initial.zip(centers(index)).forEach { (before, after) -> assertEquals(before, after, .5f) }
            compose.runOnIdle { position.floatValue = index + .3f }
            initial.zip(centers(index)).forEach { (before, during) -> assertEquals(before, during, .5f) }
            compose.runOnIdle { position.floatValue = index.toFloat() }
            initial.zip(centers(index)).forEach { (before, restored) -> assertEquals(before, restored, .5f) }
        }
    }
}
