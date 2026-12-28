/*
 * Copyright 2021 The Android Open Source Project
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

package com.starception.submission.shared.ui

import com.starception.submission.feature.prayertimes.CatPettingAsset
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.starception.submission.core.designsystem.theme.DarkAndroidColorScheme
import com.starception.submission.core.designsystem.theme.DarkCoastalColorScheme
import com.starception.submission.core.designsystem.theme.DarkDefaultColorScheme
import com.starception.submission.core.designsystem.theme.DarkRoyalColorScheme
import com.starception.submission.core.designsystem.theme.DarkPurpleGoldColorScheme
import com.starception.submission.core.designsystem.theme.DarkChocolateTruffleColorScheme
import com.starception.submission.core.designsystem.theme.DarkDamsonCuracaoColorScheme
import com.starception.submission.core.designsystem.theme.DarkChiliSpiceColorScheme
import com.starception.submission.core.designsystem.theme.LightAndroidColorScheme
import com.starception.submission.core.designsystem.theme.LightCoastalColorScheme
import com.starception.submission.core.designsystem.theme.LightDefaultColorScheme
import com.starception.submission.core.designsystem.theme.LightRoyalColorScheme
import com.starception.submission.core.designsystem.theme.LightPurpleGoldColorScheme
import com.starception.submission.core.designsystem.theme.LightChocolateTruffleColorScheme
import com.starception.submission.core.designsystem.theme.LightDamsonCuracaoColorScheme
import com.starception.submission.core.designsystem.theme.LightChiliSpiceColorScheme
import com.starception.submission.core.designsystem.theme.sharedTypography
import com.starception.submission.core.model.data.DarkThemeConfig
import com.starception.submission.core.model.data.ThemeBrand
import com.starception.submission.prayer.model.prayerDefaultsFor
import com.starception.submission.shared.PrayerSchedule
import com.starception.submission.shared.assets.ContentDownloadBus
import com.starception.submission.shared.assets.ContentDownloadStatus
import com.starception.submission.shared.assets.iosCloudAssets
import com.starception.submission.shared.location.DeviceLocation
import com.starception.submission.shared.location.LocationProvider
import com.starception.submission.shared.notifications.IosPrayerSchedulePublisher
import com.starception.submission.shared.salah.SalahTracker
import com.starception.submission.shared.settings.LastLocationStore
import com.starception.submission.shared.settings.UserAppearanceSettings
import com.starception.submission.shared.settings.UserAudioSettings
import com.starception.submission.shared.settings.UserPrayerSettings
import com.starception.submission.shared.settings.VoiceRecognitionMode
import com.starception.submission.shared.travel.IosTravelDuaMonitor
import com.starception.submission.shared.travel.TravelDuaPlayer
import com.starception.submission.shared.voice.IosSherpaAssetResolver
import com.starception.submission.shared.voice.IosSherpaEventSink
import com.starception.submission.shared.voice.IosSherpaService
import com.starception.submission.shared.voice.IosNowPlayingService
import com.starception.submission.shared.voice.NarrationVoice
import com.starception.submission.shared.voice.PlatformSpeechRecognizer
import com.starception.submission.shared.voice.PlatformSpeechSynthesizer
import com.starception.submission.shared.voice.SpeechRecognitionEvent
import com.starception.submission.shared.weather.CurrentConditionsClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSNotificationCenter
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIViewController
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock

private val prayerTimesDeepLinks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

@Suppress("FunctionName", "unused")
fun OpenPrayerTimesFromLiveActivity() {
    prayerTimesDeepLinks.tryEmit(Unit)
}

/**
 * Bridges the shared Compose UI into UIKit so `iosApp/` can present it.
 *
 * This is the whole iOS UI boundary: Swift owns the app lifecycle and hands the
 * screen to Compose. Everything below this line is shared with Android.
 */
@Suppress("FunctionName")
/**
 * First-run content setup — the gate Android applies in MainActivity:
 * required manifest categories that aren't available (bundled or cached)
 * download through the setup screen before the app shows.
 */
@androidx.compose.runtime.Composable
private fun ContentSetupGate(
    store: com.starception.submission.shared.content.SharedContentStore,
    content: @androidx.compose.runtime.Composable () -> Unit,
) {
    var setupState by remember { mutableStateOf<SetupGateState>(SetupGateState.Checking) }
    var selectedLanguage by remember {
        mutableStateOf(
            com.starception.submission.shared.quran.QuranTranslationLanguage.fromCode(
                store.preferredContentLanguage(),
            ),
        )
    }
    LaunchedEffect(Unit) {
        if (store.contentSetupComplete()) {
            setupState = SetupGateState.Ready
            return@LaunchedEffect
        }
        setupState = loadRequiredContentState(selectedLanguage)
    }
    when (val state = setupState) {
        SetupGateState.Checking, is SetupGateState.LoadingManifest ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        is SetupGateState.Ready -> content()
        is SetupGateState.NeedDownload -> {
            val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
            val downloadStatus by com.starception.submission.shared.assets.ContentDownloadBus.state
                .collectAsState()
            val startDownload: () -> Unit = {
                setupState = state.copy(isDownloading = true, error = null)
                coroutineScope.launch {
                    try {
                        downloadRequiredContent(selectedLanguage)
                        val rechecked = loadRequiredContentState(selectedLanguage)
                        if (rechecked is SetupGateState.Ready) {
                            store.saveContentSetupComplete(true)
                            setupState = rechecked
                        } else if (rechecked is SetupGateState.NeedDownload) {
                            setupState = rechecked.copy(error = "Some content did not finish downloading. Please retry.")
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        setupState = state.copy(isDownloading = false, error = "Download failed. Please retry.")
                    } finally {
                        com.starception.submission.shared.assets.ContentDownloadBus.publish(null)
                    }
                }
            }
            ContentSetupScreen(
                categories = state.categories,
                overallProgress = if (downloadStatus != null) {
                    downloadStatus?.progress ?: state.overallProgress
                } else {
                    state.overallProgress
                },
                isDownloading = state.isDownloading || downloadStatus != null,
                error = state.error,
                selectedLanguage = selectedLanguage,
                onLanguageSelected = { language ->
                    if (!state.isDownloading) {
                        selectedLanguage = language
                        store.savePreferredContentLanguage(language.code)
                        coroutineScope.launch {
                            val rechecked = loadRequiredContentState(language)
                            if (selectedLanguage == language) {
                                setupState = if (rechecked is SetupGateState.Ready) state.copy(categories = emptyList(), keys = emptyList()) else rechecked
                            }
                        }
                    }
                },
                onComplete = {
                    store.saveContentSetupComplete(true)
                    setupState = SetupGateState.Ready
                },
                onDownload = startDownload,
                onRetry = startDownload,
                onSkip = {
                    store.saveContentSetupComplete(true)
                    setupState = SetupGateState.Ready
                },
            )
        }
    }
}

private sealed interface SetupGateState {
    data object Checking : SetupGateState
    data object LoadingManifest : SetupGateState
    data object Ready : SetupGateState
    data class NeedDownload(
        val keys: List<String>,
        val categories: List<com.starception.submission.shared.ui.ContentSetupCategory>,
        val overallProgress: Float,
        val isDownloading: Boolean,
        val error: String? = null,
    ) : SetupGateState
}

private suspend fun loadSetupManifest(language: com.starception.submission.shared.quran.QuranTranslationLanguage):
    com.starception.submission.core.assetcache.AssetManifest? {
    val current = iosCloudAssets.loadManifest() ?: return null
    val keys = com.starception.submission.feature.quran.QuranSetupContent.tafsirAssets(language.code)
    return if (keys.any { it !in current.assets }) iosCloudAssets.loadManifest(forceRefresh = true) ?: current else current
}

private suspend fun loadRequiredContentState(language: com.starception.submission.shared.quran.QuranTranslationLanguage): SetupGateState =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val manifest = loadSetupManifest(language)
            ?: return@withContext SetupGateState.NeedDownload(
                keys = emptyList(), categories = emptyList(), overallProgress = 0f,
                isDownloading = false, error = "Content manifest unavailable. Please retry.",
            )
        val tafsirEdition = com.starception.submission.feature.quran.QuranSetupContent.tafsirEdition(language.code)
        val tafsirAssets = com.starception.submission.feature.quran.QuranSetupContent.tafsirAssets(language.code)
        if (tafsirEdition != null && (tafsirEdition.category !in manifest.categories ||
                tafsirAssets.any { manifest.assets[it]?.category != tafsirEdition.category })) {
            return@withContext SetupGateState.NeedDownload(keys = emptyList(), categories = emptyList(),
                overallProgress = 0f, isDownloading = false,
                error = "Selected tafsir is missing from the content catalog. Please retry.")
        }
        val requiredKeys = com.starception.submission.feature.quran.QuranSetupContent.requiredCategories(
            manifest.categories.filter { it.value.required }.keys, language.code)
        val requiredCategories = manifest.categories.filterKeys { it in requiredKeys }
        val missing = requiredCategories.filter { (key, _) ->
            val status = iosCloudAssets.getCategoryStatus(key, manifest)
            !status.isAvailable
        }
        val translationKey = setupTranslationKey(language)
        val translationMissing = translationKey != null && iosCloudAssets.lookupAsset(translationKey, manifest) == null
        if (missing.isEmpty() && !translationMissing) {
            return@withContext SetupGateState.Ready
        }
        SetupGateState.NeedDownload(
            keys = missing.keys.toList(),
            categories = missing.map { (key, info) ->
                com.starception.submission.shared.ui.ContentSetupCategory(
                    key = key,
                    label = storageCategoryDisplayName(key),
                    description = storageCategoryDescription(key),
                    sizeBytes = info.totalSize,
                )
            } + if (translationMissing) listOf(com.starception.submission.shared.ui.ContentSetupCategory(
                key = "selected_reading_translation",
                label = "Quran · ${language.displayName}",
                description = "Selected offline translation",
                sizeBytes = manifest.assets[translationKey]?.size ?: 0L,
            )) else emptyList(),
            overallProgress = 0f,
            isDownloading = false,
        )
    }

