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

package com.starception.submission.feature.prayertimes

import com.starception.submission.settings.components.GuideSection
import com.starception.submission.settings.components.appGuideAnchor
import com.starception.submission.core.model.deenly.InsightSearchProgress
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.starception.submission.core.designsystem.theme.homeFeedPalette
import com.starception.submission.core.designsystem.theme.drawHomeFeedGlow

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import com.starception.submission.core.designsystem.component.homeLocationNeedsCollapse
import com.starception.submission.core.designsystem.component.resolveHomePrayerRows
import com.starception.submission.core.designsystem.component.PrayerTileContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus.Denied
import com.google.accompanist.permissions.rememberPermissionState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.starception.submission.R
import com.starception.submission.core.designsystem.component.NiaBottomSheetDefaults
import com.starception.submission.core.designsystem.component.NiaBottomSheetDragHandle
import com.starception.submission.core.designsystem.component.NiaBottomSheetFrame
import com.starception.submission.core.designsystem.component.NiaBottomSheetTheme
import com.starception.submission.core.designsystem.component.NiaOutlinedButton
import com.starception.submission.core.designsystem.component.NiaButton
import com.starception.submission.core.designsystem.component.NiaTextButton
import com.starception.submission.core.designsystem.theme.LocalDarkTheme
import com.starception.submission.core.designsystem.theme.QuranFonts
import com.starception.submission.core.designsystem.theme.mainPageBackgroundBrush
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.feature.prayertimes.components.CompassPopupScreen
import com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint
import com.starception.submission.feature.prayertimes.data.PrayerTimesCalculator
import com.starception.submission.feature.prayertimes.utils.getCurrentDate
import com.starception.submission.feature.prayertimes.weather.AnimatedCurrentWeatherIcon
import com.starception.submission.feature.prayertimes.weather.AnimatedPrayerWeatherIcon
import com.starception.submission.feature.prayertimes.weather.CurrentWeather
import com.starception.submission.feature.prayertimes.weather.CurrentWeatherRepository
import com.starception.submission.feature.prayertimes.weather.MeteoconStyle
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherIntelligence
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherThresholdStore
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherThresholds
import com.starception.submission.feature.prayertimes.weather.PrayerWeatherVisual
import com.starception.submission.feature.prayertimes.weather.WeatherThresholdLevel
import com.starception.submission.feature.prayertimes.weather.getUpcomingPrayerForecastTarget
import com.starception.submission.feature.prayertimes.weather.humidityThresholdLevel
import com.starception.submission.feature.prayertimes.weather.prayerWeatherThresholdLevel
import com.starception.submission.feature.prayertimes.weather.prayerWeatherWarningDelayMillis
import com.starception.submission.feature.prayertimes.weather.primaryPrayerWeatherVisual
import com.starception.submission.feature.prayertimes.weather.rainThresholdLevel
import com.starception.submission.feature.prayertimes.weather.temperatureThresholdLevel
import com.starception.submission.feature.prayertimes.weather.weatherThresholdPreviewLevel
import com.starception.submission.feature.prayertimes.wobble.PrayerAlertState
import com.starception.submission.feature.prayertimes.wobble.PullToSyncContainer
import com.starception.submission.feature.quran.QuranPlayerViewModel
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource as composeArtworkPainter

private val PrayerReferenceInk = Color(0xFF0A0808)
private val PrayerReferenceCard = Color(0xFFFFFDF7)
private val PrayerReferenceSlate = Color(0xFF5D6574)
private val PrayerReferenceBlue = Color(0xFF4F779D)
private val PrayerReferenceRust = Color(0xFF99593C)
private val PrayerReferenceGold = Color(0xFFD8AB59)

private const val PERMISSION_ONBOARDING_PREFERENCES = "permission_onboarding_preferences"
private const val KEY_PERMISSION_ONBOARDING_COMPLETE = "initial_permission_flow_complete"
private enum class PermissionOnboardingStep {
    Intro,
    Location,
    Notifications,
    PhysicalActivity,
    Complete,
}

/**
 * A single permission line shown in the [PermissionPrimerDialog] so the user understands *why*
 * each permission is requested before the system dialog appears. Explaining the value up front
 * measurably increases the grant rate versus firing the raw OS prompt with no context.
 */
private data class PermissionRationale(
    val icon: ImageVector,
    val title: String,
    val description: String,
)

/**
 * A friendly priming dialog that explains why the app is about to request each permission. Shown
 * before the system prompts so the user grants with context, which significantly improves the
 * grant rate. "Continue" proceeds to the OS dialogs; "Not now" backs out without nagging again.
 */
