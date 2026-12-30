/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.starception.submission.feature.prayertimes.navigation

import androidx.compose.material3.MaterialTheme
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.starception.submission.feature.prayertimes.PrayerTimesScreen
import com.starception.submission.feature.prayertimes.homeTypography
import com.starception.submission.prayer.service.EnhancedLocationService
import kotlinx.serialization.Serializable

@Serializable
object PrayerTimesRoute

fun NavController.navigateToPrayerTimes() = navigate(PrayerTimesRoute)

fun NavGraphBuilder.prayerTimesScreen(
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    locationService: EnhancedLocationService? = null,
    onSurahClick: (Int) -> Unit = {},
    onSurahClickWithAyah: (surahNumber: Int, ayahNumber: Int) -> Unit = { _, _ -> },
    onHadithClick: (collectionName: String, databaseFile: String, hadithNumber: Int) -> Unit = { _, _, _ -> },
    onFortressDuaClick: (com.starception.submission.core.duadatabase.Dua) -> Unit = {},
    onBukhariBookPlayClick: (Int) -> Unit = {},
    onShamayelBookPlayClick: (Int) -> Unit = {},
    onBukhariFeelingBlessedClick: () -> Unit = {},
    onShamayelFeelingBlessedClick: () -> Unit = {},
    onMediaSourceClick: ((com.starception.submission.media.MediaSource) -> Unit)? = null,
    downloadProgress: Float = 0f,
    downloadLabel: String = "Downloading content",
    mediaState: com.starception.submission.media.MediaControllerUiState = com.starception.submission.media.MediaControllerUiState(),
    mediaProgress: kotlinx.coroutines.flow.StateFlow<Float>? = null,
    onMediaAction: (com.starception.submission.media.MediaAction) -> Unit = {},
    isTtsPreparing: Boolean = false,
    onPrayerAlertChanged: (com.starception.submission.feature.prayertimes.wobble.PrayerAlertState) -> Unit = {},
    prayerAlertOverride: com.starception.submission.feature.prayertimes.wobble.PrayerAlertState = com.starception.submission.feature.prayertimes.wobble.PrayerAlertState(),
    forbiddenPrayerTimeState: com.starception.submission.feature.prayertimes.wobble.ForbiddenPrayerTimeState = com.starception.submission.feature.prayertimes.wobble.ForbiddenPrayerTimeState(),
    autoMarkedPrayerFeedback: com.starception.submission.feature.prayertimes.wobble.SyncBarFeedback? = null,
    onSearchSubmit: (query: String) -> Unit = {},
    isSyncingExternal: Boolean = false,
    onSetSyncing: (Boolean) -> Unit = {},
    isOffline: Boolean = false,
    offlineText: String = "No internet connection",
) {
    composable<PrayerTimesRoute> {
        MaterialTheme(typography = homeTypography(MaterialTheme.typography)) {
            PrayerTimesScreen(
                onSearchClick = onSearchClick,
                onSettingsClick = onSettingsClick,
                onSurahClick = onSurahClick,
                onSurahClickWithAyah = onSurahClickWithAyah,
                onHadithClick = onHadithClick,
                onFortressDuaClick = onFortressDuaClick,
                onBukhariBookPlayClick = onBukhariBookPlayClick,
                onShamayelBookPlayClick = onShamayelBookPlayClick,
                onBukhariFeelingBlessedClick = onBukhariFeelingBlessedClick,
                onShamayelFeelingBlessedClick = onShamayelFeelingBlessedClick,
                onMediaSourceClick = onMediaSourceClick,
                downloadProgress = downloadProgress,
                downloadLabel = downloadLabel,
                mediaState = mediaState,
                mediaProgress = mediaProgress,
                onMediaAction = onMediaAction,
                isTtsPreparing = isTtsPreparing,
                onPrayerAlertChanged = onPrayerAlertChanged,
                prayerAlertOverride = prayerAlertOverride,
                forbiddenPrayerTimeState = forbiddenPrayerTimeState,
                autoMarkedPrayerFeedback = autoMarkedPrayerFeedback,
                onSearchSubmit = onSearchSubmit,
                isSyncingExternal = isSyncingExternal,
                onSetSyncing = onSetSyncing,
                isOffline = isOffline,
                offlineText = offlineText,
            )
        }
    }
}
