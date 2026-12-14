package com.starception.submission.shared.ui

import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

internal suspend fun awaitHomeLayoutIdle(isBusy: () -> Boolean) {
    do {
        snapshotFlow { !isBusy() }.first { it }
        delay(100)
    } while (isBusy())
}