@Composable
private fun PermissionPrimerDialog(
    rationales: List<PermissionRationale>,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = {
            androidx.compose.material3.Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            androidx.compose.material3.Text(
                text = "Get the most out of prayer times",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                androidx.compose.material3.Text(
                    text = "We'll ask for a few permissions next. Here's why each one helps:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                rationales.forEach { rationale ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                imageVector = rationale.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            androidx.compose.material3.Text(
                                text = rationale.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            androidx.compose.material3.Text(
                                text = rationale.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            NiaButton(onClick = onContinue) {
                androidx.compose.material3.Text("Continue")
            }
        },
        dismissButton = {
            NiaTextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("Not now")
            }
        },
    )
}

private data class PrayerTileWeatherAlert(
    val visual: PrayerWeatherVisual,
    val level: WeatherThresholdLevel,
)

/** Available height below the tile's unscrolled top, including any held banner above it. */
internal fun availableImmersiveInsightHeightPx(
    viewportBottomInWindowPx: Float,
    windowBottomInWindowPx: Float,
    tileTopInWindowPx: Float,
    scrollOffsetPx: Int,
    includeSystemBarArea: Boolean = false,
): Float {
    val visibleBottom = if (includeSystemBarArea && windowBottomInWindowPx > 0f) {
        windowBottomInWindowPx
    } else if (windowBottomInWindowPx > 0f) {
        minOf(viewportBottomInWindowPx, windowBottomInWindowPx)
    } else {
        viewportBottomInWindowPx
    }
    return (visibleBottom - tileTopInWindowPx - scrollOffsetPx).coerceAtLeast(0f)
}

internal fun shouldHideHomeNavigationForInsight(
    readerOpen: Boolean,
    scrollArmed: Boolean,
    scrollOffsetPx: Int,
    thresholdPx: Float,
    readerChromeHidden: Boolean = false,
): Boolean = readerOpen && (readerChromeHidden || (scrollArmed && scrollOffsetPx > thresholdPx))

internal fun shouldReplacePrayerBellWithWeather(
    prayerStatus: String,
    prayerTimeEditMode: Boolean,
): Boolean = !prayerTimeEditMode && (prayerStatus == "Current" || prayerStatus == "Next")

/** Chooses one tile for weather decoration, preferring the prayer already in progress. */
internal fun selectPrayerWeatherAlertTarget(
    prayersWithAlerts: Set<String>,
    statusForPrayer: (String) -> String,
): String? = prayersWithAlerts.firstOrNull { statusForPrayer(it) == "Current" }
    ?: prayersWithAlerts.firstOrNull { statusForPrayer(it) == "Next" }

private sealed interface CurrentWeatherLoadState {
    data object Loading : CurrentWeatherLoadState
    data object Unavailable : CurrentWeatherLoadState
    data class Available(val weather: CurrentWeather) : CurrentWeatherLoadState
}

/** Prayer-specific editor request. Never captures or changes a device-wide audio stream. */
internal object AdhanVolumeCapture {
    private val requestedPrayer = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val requests: kotlinx.coroutines.flow.StateFlow<String?> = requestedPrayer
    val prayer: String? get() = requestedPrayer.value

    fun beginSession(prayerName: String) {
        if (prayerName !in listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")) return
        requestedPrayer.value = prayerName
    }

    fun endSession() {
        requestedPrayer.value = null
    }
}

@Composable
private fun rememberCurrentWeatherLoadState(
    location: com.starception.submission.prayer.model.Location?,
): State<CurrentWeatherLoadState> = produceState<CurrentWeatherLoadState>(
    initialValue = CurrentWeatherLoadState.Loading,
    key1 = location?.latitude,
    key2 = location?.longitude,
) {
    value = CurrentWeatherLoadState.Loading
    val validLocation = location?.takeIf { it.isValid() }
    value = if (validLocation == null) {
        CurrentWeatherLoadState.Unavailable
    } else {
        CurrentWeatherRepository.get(
            latitude = validLocation.latitude,
            longitude = validLocation.longitude,
        )?.let { CurrentWeatherLoadState.Available(it) }
            ?: CurrentWeatherLoadState.Unavailable
    }
}

/**
 * PRAYER TIMES SCREEN: Main UI for displaying Islamic prayer times with Material 3 design
 *
 * This is the primary user interface for the prayer times feature, providing:
 *
 * VISUAL DESIGN:
 * - Material 3 expressive design with asymmetrical shapes
 * - Real-time prayer status updates (Current/Next/Upcoming)
 * - Layered background with gradient effects
 * - Responsive layout for different screen sizes
 *
 * FUNCTIONALITY:
 * - Live prayer time calculations with 3-second location timeout
 * - Smart permission handling (location and notifications)
 * - Real-time clock updates every minute
 * - Automatic refresh when permissions change
 * - Fallback to cached data or Dubai default
 *
 * STATE MANAGEMENT:
 * - Uses Compose state for reactive UI updates
 * - Background calculation to prevent UI blocking
 * - Error handling with graceful fallbacks
 *
 * PERMISSIONS:
 * - Requests location permission for accurate prayer times
 * - Requests notification permission for prayer alerts (Android 13+)
 * - Continues working without permissions using defaults
 *
 * EDIT THIS TO:
 * - Change UI design and colors
 * - Modify permission request strategy
 * - Add new prayer time display formats
 * - Include additional Islamic features
 */
/**
 * Main prayer times screen with comprehensive Islamic prayer time display
 *
 * This composable creates a full-screen prayer times interface with pull-to-refresh,
 * real-time updates, location services, and permission management.
 *
 * @param modifier Optional Modifier for customization
 *
 * SCREEN COMPONENTS:
 * - Header: Shows current location and date
 * - Prayer Cards: Individual prayer times with status indicators
 * - Real-time Clock: Updates every minute to show current prayer status
 * - Pull-to-Refresh: Manual location/calculation refresh
 * - Permission Handlers: Location and notification permission requests
 *
 * STATE MANAGEMENT:
 * - prayerTimes: Calculated Islamic prayer times for current location/date
 * - isLoading: Controls loading indicator visibility
 * - location: Human-readable location string for display
 * - currentTime: Live clock updated every minute
 * - Pull-to-refresh states: isRefreshing, pullOffset, isDragging
 *
 * CALCULATION FLOW:
 * 1. Request location permission if needed
 * 2. Get GPS coordinates or use cached location
 * 3. Calculate prayer times using astronomical algorithms
 * 4. Display results with real-time status updates
 * 5. Handle errors gracefully with fallback to defaults
 *
 * REFRESH BEHAVIOR:
 * - Automatic: Runs calculation on screen load and permission changes
 * - Manual: Pull-to-refresh gesture clears cache and recalculates
 * - Timeout: 3-second limit prevents infinite loading states
 *
 * DEBUG MONITORING:
 * - Watch LaunchedEffect blocks for initialization and refresh logic
 * - Monitor permission state changes and their effects
 * - Check pullOffset values during gesture interactions
 * - Verify currentTime updates every minute
 * - Track calculation timeouts and error handling
 */

/**
 * Helper function to get the Arabic font family based on user selection
 */
@Composable
private fun getSelectedArabicFontFamily(context: Context): androidx.compose.ui.text.font.FontFamily {
    val selectedFont = com.starception.submission.core.designsystem.theme.rememberArabicFontSelection(context).value

    return com.starception.submission.feature.surah.getArabicFontFamilyForSelection(selectedFont)
}

@OptIn(ExperimentalPermissionsApi::class, ExperimentalFoundationApi::class)
@Composable
fun PrayerTimesScreen(
    modifier: Modifier = Modifier,
    onSearchClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onSurahClick: (Int) -> Unit = {},
    onSurahClickWithAyah: (surahNumber: Int, ayahNumber: Int) -> Unit = { _, _ -> },
    onHadithClick: (collectionName: String, databaseFile: String, hadithNumber: Int) -> Unit = { _, _, _ -> },
    onFortressDuaClick: (com.starception.submission.core.duadatabase.Dua) -> Unit = {},
    onBukhariBookPlayClick: (Int) -> Unit = {},
    onShamayelBookPlayClick: (Int) -> Unit = {},
    onBukhariFeelingBlessedClick: () -> Unit = {},
    onShamayelFeelingBlessedClick: () -> Unit = {},
    // Full media-source router for the mini-bar title tap (surah/hadith/dua);
    // when null, falls back to the legacy surah-only behavior.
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
    val screenContext = LocalContext.current
    val dailyReadingPlayer: QuranPlayerViewModel = viewModel(
        key = "homeDailyReadingPlayer",
    ) {
        val audioDownloadHelper = EntryPointAccessors.fromApplication(
            screenContext.applicationContext,
            AudioDownloadHelperEntryPoint::class.java,
        ).audioDownloadHelper()
        QuranPlayerViewModel(screenContext.applicationContext, audioDownloadHelper)
    }
    val contextualDuasByChapter by produceState(
        initialValue = emptyMap<Int, List<com.starception.submission.core.duadatabase.Dua>>(),
        key1 = screenContext.applicationContext,
    ) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val entryPoint = EntryPointAccessors.fromApplication(
                    screenContext.applicationContext,
                    PrayerTimeCalculatorEntryPoint::class.java,
                )
                val repository = entryPoint.duaRepository()
                buildMap {
                    CONTEXTUAL_DUA_CHAPTER_IDS.forEach { chapterId ->
                        repository.getDuasByChapter(chapterId)
                            .takeIf { it.isNotEmpty() }
                            ?.let { put(chapterId, it) }
                    }
                }
            }.getOrElse { error ->
                Log.w("PrayerTimesScreen", "Unable to load contextual Fortress duas", error)
                emptyMap()
            }
        }
    }

    // COMPREHENSIVE UI LOGGING SYSTEM
    LaunchedEffect(Unit) {
        android.util.Log.i("PrayerTimesScreen", "")
        android.util.Log.i("PrayerTimesScreen", "🖼️ PRAYER TIMES SCREEN COMPOSITION")
        android.util.Log.i("PrayerTimesScreen", "=".repeat(60))
        android.util.Log.i("PrayerTimesScreen", "🚀 Screen initialization started")
        android.util.Log.i("PrayerTimesScreen", "⏰ Timestamp: ${LocalDateTime.now()}")
        android.util.Log.i("PrayerTimesScreen", "📱 Context: ${screenContext.javaClass.simpleName}")
        android.util.Log.i("PrayerTimesScreen", "")
    }

    // SHARED STATE - Only one tile can be in edit mode at a time
    var currentEditingTile by remember { mutableStateOf<String?>(null) }

    // SHARED STATE - Track which prayer card has swipe actions revealed (iOS-style)
    var revealedPrayerCard by remember { mutableStateOf<String?>(null) }
    var prayerTimeEditMode by rememberSaveable { mutableStateOf(false) }
    var showWeatherThresholds by rememberSaveable { mutableStateOf(false) }
    var prayerWeatherThresholds by remember {
        mutableStateOf(com.starception.submission.feature.prayertimes.weather.PrayerWeatherThresholds())
    }
    LaunchedEffect(Unit) {
        // SharedPreferences reads are disk I/O on first load; keep them off the Main thread.
        prayerWeatherThresholds = withContext(Dispatchers.IO) {
            PrayerWeatherThresholdStore.load(screenContext)
        }
    }
    var prayerTileWeatherAlerts by remember {
        mutableStateOf<Map<String, PrayerTileWeatherAlert>>(emptyMap())
    }
    var syncWeatherResult by remember { mutableStateOf<String?>(null) }
    val voiceFeedback by com.starception.submission.ui.search.SearchPrefillBus.voiceFeedbackState
        .collectAsStateWithLifecycle()

    LaunchedEffect(syncWeatherResult) {
        if (syncWeatherResult != null) {
            delay(10_000L)
            syncWeatherResult = null
        }
    }

    if (showWeatherThresholds) {
        PrayerWeatherThresholdSheet(
            thresholds = prayerWeatherThresholds,
            onDismiss = { showWeatherThresholds = false },
            onSave = { updated ->
                prayerWeatherThresholds = updated
                PrayerWeatherThresholdStore.save(screenContext, updated)
                showWeatherThresholds = false
            },
        )
    }

    LaunchedEffect(prayerTimeEditMode) {
        if (!prayerTimeEditMode) {
            revealedPrayerCard = null
            currentEditingTile = null
        }
    }

    // Track tile editing state changes
    LaunchedEffect(currentEditingTile) {
        android.util.Log.i("PrayerTimesScreen", "🔄 TILE EDITING STATE CHANGED")
        android.util.Log.i("PrayerTimesScreen", "  📝 Currently editing: ${currentEditingTile ?: "None"}")
        android.util.Log.i("PrayerTimesScreen", "  🔒 Other tiles locked: ${currentEditingTile != null}")
    }

    // TODO: Load actual prayer settings - for now use defaults to test functionality
    val prayerSettings = null

    // UI STATE MANAGEMENT - These control what the user sees
    // Only the in-memory cache is read here — it is pure RAM with no disk I/O.
    // The SharedPreferences cache and the device-country fallback (disk + asset
    // reads) are loaded off the Main thread in the INSTANT LOAD effect below.
    // Priority: 1. In-memory cache, 2. SharedPreferences cache, 3. Country fallback
    val (initialPrayerTimes, initialLocation, initialLoading) = remember {
        try {
            val entryPoint = EntryPointAccessors.fromApplication(
                screenContext.applicationContext,
                PrayerTimeCalculatorEntryPoint::class.java,
            )

            // PRIORITY 1: Check in-memory cache (fastest)
            val cache = entryPoint.locationCache()
            val cachedData = cache.getCachedPrayerTimes()

            if (cachedData != null) {
                val (cachedPrayerTimes, _, cachedLocationName) = cachedData
                if (cachedPrayerTimes != null && cachedLocationName != null) {
                    android.util.Log.d("PrayerScreen", "🚀 INSTANT STARTUP: Loaded from in-memory cache!")
                    return@remember Triple(cachedPrayerTimes, cachedLocationName, false)
                }
            }

            // PRIORITIES 2 & 3 involve disk/asset I/O and load asynchronously after
            // the first frame (see the INSTANT LOAD STRATEGY effect below).
            Triple(null, "", false)
        } catch (e: Exception) {
            android.util.Log.w("PrayerScreen", "Failed to read in-memory cache: ${e.message}")
            Triple(null, "", false)
        }
    }

    var prayerTimes by remember { mutableStateOf<com.starception.submission.prayer.model.DayPrayerTimes?>(initialPrayerTimes) } // Calculated prayer times
    var isLoading by remember { mutableStateOf(initialLoading) } // Start with no loading if we have cached data
    var location by remember { mutableStateOf(initialLocation) } // Location display text

    // COMPREHENSIVE DATA STATE LOGGING
    LaunchedEffect(prayerTimes) {
        android.util.Log.i("PrayerTimesScreen", "🕌 PRAYER TIMES DATA STATE CHANGED")
        if (prayerTimes != null) {
            android.util.Log.i("PrayerTimesScreen", "  ✅ Prayer times available")
            android.util.Log.i("PrayerTimesScreen", "  📅 Date: ${prayerTimes!!.date.toLocalDate()}")
            android.util.Log.i("PrayerTimesScreen", "  📍 Location: ${prayerTimes!!.location.getDisplayName()}")
            android.util.Log.i("PrayerTimesScreen", "  🌄 Fajr: ${prayerTimes!!.fajr}")
            android.util.Log.i("PrayerTimesScreen", "  🌅 Sunrise: ${prayerTimes!!.sunrise}")
            android.util.Log.i("PrayerTimesScreen", "  ☀️ Dhuhr: ${prayerTimes!!.dhuhr}")
            android.util.Log.i("PrayerTimesScreen", "  🌇 Asr: ${prayerTimes!!.asr}")
            android.util.Log.i("PrayerTimesScreen", "  🌆 Maghrib: ${prayerTimes!!.maghrib}")
            android.util.Log.i("PrayerTimesScreen", "  🌙 Isha: ${prayerTimes!!.isha}")
        } else {
            android.util.Log.w("PrayerTimesScreen", "  ❌ No prayer times available")
        }
    }

    LaunchedEffect(isLoading) {
        android.util.Log.i("PrayerTimesScreen", "⏳ LOADING STATE CHANGED: ${if (isLoading) "LOADING" else "IDLE"}")
    }

    LaunchedEffect(location) {
        android.util.Log.i("PrayerTimesScreen", "📍 LOCATION DISPLAY CHANGED: $location")
    }

    // REAL-TIME CLOCK STATE - Updates every minute for live prayer status
    var currentTime by remember { mutableStateOf(LocalTime.now()) }

    val prayedPrayersToday by com.starception.submission.util.PrayerTracker
        .prayedPrayersToday
        .collectAsStateWithLifecycle()
    val prayedCount = prayedPrayersToday.size
    val detectedActivity by com.starception.submission.util.ActivityTracker.currentActivity
        .collectAsStateWithLifecycle()

    // Track current time updates for prayer status calculations
    LaunchedEffect(currentTime) {
        com.starception.submission.util.PrayerTracker.refreshToday()
        android.util.Log.d("PrayerTimesScreen", "⏰ CURRENT TIME UPDATED: $currentTime")
        prayerTimes?.let { times ->
            val nextPrayer = times.getNextPrayer()
            android.util.Log.d("PrayerTimesScreen", "  🔔 Next prayer: ${nextPrayer?.name ?: "None today"}")
            android.util.Log.d(
                "PrayerTimesScreen",
                "  ⏱️ Time until next: ${nextPrayer?.let {
                    val duration = Duration.between(currentTime, it.time)
                    "${duration.toHours()}h ${duration.toMinutes() % 60}m"
                } ?: "N/A"}",
            )
        }
    }

    // PULL-TO-REFRESH STATE - Simple implementation
    // Single source of truth: read straight from the hoisted VM flag.
    // All writes go through onSetSyncing so the app-level container on other
    // tabs sees the same value. (Previous mirror-state approach used a
    // remember(key) that snapped the reset signal mid-flight.)
    val isRefreshing = isSyncingExternal
    var isDragging by remember { mutableStateOf(false) }

    // Track refresh state changes
    LaunchedEffect(isRefreshing) {
        android.util.Log.i("PrayerTimesScreen", "🔄 REFRESH STATE CHANGED: ${if (isRefreshing) "REFRESHING" else "IDLE"}")
    }

    // LOCATION SERVICE PROMPT STATE
    var showLocationServiceDialog by remember { mutableStateOf(false) }
    var locationServiceCheckPending by remember { mutableStateOf(false) }

    // COMPASS POPUP STATE - Shows large compass with calibration guidance
    var showCompassPopup by remember { mutableStateOf(false) }

    // ISLAMIC QUIZ STATE - A short citation-backed game from the voice nudge
    var showIslamicQuiz by remember { mutableStateOf(false) }

    // INTERACTIVE PRAYER DIAL POPUP STATE
    var popupDialState by remember { mutableStateOf<String?>(null) } // null means closed, non-null means open with that prayer name

    // Clean up popup state when navigating away to prevent lingering shadow effects
    DisposableEffect(Unit) {
        onDispose {
            popupDialState = null
        }
    }

    // BACKDROP FOR CONTROL CENTER - captures live app content for glass blur effect
    val controlCenterBackdrop = rememberLayerBackdrop()

    val hapticFeedback = LocalHapticFeedback.current

    // OBSERVE PRAYER OFFSETS FROM REPOSITORY FLOW - Automatically updates when settings change!
    val repository = remember {
        val entryPoint = EntryPointAccessors.fromApplication(
            screenContext.applicationContext,
            com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
        )
        val repo = entryPoint.prayerSettingsRepository()
        val instanceId = System.identityHashCode(repo).toString(16)
        android.util.Log.d("PrayerTimesScreen", "📍 REPOSITORY INSTANCE OBTAINED: $instanceId")
        repo
    }

    // AI SUGGESTION REPOSITORY - For AI-powered prayer time offset suggestions
    val suggestionRepository = remember {
        val entryPoint = EntryPointAccessors.fromApplication(
            screenContext.applicationContext,
            com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
        )
        entryPoint.prayerTimeSuggestionRepository()
    }

    // Observe the reactive flow - this automatically updates when Prayer Settings changes!
    val calculationSettings = repository.calculationSettingsFlow.collectAsState().value
    val storedOffsets = calculationSettings.timeOffsets

    LaunchedEffect(prayerTimes, storedOffsets, prayerWeatherThresholds, currentTime) {
        val times = prayerTimes
        if (times == null) {
            prayerTileWeatherAlerts = emptyMap()
            return@LaunchedEffect
        }

        val date = LocalDate.now()
        val adjustedTimes = mapOf(
            "Fajr" to LocalDateTime.of(date, times.fajr)
                .plusMinutes(storedOffsets.fajr.toLong()),
            "Dhuhr" to LocalDateTime.of(date, times.dhuhr)
                .plusMinutes(storedOffsets.dhuhr.toLong()),
            "Asr" to LocalDateTime.of(date, times.asr)
                .plusMinutes(storedOffsets.asr.toLong()),
            "Maghrib" to LocalDateTime.of(date, times.maghrib)
                .plusMinutes(storedOffsets.maghrib.toLong()),
            "Isha" to LocalDateTime.of(date, times.isha)
                .plusMinutes(storedOffsets.isha.toLong()),
        )
        val forecasts = CurrentWeatherRepository.getPrayerForecasts(
            latitude = times.location.latitude,
            longitude = times.location.longitude,
            date = date,
            times = adjustedTimes.mapValues { it.value.toLocalTime() },
        )
        val now = LocalDateTime.of(date, currentTime)
        prayerTileWeatherAlerts = forecasts.mapNotNull { (prayerName, forecast) ->
            val occurrence = adjustedTimes[prayerName] ?: return@mapNotNull null
            // Keep the current prayer's warning briefly after its start, but do not
            // decorate completed prayers with weather that is no longer actionable.
            if (occurrence.isBefore(now.minusMinutes(30))) return@mapNotNull null
            val insight = PrayerWeatherIntelligence.create(
                prayerName = prayerName,
                forecast = forecast,
                thresholds = prayerWeatherThresholds,
            ) ?: return@mapNotNull null
            val visual = primaryPrayerWeatherVisual(insight.summary)
                ?: return@mapNotNull null
            prayerName to PrayerTileWeatherAlert(
                visual = visual,
                level = prayerWeatherThresholdLevel(
                    summary = insight.summary,
                    thresholds = prayerWeatherThresholds,
                ),
            )
        }.toMap()
    }

    val prayerTileWeatherAlertTarget = remember(
        prayerTileWeatherAlerts,
        currentTime,
        prayerTimes,
    ) {
        selectPrayerWeatherAlertTarget(prayerTileWeatherAlerts.keys) { prayerName ->
            PrayerTimeHelpers.getPrayerStatus(prayerName, currentTime, prayerTimes)
        }
    }

    // Observe AI suggestions flow
    val aiSuggestions = suggestionRepository.suggestions.collectAsState().value

    // Observe notification preferences for per-prayer notification toggles
    val notificationPreferences = repository.notificationPreferencesFlow.collectAsState().value

    // FIRST-RUN: if "Silent During Prayer" is on (default) but the app lacks Do-Not-Disturb
    // access, show a one-time explainer that opens the DND access settings.
    var showDndDialog by remember { mutableStateOf(false) }
    LaunchedEffect(notificationPreferences.silentDuringPrayerEnabled) {
        val nm = screenContext.getSystemService(android.content.Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        if (notificationPreferences.silentDuringPrayerEnabled &&
            !nm.isNotificationPolicyAccessGranted &&
            !repository.hasShownDndPrompt()
        ) {
            showDndDialog = true
        }
    }
    if (showDndDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                repository.markDndPromptShown()
                showDndDialog = false
            },
            title = { Text("Silence phone during prayer?") },
            text = {
                Text(
                    "Now in Android can automatically turn on Do Not Disturb at prayer time " +
                        "so you're not interrupted, then restore it afterward. This needs " +
                        "Do Not Disturb access — you can grant it on the next screen.",
                )
            },
            confirmButton = {
                NiaTextButton(onClick = {
                    repository.markDndPromptShown()
                    showDndDialog = false
                    com.starception.submission.prayer.silent.openDndAccessSettings(screenContext)
                }) { Text("Allow") }
            },
            dismissButton = {
                NiaTextButton(onClick = {
                    repository.markDndPromptShown()
                    showDndDialog = false
                }) { Text("Not now") }
            },
        )
    }

    // Log whenever calculationSettings changes (BEFORE extracting offsets)
    LaunchedEffect(calculationSettings) {
        android.util.Log.d("PrayerTimesScreen", "📥 CALCULATION SETTINGS RECEIVED FROM FLOW:")
        android.util.Log.d("PrayerTimesScreen", "   📦 Full settings object: $calculationSettings")
        android.util.Log.d("PrayerTimesScreen", "   🕰️ timeOffsets object: ${calculationSettings.timeOffsets}")
        android.util.Log.d("PrayerTimesScreen", "   ⏰ Timestamp: ${System.currentTimeMillis()}")
    }

    // Log whenever offsets change (AFTER extracting from settings)
    LaunchedEffect(storedOffsets) {
        android.util.Log.d("PrayerTimesScreen", "🔄 OFFSETS UPDATED FROM FLOW:")
        android.util.Log.d("PrayerTimesScreen", "   🌅 Fajr: ${storedOffsets.fajr}")
        android.util.Log.d("PrayerTimesScreen", "   🌄 Sunrise: ${storedOffsets.sunrise}")
        android.util.Log.d("PrayerTimesScreen", "   🌞 Dhuhr: ${storedOffsets.dhuhr}")
        android.util.Log.d("PrayerTimesScreen", "   🌇 Asr: ${storedOffsets.asr}")
        android.util.Log.d("PrayerTimesScreen", "   🌆 Maghrib: ${storedOffsets.maghrib}")
        android.util.Log.d("PrayerTimesScreen", "   🌙 Isha: ${storedOffsets.isha}")
        android.util.Log.d("PrayerTimesScreen", "   📊 Total non-zero offsets: ${listOf(storedOffsets.fajr, storedOffsets.sunrise, storedOffsets.dhuhr, storedOffsets.asr, storedOffsets.maghrib, storedOffsets.isha).count { it != 0 }}")
        android.util.Log.d("PrayerTimesScreen", "   ⏰ Timestamp: ${System.currentTimeMillis()}")
    }

    // Log whenever notification preferences change
    LaunchedEffect(notificationPreferences) {
        android.util.Log.d("PrayerTimesScreen", "🔔 NOTIFICATION PREFERENCES UPDATED FROM FLOW:")
        android.util.Log.d("PrayerTimesScreen", "   📱 Master toggle: ${notificationPreferences.notificationsEnabled}")
        android.util.Log.d("PrayerTimesScreen", "   🌅 Fajr: ${notificationPreferences.fajrNotificationEnabled}")
        android.util.Log.d("PrayerTimesScreen", "   🌞 Dhuhr: ${notificationPreferences.dhuhrNotificationEnabled}")
        android.util.Log.d("PrayerTimesScreen", "   🌇 Asr: ${notificationPreferences.asrNotificationEnabled}")
        android.util.Log.d("PrayerTimesScreen", "   🌆 Maghrib: ${notificationPreferences.maghribNotificationEnabled}")
        android.util.Log.d("PrayerTimesScreen", "   🌙 Isha: ${notificationPreferences.ishaNotificationEnabled}")
    }

    // Helper function to toggle prayer notification and update scheduled notifications
    val togglePrayerNotificationAndUpdate: (String, Boolean) -> Unit = { prayerName, enabled ->
        repository.togglePrayerNotification(prayerName, enabled)
        // Update scheduled notifications to reflect the change
        try {
            val serviceManager = dagger.hilt.android.EntryPointAccessors.fromApplication(
                screenContext.applicationContext,
                com.starception.submission.prayer.service.PrayerNotificationServiceManagerEntryPoint::class.java,
            ).prayerNotificationServiceManager()
            serviceManager.updatePrayerNotifications()
            android.util.Log.i("PrayerTimesScreen", "🔔 NOTIFICATIONS UPDATED: $prayerName ${if (enabled) "enabled" else "disabled"}")
        } catch (e: Exception) {
            android.util.Log.e("PrayerTimesScreen", "❌ Failed to update notifications after toggle", e)
        }
    }

    // Fetch AI suggestions when prayer times are available
    LaunchedEffect(prayerTimes, calculationSettings) {
        if (prayerTimes != null) {
            kotlinx.coroutines.Dispatchers.IO.let { dispatcher ->
                kotlinx.coroutines.withContext(dispatcher) {
                    try {
                        android.util.Log.d("PrayerTimesScreen", "✨ Fetching AI suggestions for prayer times...")
                        suggestionRepository.fetchSuggestions(
                            ourCalculatedTimes = prayerTimes!!,
                            settings = com.starception.submission.prayer.model.PrayerSettings(
                                calculationMethod = calculationSettings.calculationMethod,
                                asrMadhhab = calculationSettings.asrMadhhab,
                                timeOffsets = storedOffsets,
                            ),
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("PrayerTimesScreen", "❌ Failed to fetch AI suggestions: ${e.message}")
                    }
                }
            }
        }
    }

    // Helper function to apply AI suggestion
    val applySuggestion: (String, Int) -> Unit = { prayerName, suggestedOffset ->
        if (!prayerTimeEditMode) {
            android.util.Log.d(
                "PrayerTimesScreen",
                "Ignoring AI suggestion for $prayerName while prayer schedule is locked",
            )
        } else {
            kotlinx.coroutines.MainScope().launch {
                try {
                    repository.updateSinglePrayerOffset(prayerName, suggestedOffset)
                    android.util.Log.i("PrayerTimesScreen", "✨ AI suggestion applied: $prayerName → $suggestedOffset minutes")
                } catch (e: Exception) {
                    android.util.Log.e("PrayerTimesScreen", "❌ Failed to apply suggestion: ${e.message}")
                }
            }
        }
    }

    // Helper function to get AI suggestion for a specific prayer
    val getSuggestionFor: (String) -> com.starception.submission.prayer.model.PrayerTimeSuggestion? = { prayerName ->
        aiSuggestions.getSuggestionFor(prayerName)
    }

    // LOCATION SERVICE - For Qibla compass functionality
    val locationService = remember {
        val entryPoint = EntryPointAccessors.fromApplication(
            screenContext.applicationContext,
            PrayerTimeCalculatorEntryPoint::class.java,
        )
        entryPoint.enhancedLocationService()
    }

    // REFRESH LOGIC - Handle pull-to-refresh action with location service checking
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            syncWeatherResult = null
            // Track visual start time — ensures minimum 3s hold for sync progress animation
            val visualStartTime = System.currentTimeMillis()
            try {
                // LOCATION SERVICE CHECK: Verify location services before proceeding
                android.util.Log.d("PullToRefresh", "=== STARTING PULL-TO-REFRESH DEBUG ===")
                android.util.Log.d("PullToRefresh", "User initiated prayer times refresh with location service validation")

                // Get location service to check if services are enabled
                val entryPoint = EntryPointAccessors.fromApplication(
                    screenContext.applicationContext,
                    PrayerTimeCalculatorEntryPoint::class.java,
                )
                val locationService = entryPoint.enhancedLocationService()

                val hasPermission = locationService.hasLocationPermission()
                val servicesEnabled = locationService.isLocationEnabled()

                android.util.Log.d("PullToRefresh", "Location permission granted: $hasPermission")
                android.util.Log.d("PullToRefresh", "Location services enabled: $servicesEnabled")

                // CHECK: If location services are not fully available, prompt user
                if (!hasPermission) {
                    android.util.Log.w("PullToRefresh", "⚠️  LOCATION PERMISSION NOT GRANTED!")
                    android.util.Log.w("PullToRefresh", "User has not granted location permission")
                    android.util.Log.w("PullToRefresh", "Will proceed with cached/default location but showing advisory")

                    // Continue with cached/default but don't show dialog for permission (handled by permission UI)
                } else if (!servicesEnabled) {
                    android.util.Log.w("PullToRefresh", "⚠️  LOCATION SERVICES DISABLED!")
                    android.util.Log.w("PullToRefresh", "User has granted permission but turned off location services")
                    android.util.Log.w("PullToRefresh", "Showing dialog to prompt user to enable location services")

                    // Stop refresh and show dialog
                    onSetSyncing(false)
                    isLoading = false
                    showLocationServiceDialog = true
                    return@LaunchedEffect
                } else {
                    android.util.Log.d("PullToRefresh", "✅ Location permission and services are both available")
                }

                // Step 1: Clear in-memory cache to force GPS location fetch and prayer calculation
                android.util.Log.d("PullToRefresh", "STEP 1: Clearing LocationCache to force fresh GPS and calculations...")
                try {
                    // Access the LocationCache service through Hilt dependency injection
                    val entryPoint = EntryPointAccessors.fromApplication(
                        screenContext.applicationContext,
                        PrayerTimeCalculatorEntryPoint::class.java,
                    )
                    val cache = entryPoint.locationCache()
                    cache.clearCache()
                    android.util.Log.d("PullToRefresh", "✓ Cache cleared - next calculation will fetch fresh GPS location")
                } catch (e: Exception) {
                    android.util.Log.e("PullToRefresh", "❌ CRITICAL: Failed to clear cache: ${e.message}", e)
                    // Continue anyway - calculation may still work with cached data
                }

                // Don't set isLoading = true here — PullToSyncContainer already shows
                // "Syncing your data" with a spinner. Setting isLoading replaces the
                // prayer tiles with a loading spinner, causing a visual blink.

                // Calculate with 3-second timeout to prevent infinite loading
                android.util.Log.d("PullToRefresh", "STEP 2: Starting prayer time calculation with 3-second timeout...")
                android.util.Log.d("PullToRefresh", "CURRENT LOCATION BEFORE REFRESH: \"$location\"")
                val startTime = System.currentTimeMillis()
                try {
                    // Run calculation with timeout protection
                    android.util.Log.d("PullToRefresh", "TIMEOUT PROTECTION: Calculation has maximum 3000ms to complete")
                    withTimeout(3000L) {
                        withContext(Dispatchers.Default) {
                            android.util.Log.d("PullToRefresh", "CALCULATION START: Creating PrayerTimesCalculator and running calculation")
                            android.util.Log.d("PullToRefresh", "FORCE GPS REFRESH: true - will skip saved location and fetch fresh GPS")
                            val calculator = PrayerTimesCalculator(screenContext)
                            val result = calculator.calculateDefaultPrayerTimes(forceGpsRefresh = true)

                            android.util.Log.d("PullToRefresh", "CALCULATION RESULT: Prayer times = ${if (result.first != null) "SUCCESS" else "NULL"}")
                            android.util.Log.d("PullToRefresh", "CALCULATION RESULT: New location = \"${result.second}\"")
                            android.util.Log.d("PullToRefresh", "LOCATION COMPARISON: Old=\"$location\" → New=\"${result.second}\"")
                            android.util.Log.d("PullToRefresh", "LOCATION CHANGED: ${location != result.second}")

                            prayerTimes = result.first // Calculated prayer times (or null if failed)
                            location = result.second // Location name for display

                            android.util.Log.d("PullToRefresh", "STATE UPDATED: location variable now = \"$location\"")
                        }
                    }
                    android.util.Log.d("PullToRefresh", "Calculation completed successfully in ${System.currentTimeMillis() - startTime}ms")
                    android.util.Log.d("PullToRefresh", "FINAL LOCATION AFTER REFRESH: \"$location\"")
                    prayerTimes?.let { refreshedTimes ->
                        val target = getUpcomingPrayerForecastTarget(
                            prayerTimes = refreshedTimes,
                            timeOffsets = storedOffsets,
                            now = LocalDateTime.now(),
                        )
                        val displayName = getPrayerDisplayName(target.prayerName, target.date)
                        val insight = withTimeoutOrNull(3_500L) {
                            CurrentWeatherRepository.getPrayerInsight(
                                latitude = refreshedTimes.location.latitude,
                                longitude = refreshedTimes.location.longitude,
                                prayerName = displayName,
                                prayerDate = target.date,
                                prayerTime = target.time,
                                forceRefresh = true,
                                thresholds = prayerWeatherThresholds,
                            )
                        }
                        syncWeatherResult = insight?.compactText
                    }
                } catch (e: TimeoutCancellationException) {
                    android.util.Log.w("PullToRefresh", "Calculation timed out after 3 seconds, keeping existing data")
                    // Keep current prayer times if they exist, or show default location
                    if (prayerTimes == null) {
                        location = "Location unavailable"
                    }
                }
            } catch (e: Exception) {
                // Handle any other errors gracefully
                android.util.Log.e("PullToRefresh", "Error during refresh: ${e.message}")
            } finally {
                // Ensure minimum 3s visual hold for Fitbit-style sync progress animation
                val elapsed = System.currentTimeMillis() - visualStartTime
                val minVisualDuration = 3000L
                if (elapsed < minVisualDuration) {
                    android.util.Log.d("PullToRefresh", "⏳ Holding sync animation for ${minVisualDuration - elapsed}ms more (elapsed: ${elapsed}ms)")
                    delay(minVisualDuration - elapsed)
                }
                // Always reset loading and refresh states after visual hold
                isLoading = false
                onSetSyncing(false)
            }
        }
    }

    // PERMISSION MANAGEMENT - Handle user permissions gracefully
    // Notification permission for prayer alerts (Android 13+)
    val notificationPermissionState = rememberPermissionState(
        permission = Manifest.permission.POST_NOTIFICATIONS,
    )

    // Location permission for accurate prayer times (or fallback to default)
    val locationPermissionState = rememberPermissionState(
        permission = Manifest.permission.ACCESS_FINE_LOCATION,
    )

    // Activity recognition permission for activity detection
    val activityRecognitionPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        rememberPermissionState(
            permission = Manifest.permission.ACTIVITY_RECOGNITION,
        )
    } else {
        null // Not needed on older Android versions
    }

    // NOTE: Activity-recognition permission is intentionally NOT auto-requested here anymore.
    // It is now handled by the sequential onboarding wizard below (PhysicalActivity step), which
    // shows the "why we need these permissions" primer first. Firing a raw request here caused the
    // OS activity dialog to pop up on top of that primer.

    // Storage/Media audio permission for Quran playback from SD card
    // This will be requested only when user tries to play Quran audio
    val audioPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // Android 13+ uses READ_MEDIA_AUDIO
        rememberPermissionState(
            permission = Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        // Android 12 and below use READ_EXTERNAL_STORAGE
        rememberPermissionState(
            permission = Manifest.permission.READ_EXTERNAL_STORAGE,
        )
    }

    val nudgeDay = LocalDate.now().toString()
    val homeAssets = remember(screenContext.applicationContext) {
        val entryPoint = EntryPointAccessors.fromApplication(
            screenContext.applicationContext,
            com.starception.submission.voice.SherpaOnnxTtsEntryPoint::class.java,
        )
        entryPoint.assetRepository()
    }
    val nowNudgeKnowledgeProvider = remember(screenContext.applicationContext) {
        NowNudgeKnowledgeProvider.create(
            context = screenContext.applicationContext,
            assetRepository = homeAssets,
            duaRepository = EntryPointAccessors.fromApplication(
                screenContext.applicationContext,
                PrayerTimeCalculatorEntryPoint::class.java,
            ).duaRepository(),
        )
    }
    var modelKnowledgeCandidate by remember(nudgeDay) {
        mutableStateOf<NowNudgeKnowledgeCandidate?>(null)
    }
    // Always open with the first insight tile in its expanded stage; the
    // pager's collapse control returns to the compact grid for the session.
    var expandedInsightPage by rememberSaveable { mutableStateOf<Int?>(0) }
    val preparedAiReadings = remember(screenContext.applicationContext) { PreparedInsightReadings.ai(screenContext) }
    val liveInterestRoutine = remember(prayerTimes, currentTime.hour, currentTime.minute) {
        NowNudgeKnowledgeRankingContext(nowMinute = currentTime.hour * 60 + currentTime.minute,
            currentPrayer = prayerTimes?.getActualPrayers(currentTime)?.firstOrNull { it.isCurrently }?.name,
            routinePrayerSchedule = prayerTimes?.homeRoutineSchedule()).interestRoutine
    }
    val liveSuggestionContextKey = "$nudgeDay|${prayerTimes?.getActualPrayers(currentTime)?.firstOrNull { it.isCurrently }?.name ?: (currentTime.hour / 3)}|interests-heading-v1|${liveInterestRoutine?.name ?: "DAYTIME"}|${com.starception.submission.ml.DeenlyKnowledgeModel.ANSWER_MODEL_SHA256}"
    var suggestionContextKey by remember { mutableStateOf(liveSuggestionContextKey) }
    LaunchedEffect(liveSuggestionContextKey, expandedInsightPage) {
        if (expandedInsightPage != 4) suggestionContextKey = liveSuggestionContextKey
    }
    var aiModelDownloadTick by remember { mutableStateOf(0) }
    // File metadata can take multiple frames on device storage. Never stat the
    // model from composition, which also reruns during scrolling and clock updates.
    val screenKnowledgeModelAvailable by produceState(
        false, screenContext.applicationContext, aiModelDownloadTick, nudgeDay,
    ) {
        value = withContext(Dispatchers.IO) {
            com.starception.submission.ml.DeenlyKnowledgeModel(screenContext.applicationContext)
                .isKnowledgeModelAvailable()
        }
    }
    val expandedAiKey = "$suggestionContextKey|$screenKnowledgeModelAvailable"
    var expandedAiCandidate by remember(expandedAiKey) {
        mutableStateOf(preparedAiReadings.peek(expandedAiKey)?.takeIf { it.modelGenerated || it.interestRoutine != null })
    }
    var expandedAiProgress by remember(nudgeDay) { mutableStateOf(InsightSearchProgress()) }
    var expandedAiSearchFailed by remember(nudgeDay) { mutableStateOf(false) }
    var expandedAiLoading by remember(expandedAiKey) { mutableStateOf(false) }
    var botSourceVariation by rememberSaveable(nudgeDay) { mutableIntStateOf(0) }
    val nudgePreferences = remember(screenContext) {
        screenContext.getSharedPreferences("deenly_nudge", Context.MODE_PRIVATE)
    }
    var dismissedNudgeIds by remember(nudgeDay) {
        val storedDay = nudgePreferences.getString("dismissed_day", null)
        mutableStateOf(
            if (storedDay == nudgeDay) {
                nudgePreferences.getStringSet("dismissed_ids", emptySet()).orEmpty().toSet()
            } else {
                emptySet()
            },
        )
    }
    val contextualNudgeRecommendation = remember(
        nudgeDay,
        currentTime.hour,
        contextualDuasByChapter,
        liveInterestRoutine,
    ) {
        buildContextualInsightRecommendation(
            date = LocalDate.now(),
            time = currentTime,
            fortressDuasByChapter = contextualDuasByChapter,
            preferredRoutine = liveInterestRoutine,
        )
    }
    var launchGreetingPending by rememberSaveable { mutableStateOf(true) }
    val launchGreeting = remember(currentTime.hour) {
        val timeGreeting = when (currentTime.hour) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
        com.starception.submission.core.model.deenly.DeenlyNudge(
            id = "launch-greeting",
            action = com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
            label = "Assalamu alaikum. $timeGreeting",
        )
    }
    val deenlyNudge = remember(
        prayerTimes,
        currentTime,
        prayedPrayersToday,
        detectedActivity,
        mediaState.playback.isPlaying,
        dailyReadingPlayer.isPlaying,
        locationPermissionState.status,
        contextualNudgeRecommendation,
        modelKnowledgeCandidate,
        launchGreetingPending,
        launchGreeting,
        dismissedNudgeIds,
    ) {
        val times = prayerTimes
        val currentPrayer = times?.getActualPrayers(currentTime)?.firstOrNull { it.isCurrently }
        val nextPrayer = times?.getNextPrayer(currentTime)
        com.starception.submission.core.model.deenly.selectDeenlyNudge(
            com.starception.submission.core.model.deenly.DeenlyNudgeContext(
                nowMinute = (currentTime.hour * 60) + currentTime.minute,
                currentPrayer = currentPrayer?.name,
                currentPrayerMinute = currentPrayer?.time?.let { (it.hour * 60) + it.minute },
                nextPrayer = nextPrayer?.name,
                nextPrayerMinute = nextPrayer?.time?.let { (it.hour * 60) + it.minute },
                completedPrayers = prayedPrayersToday,
                activity = when {
                    detectedActivity.startsWith("Driving", ignoreCase = true) ->
                        com.starception.submission.core.model.deenly.DeenlyActivity.DRIVING
                    detectedActivity.startsWith("Praying", ignoreCase = true) ->
                        com.starception.submission.core.model.deenly.DeenlyActivity.PRAYING
                    detectedActivity.startsWith("Detect", ignoreCase = true) ||
                        detectedActivity.startsWith("Initial", ignoreCase = true) ||
                        detectedActivity.contains("error", ignoreCase = true) ->
                        com.starception.submission.core.model.deenly.DeenlyActivity.UNKNOWN
                    else -> com.starception.submission.core.model.deenly.DeenlyActivity.OTHER
                },
                isMediaPlaying = mediaState.playback.isPlaying || dailyReadingPlayer.isPlaying,
                hasVerifiedLocation = locationPermissionState.status is
                    com.google.accompanist.permissions.PermissionStatus.Granted,
                hasQuizAvailable = true,
                launchNudge = launchGreeting.takeIf { launchGreetingPending },
                knowledgeNudge = modelKnowledgeCandidate?.nudge,
                fallbackNudges = listOf(
                    com.starception.submission.core.model.deenly.DeenlyNudge(
                        id = "contextual-${contextualNudgeRecommendation.target.hashCode()}",
                        action = com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION,
                        label = contextualNudgeRecommendation.title,
                        actionId = contextualNudgeRecommendation.target.deenlyActionId,
                    ),
                ),
                dismissedIds = dismissedNudgeIds,
            ),
        )
    }
    var completedNudgeId by rememberSaveable { mutableStateOf<String?>(null) }
    var botPresentedNudge by remember { mutableStateOf<com.starception.submission.core.model.deenly.DeenlyNudge?>(null) }
    val activeNudge = botPresentedNudge ?: deenlyNudge?.takeUnless {
        it.id == completedNudgeId
    }

    val botAppSituation = remember(
        prayerTimes,
        currentTime,
        prayedPrayersToday,
        detectedActivity,
        mediaState.playback.isPlaying,
        dailyReadingPlayer.isPlaying,
        locationPermissionState.status,
    ) {
        val currentPrayer = prayerTimes
            ?.getActualPrayers(currentTime)
            ?.firstOrNull { it.isCurrently }
            ?.name
            ?: "none"
        val nextPrayer = prayerTimes?.getNextPrayer(currentTime)?.name ?: "unknown"
        val activity = when {
            detectedActivity.startsWith("Driving", ignoreCase = true) -> "driving"
            detectedActivity.startsWith("Praying", ignoreCase = true) -> "praying"
            detectedActivity.startsWith("Detect", ignoreCase = true) ||
                detectedActivity.startsWith("Initial", ignoreCase = true) ||
                detectedActivity.contains("error", ignoreCase = true) -> "unknown"
            else -> "other"
        }
        buildString {
            append("Local time ${currentTime.hour.toString().padStart(2, '0')}:")
            append(currentTime.minute.toString().padStart(2, '0'))
            append("; current prayer $currentPrayer; next prayer $nextPrayer")
            append("; completed prayers ${prayedPrayersToday.size}; activity $activity")
            append(
                if (mediaState.playback.isPlaying || dailyReadingPlayer.isPlaying) {
                    "; audio playing"
                } else {
                    "; audio idle"
                },
            )
            append(
                if (
                    locationPermissionState.status is
                    com.google.accompanist.permissions.PermissionStatus.Granted
                ) {
                    "; location available"
                } else {
                    "; location unavailable"
                },
            )
        }
    }
    val botKnowledgeRankingContext = remember(
        prayerTimes,
        currentTime,
        prayedPrayersToday,
        detectedActivity,
        mediaState.playback.isPlaying,
        dailyReadingPlayer.isPlaying,
        locationPermissionState.status,
        dismissedNudgeIds,
    ) {
        val activity = when {
            detectedActivity.startsWith("Driving", ignoreCase = true) ->
                com.starception.submission.core.model.deenly.DeenlyActivity.DRIVING
            detectedActivity.startsWith("Praying", ignoreCase = true) ->
                com.starception.submission.core.model.deenly.DeenlyActivity.PRAYING
            detectedActivity.startsWith("Detect", ignoreCase = true) ||
                detectedActivity.startsWith("Initial", ignoreCase = true) ||
                detectedActivity.contains("error", ignoreCase = true) ->
                com.starception.submission.core.model.deenly.DeenlyActivity.UNKNOWN
            else -> com.starception.submission.core.model.deenly.DeenlyActivity.OTHER
        }
        NowNudgeKnowledgeRankingContext(
            nowMinute = (currentTime.hour * 60) + currentTime.minute,
            nowEpochMillis = System.currentTimeMillis(),
            currentPrayer = prayerTimes
                ?.getActualPrayers(currentTime)
                ?.firstOrNull { it.isCurrently }
                ?.name,
            nextPrayer = prayerTimes?.getNextPrayer(currentTime)?.name,
            completedPrayerCount = prayedPrayersToday.size,
            activity = activity,
            isMediaPlaying = mediaState.playback.isPlaying || dailyReadingPlayer.isPlaying,
            hasVerifiedLocation = locationPermissionState.status is
                com.google.accompanist.permissions.PermissionStatus.Granted,
            dismissedNudgeIds = dismissedNudgeIds,
            routinePrayerSchedule = prayerTimes?.homeRoutineSchedule(),
        )
    }

    val latestExpandedKnowledgeContext by rememberUpdatedState(botKnowledgeRankingContext)
    val latestExpandedAppSituation by rememberUpdatedState(botAppSituation)
    val expandedAiScope = rememberCoroutineScope()
    var expandedAiNextRequest by remember(expandedAiKey) { mutableIntStateOf(0) }
    var consumedAiNextRequest by remember(expandedAiKey) { mutableIntStateOf(0) }
    LaunchedEffect(expandedAiKey, aiModelDownloadTick, expandedInsightPage, expandedAiNextRequest) {
        // Source search and on-device generation can be expensive. Prepare the
        // suggestion when its reader is opened, not on every Home visit.
        if (expandedInsightPage != 4 || expandedAiLoading) {
            return@LaunchedEffect
        }
        expandedAiLoading = true
        expandedAiSearchFailed = false
        expandedAiProgress = InsightSearchProgress()
        val requestDay = nudgeDay
        val appSituation = latestExpandedAppSituation
        val rankingContext = latestExpandedKnowledgeContext
        val advanceRequested = expandedAiNextRequest != consumedAiNextRequest
        consumedAiNextRequest = expandedAiNextRequest
        // The application-owned queue survives this screen; only delivery to
        // the UI uses its composition scope.
        expandedAiScope.launch {
            try {
                val previous = expandedAiCandidate
                val load: suspend (Int) -> NowNudgeKnowledgeCandidate? = { variation ->
                    nowNudgeKnowledgeProvider.load(
                        date = LocalDate.parse(requestDay),
                        variation = 64 + variation,
                        onProgress = { progress ->
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { expandedAiProgress = progress }
                        },
                        appSituation = appSituation,
                        rankingContext = rankingContext,
                        task = com.starception.submission.ml.DeenlyKnowledgeTask.KNOWLEDGE,
                        excludedSourceIds = setOfNotNull(preparedAiReadings.peek(expandedAiKey)?.sourceId, previous?.sourceId),
                        preferTimelyInterests = true,
                    )?.takeIf { it.modelGenerated || it.interestRoutine != null }
                }
                val prepared = if (advanceRequested) preparedAiReadings.advance(expandedAiKey, load)
                    else preparedAiReadings.get(expandedAiKey, load)
                expandedAiCandidate = prepared ?: previous
                if (prepared == null || (advanceRequested && prepared.sourceId == previous?.sourceId)) expandedAiSearchFailed = true
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("InsightRecommendation", "Unable to prepare a source reading", error)
                expandedAiSearchFailed = true
            } finally {
                expandedAiLoading = false
            }
        }
    }
    LaunchedEffect(expandedInsightPage, expandedAiCandidate) {
        if (expandedInsightPage == 4) expandedAiCandidate?.let { candidate ->
            nowNudgeKnowledgeProvider.recordImpression(candidate, LocalDate.parse(nudgeDay))
        }
    }
    val openExpandedAiCandidate: (NowNudgeKnowledgeCandidate) -> Unit = { candidate ->
        nowNudgeKnowledgeProvider.recordOpened(candidate)
        when (val target = candidate.target) {
            is NowNudgeKnowledgeTarget.QuranAyah -> onSurahClickWithAyah(
                target.surahNumber,
                target.ayahNumber,
            )
            is NowNudgeKnowledgeTarget.Hadith -> onHadithClick(
                target.collectionName,
                target.databaseFile,
                target.hadithNumber,
            )
            is NowNudgeKnowledgeTarget.FortressDua -> onFortressDuaClick(target.dua)
        }
    }

    fun dismissNudge(id: String) {
        val updated = dismissedNudgeIds + id
        dismissedNudgeIds = updated
        nudgePreferences.edit()
            .putString("dismissed_day", nudgeDay)
            .putStringSet("dismissed_ids", updated)
            .apply()
    }

    val latestActiveNudge by rememberUpdatedState(activeNudge)
    val latestDismissedNudgeIds by rememberUpdatedState(dismissedNudgeIds)
    val latestBotAppSituation by rememberUpdatedState(botAppSituation)
    val latestBotKnowledgeRankingContext by rememberUpdatedState(botKnowledgeRankingContext)
    val latestLaunchGreeting by rememberUpdatedState(launchGreeting)
    val latestLaunchGreetingPending by rememberUpdatedState(launchGreetingPending)
    val latestSuggestionRequestHandler = rememberUpdatedState<(Long, String?) -> Unit> {
            requestId,
            typedPrompt,
        ->
        val variation = botSourceVariation
        botSourceVariation += 1
        val requestedTask = if (typedPrompt != null) {
            com.starception.submission.ml.DeenlyKnowledgeTask.ANSWER
        } else if (
            com.starception.submission.ui.search.VoiceAssistantNudgeBus.consumeQuizQuestionRequest()
        ) {
            // An open quiz asked for a fresh model-composed question.
            com.starception.submission.ml.DeenlyKnowledgeTask.QUESTION
        } else if (variation % 2 == 0) {
            com.starception.submission.ml.DeenlyKnowledgeTask.QUESTION
        } else {
            com.starception.submission.ml.DeenlyKnowledgeTask.KNOWLEDGE
        }
        val requestDate = LocalDate.parse(nudgeDay)
        val appSituation = buildString {
            append(latestBotAppSituation)
            typedPrompt?.let { append("; user asks: ${it.take(240)}") }
        }
        val rankingContext = latestBotKnowledgeRankingContext.copy(
            dismissedNudgeIds = latestDismissedNudgeIds,
        )
        val greeting = latestLaunchGreeting
        val includeGreeting = latestLaunchGreetingPending
        val activeNudgeSnapshot = latestActiveNudge

        com.starception.submission.ui.search.VoiceAssistantNudgeBus.processSuggestion(
            requestId = requestId,
        ) {
            val generatedCandidate = nowNudgeKnowledgeProvider.load(
                date = requestDate,
                variation = variation,
                appSituation = appSituation,
                query = typedPrompt,
                rankingContext = rankingContext,
                task = requestedTask,
            )
            modelKnowledgeCandidate = generatedCandidate
            val greetedKnowledgeNudge = generatedCandidate
                ?.takeIf { it.quizQuestion == null }
                ?.nudge
                ?.let { knowledgeNudge ->
                    combineLaunchGreetingWithKnowledge(
                        greeting = greeting,
                        knowledge = knowledgeNudge,
                        includeGreeting = includeGreeting,
                    )
                }
                ?: generatedCandidate?.nudge

            val situationalAction = activeNudgeSnapshot?.takeIf { nudge ->
                nudge.action ==
                    com.starception.submission.core.model.deenly.DeenlyNudgeAction.MARK_PRAYED ||
                    nudge.action ==
                    com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_QIBLA ||
                    nudge.action ==
                    com.starception.submission.core.model.deenly.DeenlyNudgeAction.PLAY_TRAVEL_DUA
            }
            val botResult = situationalAction ?: greetedKnowledgeNudge ?: activeNudgeSnapshot
            if (generatedCandidate != null && botResult?.id == generatedCandidate.nudge.id) {
                nowNudgeKnowledgeProvider.recordImpression(
                    candidate = generatedCandidate,
                    date = requestDate,
                )
            }
            com.starception.submission.ui.search.VoiceAssistantNudgeBus
                .setGeneratedQuizQuestion(
                    generatedCandidate
                        ?.takeIf { botResult?.id == it.nudge.id }
                        ?.quizQuestion,
                )
            launchGreetingPending = false
            botPresentedNudge = botResult
            botResult
        }
    }
    DisposableEffect(nowNudgeKnowledgeProvider, nudgeDay) {
        // Retain the latest immutable Home context after navigation so the
        // app-shell bot can answer a pull gesture from every destination.
        com.starception.submission.ui.search.VoiceAssistantNudgeBus
            .setSuggestionRequestHandler { requestId, typedPrompt ->
                latestSuggestionRequestHandler.value(requestId, typedPrompt)
            }
        onDispose {
            // Deliberately retained. A later Home composition replaces this
            // handler with a fresher provider/context snapshot.
        }
    }

    DisposableEffect(activeNudge) {
        com.starception.submission.ui.search.VoiceAssistantNudgeBus.show(activeNudge)
        onDispose {
            com.starception.submission.ui.search.VoiceAssistantNudgeBus.clear(activeNudge?.id)
        }
    }

    LaunchedEffect(activeNudge) {
        val nudge = activeNudge ?: return@LaunchedEffect
        com.starception.submission.ui.search.VoiceAssistantNudgeBus.actionRequests.collect { requestedId ->
            if (requestedId != nudge.id) return@collect

            if (
                nudge.actionId ==
                com.starception.submission.core.model.deenly.DeenlyActionIds.LEARNING_OPEN_KNOWLEDGE
            ) {
                val knowledgeCandidate = modelKnowledgeCandidate?.takeIf {
                    it.nudge.id == nudge.id
                }
                knowledgeCandidate?.let(nowNudgeKnowledgeProvider::recordOpened)
                when (val target = knowledgeCandidate?.target) {
                    is NowNudgeKnowledgeTarget.QuranAyah -> onSurahClickWithAyah(
                        target.surahNumber,
                        target.ayahNumber,
                    )
                    is NowNudgeKnowledgeTarget.Hadith -> onHadithClick(
                        target.collectionName,
                        target.databaseFile,
                        target.hadithNumber,
                    )
                    is NowNudgeKnowledgeTarget.FortressDua ->
                        onFortressDuaClick(target.dua)
                    null -> Unit
                }
            } else when (nudge.action) {
                com.starception.submission.core.model.deenly.DeenlyNudgeAction.MARK_PRAYED ->
                    nudge.prayerName?.let(com.starception.submission.util.PrayerTracker::markPrayerAsPrayed)
                com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_QIBLA ->
                    showCompassPopup = true
                com.starception.submission.core.model.deenly.DeenlyNudgeAction.PLAY_TRAVEL_DUA ->
                    com.starception.submission.util.ActivityTracker.triggerFullAudioChain()
                com.starception.submission.core.model.deenly.DeenlyNudgeAction.PLAY_QUIZ ->
                    com.starception.submission.ui.search.VoiceAssistantNudgeBus.requestQuiz()
                com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION ->
                    when (val target = contextualNudgeRecommendation.target) {
                        is ContextualRecommendationTarget.Surah -> onSurahClick(target.number)
                        is ContextualRecommendationTarget.FortressDua -> onFortressDuaClick(target.dua)
                        is ContextualRecommendationTarget.Bukhari -> onBukhariBookPlayClick(target.book.id)
                        is ContextualRecommendationTarget.Shamayel -> onShamayelBookPlayClick(target.book.id)
                        ContextualRecommendationTarget.BukhariCollection -> onBukhariFeelingBlessedClick()
                        ContextualRecommendationTarget.ShamayelCollection -> onShamayelFeelingBlessedClick()
                    }
            }

            if (nudge.id == "launch-greeting") {
                launchGreetingPending = false
            } else {
                dismissNudge(nudge.id)
            }
            if (botPresentedNudge?.id == nudge.id) {
                botPresentedNudge = null
            }
            completedNudgeId = nudge.id
            com.starception.submission.ui.search.VoiceAssistantNudgeBus.clear(nudge.id)
        }
    }

    LaunchedEffect(activeNudge) {
        val nudge = activeNudge ?: return@LaunchedEffect
        com.starception.submission.ui.search.VoiceAssistantNudgeBus.dismissRequests.collect { id ->
            if (nudge.id == id) {
                modelKnowledgeCandidate
                    ?.takeIf { it.nudge.id == id }
                    ?.let(nowNudgeKnowledgeProvider::recordDismissed)
                if (id == "launch-greeting") {
                    launchGreetingPending = false
                } else {
                    dismissNudge(id)
                }
                if (botPresentedNudge?.id == id) {
                    botPresentedNudge = null
                }
                completedNudgeId = id
                com.starception.submission.ui.search.VoiceAssistantNudgeBus.clear(id)
            }
        }
    }

    // Monitor permission changes and re-initialize ActivityTracker
    val activityContext = LocalContext.current
    LaunchedEffect(locationPermissionState.status, activityRecognitionPermissionState?.status) {
        // Check if both location and activity recognition permissions are now granted
        val locationGranted = locationPermissionState.status is com.google.accompanist.permissions.PermissionStatus.Granted
        val activityGranted = activityRecognitionPermissionState?.status is com.google.accompanist.permissions.PermissionStatus.Granted ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

        if (locationGranted && activityGranted) {
            // Re-initialize ActivityTracker in case permissions were just granted
            try {
                com.starception.submission.util.ActivityTracker.reinitializeIfNeeded(activityContext)
            } catch (e: Exception) {
                Log.e("PrayerTimesScreen", "Error reinitializing ActivityTracker", e)
            }
        }
    }

    // COMPREHENSIVE PERMISSION STATE LOGGING
    LaunchedEffect(notificationPermissionState.status) {
        android.util.Log.i("PrayerTimesScreen", "🔔 NOTIFICATION PERMISSION STATE CHANGED")
        when (notificationPermissionState.status) {
            is com.google.accompanist.permissions.PermissionStatus.Granted -> {
                android.util.Log.i("PrayerTimesScreen", "  ✅ Notification permission: GRANTED")
                android.util.Log.i("PrayerTimesScreen", "  🔔 Prayer alerts will be shown")
            }
            is com.google.accompanist.permissions.PermissionStatus.Denied -> {
                val denied = notificationPermissionState.status as com.google.accompanist.permissions.PermissionStatus.Denied
                android.util.Log.w("PrayerTimesScreen", "  ❌ Notification permission: DENIED")
                android.util.Log.w("PrayerTimesScreen", "  🚫 Should show rationale: ${denied.shouldShowRationale}")
                android.util.Log.w("PrayerTimesScreen", "  📵 Prayer alerts will not be shown")
            }
        }
    }

    LaunchedEffect(locationPermissionState.status) {
        android.util.Log.i("PrayerTimesScreen", "📍 LOCATION PERMISSION STATE CHANGED")
        when (locationPermissionState.status) {
            is com.google.accompanist.permissions.PermissionStatus.Granted -> {
                android.util.Log.i("PrayerTimesScreen", "  ✅ Location permission: GRANTED")
                android.util.Log.i("PrayerTimesScreen", "  🎯 Precise prayer times available")
            }
            is com.google.accompanist.permissions.PermissionStatus.Denied -> {
                val denied = locationPermissionState.status as com.google.accompanist.permissions.PermissionStatus.Denied
                android.util.Log.w("PrayerTimesScreen", "  ❌ Location permission: DENIED")
                android.util.Log.w("PrayerTimesScreen", "  🚫 Should show rationale: ${denied.shouldShowRationale}")
                android.util.Log.w("PrayerTimesScreen", "  🏠 Will use default/cached location")
            }
        }
    }

    // Request missing first-launch permissions sequentially. Completion is persisted whether the
    // user grants or denies each request, so reopening the app never becomes a permission nag loop.
    val permissionOnboardingPreferences = remember(activityContext) {
        activityContext.getSharedPreferences(
            PERMISSION_ONBOARDING_PREFERENCES,
            Context.MODE_PRIVATE,
        )
    }
    var permissionOnboardingComplete by remember {
        mutableStateOf(
            permissionOnboardingPreferences.getBoolean(
                KEY_PERMISSION_ONBOARDING_COMPLETE,
                false,
            ),
        )
    }
    var permissionOnboardingStep by rememberSaveable {
        mutableStateOf(PermissionOnboardingStep.Intro)
    }
    var permissionRequestInFlight by rememberSaveable { mutableStateOf(false) }
    // Controls the "why we need these permissions" primer shown before any system dialog.
    var permissionPrimerVisible by rememberSaveable { mutableStateOf(false) }

    fun advancePermissionOnboarding(nextStep: PermissionOnboardingStep) {
        permissionRequestInFlight = false
        permissionOnboardingStep = nextStep
        if (nextStep == PermissionOnboardingStep.Complete) {
            permissionOnboardingPreferences.edit()
                .putBoolean(KEY_PERMISSION_ONBOARDING_COMPLETE, true)
                .apply()
            permissionOnboardingComplete = true
        }
    }

    val automaticLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        advancePermissionOnboarding(PermissionOnboardingStep.Notifications)
    }
    val automaticNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        advancePermissionOnboarding(PermissionOnboardingStep.PhysicalActivity)
    }
    val automaticPhysicalActivityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        advancePermissionOnboarding(PermissionOnboardingStep.Complete)
    }

    LaunchedEffect(
        permissionOnboardingComplete,
        permissionOnboardingStep,
        permissionRequestInFlight,
        locationPermissionState.status,
        notificationPermissionState.status,
        activityRecognitionPermissionState?.status,
    ) {
        if (permissionOnboardingComplete || permissionRequestInFlight) return@LaunchedEffect

        when (permissionOnboardingStep) {
            PermissionOnboardingStep.Intro -> {
                // Decide whether anything actually needs requesting. If every relevant permission
                // is already granted, silently finish so returning users never see the primer.
                val locationGranted = locationPermissionState.status is
                    com.google.accompanist.permissions.PermissionStatus.Granted
                val notificationGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    notificationPermissionState.status is
                        com.google.accompanist.permissions.PermissionStatus.Granted
                val activityGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                    activityRecognitionPermissionState?.status is
                        com.google.accompanist.permissions.PermissionStatus.Granted

                if (locationGranted && notificationGranted && activityGranted) {
                    advancePermissionOnboarding(PermissionOnboardingStep.Complete)
                } else {
                    // Pause the wizard and explain why the permissions are needed. The primer's
                    // "Continue" button advances to the first system prompt.
                    permissionPrimerVisible = true
                }
            }
            PermissionOnboardingStep.Location -> {
                if (locationPermissionState.status is com.google.accompanist.permissions.PermissionStatus.Granted) {
                    advancePermissionOnboarding(PermissionOnboardingStep.Notifications)
                } else {
                    permissionRequestInFlight = true
                    automaticLocationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                }
            }
            PermissionOnboardingStep.Notifications -> {
                if (
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    notificationPermissionState.status is com.google.accompanist.permissions.PermissionStatus.Granted
                ) {
                    advancePermissionOnboarding(PermissionOnboardingStep.PhysicalActivity)
                } else {
                    permissionRequestInFlight = true
                    automaticNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            PermissionOnboardingStep.PhysicalActivity -> {
                if (
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                    activityRecognitionPermissionState?.status is
                        com.google.accompanist.permissions.PermissionStatus.Granted
                ) {
                    advancePermissionOnboarding(PermissionOnboardingStep.Complete)
                } else {
                    permissionRequestInFlight = true
                    automaticPhysicalActivityPermissionLauncher.launch(
                        Manifest.permission.ACTIVITY_RECOGNITION,
                    )
                }
            }
            PermissionOnboardingStep.Complete -> {
                advancePermissionOnboarding(PermissionOnboardingStep.Complete)
            }
        }
    }

    // "Why we need these permissions" primer. Shown once before the system dialogs so users grant
    // with context instead of reflexively tapping "Don't allow". Only lists the permissions that
    // are actually still missing.
    if (permissionPrimerVisible) {
        val rationales = buildList {
            if (locationPermissionState.status !is
                    com.google.accompanist.permissions.PermissionStatus.Granted
            ) {
                add(
                    PermissionRationale(
                        icon = Icons.Filled.LocationOn,
                        title = "Location",
                        description = "Used to calculate accurate prayer times and the Qibla direction for exactly where you are.",
                    ),
                )
            }
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                notificationPermissionState.status !is
                    com.google.accompanist.permissions.PermissionStatus.Granted
            ) {
                add(
                    PermissionRationale(
                        icon = Icons.Filled.Notifications,
                        title = "Notifications",
                        description = "Lets us remind you at the start of each prayer so you never miss a salah.",
                    ),
                )
            }
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                activityRecognitionPermissionState?.status !is
                    com.google.accompanist.permissions.PermissionStatus.Granted
            ) {
                add(
                    PermissionRationale(
                        icon = Icons.Filled.DirectionsWalk,
                        title = "Physical activity",
                        description = "Detects when you're driving or walking to tailor reminders and hands-free features.",
                    ),
                )
            }
        }

        PermissionPrimerDialog(
            rationales = rationales,
            onContinue = {
                permissionPrimerVisible = false
                advancePermissionOnboarding(PermissionOnboardingStep.Location)
            },
            onDismiss = {
                // "Not now" - respect the choice and don't nag again this install.
                permissionPrimerVisible = false
                advancePermissionOnboarding(PermissionOnboardingStep.Complete)
            },
        )
    }

    // Audio permission remains on-demand when the user starts audio playback.

    // FAILSAFE PERMISSION RE-REQUEST
    // The one-time onboarding wizard above is permanently disabled once
    // `initial_permission_flow_complete` is persisted (PrayerTimesScreen.kt onboarding block).
    // That flag can be set even when a permission was never actually granted - or never even
    // prompted (e.g. the flow was interrupted by process death, or notifications was denied).
    // The result is a device that never asks for notification/location permission again.
    //
    // These effects re-request the missing permission independently of that flag, but ONLY when
    // the OS will still surface the system dialog (Denied && !shouldShowRationale). They therefore
    // never nag a user who explicitly denied a permission - that case must be resolved from
    // Android app settings. Guarded with rememberSaveable so we attempt at most once per session.
    var locationFailsafeRequested by rememberSaveable { mutableStateOf(false) }
    var notificationFailsafeRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(
        permissionOnboardingComplete,
        locationPermissionState.status,
        notificationPermissionState.status,
    ) {
        // Only act once the sequential wizard is done, so we never fight with an active wizard.
        if (!permissionOnboardingComplete) return@LaunchedEffect

        val locationStatus = locationPermissionState.status
        if (
            locationStatus is com.google.accompanist.permissions.PermissionStatus.Denied &&
            !locationStatus.shouldShowRationale &&
            !locationFailsafeRequested
        ) {
            locationFailsafeRequested = true
            android.util.Log.i("PrayerTimesScreen", "🔁 Failsafe: re-requesting location permission")
            locationPermissionState.launchPermissionRequest()
            return@LaunchedEffect
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notificationStatus = notificationPermissionState.status
            if (
                notificationStatus is com.google.accompanist.permissions.PermissionStatus.Denied &&
                !notificationStatus.shouldShowRationale &&
                !notificationFailsafeRequested
            ) {
                notificationFailsafeRequested = true
                android.util.Log.i("PrayerTimesScreen", "🔁 Failsafe: re-requesting notification permission")
                notificationPermissionState.launchPermissionRequest()
            }
        }
    }

    // LIVE CLOCK UPDATES - Updates current time every minute for real-time prayer status
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalTime.now() // Update current time
            kotlinx.coroutines.delay(60000) // Wait 1 minute (60,000 milliseconds)
            // This enables real-time updates like "Next prayer in 15 minutes"
        }
    }

    val prayerContentHeights = remember(LocalDensity.current.fontScale) { mutableStateMapOf<String, Dp>() }
    val compactPrayerContentHeights = remember(LocalDensity.current.fontScale) { mutableStateMapOf<String, Dp>() }

    // INTERACTIVE PRAYER CARD HELPER - Creates prayer card with long-press dial functionality
    @Composable
    fun InteractivePrayerCard(
        prayerName: String,
        currentEditingTile: String?,
        onEditingTileChange: (String?) -> Unit,
        currentOffset: Int = 0,
        notificationEnabled: Boolean = true,
        onNotificationToggle: (Boolean) -> Unit = {},
        modifier: Modifier = Modifier,
        onShowPopup: (String) -> Unit = {},
        suggestion: com.starception.submission.prayer.model.PrayerTimeSuggestion? = null,
        onApplySuggestion: ((String, Int) -> Unit)? = null,
        // iOS-style swipe-to-reveal state
        isRevealed: Boolean = false,
        onRevealChange: (Boolean) -> Unit = {},
    ) {
        // Check if this specific card is in edit mode
        val isInEditMode = currentEditingTile == prayerName
        val isAnotherTileInEditMode = currentEditingTile != null && currentEditingTile != prayerName
        val compactTile = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

        // Per-prayer adhan state for the dial's speaker + volume bar,
        // persisted through the singleton prayer settings repository.
        var adhanEnabled by remember(prayerName) { mutableStateOf(true) }
        var adhanVolume by remember(prayerName) { mutableStateOf(5) }
        LaunchedEffect(prayerName) {
            val entryPoint = EntryPointAccessors.fromApplication(
                screenContext.applicationContext,
                com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
            )
            val repository = entryPoint.prayerSettingsRepository()
            val preferences = repository.getNotificationPreferences()
            adhanEnabled = preferences.isAdhanEnabledForPrayer(prayerName)
            adhanVolume = preferences.getAdhanVolumeForPrayer(prayerName)
        }
        val onAdhanEnabledChange: (Boolean) -> Unit = { enabled ->
            adhanEnabled = enabled
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        screenContext.applicationContext,
                        com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                    )
                    entryPoint.prayerSettingsRepository().setAdhanEnabledForPrayer(prayerName, enabled)
                }
            }
        }
        val onAdhanVolumeChange: (Int) -> Unit = { volume ->
            adhanVolume = volume
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        screenContext.applicationContext,
                        com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                    )
                    entryPoint.prayerSettingsRepository().setAdhanVolumeForPrayer(prayerName, volume)
                }
            }
        }

        // Material 3 expressive animation states with spring physics
        val expressiveAnimationSpec = spring<Float>(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
            visibilityThreshold = 0.01f,
        )

        val sizeAnimationSpec = spring<IntSize>(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

        // Material 3 expressive scale animation: shrink other tiles when one is in edit mode
        val scale by animateFloatAsState(
            targetValue = when {
                isInEditMode -> 1f // Keep normal size when this tile is in edit mode
                isAnotherTileInEditMode -> 0.82f // More pronounced shrink with spring bounce
                else -> 1f // Normal size when no tile is in edit mode
            },
            animationSpec = expressiveAnimationSpec,
            label = "expressiveTileScale",
        )

        // Debug logging
        android.util.Log.d("PrayerCard", "🔄 Rendering InteractivePrayerCard for $prayerName, isInEditMode=$isInEditMode, scale=$scale")

        if (isInEditMode) {
            // Show ONLY the circular dial - complete transformation, no extra UI
            // CRITICAL FIX: Initialize from currentOffset and track independently
            var timeAdjustment by remember(prayerName) { mutableStateOf(currentOffset) }

            // CRITICAL LOGGING: Track when timeAdjustment state variable changes
            LaunchedEffect(timeAdjustment) {
                android.util.Log.w("PrayerTimesScreen", "⚠️ STATE CHANGE - Prayer: $prayerName")
                android.util.Log.w("PrayerTimesScreen", "   📊 timeAdjustment state value: $timeAdjustment minutes")
                android.util.Log.w("PrayerTimesScreen", "   🔍 currentOffset reference: $currentOffset minutes")
                android.util.Log.w("PrayerTimesScreen", "   🎯 isInEditMode: $isInEditMode")
            }

            // Track when currentOffset changes (the remember key)
            LaunchedEffect(currentOffset) {
                android.util.Log.w("PrayerTimesScreen", "🔄 CURRENT OFFSET CHANGED - Prayer: $prayerName")
                android.util.Log.w("PrayerTimesScreen", "   📥 New currentOffset: $currentOffset minutes")
                android.util.Log.w("PrayerTimesScreen", "   ⚙️ This triggers remember {} to reinitialize with new value")
            }

            // Use Box to constrain the circular dial to the original tile space
            Box(
                modifier = modifier
                    .aspectRatio(1f) // Force square container for perfect circle
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                // Using Card with border instead of shadow - shadows cause navigation artifacts
                Card(
                    shape = CircleShape, // Make the card circular for the dial
                    colors = CardDefaults.cardColors(
                        containerColor = when (PrayerTimeHelpers.getPrayerStatus(prayerName, currentTime, prayerTimes)) {
                            "Current" -> MaterialTheme.colorScheme.tertiaryContainer
                            "Next" -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                    border = BorderStroke(
                        2.dp,
                        when (PrayerTimeHelpers.getPrayerStatus(prayerName, currentTime, prayerTimes)) {
                            "Current" -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
                            "Next" -> MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        },
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // ONLY show the circular dial - complete transformation with no overlapping content
                    com.starception.submission.feature.prayertimes.components.InteractivePrayerDial(
                        prayerName = prayerName,
                        originalTime = when (prayerName) {
                            "Fajr" -> prayerTimes?.fajr ?: LocalTime.of(5, 23)
                            "Sunrise" -> prayerTimes?.sunrise ?: LocalTime.of(6, 42)
                            "Dhuhr" -> prayerTimes?.dhuhr ?: LocalTime.of(12, 0)
                            "Asr" -> prayerTimes?.asr ?: LocalTime.of(15, 46)
                            "Maghrib" -> prayerTimes?.maghrib ?: LocalTime.of(18, 25)
                            "Isha" -> prayerTimes?.isha ?: LocalTime.of(19, 55)
                            else -> LocalTime.of(12, 0)
                        },
                        timeAdjustment = timeAdjustment,
                        onTimeAdjusted = { adjustment ->
                            timeAdjustment = adjustment
                        },
                        onSaveAdjustment = { prayerName, finalAdjustment ->
                            android.util.Log.d("PrayerTimesScreen", "🎯 INTERACTIVE DIAL SAVE:")
                            android.util.Log.d("PrayerTimesScreen", "   📝 Prayer: $prayerName")
                            android.util.Log.d("PrayerTimesScreen", "   ⏱️ Final Adjustment: $finalAdjustment minutes")
                            android.util.Log.d("PrayerTimesScreen", "   💾 Saving to prayer settings...")

                            // Save the adjustment to Prayer settings using singleton repository
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    // CRITICAL FIX: Use singleton repository from EntryPoint, not new instance
                                    val entryPoint = EntryPointAccessors.fromApplication(
                                        screenContext.applicationContext,
                                        com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                                    )
                                    val repository = entryPoint.prayerSettingsRepository()
                                    repository.updateSinglePrayerOffset(prayerName, finalAdjustment)
                                    android.util.Log.i("PrayerTimesScreen", "✅ SAVE SUCCESS: $prayerName offset saved as $finalAdjustment minutes")

                                    // CRITICAL: Wait for preferences to be fully written to disk
                                    // This ensures the recalculation will read the NEW offset values
                                    delay(100) // 100ms delay to ensure SharedPreferences commit completes
                                    android.util.Log.d("PrayerTimesScreen", "⏸️ Waited 100ms for preferences write to complete")

                                    // CRITICAL: Update scheduled notifications with new prayer time
                                    try {
                                        val appContext = screenContext.applicationContext
                                        val serviceManager = dagger.hilt.android.EntryPointAccessors.fromApplication(
                                            appContext,
                                            com.starception.submission.prayer.service.PrayerNotificationServiceManagerEntryPoint::class.java,
                                        ).prayerNotificationServiceManager()
                                        serviceManager.updatePrayerNotifications()
                                        android.util.Log.i("PrayerTimesScreen", "🔔 NOTIFICATIONS UPDATED: Rescheduled with new $prayerName time")
                                    } catch (e: Exception) {
                                        android.util.Log.e("PrayerTimesScreen", "❌ Failed to update notifications", e)
                                    }

                                    // Update UI on main thread
                                    withContext(Dispatchers.Main) {
                                        // NO MANUAL UPDATE NEEDED - The repository flow automatically updates storedOffsets!
                                        // When we call repository.updateCalculationSettings() above, it triggers the flow
                                        // which causes calculationSettingsFlow.collectAsState() to recompose with new values
                                        android.util.Log.d("PrayerTimesScreen", "✅ Offset saved - repository flow will automatically update UI")
                                        android.util.Log.d("PrayerTimesScreen", "   💾 Saved $prayerName offset: $finalAdjustment minutes")
                                        android.util.Log.d("PrayerTimesScreen", "   🔄 Flow-based recomposition will trigger automatically")

                                        // Wait for swipe animation and tile scale animation to complete smoothly
                                        delay(250) // Give time for animations to finish

                                        // Exit edit mode after successful saving
                                        onEditingTileChange(null)
                                        android.util.Log.d("PrayerTimesScreen", "🚪 Exited edit mode - returning to tile view")
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.e("PrayerTimesScreen", "❌ SAVE FAILED: Error saving $prayerName offset", e)
                                    // Still exit edit mode even if save failed
                                    withContext(Dispatchers.Main) {
                                        onEditingTileChange(null)
                                    }
                                }
                            }
                        },
                        onResetAdjustment = {
                            android.util.Log.d("PrayerTimesScreen", "🔄 INTERACTIVE DIAL RESET for $prayerName")
                            timeAdjustment = 0
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            // Show regular small card with iOS-style swipe-to-reveal actions
            // Swipe left to reveal +/- buttons for adjusting prayer time
            com.starception.submission.feature.prayertimes.components.SwipeToRevealCard(
                prayerName = prayerName,
                currentOffset = currentOffset,
                gesturesEnabled = prayerTimeEditMode,
                isRevealed = isRevealed,
                onRevealChange = { revealed ->
                    if (revealed) {
                        // Close any other revealed card and reveal this one
                        onRevealChange(true)
                    } else {
                        onRevealChange(false)
                    }
                },
                onOffsetChange = { newOffset ->
                    // Save the new offset to prayer settings
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val entryPoint = EntryPointAccessors.fromApplication(
                                screenContext.applicationContext,
                                com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                            )
                            val repository = entryPoint.prayerSettingsRepository()
                            repository.updateSinglePrayerOffset(prayerName, newOffset)
                            android.util.Log.d("PrayerCard", "⏱️ SWIPE ACTION: $prayerName offset -> $newOffset minutes")
                        } catch (e: Exception) {
                            android.util.Log.e("PrayerCard", "❌ Failed to save offset adjustment", e)
                        }
                    }
                },
                onResetOffset = {
                    // Reset to auto-detected default offset
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val entryPoint = EntryPointAccessors.fromApplication(
                                screenContext.applicationContext,
                                com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                            )
                            val repository = entryPoint.prayerSettingsRepository()
                            val defaultOffset = repository.getDefaultPrayerOffset(prayerName)
                            repository.updateSinglePrayerOffset(prayerName, defaultOffset)
                            android.util.Log.d("PrayerCard", "🔄 RESET: $prayerName offset -> $defaultOffset minutes (default)")
                        } catch (e: Exception) {
                            android.util.Log.e("PrayerCard", "❌ Failed to reset offset", e)
                        }
                    }
                },
                modifier = modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                val prayerStatus = PrayerTimeHelpers.getPrayerStatus(prayerName, currentTime, prayerTimes)
                val isDarkTheme = LocalDarkTheme.current
                val accentColor = if (isDarkTheme) {
                    when (prayerStatus) {
                        "Current" -> MaterialTheme.colorScheme.tertiary
                        "Next" -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.secondary
                    }
                } else {
                    when (prayerStatus) {
                        "Current" -> PrayerReferenceRust
                        "Next" -> PrayerReferenceBlue
                        else -> if (prayerName == "Sunrise") PrayerReferenceGold else PrayerReferenceSlate
                    }
                }
                val tileColor = if (isDarkTheme) {
                    // surfaceContainerLow is nearly identical to this screen's
                    // dark background, which erased the card silhouette. Lift the
                    // neutral cards one surface step and tint only status cards.
                    when (prayerStatus) {
                        "Current" -> lerp(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.tertiary,
                            0.12f,
                        )
                        "Next" -> lerp(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.primary,
                            0.10f,
                        )
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                } else {
                    when (prayerStatus) {
                        "Current" -> lerp(PrayerReferenceCard, PrayerReferenceRust, 0.12f)
                        "Next" -> lerp(PrayerReferenceCard, PrayerReferenceBlue, 0.11f)
                        else -> PrayerReferenceCard
                    }
                }
                val tileBorder = if (isDarkTheme) {
                    BorderStroke(
                        width = 1.dp,
                        color = when (prayerStatus) {
                            "Current" -> accentColor.copy(alpha = 0.38f)
                            "Next" -> accentColor.copy(alpha = 0.32f)
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                        },
                    )
                } else {
                    null
                }
                val titleColor = if (isDarkTheme) MaterialTheme.colorScheme.onSurface else PrayerReferenceInk
                val supportingColor = if (isDarkTheme) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    PrayerReferenceSlate
                }
                Surface(
                    shape = RoundedCornerShape(if (compactTile) 20.dp else 28.dp),
                    color = tileColor,
                    border = tileBorder,
                    tonalElevation = if (isDarkTheme) 1.dp else 0.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(prayerName, currentOffset, prayerTimeEditMode) {
                            if (!prayerTimeEditMode) return@pointerInput
                            detectTapGestures(
                                onDoubleTap = {
                                    android.util.Log.d("PrayerCard", "👆👆 DOUBLE TAP detected on $prayerName card!")
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)

                                    // Reset to auto-detected default offset
                                    CoroutineScope(Dispatchers.IO).launch {
                                        try {
                                            val entryPoint = EntryPointAccessors.fromApplication(
                                                screenContext.applicationContext,
                                                com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                                            )
                                            val repository = entryPoint.prayerSettingsRepository()
                                            val defaultOffset = repository.getDefaultPrayerOffset(prayerName)

                                            if (currentOffset != defaultOffset) {
                                                repository.updateSinglePrayerOffset(prayerName, defaultOffset)
                                                android.util.Log.d("PrayerCard", "✅ RESET: $prayerName offset -> $defaultOffset minutes (default)")
                                            } else {
                                                android.util.Log.d("PrayerCard", "ℹ️ $prayerName already at default offset: $defaultOffset")
                                            }
                                        } catch (e: Exception) {
                                            android.util.Log.e("PrayerCard", "❌ Failed to reset offset", e)
                                        }
                                    }
                                },
                            )
                        },
                ) {
                    PrayerTileContent(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawCircle(
                                    color = accentColor.copy(alpha = if (isDarkTheme) 0.13f else 0.065f),
                                    radius = size.minDimension * 0.42f,
                                    center = Offset(size.width * 0.96f, size.height * 0.98f),
                                )
                            }
                            .padding(
                                start = if (compactTile) 11.dp else 14.dp,
                                end = if (compactTile) 11.dp else 14.dp,
                                top = if (compactTile) 5.dp else 8.dp,
                                bottom = if (compactTile) 6.dp else 8.dp,
                            ),
                        verticalPadding = if (compactTile) 11.dp else 16.dp,
                        onMinimumHeightChange = { minimum ->
                            val heights = if (compactTile) compactPrayerContentHeights else prayerContentHeights
                            if (heights[prayerName] != minimum) {
                                heights[prayerName] = minimum
                            }
                        },
                    ) {
                        // Keep names and time in the same vertical layout. The
                        // selected Arabic font can paint outside its nominal line
                        // box, so independently pinning this group and the time to
                        // opposite Box edges allowed their visible glyphs to cross.
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            // Prayer name with notification bell icon
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = getPrayerDisplayName(prayerName),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = if (compactTile) 15.sp else 18.sp,
                                        lineHeight = if (compactTile) 16.sp else 19.sp,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        // includeFontPadding = false still reserves the
                                        // font's own ascent/descent leading, so lowering
                                        // lineHeight alone did nothing. Trimming it is
                                        // what closes the gap to the localized name.
                                        lineHeightStyle = LineHeightStyle(
                                            alignment = LineHeightStyle.Alignment.Center,
                                            trim = LineHeightStyle.Trim.Both,
                                        ),
                                    ),
                                    color = titleColor,
                                    fontWeight = FontWeight.Medium,
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )

                                // Notification bell toggle icon (only for main 5 prayers)
                                if (prayerName != "Sunrise") {
                                    IconButton(
                                        // Keep notification state visible during normal
                                        // reading, but only allow changes after the user
                                        // explicitly enters Tune schedule mode.
                                        enabled = prayerTimeEditMode,
                                        onClick = {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onNotificationToggle(!notificationEnabled)
                                            android.util.Log.d("PrayerCard", "🔔 Notification toggled for $prayerName: ${!notificationEnabled}")
                                        },
                                        modifier = Modifier.size(if (compactTile) 26.dp else 30.dp),
                                    ) {
                                        val weatherAlert = prayerTileWeatherAlerts[prayerName]
                                            .takeIf {
                                                prayerName == prayerTileWeatherAlertTarget &&
                                                    shouldReplacePrayerBellWithWeather(
                                                        prayerStatus = prayerStatus,
                                                        prayerTimeEditMode = prayerTimeEditMode,
                                                    )
                                            }
                                        var showPrayerWeather by remember(
                                            prayerName,
                                            weatherAlert,
                                        ) {
                                            mutableStateOf(weatherAlert != null)
                                        }
                                        LaunchedEffect(weatherAlert) {
                                            if (weatherAlert == null) {
                                                showPrayerWeather = false
                                                return@LaunchedEffect
                                            }

                                            // Surface the warning first, then regularly
                                            // restore the bell so its enabled/disabled state
                                            // never disappears behind the forecast.
                                            while (true) {
                                                showPrayerWeather = true
                                                delay(8_000L)
                                                showPrayerWeather = false
                                                delay(8_000L)
                                            }
                                        }
                                        AnimatedContent(
                                            targetState = weatherAlert.takeIf {
                                                showPrayerWeather
                                            },
                                            transitionSpec = {
                                                (
                                                    fadeIn(tween(220)) + scaleIn(
                                                        initialScale = 0.72f,
                                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                    )
                                                    ) togetherWith
                                                    (
                                                        fadeOut(tween(150)) + scaleOut(
                                                            targetScale = 0.78f,
                                                            animationSpec = tween(190),
                                                        )
                                                        )
                                            },
                                            label = "${prayerName}BellWeatherMorph",
                                        ) { alert ->
                                            if (alert != null) {
                                                AnimatedPrayerWeatherIcon(
                                                    visual = alert.visual,
                                                    level = alert.level,
                                                    styleOverride = MeteoconStyle.Fill,
                                                    preserveOriginalColors = true,
                                                    modifier = Modifier.size(
                                                        if (compactTile) 26.dp else 30.dp,
                                                    ),
                                                )
                                            } else {
                                                FlaticonIcon(
                                                    glyph = if (notificationEnabled) {
                                                        FlaticonIcons.NOTIFICATIONS_ACTIVE
                                                    } else {
                                                        FlaticonIcons.NOTIFICATIONS
                                                    },
                                                    contentDescription = when {
                                                        prayerTimeEditMode && notificationEnabled -> "Notifications enabled. Tap to disable"
                                                        prayerTimeEditMode -> "Notifications disabled. Tap to enable"
                                                        notificationEnabled -> "Notifications enabled. Enter edit mode to change"
                                                        else -> "Notifications disabled. Enter edit mode to change"
                                                    },
                                                    tint = accentColor.copy(
                                                        alpha = when {
                                                            notificationEnabled && prayerTimeEditMode -> 1f
                                                            notificationEnabled -> 0.78f
                                                            prayerTimeEditMode -> 0.48f
                                                            else -> 0.36f
                                                        },
                                                    ),
                                                    fontSize = if (compactTile) 13.sp else 16.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (!compactTile) {
                                Text(
                                    text = getPrayerNameInLocalLanguage(prayerName, prayerTimes?.location?.countryCode),
                                    // Retain the font's full marks and descenders; the measured
                                    // content height now reserves their space in every row.
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = getSelectedArabicFontFamily(screenContext),
                                        fontSize = 15.sp,
                                        letterSpacing = 0.4.sp,
                                        lineHeight = 20.sp,
                                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                                    ),
                                    color = supportingColor,
                                    fontWeight = FontWeight.Normal,
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Bottom section: Time display with separated AM/PM.
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            // Calculate adjusted time
                            val originalTime = when (prayerName) {
                                "Fajr" -> prayerTimes?.fajr
                                "Sunrise" -> prayerTimes?.sunrise
                                "Dhuhr" -> prayerTimes?.dhuhr
                                "Asr" -> prayerTimes?.asr
                                "Maghrib" -> prayerTimes?.maghrib
                                "Isha" -> prayerTimes?.isha
                                else -> null
                            }

                            val (timeOnly, amPm) = originalTime?.let { time ->
                                val adjustedDateTime = java.time.LocalDateTime.of(java.time.LocalDate.now(), time).plusMinutes(currentOffset.toLong())
                                val adjusted = adjustedDateTime.toLocalTime()
                                val hour12 = if (adjusted.hour == 0) {
                                    12
                                } else if (adjusted.hour > 12) {
                                    adjusted.hour - 12
                                } else {
                                    adjusted.hour
                                }
                                val period = if (adjusted.hour < 12) "AM" else "PM"
                                Pair(String.format("%d:%02d", hour12, adjusted.minute), period)
                            } ?: Pair("", "")

                            // Time display - NO direct gestures, use swipe-to-reveal instead.
                            // In Tune-schedule mode the bottom-right offset badge ("+Xm")
                            // spot is replaced by this prayer's adhan control: the speaker
                            // icon alone when off, and a system-volume-style bar next to
                            // it when turned on. The time itself always stays visible.
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                val baseColor = accentColor

                                // Left side: Time + AM/PM grouped together
                                Row(
                                    horizontalArrangement = Arrangement.Start,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    // Time (hour:minute). headlineMedium's default ~36sp
                                    // line box PLUS the extra font padding overflows the
                                    // shorter expanded tile and clips the time. Drop the
                                    // font padding and use a snug (but glyph-safe) line box
                                    // so it stays fully visible without taller tiles.
                                    Text(
                                        text = timeOnly,
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontSize = if (compactTile) 19.sp else 24.sp,
                                            lineHeight = if (compactTile) 22.sp else 30.sp,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = baseColor,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.alignByBaseline(),
                                    )

                                    Spacer(modifier = Modifier.width(if (compactTile) 2.dp else 4.dp))

                                    // AM/PM (smaller)
                                    Text(
                                        text = amPm,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = if (compactTile) 11.sp else 14.sp,
                                            lineHeight = if (compactTile) 14.sp else 18.sp,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        ),
                                        color = baseColor.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.alignByBaseline(),
                                    )
                                }

                                // Right side: offset badge normally, adhan speaker
                                // while tuning the schedule — morphing between the two
                                // like the bell <-> weather alert on the name row.
                                androidx.compose.animation.AnimatedContent(
                                    targetState = prayerTimeEditMode && prayerName != "Sunrise",
                                    transitionSpec = {
                                        (
                                            fadeIn(tween(220)) +
                                                scaleIn(
                                                    initialScale = 0.72f,
                                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                )
                                            ) togetherWith (
                                            fadeOut(tween(150)) +
                                                scaleOut(
                                                    targetScale = 0.78f,
                                                    animationSpec = tween(190),
                                                )
                                            )
                                    },
                                    label = "tileAdhanBadgeMorph",
                                ) { showAdhanControl ->
                                    if (showAdhanControl) {
                                        val tileContext = LocalContext.current
                                        // Edit this prayer's saved level, not the shared
                                        // Android alarm stream. Zero shows the muted speaker.
                                        // Live-collect the repository's preferences
                                        // flow: dragging the system bar to 0
                                        // persists through this flow, so the
                                        // speaker morphs to the muted icon the
                                        // moment the capture lands — no re-enter
                                        // of tune mode needed.
                                        val adhanRepository = androidx.compose.runtime.remember(tileContext) {
                                            val entryPoint = EntryPointAccessors.fromApplication(
                                                tileContext.applicationContext,
                                                com.starception.submission.feature.prayertimes.data.PrayerTimeCalculatorEntryPoint::class.java,
                                            )
                                            entryPoint.prayerSettingsRepository()
                                        }
                                        val livePreferences by adhanRepository
                                            .notificationPreferencesFlow
                                            .collectAsStateWithLifecycle()
                                        val adhanVolume = livePreferences
                                            .getAdhanVolumeForPrayer(prayerName)
                                        val adhanAudible = adhanVolume > 0
                                        // Dismiss this tile's editor when leaving tune mode.
                                        androidx.compose.runtime.DisposableEffect(prayerName) {
                                            onDispose {
                                                if (AdhanVolumeCapture.prayer == prayerName) {
                                                    AdhanVolumeCapture.endSession()
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .padding(bottom = 2.dp)
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (adhanAudible) {
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                    } else {
                                                        Color.Transparent
                                                    },
                                                )
                                                .clickable {
                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    AdhanVolumeCapture.beginSession(prayerName)
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            // Flaticon sound icons (14925297 on / 14925198 muted);
                                            // 0 volume shows the muted speaker. The swap morphs with
                                            // the same fade+scale as the badge and bell.
                                            androidx.compose.animation.AnimatedContent(
                                                targetState = adhanAudible,
                                                transitionSpec = {
                                                    (
                                                        fadeIn(tween(220)) +
                                                            scaleIn(
                                                                initialScale = 0.72f,
                                                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                            )
                                                        ) togetherWith (
                                                        fadeOut(tween(150)) +
                                                            scaleOut(
                                                                targetScale = 0.78f,
                                                                animationSpec = tween(190),
                                                            )
                                                        )
                                                },
                                                label = "speakerMorph",
                                            ) { audible ->
                                                Icon(
                                                    painter = androidx.compose.ui.res.painterResource(
                                                        if (audible) {
                                                            R.drawable.flaticon_sound_14925297
                                                        } else {
                                                            R.drawable.flaticon_sound_14925198
                                                        },
                                                    ),
                                                    contentDescription = if (audible) {
                                                        "Adjust adhan volume for $prayerName"
                                                    } else {
                                                        "Adhan for $prayerName is muted — tap to raise the volume"
                                                    },
                                                    tint = if (audible) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        // Offset indicator with AI suggestion alternation
                                        com.starception.submission.feature.prayertimes.components.AiSuggestionBadge(
                                            currentOffset = currentOffset,
                                            suggestion = suggestion,
                                            baseColor = baseColor,
                                            enabled = prayerTimeEditMode,
                                            onApplySuggestion = if (onApplySuggestion != null) {
                                                { suggestedOffset -> onApplySuggestion(prayerName, suggestedOffset) }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // PRAYER TIMES CALCULATION ENGINE - Background calculation with 3-second location timeout
    val calculatePrayerTimes: suspend (forceGpsRefresh: Boolean) -> Unit = { forceGpsRefresh ->
        try {
            // Run calculation on background thread to prevent UI blocking
            withContext(Dispatchers.Default) {
                val calculator = PrayerTimesCalculator(screenContext)
                // This uses our improved 3-second timeout system
                val result = calculator.calculateDefaultPrayerTimes(forceGpsRefresh = forceGpsRefresh)

                prayerTimes = result.first // Calculated prayer times (or null if failed)
                location = result.second // Location name for display

                // CRITICAL: Always turn off loading after calculation completes
                isLoading = false
            }
        } catch (e: Exception) {
            // GRACEFUL ERROR HANDLING - Never crash, always show something useful
            // Keep current values if calculation fails
            if (prayerTimes == null) {
                // Set default location if we don't have any data at all
                location =
                    com.starception.submission.feature.prayertimes.data.DeviceCountryFallback
                        .countryFallbackLabel(screenContext)
            }
            // CRITICAL: Always turn off loading even if calculation fails
            isLoading = false
            // Note: Prayer times remain null, which will show appropriate fallback UI
        }
    }

    // INSTANT LOAD STRATEGY - Show cached data immediately, update in background
    LaunchedEffect(Unit) {
        // Measure automatic warning timing from app entry. The actual delay is
        // resolved after the forecast arrives because it depends on severity.
        val appOpenStartedAt = System.currentTimeMillis()
        android.util.Log.d("PrayerScreen", "=== INSTANT LOAD STRATEGY ===")

        // STEP 0: Load the persisted cache / first-launch fallback off the Main
        // thread. These reads (SharedPreferences + country JSON asset) used to
        // run inside remember{} during composition and blocked the first frame.
        if (prayerTimes == null) {
            val startupData = withContext(Dispatchers.IO) {
                try {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        screenContext.applicationContext,
                        PrayerTimeCalculatorEntryPoint::class.java,
                    )
                    // PRIORITY 2: Check SharedPreferences cache (persists across app restarts)
                    val persistedCache = entryPoint.prayerSettingsRepository().getCachedPrayerTimes()
                    if (persistedCache != null) {
                        android.util.Log.d("PrayerScreen", "🚀 INSTANT STARTUP: Loaded from SharedPreferences cache!")
                        android.util.Log.d("PrayerScreen", "  📍 Cached location: ${persistedCache.location.getDisplayName()}")
                        persistedCache to persistedCache.location.getDisplayName()
                    } else {
                        // PRIORITY 3: Device-country default for first-time startup only
                        android.util.Log.d("PrayerScreen", "🕌 No cached data found, using device-country default for first-time startup")
                        com.starception.submission.feature.prayertimes.data.DeviceCountryFallback
                            .countryFallbackPrayerTimes(screenContext) to
                            com.starception.submission.feature.prayertimes.data.DeviceCountryFallback
                                .countryFallbackLabel(screenContext)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("PrayerScreen", "Failed to load startup cache: ${e.message}")
                    null
                }
            }
            // A concurrent refresh may have produced fresher data while we were loading.
            if (startupData != null && prayerTimes == null) {
                prayerTimes = startupData.first
                location = startupData.second
            }
        }

        // STEP 1: Skip redundant cache loading - already done in remember{} block
        // The initial state was set from SharedPreferences cache which persists across app restarts
        // We only need to refresh with GPS if we don't already have valid data
        android.util.Log.d("PrayerScreen", "STEP 1: Checking if cached data needs refresh...")
        val hasValidCachedData = prayerTimes != null && !location.contains("Default")
        if (hasValidCachedData) {
            android.util.Log.d("PrayerScreen", "✓ Already loaded from persistent cache: $location")
            android.util.Log.d("PrayerScreen", "  Skipping redundant in-memory cache check")
        } else {
            android.util.Log.d("PrayerScreen", "No valid cached data - first time use or cache expired")
            isLoading = true // Only show loading for brand new users
        }

        // STEP 2: Update with fresh GPS data in background (auto-refresh on app open)
        android.util.Log.d("PrayerScreen", "STEP 2: Starting background GPS update with fresh location...")
        calculatePrayerTimes(true) // forceGpsRefresh = true for auto-refresh on app open
        android.util.Log.d("PrayerScreen", "Background update completed with fresh GPS location")

        // Surface noteworthy conditions immediately on app entry. Previously this
        // forecast was only evaluated after a manual pull-to-sync, so users could
        // miss a rain/heat/humidity warning until they refreshed the page themselves.
        prayerTimes?.let { freshTimes ->
            val target = getUpcomingPrayerForecastTarget(
                prayerTimes = freshTimes,
                timeOffsets = storedOffsets,
                now = LocalDateTime.now(),
            )
            val displayName = getPrayerDisplayName(target.prayerName, target.date)
            val insight = withTimeoutOrNull(3_500L) {
                CurrentWeatherRepository.getPrayerInsight(
                    latitude = freshTimes.location.latitude,
                    longitude = freshTimes.location.longitude,
                    prayerName = displayName,
                    prayerDate = target.date,
                    prayerTime = target.time,
                    thresholds = prayerWeatherThresholds,
                )
            }
            insight?.compactText?.takeIf { it.isNotBlank() }?.let { warningText ->
                val warningDelay = prayerWeatherWarningDelayMillis(
                    summary = insight.summary,
                    thresholds = prayerWeatherThresholds,
                )
                val warningEligibleAt = appOpenStartedAt + warningDelay
                val remainingDelay = warningEligibleAt - System.currentTimeMillis()
                if (remainingDelay > 0L) {
                    delay(remainingDelay)
                }
                // A manual pull-to-sync may have produced a newer warning while
                // the app-open result was waiting; never overwrite that result.
                if (syncWeatherResult == null) {
                    syncWeatherResult = warningText
                }
            }
        }

        // Note: calculatePrayerTimes() now handles turning off isLoading
    }

    // PERMISSION CHANGE HANDLER - Update data when permissions change
    LaunchedEffect(locationPermissionState.status) {
        android.util.Log.d("PrayerScreen", "Permission status changed, running background update...")
        // Update in background with fresh GPS - calculatePrayerTimes() handles loading state
        calculatePrayerTimes(true) // forceGpsRefresh = true when permission changes
    }

    // Animate blur/dim for smooth Control Center transitions
    val controlCenterProgress by animateFloatAsState(
        targetValue = if (popupDialState != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
        label = "controlCenterProgress",
    )

    // Use PullToSyncContainer component wrapped in Box for Control Center overlay
    Box(modifier = modifier.fillMaxSize()) {
        // Main content - wrapped in Box with layerBackdrop to capture for Control Center glass effect
        // Blur and dim animate smoothly based on Control Center progress
        // CRITICAL: Check popupDialState != null to immediately stop effects on dismiss (prevents lingering shadow on navigation)
        val isPopupActive = popupDialState != null
        Box(
            modifier = Modifier
                .fillMaxSize()
                // CRITICAL: Only apply ALL layer effects when popup is active to prevent visual artifacts during navigation
                .then(
                    if (isPopupActive) {
                        Modifier
                            .layerBackdrop(controlCenterBackdrop)
                            .graphicsLayer {
                                if (controlCenterProgress > 0f) {
                                    val blurRadius = 4f.dp.toPx() * controlCenterProgress
                                    renderEffect = androidx.compose.ui.graphics.BlurEffect(blurRadius, blurRadius)
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                if (controlCenterProgress > 0f) {
                                    drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f * controlCenterProgress))
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
        ) {
            // Single source of truth: Home renders the SAME VM-produced prayer-alert state
            // (prayerAlertOverride = mainViewModel.prayerAlertState) that every other page
            // renders, so Home and other pages are always in sync. The VM's app-wide ticker is
            // the sole producer (it reads the same cached prayer times Home's calculator writes),
            // so Home no longer computes or pushes its own banner.
            val prayerAlertState = prayerAlertOverride

            val silentModeState by com.starception.submission.feature.prayertimes.wobble.rememberSilentModeState()
            val islamicEventStateProvider = remember {
                EntryPointAccessors.fromApplication(
                    screenContext.applicationContext,
                    PrayerTimeCalculatorEntryPoint::class.java,
                ).islamicEventStateProvider()
            }
            val islamicEventState by islamicEventStateProvider.state.collectAsStateWithLifecycle()
            PullToSyncContainer(
                isRefreshing = isRefreshing,
                onRefresh = { onSetSyncing(true) },
                isOffline = isOffline,
                offlineText = offlineText,
                foregroundFeedback = voiceFeedback.message?.let { message ->
                    com.starception.submission.feature.prayertimes.wobble.SyncBarFeedback(
                        text = message,
                        actionLabel = if (voiceFeedback.canRetry) "Try again" else null,
                        onAction = if (voiceFeedback.canRetry) {
                            { com.starception.submission.ui.search.SearchPrefillBus.requestVoiceSearch() }
                        } else null,
                    )
                } ?: autoMarkedPrayerFeedback,
                idleContainerColor = Color.Transparent,
                idleContainerBrush = mainPageBackgroundBrush(),
                downloadProgress = downloadProgress,
                downloadLabel = downloadLabel,
                isTtsPreparing = isTtsPreparing,
                mediaBar = com.starception.submission.ui.mediaSyncBarRow(
                    state = mediaState,
                    playbackProgress = mediaProgress,
                    onAction = onMediaAction,
                    onTitleClick = {
                        val source = mediaState.playback.source
                        if (onMediaSourceClick != null) {
                            onMediaSourceClick.invoke(source)
                        } else {
                            (source as? com.starception.submission.media.MediaSource.Quran)
                                ?.let { onSurahClick(it.surahIndex + 1) }
                        }
                    },
                    isTtsPreparing = isTtsPreparing,
                ),
                prayerAlertState = prayerAlertState,
                forbiddenPrayerTimeState = forbiddenPrayerTimeState,
                weatherWarningText = syncWeatherResult,
                onWeatherWarningDismiss = { syncWeatherResult = null },
                silentModeState = silentModeState,
                islamicEventState = islamicEventState,
                onIslamicEventClick = { event ->
                    com.starception.submission.ui.search.SearchPrefillBus.requestSearch(event.searchQuery)
                },
                modifier = Modifier.fillMaxSize(),
            ) { syncState ->
                val outerConfiguration = LocalConfiguration.current
                val outerIsLandscape = outerConfiguration.orientation == Configuration.ORIENTATION_LANDSCAPE
                var showAllPrayers by rememberSaveable { mutableStateOf(false) }
                // Prayer rows share the measured space left by the insight tile;
                // resize gestures may reveal one, two, or three readable rows.
                var insightTileExpanded by remember { mutableStateOf(false) }
                var insightReaderOpen by remember { mutableStateOf(false) }
                var homeInlineReadingExpanded by remember { mutableStateOf(false) }
                var insightReaderChromeHidden by remember { mutableStateOf(false) }
                var immersiveScrollArmed by remember { mutableStateOf(false) }
                val portraitScrollState = rememberScrollState()
                val homeIsScrolling = remember(portraitScrollState) { { portraitScrollState.isScrollInProgress } }
                val immersiveScrollThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
                val readingFullscreen = insightReaderOpen && expandedInsightPage == 2
                val insightTileImmersive = insightTileExpanded && (readingFullscreen || shouldHideHomeNavigationForInsight(
                    readerOpen = insightTileExpanded,
                    readerChromeHidden = insightReaderChromeHidden,
                    scrollArmed = immersiveScrollArmed,
                    scrollOffsetPx = portraitScrollState.value,
                    thresholdPx = immersiveScrollThresholdPx,
                ))
                LaunchedEffect(insightTileImmersive) {
                    com.starception.submission.ui.InsightImmersiveBus.update(insightTileImmersive)
                }
                DisposableEffect(Unit) {
                    onDispose {
                        com.starception.submission.ui.InsightImmersiveBus.update(false)
                    }
                }
                // Lets the "Show All Prayers" control reclaim the enlarged tile's
                // space: bumping this folds the carousel back to normal height.
                var collapseTileRequest by remember { mutableIntStateOf(0) }
                LaunchedEffect(insightTileExpanded) {
                    // The enlarged carousel and the full prayer schedule cannot
                    // both fit on screen; expanding a tile wins and folds the
                    // extra prayer rows. Expanding the schedule while a tile is
                    // enlarged is handled by the toggle itself, which collapses
                    // the tile first.
                    if (insightTileExpanded && showAllPrayers) {
                        showAllPrayers = false
                    }
                }
                LaunchedEffect(insightReaderOpen) {
                    immersiveScrollArmed = false
                    if (insightReaderOpen) {
                        portraitScrollState.animateScrollTo(0)
                        immersiveScrollArmed = true
                    }
                }
                var measuredHomeViewport by remember { mutableStateOf(IntSize.Zero) }
                var homeViewportTopInWindowPx by remember { mutableFloatStateOf(Float.NaN) }
                var homeSurfaceTopInWindowPx by remember { mutableFloatStateOf(Float.NaN) }
                var homeWindowHeightPx by remember { mutableFloatStateOf(0f) }
                val homeSystemBarRootView = LocalView.current.rootView
                var restingInsightTopInWindowPx by remember { mutableFloatStateOf(Float.NaN) }
                var insightHeightPx by remember { mutableIntStateOf(0) }
                var prayerHeaderHeightPx by remember { mutableIntStateOf(0) }
                var homeFooterHeightPx by remember { mutableIntStateOf(0) }
                var homeReflectionHeightPx by remember { mutableIntStateOf(0) }
                var prayerScheduleRevealHeightPx by remember { mutableIntStateOf(0) }
                var prayerArrowTopInWindowPx by remember { mutableFloatStateOf(Float.NaN) }
                var coverReflectionHeightPx by remember { mutableIntStateOf(0) }
                LaunchedEffect(portraitScrollState) {
                    snapshotFlow {
                        // The disclosure grows below the cover; it must never reduce the cover's own height.
                        (homeReflectionHeightPx - prayerScheduleRevealHeightPx).coerceAtLeast(0).takeIf {
                            portraitScrollState.value == 0 && !homeIsScrolling()
                        }
                    }.collect { height -> if (height != null) coverReflectionHeightPx = height }
                }
                val homeTranslationLanguage = rememberHomeTranslationLanguage(screenContext.applicationContext)
                // Content scrolls naturally after the insight reaches its resize limit.
                val pullGestureScrollState = rememberScrollableState { 0f }
                // Dynamic top inset: full at rest, collapses during pull (Fitbit-style)
                val statusBarInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
                    .asPaddingValues().calculateTopPadding()
                val navigationBarInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                    .asPaddingValues().calculateBottomPadding()
                val navigationTopInWindowPx by com.starception.submission.ui.InsightImmersiveBus
                    .navigationTopInWindowPx.collectAsStateWithLifecycle()
                val viewportBottomPx = homeViewportTopInWindowPx + measuredHomeViewport.height
                val floatingNavigationClearance = if (!outerIsLandscape && !insightTileExpanded) {
                    with(LocalDensity.current) {
                        homeNavigationOverlapPx(viewportBottomPx, navigationTopInWindowPx)?.toDp()
                            ?: (WindowInsets.navigationBars.getBottom(this).toDp() +
                                com.starception.submission.ui.FloatingNavigationDimensions.controlSize +
                                com.starception.submission.ui.FloatingNavigationDimensions.bottomGap)
                    }
                } else 0.dp
                val clearancePx = with(LocalDensity.current) { floatingNavigationClearance.roundToPx() }
                val homeViewport = IntSize(measuredHomeViewport.width, (measuredHomeViewport.height - clearancePx).coerceAtLeast(0))
                val homeViewportBottomInWindowPx = homeViewportTopInWindowPx + homeViewport.height
                val dynamicTopInset = statusBarInset * (1f - (syncState.wobbleIntensity * 2f).coerceAtMost(1f))
                val darkHome = LocalDarkTheme.current
                val homeFeed = homeFeedPalette(MaterialTheme.colorScheme)
                var coverPage by rememberSaveable { mutableIntStateOf(0) }
                var exploreExpanded by rememberSaveable { mutableStateOf(false) }
                var prayerRevealScrollOrigin by remember { mutableStateOf<Int?>(null) }
                val prayerCollapseThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }
                val latestPrayerExpanded by rememberUpdatedState(exploreExpanded)
                val prayerAutoCollapse = remember(prayerCollapseThresholdPx) {
                    PrayerScheduleAutoCollapse(
                        thresholdPx = prayerCollapseThresholdPx,
                        isExpanded = { latestPrayerExpanded },
                        onCollapse = {
                            // The user owns this scroll; do not animate back to the opening position.
                            prayerRevealScrollOrigin = null
                            exploreExpanded = false
                        },
                    )
                }
                val prayerArrowInsetPx = with(LocalDensity.current) { 56.dp.toPx() }
                LaunchedEffect(exploreExpanded) {
                    if (exploreExpanded && prayerArrowTopInWindowPx.isFinite() && homeViewportTopInWindowPx.isFinite()) {
                        prayerRevealScrollOrigin = portraitScrollState.value
                        val target = (portraitScrollState.value + prayerArrowTopInWindowPx -
                            homeViewportTopInWindowPx - prayerArrowInsetPx).roundToInt().coerceAtLeast(0)
                        portraitScrollState.animateScrollTo(target,
                            tween(PrayerScheduleExpandDurationMillis, easing = PrayerScheduleEasing))
                    } else if (!exploreExpanded) {
                        prayerRevealScrollOrigin?.let { origin ->
                            prayerRevealScrollOrigin = null
                            portraitScrollState.animateScrollTo(origin,
                                tween(PrayerScheduleCollapseDurationMillis, easing = PrayerScheduleEasing))
                        }
                    }
                }
                BackHandler(enabled = exploreExpanded && !outerIsLandscape) { exploreExpanded = false }
                val catState = remember { ValleyCatState() }
                LaunchedEffect(catState, homeAssets) {
                    homeAssets.downloadedText(CatPettingAsset.KEY, CatPettingAsset.MAX_BYTES)
                        .collect { catState.updatePettingModel(it) }
                }
                val prayerLake = com.starception.submission.feature.prayertimes.rememberPrayerLake()
                val haramPanorama = com.starception.submission.feature.prayertimes.rememberMakkahPanorama()
                val coverScrollPosition = remember { mutableFloatStateOf(coverPage.toFloat()) }
                val coverSkyScene = remember { HomeCoverSkyScene() }
                val homeRecommendationStore = remember(screenContext.applicationContext) {
                    HomePageRecommendationStore(screenContext.applicationContext)
                }
                var homeRecommendationContext by remember { mutableStateOf(latestExpandedKnowledgeContext) }
                LaunchedEffect(nudgeDay, latestExpandedKnowledgeContext.homePrayerName,
                    latestExpandedKnowledgeContext.homeReadingTime, latestExpandedKnowledgeContext.interestRoutine,
                    latestExpandedKnowledgeContext.routinePrayerSchedule,
                    insightTileExpanded, insightReaderOpen, homeInlineReadingExpanded) {
                    if (insightTileExpanded || insightReaderOpen || homeInlineReadingExpanded) return@LaunchedEffect
                    awaitHomeLayoutIdle(homeIsScrolling)
                    homeRecommendationContext = latestExpandedKnowledgeContext
                }
                val homeRoutine = homeRecommendationContext.interestRoutine
                val homeSessionId by HomeRecommendationSession.id.collectAsStateWithLifecycle()
                var homePresentation by remember { mutableStateOf(HomePresentationWindow(nudgeDay, homeSessionId)) }
                val homeDate = remember(homePresentation.day) { LocalDate.parse(homePresentation.day) }
                val homeReadingOpen = insightTileExpanded || insightReaderOpen || homeInlineReadingExpanded
                fun selectedReading() = com.starception.submission.core.ui.SurahReadingProgressRepository
                    .latestIncomplete(screenContext)?.surahNumber?.let { number ->
                        com.starception.submission.feature.quran.QuranData.surahs.firstOrNull { it.number == number }
                    } ?: com.starception.submission.feature.quran.dailyReading(kotlinx.datetime.LocalDate.parse(nudgeDay))
                var homeReadingChoice by remember { mutableStateOf(selectedReading()) }
                LaunchedEffect(nudgeDay, homeSessionId, insightTileExpanded, insightReaderOpen, homeInlineReadingExpanded) {
                    val readingOpen = insightTileExpanded || insightReaderOpen || homeInlineReadingExpanded
                    homePresentation = homePresentation.refresh(nudgeDay, homeSessionId, readingOpen)
                    if (!readingOpen) homeReadingChoice = selectedReading()
                }
                val homeRecommendationContextKey = with(homeRecommendationContext) {
                    val version = if (HomeSemanticRankings.enabled) HomeSemanticRankings.VERSION else "home-relevance-v2"
                    "${homePresentation.day}|$version|$homePrayerName|$homeReadingTime|${interestRoutine?.name ?: "DAYTIME"}|reading:${homeReadingChoice.number}|${com.starception.submission.ml.DeenlyKnowledgeModel.ANSWER_MODEL_SHA256}"
                }
                val homePageGeneration = remember(homePresentation, homeRecommendationContextKey) {
                    HomePageGenerationCache.forDay(homePresentation.day, "$homeRecommendationContextKey|${homePresentation.session}").also {
                        homeRecommendationStore.restore(homePresentation.day, it, homeRecommendationContextKey, homePresentation.session,
                            rankingContext = homeRecommendationContext)
                    }
                }
                val generatedHomePages = homePageGeneration.generated
                val visibleHomePages = homePageGeneration.visibleReadings
                val homeModelAvailable = screenKnowledgeModelAvailable
                val homeRankingAvailable = HomeSemanticRankings.enabled || homeModelAvailable
                LaunchedEffect(homeModelAvailable) {
                    if (!homeModelAvailable) {
                        // Downloads may finish in the app-shell sheet while Home
                        // remains composed. Poll only the file metadata until it
                        // appears; never invoke inference on this timer.
                        while (true) {
                            delay(15_000)
                            val available = withContext(Dispatchers.IO) {
                                com.starception.submission.ml.DeenlyKnowledgeModel(screenContext.applicationContext)
                                    .isKnowledgeModelAvailable()
                            }
                            if (available) {
                                aiModelDownloadTick++
                                break
                            }
                        }
                    }
                }
                val homeScrollThreshold = with(LocalDensity.current) { 96.dp.roundToPx() }
                var homeScrollEngaged by remember(coverPage, portraitScrollState) {
                    mutableStateOf(portraitScrollState.value >= homeScrollThreshold)
                }
                LaunchedEffect(coverPage, portraitScrollState, homeScrollThreshold, isLoading, insightTileExpanded) {
                    if (isLoading || insightTileExpanded) return@LaunchedEffect
                    awaitHomeLayoutIdle(homeIsScrolling) {
                        // A short feed can reach its end before the normal scroll threshold.
                        portraitScrollState.viewportSize > 0 &&
                            portraitScrollState.value >= homeScrollThreshold.coerceAtMost(portraitScrollState.maxValue)
                    }
                    homeScrollEngaged = true
                }
                // Measure in the unscrolled feed so each pixel of a fling does not write layout state.
                var restingRecommendationBottom by remember { mutableFloatStateOf(Float.NaN) }
                val recommendationScrollStep = with(LocalDensity.current) { 48.dp.roundToPx() }
                val readingScroll = remember(coverPage, homePageGeneration, recommendationScrollStep, homeReadingOpen) {
                    ReadingPaginationScroll(recommendationScrollStep)
                }
                val latestRecommendationViewportTop by rememberUpdatedState(homeViewportTopInWindowPx)
                val latestRecommendationViewportBottom by rememberUpdatedState(homeViewportBottomInWindowPx)

                suspend fun awaitReadingLayoutIdle() {
                    awaitHomeLayoutIdle(homeIsScrolling) {
                        restingRecommendationBottom - portraitScrollState.value >= latestRecommendationViewportTop
                    }
                }

                fun homeRecommendationSituation(page: Int): String = listOfNotNull(
                    latestExpandedAppSituation,
                    "Local date: $homeDate. Time of day: ${homeRecommendationContext.homeReadingTime}.",
                    homeRoutine?.let { "Relevant Interests routine: ${it.title}. Use the original verified wording and notes." },
                    "Home tile: ${homeFeedPage(page).eyebrow}. ${homeFeedPage(page).prompt}",
                ).joinToString(" ")

                val homeRecommendationWork = remember { Mutex() }
                suspend fun <T> runHomeRecommendationWork(block: suspend () -> T): T =
                    homeRecommendationWork.withLock {
                        awaitHomeLayoutIdle(homeIsScrolling)
                        withContext(Dispatchers.Default) { block() }
                    }

                suspend fun loadHomeRecommendation(
                    page: Int,
                    kind: KnowledgeSourceKind,
                    variation: Int,
                    readingSurah: Int? = null,
                    excludedSources: Set<String> = emptySet(),
                    recentHomeSourceIds: List<String> = emptyList(),
                ): NowNudgeKnowledgeCandidate? {
                    val topic = HomeRecommendationTopic.forPage(page)
                    val situation = homeRecommendationSituation(page)
                    val rankingContext = homeRecommendationContext.copy(nowEpochMillis = System.currentTimeMillis())
                    return runHomeRecommendationWork {
                        nowNudgeKnowledgeProvider.load(
                            date = homeDate,
                            variation = variation,
                            query = topic.queries.first(),
                            appSituation = situation,
                            rankingContext = rankingContext,
                            requiredSurahNumber = readingSurah,
                            sourceKind = kind,
                            excludedSourceIds = excludedSources,
                            generateHeading = false,
                            requiredTopic = topic,
                            recentHomeSourceIds = recentHomeSourceIds,
                            preferTimelyInterests = kind == KnowledgeSourceKind.DUA && page in setOf(0, 1, 4),
                            homePage = page,
                            rerankForHome = homeModelAvailable && kind == homeFeaturedRecommendationKind(page, homeRoutine),
                        )
                    }
                }

                var preparingReadingPage by remember { mutableStateOf<Int?>(null) }
                var loadingMoreReadingPage by remember { mutableStateOf<Int?>(null) }
                LaunchedEffect(coverPage, homeScrollEngaged, homeRankingAvailable, homePageGeneration, homeReadingOpen) {
                    if (homeReadingOpen) return@LaunchedEffect
                    val page = coverPage.coerceIn(0, 4)
                    val featuredKind = homeFeaturedRecommendationKind(page, homeRoutine)
                    val recommendationKinds = if (homeScrollEngaged && homeRankingAvailable) {
                        listOf(featuredKind) + homeRecommendationKinds(page).filterNot { it == featuredKind }
                    } else listOf(featuredKind, homeFeaturedRecommendationKind(page)).distinct()
                    val readingSurah = homeReadingChoice.number
                    val readingSlot = homeRecommendationSlot(page, KnowledgeSourceKind.SURAH)
                    if (generatedHomePages[readingSlot]?.let {
                            !homeReflectionMatchesReading(page, readingSurah, it.target)
                        } == true) {
                        generatedHomePages.remove(readingSlot)
                        homePageGeneration.attempted.remove(readingSlot)
                        homePageGeneration.resolvedSlots.remove(readingSlot)
                    }
                    // Fast swipes cancel this delay. Find sources for each kind serially on the active tile.
                    delay(500)
                    while (true) {
                        val pending = recommendationKinds.filter { kind ->
                            val slot = homeRecommendationSlot(page, kind)
                            homePageGeneration.needsSource(slot) ||
                                (homeRankingAvailable && kind == featuredKind && homePageGeneration.rerankAttempted[slot] != true)
                        }
                        if (pending.isEmpty()) break
                        val now = android.os.SystemClock.elapsedRealtime()
                        val ready = pending.filter { kind ->
                            (homePageGeneration.retryAfter[homeRecommendationSlot(page, kind)] ?: 0L) <= now
                        }
                        if (ready.isEmpty()) {
                            delay(pending.minOf { homePageGeneration.retryAfter.getValue(homeRecommendationSlot(page, it)) } - now)
                            continue
                        }
                        awaitHomeLayoutIdle(homeIsScrolling)
                        preparingReadingPage = page
                        try {
                            for (kind in ready) {
                                val slot = homeRecommendationSlot(page, kind)
                                try {
                                    val recent = if (kind == featuredKind) {
                                        val last = (generatedHomePages[slot] ?: generatedHomePages[page])?.sourceId
                                        val otherPrayer = if (page in 0..1) {
                                            generatedHomePages[homeRecommendationSlot(1 - page, kind)]?.sourceId
                                        } else null
                                        (listOfNotNull(last, otherPrayer) + homeRecommendationStore.recentSourceIds(slot)).distinct()
                                    } else emptyList()
                                    val candidate = loadHomeRecommendation(
                                        page, kind, 128 + page * 16,
                                        readingSurah = readingSurah.takeIf { page == 2 && kind == KnowledgeSourceKind.SURAH },
                                        recentHomeSourceIds = recent,
                                    )
                                    if (candidate != null) {
                                        if (kind == featuredKind || homeArtworkReading(page, visibleHomePages, homeRoutine) == null) {
                                            awaitHomeLayoutIdle(homeIsScrolling)
                                        } else awaitReadingLayoutIdle()
                                        generatedHomePages[slot] = candidate
                                        homePageGeneration.staleSlots.remove(slot)
                                        homePageGeneration.resolvedSlots[slot] = true
                                        homeRecommendationStore.save(
                                            homePresentation.day, slot, candidate, homeRecommendationContextKey, homePresentation.session,
                                            rerankAttempted = homeRankingAvailable && kind == featuredKind,
                                        )
                                    } else {
                                        // The tile has no eligible source of this kind in the local corpus.
                                        homePageGeneration.resolvedSlots[slot] = true
                                    }
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    android.util.Log.w("HomeReflection", "Could not prepare ${kind.label} for page $page", error)
                                }
                                if (homeRankingAvailable && kind == featuredKind) homePageGeneration.rerankAttempted[slot] = true
                                homePageGeneration.attempts[slot] = (homePageGeneration.attempts[slot] ?: 0) + 1
                                if (homePageGeneration.needsSource(slot)) {
                                    homePageGeneration.retryAfter[slot] = android.os.SystemClock.elapsedRealtime() + 30_000L
                                }
                            }
                            awaitHomeLayoutIdle(homeIsScrolling)
                        } finally {
                            preparingReadingPage = null
                        }
                    }
                }
                LaunchedEffect(readingScroll, homeScrollEngaged, homeRankingAvailable, homeReadingOpen) {
                    if (!homeRankingAvailable || !homeScrollEngaged || homeReadingOpen) return@LaunchedEffect
                    val page = coverPage.coerceIn(0, 4)
                    val kinds = homeRecommendationKinds(page)
                    val firstSlots = kinds.map { homeRecommendationSlot(page, it) }
                    val attempted = homePageGeneration.attemptedAdditionalSources.getOrPut(page) { mutableSetOf() }
                    attempted += homePageGeneration.additionalRecommendations[page].orEmpty().map { it.sourceId }
                    var variation = 256 + page * 32 + attempted.size
                    while (true) {
                        awaitHomeLayoutIdle(homeIsScrolling) {
                            val scroll = portraitScrollState.value
                            val bottom = restingRecommendationBottom - scroll
                            readingScroll.requested &&
                                bottom in latestRecommendationViewportTop..latestRecommendationViewportBottom &&
                                firstSlots.any { slot -> generatedHomePages[slot] != null } &&
                                firstSlots.none { slot ->
                                    homePageGeneration.needsSource(slot) && (homePageGeneration.attempts[slot] ?: 0) == 0
                                }
                        }
                        readingScroll.consumeRequest()
                        loadingMoreReadingPage = page
                        try {
                            val batch = mutableListOf<NowNudgeKnowledgeCandidate>()
                            for (kind in kinds) {
                                try {
                                    val excluded = attempted + firstSlots.mapNotNull { generatedHomePages[it]?.sourceId } +
                                        batch.map { it.sourceId }
                                    loadHomeRecommendation(page, kind, variation++, excludedSources = excluded)?.let(batch::add)
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    android.util.Log.w("HomeReflection", "Could not prepare more ${kind.label} for page $page", error)
                                }
                            }
                            if (batch.isNotEmpty()) {
                                awaitReadingLayoutIdle()
                                attempted += batch.map { it.sourceId }
                                val updated = homePageGeneration.additionalRecommendations[page].orEmpty() + batch
                                homePageGeneration.additionalRecommendations[page] = updated
                                homeRecommendationStore.saveAdditional(homePresentation.day, page, updated, homeRecommendationContextKey)
                            } else {
                                awaitHomeLayoutIdle(homeIsScrolling)
                            }
                        } finally {
                            loadingMoreReadingPage = null
                        }
                    }
                }
                LaunchedEffect(coverPage, homeScrollEngaged, homeModelAvailable, homePageGeneration, homeReadingOpen) {
                    if (!homeModelAvailable || homeReadingOpen) return@LaunchedEffect
                    val page = coverPage.coerceIn(0, 4)
                    val featuredSlot = homeRecommendationSlot(page, homeFeaturedRecommendationKind(page, homeRoutine))
                    val slots = if (homeScrollEngaged) {
                        homeRecommendationKinds(page).map { homeRecommendationSlot(page, it) }
                    } else listOf(featuredSlot, homeRecommendationSlot(page, homeFeaturedRecommendationKind(page))).distinct()
                    val attempted = homePageGeneration.attemptedHeadings.getOrPut(page) { mutableSetOf() }
                    while (true) {
                        val candidate = snapshotFlow {
                            val primary = slots.mapNotNull { slot ->
                                generatedHomePages[slot]?.takeIf { homePageGeneration.resolvedSlots[slot] == true &&
                                    (slot != featuredSlot || homePageGeneration.rerankAttempted[slot] == true) }
                            }
                            val additional = if (homeScrollEngaged) homePageGeneration.additionalRecommendations[page].orEmpty() else emptyList()
                            (primary + additional).firstOrNull {
                                (!it.modelGenerated || (it.target is NowNudgeKnowledgeTarget.Hadith && it.hadithExcerpt == null)) &&
                                    it.sourceId !in attempted
                            }
                        }.first { it != null } ?: break
                        try {
                            val situation = homeRecommendationSituation(page)
                            val enriched = runHomeRecommendationWork {
                                nowNudgeKnowledgeProvider.addHeading(candidate, situation)
                            }
                            if (enriched != candidate) {
                                val slot = slots.firstOrNull { generatedHomePages[it]?.sourceId == candidate.sourceId }
                                if (slot == featuredSlot || !homeScrollEngaged) {
                                    awaitHomeLayoutIdle(homeIsScrolling)
                                } else awaitReadingLayoutIdle()
                                if (slot != null) {
                                    generatedHomePages[slot] = enriched
                                    homePageGeneration.attempted[slot] = true
                                    homeRecommendationStore.save(
                                        homePresentation.day, slot, enriched, homeRecommendationContextKey, homePresentation.session,
                                        rerankAttempted = homePageGeneration.rerankAttempted[slot] == true,
                                    )
                                } else {
                                    val updated = homePageGeneration.additionalRecommendations[page].orEmpty().map {
                                        if (it.sourceId == candidate.sourceId) enriched else it
                                    }
                                    homePageGeneration.additionalRecommendations[page] = updated
                                    homeRecommendationStore.saveAdditional(homePresentation.day, page, updated, homeRecommendationContextKey)
                                }
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            android.util.Log.w("HomeReflection", "Could not prepare a heading for page $page", error)
                        }
                        attempted += candidate.sourceId
                    }
                }
                val automaticSky = prayerValleySky(currentTime, prayerTimes, storedOffsets)
                var previewSky by rememberSaveable(automaticSky.night) { mutableStateOf(false) }
                val valleySky = automaticSky.withSkyPreview(previewSky)
                val prayerArtworkNight = valleySky.night
                val coverReadingDate = LocalDate.parse(nudgeDay)
                val currentHomeWeather by rememberCurrentWeatherLoadState(prayerTimes?.location)
                val homeDateLabel = coverReadingDate.format(
                    java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", java.util.Locale.getDefault()),
                )
                val homeWeather = (currentHomeWeather as? CurrentWeatherLoadState.Available)?.weather?.let {
                    "${it.temperatureCelsius.roundToInt()}°C · ${weatherConditionLabel(it)}"
                }
                val homePlace = remember(location, prayerTimes?.location) {
                    val data = prayerTimes?.location
                    val place = prayerLocationLabel(data) {
                        getLocationWithCountryCode(location, data)
                    }.singleLine
                    homeHeaderLocation(place, data?.country.orEmpty(), data?.countryCode.orEmpty())
                }
                val homeHijriDate = remember(coverReadingDate, java.util.Locale.getDefault()) {
                    runCatching {
                        java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy G", java.util.Locale.getDefault())
                            .format(java.time.chrono.HijrahChronology.INSTANCE.date(coverReadingDate))
                    }.getOrNull()
                }
                val homeSupportingTexts = listOfNotNull(
                    HomeHeaderDetail(homeDateLabel, HomeHeaderDetailKind.Calendar),
                    homeHijriDate?.let { HomeHeaderDetail(it, HomeHeaderDetailKind.Calendar) },
                    homePlace.takeIf { it.isNotBlank() }?.let { HomeHeaderDetail(it, HomeHeaderDetailKind.Location) },
                    homeWeather?.let { HomeHeaderDetail(it, HomeHeaderDetailKind.Weather) },
                )
                val coverReading = homeReadingChoice
                val coverCurrentPrayer = prayerTimes?.getActualPrayers(currentTime)?.firstOrNull { it.isCurrently }
                val coverReadingProgress = com.starception.submission.core.ui.SurahReadingProgressRepository
                    .progressFor(screenContext, coverReading.number)
                val coverResumeAyah = coverReadingProgress?.let { progress ->
                    progress.lastAyahIndex.takeIf { it in 1..progress.totalAyahs }
                }
                val coverReadingInsight = rememberHomeReadingEngraving(
                    coverReading.number, homeTranslationLanguage, homeIsScrolling,
                )
                val coverNextPrayer = PrayerTimeHelpers.getNextPrayer(currentTime, prayerTimes)
                val coverCurrentPrayerName = coverCurrentPrayer?.name?.let(::getPrayerDisplayName).orEmpty()
                val coverNextPrayerName = coverNextPrayer?.first?.let(::getPrayerDisplayName).orEmpty()
                val coverLocation = prayerTimes?.location?.takeIf { it.isValid() }
                val coverQiblaBearing = remember(coverLocation) {
                    coverLocation?.let {
                        com.starception.submission.feature.prayertimes.utils.calculateQiblaDirection(it.latitude, it.longitude)
                    }
                }
                val coverQiblaDistance = remember(coverLocation) {
                    coverLocation?.let {
                        val meters = FloatArray(1)
                        android.location.Location.distanceBetween(it.latitude, it.longitude, 21.4225, 39.8262, meters)
                        meters[0].toDouble() / 1_000
                    }
                }
                val headerFadeDistancePx = with(LocalDensity.current) { 96.dp.toPx() }
                val statusDensity = LocalDensity.current
                val coverUsesLightText = homeCoverHeaderUsesLightText(coverPage, prayerArtworkNight)
                val statusFeedBackground = if (outerIsLandscape) MaterialTheme.colorScheme.background else homeFeed.background
                val homeLightStatusIcons by remember(
                    statusDensity, coverUsesLightText, statusFeedBackground, portraitScrollState,
                ) {
                    derivedStateOf {
                        with(statusDensity) {
                            homeStatusBarUsesLightIcons(
                                coverUsesLightText = coverUsesLightText,
                                scrollOffset = portraitScrollState.value.toDp().value,
                                coverHeight = insightHeightPx.toDp().value,
                                feedBackground = statusFeedBackground,
                                readerExpanded = insightTileExpanded,
                            )
                        }
                    }
                }
                val bannerLightStatusIcons = homeBannerUsesLightIcons(
                    reveal = syncState.wobbleIntensity,
                    bannerBackground = MaterialTheme.colorScheme.tertiaryContainer,
                )
                LaunchedEffect(homeLightStatusIcons, bannerLightStatusIcons, outerIsLandscape) {
                    com.starception.submission.ui.HomeSystemBarAppearance.update(
                        homeLightStatusIcons.takeUnless { outerIsLandscape },
                        bannerLightStatusIcons.takeUnless { outerIsLandscape },
                    )
                }
                DisposableEffect(Unit) {
                    onDispose { com.starception.submission.ui.HomeSystemBarAppearance.update(null) }
                }
                val barDensity = LocalDensity.current
                // SafeDrawing includes IME/consumed layout space. These masks belong
                // only to the real window bars, not to an already shifted content sheet.
                val protectionStatusHeight = WindowInsets.statusBars.getTop(barDensity).toFloat()
                val protectionNavigationHeight = WindowInsets.navigationBars.getBottom(barDensity).toFloat()
                Box(Modifier.fillMaxSize().then(
                    if (darkHome || !outerIsLandscape) Modifier.background(homeFeed.background)
                    else Modifier.background(mainPageBackgroundBrush()),
                 ).onGloballyPositioned {
                     homeSurfaceTopInWindowPx = it.positionInWindow().y
                     homeWindowHeightPx = homeSystemBarRootView.height.toFloat()
                 }.homeSystemBarProtection(
                     surfaceTopInWindow = { homeSurfaceTopInWindowPx },
                     windowHeight = { homeWindowHeightPx },
                      statusBarHeight = 0f,
                     navigationBarHeight = protectionNavigationHeight,
                      color = Color.Black,
                     alpha = {
                          homeReaderGestureProtectionAlpha(outerIsLandscape, insightTileExpanded)
                     },
                 )) {
                if (!outerIsLandscape) {
                    HomeCoverArtworkBackdrop(
                        catState = catState,
                        lake = prayerLake,
                        panorama = haramPanorama,
                        valleySky = valleySky,
                        position = coverScrollPosition,
                        skyScene = coverSkyScene,
                        useNightArtwork = prayerArtworkNight,
                        isDarkTheme = true,
                        isExpanded = insightTileExpanded,
                        scrollOffsetPx = { portraitScrollState.value },
                        coverHeightPx = insightHeightPx,
                    )
                }
                com.starception.submission.ui.AppTopSearchBar(
                    title = stringResource(R.string.prayer_times_title),
                    onSettingsClick = onSettingsClick,
                    modifier = Modifier,
                    pillContainerColor = if (outerIsLandscape) Color.Unspecified else if (darkHome) Color(0xFF25362B) else Color(0xFFF7F5FB),
                    pillContentColor = if (outerIsLandscape) Color.Unspecified else if (darkHome) Color.White else Color(0xFF191724),
                    homeImmersiveHeader = !outerIsLandscape,
                    guideHomeActions = true,
                    // Keep the home actions hidden until the reader's closing
                    // motion has cleared the header, including its fluid recess.
                    homeHeaderActionsVisible = !insightTileExpanded && !insightReaderOpen,
                    homeHeaderLightText = homeCoverHeaderUsesLightText(coverPage, prayerArtworkNight),
                    homeSupportingTexts = homeSupportingTexts,
                    homeHeaderVisibility = {
                        if (insightTileExpanded || insightReaderOpen) 0f else
                            (1f - portraitScrollState.value / headerFadeDistancePx).coerceIn(0f, 1f)
                    },
                    topInset = dynamicTopInset,
                    onVerseClick = onSurahClickWithAyah,
                    onSearchSubmit = onSearchSubmit,
                ) {
                    // Apply syncState.pullModifier here so the inner ComposeView's scrollable
                    // feeds the outer PullToSyncContainer's NestedScrollConnection. Without
                    // this the View↔Compose boundary swallows the drag events.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .onSizeChanged { measuredHomeViewport = it }
                             .onGloballyPositioned { homeViewportTopInWindowPx = it.positionInWindow().y }
                             .homeSystemBarContentClip(
                                 surfaceTopInWindow = { homeViewportTopInWindowPx },
                                 windowHeight = { homeWindowHeightPx },
                                 statusBarHeight = protectionStatusHeight,
                                 navigationBarHeight = protectionNavigationHeight,
                                 dockClearancePx = clearancePx,
                                 remainingScrollPx = { portraitScrollState.maxValue - portraitScrollState.value },
                                 feedOpacity = {
                                     homeBackdropFeedOpacity(portraitScrollState.value.toFloat(), insightHeightPx.toFloat())
                                 },
                                 background = homeFeed.background,
                                 enabled = {
                                     !outerIsLandscape && !insightTileExpanded && homeSystemBarProtectionAlpha(
                                         portraitScrollState.value.toFloat(), insightHeightPx.toFloat(), false) > 0f
                                 },
                             )
                            .then(syncState.pullModifier)
                            .then(
                                if (!outerIsLandscape) {
                                    Modifier.nestedScroll(prayerAutoCollapse).nestedScroll(readingScroll).verticalScroll(
                                        portraitScrollState,
                                        enabled = !insightTileExpanded,
                                    )
                                } else {
                                    Modifier.scrollable(pullGestureScrollState, Orientation.Vertical)
                                },
                            ),
                    ) {
                        // Pull-to-refresh indicator is handled by PullToSyncContainer in the sage background
                        // Home page content with wobble transformation applied to actual content
                        Box(
                            modifier = Modifier
                                .fillMaxSize(),
                        ) {
                            if (isLoading) {
                                // Loading state with Material 3 design
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Loading prayer times...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            } else {
                                // Main content with simple wobble transformations
                                // Use syncState.wobbleIntensity from syncState

                                // Detect orientation for adaptive layout
                                val configuration = LocalConfiguration.current
                                val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                                val fontScale = LocalDensity.current.fontScale
                                // Reserve room for the search chrome, prayer rows, location card and
                                // floating navigation, then give the Insights carousel what remains.
                                // This keeps Location visible at rest instead of relying on a height
                                // tuned for one handset. Larger accessibility text gets extra room too.
                                val portraitInsightMaxHeight = when {
                                    configuration.screenHeightDp < 820 -> 280.dp
                                    configuration.screenHeightDp < 900 -> 304.dp
                                    // The Pixel 9 Pro class has enough vertical room for the carousel
                                    // to absorb the final dashboard slack. At 328dp the location tile
                                    // still stopped about 30dp above the floating navigation; 348dp
                                    // leaves the intended compact 10–12dp visual gap.
                                    else -> 348.dp
                                }
                                // Measured against the real chrome rather than guessed: the prayer rows
                                // gave back 32dp (112 -> 96), the Show All control 8dp, the Prayer times
                                // header 8dp and the location card 6dp, on top of the slack that was
                                // already there while this sat pinned to its 208dp floor. Charge less
                                // than the chrome actually needs and the card slides under the floating
                                // navigation; charge more and dead space collects above it.
                                val portraitInsightRestingHeight = (
                                    configuration.screenHeightDp.dp -
                                        576.dp -
                                        (80f * (fontScale - 1f).coerceAtLeast(0f)).dp
                                    ).coerceIn(208.dp, portraitInsightMaxHeight)
                                // Keep the location tile at the same screen position while the sync strip
                                // is held. The sheet moves down by heldContentInsetTop, while the search
                                // chrome simultaneously gives back only the portion of the status-bar
                                // inset represented by dynamicTopInset. Let the large Insights strip absorb
                                // the remaining displacement so prayer cards keep their complete design,
                                // including the localized Arabic prayer name.
                                val syncTopInsetReclaim = (statusBarInset - dynamicTopInset)
                                    .coerceAtLeast(0.dp)
                                    .coerceAtMost(syncState.heldContentInsetTop)
                                // Compress flexible Insights by the banner displacement that remains
                                // after the search chrome gives back its status-bar inset. This keeps
                                // every control below Insights in normal layout flow.
                                val syncContentCompression = (
                                    syncState.transientContentOffsetY +
                                        syncState.heldContentInsetTop -
                                        syncTopInsetReclaim
                                    ).coerceAtLeast(0.dp)
                                // A persistent sync/prayer strip used to collapse Insights all the way to
                                // 170dp on every phone. On tall portrait displays (Pixel 9 Pro included)
                                // that made the dashboard finish roughly 40dp too early, leaving a large
                                // empty band between Location and the floating navigation. Preserve the
                                // normal 208dp compact strip on tall screens at rest; genuinely short phones
                                // always have the smaller escape hatch.
                                //
                                // While the sync strip is revealed, the floor relaxes smoothly toward the
                                // compact height. On tall screens the resting strip often already sits AT
                                // the 208dp floor, so without this relaxation it cannot compress at all —
                                // the banner's held inset then pushed the fixed dashboard (location card
                                // included) under the floating navigation pill.
                                val portraitInsightMinHeight =
                                    if (configuration.screenHeightDp >= 900) {
                                        208.dp - (38.dp * syncState.wobbleIntensity)
                                    } else {
                                        170.dp
                                    }
                                val portraitInsightHeight = (portraitInsightRestingHeight - syncContentCompression)
                                    .coerceAtLeast(portraitInsightMinHeight)
                                // Once a tile is opened, let its artwork extend
                                // beneath both the floating navigation and the
                                // system gesture area. The reader adds scroll
                                // padding so verses remain reachable above them.
                                val navigationClearance = if (insightTileExpanded || !isLandscape) {
                                    0.dp
                                } else {
                                    navigationBarInset + 64.dp
                                }
                                val windowBottomPx = LocalView.current.rootView.height.toFloat()
                                val viewportDensity = LocalDensity.current
                                val measuredInsightViewport by remember(
                                    viewportDensity, homeViewportBottomInWindowPx, windowBottomPx,
                                    homeViewport.height, navigationClearance, portraitScrollState,
                                ) {
                                    derivedStateOf {
                                        with(viewportDensity) {
                                            if (homeViewportBottomInWindowPx.isFinite() && restingInsightTopInWindowPx.isFinite()) {
                                                availableImmersiveInsightHeightPx(
                                                    viewportBottomInWindowPx = homeViewportBottomInWindowPx,
                                                    windowBottomInWindowPx = windowBottomPx,
                                                    tileTopInWindowPx = restingInsightTopInWindowPx,
                                                    scrollOffsetPx = 0,
                                                    includeSystemBarArea = insightTileExpanded,
                                                ).toDp()
                                            } else {
                                                homeViewport.height.toDp()
                                            }
                                        } - navigationClearance
                                    }
                                }
                                val insightViewport = if (homeViewport.height > 0) measuredInsightViewport else (
                                    configuration.screenHeightDp.dp - dynamicTopInset -
                                        navigationClearance - 156.dp
                                    )
                                val portraitImmersiveInsightHeight by animateDpAsState(
                                    targetValue = com.starception.submission.core.designsystem.component.insightMaximumTileHeight(
                                        // Stay above the bar while opening, then
                                        // claim its space once immersive mode hides it.
                                        viewport = insightViewport,
                                        header = 0.dp,
                                        spacing = if (insightTileImmersive) 0.dp else 16.dp,
                                    ),
                                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                                    label = "immersiveInsightViewportHeight",
                                )


                                if (isLandscape) {
                                    // LANDSCAPE LAYOUT: Side-by-side with swipeable tiles on left, prayer cards on right
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            // Landscape doesn't scroll, so the gesture-nav bar inset must be
                                            // reserved here or the location card / prayer grid sit under it.
                                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                                            .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        // Left column: Swipeable tiles + Location info
                                        Column(
                                            modifier = Modifier
                                                .weight(0.5f)
                                                .fillMaxHeight(),
                                            verticalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            // Swipeable Big Tiles - take most of the height
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth(),
                                            ) {
                                                SwipeableBigTiles(
                                                    homeReadingSurahNumber = homeReadingChoice.number,
                                                    prayerTimes = prayerTimes,
                                                    currentTime = currentTime,
                                                    locationService = locationService,
                                                    getNextPrayer = { PrayerTimeHelpers.getNextPrayer(currentTime, prayerTimes) },
                                                    getCurrentPrayer = { PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes) },
                                                    getPrayerStatus = { prayerName -> PrayerTimeHelpers.getPrayerStatus(prayerName, currentTime, prayerTimes) },
                                                    getPrayerTimeDisplay = { prayerName -> PrayerTimeHelpers.getPrayerTimeDisplay(prayerName, prayerTimes) },
                                                    getTimeUntilNextPrayer = { PrayerTimeHelpers.getTimeUntilNextPrayer(currentTime, prayerTimes) },
                                                    getCurrentDate = { PrayerTimeHelpers.getCurrentDate() },
                                                    getSmartTitle = { SmartContentUtils.getSmartTitle(currentTime) },
                                                    getSmartContent = { SmartContentUtils.getSmartContent(currentTime, prayerTimes) { PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes) } },
                                                    getSmartFooter = { SmartContentUtils.getSmartFooter(PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes), PrayerTimeHelpers.getNextPrayer(currentTime, prayerTimes)) },
                                                    getTimeSinceCurrentPrayer = { SmartContentUtils.formatTimeSinceCurrentPrayer(SmartContentUtils.getMinutesSinceCurrentPrayer(prayerTimes, currentTime) { PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes) }) },
                                                    getPrayerProgress = { SmartContentUtils.getPrayerProgress(prayerTimes, currentTime) },
                                                    getDailyStatsTitle = {
                                                        val (completed, total) = SmartContentUtils.getPrayerProgress(prayerTimes, currentTime)
                                                        SmartContentUtils.getDailyStatsTitle(completed, total)
                                                    },
                                                    getDailyStatsMessage = {
                                                        val (completed, total) = SmartContentUtils.getPrayerProgress(prayerTimes, currentTime)
                                                        SmartContentUtils.getDailyStatsMessage(completed, total)
                                                    },
                                                    getPrayed = { prayedCount },
                                                    prayedPrayers = prayedPrayersToday,
                                                    onTogglePrayer = com.starception.submission.util.PrayerTracker::togglePrayerStatus,
                                                    dailyReadingPlayback = DailyReadingPlaybackState(
                                                        surahIndex = dailyReadingPlayer.currentSurahIndex,
                                                        isPlaying = dailyReadingPlayer.isPlaying,
                                                        isLoading = dailyReadingPlayer.isLoading,
                                                        isDownloading = dailyReadingPlayer.isDownloading,
                                                        downloadProgress = dailyReadingPlayer.downloadProgress,
                                                        error = dailyReadingPlayer.downloadError,
                                                        positionMs = dailyReadingPlayer.currentPosition,
                                                        durationMs = dailyReadingPlayer.duration,
                                                    ),
                                                    onDailyReadingPlayPause = { surahIndex ->
                                                        if (dailyReadingPlayer.currentSurahIndex == surahIndex &&
                                                            (dailyReadingPlayer.isPlaying || dailyReadingPlayer.currentPosition > 0)
                                                        ) {
                                                            dailyReadingPlayer.togglePlayPause()
                                                        } else {
                                                            dailyReadingPlayer.playSurah(surahIndex)
                                                        }
                                                    },
                                                    onDailyReadingRetry = dailyReadingPlayer::retryDownload,
                                                    getCurrentActivity = {
                                                        try {
                                                            com.starception.submission.util.ActivityTracker.getCurrentActivity()
                                                        } catch (e: Exception) {
                                                            "UNKNOWN"
                                                        }
                                                    },
                                                    onCompassClick = {
                                                        Log.d("PrayerTimes", "Compass clicked, showing popup")
                                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        showCompassPopup = true
                                                    },
                                                    timeOffsets = storedOffsets,
                                                    isLandscape = true,
                                                    onSurahClick = onSurahClick,
                                                    onSurahClickWithAyah = onSurahClickWithAyah,
                                                    onFortressDuaClick = onFortressDuaClick,
                                                    onBukhariBookPlayClick = onBukhariBookPlayClick,
                                                    onShamayelBookPlayClick = onShamayelBookPlayClick,
                                                    onBukhariFeelingBlessedClick = onBukhariFeelingBlessedClick,
                                                    onShamayelFeelingBlessedClick = onShamayelFeelingBlessedClick,
                                                    fortressDuasByChapter = contextualDuasByChapter,
                                                    goToMosqueDurationMinutes = { name -> notificationPreferences.getGoToMosqueDurationForPrayer(name) },
                                                    isInteractionBlocked = showCompassPopup || popupDialState != null || showLocationServiceDialog,
                                                    weatherThresholds = prayerWeatherThresholds,
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(8.dp))

                                            LandscapeLocationWeatherTile(
                                                locationString = location,
                                                locationData = prayerTimes?.location,
                                                weatherState = currentHomeWeather,
                                                thresholds = prayerWeatherThresholds,
                                                onLongPress = { showWeatherThresholds = true },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }

                                        // Share available height, but allow scrolling when the measured
                                        // text needs more room than a short landscape viewport provides.
                                        val scheduleDensity = LocalDensity.current
                                        var scheduleViewportHeight by remember { mutableStateOf(0.dp) }
                                        val scheduleHeaderHeight = 44.dp * LocalDensity.current.fontScale
                                        val scheduleRowHeight = ((scheduleViewportHeight - scheduleHeaderHeight - 18.dp) / 3)
                                            .coerceAtLeast(compactPrayerContentHeights.values.maxOrNull() ?: 68.dp)
                                        Column(
                                            modifier = Modifier
                                                .weight(0.5f)
                                                .fillMaxHeight()
                                                .onSizeChanged {
                                                    scheduleViewportHeight = with(scheduleDensity) { it.height.toDp() }
                                                }
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            // Get ordered prayers
                                            val orderedPrayers = remember(currentTime, prayerTimes) {
                                                val result = mutableListOf<String>()
                                                val allPrayersList = prayerTimes?.let { times ->
                                                    listOf(
                                                        "Fajr" to times.fajr,
                                                        "Sunrise" to times.sunrise,
                                                        "Dhuhr" to times.dhuhr,
                                                        "Asr" to times.asr,
                                                        "Maghrib" to times.maghrib,
                                                        "Isha" to times.isha,
                                                    )
                                                } ?: emptyList()
                                                if (allPrayersList.isNotEmpty()) {
                                                    val currentPrayerIndex = allPrayersList.indexOfLast { it.second.isBefore(currentTime) || it.second == currentTime }
                                                    if (currentPrayerIndex != -1) {
                                                        for (i in 0 until 6) {
                                                            val index = (currentPrayerIndex + i) % allPrayersList.size
                                                            result.add(allPrayersList[index].first)
                                                        }
                                                    } else {
                                                        result.addAll(allPrayersList.map { it.first })
                                                    }
                                                }
                                                result
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = scheduleHeaderHeight),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column {
                                                    Text(
                                                        text = "Prayer times",
                                                        style = HomeTypography.section,
                                                        color = MaterialTheme.colorScheme.onBackground,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                    Text(
                                                        text = "Today’s schedule",
                                                        style = HomeTypography.caption,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                PrayerHeaderAction(
                                                    active = prayerTimeEditMode,
                                                    compact = true,
                                                    onClick = {
                                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        if (prayerTimeEditMode) {
                                                            revealedPrayerCard = null
                                                            currentEditingTile = null
                                                        }
                                                        prayerTimeEditMode = !prayerTimeEditMode
                                                    },
                                                )
                                            }

                                            // Prayer cards in a 2-column grid for landscape
                                            for (i in orderedPrayers.indices step 2) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(scheduleRowHeight),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    // First card in row
                                                    InteractivePrayerCard(
                                                        prayerName = orderedPrayers[i],
                                                        currentEditingTile = currentEditingTile,
                                                        onEditingTileChange = { currentEditingTile = it },
                                                        currentOffset = when (orderedPrayers[i]) {
                                                            "Fajr" -> storedOffsets.fajr
                                                            "Sunrise" -> storedOffsets.sunrise
                                                            "Dhuhr" -> storedOffsets.dhuhr
                                                            "Asr" -> storedOffsets.asr
                                                            "Maghrib" -> storedOffsets.maghrib
                                                            "Isha" -> storedOffsets.isha
                                                            else -> 0
                                                        },
                                                        notificationEnabled = when (orderedPrayers[i]) {
                                                            "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                            "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                            "Asr" -> notificationPreferences.asrNotificationEnabled
                                                            "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                            "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                            else -> true
                                                        },
                                                        onNotificationToggle = { enabled ->
                                                            togglePrayerNotificationAndUpdate(orderedPrayers[i], enabled)
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight(),
                                                        onShowPopup = { prayerName -> popupDialState = prayerName },
                                                        suggestion = getSuggestionFor(orderedPrayers[i]),
                                                        onApplySuggestion = applySuggestion,
                                                        isRevealed = revealedPrayerCard == orderedPrayers[i],
                                                        onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[i] else null },
                                                    )

                                                    // Second card in row (if exists)
                                                    if (i + 1 < orderedPrayers.size) {
                                                        InteractivePrayerCard(
                                                            prayerName = orderedPrayers[i + 1],
                                                            currentEditingTile = currentEditingTile,
                                                            onEditingTileChange = { currentEditingTile = it },
                                                            currentOffset = when (orderedPrayers[i + 1]) {
                                                                "Fajr" -> storedOffsets.fajr
                                                                "Sunrise" -> storedOffsets.sunrise
                                                                "Dhuhr" -> storedOffsets.dhuhr
                                                                "Asr" -> storedOffsets.asr
                                                                "Maghrib" -> storedOffsets.maghrib
                                                                "Isha" -> storedOffsets.isha
                                                                else -> 0
                                                            },
                                                            notificationEnabled = when (orderedPrayers[i + 1]) {
                                                                "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                else -> true
                                                            },
                                                            onNotificationToggle = { enabled ->
                                                                togglePrayerNotificationAndUpdate(orderedPrayers[i + 1], enabled)
                                                            },
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight(),
                                                            onShowPopup = { prayerName -> popupDialState = prayerName },
                                                            suggestion = getSuggestionFor(orderedPrayers[i + 1]),
                                                            onApplySuggestion = applySuggestion,
                                                            isRevealed = revealedPrayerCard == orderedPrayers[i + 1],
                                                            onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[i + 1] else null },
                                                        )
                                                    } else {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val feedAccent = MaterialTheme.colorScheme.primaryContainer
                                    val ambientScheme = MaterialTheme.colorScheme
                                    val feedTypography = MaterialTheme.typography
                                    val feedShapes = MaterialTheme.shapes
                                    androidx.compose.material3.MaterialTheme(
                                        colorScheme = if (darkHome || !outerIsLandscape) {
                                            androidx.compose.material3.darkColorScheme(
                                                primary = feedAccent,
                                                background = homeFeed.background,
                                                surface = homeFeed.primarySurface,
                                            )
                                        } else {
                                            ambientScheme.copy(
                                                onBackground = Color(0xFF17221B),
                                                onSurface = Color(0xFF17221B),
                                            )
                                        },
                                        typography = feedTypography,
                                        shapes = feedShapes,
                                    ) {
                                    var feedPageRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }
                                    var readerHasOpened by remember { mutableStateOf(false) }
                                    var morphRequest by remember { mutableStateOf<ArtworkMorphRequest?>(null) }
                                    var morphVisible by remember { mutableStateOf(false) }
                                    var morphReversing by remember { mutableStateOf(false) }
                                    var morphOpened by remember { mutableStateOf(false) }
                                    var morphToken by remember { mutableIntStateOf(0) }
                                    val morphDensity = LocalDensity.current
                                    LaunchedEffect(morphRequest?.token, insightTileExpanded) {
                                        if (morphRequest != null && insightTileExpanded) morphOpened = true
                                        if (morphRequest != null && morphOpened && !insightTileExpanded) {
                                            // Return to the precise feed position before the
                                            // travelling scene lands on its original card.
                                            morphRequest?.let { portraitScrollState.scrollTo(it.sourceScroll) }
                                            morphReversing = true
                                            morphVisible = true
                                        }
                                    }
                                    LaunchedEffect(morphRequest?.token, morphOpened) {
                                        if (morphRequest != null && !morphOpened) {
                                            kotlinx.coroutines.delay(2400)
                                            // A cancelled reader must not leave the rail locked.
                                            if (!morphOpened) {
                                                morphRequest = null
                                                morphVisible = false
                                            }
                                        }
                                    }
                                    LaunchedEffect(insightTileExpanded) {
                                        if (insightTileExpanded) {
                                            readerHasOpened = true
                                        } else if (readerHasOpened) {
                                            // Keep the reader through its close animation,
                                            // then dispose its invisible animations/shaders.
                                            kotlinx.coroutines.delay(480)
                                            feedPageRequest = null
                                            readerHasOpened = false
                                        }
                                    }
                                    LaunchedEffect(feedPageRequest) {
                                        if (feedPageRequest != null) portraitScrollState.animateScrollTo(0)
                                    }
                                    val feedGutter by animateDpAsState(
                                        targetValue = if (insightTileExpanded) 0.dp else 24.dp,
                                        animationSpec = tween(420, easing = FastOutSlowInEasing),
                                        label = "immersiveFeedGutter",
                                    )
                                    val homeCardOutset = feedGutter.coerceAtMost(16.dp)
                                    val feedTopPadding by animateDpAsState(
                                        targetValue = if (insightTileExpanded) 0.dp else 8.dp,
                                        animationSpec = tween(320, easing = FastOutSlowInEasing),
                                        label = "immersiveFeedTopPadding",
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            // Even a short feed paints the full window behind the dock.
                                            .heightIn(min = if (insightTileExpanded) 0.dp else with(LocalDensity.current) {
                                                measuredHomeViewport.height.toDp()
                                            })
                                            .drawBehind {
                                                if (!insightTileExpanded && insightHeightPx > 0) {
                                                    val coverBottom = insightHeightPx.toFloat() + 8.dp.toPx()
                                                    val start = (coverBottom - 150.dp.toPx()).coerceAtLeast(0f)
                                                    val lowerHeight = (size.height - start).coerceAtLeast(0f)
                                                    if (lowerHeight > 0f) {
                                                        drawRect(
                                                            // Start inside the artwork and carry the reflection's
                                                            // ink into the entire feed, with no pale horizontal seam.
                                                            brush = homeReflectionScrim(
                                                                start, start + 450.dp.toPx(), homeFeed.background,
                                                            ),
                                                            topLeft = Offset(0f, start),
                                                            size = androidx.compose.ui.geometry.Size(size.width, lowerHeight),
                                                        )
                                                        drawHomeFeedGlow(homeFeed, coverBottom)
                                                    }
                                                }
                                            }
                                            .padding(horizontal = feedGutter)
                                            .padding(
                                                top = feedTopPadding,
                                                // Match the gap between the location card and the dock.
                                                bottom = if (outerIsLandscape) 0.dp else HomeDockGap + floatingNavigationClearance,
                                            ),
                                        verticalArrangement = Arrangement.Top,
                                    ) {
                                        val dashboardTransition = updateTransition(
                                            targetState = showAllPrayers,
                                            label = "prayerDashboardExpansion",
                                        )
                                        val dashboardDensity = LocalDensity.current
                                        val chromeHeight = with(dashboardDensity) {
                                            val header = if (prayerHeaderHeightPx > 0) prayerHeaderHeightPx.toDp() else 52.dp
                                            val footer = if (homeFooterHeightPx > 0) homeFooterHeightPx.toDp() + 40.dp else 92.dp
                                            header + footer + 12.dp
                                        }
                                        val remainingHeight = with(dashboardDensity) {
                                            homeViewport.height.toDp() - navigationClearance -
                                                insightHeightPx.toDp() - chromeHeight
                                        }
                                        val minimumPrayerHeight = maxOf(
                                            88.dp,
                                            prayerContentHeights.values.maxOrNull()
                                                ?: (104f * fontScale.coerceAtLeast(1f)).dp,
                                        )
                                        val rowLayout = resolveHomePrayerRows(
                                            availableHeight = remainingHeight.value,
                                            prayerCount = 6,
                                            showAll = showAllPrayers,
                                            minimumRowHeight = minimumPrayerHeight.value,
                                            readableRowHeight = minimumPrayerHeight.value,
                                            maximumRowHeight = 140f * fontScale.coerceAtLeast(1f),
                                            collapsedRows = 2,
                                            sectionChromeHeight = 0f,
                                            rowSpacing = 0f,
                                        )
                                        val tileHeight = rowLayout.rowHeight.dp
                                        val prayerRowHeight = tileHeight
                                        val secondaryPrayerRowProgress = if (rowLayout.rows >= 2) 1f else 0f
                                        val buttonIconRotation by dashboardTransition.animateFloat(
                                            transitionSpec = {
                                                tween(durationMillis = 680, easing = FastOutSlowInEasing)
                                            },
                                            label = "prayerToggleRotation",
                                        ) { expanded ->
                                            if (expanded) 180f else 0f
                                        }
                                        val preferredHomeReaderHeight =
                                            (configuration.screenHeightDp.dp * 0.69f)
                                                .coerceIn(450.dp, 640.dp)
                                                .coerceAtMost(
                                                    (portraitImmersiveInsightHeight - 104.dp)
                                                        .coerceAtLeast(320.dp),
                                                 )
                                        val homeRestingReaderHeight = if (insightTileExpanded) preferredHomeReaderHeight else {
                                            with(dashboardDensity) {
                                                homeRestingCoverHeight(
                                                    viewport = homeViewport.height.toDp().value,
                                                    preferred = (preferredHomeReaderHeight.value - 48f).coerceAtLeast(320f),
                                                    reflection = if (coverReflectionHeightPx > 0)
                                                        coverReflectionHeightPx.toDp().value else 148f,
                                                    // Reflection already owns 16dp bottom padding;
                                                    // add just 8dp, not another large empty band.
                                                    spacing = feedTopPadding.value + 8f,
                                                ).dp
                                            }
                                        }
                                        // Swipeable Big Tiles
                                        Box(
                                            // requiredWidth overflows the padded feed symmetrically,
                                            // so the resting artwork actually reaches both screen edges.
                                            modifier = Modifier.requiredWidth(configuration.screenWidthDp.dp)
                                                .onGloballyPositioned {
                                                    restingInsightTopInWindowPx = it.positionInWindow().y + portraitScrollState.value
                                                }
                                                .onSizeChanged { insightHeightPx = it.height },
                                        ) {
                                            val readerReveal by animateFloatAsState(
                                                targetValue = if (insightTileExpanded) 1f else 0f,
                                                animationSpec = tween(300),
                                                label = "homeReaderReveal",
                                            )
                                            if (feedPageRequest != null || insightTileExpanded) {
                                            Box(Modifier.graphicsLayer { alpha = readerReveal }) {
                                            SwipeableBigTiles(
                                                immersiveHome = true,
                                                homeReadingSurahNumber = homeReadingChoice.number,
                                                edgeToEdgeArtwork = true,
                                                pageRequest = feedPageRequest,
                                                prayerTimes = prayerTimes,
                                                currentTime = currentTime,
                                                locationService = locationService,
                                                getNextPrayer = { PrayerTimeHelpers.getNextPrayer(currentTime, prayerTimes) },
                                                getCurrentPrayer = { PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes) },
                                                getPrayerStatus = { prayerName -> PrayerTimeHelpers.getPrayerStatus(prayerName, currentTime, prayerTimes) },
                                                getPrayerTimeDisplay = { prayerName -> PrayerTimeHelpers.getPrayerTimeDisplay(prayerName, prayerTimes) },
                                                getTimeUntilNextPrayer = { PrayerTimeHelpers.getTimeUntilNextPrayer(currentTime, prayerTimes) },
                                                getCurrentDate = { PrayerTimeHelpers.getCurrentDate() },
                                                getSmartTitle = { SmartContentUtils.getSmartTitle(currentTime) },
                                                getSmartContent = { SmartContentUtils.getSmartContent(currentTime, prayerTimes) { PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes) } },
                                                getSmartFooter = { SmartContentUtils.getSmartFooter(PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes), PrayerTimeHelpers.getNextPrayer(currentTime, prayerTimes)) },
                                                getTimeSinceCurrentPrayer = { SmartContentUtils.formatTimeSinceCurrentPrayer(SmartContentUtils.getMinutesSinceCurrentPrayer(prayerTimes, currentTime) { PrayerTimeHelpers.getCurrentPrayer(currentTime, prayerTimes) }) },
                                                getPrayerProgress = { SmartContentUtils.getPrayerProgress(prayerTimes, currentTime) },
                                                getDailyStatsTitle = {
                                                    val (completed, total) = SmartContentUtils.getPrayerProgress(prayerTimes, currentTime)
                                                    SmartContentUtils.getDailyStatsTitle(completed, total)
                                                },
                                                getDailyStatsMessage = {
                                                    val (completed, total) = SmartContentUtils.getPrayerProgress(prayerTimes, currentTime)
                                                    SmartContentUtils.getDailyStatsMessage(completed, total)
                                                },
                                                getPrayed = { prayedCount },
                                                prayedPrayers = prayedPrayersToday,
                                                onTogglePrayer = com.starception.submission.util.PrayerTracker::togglePrayerStatus,
                                                dailyReadingPlayback = DailyReadingPlaybackState(
                                                    surahIndex = dailyReadingPlayer.currentSurahIndex,
                                                    isPlaying = dailyReadingPlayer.isPlaying,
                                                    isLoading = dailyReadingPlayer.isLoading,
                                                    isDownloading = dailyReadingPlayer.isDownloading,
                                                    downloadProgress = dailyReadingPlayer.downloadProgress,
                                                    error = dailyReadingPlayer.downloadError,
                                                    positionMs = dailyReadingPlayer.currentPosition,
                                                    durationMs = dailyReadingPlayer.duration,
                                                ),
                                                onDailyReadingPlayPause = { surahIndex ->
                                                    if (dailyReadingPlayer.currentSurahIndex == surahIndex &&
                                                        (dailyReadingPlayer.isPlaying || dailyReadingPlayer.currentPosition > 0)
                                                    ) {
                                                        dailyReadingPlayer.togglePlayPause()
                                                    } else {
                                                        dailyReadingPlayer.playSurah(surahIndex)
                                                    }
                                                },
                                                onDailyReadingRetry = dailyReadingPlayer::retryDownload,
                                                getCurrentActivity = {
                                                    // Get current activity from ActivityTracker
                                                    try {
                                                        com.starception.submission.util.ActivityTracker.getCurrentActivity()
                                                    } catch (e: Exception) {
                                                        "UNKNOWN"
                                                    }
                                                },
                                                onCompassClick = {
                                                    Log.d("PrayerTimes", "Compass clicked, showing popup")
                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    showCompassPopup = true
                                                },
                                                timeOffsets = storedOffsets,
                                                portraitStripHeight = homeRestingReaderHeight,
                                                portraitExpandedStripHeight = portraitImmersiveInsightHeight,
                                                // Expanded prayer mode scrolls naturally; keep Insights at its
                                                // normal size instead of squeezing the carousel to fund row 3.
                                                 compactForExpandedPrayers = false,
                                                  modelKnowledgeCandidate = expandedAiCandidate,
                                                  isModelKnowledgeLoading = expandedAiLoading,
                                                  modelKnowledgeSearchFailed = expandedAiSearchFailed,
                                                  modelKnowledgeProgress = expandedAiProgress,
                                                  onModelKnowledgeClick = openExpandedAiCandidate,
                                                   onModelKnowledgeDownloadComplete = {
                                                      // Retry after a source/model download or
                                                      // an explicit request from the empty state.
                                                      expandedAiCandidate = null
                                                       aiModelDownloadTick++
                                                   },
                                                  onModelKnowledgeNext = { if (!expandedAiLoading) expandedAiNextRequest++ },
                                                onExpandedPageChange = { expandedPage ->
                                                    insightTileExpanded = expandedPage != null
                                                    expandedInsightPage = expandedPage
                                                },
                                                onImmersiveModeChange = { immersive ->
                                                    insightReaderOpen = immersive
                                                },
                                                onReaderChromeHiddenChange = { hidden ->
                                                    insightReaderChromeHidden = hidden
                                                },
                                                collapseExpandedTileRequest = collapseTileRequest,
                                                onSurahClick = onSurahClick,
                                                onSurahClickWithAyah = onSurahClickWithAyah,
                                                onFortressDuaClick = onFortressDuaClick,
                                                onBukhariBookPlayClick = onBukhariBookPlayClick,
                                                onShamayelBookPlayClick = onShamayelBookPlayClick,
                                                onBukhariFeelingBlessedClick = onBukhariFeelingBlessedClick,
                                                onShamayelFeelingBlessedClick = onShamayelFeelingBlessedClick,
                                                fortressDuasByChapter = contextualDuasByChapter,
                                                goToMosqueDurationMinutes = { name -> notificationPreferences.getGoToMosqueDurationForPrayer(name) },
                                                isInteractionBlocked = showCompassPopup || popupDialState != null || showLocationServiceDialog,
                                                weatherThresholds = prayerWeatherThresholds,
                                            )
                                            }
                                            } else {
                                                // The idle cover still needs the reader's height
                                                // in layout flow. Removing its transparent reader
                                                // without this spacer moves the reflection and feed
                                                // over the artwork and disables the scroll fade.
                                                Spacer(Modifier.height(homeRestingReaderHeight))
                                            }
                                            androidx.compose.animation.AnimatedVisibility(
                                                visible = !insightTileExpanded,
                                                enter = fadeIn(tween(360)),
                                                exit = fadeOut(tween(260)),
                                                modifier = Modifier.matchParentSize(),
                                            ) {
                                                val suggestedReading = homeArtworkReading(4, visibleHomePages, homeRoutine)
                                                val suggestionText = homeArtworkTeaching(suggestedReading, homeRoutine)
                                                val prayerReading = homeArtworkReading(0, visibleHomePages, homeRoutine)
                                                val prayerText = homeArtworkTeaching(prayerReading, homeRoutine)
                                                    ?.takeUnless { it == suggestionText }
                                                    ?: "What will help you focus in your next prayer?"
                                                val salahReading = homeArtworkReading(1, visibleHomePages, homeRoutine)
                                                ImmersiveHomeCover(
                                                    catState = catState,
                                                    lake = prayerLake,
                                                    panorama = haramPanorama,
                                                    skyDisc = valleySky.takeUnless { insightTileExpanded },
                                                    skyScrollOffset = { portraitScrollState.value },
                                                    onToggleSky = {
                                                        previewSky = !previewSky
                                                        android.widget.Toast.makeText(
                                                            screenContext,
                                                            when {
                                                                !previewSky -> "Automatic sky restored"
                                                                automaticSky.night -> "Daylight preview"
                                                                else -> "Night preview"
                                                            },
                                                            android.widget.Toast.LENGTH_SHORT,
                                                        ).show()
                                                    },
                                                    valleyTimes = prayerTimes,
                                                    valleyOffsets = storedOffsets,
                                                    selectedPage = coverPage,
                                                    isDarkTheme = darkHome,
                                                    useNightArtwork = prayerArtworkNight,
                                                    currentPrayerName = coverCurrentPrayerName,
                                                    nextPrayerName = coverNextPrayerName,
                                                    nextPrayerCountdown = PrayerTimeHelpers
                                                        .getTimeUntilNextPrayer(currentTime, prayerTimes),
                                                 readingSurahName = coverReading.nameEnglish,
                                                 readingSurahNumber = coverReading.number,
                                                 onSelectionChanged = { coverPage = it },
                                                    onScrollPositionChanged = { coverScrollPosition.floatValue = it },
                                                     skyScene = coverSkyScene,
                                                     qiblaCoordinates = coverLocation?.let { it.latitude to it.longitude },
                                                     skyInformation = HomeCoverSkyInformation(
                                                         nextPrayerName = coverNextPrayerName.takeIf { coverNextPrayer != null },
                                                         nextPrayerClock = coverNextPrayer?.let {
                                                             PrayerTimeHelpers.getPrayerTimeDisplay(it.first, prayerTimes)
                                                         },
                                                         prayerCountdown = coverNextPrayer?.let {
                                                             "$coverNextPrayerName in ${PrayerTimeHelpers.getTimeUntilNextPrayer(currentTime, prayerTimes)}"
                                                         },
                                                         prayerTeaching = prayerText,
                                                         salahTeaching = homeArtworkTeaching(salahReading, homeRoutine) ?: "What intention will you bring to your prayer?",
                                                         readingInsight = coverReadingInsight ?: HomeCoverSkyDetail("Which words stand out to you?"),
                                                         readingSurahName = coverReading.nameEnglish,
                                                         readingResumeAyah = coverResumeAyah,
                                                         readingFurthestAyah = coverReadingProgress?.maxAyahReached,
                                                         readingTotalAyahs = coverReadingProgress?.totalAyahs,
                                                         suggestionTeaching = suggestionText ?: "What are you grateful for today?",
                                                        prayerTime = coverCurrentPrayer?.let {
                                                            "$coverCurrentPrayerName began at ${PrayerTimeHelpers.getPrayerTimeDisplay(it.name, prayerTimes)}"
                                                        },
                                                        nextPrayerTime = coverNextPrayer?.let {
                                                            "$coverNextPrayerName starts at ${PrayerTimeHelpers.getPrayerTimeDisplay(it.first, prayerTimes)}"
                                                        },
                                                        completedPrayers = prayedCount,
                                                        nextUnmarkedPrayer = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
                                                            .firstOrNull { name -> prayedPrayersToday.none { it.equals(name, ignoreCase = true) } }
                                                            ?.let(::getPrayerDisplayName),
                                                        revelationType = coverReading.revelationType,
                                                        surahArabicName = coverReading.nameArabic,
                                                        qiblaBearing = coverQiblaBearing,
                                                        qiblaDistanceKm = coverQiblaDistance,
                                                        suggestionSource = suggestedReading?.let { candidate ->
                                                            (candidate.target as? NowNudgeKnowledgeTarget.Hadith)?.collectionName
                                                                ?: homeReflectionSourceLabel(candidate)
                                                        },
                                                        readingTime = latestExpandedKnowledgeContext.homeReadingTime,
                                                    ),
                                                     onOpen = { page ->
                                                         coverPage = page
                                                         if (page == 2 && coverResumeAyah != null) {
                                                             onSurahClickWithAyah(coverReading.number, coverResumeAyah)
                                                         } else {
                                                             feedPageRequest = page to ((feedPageRequest?.second ?: 0) + 1)
                                                         }
                                                    },
                                                )
                                            }
                                        }

                                        if (!insightTileExpanded) {
                                            val reflectionInsights = (0..4).mapNotNull { page ->
                                                val recommendation = homeFeaturedReading(page, visibleHomePages, homeRoutine)
                                                recommendation?.let { page to it }
                                            }.toMap()
                                            val featuredReading = reflectionInsights[coverPage]?.takeIf {
                                                homeReflectionMatchesReading(coverPage, coverReading.number, it.target)
                                            }
                                            HomeReflectionPrompt(
                                                 focusedPage = coverPage,
                                                 swipePosition = { coverScrollPosition.floatValue },
                                                onDarkCover = !darkHome,
                                                exploreExpanded = exploreExpanded,
                                                onExploreToggle = { exploreExpanded = !exploreExpanded },
                                                generatedInsights = reflectionInsights,
                                                readingSurahNumber = coverReading.number,
                                                 onCoverHeightMeasured = { homeReflectionHeightPx = it },
                                                 modifier = Modifier.onGloballyPositioned { prayerArrowTopInWindowPx = it.positionInWindow().y },
                                                translationLanguage = homeTranslationLanguage,
                                                isScrolling = homeIsScrolling,
                                                modelAvailable = homeModelAvailable,
                                                onSwipePage = { coverPage = it },
                                                exploreContent = {
                                                    PrayerScheduleReveal(
                                                        expanded = exploreExpanded,
                                                        modifier = Modifier.onSizeChanged { prayerScheduleRevealHeightPx = it.height },
                                                        header = {
                                                            Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
                                                                Row(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .onSizeChanged { prayerHeaderHeightPx = it.height }
                                                                        .padding(top = 4.dp, bottom = 4.dp),
                                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    Column(
                                                                        verticalArrangement = Arrangement.spacedBy(1.dp),
                                                                    ) {
                                                                        Text(
                                                                            text = "Prayer times",
                                                                            style = HomeTypography.section,
                                                                            color = MaterialTheme.colorScheme.onBackground,
                                                                            fontWeight = FontWeight.Medium,
                                                                        )
                                                                        Text(
                                                                            text = "Today’s schedule",
                                                                            style = HomeTypography.caption,
                                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                        )
                                                                    }

                                                                    PrayerHeaderAction(
                                                                        active = prayerTimeEditMode,
                                                                        onClick = {
                                                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            if (prayerTimeEditMode) {
                                                                                revealedPrayerCard = null
                                                                                currentEditingTile = null
                                                                                prayerTimeEditMode = false
                                                                            } else {
                                                                                prayerTimeEditMode = true
                                                                            }
                                                                        },
                                                                    )
                                                                }
                                                            }
                                                        },
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.fillMaxWidth()
                                                                .testTag("homeExpandedPrayerSchedule"),
                                                            verticalArrangement = Arrangement.Top,
                                                        ) {
                                                            // Expandable prayer layout - smart default view with expand option
                                                            // The tile height participates in the shared dashboard
                                                            // transition above, keeping every moving element synchronized.

                                                            // Get next 6 prayers in circular chronological order
                                                            // All 6 items (Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha) are included
                                                            // Shows next 4 when collapsed, next 6 when expanded
                                                            val orderedPrayers = remember(currentTime, prayerTimes) {
                                                                val result = mutableListOf<String>()

                                                                // Define all 6 prayers in chronological order
                                                                val allPrayersList = prayerTimes?.let { times ->
                                                                    listOf(
                                                                        "Fajr" to times.fajr,
                                                                        "Sunrise" to times.sunrise,
                                                                        "Dhuhr" to times.dhuhr,
                                                                        "Asr" to times.asr,
                                                                        "Maghrib" to times.maghrib,
                                                                        "Isha" to times.isha,
                                                                    )
                                                                } ?: emptyList()

                                                                if (allPrayersList.isNotEmpty()) {
                                                                    // Find the current prayer (last prayer that has passed)
                                                                    val currentPrayerIndex = allPrayersList
                                                                        .indexOfLast { it.second.isBefore(currentTime) || it.second == currentTime }

                                                                    if (currentPrayerIndex != -1) {
                                                                        // Found current prayer - start from there and show next 6 prayers in circular order
                                                                        for (i in 0 until 6) {
                                                                            val index = (currentPrayerIndex + i) % allPrayersList.size
                                                                            result.add(allPrayersList[index].first)
                                                                        }
                                                                    } else {
                                                                        // No prayer has passed yet (very early morning before Fajr) - start from Fajr
                                                                        result.addAll(allPrayersList.map { it.first })
                                                                    }
                                                                }

                                                                result
                                                            }

                                                            // First row: First 2 prayers from ordered list (most relevant)
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                            ) {
                                                                // First prayer tile
                                                                if (orderedPrayers.isNotEmpty()) {
                                                                    InteractivePrayerCard(
                                                                        prayerName = orderedPrayers[0],
                                                                        currentEditingTile = currentEditingTile,
                                                                        onEditingTileChange = { currentEditingTile = it },
                                                                        currentOffset = when (orderedPrayers[0]) {
                                                                            "Fajr" -> storedOffsets.fajr
                                                                            "Sunrise" -> storedOffsets.sunrise
                                                                            "Dhuhr" -> storedOffsets.dhuhr
                                                                            "Asr" -> storedOffsets.asr
                                                                            "Maghrib" -> storedOffsets.maghrib
                                                                            "Isha" -> storedOffsets.isha
                                                                            else -> 0
                                                                        },
                                                                        notificationEnabled = when (orderedPrayers[0]) {
                                                                            "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                            "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                            "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                            "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                            "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                            else -> true
                                                                        },
                                                                        onNotificationToggle = { enabled ->
                                                                            togglePrayerNotificationAndUpdate(orderedPrayers[0], enabled)
                                                                        },
                                                                        modifier = Modifier
                                                                            .weight(1f)
                                                                            .height(prayerRowHeight),
                                                                        onShowPopup = { prayerName ->
                                                                            android.util.Log.d("PrayerCard", "🚀 onShowPopup called with $prayerName")
                                                                            popupDialState = prayerName
                                                                            android.util.Log.d("PrayerCard", "✅ Set popupDialState to $prayerName")
                                                                        },
                                                                        suggestion = getSuggestionFor(orderedPrayers[0]),
                                                                        onApplySuggestion = applySuggestion,
                                                                        isRevealed = revealedPrayerCard == orderedPrayers[0],
                                                                        onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[0] else null },
                                                                    )
                                                                }

                                                                // Second prayer tile
                                                                if (orderedPrayers.size > 1) {
                                                                    InteractivePrayerCard(
                                                                        prayerName = orderedPrayers[1],
                                                                        currentEditingTile = currentEditingTile,
                                                                        onEditingTileChange = { currentEditingTile = it },
                                                                        currentOffset = when (orderedPrayers[1]) {
                                                                            "Fajr" -> storedOffsets.fajr
                                                                            "Sunrise" -> storedOffsets.sunrise
                                                                            "Dhuhr" -> storedOffsets.dhuhr
                                                                            "Asr" -> storedOffsets.asr
                                                                            "Maghrib" -> storedOffsets.maghrib
                                                                            "Isha" -> storedOffsets.isha
                                                                            else -> 0
                                                                        },
                                                                        notificationEnabled = when (orderedPrayers[1]) {
                                                                            "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                            "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                            "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                            "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                            "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                            else -> true
                                                                        },
                                                                        onNotificationToggle = { enabled ->
                                                                            togglePrayerNotificationAndUpdate(orderedPrayers[1], enabled)
                                                                        },
                                                                        modifier = Modifier
                                                                            .weight(1f)
                                                                            .height(prayerRowHeight),
                                                                        onShowPopup = { prayerName ->
                                                                            android.util.Log.d("PrayerCard", "🚀 onShowPopup called with $prayerName")
                                                                            popupDialState = prayerName
                                                                            android.util.Log.d("PrayerCard", "✅ Set popupDialState to $prayerName")
                                                                        },
                                                                        suggestion = getSuggestionFor(orderedPrayers[1]),
                                                                        onApplySuggestion = applySuggestion,
                                                                        isRevealed = revealedPrayerCard == orderedPrayers[1],
                                                                        onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[1] else null },
                                                                    )
                                                                }
                                                            }

                                                            // Second row: Remaining 2 prayers from ordered list.
                                                            // Collapses with the same expressive curve as the
                                                            // expandable section while an Insight tile is enlarged,
                                                            // handing its height to the carousel above.
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(tileHeight * secondaryPrayerRowProgress)
                                                                    .graphicsLayer {
                                                                        alpha = secondaryPrayerRowProgress
                                                                        clip = true
                                                                    },
                                                            ) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxSize(),
                                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                            ) {
                                                                // Third prayer tile
                                                                if (orderedPrayers.size > 2) {
                                                                    InteractivePrayerCard(
                                                                        prayerName = orderedPrayers[2],
                                                                        currentEditingTile = currentEditingTile,
                                                                        onEditingTileChange = { currentEditingTile = it },
                                                                        currentOffset = when (orderedPrayers[2]) {
                                                                            "Fajr" -> storedOffsets.fajr
                                                                            "Sunrise" -> storedOffsets.sunrise
                                                                            "Dhuhr" -> storedOffsets.dhuhr
                                                                            "Asr" -> storedOffsets.asr
                                                                            "Maghrib" -> storedOffsets.maghrib
                                                                            "Isha" -> storedOffsets.isha
                                                                            else -> 0
                                                                        },
                                                                        notificationEnabled = when (orderedPrayers[2]) {
                                                                            "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                            "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                            "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                            "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                            "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                            else -> true
                                                                        },
                                                                        onNotificationToggle = { enabled ->
                                                                            togglePrayerNotificationAndUpdate(orderedPrayers[2], enabled)
                                                                        },
                                                                        modifier = Modifier
                                                                            .weight(1f)
                                                                            .fillMaxHeight(),
                                                                        onShowPopup = { prayerName ->
                                                                            android.util.Log.d("PrayerCard", "🚀 onShowPopup called with $prayerName")
                                                                            popupDialState = prayerName
                                                                            android.util.Log.d("PrayerCard", "✅ Set popupDialState to $prayerName")
                                                                        },
                                                                        suggestion = getSuggestionFor(orderedPrayers[2]),
                                                                        onApplySuggestion = applySuggestion,
                                                                        isRevealed = revealedPrayerCard == orderedPrayers[2],
                                                                        onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[2] else null },
                                                                    )
                                                                }

                                                                // Fourth prayer tile
                                                                if (orderedPrayers.size > 3) {
                                                                    InteractivePrayerCard(
                                                                        prayerName = orderedPrayers[3],
                                                                        currentEditingTile = currentEditingTile,
                                                                        onEditingTileChange = { currentEditingTile = it },
                                                                        currentOffset = when (orderedPrayers[3]) {
                                                                            "Fajr" -> storedOffsets.fajr
                                                                            "Sunrise" -> storedOffsets.sunrise
                                                                            "Dhuhr" -> storedOffsets.dhuhr
                                                                            "Asr" -> storedOffsets.asr
                                                                            "Maghrib" -> storedOffsets.maghrib
                                                                            "Isha" -> storedOffsets.isha
                                                                            else -> 0
                                                                        },
                                                                        notificationEnabled = when (orderedPrayers[3]) {
                                                                            "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                            "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                            "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                            "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                            "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                            else -> true
                                                                        },
                                                                        onNotificationToggle = { enabled ->
                                                                            togglePrayerNotificationAndUpdate(orderedPrayers[3], enabled)
                                                                        },
                                                                        modifier = Modifier
                                                                            .weight(1f)
                                                                            .fillMaxHeight(),
                                                                        onShowPopup = { prayerName ->
                                                                            android.util.Log.d("PrayerCard", "🚀 onShowPopup called with $prayerName")
                                                                            popupDialState = prayerName
                                                                            android.util.Log.d("PrayerCard", "✅ Set popupDialState to $prayerName")
                                                                        },
                                                                        suggestion = getSuggestionFor(orderedPrayers[3]),
                                                                        onApplySuggestion = applySuggestion,
                                                                        isRevealed = revealedPrayerCard == orderedPrayers[3],
                                                                        onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[3] else null },
                                                                    )
                                                                }
                                                            }
                                                            }

                                                            if (showAllPrayers || rowLayout.rows >= 3) {
                                                                Row(
                                                                    modifier = Modifier.fillMaxWidth(),
                                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                                ) {
                                                                    // Fifth prayer with staggered entrance animation
                                                                    if (orderedPrayers.size > 4) {
                                                                        InteractivePrayerCard(
                                                                            prayerName = orderedPrayers[4],
                                                                            currentEditingTile = currentEditingTile,
                                                                            onEditingTileChange = { currentEditingTile = it },
                                                                            currentOffset = when (orderedPrayers[4]) {
                                                                                "Fajr" -> storedOffsets.fajr
                                                                                "Sunrise" -> storedOffsets.sunrise
                                                                                "Dhuhr" -> storedOffsets.dhuhr
                                                                                "Asr" -> storedOffsets.asr
                                                                                "Maghrib" -> storedOffsets.maghrib
                                                                                "Isha" -> storedOffsets.isha
                                                                                else -> 0
                                                                            },
                                                                            notificationEnabled = when (orderedPrayers[4]) {
                                                                                "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                                "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                                "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                                "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                                "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                                else -> true
                                                                            },
                                                                            onNotificationToggle = { enabled ->
                                                                                togglePrayerNotificationAndUpdate(orderedPrayers[4], enabled)
                                                                            },
                                                                            modifier = Modifier
                                                                                .weight(1f)
                                                                                .height(tileHeight),
                                                                            onShowPopup = { prayerName ->
                                                                                android.util.Log.d("PrayerCard", "🚀 onShowPopup called with $prayerName")
                                                                                popupDialState = prayerName
                                                                                android.util.Log.d("PrayerCard", "✅ Set popupDialState to $prayerName")
                                                                            },
                                                                            suggestion = getSuggestionFor(orderedPrayers[4]),
                                                                            onApplySuggestion = applySuggestion,
                                                                            isRevealed = revealedPrayerCard == orderedPrayers[4],
                                                                            onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[4] else null },
                                                                        )
                                                                    }

                                                                    // Sixth prayer with staggered entrance animation
                                                                    if (orderedPrayers.size > 5) {
                                                                        InteractivePrayerCard(
                                                                            prayerName = orderedPrayers[5],
                                                                            currentEditingTile = currentEditingTile,
                                                                            onEditingTileChange = { currentEditingTile = it },
                                                                            currentOffset = when (orderedPrayers[5]) {
                                                                                "Fajr" -> storedOffsets.fajr
                                                                                "Sunrise" -> storedOffsets.sunrise
                                                                                "Dhuhr" -> storedOffsets.dhuhr
                                                                                "Asr" -> storedOffsets.asr
                                                                                "Maghrib" -> storedOffsets.maghrib
                                                                                "Isha" -> storedOffsets.isha
                                                                                else -> 0
                                                                            },
                                                                            notificationEnabled = when (orderedPrayers[5]) {
                                                                                "Fajr" -> notificationPreferences.fajrNotificationEnabled
                                                                                "Dhuhr" -> notificationPreferences.dhuhrNotificationEnabled
                                                                                "Asr" -> notificationPreferences.asrNotificationEnabled
                                                                                "Maghrib" -> notificationPreferences.maghribNotificationEnabled
                                                                                "Isha" -> notificationPreferences.ishaNotificationEnabled
                                                                                else -> true
                                                                            },
                                                                            onNotificationToggle = { enabled ->
                                                                                togglePrayerNotificationAndUpdate(orderedPrayers[5], enabled)
                                                                            },
                                                                            modifier = Modifier
                                                                                .weight(1f)
                                                                                .height(tileHeight),
                                                                            onShowPopup = { prayerName ->
                                                                                android.util.Log.d("PrayerCard", "🚀 onShowPopup called with $prayerName")
                                                                                popupDialState = prayerName
                                                                                android.util.Log.d("PrayerCard", "✅ Set popupDialState to $prayerName")
                                                                            },
                                                                            suggestion = getSuggestionFor(orderedPrayers[5]),
                                                                            onApplySuggestion = applySuggestion,
                                                                            isRevealed = revealedPrayerCard == orderedPrayers[5],
                                                                            onRevealChange = { revealed -> revealedPrayerCard = if (revealed) orderedPrayers[5] else null },
                                                                        )
                                                                    }
                                                                }
                                                            }

                                                            Box(Modifier.fillMaxWidth().height(40.dp)) {
                                                                    NiaTextButton(
                                                                        onClick = {
                                                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            // One state starts (or reverses) the prayer-row expansion,
                                                                            // dashboard scroll and location morph on the same frame.
                                                                            // While an Insight tile is enlarged, the schedule needs
                                                                            // that tile's space: fold the tile down first so the
                                                                            // expansion is genuinely visible.
                                                                            if (!showAllPrayers && insightTileExpanded) {
                                                                                collapseTileRequest++
                                                                            }
                                                                            showAllPrayers = !showAllPrayers
                                                                        },
                                                                        colors = ButtonDefaults.textButtonColors(
                                                                            contentColor = MaterialTheme.colorScheme.primary,
                                                                        ),
                                                                        // Default 40dp min-height around a 14dp label; the carousel
                                                                        // uses the difference.
                                                                        modifier = Modifier
                                                                            .align(Alignment.TopCenter)
                                                                            .offset(y = 2.dp)
                                                                            .height(32.dp),
                                                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                                                    ) {
                                                                        Icon(
                                                                            imageVector = Icons.Default.ExpandMore,
                                                                            contentDescription = null,
                                                                            modifier = Modifier
                                                                                .size(18.dp)
                                                                                .graphicsLayer {
                                                                                    rotationZ = buttonIconRotation
                                                                                },
                                                                        )
                                                                        Spacer(modifier = Modifier.width(4.dp))
                                                                        Text(
                                                                            text = if (showAllPrayers) "Show Less" else "Show All Prayers",
                                                                            style = MaterialTheme.typography.labelMedium,
                                                                        )
                                                                    }
                                                            }

                                                        }
                                                    }
                                                },
                                            ) {
                                                if (coverPage == 2 && coverResumeAyah != null) {
                                                    onSurahClickWithAyah(coverReading.number, coverResumeAyah)
                                                } else if (coverPage != 2 && featuredReading != null) openExpandedAiCandidate(featuredReading)
                                                else feedPageRequest = coverPage to ((feedPageRequest?.second ?: 0) + 1)
                                            }
                                            Box(
                                                Modifier.fillMaxWidth().onGloballyPositioned {
                                                    restingRecommendationBottom =
                                                        it.positionInWindow().y + it.size.height + portraitScrollState.value
                                                },
                                            ) {
                                                HomeReadingRecommendations(
                                                    day = nudgeDay,
                                                    page = coverPage,
                                                    candidates = visibleHomePages,
                                                    featuredSourceId = featuredReading?.sourceId,
                                                    additionalRecommendations = homePageGeneration.additionalRecommendations[coverPage].orEmpty(),
                                                    readingSurahNumber = coverReading.number,
                                                    translationLanguage = homeTranslationLanguage,
                                                    preparing = homeScrollEngaged && homeRankingAvailable &&
                                                        (preparingReadingPage == coverPage || homeRecommendationKinds(coverPage).any { kind ->
                                                            val slot = homeRecommendationSlot(coverPage, kind)
                                                            homePageGeneration.needsSource(slot) && homePageGeneration.attempts[slot] == null
                                                        }),
                                                    loadingMore = loadingMoreReadingPage == coverPage,
                                                    isScrolling = homeIsScrolling,
                                                    cardOutset = homeCardOutset,
                                                    modelAvailable = homeModelAvailable,
                                                    showModelDownload = homeScrollEngaged && !homeRankingAvailable,
                                                     onModelDownloadComplete = { aiModelDownloadTick++ },
                                                     bookmarkStore = rememberHomeReadingBookmarks(),
                                                     onOpen = openExpandedAiCandidate,
                                                     onReadingExpandedChange = { homeInlineReadingExpanded = it },
                                                )
                                            }
                                            Spacer(Modifier.height(16.dp))
                                            Spacer(Modifier.weight(1f))
                                            // Location and weather remain at the bottom of Home in either prayer state.
                                            BoxWithConstraints(
                                                modifier = Modifier
                                                    .expandHomeCardWidth(homeCardOutset)
                                                    .fillMaxWidth()
                                                    .onSizeChanged { homeFooterHeightPx = it.height },
                                            ) {
                                                val collapseLocation = false
                                                val locationControlHeight = 52.dp
                                                val locationCardWidth = maxWidth
                                                val locationCardHeight = 52.dp
                                                val locationCardOffsetY = 0.dp
                                                val locationCardEndInset = 0.dp
                                                val locationCardCornerRadius = 16.dp
                                                val locationMarkerInset = 14.dp
                                                val locationCardShape = RoundedCornerShape(locationCardCornerRadius)

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(locationControlHeight),
                                                ) {


                                                    val locationTileContent = MaterialTheme.colorScheme.onSurface
                                                    val locationTileSupporting = MaterialTheme.colorScheme.onSurfaceVariant
                                                    Surface(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .offset(x = -locationCardEndInset, y = locationCardOffsetY)
                                                            .width(locationCardWidth)
                                                            .height(locationCardHeight)
                                                            .zIndex(1f)
                                                            .clip(locationCardShape)
                                                            .combinedClickable(
                                                                onClick = { showWeatherThresholds = true },
                                                                onLongClick = {
                                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    showWeatherThresholds = true
                                                                },
                                                            ),
                                                        shape = locationCardShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                        // Follows the prayer tiles: outlined only in dark, where a card
                                                        // needs an edge to separate from the background. In light it was
                                                        // the one outlined card on the screen, and primary at 20% renders
                                                        // a cool blue hairline against these warm surfaces.
                                                        border = if (collapseLocation) {
                                                            BorderStroke(
                                                                1.dp,
                                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                                            )
                                                        } else if (LocalDarkTheme.current) {
                                                            BorderStroke(
                                                                1.dp,
                                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                                            )
                                                        } else {
                                                            null
                                                        },
                                                        shadowElevation = if (collapseLocation) {
                                                            3.dp
                                                        } else if (LocalDarkTheme.current) {
                                                            0.dp
                                                        } else {
                                                            1.dp
                                                        },
                                                    ) {
                                                        Box(modifier = Modifier.fillMaxSize()) {
                                                            Image(
                                                                painter = painterResource(R.drawable.ic_flaticon_location_marker),
                                                                contentDescription = "Prayer location",
                                                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                                                                modifier = Modifier
                                                                    .align(Alignment.CenterStart)
                                                                    .offset(x = locationMarkerInset)
                                                                    .size(22.dp)
                                                                    .zIndex(1f),
                                                            )

                                                            androidx.compose.animation.AnimatedVisibility(
                                                                visible = !collapseLocation,
                                                                enter = fadeIn(
                                                                    animationSpec = tween(durationMillis = 220, delayMillis = 150),
                                                                ),
                                                                exit = fadeOut(
                                                                    animationSpec = tween(durationMillis = 180),
                                                                ),
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier
                                                                        .fillMaxSize()
                                                                        .padding(start = 46.dp, end = 14.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                ) {
                                                                    val locationData = prayerTimes?.location
                                                                    val locationLabel = prayerLocationLabel(locationData) {
                                                                        getLocationWithCountryCode(location, locationData)
                                                                    }
                                                                    val locationTitle = locationLabel.title
                                                                    val locationDetail = locationLabel.detail

                                                                    // Check if location text contains Arabic (Unicode range 0600-06FF)
                                                                    val containsArabic = (locationTitle + locationDetail)
                                                                        .any { it in '\u0600'..'\u06FF' }

                                                                    // Get selected Arabic font if location contains Arabic
                                                                    val context = androidx.compose.ui.platform.LocalContext.current
                                                                    val arabicFontFamily = if (containsArabic) {
                                                                        val selectedFont = com.starception.submission.core.designsystem.theme.rememberArabicFontSelection(context).value
                                                                        QuranFonts.familyFor(selectedFont)
                                                                    } else {
                                                                        null
                                                                    }

                                                                    val currentWeatherState = currentHomeWeather

                                                                    val supportingLocation = locationDetail

                                                                    // Name and chevron claim the row's spare width as a group. The
                                                                    // continuously animated marker occupies the 32dp reserved by
                                                                    // the outer row's start padding.
                                                                    Row(
                                                                        modifier = Modifier.weight(1f),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                    ) {
                                                                        Column(
                                                                            modifier = Modifier.weight(1f, fill = false),
                                                                            verticalArrangement = Arrangement.Center,
                                                                        ) {
                                                                            Text(
                                                                                text = locationTitle,
                                                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                                                    fontFamily = arabicFontFamily
                                                                                        ?: MaterialTheme.typography.bodyLarge.fontFamily,
                                                                                    fontWeight = FontWeight.SemiBold,
                                                                                    fontSize = 15.sp,
                                                                                    lineHeight = 18.sp,
                                                                                ),
                                                                                color = locationTileContent,
                                                                                maxLines = 1,
                                                                                overflow = TextOverflow.Ellipsis,
                                                                            )

                                                                            if (supportingLocation.isNotBlank()) {
                                                                                Text(
                                                                                    text = supportingLocation,
                                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                                        fontSize = 11.sp,
                                                                                        lineHeight = 14.sp,
                                                                                        letterSpacing = 0.sp,
                                                                                    ),
                                                                                    color = locationTileSupporting,
                                                                                    maxLines = 1,
                                                                                    overflow = TextOverflow.Ellipsis,
                                                                                )
                                                                            }
                                                                        }

                                                                        // Sits directly against the location text: the column above
                                                                        // uses fill = false, so it reports only the width it needs and
                                                                        // this lands right after it rather than at the row's far edge.
                                                                        Icon(
                                                                            imageVector = Icons.Default.ChevronRight,
                                                                            contentDescription = "Weather details",
                                                                            tint = locationTileSupporting.copy(alpha = 0.7f),
                                                                            modifier = Modifier
                                                                                .padding(start = 2.dp)
                                                                                .size(16.dp),
                                                                        )
                                                                    }

                                                                    when (val weatherState = currentWeatherState) {
                                                                        CurrentWeatherLoadState.Loading -> {
                                                                            PortraitWeatherLoadingPlaceholder()
                                                                        }
                                                                        is CurrentWeatherLoadState.Available -> {
                                                                            val weather = weatherState.weather
                                                                            val conditionLabel = weatherConditionLabel(weather)
                                                                            val temperatureLevel = temperatureThresholdLevel(
                                                                                value = weather.temperatureCelsius,
                                                                                threshold = prayerWeatherThresholds.temperatureCelsius,
                                                                            )
                                                                            val humidityLevel = humidityThresholdLevel(
                                                                                value = weather.relativeHumidity,
                                                                                threshold = prayerWeatherThresholds.humidity,
                                                                            )
                                                                            val rainLevel = rainThresholdLevel(
                                                                                value = weather.precipitationProbability,
                                                                                threshold = prayerWeatherThresholds.rainProbability,
                                                                            )
                                                                            val precipitationLabel = if (weather.precipitationProbability == 0) {
                                                                                "No rain"
                                                                            } else {
                                                                                "${weather.precipitationProbability}% rain"
                                                                            }

                                                                            Spacer(modifier = Modifier.width(12.dp))

                                                                            // Rule separating location identity from conditions, as
                                                                            // in the dashboard reference.
                                                                            Box(
                                                                                modifier = Modifier
                                                                                    .width(1.dp)
                                                                                    .height(32.dp)
                                                                                    .background(
                                                                                        brush = Brush.verticalGradient(
                                                                                            0f to Color.Transparent,
                                                                                            0.2f to MaterialTheme.colorScheme.primary.copy(
                                                                                                alpha = 0.06f,
                                                                                            ),
                                                                                            0.5f to MaterialTheme.colorScheme.primary.copy(
                                                                                                alpha = 0.30f,
                                                                                            ),
                                                                                            0.8f to MaterialTheme.colorScheme.primary.copy(
                                                                                                alpha = 0.06f,
                                                                                            ),
                                                                                            1f to Color.Transparent,
                                                                                        ),
                                                                                        shape = RoundedCornerShape(50),
                                                                                    ),
                                                                            )

                                                                            Spacer(modifier = Modifier.width(12.dp))

                                                                            Row(
                                                                                verticalAlignment = Alignment.CenterVertically,
                                                                                horizontalArrangement = Arrangement.spacedBy(
                                                                                    space = 5.dp,
                                                                                    alignment = Alignment.End,
                                                                                ),
                                                                            ) {
                                                                                // Monochrome takes the palette tint fully, so it reads
                                                                                // at this size against a pale card the way the location
                                                                                // pin beside it does. Fill and Flat are both light
                                                                                // artwork and washed out here, which is what the tinted
                                                                                // disc was previously compensating for.
                                                                                if (temperatureLevel == WeatherThresholdLevel.Normal) {
                                                                                    AnimatedCurrentWeatherIcon(
                                                                                        weather = weather,
                                                                                        styleOverride = MeteoconStyle.Monochrome,
                                                                                        modifier = Modifier.size(32.dp),
                                                                                    )
                                                                                } else {
                                                                                    AnimatedPrayerWeatherIcon(
                                                                                        visual = PrayerWeatherVisual.Heat,
                                                                                        level = temperatureLevel,
                                                                                        modifier = Modifier.size(32.dp),
                                                                                    )
                                                                                }
                                                                                Column(
                                                                                    // Keep the three lines on a shared leading edge
                                                                                    // so the icon and copy read as one compact unit.
                                                                                    // The parent row anchors that unit to the card's
                                                                                    // 14dp end inset.
                                                                                    horizontalAlignment = Alignment.Start,
                                                                                    verticalArrangement = Arrangement.Center,
                                                                                ) {
                                                                                    // Keep these stacked. Setting temperature and
                                                                                    // condition on one line widened this block to
                                                                                    // ~135dp, and because it is unweighted it claims
                                                                                    // that width first — which truncated the location
                                                                                    // name to "Al Safo...". Stacked, the widest line
                                                                                    // is ~68dp and the location keeps its room.
                                                                                    Text(
                                                                                        // The weather repository currently requests
                                                                                        // Celsius explicitly, so always expose the unit
                                                                                        // instead of leaving a bare degree ambiguous.
                                                                                        text = "${weather.temperatureCelsius.roundToInt()}°C",
                                                                                        style = MaterialTheme.typography.bodyLarge.copy(
                                                                                            fontWeight = FontWeight.SemiBold,
                                                                                            fontSize = 15.sp,
                                                                                            lineHeight = 18.sp,
                                                                                            platformStyle = PlatformTextStyle(
                                                                                                includeFontPadding = false,
                                                                                            ),
                                                                                        ),
                                                                                        color = locationTileContent,
                                                                                        maxLines = 1,
                                                                                    )
                                                                                    Text(
                                                                                        text = conditionLabel,
                                                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                                                            fontSize = 10.5.sp,
                                                                                            lineHeight = 13.sp,
                                                                                            letterSpacing = 0.sp,
                                                                                            platformStyle = PlatformTextStyle(
                                                                                                includeFontPadding = false,
                                                                                            ),
                                                                                        ),
                                                                                        color = locationTileContent,
                                                                                        maxLines = 1,
                                                                                        overflow = TextOverflow.Ellipsis,
                                                                                    )
                                                                                    val feelsLike = weather.apparentTemperatureCelsius
                                                                                    val defaultSupportingText = if (feelsLike != null) {
                                                                                        "Feels like ${feelsLike.roundToInt()}°C"
                                                                                    } else {
                                                                                        "${weather.relativeHumidity}% · $precipitationLabel"
                                                                                    }
                                                                                    val thresholdSupportingText = when {
                                                                                        rainLevel != WeatherThresholdLevel.Normal ->
                                                                                            "Rain ${weather.precipitationProbability}%"
                                                                                        humidityLevel != WeatherThresholdLevel.Normal ->
                                                                                            "Humidity ${weather.relativeHumidity}%"
                                                                                        else -> null
                                                                                    }
                                                                                    var showThresholdText by remember(thresholdSupportingText) {
                                                                                        mutableStateOf(false)
                                                                                    }
                                                                                    LaunchedEffect(thresholdSupportingText) {
                                                                                        showThresholdText = false
                                                                                        if (thresholdSupportingText != null) {
                                                                                            while (true) {
                                                                                                delay(4_500L)
                                                                                                showThresholdText = true
                                                                                                delay(3_500L)
                                                                                                showThresholdText = false
                                                                                            }
                                                                                        }
                                                                                    }
                                                                                    // Measure both possible labels up front. This gives the
                                                                                    // animated layer one stable slot instead of letting
                                                                                    // AnimatedContent resize the weather column on every swap.
                                                                                    Box(
                                                                                        modifier = Modifier.height(14.dp),
                                                                                        contentAlignment = Alignment.CenterStart,
                                                                                    ) {
                                                                                        listOfNotNull(
                                                                                            defaultSupportingText,
                                                                                            thresholdSupportingText,
                                                                                        ).forEach { measuredText ->
                                                                                            Text(
                                                                                                text = measuredText,
                                                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                                                    fontSize = 10.5.sp,
                                                                                                    lineHeight = 13.sp,
                                                                                                    letterSpacing = 0.sp,
                                                                                                    platformStyle = PlatformTextStyle(
                                                                                                        includeFontPadding = false,
                                                                                                    ),
                                                                                                ),
                                                                                                maxLines = 1,
                                                                                                modifier = Modifier
                                                                                                    .alpha(0f)
                                                                                                    .clearAndSetSemantics { },
                                                                                            )
                                                                                        }

                                                                                        AnimatedContent(
                                                                                            targetState = thresholdSupportingText
                                                                                                ?.takeIf { showThresholdText }
                                                                                                ?: defaultSupportingText,
                                                                                            contentAlignment = Alignment.CenterStart,
                                                                                            transitionSpec = {
                                                                                                // Match the prayer-tile bell/weather morph:
                                                                                                // fade through with a restrained scale, without
                                                                                                // vertical travel that looks like a height change.
                                                                                                (
                                                                                                    fadeIn(tween(220)) + scaleIn(
                                                                                                        initialScale = 0.72f,
                                                                                                        animationSpec = tween(
                                                                                                            260,
                                                                                                            easing = FastOutSlowInEasing,
                                                                                                        ),
                                                                                                    )
                                                                                                    ) togetherWith
                                                                                                    (
                                                                                                        fadeOut(tween(150)) + scaleOut(
                                                                                                            targetScale = 0.78f,
                                                                                                            animationSpec = tween(190),
                                                                                                        )
                                                                                                        )
                                                                                            },
                                                                                            modifier = Modifier.matchParentSize(),
                                                                                            label = "locationWeatherSupportingText",
                                                                                        ) { supportingText ->
                                                                                            Text(
                                                                                                text = supportingText,
                                                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                                                    fontSize = 10.5.sp,
                                                                                                    lineHeight = 13.sp,
                                                                                                    letterSpacing = 0.sp,
                                                                                                    platformStyle = PlatformTextStyle(
                                                                                                        includeFontPadding = false,
                                                                                                    ),
                                                                                                ),
                                                                                                color = locationTileSupporting,
                                                                                                maxLines = 1,
                                                                                                overflow = TextOverflow.Ellipsis,
                                                                                            )
                                                                                        }
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                        CurrentWeatherLoadState.Unavailable -> Unit
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (outerIsLandscape) {
                                                Spacer(Modifier.height(navigationBarInset + 8.dp))
                                            }
                                        }


                                    }
                                    morphRequest?.takeIf { morphVisible }?.let { request ->
                                        ArtworkMorphOverlay(request, morphReversing) {
                                            if (morphRequest?.token == request.token) {
                                                morphVisible = false
                                                if (morphReversing) {
                                                    morphRequest = null
                                                    morphReversing = false
                                                    morphOpened = false
                                                }
                                            }
                                        }
                                    }
                                    }
                                } // End of portrait layout else block
                            }
                        }

                        // MATERIAL 3 EXPRESSIVE LOCATION SERVICE DIALOG
                        AnimatedVisibility(
                            visible = showLocationServiceDialog,
                            enter = fadeIn(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + scaleIn(
                                initialScale = 0.9f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ),
                            exit = fadeOut(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessHigh,
                                ),
                            ) + scaleOut(
                                targetScale = 0.95f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessHigh,
                                ),
                            ),
                        ) {
                            AlertDialog(
                                onDismissRequest = { showLocationServiceDialog = false },
                                title = {
                                    Text(
                                        text = "Enable Location Services?",
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                },
                                text = {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Prayer Times needs location access to calculate accurate prayer times for your area.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 20.sp,
                                        )

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.LocationOn,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Text(
                                                text = "Your location will be used to determine prayer times",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                },
                                confirmButton = {
                                    NiaTextButton(
                                        onClick = {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            showLocationServiceDialog = false
                                            // Open device location settings
                                            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                            screenContext.startActivity(intent)
                                        },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    ) {
                                        Text(
                                            text = "ENABLE",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }
                                },
                                dismissButton = {
                                    NiaTextButton(
                                        onClick = {
                                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showLocationServiceDialog = false
                                            // Continue with cached/default location
                                        },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    ) {
                                        Text(
                                            text = "NOT NOW",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Medium,
                                            ),
                                        )
                                    }
                                },
                                containerColor = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(28.dp),
                            )
                        }

                        // MATERIAL 3 EXPRESSIVE COMPASS POPUP - Enhanced entrance with slide and scale
                        AnimatedVisibility(
                            visible = showCompassPopup,
                            enter = slideInVertically(
                                initialOffsetY = { fullHeight -> fullHeight / 3 },
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + fadeIn(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ) + scaleIn(
                                initialScale = 0.85f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            ),
                            exit = slideOutVertically(
                                targetOffsetY = { fullHeight -> fullHeight / 4 },
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessHigh,
                                ),
                            ) + fadeOut(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessHigh,
                                ),
                            ) + scaleOut(
                                targetScale = 0.9f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessHigh,
                                ),
                            ),
                        ) {
                            Log.d("PrayerTimes", "showCompassPopup is true, rendering CompassPopupScreen")
                            CompassPopupScreen(
                                progress = prayerTimes?.let { times ->
                                    PrayerTimeHelpers.getNextPrayer(currentTime, times)?.let { nextPrayer ->
                                        // Calculate progress based on current time and next prayer time
                                        val now = currentTime.toSecondOfDay().toFloat()
                                        val nextPrayerTime = nextPrayer.second.toSecondOfDay().toFloat()
                                        if (nextPrayerTime > now) {
                                            val totalDaySeconds = 24 * 60 * 60f
                                            val timeUntilNext = nextPrayerTime - now
                                            1f - (timeUntilNext / totalDaySeconds).coerceIn(0f, 1f)
                                        } else {
                                            0.7f
                                        }
                                    } ?: 0.7f
                                } ?: 0.7f,
                                locationService = locationService,
                                onDismiss = {
                                    Log.d("PrayerTimes", "onDismiss called, hiding compass popup")
                                    showCompassPopup = false
                                },
                                userLatitude = prayerTimes?.location?.latitude ?: 0.0,
                                userLongitude = prayerTimes?.location?.longitude ?: 0.0,
                                showGlobe = true,
                            )
                        }
                    } // Close Column inside AppTopSearchBar content lambda
                } // Close AppTopSearchBar scaffold (content lambda)
                } // Full-viewport artwork behind the portrait home and search chrome
            } // Close PullToSyncContainer lambda
        } // Close Box with layerBackdrop

        // INTERACTIVE PRAYER DIAL POPUP - Control Center overlay (OUTSIDE PullToSyncContainer, inside Box)
        // Debug logging for popup state
        LaunchedEffect(popupDialState) {
            android.util.Log.w("PrayerDialPopup", "🎯 popupDialState changed to: $popupDialState")
            android.util.Log.w("PrayerDialPopup", "   Visible = ${popupDialState != null}")
        }

        // Control Center overlay - renders on top of PullToSyncContainer content
        if (popupDialState != null) {
            val safePrayerName = popupDialState ?: "Dhuhr"
            Log.d("PrayerTimes", "Control Center active for $safePrayerName")

            val prayerTimeDisplay = when (safePrayerName) {
                "Fajr" -> prayerTimes?.fajr ?: LocalTime.of(5, 23)
                "Sunrise" -> prayerTimes?.sunrise ?: LocalTime.of(6, 42)
                "Dhuhr" -> prayerTimes?.dhuhr ?: LocalTime.of(12, 0)
                "Asr" -> prayerTimes?.asr ?: LocalTime.of(15, 46)
                "Maghrib" -> prayerTimes?.maghrib ?: LocalTime.of(18, 25)
                "Isha" -> prayerTimes?.isha ?: LocalTime.of(19, 55)
                else -> LocalTime.of(12, 0)
            }
            val formattedTime = prayerTimeDisplay.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))

            // Get current offset for this prayer
            val currentPrayerOffset = when (safePrayerName) {
                "Fajr" -> storedOffsets.fajr
                "Sunrise" -> storedOffsets.sunrise
                "Dhuhr" -> storedOffsets.dhuhr
                "Asr" -> storedOffsets.asr
                "Maghrib" -> storedOffsets.maghrib
                "Isha" -> storedOffsets.isha
                else -> 0
            }

            // Control Center overlay - directly in composition, on top of all content
            com.starception.submission.feature.prayertimes.components.ControlCenterPrayerPopup(
                prayerName = safePrayerName,
                prayerTime = formattedTime,
                originalTime = prayerTimeDisplay,
                currentOffset = currentPrayerOffset,
                onDismiss = { popupDialState = null },
                onSaveAdjustment = { prayerName, adjustment ->
                    Log.d("PrayerTimes", "🎯 Control Center SAVE: $prayerName offset = $adjustment minutes")
                    // Save adjustment via repository
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            repository.updateSinglePrayerOffset(prayerName, adjustment)
                            Log.i("PrayerTimes", "✅ Saved $prayerName offset: $adjustment minutes")

                            // Wait for preferences to be written
                            delay(100)

                            // Update notifications
                            try {
                                val appContext = screenContext.applicationContext
                                val serviceManager = dagger.hilt.android.EntryPointAccessors.fromApplication(
                                    appContext,
                                    com.starception.submission.prayer.service.PrayerNotificationServiceManagerEntryPoint::class.java,
                                ).prayerNotificationServiceManager()
                                serviceManager.updatePrayerNotifications()
                                Log.i("PrayerTimes", "🔔 Notifications updated for $prayerName")
                            } catch (e: Exception) {
                                Log.e("PrayerTimes", "❌ Failed to update notifications", e)
                            }

                            // Close popup on main thread
                            withContext(Dispatchers.Main) {
                                popupDialState = null
                            }
                        } catch (e: Exception) {
                            Log.e("PrayerTimes", "❌ Failed to save $prayerName offset", e)
                            withContext(Dispatchers.Main) {
                                popupDialState = null
                            }
                        }
                    }
                },
                backdrop = controlCenterBackdrop,
                modifier = Modifier.fillMaxSize(),
            )
        } // Close if (popupDialState != null)

    } // Close outer Box
}

internal fun combineLaunchGreetingWithKnowledge(
    greeting: com.starception.submission.core.model.deenly.DeenlyNudge,
    knowledge: com.starception.submission.core.model.deenly.DeenlyNudge,
    includeGreeting: Boolean,
): com.starception.submission.core.model.deenly.DeenlyNudge = if (includeGreeting) {
    knowledge.copy(label = greeting.label)
} else {
    knowledge
}

@Composable
private fun PrayerHeaderAction(
    active: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "prayerActionContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = tween(durationMillis = 220),
        label = "prayerActionContent",
    )
    val iconColor = MaterialTheme.colorScheme.onPrimary
    val actionWidth by animateDpAsState(
        targetValue = when {
            compact && active -> 82.dp
            compact -> 126.dp
            active -> 96.dp
            else -> 148.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "prayerActionWidth",
    )

    Surface(
        modifier = Modifier
            .width(actionWidth)
            .height(if (compact) 36.dp else 44.dp)
            .appGuideAnchor(GuideSection.PRAYER_SCHEDULE.takeUnless { active }),
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (active) 0.dp else 1.dp,
    ) {
        AnimatedContent(
            targetState = active,
            transitionSpec = {
                // Same fade+scale morph as the bell <-> weather alert and the
                // speaker/badge swaps, so every tune-schedule control moves alike.
                (
                    fadeIn(tween(220)) +
                        scaleIn(
                            initialScale = 0.72f,
                            animationSpec = tween(260, easing = FastOutSlowInEasing),
                        )
                    ) togetherWith (
                    fadeOut(tween(150)) +
                        scaleOut(
                            targetScale = 0.78f,
                            animationSpec = tween(190),
                        )
                    )
            },
            contentAlignment = Alignment.Center,
            label = "prayerActionState",
        ) { isActive ->
            val stateIcon = if (isActive) Icons.Filled.Check else Icons.Outlined.Tune
            val stateLabel = if (isActive) "Done" else "Tune schedule"
            val iconContainerColor = if (isActive) {
                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.primary
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 5.dp else 6.dp, vertical = if (compact) 5.dp else 6.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 26.dp else 32.dp)
                        .clip(CircleShape)
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = stateIcon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(if (compact) 15.dp else 17.dp),
                    )
                }
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun weatherConditionLabel(weather: CurrentWeather): String = when (weather.weatherCode) {
    0 -> if (weather.isDay) "Clear sky" else "Clear night"
    1 -> "Mostly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Foggy"
    in 51..57 -> "Drizzle"
    in 61..67 -> "Rain"
    in 71..77 -> "Snow"
    in 80..82 -> "Rain showers"
    85, 86 -> "Snow showers"
    in 95..99 -> "Thunderstorms"
    else -> "Cloudy"
}

@Composable
private fun weatherPlaceholderBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "weatherPlaceholder")
    val shimmerOffset by transition.animateFloat(
        initialValue = -180f,
        targetValue = 520f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "weatherPlaceholderOffset",
    )
    val placeholder = MaterialTheme.colorScheme.onSurfaceVariant
    return Brush.linearGradient(
        colors = listOf(
            placeholder.copy(alpha = 0.08f),
            placeholder.copy(alpha = 0.20f),
            placeholder.copy(alpha = 0.08f),
        ),
        start = Offset(shimmerOffset - 110f, 0f),
        end = Offset(shimmerOffset, 48f),
    )
}

@Composable
private fun WeatherPlaceholderBlock(
    modifier: Modifier,
    brush: Brush,
    cornerRadius: androidx.compose.ui.unit.Dp = 50.dp,
) {
    Box(
        modifier = modifier.background(
            brush = brush,
            shape = RoundedCornerShape(cornerRadius),
        ),
    )
}

@Composable
private fun PortraitWeatherLoadingPlaceholder() {
    val brush = weatherPlaceholderBrush()
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.width(6.dp))
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                WeatherPlaceholderBlock(Modifier.size(width = 52.dp, height = 8.dp), brush)
                WeatherPlaceholderBlock(Modifier.size(19.dp), brush)
                WeatherPlaceholderBlock(Modifier.size(width = 27.dp, height = 14.dp), brush)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                WeatherPlaceholderBlock(Modifier.size(16.dp), brush)
                WeatherPlaceholderBlock(Modifier.size(width = 22.dp, height = 7.dp), brush)
                Spacer(modifier = Modifier.width(2.dp))
                WeatherPlaceholderBlock(Modifier.size(16.dp), brush)
                WeatherPlaceholderBlock(Modifier.size(width = 36.dp, height = 7.dp), brush)
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        WeatherPlaceholderBlock(
            modifier = Modifier.size(width = 7.dp, height = 14.dp),
            brush = brush,
            cornerRadius = 4.dp,
        )
    }
}

