package com.starception.submission.ml

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SarmShadowModelTest {
    private val json = """{"format":"sarm_shadow_v1","labels":["ST","STB","STP"],"trees":[{"left":[1,-1,-1],"right":[2,-1,-1],"feature":[0,-2,-2],"threshold":[5,-2,-2],"values":[[1,1,0],[1,0,0],[0,1,0]]}]}"""

    private fun sample(index: Int) = SalahDataSample(
        1_000L + index * 100, "s", SalahPosture.NOT_PRAYING,
        FloatArray(5) { index.toFloat() }, FloatArray(5) { -2f }, FloatArray(5) { 3f },
        FloatArray(5), FloatArray(5), FloatArray(5), 0f, 0f, 9.8f, 0f,
    )

    @Test fun forestUsesTreeSplitsAndClassProbabilities() {
        val model = SarmShadowModel.parse(JSONObject(json))
        assertEquals("ST", model.predict(floatArrayOf(1f, 0f, 0f)).label)
        assertEquals("STB", model.predict(floatArrayOf(9f, 0f, 0f)).label)
        assertEquals(1.0, model.predict(floatArrayOf(9f, 0f, 0f)).confidence, 0.0)
    }

    @Test fun twelveSecondWindowsOverlapByHalfAndResetOnGap() {
        val stream = SarmFeatureStream()
        val outputs = (0 until 180).mapNotNull { stream.add(sample(it)) }
        assertEquals(2, outputs.size)
        assertEquals(119f, outputs[0].maxX, 0f)
        assertEquals(179f, outputs[1].maxX, 0f)
        assertNull(stream.add(sample(200)))
    }

    @Test fun shadowModelCannotChangeAutomaticRecognitionResults() {
        val shadow = AutomaticSalahRecognition(false, sarmShadowModel = SarmShadowModel.parse(JSONObject(json)))
        val original = AutomaticSalahRecognition(false)
        repeat(180) { i ->
            val input = sample(i)
            assertEquals(original.process(input, SalahPosture.QIYAM, .9f), shadow.process(input, SalahPosture.QIYAM, .9f))
        }
        assertTrue(shadow.diagnosticSummary().contains("sarm_shadow=STB:"))
        assertEquals(original.completedRakahs, shadow.completedRakahs)
    }

    @Test fun debugFeaturesRunWithoutWeightsAndExpireAfterGap() {
        val recognition = AutomaticSalahRecognition(false)
        repeat(120) { recognition.process(sample(it), null, null) }
        assertTrue(recognition.diagnosticSummary().contains("sarm_windows=120 sarm_shadow=no_model"))
        recognition.process(sample(125), null, null)
        assertTrue(recognition.diagnosticSummary().contains("sarm_features=not_ready"))
    }

    @Test fun slowerSensorsReportFeaturesWithoutRunningForest() {
        val recognition = AutomaticSalahRecognition(false, sarmShadowModel = SarmShadowModel.parse(JSONObject(json)))
        repeat(150) { recognition.process(sample(it).copy(timestamp = 1000L + it * 130L), null, null) }
        assertFalse(recognition.diagnosticSummary().contains("sarm_features=not_ready"))
        assertTrue(recognition.diagnosticSummary().contains("sarm_shadow=insufficient_samples"))
    }
}