private fun setupTranslationKey(language: com.starception.submission.shared.quran.QuranTranslationLanguage): String? =
    if (language == com.starception.submission.shared.quran.QuranTranslationLanguage.None) null
    else "databases/quran/quran_${language.code}.db"

private suspend fun downloadRequiredContent(
    language: com.starception.submission.shared.quran.QuranTranslationLanguage,
) {
    val manifest = checkNotNull(loadSetupManifest(language)) { "Content manifest unavailable" }
    // Network reads, file writes, and SHA-256 verification all run in the
    // caller's context — the setup gate calls this from a Main-dispatched
    // LaunchedEffect, so the whole chain must stay off Main (see
    // downloadContentCategory for the same freeze).
    withContext(Dispatchers.Default) {
        val tafsirEdition = com.starception.submission.feature.quran.QuranSetupContent.tafsirEdition(language.code)
        check(com.starception.submission.feature.quran.QuranSetupContent.tafsirAssets(language.code)
            .all { manifest.assets[it]?.category == tafsirEdition?.category }) { "Selected tafsir is missing from the content catalog" }
        val requiredKeys = com.starception.submission.feature.quran.QuranSetupContent.requiredCategories(
            manifest.categories.filter { it.value.required }.keys, language.code)
        requiredKeys.forEach { key ->
            // Per-chunk progress coalesced to whole-percent steps; see
            // ContentDownloadProgressThrottle.
            val throttle = com.starception.submission.shared.assets
                .ContentDownloadProgressThrottle()
            val result = iosCloudAssets.downloadCategory(key, manifest) { progress ->
                if (throttle.shouldPublish(progress.fraction)) {
                    com.starception.submission.shared.assets.ContentDownloadBus.publish(
                        com.starception.submission.shared.assets.ContentDownloadStatus(
                            label = storageCategoryDisplayName(key),
                            progress = progress.fraction,
                        ),
                    )
                }
            }
            check(result.isComplete) { "Some selected content did not finish downloading" }
        }
    }
    setupTranslationKey(language)?.let { key ->
        withContext(Dispatchers.Default) {
            checkNotNull(iosCloudAssets.resolveAsset(key, manifest)) { "Selected translation download failed" }
        }
    }
    // The whole chain finished: clear the bus so the gate advances to Ready
    // (the settings' per-category downloads clear it themselves; this chain
    // is ours, so it clears it here).
    com.starception.submission.shared.assets.ContentDownloadBus.publish(null)
}

private val iosDesktopToolbarRequests = MutableSharedFlow<Pair<Int, Boolean>>(extraBufferCapacity = 1)

@Suppress("FunctionName", "unused")
fun OpenDesktopToolbarAction(tabIndex: Int, settings: Boolean) {
    iosDesktopToolbarRequests.tryEmit(tabIndex to settings)
}

private val iosVoiceSearchRequests = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)

// Now Nudge bot bridge. The native tab shell owns the surfaces; the shared
// NowNudgeBus owns the turns. These observers forward the bus state to Swift,
// and the request functions hand user intents to the bus.
private val iosNudgeBridgeScope = kotlinx.coroutines.CoroutineScope(
    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main,
)
private var iosPresentedNudgeObserver:
    ((com.starception.submission.core.model.deenly.DeenlyNudge?) -> Unit)? = null
private var iosGeneratingObserver: ((Boolean) -> Unit)? = null
private var iosSuggestionReadyObserver: ((String) -> Unit)? = null

private val iosPresentedNudgeCollector = iosNudgeBridgeScope.launch {
    com.starception.submission.shared.ui.NowNudgeBus.presentedNudge.collect { nudge ->
        iosPresentedNudgeObserver?.invoke(nudge)
    }
}
private val iosGeneratingCollector = iosNudgeBridgeScope.launch {
    com.starception.submission.shared.ui.NowNudgeBus.generating.collect { generating ->
        iosGeneratingObserver?.invoke(generating)
    }
}
private val iosSuggestionReadyCollector = iosNudgeBridgeScope.launch {
    com.starception.submission.shared.ui.NowNudgeBus.suggestionReady.collect { nudgeId ->
        iosSuggestionReadyObserver?.invoke(nudgeId)
    }
}

@Suppress("FunctionName", "unused")
fun RequestVoiceSearch(tabIndex: Int) {
    iosVoiceSearchRequests.value = tabIndex
}

@Suppress("FunctionName", "unused")
fun ObserveDeenlyNudge(
    observer: (com.starception.submission.core.model.deenly.DeenlyNudge?) -> Unit,
) {
    iosPresentedNudgeObserver = observer
    observer(com.starception.submission.shared.ui.NowNudgeBus.presentedNudge.value)
}

@Suppress("FunctionName", "unused")
fun StopObservingDeenlyNudge() {
    iosPresentedNudgeObserver = null
    iosGeneratingObserver = null
    iosSuggestionReadyObserver = null
}

@Suppress("FunctionName", "unused")
fun ObserveGeneratingSuggestion(observer: (Boolean) -> Unit) {
    iosGeneratingObserver = observer
    observer(com.starception.submission.shared.ui.NowNudgeBus.generating.value)
}

@Suppress("FunctionName", "unused")
fun ObserveSuggestionReady(observer: (String) -> Unit) {
    iosSuggestionReadyObserver = observer
}

@Suppress("FunctionName", "unused")
fun RequestDeenlyNudgeSuggestion(prompt: String?) {
    com.starception.submission.shared.ui.NowNudgeBus.requestSuggestion(prompt)
}

@Suppress("FunctionName", "unused")
fun IsDeenlyKnowledgeModelAvailable(): Boolean =
    com.starception.submission.shared.ml.DeenlyKnowledgeRuntime.isKnowledgeModelAvailable()

@Suppress("FunctionName", "unused")
fun StartDeenlyModelDownload() {
    com.starception.submission.shared.ml.DeenlyKnowledgeRuntime.startModelDownload()
}

@Suppress("FunctionName", "unused")
fun CancelDeenlyNudgeSuggestion() {
    com.starception.submission.shared.ui.NowNudgeBus.cancelSuggestion()
}

@Suppress("FunctionName", "unused")
fun RequestDeenlyNudgeAction() {
    com.starception.submission.shared.ui.NowNudgeBus.requestAction()
}

@Suppress("FunctionName", "unused")
fun RequestDeenlyNudgeDismiss() {
    com.starception.submission.shared.ui.NowNudgeBus.requestDismiss()
}

@Suppress("FunctionName", "unused")
fun RequestComposerSuggestions(onReady: (List<String>) -> Unit) {
    com.starception.submission.shared.ui.NowNudgeBus.requestComposerSuggestions(onReady)
}

@Suppress("FunctionName", "unused")
fun SetHomeHeaderEntranceReady(ready: Boolean) {
    HomeHeaderEntranceGate.ready = ready
}

@Suppress("FunctionName")
fun DeenlyStartupViewController(onFinished: () -> Unit): UIViewController = ComposeUIViewController {
    DeenlySparkSplash(onFinished)
}

@Suppress("FunctionName")
fun PrayerTimesViewController(
    sherpaService: IosSherpaService? = null,
    nowPlayingService: IosNowPlayingService? = null,
    salahTfliteService: com.starception.submission.shared.ml.SalahTfliteService? = null,
    salah3DService: Salah3DSceneService? = null,
): UIViewController = createPrayerTimesViewController(
    sherpaService = sherpaService,
    nowPlayingService = nowPlayingService,
    salahTfliteService = salahTfliteService,
    salah3DService = salah3DService,
    startBottomIndex = 0,
    onSelectBottom = null,
)

