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

    @Test fun exportedNetworkMatchesTrainingRuntime() {
        assertEquals(.000019502f, PettingNetwork.bundled.playfulScore(50f, 1f, 15f), .000001f)
        assertEquals(.9999234f, PettingNetwork.bundled.playfulScore(150f, 6f, 18f), .000001f)
    }

    @Test fun downloadedWeightsApplyToNewTouchesAndDeletionRestoresOfflineModel() {
        val cat = ValleyCatState()
        val started = Gesture(0, cat.network)
        val zeros = List(31) { 0f }
        cat.updatePettingModel("""{"cat_petting_v1":$zeros}""")
        val next = Gesture(0, cat.network)
        for (gesture in listOf(started, next)) {
            gesture.move(10f, 0f, 120)
            gesture.move(-10f, 0f, 240)
            gesture.move(10f, 0f, 360)
        }
        assertTrue(started.playfulScore > .9f)
        assertEquals(.5f, next.playfulScore)
        cat.updatePettingModel(null)
        assertEquals(PettingNetwork.bundled, cat.network)
    }

    @Test fun invalidDownloadsFallBackToBundledWeights() {
        val cat = ValleyCatState()
        for (payload in listOf(
            "", "broken", """{"cat_petting_v1":[1]}""",
            BUNDLED_PETTING_MODEL.replace("_v1", "_v2"),
            BUNDLED_PETTING_MODEL.replaceFirst("[", "[1e90,"),
            BUNDLED_PETTING_MODEL.replaceFirst(Regex("""\[.*?,"""), "[999,"),
            BUNDLED_PETTING_MODEL + " ".repeat(CatPettingAsset.MAX_BYTES),
        )) {
            cat.updatePettingModel(BUNDLED_PETTING_MODEL)
            assertTrue(cat.network !== PettingNetwork.bundled)
            cat.updatePettingModel(payload)
            assertEquals(PettingNetwork.bundled, cat.network)
        }
    }

    @Test fun modelRespondsToTempoAndForgetsOlderMovements() {
        val gesture = Gesture(0)
        var time = 0L
        var x = 10f
        fun stroke(delay: Long) {
            time += delay
            assertEquals(Action.STROKE, gesture.move(x, 0f, time))
            x = -x
        }
        repeat(2) { stroke(120) }
        assertEquals(0f, gesture.playfulScore)
        stroke(120)
        assertTrue(gesture.playfulScore > .9f)
        val cat = CatPettingModel()
        assertEquals(Mood.PLAYFUL, cat.pet(Touch.STROKE, time, .3f, gesture.playfulScore).mood)
        repeat(5) { stroke(480) }
        assertTrue(gesture.playfulScore < .2f)
        assertEquals(Mood.RELAXED, cat.pet(Touch.STROKE, time, .3f, gesture.playfulScore).mood)
        assertEquals(0f, Gesture(time).playfulScore)
    }
}
