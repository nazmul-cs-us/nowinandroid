package com.starception.submission.core.designsystem.animation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.ui.graphics.TransformOrigin

/** Motion between peer destinations. Detail navigation has its own directional transitions. */
object NiaPageMotion {
    fun enter(): EnterTransition = fadeIn(
        animationSpec = tween(durationMillis = 220, easing = NiaMotion.StandardDecelerate),
    ) + scaleIn(
        initialScale = 0.985f,
        transformOrigin = TransformOrigin(0.5f, 0.3f),
        animationSpec = tween(durationMillis = 260, easing = NiaMotion.StandardDecelerate),
    )

    fun exit(): ExitTransition = fadeOut(
        animationSpec = tween(durationMillis = 150, easing = NiaMotion.StandardAccelerate),
    )
}
