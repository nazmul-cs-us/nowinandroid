package com.starception.submission.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.starception.submission.feature.prayertimes.ValleyCatState

internal val LocalCatPettingModel = compositionLocalOf<String?> { null }

@Composable
internal fun rememberValleyCatState(): ValleyCatState {
    val cat = remember { ValleyCatState() }
    val payload = LocalCatPettingModel.current
    LaunchedEffect(cat, payload) { cat.updatePettingModel(payload) }
    return cat
}
