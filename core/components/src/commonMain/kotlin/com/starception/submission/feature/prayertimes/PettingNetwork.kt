package com.starception.submission.feature.prayertimes

import kotlinx.serialization.json.Json
import kotlin.math.exp
import kotlin.math.tanh

/** Three inputs, six tanh units and a sigmoid. Each unit has three weights, bias and output weight. */
internal class PettingNetwork private constructor(private val weights: FloatArray) {
    fun playfulScore(speed: Float, turnsPerSecond: Float, meanDistance: Float): Float {
        var logit = weights.last()
        for (i in 0 until 30 step 5) {
            val input = weights[i] * speed + weights[i + 1] * turnsPerSecond + weights[i + 2] * meanDistance
            logit += weights[i + 4] * tanh(input + weights[i + 3])
        }
        return 1f / (1f + exp(-logit))
    }

    companion object {
        val bundled = requireNotNull(parse(BUNDLED_PETTING_MODEL))

        fun parse(payload: String?): PettingNetwork? {
            if (payload == null || payload.length !in 1..CatPettingAsset.MAX_BYTES) return null
            val model = try {
                Json.decodeFromString<Map<String, FloatArray>>(payload)
            } catch (_: IllegalArgumentException) {
                return null
            }
            val weights = model["cat_petting_v1"] ?: return null
            if (model.size != 1 || weights.size != 31 || weights.any { it !in -100f..100f }) return null
            return PettingNetwork(weights)
        }
    }
}

object CatPettingAsset {
    const val KEY = "models/cat_petting/cat-petting-v1.json"
    const val CATEGORY = "model_cat_petting"
    const val NAME = "Cat Petting Model"
    const val DESCRIPTION = "Recognizes gentle strokes and playful rubs on the Home cat. An offline version is included."
    const val MAX_BYTES = 2048
}
