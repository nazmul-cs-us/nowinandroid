package com.starception.submission.core.designsystem.animation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.graphics.TransformOrigin

/** Shared motion for peer destinations and their detail surfaces. */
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

    // Keep the parent visible as it recedes. It returns from the same depth on Back.
    fun detailEnter(returning: Boolean = false): EnterTransition = slideInHorizontally(
        initialOffsetX = { width -> if (returning) -width / 5 else width },
        animationSpec = NiaMotion.spatialSlow(),
    ) + fadeIn(
        initialAlpha = if (returning) 0.80f else 0f,
        animationSpec = NiaMotion.effectsSlow(),
    ) + scaleIn(
        initialScale = if (returning) 0.965f else 0.985f,
        animationSpec = NiaMotion.spatialSlow(),
    )

    fun detailExit(returning: Boolean = false): ExitTransition = slideOutHorizontally(
        targetOffsetX = { width -> if (returning) width else -width / 5 },
        animationSpec = NiaMotion.spatialSlow(),
    ) + fadeOut(
        targetAlpha = if (returning) 0f else 0.80f,
        animationSpec = NiaMotion.effectsSlow(),
    ) + scaleOut(
        targetScale = if (returning) 0.985f else 0.965f,
        animationSpec = NiaMotion.spatialSlow(),
    )
}
