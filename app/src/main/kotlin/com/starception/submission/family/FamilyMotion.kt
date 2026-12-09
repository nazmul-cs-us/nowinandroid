package com.starception.submission.family

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import com.starception.submission.core.designsystem.animation.NiaMotion

/** Keep shared geometry in charge; scaling the whole page competes with avatar bounds. */
internal fun familyMorphTransition() = fadeIn(NiaMotion.effectsSlow()) togetherWith
    fadeOut(NiaMotion.effectsSlow())
