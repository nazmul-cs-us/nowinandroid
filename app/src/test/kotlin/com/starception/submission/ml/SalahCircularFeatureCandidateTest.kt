package com.starception.submission.ml

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SalahCircularFeatureCandidateTest {
    @Test fun circularCandidateCorrectsWrapWithoutChangingLegacyModelInputsOrSamples() {
        val angles = doubleArrayOf(178.0, 179.0, -180.0, -179.0, -178.0)
        val sample = SalahDataSample(1000, "test", SalahPosture.NOT_PRAYING,
            FloatArray(5) { sin(angles[it] * PI / 180).toFloat() }, FloatArray(5) { -9.7f },
            FloatArray(5) { cos(angles[it] * PI / 180).toFloat() },
            FloatArray(5), FloatArray(5), FloatArray(5), -90f, 180f, 9.8f, 0f)
        val originalX = sample.accelX.copyOf()
        val legacy = SalahFeatureExtractor.extractFeatures(sample)
        val candidate = SalahFeatureExtractor.extractCircularCandidateFeatures(sample)
        assertTrue(legacy[25] > 350f)
        assertEquals(4f, candidate[25], .0001f)
        assertEquals(0f, candidate[18], .0001f)
        assertTrue(candidate[19] < -.99f)
        assertArrayEquals(legacy, SalahFeatureExtractor.extractFeatures(sample), 0f)
        assertArrayEquals(originalX, sample.accelX, 0f)
        for (i in legacy.indices) if (i !in setOf(16, 17, 18, 19, 24, 25)) assertEquals(legacy[i], candidate[i], 0f)
    }
}
