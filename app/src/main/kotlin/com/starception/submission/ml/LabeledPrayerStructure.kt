package com.starception.submission.ml

/** Checks recorded labels, not religious intent or a sensor prediction's correctness. */
data class LabeledPrayerStructure(val completedRakahs: Int, val invalidOrder: Boolean, val finalSitting: Boolean) {
    fun completeFor(target: Int): Boolean = target in 2..4 && completedRakahs == target && !invalidOrder && finalSitting

    companion object {
        fun assess(postures: Iterable<SalahPosture>): LabeledPrayerStructure {
            // standing -> ruku -> upright -> sujud -> seated -> sujud -> boundary.
            var stage = 0
            var cycles = 0
            var previous: String? = null
            var badOrder = false
            var finalSitting = false
            for (posture in postures) {
                val pose = when (posture) {
                    SalahPosture.QIYAM, SalahPosture.QIYAM_RISING, SalahPosture.RISING_TO_QIYAM -> "standing"
                    SalahPosture.RUKU -> "ruku"
                    SalahPosture.SUJUD -> "sujud"
                    SalahPosture.JALSA, SalahPosture.TASHAHHUD -> "seated"
                    SalahPosture.NOT_PRAYING -> "background"
                    SalahPosture.GOING_TO_SUJUD -> continue
                }
                if (pose == previous) continue
                previous = pose
                when (pose) {
                    "standing" -> stage = when (stage) {
                        0, 1, 6 -> 1
                        2, 3 -> 3
                        else -> { badOrder = true; 1 }
                    }
                    "ruku" -> if (stage == 1) { stage = 2; finalSitting = false } else badOrder = true
                    "sujud" -> when (stage) {
                        3 -> stage = 4
                        5 -> { cycles++; stage = 6; finalSitting = false }
                        else -> badOrder = true
                    }
                    "seated" -> when (stage) {
                        4 -> stage = 5
                        6 -> finalSitting = true
                        else -> badOrder = true
                    }
                    "background" -> {
                        if (stage !in setOf(0, 1, 6)) badOrder = true
                        stage = 0
                    }
                }
            }
            if (stage in 2..5) badOrder = true
            return LabeledPrayerStructure(cycles, badOrder, finalSitting)
        }
    }
}