@Composable
private fun LandscapeWeatherLineLoadingPlaceholder() {
    val brush = weatherPlaceholderBrush()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        WeatherPlaceholderBlock(Modifier.size(width = 48.dp, height = 7.dp), brush)
        WeatherPlaceholderBlock(Modifier.size(15.dp), brush)
        WeatherPlaceholderBlock(Modifier.size(width = 21.dp, height = 7.dp), brush)
        WeatherPlaceholderBlock(Modifier.size(15.dp), brush)
        WeatherPlaceholderBlock(Modifier.size(width = 34.dp, height = 7.dp), brush)
    }
}

@Composable
private fun LandscapeTemperatureLoadingPlaceholder() {
    val brush = weatherPlaceholderBrush()
    Row(
        modifier = Modifier.height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        WeatherPlaceholderBlock(Modifier.size(width = 25.dp, height = 15.dp), brush)
        WeatherPlaceholderBlock(Modifier.size(22.dp), brush)
    }
}

@Composable
private fun LandscapeLocationWeatherTile(
    locationString: String,
    locationData: com.starception.submission.prayer.model.Location?,
    weatherState: CurrentWeatherLoadState,
    thresholds: PrayerWeatherThresholds,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = MaterialTheme.colorScheme.onSurface
    val supportingColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val markerPainter = remember(context) {
        BitmapPainter(
            image = ImageBitmap.imageResource(
                res = context.resources,
                id = R.drawable.ic_flaticon_location_marker,
            ),
            filterQuality = FilterQuality.High,
        )
    }

    val area = locationData?.area?.trim().takeUnless { it.isNullOrBlank() }
        ?: locationData?.subLocality?.trim().takeUnless { it.isNullOrBlank() }
    val city = locationData?.city?.trim().orEmpty()
    val placeLine = listOfNotNull(
        area,
        city.takeIf { it.isNotBlank() && !it.equals(area, ignoreCase = true) },
    ).joinToString(" · ").ifBlank {
        getLocationWithCountryCode(locationString, locationData)
    }
    val fallbackDetail = locationData?.countryCode?.trim()?.uppercase()
        ?.takeIf { it.length in 2..3 }
        ?: locationData?.country?.trim().orEmpty()

    Surface(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = {},
                onLongClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
            ),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, primary.copy(alpha = 0.20f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = markerPainter,
                contentDescription = "Prayer location",
                colorFilter = ColorFilter.tint(primary),
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = placeLine,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                when (val state = weatherState) {
                    CurrentWeatherLoadState.Loading -> {
                        LandscapeWeatherLineLoadingPlaceholder()
                    }
                    is CurrentWeatherLoadState.Available -> {
                        val current = state.weather
                        val conditionLabel = weatherConditionLabel(current)
                        val humidityLevel = humidityThresholdLevel(
                            value = current.relativeHumidity,
                            threshold = thresholds.humidity,
                        )
                        val rainLevel = rainThresholdLevel(
                            value = current.precipitationProbability,
                            threshold = thresholds.rainProbability,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "$conditionLabel ·",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    letterSpacing = 0.sp,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                                color = supportingColor,
                                maxLines = 1,
                            )
                            AnimatedPrayerWeatherIcon(
                                visual = PrayerWeatherVisual.Humidity,
                                level = humidityLevel,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "${current.relativeHumidity}% ·",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    letterSpacing = 0.sp,
                                ),
                                color = supportingColor,
                                maxLines = 1,
                            )
                            AnimatedPrayerWeatherIcon(
                                visual = PrayerWeatherVisual.Rain,
                                level = rainLevel,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = if (current.precipitationProbability == 0) {
                                    "No rain"
                                } else {
                                    "${current.precipitationProbability}% rain"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    letterSpacing = 0.sp,
                                ),
                                color = supportingColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    CurrentWeatherLoadState.Unavailable -> Text(
                        text = fallbackDetail,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        color = supportingColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when (val state = weatherState) {
                CurrentWeatherLoadState.Loading -> {
                    Spacer(modifier = Modifier.width(8.dp))
                    LandscapeTemperatureLoadingPlaceholder()
                }
                is CurrentWeatherLoadState.Available -> {
                    val current = state.weather
                    val temperatureLevel = temperatureThresholdLevel(
                        value = current.temperatureCelsius,
                        threshold = thresholds.temperatureCelsius,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .wrapContentWidth()
                            .height(32.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "${current.temperatureCelsius.roundToInt()}°C",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 19.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            color = contentColor,
                            modifier = Modifier
                                .offset(y = 2.dp),
                        )
                        if (temperatureLevel == WeatherThresholdLevel.Normal) {
                            AnimatedCurrentWeatherIcon(
                                weather = current,
                                modifier = Modifier
                                    .align(Alignment.Top)
                                    .size(24.dp)
                                    .offset(x = (-2).dp, y = 1.dp),
                            )
                        } else {
                            AnimatedPrayerWeatherIcon(
                                visual = PrayerWeatherVisual.Heat,
                                level = temperatureLevel,
                                modifier = Modifier
                                    .align(Alignment.Top)
                                    .size(24.dp)
                                    .offset(x = (-2).dp, y = 1.dp),
                            )
                        }
                    }
                }
                CurrentWeatherLoadState.Unavailable -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrayerWeatherThresholdSheet(
    thresholds: PrayerWeatherThresholds,
    onDismiss: () -> Unit,
    onSave: (PrayerWeatherThresholds) -> Unit,
) {
    var rain by remember(thresholds) { mutableIntStateOf(thresholds.rainProbability) }
    var humidity by remember(thresholds) { mutableIntStateOf(thresholds.humidity) }
    var temperature by remember(thresholds) { mutableIntStateOf(thresholds.temperatureCelsius) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = NiaBottomSheetDefaults.FloatingShape,
        containerColor = Color.Transparent,
        contentColor = NiaBottomSheetDefaults.contentColor(),
        scrimColor = NiaBottomSheetDefaults.scrimColor(),
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        NiaBottomSheetTheme {
            NiaBottomSheetFrame {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 20.dp),
                ) {
                    NiaBottomSheetDragHandle(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 10.dp, bottom = 18.dp),
                    )

                    Text(
                        text = "Prayer weather alerts",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Choose when forecast guidance should appear with an upcoming prayer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "Alert thresholds",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Guidance appears when any threshold is reached.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        ),
                    ) {
                        Column {
                            WeatherThresholdControl(
                                weatherVisual = PrayerWeatherVisual.Rain,
                                label = "Rain chance",
                                helperText = "Alert at or above",
                                value = rain,
                                valueText = "$rain%",
                                range = 0..100,
                                step = 5,
                                onValueChange = { rain = it },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 76.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            )
                            WeatherThresholdControl(
                                weatherVisual = PrayerWeatherVisual.Humidity,
                                label = "Humidity",
                                helperText = "Alert at or above",
                                value = humidity,
                                valueText = "$humidity%",
                                range = 0..99,
                                step = 5,
                                onValueChange = { humidity = it },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 76.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            )
                            WeatherThresholdControl(
                                weatherVisual = PrayerWeatherVisual.Heat,
                                label = "Temperature",
                                helperText = "Alert at or above",
                                value = temperature,
                                valueText = "$temperature°C",
                                range = 20..50,
                                step = 1,
                                onValueChange = { temperature = it },
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        NiaOutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Text("Cancel")
                        }
                        NiaOutlinedButton(
                            onClick = {
                                onSave(
                                    PrayerWeatherThresholds(
                                        rainProbability = rain,
                                        humidity = humidity,
                                        temperatureCelsius = temperature,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherThresholdControl(
    weatherVisual: PrayerWeatherVisual,
    label: String,
    helperText: String,
    value: Int,
    valueText: String,
    range: IntRange,
    step: Int,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedPrayerWeatherIcon(
            visual = weatherVisual,
            level = weatherThresholdPreviewLevel(weatherVisual, value),
            // Meteocons include breathing room in their animation canvas. A
            // 48dp host gives the visible artwork the same presence as the
            // 42dp threshold control without making the row feel oversized.
            modifier = Modifier.size(48.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp, end = 8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.height(42.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        val updated = value.minus(step).coerceAtLeast(range.first)
                        onValueChange(updated)
                    },
                    enabled = value > range.first,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Decrease $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(52.dp),
                )
                IconButton(
                    onClick = {
                        val updated = value.plus(step).coerceAtMost(range.last)
                        onValueChange(updated)
                    },
                    enabled = value < range.last,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Increase $label",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Helper function to get location text with smart priority based on available space
 *
 * PRIORITY SYSTEM (tries formats in order until one fits):
 * 1. "Area, City (CC)" - Most detailed (e.g., "Al Thanyah First, Dubai (AE)")
 * 2. "City (CC)" - Standard (e.g., "Dubai (AE)")
 * 3. "City" - Minimal (e.g., "Dubai")
 * 4. Fallback to coordinates
 *
 * MAX LENGTH: 35 characters for single-line display without ellipsis
 */
private fun getLocationWithCountryCode(
    locationString: String,
    locationData: com.starception.submission.prayer.model.Location?,
): String {
    android.util.Log.d("LocationDisplay", "🏷️ SMART LOCATION PRIORITY:")
    android.util.Log.d("LocationDisplay", "   Input: '$locationString'")
    android.util.Log.d("LocationDisplay", "   Data: ${locationData?.let { "area='${it.area}', city='${it.city}', country='${it.country}', code='${it.countryCode}'" } ?: "null"}")

    // Handle no data
    if (locationData == null) {
        return locationString.ifBlank { "Loading location..." }
    }

    // This label is rendered on one line beside the location icon. Keep the
    // formatter honest about the available width so it chooses the compact
    // area/city/country-code form before Compose has to add an ellipsis.
    val maxLength = 35

    // Extract available fields
    val area = locationData.area.takeIf { it.isNotEmpty() }
    val subLocality = locationData.subLocality.takeIf { it.isNotEmpty() }
    val city = locationData.city.takeIf { it.isNotEmpty() }
    val country = locationData.country.takeIf { it.isNotEmpty() }
    val countryCode = locationData.countryCode.takeIf { it.isNotEmpty() }

    // Keep area, city, and country in a single stable line. The UI truncates
    // the end with an ellipsis when the full value is wider than its card.
    val detailedArea = area ?: subLocality
    if (detailedArea != null) {
        val placeLine = listOfNotNull(city, country ?: countryCode)
            .distinct()
            .joinToString(", ")
        return if (placeLine.isNotEmpty()) "$detailedArea · $placeLine" else detailedArea
    }

    // PRIORITY 1: Area + City + Country + Country Code (most detailed)
    if (area != null && city != null && country != null && countryCode != null) {
        val format1 = "$area, $city, $country ($countryCode)"
        if (format1.length <= maxLength) {
            android.util.Log.i("LocationDisplay", "   ✅ P1: '$format1' (${format1.length} chars)")
            return format1
        }
        android.util.Log.d("LocationDisplay", "   ❌ P1 too long: $format1 (${format1.length} chars)")
    }

    // Keep the country visible when the detailed address is too long. This
    // gives the location tile a useful, stable identity instead of reducing it
    // to a city or two-letter country code.
    if (city != null && country != null) {
        val cityAndCountry = "$city, $country"
        if (cityAndCountry.length <= maxLength) {
            android.util.Log.i("LocationDisplay", "   ✅ City + country: '$cityAndCountry'")
            return cityAndCountry
        }
    }

    if (country != null) {
        android.util.Log.i("LocationDisplay", "   ✅ Country: '$country'")
        return country
    }

    // PRIORITY 2: Area + City + Country Code (without full country name)
    if (area != null && city != null && countryCode != null) {
        val format2 = "$area, $city ($countryCode)"
        if (format2.length <= maxLength) {
            android.util.Log.i("LocationDisplay", "   ✅ P2: '$format2' (${format2.length} chars)")
            return format2
        }
        android.util.Log.d("LocationDisplay", "   ❌ P2 too long: $format2 (${format2.length} chars)")
    }

    // PRIORITY 3: SubLocality + City + Country Code (alternative to area)
    if (subLocality != null && city != null && countryCode != null) {
        val format3 = "$subLocality, $city ($countryCode)"
        if (format3.length <= maxLength) {
            android.util.Log.i("LocationDisplay", "   ✅ P3: '$format3' (${format3.length} chars)")
            return format3
        }
        android.util.Log.d("LocationDisplay", "   ❌ P3 too long: $format3 (${format3.length} chars)")
    }

    // PRIORITY 4: City + Country Code (standard format)
    if (city != null && countryCode != null) {
        val format4 = "$city ($countryCode)"
        if (format4.length <= maxLength) {
            android.util.Log.i("LocationDisplay", "   ✅ P4: '$format4' (${format4.length} chars)")
            return format4
        }
        android.util.Log.d("LocationDisplay", "   ❌ P4 too long: $format4 (${format4.length} chars)")
    }

    // PRIORITY 5: Area + City (no country code)
    if (area != null && city != null) {
        val result = "$area, $city"
        android.util.Log.i("LocationDisplay", "   ✅ P5: '$result' (${result.length} chars)")
        return result
    }

    // PRIORITY 6: City only
    if (city != null) {
        android.util.Log.i("LocationDisplay", "   ✅ P6: '$city' (${city.length} chars)")
        return city
    }

    // PRIORITY 7: Area only (rare case)
    if (area != null) {
        android.util.Log.i("LocationDisplay", "   ✅ P7: '$area' (${area.length} chars)")
        return area
    }

    // FINAL FALLBACK: Coordinates
    val fallback = locationString.ifBlank {
        "${String.format("%.4f", locationData.latitude)}, ${String.format("%.4f", locationData.longitude)}"
    }
    android.util.Log.w("LocationDisplay", "   ⚠️ Fallback: '$fallback'")
    return fallback
}

// calculatePrayerAlertState moved to wobble/PrayerAlertCalculator.kt so MainActivityViewModel's
// app-wide minute ticker can reuse the exact same logic (keeps the banner countdown live on
// every screen, not just Home).