/** Owned by one SwiftUI tab coordinator so resizing never replaces its navigation stack. */
class IosTabLayout(desktop: Boolean) {
    var desktop by mutableStateOf(desktop)
}

@Suppress("FunctionName", "unused")
fun PrayerTimesTabViewController(
    sherpaService: IosSherpaService? = null,
    nowPlayingService: IosNowPlayingService? = null,
    salahTfliteService: com.starception.submission.shared.ml.SalahTfliteService? = null,
    salah3DService: Salah3DSceneService? = null,
    startBottomIndex: Int,
    familyAccount: () -> String?,
    nativeBottomNavigationOverlay: Boolean,
    tabLayout: IosTabLayout,
    onSelectBottom: (Int) -> Unit,
): UIViewController = createPrayerTimesViewController(
    sherpaService = sherpaService,
    nowPlayingService = nowPlayingService,
    salahTfliteService = salahTfliteService,
    salah3DService = salah3DService,
    startBottomIndex = startBottomIndex,
    familyAccount = familyAccount,
    nativeBottomNavigationOverlay = nativeBottomNavigationOverlay,
    tabLayout = tabLayout,
    onSelectBottom = onSelectBottom,
)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun createPrayerTimesViewController(
    sherpaService: IosSherpaService?,
    nowPlayingService: IosNowPlayingService?,
    salahTfliteService: com.starception.submission.shared.ml.SalahTfliteService?,
    salah3DService: Salah3DSceneService?,
    startBottomIndex: Int,
    familyAccount: () -> String? = { null },
    nativeBottomNavigationOverlay: Boolean = false,
    tabLayout: IosTabLayout? = null,
    onSelectBottom: ((Int) -> Unit)?,
): UIViewController = ComposeUIViewController({
    // Let Compose submit the dashboard's Metal work off the UI thread
    // when the UIKit interop hierarchy allows it.
    if (startBottomIndex == 0 && tabLayout?.desktop == true) parallelRendering = true
}) {
    LaunchedEffect(salahTfliteService) {
        com.starception.submission.shared.ml.IosSalahLifecycle.install(salahTfliteService?.let { service ->
            {
                readBundledSalahNormParams()?.let { json ->
                    com.starception.submission.shared.ml.SalahQualityAnalyzer(service,
                        com.starception.submission.shared.ml.SalahNormParams.parse(json)).liveClassifier()
                }
            }
        })
    }
    com.starception.submission.shared.audio.QuranReciterLibrary.platform =
        com.starception.submission.shared.audio.IosReciterLibrary
    // Register system media before the content-setup gate. Playback state can
    // outlive an individual tab or reader composition.
    remember(nowPlayingService) {
        com.starception.submission.shared.voice.NarrationNowPlaying.install(nowPlayingService)
        true
    }
    val setupStore = remember { com.starception.submission.shared.content.SharedContentStore() }
    io.github.alexzhirkevich.cupertino.adaptive.AdaptiveTheme(
        target = io.github.alexzhirkevich.cupertino.adaptive.Theme.Cupertino,
        material = io.github.alexzhirkevich.cupertino.adaptive.MaterialThemeSpec.Default(),
        cupertino = io.github.alexzhirkevich.cupertino.adaptive.CupertinoThemeSpec.Default(),
    ) {
        ContentSetupGate(store = setupStore) {
        val tracker = remember { SalahTracker() }
        val settingsStore = remember { UserPrayerSettings() }
        val appearanceStore = remember { UserAppearanceSettings() }
        val audioStore = remember { UserAudioSettings() }
        val locationStore = remember { LastLocationStore() }
        val speechRecognizer = remember { PlatformSpeechRecognizer() }
        val speechSynthesizer = remember { PlatformSpeechSynthesizer() }
        val coroutineScope = rememberCoroutineScope()
        val startInSettings = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--start-settings" }
        }
        val startInQibla = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--start-qibla" }
        }
        val startInSurah = remember {
            NSProcessInfo.processInfo.arguments
                .mapNotNull { it as? String }
                .firstOrNull { it.startsWith("--start-surah=") }
                ?.substringAfter('=')
                ?.toIntOrNull()
        }
        // UI-testing hook: open a Fortress chapter directly so the bundled
        // masjid artwork header (album parallax) can be verified on device.
        val startFortressChapter = remember {
            NSProcessInfo.processInfo.arguments
                .mapNotNull { it as? String }
                .firstOrNull { it.startsWith("--start-fortress=") }
                ?.substringAfter('=')
                ?.toIntOrNull()
        }
        // UI-testing hooks for the other reader detail screens; each pushes
        // over home so the Back button pop can be verified end-to-end.
        val startDuaNumber = remember {
            NSProcessInfo.processInfo.arguments
                .mapNotNull { it as? String }
                .firstOrNull { it.startsWith("--start-dua=") }
                ?.substringAfter('=')
                ?.toIntOrNull()
        }
        val startBukhariHadithId = remember {
            NSProcessInfo.processInfo.arguments
                .mapNotNull { it as? String }
                .firstOrNull { it.startsWith("--start-bukhari=") }
                ?.substringAfter('=')
                ?.toIntOrNull()
        }
        // Model download hooks are process-wide and idempotent.
        remember {
            com.starception.submission.shared.assets.installDeenlyModelDownloadHook()
            com.starception.submission.shared.assets.installHadithCategorizerDownloadHook()
            true
        }
        val nudgePreview = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--preview-deenly-nudge" }
        }
        // The home opens on the cover, Android-style. UI tests can still open
        // a specific logical page directly with --expand-insight=<0..4>.
        val expandInsight = remember {
            NSProcessInfo.processInfo.arguments
                .mapNotNull { it as? String }
                .firstOrNull { it.startsWith("--expand-insight=") }
                ?.substringAfter('=')
                ?.toIntOrNull()
                ?.takeIf { it in 0..4 }
        }
        val showAllPrayers = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--show-all-prayers" }
        }
        val showSyncBanner = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--show-sync-banner" }
        }
        val forcePrayerMoon = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--force-prayer-moon" }
        }
        val forcePrayerSun = remember {
            NSProcessInfo.processInfo.arguments.any { it == "--force-prayer-sun" }
        }
        // UI-testing hook: schedule a synthetic adhan-backed prayer
        // notification that fires N seconds after launch, e.g.
        // --simulate-adhan=75 or --simulate-adhan=75@100 (seconds@volume%).
        // The real schedule publisher stays silent for the whole launch so it
        // cannot clobber the simulated payload. The default adhan volume is a
        // deliberately quiet 5%, which is inaudible for a delivery test —
        // @volume overrides it (100 = full scale).
        val simulateAdhanSpec = remember {
            NSProcessInfo.processInfo.arguments
                .mapNotNull { it as? String }
                .firstOrNull { it.startsWith("--simulate-adhan=") }
                ?.substringAfter('=')
                ?.let { spec ->
                    val parts = spec.split("@", limit = 2)
                    val seconds = parts.getOrNull(0)?.toLongOrNull()
                    val volume = parts.getOrNull(1)?.toIntOrNull()
                    if (seconds != null) seconds to volume else null
                }
        }

        var location by remember { mutableStateOf(locationStore.location()) }
        var resolved by remember { mutableStateOf(false) }
        var weatherCode by remember { mutableStateOf<Int?>(null) }
        var temperature by remember { mutableStateOf<Double?>(null) }
        var refreshRequest by remember { mutableStateOf(0) }
        var isRefreshing by remember { mutableStateOf(false) }
        var syncResultText by remember {
            mutableStateOf<String?>(if (showSyncBanner) "Prayer times updated" else null)
        }
        var now by remember { mutableStateOf(Clock.System.now()) }
        var themeSettings by remember { mutableStateOf(appearanceStore.settings()) }
        LaunchedEffect(appearanceStore) {
            appearanceStore.changes.collect {
                themeSettings = appearanceStore.settings()
            }
        }
        var travelDuaSettings by remember { mutableStateOf(audioStore.travelDua()) }
        var isTravelDuaPlaying by remember { mutableStateOf(false) }
        var recognitionMode by remember { mutableStateOf(audioStore.recognitionMode()) }
        var recognitionTestState by remember { mutableStateOf(VoiceTestState.IDLE) }
        var recognitionTestText by remember { mutableStateOf<String?>(null) }
        var recognitionSession by remember { mutableStateOf(0) }
        val narrationVoices = remember(sherpaService) {
            if (sherpaService == null) {
                speechSynthesizer.voices()
            } else {
                listOf(
                    NarrationVoice(
                        IosSherpaAssetResolver.KOKORO_VOICE_ID,
                        "Kokoro",
                        "High-quality English",
                        totalSpeakers = 11,
                    ),
                    NarrationVoice(
                        IosSherpaAssetResolver.VITS_VOICE_ID,
                        "VCTK British",
                        "British English",
                        totalSpeakers = 109,
                    ),
                )
            }
        }
        var selectedNarrationVoiceIdentifier by remember(narrationVoices) {
            mutableStateOf(
                audioStore.narrationVoiceIdentifier()
                    ?.takeIf { saved -> narrationVoices.any { it.identifier == saved } }
                    ?: narrationVoices.firstOrNull()?.identifier,
            )
        }
        var isNarrationSpeaking by remember { mutableStateOf(false) }
        var selectedNarrationSpeakerId by remember { mutableStateOf(audioStore.narrationSpeakerId()) }
        var narrationStatus by remember { mutableStateOf<String?>(null) }
        var narrationError by remember { mutableStateOf<String?>(null) }
        var narrationSession by remember { mutableStateOf(0) }
        var narrationJob by remember { mutableStateOf<Job?>(null) }
        var recognitionJob by remember { mutableStateOf<Job?>(null) }
        var automaticTravelDuaRequests by remember { mutableStateOf(0) }
        var contentStorageState by remember { mutableStateOf(ContentStorageState()) }
        var pettingModel by remember { mutableStateOf<String?>(null) }
        val pettingDownload = contentStorageState.categories.firstOrNull { it.categoryKey == CatPettingAsset.CATEGORY }
        LaunchedEffect(pettingDownload?.isDownloaded, pettingDownload?.isDownloading) {
            pettingModel = withContext(Dispatchers.Default) {
                val platform = com.starception.submission.core.assets.AssetPlatform
                val key = CatPettingAsset.KEY
                val path = platform.cachedPath(key) ?: return@withContext null
                if (platform.fileSize(path) !in 1L..CatPettingAsset.MAX_BYTES.toLong()) return@withContext null
                val entry = iosCloudAssets.getCachedManifest()?.assets?.get(key)
                if (entry != null && !entry.sha256.equals(platform.fileSha256(path), ignoreCase = true)) {
                    return@withContext null
                }
                platform.cachedText(key)
            }
        }
        var contentDownloadJobs by remember {
            mutableStateOf<Map<String, Job>>(emptyMap())
        }
        // The strip carries one banner: while several categories download
        // concurrently it shows the most recently updated one, falling back
        // to the remaining downloads as each finishes.
        val activeDownloadStatuses = remember {
            LinkedHashMap<String, com.starception.submission.shared.assets.ContentDownloadStatus>()
        }
        var contentRefreshJob by remember { mutableStateOf<Job?>(null) }
        val travelDuaMonitor = remember {
            IosTravelDuaMonitor { automaticTravelDuaRequests += 1 }
        }

        // Plays the bundled travel_dua.caf recording — Android parity. The
        // Arabic system voice below is only a fallback for builds without it.
        val travelDuaPlayer = remember { BundledTravelDuaPlayer() }

        fun stopAllSpeech() {
            narrationSession += 1
            narrationJob?.cancel()
            narrationJob = null
            sherpaService?.stopSpeaking()
            speechSynthesizer.stop()
            travelDuaPlayer.stop()
            isTravelDuaPlaying = false
            isNarrationSpeaking = false
            narrationStatus = null
        }

        LaunchedEffect(Unit) {
            com.starception.submission.family.FamilyAudioSession.state.collect { active ->
                if (active) {
                    stopAllSpeech()
                    recognitionJob?.cancel()
                    sherpaService?.stopRecognition()
                    speechRecognizer.stop()
                    com.starception.submission.shared.media.QuranPlaybackBus.stop()
                }
            }
        }

        fun playTravelDua() {
            recognitionSession += 1
            recognitionJob?.cancel()
            recognitionJob = null
            sherpaService?.stopRecognition()
            speechRecognizer.stop()
            stopAllSpeech()
            narrationError = null
            isTravelDuaPlaying = true

            fun startArabicSystemVoice() {
                val started = speechSynthesizer.speak(
                    text = TRAVEL_DUA_ARABIC,
                    language = "ar-SA",
                    nowPlayingTitle = "Travel dua",
                    nowPlayingAlbum = "Dua & remembrance",
                ) { error ->
                    isTravelDuaPlaying = false
                    if (error != null) narrationError = error
                }
                if (!started) {
                    isTravelDuaPlaying = false
                    narrationError = "An Arabic system voice is not installed"
                }
            }

            // Primary: the bundled recording, which always works offline.
            // Fallback: the Arabic system voice, which most devices do not
            // have downloaded — the previous TTS-only path silently failed
            // with "An Arabic system voice is not installed" on fresh devices.
            if (hasBundledTravelDuaClip()) {
                travelDuaPlayer.play {
                    isTravelDuaPlaying = false
                }
            } else {
                startArabicSystemVoice()
            }
        }

        fun refreshContentStorage(message: String? = null, retryCategory: String? = null) {
            contentRefreshJob?.cancel()
            contentStorageState = contentStorageState.copy(
                isLoading = true,
                error = message,
                retryCategoryKey = retryCategory,
            )
            contentRefreshJob = coroutineScope.launch {
                val refreshed = loadIosContentStorageState()
                contentStorageState = refreshed.copy(
                    categories = refreshed.categories.map { category ->
                        if (contentDownloadJobs[category.categoryKey]?.isActive == true) {
                            category.copy(isDownloading = true,
                                progress = activeDownloadStatuses[category.categoryKey]?.progress ?: 0f)
                        } else category
                    },
                    error = message ?: refreshed.error,
                    retryCategoryKey = retryCategory,
                )
                contentRefreshJob = null
            }
        }

        fun downloadContentCategory(category: String) {
            // Per-category single flight: one job per key, any number of
            // categories concurrently.
            if (contentDownloadJobs[category]?.isActive == true) return
            contentStorageState = contentStorageState.copy(
                error = null,
                categories = contentStorageState.categories.map {
                    if (it.categoryKey == category) {
                        it.copy(isDownloading = true, progress = 0f)
                    } else {
                        it
                    }
                },
            )
            lateinit var downloadJob: Job
            downloadJob = coroutineScope.launch(start = CoroutineStart.LAZY) {
                var message: String? = null
                try {
                    val manifest = iosCloudAssets.loadManifest()
                        ?: error("The Cloudflare asset manifest is unavailable")
                    // Per-chunk progress coalesced to whole-percent steps:
                    // publishing each chunk flooded the main queue and froze
                    // the UI on every collector's recomposition.
                    val throttle = com.starception.submission.shared.assets
                        .ContentDownloadProgressThrottle()
                    // The CDN layer (network reads, file writes, and the pure
                    // Kotlin SHA-256 verification of every part) runs in the
                    // caller's context — rememberCoroutineScope is Main, and
                    // a ~986 MB model category on the main dispatcher froze
                    // the whole UI for the duration. Keep only suspension on
                    // Main; the work belongs to the default dispatcher. The
                    // progress callback hops back to Main itself.
                    val result = withContext(Dispatchers.Default) {
                        iosCloudAssets.downloadCategory(category, manifest) { progress ->
                            if (throttle.shouldPublish(progress.fraction)) {
                                coroutineScope.launch(Dispatchers.Main) {
                                    if (contentDownloadJobs[category] === downloadJob && downloadJob.isActive) {
                                        contentStorageState = contentStorageState.copy(
                                            categories = contentStorageState.categories.map {
                                                if (it.categoryKey == category) {
                                                    it.copy(isDownloading = true, progress = progress.fraction)
                                                } else {
                                                    it
                                                }
                                            },
                                        )
                                        // Feed the app-level pull-to-sync banner — the same
                                        // progress the Android strip shows on every screen.
                                        // With concurrent downloads the banner carries the
                                        // most recently updated category.
                                        val status = ContentDownloadStatus(
                                            label = storageCategoryDisplayName(category),
                                            progress = progress.fraction,
                                            completedFiles = progress.completedFiles,
                                            totalFiles = progress.totalFiles,
                                        )
                                        activeDownloadStatuses.remove(category)
                                        activeDownloadStatuses[category] = status
                                        ContentDownloadBus.publish(
                                            activeDownloadStatuses.values.lastOrNull() ?: status,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!result.isComplete) {
                        message = "Could not download ${result.missingAssets.size} files. Try again."
                    }
                } catch (_: CancellationException) {
                    // User-requested cancellation is reflected by the refreshed cache state.
                } catch (error: Exception) {
                    message = error.message ?: "The content download failed"
                } finally {
                    if (contentDownloadJobs[category] === downloadJob) {
                        contentDownloadJobs = contentDownloadJobs - category
                        activeDownloadStatuses.remove(category)
                        // Another category may still be downloading: keep its
                        // banner up instead of clearing the strip.
                        ContentDownloadBus.publish(activeDownloadStatuses.values.lastOrNull())
                        contentStorageState = contentStorageState.copy(
                            categories = contentStorageState.categories.map {
                                if (it.categoryKey == category) it.copy(isDownloading = false) else it
                            },
                        )
                        refreshContentStorage(message, retryCategory = category.takeIf { message != null })
                    }
                }
            }
            contentDownloadJobs = contentDownloadJobs + (category to downloadJob)
            downloadJob.start()
        }

        fun deleteContentCategory(category: String) {
            // Only the category actively downloading cannot be deleted;
            // other categories stay deletable while downloads run.
            if (contentDownloadJobs[category]?.isActive == true || contentRefreshJob?.isActive == true) return
            if (category.startsWith("model_")) {
                recognitionSession += 1
                recognitionJob?.cancel()
                recognitionJob = null
                sherpaService?.stopRecognition()
                speechRecognizer.stop()
                recognitionTestState = VoiceTestState.IDLE
                recognitionTestText = "Say yes or no to verify recognition."
                stopAllSpeech()
            }
            contentStorageState = contentStorageState.copy(isLoading = true, error = null)
            contentRefreshJob = coroutineScope.launch {
                val message = try {
                    val manifest = iosCloudAssets.loadManifest()
                        ?: error("The Cloudflare asset manifest is unavailable")
                    iosCloudAssets.deleteCategory(category, manifest)
                    null
                } catch (error: Exception) {
                    error.message ?: "The downloaded content could not be deleted"
                }
                val refreshed = loadIosContentStorageState()
                contentStorageState = refreshed.copy(error = message ?: refreshed.error)
                contentRefreshJob = null
            }
        }

        LaunchedEffect(travelDuaSettings) {
            travelDuaMonitor.update(travelDuaSettings)
        }

        LaunchedEffect(automaticTravelDuaRequests) {
            if (automaticTravelDuaRequests > 0) playTravelDua()
        }

        DisposableEffect(Unit) {
            onDispose {
                travelDuaMonitor.stop()
                travelDuaPlayer.stop()
                speechRecognizer.stop()
                speechSynthesizer.stop()
                sherpaService?.shutdown()
                recognitionJob?.cancel()
                narrationJob?.cancel()
                contentDownloadJobs.values.forEach { it.cancel() }
                contentRefreshJob?.cancel()
            }
        }

        LaunchedEffect(refreshRequest) {
            isRefreshing = refreshRequest > 0
            val savedLocation = location
            val refreshedLocation = LocationProvider().current()
            if (refreshedLocation != null) {
                location = refreshedLocation
                locationStore.save(refreshedLocation)
            }
            resolved = true

            val target = refreshedLocation ?: savedLocation ?: FALLBACK_LOCATION
            val conditions = CurrentConditionsClient.fetch(target.latitude, target.longitude)
            weatherCode = conditions?.weatherCode
            temperature = conditions?.temperatureCelsius
            if (refreshRequest > 0) {
                isRefreshing = false
                syncResultText = if (refreshedLocation != null) {
                    "Location and prayer times updated"
                } else if (savedLocation != null) {
                    "Location unavailable; using last saved location"
                } else {
                    "Location unavailable; using Dubai fallback"
                }
                delay(3_000)
                syncResultText = null
            }
        }

        LaunchedEffect(Unit) {
            while (true) {
                delay(15_000)
                now = Clock.System.now()
            }
        }

        val place = location ?: FALLBACK_LOCATION
        val country = prayerDefaultsFor(place.countryCode)
        var prayerSettings by remember(place.countryCode, country) {
            mutableStateOf(settingsStore.settings(place.countryCode, country))
        }
        var notificationPrefs by remember { mutableStateOf(settingsStore.notifications()) }
        var liveActivitiesEnabled by remember {
            mutableStateOf(settingsStore.liveActivitiesEnabled())
        }
        // Prayer times belong to the resolved location, not necessarily the device's
        // current timezone (for example, when viewing a cached location while travelling).
        val prayerTimeZone = timeZoneForOffset(place.timeZoneOffset)
        val localNow = now.toLocalDateTime(prayerTimeZone)
        val today = localNow.date

        var salahProgress by remember(today) { mutableStateOf(tracker.progress(today)) }
        DetectedPrayerReviewHost(tracker, today, prayerTimeZone) {
            salahProgress = tracker.progress(today)
        }

        // Keyed, not recomputed on every recomposition. The calculator is not cheap
        // and logs several thousand lines per run, all synchronously on the main
        // thread — recomputing it for a "+1 minute" tap stalls the UI visibly.
        val day = remember(
            today,
            place.latitude,
            place.longitude,
            place.timeZoneOffset,
            place.countryCode,
            country,
            prayerSettings,
            weatherCode,
            temperature,
            localNow.hour,
            localNow.minute,
        ) {
            PrayerSchedule.forDate(
                year = today.year,
                month = today.monthNumber,
                day = today.dayOfMonth,
                latitude = place.latitude,
                longitude = place.longitude,
                timeZoneOffset = place.timeZoneOffset,
                // The country's own method keeps its authority's published offsets.
                defaults = country,
                settings = prayerSettings,
                // Null until the forecast arrives, which prayerSkyWeather treats as Clear.
                weatherCode = weatherCode,
                temperatureCelsius = temperature,
                countryCode = place.countryCode,
                isFriday = today.dayOfWeek == DayOfWeek.FRIDAY,
                nowHour = localNow.hour,
                nowMinute = localNow.minute,
            )
        }

        LaunchedEffect(
            today,
            place,
            country,
            prayerSettings,
            notificationPrefs,
            liveActivitiesEnabled,
            localNow.hour,
            localNow.minute,
        ) {
            if (simulateAdhanSpec == null) {
                IosPrayerSchedulePublisher.publish(
                    locationName = place.placeName,
                    startDate = today,
                    latitude = place.latitude,
                    longitude = place.longitude,
                    timeZoneOffset = place.timeZoneOffset,
                    countryCode = place.countryCode,
                    defaults = country,
                    settings = prayerSettings,
                    preferences = notificationPrefs,
                    liveActivitiesEnabled = liveActivitiesEnabled,
                )
            }
        }

        // Adhan simulation: wait for the notification coordinator to start,
        // then publish the synthetic one-prayer schedule it should schedule.
        LaunchedEffect(simulateAdhanSpec) {
            simulateAdhanSpec?.let { (seconds, volume) ->
                kotlinx.coroutines.delay(3000)
                com.starception.submission.shared.notifications.IosPrayerSchedulePublisher
                    .publishSimulated(fireInSeconds = seconds, adhanVolume = volume ?: 100)
            }
        }

        val useDarkTheme = when (themeSettings.darkThemeConfig) {
            DarkThemeConfig.FOLLOW_SYSTEM -> isSystemInDarkTheme()
            DarkThemeConfig.LIGHT -> false
            DarkThemeConfig.DARK -> true
        }
        val appVersion = remember {
            NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
                ?: "Unknown"
        }

        io.github.alexzhirkevich.cupertino.adaptive.AdaptiveTheme(
            target = io.github.alexzhirkevich.cupertino.adaptive.Theme.Cupertino,
            material = {
                MaterialTheme(
                    colorScheme = iosColorScheme(themeSettings.brand, useDarkTheme, themeSettings.customColor, themeSettings.customSecondaryColor, themeSettings.customTertiaryColor),
                    typography = sharedTypography(),
                ) { it() }
            },
            cupertino = { content ->
                AppCupertinoTheme(useDarkTheme, content)
            },
        ) {
            val nativeDesktopNavigation = tabLayout?.desktop == true
            // Apple's controls show a soft dim under the finger — never
            // Material's rectangular ripple. The ripple is disabled and every
            // plain clickable gets the iOS-style circle press instead.
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalRippleConfiguration provides null,
                androidx.compose.foundation.LocalIndication provides
                    com.starception.submission.shared.ui.CirclePressIndication,
                LocalNativeBarAppearance provides remember(startBottomIndex) {
                    { lightIcons: Boolean? ->
                        platform.Foundation.NSNotificationCenter.defaultCenter.postNotificationName(
                            aName = "sharedBarAppearanceChanged", `object` = "$startBottomIndex:${lightIcons?.toString() ?: "system"}")
                    }
                },
                LocalShowBottomNavigation provides (onSelectBottom == null),
                LocalNativeBottomNavigationOverlay provides nativeBottomNavigationOverlay,
                LocalNativeDesktopNavigation provides nativeDesktopNavigation,
                LocalDesktopGlassRenderer provides remember(nativeDesktopNavigation) {
                    desktopGlassRenderer(nativeDesktopNavigation)
                },
                LocalContentDownloadState provides contentStorageState,
                LocalCatPettingModel provides pettingModel,
                LocalContentDownloadActions provides ContentStorageActions(
                    onRefresh = { refreshContentStorage() },
                    onDownloadCategory = ::downloadContentCategory,
                    onCancelDownload = { category -> contentDownloadJobs[category]?.cancel() },
                    onDeleteCategory = ::deleteContentCategory,
                ),
            ) {
            SharedNavHost(
                onFullScreenDestinationChanged = { fullScreen ->
                    platform.Foundation.NSNotificationCenter.defaultCenter.postNotificationName(
                        aName = "sharedDestinationChromeChanged", `object` = "$startBottomIndex:$fullScreen")
                },
                startInSettings = startInSettings,
                startInQibla = startInQibla,
                startInSurah = startInSurah,
                startFortressChapter = startFortressChapter,
                startDuaNumber = startDuaNumber,
                startBukhariHadithId = startBukhariHadithId,
                startBottomIndex = startBottomIndex,
                resetToPrayerTimes = forcePrayerSun || forcePrayerMoon,
                onSelectTopLevel = onSelectBottom,
                externalToolbarRequests = remember(startBottomIndex) {
                    iosDesktopToolbarRequests.filter { it.first == startBottomIndex }.map { it.second }
                },
                externalVoiceSearchRequests = iosVoiceSearchRequests
                    .filterNotNull()
                    .takeIf { onSelectBottom != null },
                onExternalVoiceSearchHandled = {
                    iosVoiceSearchRequests.value = null
                }.takeIf { onSelectBottom != null },
                externalPrayerTimesRequests = prayerTimesDeepLinks,
                latitude = place.latitude,
                longitude = place.longitude,
                today = today,
                home = { actions ->
                    PrayerTimesScreen(
                        placeName = place.placeName.ifEmpty { "Locating…" },
                        homeCountryName = country?.countryName.orEmpty(),
                        homeCountryCode = place.countryCode,
                        day = day,
                        salah = salahProgress,
                        onTogglePrayer = {
                            tracker.toggle(today, it)
                            salahProgress = tracker.progress(today)
                        },
                        prayerTimeZone = prayerTimeZone,
                        offsets = prayerSettings.timeOffsets,
                        onAdjustPrayer = { prayer, delta ->
                            prayerSettings = settingsStore.adjust(
                                place.countryCode,
                                country,
                                prayer,
                                delta,
                            )
                        },
                        onOpenSettings = actions.onOpenSettings,
                        today = today,
                        isLocating = !resolved,
                        isRefreshing = isRefreshing,
                        syncResultText = syncResultText,
                        onRefresh = { refreshRequest += 1 },
                        latitude = place.latitude,
                        longitude = place.longitude,
                        notifications = notificationPrefs,
                        onTogglePrayerNotification = { prayer ->
                            notificationPrefs = notificationPrefs.togglePrayer(prayer)
                            settingsStore.saveNotifications(notificationPrefs)
                        },
                        onTogglePrayerAdhan = { prayer ->
                            notificationPrefs = notificationPrefs.toggleAdhan(prayer)
                            settingsStore.saveNotifications(notificationPrefs)
                        },
                        onAdhanVolumeChange = { prayer, volume ->
                            notificationPrefs = settingsStore.setAdhanVolumeForPrayer(prayer, volume)
                        },
                        onOpenProfile = actions.onOpenProfile,
                        familyAccount = familyAccount,
                        onOpenFamilyAccount = onSelectBottom?.let { select -> { select(7) } },
                        onOpenSearch = actions.onOpenSearch,
                        searchController = actions.searchController,
                        onOpenQuran = actions.onOpenQuran,
                        onOpenBukhariBook = actions.onOpenBukhariBook,
                        onOpenBukhariHadith = actions.onOpenBukhariHadith,
                        onOpenHadithSource = actions.onOpenHadithSource,
                        onOpenQuranicDua = actions.onOpenQuranicDua,
                        onOpenFortressChapter = actions.onOpenFortressChapter,
                        onOpenFortressInvocation = actions.onOpenFortressInvocation,
                        onOpenShamayelBook = actions.onOpenShamayelBook,
                        onOpenQibla = actions.onOpenQibla,
                        onOpenDrivingMode = actions.onOpenDrivingMode,
                        onOpenRecommendation = actions.onOpenRecommendation,
                        selectedBottomIndex = startBottomIndex,
                        onSelectBottom = actions.onSelectBottom,
                        hasVerifiedLocation = resolved,
                        nudgeOverride = if (nudgePreview) {
                            com.starception.submission.core.model.deenly.DeenlyNudge(
                                id = "preview-mark-asr",
                                action = com.starception.submission.core.model.deenly.DeenlyNudgeAction.MARK_PRAYED,
                                label = "Mark Asr prayed",
                                prayerName = "Asr",
                            )
                        } else {
                            null
                        },
                         onNudgeChanged = { nudge ->
                             NowNudgeBus.updateAmbient(nudge)
                         },
                          externalNudgeActionRequests = NowNudgeBus.actionRequests,
                           initialExpandedInsight = expandInsight,
                           initialShowAllPrayers = showAllPrayers,
                           forceMoonForTesting = forcePrayerMoon,
                           forceSunForTesting = forcePrayerSun,
                           onInsightImmersiveChange = { immersive ->
                               NSNotificationCenter.defaultCenter.postNotificationName(
                                   aName = "insightImmersiveChanged",
                                   `object` = immersive.toString(),
                               )
                           },
                       )
                },
                prayerDay = day,
                notifications = notificationPrefs,
                globalRefreshing = isRefreshing,
                globalSyncResultText = syncResultText,
                createQualityAnalyzer = salahTfliteService?.let { service ->
                    {
                        readBundledSalahNormParams()?.let { paramsJson ->
                            runCatching {
                                com.starception.submission.shared.ml.SalahQualityAnalyzer(
                                    service = service,
                                    normParams = com.starception.submission.shared.ml.SalahNormParams.parse(paramsJson),
                                )
                            }.getOrNull()
                        }
                    }
                },
                salah3DService = salah3DService,
                settings = { onBack, onOpenSalahTraining ->
                    PrayerSettingsScreen(
                        onOpenAppNotificationSettings = {
                            platform.Foundation.NSURL.URLWithString(platform.UIKit.UIApplicationOpenSettingsURLString)?.let { url ->
                                platform.UIKit.UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
                            }
                        },
                        initialReciterStorageExpanded = NSProcessInfo.processInfo.arguments.any { it == "--start-reciter-storage" },
                        settings = prayerSettings,
                        countryName = country?.countryName,
                        showRestoreOption = settingsStore.isChanged(place.countryCode, country),
                        onSettingsChange = { updated ->
                            prayerSettings = updated
                            settingsStore.save(place.countryCode, updated)
                        },
                        onRestore = {
                            settingsStore.restoreDefaults(place.countryCode)
                            prayerSettings = settingsStore.settings(place.countryCode, country)
                        },
                        onBack = onBack,
                        onOpenSalahTraining = onOpenSalahTraining,
                        databaseStats = com.starception.submission.shared.content.SharedDatabaseStats(),
                        notifications = notificationPrefs,
                        onNotificationsChange = { updated ->
                            notificationPrefs = updated
                            settingsStore.saveNotifications(updated)
                        },
                        liveActivitiesEnabled = liveActivitiesEnabled,
                        onLiveActivitiesEnabledChange = { enabled ->
                            liveActivitiesEnabled = enabled
                            settingsStore.saveLiveActivitiesEnabled(enabled)
                        },
                        themeSettings = themeSettings,
                        onThemeBrandChange = { brand ->
                            appearanceStore.saveBrand(brand)
                            themeSettings = themeSettings.copy(brand = brand)
                            NSNotificationCenter.defaultCenter.postNotificationName(aName = "familyThemeSettingsChanged", `object` = null)
                        },
                        onDarkThemeConfigChange = { config ->
                            appearanceStore.saveDarkTheme(config)
                            themeSettings = themeSettings.copy(darkThemeConfig = config)
                        },
                        appVersion = appVersion,
                        audioState = AudioSettingsState(
                            travelDua = travelDuaSettings,
                            isTravelDuaPlaying = isTravelDuaPlaying,
                            recognitionMode = recognitionMode,
                            recognitionTestState = recognitionTestState,
                            recognitionTestText = recognitionTestText,
                            narrationVoices = narrationVoices,
                            selectedNarrationVoiceIdentifier = selectedNarrationVoiceIdentifier,
                            selectedNarrationSpeakerId = selectedNarrationSpeakerId,
                            isNarrationSpeaking = isNarrationSpeaking,
                            narrationStatus = narrationStatus,
                            narrationError = narrationError,
                        ),
                        audioActions = AudioSettingsActions(
                            onTravelDuaChange = { updated ->
                                travelDuaSettings = updated
                                audioStore.saveTravelDua(updated)
                            },
                            onTestTravelDua = { playTravelDua() },
                            onStopTravelDua = { stopAllSpeech() },
                            onRecognitionModeSelected = { mode ->
                                recognitionSession += 1
                                recognitionJob?.cancel()
                                recognitionJob = null
                                sherpaService?.stopRecognition()
                                speechRecognizer.stop()
                                recognitionTestState = VoiceTestState.IDLE
                                recognitionTestText = null
                                recognitionMode = mode
                                audioStore.saveRecognitionMode(mode)
                            },
                            onStartRecognitionTest = {
                                stopAllSpeech()
                                recognitionJob?.cancel()
                                val session = ++recognitionSession
                                recognitionTestState = VoiceTestState.LISTENING
                                recognitionTestText = if (sherpaService == null) {
                                    "Waiting for speech"
                                } else {
                                    "Preparing offline model..."
                                }
                                recognitionJob = coroutineScope.launch {
                                    if (sherpaService == null) {
                                        speechRecognizer.start(recognitionMode) { event ->
                                            if (session == recognitionSession) {
                                                when (event) {
                                                    SpeechRecognitionEvent.Listening -> {
                                                        recognitionTestState = VoiceTestState.LISTENING
                                                        recognitionTestText = "Say yes or no"
                                                            .takeIf { recognitionMode == VoiceRecognitionMode.KEYWORDS }
                                                    }
                                                    is SpeechRecognitionEvent.Partial -> {
                                                        recognitionTestState = VoiceTestState.LISTENING
                                                        recognitionTestText = event.text
                                                    }
                                                    is SpeechRecognitionEvent.Result -> {
                                                        recognitionTestState = VoiceTestState.SUCCESS
                                                        recognitionTestText = event.text
                                                    }
                                                    is SpeechRecognitionEvent.Error -> {
                                                        recognitionTestState = VoiceTestState.ERROR
                                                        recognitionTestText = event.message
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        val paths = IosSherpaAssetResolver.recognition(recognitionMode)
                                        if (session != recognitionSession) return@launch
                                        if (paths == null) {
                                            recognitionTestState = VoiceTestState.ERROR
                                            recognitionTestText = "The offline recognition model is unavailable"
                                            return@launch
                                        }
                                        val sink = object : IosSherpaEventSink {
                                            override fun onRecognitionStarted() {
                                                if (session == recognitionSession) {
                                                    recognitionTestState = VoiceTestState.LISTENING
                                                    recognitionTestText = if (recognitionMode == VoiceRecognitionMode.KEYWORDS) {
                                                        "Say yes or no"
                                                    } else {
                                                        "Listening..."
                                                    }
                                                }
                                            }

                                            override fun onKeyword(keyword: String) {
                                                if (session == recognitionSession) {
                                                    recognitionTestState = VoiceTestState.SUCCESS
                                                    recognitionTestText = keyword
                                                    sherpaService.stopRecognition()
                                                }
                                            }

                                            override fun onPartialResult(text: String) {
                                                if (session == recognitionSession) recognitionTestText = text
                                            }

                                            override fun onFinalResult(text: String) {
                                                if (session == recognitionSession) {
                                                    recognitionTestState = VoiceTestState.SUCCESS
                                                    recognitionTestText = text
                                                }
                                            }

                                            override fun onTtsStarted(sampleRate: Int) = Unit
                                            override fun onTtsFinished() = Unit

                                            override fun onError(message: String) {
                                                if (session == recognitionSession) {
                                                    recognitionTestState = VoiceTestState.ERROR
                                                    recognitionTestText = message
                                                }
                                            }
                                        }
                                        val started = if (recognitionMode == VoiceRecognitionMode.KEYWORDS) {
                                            sherpaService.startKeywordSpotting(paths, sink)
                                        } else {
                                            sherpaService.startOnlineRecognition(paths, sink)
                                        }
                                        if (!started) {
                                            recognitionTestState = VoiceTestState.ERROR
                                            recognitionTestText = "Unable to start offline recognition"
                                            return@launch
                                        }
                                    }
                                    delay(7_000)
                                    if (session == recognitionSession &&
                                        recognitionTestState == VoiceTestState.LISTENING
                                    ) {
                                        sherpaService?.stopRecognition()
                                        speechRecognizer.stop()
                                        recognitionTestState = VoiceTestState.ERROR
                                        recognitionTestText = "No speech detected"
                                    }
                                }
                            },
                            onStopRecognitionTest = {
                                recognitionSession += 1
                                recognitionJob?.cancel()
                                recognitionJob = null
                                sherpaService?.stopRecognition()
                                speechRecognizer.stop()
                                recognitionTestState = VoiceTestState.IDLE
                                recognitionTestText = null
                            },
                            onNarrationVoiceSelected = { voice ->
                                stopAllSpeech()
                                selectedNarrationVoiceIdentifier = voice.identifier
                                selectedNarrationSpeakerId = 0
                                audioStore.saveNarrationVoiceIdentifier(voice.identifier)
                                audioStore.saveNarrationSpeakerId(0)
                                narrationStatus = null
                                narrationError = null
                            },
                            onNarrationSpeakerSelected = { speakerId ->
                                val maxSpeaker = narrationVoices
                                    .firstOrNull { it.identifier == selectedNarrationVoiceIdentifier }
                                    ?.totalSpeakers
                                    ?.minus(1)
                                    ?: 0
                                selectedNarrationSpeakerId = speakerId.coerceIn(0, maxSpeaker)
                                audioStore.saveNarrationSpeakerId(selectedNarrationSpeakerId)
                            },
                            onPreviewNarration = {
                                recognitionSession += 1
                                recognitionJob?.cancel()
                                recognitionJob = null
                                sherpaService?.stopRecognition()
                                speechRecognizer.stop()
                                stopAllSpeech()
                                val session = narrationSession
                                narrationStatus = null
                                narrationError = null
                                isNarrationSpeaking = true
                                if (sherpaService == null) {
                                    val started = speechSynthesizer.speak(
                                        text = NARRATION_SAMPLE,
                                        voiceIdentifier = selectedNarrationVoiceIdentifier,
                                    ) { error ->
                                        isNarrationSpeaking = false
                                        narrationError = error
                                    }
                                    if (!started) {
                                        isNarrationSpeaking = false
                                        narrationError = "The selected system voice is unavailable"
                                    }
                                } else {
                                    narrationJob = coroutineScope.launch {
                                        narrationStatus = "Preparing offline voice..."
                                        val voiceId = selectedNarrationVoiceIdentifier
                                            ?: IosSherpaAssetResolver.KOKORO_VOICE_ID
                                        val paths = IosSherpaAssetResolver.tts(voiceId)
                                        if (session != narrationSession) return@launch
                                        if (paths == null) {
                                            isNarrationSpeaking = false
                                            narrationStatus = null
                                            narrationError = "The offline voice model is unavailable"
                                            return@launch
                                        }
                                        // The status STAYS through generation (~seconds
                                        // for the offline model) — it clears the moment
                                        // playback starts, so the button shows its
                                        // generating state instead of a silent wait.
                                        narrationStatus = "Generating voice with the offline model…"
                                        val sink = object : IosSherpaEventSink {
                                            override fun onRecognitionStarted() = Unit
                                            override fun onKeyword(keyword: String) = Unit
                                            override fun onPartialResult(text: String) = Unit
                                            override fun onFinalResult(text: String) = Unit
                                            override fun onTtsStarted(sampleRate: Int) {
                                                if (session == narrationSession) {
                                                    isNarrationSpeaking = true
                                                    narrationStatus = null
                                                }
                                            }

                                            override fun onTtsFinished() {
                                                if (session == narrationSession) isNarrationSpeaking = false
                                            }

                                            override fun onError(message: String) {
                                                if (session == narrationSession) {
                                                    isNarrationSpeaking = false
                                                    narrationStatus = null
                                                    narrationError = message
                                                }
                                            }
                                        }
                                        if (!sherpaService.speak(
                                                NARRATION_SAMPLE,
                                                paths,
                                                selectedNarrationSpeakerId,
                                                1f,
                                                sink,
                                            )
                                        ) {
                                            isNarrationSpeaking = false
                                            narrationStatus = null
                                            narrationError = "Unable to start the offline voice"
                                        }
                                    }
                                }
                            },
                            onStopNarration = { stopAllSpeech() },
                        ),
                        contentStorageState = contentStorageState,
                        contentStorageActions = ContentStorageActions(
                            onRefresh = { refreshContentStorage() },
                            onDownloadCategory = ::downloadContentCategory,
                            onCancelDownload = { category ->
                                contentDownloadJobs[category]?.cancel()
                            },
                            onDeleteCategory = ::deleteContentCategory,
                        ),
                    )
                },
            )
        }
            }
    }
    }
}

private suspend fun loadIosContentStorageState(): ContentStorageState =
    withContext(Dispatchers.Default) {
        try {
            val manifest = iosCloudAssets.loadManifest()
                ?: return@withContext ContentStorageState(
                    error = "The Cloudflare asset manifest is unavailable",
                )
            // Every manifest category shows — the iOS storage manager mirrors
            // the Android one, which lists all downloadable content.
            val categories = manifest.categories
                .filterKeys { !com.starception.submission.feature.quran.PublishedTafsirs.isRetiredCategory(it) }
                .map { (category, info) ->
                    val status = iosCloudAssets.getCategoryStatus(category, manifest)
                    ContentStorageCategoryState(
                        categoryKey = category,
                        displayName = storageCategoryDisplayName(category),
                        description = storageCategoryDescription(category),
                        modelVersion = if (category.startsWith("model_")) com.starception.submission.feature.ai.modelVersion(category,
                            manifest.assets.filterValues { it.category == category }.keys) else null,
                        totalSize = status.totalBytes.takeIf { it > 0L } ?: info.totalSize,
                        downloadedSize = status.downloadedBytes,
                        availableSize = status.availableBytes,
                        fileCount = status.totalFiles.takeIf { it > 0 } ?: info.fileCount,
                        required = info.required,
                        isDownloaded = status.isDownloaded,
                        isAvailable = status.isAvailable,
                        progress = if (status.totalBytes > 0L) {
                            status.downloadedBytes.toFloat() / status.totalBytes
                        } else {
                            1f
                        },
                    )
                }.sortedWith(
                    compareByDescending<ContentStorageCategoryState> { it.required }
                        .thenBy { it.displayName },
                )
            ContentStorageState(categories = categories)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ContentStorageState(error = error.message ?: "Downloaded content could not be checked")
        }
    }

private const val NARRATION_SAMPLE =
    "Assalamu alaikum, this is your selected narration voice."
private const val TRAVEL_DUA_ARABIC =
    "سبحان الذي سخر لنا هذا وما كنا له مقرنين وإنا إلى ربنا لمنقلبون"

/**
 * Opt-in bridge over the foreign-API surface of the bundled Travel Dua
 * playback: hides the experimental TravelDuaPlayer type behind a plain
 * facade so composable call sites need no opt-in of their own.
 */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private class BundledTravelDuaPlayer {
    private val player = TravelDuaPlayer()

    fun play(onFinished: () -> Unit) {
        player.play(onFinished)
    }

    fun stop() {
        player.stop()
    }
}

/** Whether the app bundle carries the recorded travel_dua.caf clip. */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private fun hasBundledTravelDuaClip(): Boolean =
    platform.Foundation.NSBundle.mainBundle.pathForResource("travel_dua", ofType = "caf") != null

private fun iosColorScheme(brand: ThemeBrand, dark: Boolean, primary: Int = 0, secondary: Int = 0, tertiary: Int = 0): ColorScheme = when (brand) {
    ThemeBrand.DEFAULT -> if (dark) DarkDefaultColorScheme else LightDefaultColorScheme
    ThemeBrand.ANDROID -> if (dark) DarkAndroidColorScheme else LightAndroidColorScheme
    ThemeBrand.COASTAL -> if (dark) DarkCoastalColorScheme else LightCoastalColorScheme
    ThemeBrand.ROYAL -> if (dark) DarkRoyalColorScheme else LightRoyalColorScheme
    ThemeBrand.PURPLE_GOLD -> if (dark) DarkPurpleGoldColorScheme else LightPurpleGoldColorScheme
    ThemeBrand.CHOCOLATE_TRUFFLE -> if (dark) DarkChocolateTruffleColorScheme else LightChocolateTruffleColorScheme
    ThemeBrand.DAMSON_CURACAO -> if (dark) DarkDamsonCuracaoColorScheme else LightDamsonCuracaoColorScheme
    ThemeBrand.CHILI_SPICE -> if (dark) DarkChiliSpiceColorScheme else LightChiliSpiceColorScheme
    ThemeBrand.CUSTOM -> com.starception.submission.core.designsystem.theme.seedColorScheme(
        androidx.compose.ui.graphics.Color(if (primary != 0) primary else 0xFF6750A4.toInt()),
        secondary.takeIf { it != 0 }?.let { androidx.compose.ui.graphics.Color(it) },
        tertiary.takeIf { it != 0 }?.let { androidx.compose.ui.graphics.Color(it) }, dark)
}

/**
 * Used only when neither Core Location nor a previously saved fix is available.
 *
 * Prayer times are wrong for the wrong place, so this is a stopgap, not a
 * default worth keeping. A successful fix is persisted and takes precedence on
 * future launches.
 */
private val FALLBACK_LOCATION = DeviceLocation(
    latitude = 25.1030198,
    longitude = 55.1677409,
    timeZoneOffset = 4.0,
    placeName = "Nad Al Hamar, Dubai",
    countryCode = "AE",
)

private fun timeZoneForOffset(offsetHours: Double): TimeZone {
    val offsetMinutes = (offsetHours * 60).roundToInt().coerceIn(-18 * 60, 18 * 60)
    val absoluteMinutes = abs(offsetMinutes)
    val hours = (absoluteMinutes / 60).toString().padStart(2, '0')
    val minutes = (absoluteMinutes % 60).toString().padStart(2, '0')
    val sign = if (offsetMinutes < 0) "-" else "+"
    return TimeZone.of("UTC$sign$hours:$minutes")
}

private fun com.starception.submission.prayer.model.PrayerNotificationPreferences.togglePrayer(
    prayer: String,
) = when (prayer.lowercase()) {
    "fajr" -> copy(fajrNotificationEnabled = !fajrNotificationEnabled)
    "dhuhr" -> copy(dhuhrNotificationEnabled = !dhuhrNotificationEnabled)
    "asr" -> copy(asrNotificationEnabled = !asrNotificationEnabled)
    "maghrib" -> copy(maghribNotificationEnabled = !maghribNotificationEnabled)
    "isha" -> copy(ishaNotificationEnabled = !ishaNotificationEnabled)
    else -> this
}

private fun com.starception.submission.prayer.model.PrayerNotificationPreferences.toggleAdhan(
    prayer: String,
) = when (prayer.lowercase()) {
    "fajr" -> copy(fajrAdhanEnabled = !fajrAdhanEnabled)
    "dhuhr" -> copy(dhuhrAdhanEnabled = !dhuhrAdhanEnabled)
    "asr" -> copy(asrAdhanEnabled = !asrAdhanEnabled)
    "maghrib" -> copy(maghribAdhanEnabled = !maghribAdhanEnabled)
    "isha" -> copy(ishaAdhanEnabled = !ishaAdhanEnabled)
    else -> this
}

@Suppress("unused")
private fun readBundledSalahNormParams(): String? {
    val bundled = platform.Foundation.NSBundle.mainBundle
        .pathForResource("salah_norm_params", ofType = "json") ?: return null
    val data = platform.Foundation.NSData.dataWithContentsOfFile(bundled) ?: return null
    val text = platform.Foundation.NSString.create(data = data, encoding = platform.Foundation.NSUTF8StringEncoding)
    return text as? String
}

/** Native Family screens consume the exact palette used by the shared app theme. */
class FamilyThemePalette(dark: Boolean) {
    private val theme = UserAppearanceSettings().settings()
    val desktopDark: Boolean = when (theme.darkThemeConfig) {
        DarkThemeConfig.FOLLOW_SYSTEM -> dark
        DarkThemeConfig.LIGHT -> false
        DarkThemeConfig.DARK -> true
    }
    private val colors = iosColorScheme(theme.brand, dark,
        theme.customColor, theme.customSecondaryColor, theme.customTertiaryColor)
    private val canvas = homeScreenCanvasColors(colors, dark)
    val canvasCount: Int = canvas.size
    val canvasTop: Int = canvas.first().toArgb()
    val canvasMiddle: Int = canvas[1].toArgb()
    val canvasLower: Int = canvas[2].toArgb()
    val canvasBottom: Int = canvas.last().toArgb()
    val panel: Int = colors.surface.toArgb()
    val field: Int = colors.surfaceContainerLow.toArgb()
    val ink: Int = colors.onSurface.toArgb()
    val muted: Int = colors.onSurfaceVariant.toArgb()
    val accent: Int = colors.primary.toArgb()
    val header: Int = colors.primaryContainer.toArgb()
    val onHeader: Int = colors.onPrimaryContainer.toArgb()
    val lightIconsOnHeader: Boolean = colors.primaryContainer.luminance() <= .5f
    val brandHeader: Int = androidx.compose.ui.graphics.lerp(colors.primary, androidx.compose.ui.graphics.Color.Black, if (dark) .76f else .42f).toArgb()
    val onButton: Int = colors.onPrimary.toArgb()
    val error: Int = colors.error.toArgb()
    val onError: Int = colors.onError.toArgb()
    val secondaryContainer: Int = colors.secondaryContainer.toArgb()
    val onSecondaryContainer: Int = colors.onSecondaryContainer.toArgb()
    val tertiaryContainer: Int = colors.tertiaryContainer.toArgb()
    val onTertiaryContainer: Int = colors.onTertiaryContainer.toArgb()
}
