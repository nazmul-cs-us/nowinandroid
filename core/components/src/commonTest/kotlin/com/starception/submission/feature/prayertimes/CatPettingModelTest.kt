package com.starception.submission.feature.prayertimes

import com.starception.submission.feature.prayertimes.CatPettingModel.Gesture
import com.starception.submission.feature.prayertimes.CatPettingModel.Gesture.Action
import com.starception.submission.feature.prayertimes.CatPettingModel.Mood
import com.starception.submission.feature.prayertimes.CatPettingModel.Touch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatPettingModelTest {
    @Test fun comfortBuildsAndFades() {
        val cat = CatPettingModel()
        val first = cat.pet(Touch.TAP, 0, 0f)
        assertEquals(Mood.CURIOUS, first.mood)
        assertEquals(Mood.RELAXED, cat.pet(Touch.HOLD, 600, -.5f).mood)
        val settled = cat.pet(Touch.STROKE, 900, .5f)
        assertEquals(Mood.CONTENT, settled.mood)
        assertTrue(settled.lingerMs > first.lingerMs)
        repeat(20) { cat.pet(Touch.STROKE, 1200L + it * 200, 0f) }
        assertEquals(1f, cat.pet(Touch.TAP, 5500, 0f).comfort)
        assertEquals(first, cat.pet(Touch.TAP, 25_000, 0f))
    }

    @Test fun repeatedStrokesFollowTheHandAndIgnoreJitter() {
        val gesture = Gesture(0)
        assertEquals(Action.WAIT, gesture.move(1f, 1f, 20))
        assertEquals(Action.STROKE, gesture.move(12f, 2f, 140))
        assertEquals(Action.TRACK, gesture.move(11f, 2f, 260))
        assertEquals(Action.STROKE, gesture.move(-12f, 0f, 320))
        val cat = CatPettingModel()
        assertEquals(-1f, cat.pet(Touch.STROKE, 140, -1.5f).lean)
        assertEquals(1f, cat.pet(Touch.STROKE, 320, 1.2f).lean)
    }

    @Test fun scrollSwipeAndLargeDragsPassThrough() {
        assertEquals(Action.PASS, Gesture(0).move(2f, 10f, 120))
        assertEquals(Action.PASS, Gesture(0).move(-9f, 0f, 25))
        assertEquals(Action.PASS, Gesture(0).move(40f, 0f, 200))
    }
}
