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

import com.starception.submission.feature.prayertimes.withPrayerActivity
import com.starception.submission.core.model.data.BukhariSearchReference
import com.starception.submission.feature.prayertimes.withSkyPreview
import com.starception.submission.settings.components.GuideSection
import com.starception.submission.settings.components.appGuideAnchor
import com.starception.submission.feature.prayertimes.HomeCoverSkyInformation
import com.starception.submission.feature.prayertimes.HomeCoverSkyScene
import com.starception.submission.feature.prayertimes.homeHeaderLocation
import com.starception.submission.feature.prayertimes.HomeHeaderDetail
import com.starception.submission.feature.prayertimes.HomeHeaderDetailKind
import com.starception.submission.feature.prayertimes.HomeHeaderTypography
import com.starception.submission.feature.prayertimes.HomeRotatingHeaderText

import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

import com.starception.submission.core.designsystem.theme.homeFeedPalette
import com.starception.submission.core.designsystem.theme.drawHomeFeedGlow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import com.starception.submission.feature.prayertimes.PrayerScheduleReveal
import com.starception.submission.feature.prayertimes.PrayerScheduleAutoCollapse
import com.starception.submission.feature.prayertimes.PrayerScheduleExpandDurationMillis
import com.starception.submission.feature.prayertimes.PrayerScheduleCollapseDurationMillis
import com.starception.submission.feature.prayertimes.PrayerScheduleEasing
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.starception.submission.core.designsystem.icon.NiaIcons
import com.starception.submission.core.images.resources.flaticon_sound_14925198
import com.starception.submission.core.images.resources.flaticon_sound_14925297
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.feature.prayertimes.wobble.AlertPhase
import com.starception.submission.feature.prayertimes.wobble.PrayerAlertState
import com.starception.submission.feature.prayertimes.wobble.PullToSyncContainer
import com.starception.submission.feature.quran.QuranData
import com.starception.submission.prayer.model.PrayerNotificationPreferences
import com.starception.submission.prayer.model.PrayerTimeOffsets
import com.starception.submission.shared.SharedPrayerDay
import com.starception.submission.shared.SharedPrayerSlot
import com.starception.submission.shared.audio.QuranAudioPlayer
import com.starception.submission.shared.content.SharedContentStore
import com.starception.submission.shared.content.interestRoutine
import com.starception.submission.shared.content.SharedNewsResource
import com.starception.submission.shared.content.canonicalSearchQuery
import com.starception.submission.shared.content.createSharedNewsRepository
import com.starception.submission.shared.content.expandedSearchQueries
import com.starception.submission.shared.content.searchCatalog
import com.starception.submission.shared.dashboardSlots
import com.starception.submission.shared.quran.QuranVerse
import com.starception.submission.shared.quran.createQuranVerseRepository
import com.starception.submission.shared.salah.SalahProgress
import com.starception.submission.shared.settings.formatOffset
import io.github.alexzhirkevich.cupertino.CupertinoIcon
import io.github.alexzhirkevich.cupertino.CupertinoIconButton
import io.github.alexzhirkevich.cupertino.CupertinoSliderNative
import io.github.alexzhirkevich.cupertino.CupertinoSurface
import io.github.alexzhirkevich.cupertino.CupertinoText
import io.github.alexzhirkevich.cupertino.ExperimentalCupertinoApi
import io.github.alexzhirkevich.cupertino.CupertinoButtonDefaults.plainButtonColors
import io.github.alexzhirkevich.cupertino.adaptive.AdaptiveWidget
import io.github.alexzhirkevich.cupertino.adaptive.ExperimentalAdaptiveApi
import io.github.alexzhirkevich.cupertino.theme.CupertinoTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import com.starception.submission.core.designsystem.component.PrayerTileContent
import com.starception.submission.core.designsystem.component.homeLocationNeedsCollapse
import kotlin.math.roundToInt
import com.starception.submission.core.images.resources.Res as ImageRes

// Shared copies of the Android dashboard's reference palette. Keeping these
// values identical makes light-mode prayer status read the same on both hosts.
private val PrayerReferenceInk = Color(0xFF0A0808)
private val PrayerReferenceCard = Color(0xFFFFFDF7)
private val PrayerReferenceSlate = Color(0xFF5D6574)
private val PrayerReferenceBlue = Color(0xFF4F779D)
private val PrayerReferenceRust = Color(0xFF99593C)
private val PrayerReferenceGold = Color(0xFFD8AB59)

private enum class PrayerCardRevealSide { Adjust, Reset }

private data class RevealedPrayerCard(
    val prayerName: String,
    val side: PrayerCardRevealSide,
)

/**
 * The prayer schedule, written once in Compose and rendered by both platforms.
 *
 * This is the first shared *UI*, as opposed to shared calculation. It follows the
 * card conventions in CLAUDE.md — 16.dp rounded corners, 16.dp padding, surface
 * container — so that when the Android home screen moves over it does not have to
 * be restyled.
 *
 * Stateless on purpose: it takes a list and draws it. Where the times come from,
 * and how location and settings are resolved, belongs to the caller.
 */
@Composable
fun PrayerTimesScreen(
    placeName: String,
    day: SharedPrayerDay,
    salah: SalahProgress,
    onTogglePrayer: (String) -> Unit,
    today: LocalDate,
    prayerTimeZone: kotlinx.datetime.TimeZone = kotlinx.datetime.TimeZone.currentSystemDefault(),
    offsets: PrayerTimeOffsets,
    onAdjustPrayer: (prayer: String, delta: Int) -> Unit,
    onOpenSettings: () -> Unit,
    latitude: Double,
    longitude: Double,
    modifier: Modifier = Modifier,
    isLocating: Boolean = false,
    isRefreshing: Boolean = false,
    syncResultText: String? = null,
    onRefresh: () -> Unit = {},
    notifications: PrayerNotificationPreferences = PrayerNotificationPreferences(),
    onTogglePrayerNotification: (String) -> Unit = {},
    onTogglePrayerAdhan: (String) -> Unit = {},
    onAdhanVolumeChange: (String, Int) -> Unit = { _, _ -> },
    onOpenProfile: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    searchController: SharedSearchController? = null,
    onOpenQuran: (Int) -> Unit = {},
    onOpenQibla: () -> Unit = {},
    onOpenDrivingMode: () -> Unit = {},
    onOpenRecommendation: () -> Unit = {},
    onOpenBukhariBook: (Int) -> Unit = {},
    onOpenBukhariHadith: (Int) -> Unit = {},
    onOpenHadithSource: (String, Int) -> Unit = { _, _ -> },
    onOpenQuranicDua: (Int) -> Unit = {},
    onOpenFortressChapter: (Int) -> Unit = {},
    onOpenFortressInvocation: (Int, Int) -> Unit = { chapter, _ -> onOpenFortressChapter(chapter) },
    onOpenShamayelBook: (Int) -> Unit = {},
    selectedBottomIndex: Int = 0,
    onSelectBottom: (Int) -> Unit = {},
    quranPlayer: QuranAudioPlayer = LocalQuranAudioPlayer.current,
    hasVerifiedLocation: Boolean = true,
    nudgeOverride: com.starception.submission.core.model.deenly.DeenlyNudge? = null,
    onNudgeChanged: (com.starception.submission.core.model.deenly.DeenlyNudge?) -> Unit = {},
    externalNudgeActionRequests: kotlinx.coroutines.flow.Flow<com.starception.submission.core.model.deenly.DeenlyNudge>? = null,
    initialExpandedInsight: Int? = null,
    initialShowAllPrayers: Boolean = false,
    forceMoonForTesting: Boolean = false,
    forceSunForTesting: Boolean = false,
    onInsightImmersiveChange: (Boolean) -> Unit = {},
    homeCountryName: String = "",
    homeCountryCode: String = "",
    onOpenFamilyAccount: (() -> Unit)? = null,
    familyAccount: () -> String? = { null },
) {
    val prayerContentHeights = remember(LocalDensity.current.fontScale) { mutableStateMapOf<String, Dp>() }
    var homeHeaderEntrancePlayed by rememberSaveable { mutableStateOf(false) }
    var showAllPrayers by remember { mutableStateOf(initialShowAllPrayers) }
    var expandedInsightPage by remember { mutableStateOf<Int?>(initialExpandedInsight) }
    var insightExpansionExtent by rememberSaveable(initialExpandedInsight) {
        mutableFloatStateOf(if (initialExpandedInsight != null) 0.35f else 0f)
    }
    val isInsightImmersive = insightExpansionExtent >= 0.995f
    LaunchedEffect(isInsightImmersive) {
        onInsightImmersiveChange(isInsightImmersive)
    }
    LaunchedEffect(expandedInsightPage) {
        if (expandedInsightPage != null) showAllPrayers = false
    }
    LaunchedEffect(showAllPrayers) {
        if (showAllPrayers) insightExpansionExtent = 0f
    }
    var isTuningSchedule by remember { mutableStateOf(false) }
    var showIslamicQuiz by remember { mutableStateOf(false) }
    // Inline search + profile sheet — the Android pattern: both open in
    // place instead of navigating to separate pages.
    // ONE search surface app-wide: the shared controller hosted by the nav
    // renders the overlay above every page; the home's pill, mic, and FAB all
    // drive it instead of keeping a private copy.
    var showProfileSheet by remember { mutableStateOf(false) }
    // The floating iOS volume HUD: active prayer + its adhan percent while
    // the user adjusts; null hides the capsule.
    var activeAdhanVolume by remember { mutableStateOf<Pair<String, Int>?>(null) }
    // The immersive home cover, ported from the Android home page. Tapping a
    // cover page reveals the matching insight tile in the pager below it.
    var coverPage by remember { mutableStateOf(initialExpandedInsight ?: 0) }
    var homeReflectionHeight by remember { mutableStateOf(148.dp) }
    var prayerRevealHeight by remember { mutableStateOf(0.dp) }
    var prayerArrowTopInWindow by remember { mutableFloatStateOf(Float.NaN) }
    var prayerViewportTopInWindow by remember { mutableFloatStateOf(0f) }
    val homeReflectionEvidence = HomePageReflections.evidence
    val reflectionModelRevision by com.starception.submission.shared.ml.DeenlyKnowledgeRuntime.downloadCompleted.collectAsState()
    val modelStorageAvailable = LocalContentDownloadState.current.categories
        .firstOrNull { it.categoryKey == "model_now_nudge" }?.isAvailable
    val homeModelInstalled by produceState<Boolean?>(null, reflectionModelRevision, modelStorageAvailable) {
        value = withContext(Dispatchers.Default) {
            com.starception.submission.shared.ml.DeenlyKnowledgeRuntime.isKnowledgeModelAvailable()
        }
    }
    val liveReadingContext = HomeReadingContext(day.currentPrayer ?: day.nextPrayer, homeReadingPeriod(day.nowMinute), day.interestRoutine())
    var inlineReadingOpen by remember { mutableStateOf(false) }
    val homeScrolling = remember { mutableStateOf(false) }
    var readingContext by remember { mutableStateOf(liveReadingContext) }
    LaunchedEffect(liveReadingContext, expandedInsightPage, inlineReadingOpen) {
        if (expandedInsightPage == null && !inlineReadingOpen) {
            awaitHomeLayoutIdle { homeScrolling.value }
            readingContext = liveReadingContext
        }
    }
    LaunchedEffect(today, coverPage, reflectionModelRevision, readingContext, homeModelInstalled) {
        HomePageReflections.prepare(today, coverPage, readingContext, homeModelInstalled == true) {
            awaitHomeLayoutIdle { homeScrolling.value || inlineReadingOpen || expandedInsightPage != null }
        }
    }
    var exploreExpanded by remember { mutableStateOf(false) }
    var coverExpandRequest by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(initialExpandedInsight) {
        if (initialExpandedInsight != null) {
            showAllPrayers = false
            coverPage = initialExpandedInsight
            insightExpansionExtent = 1f
            coverExpandRequest = initialExpandedInsight to 1
        }
    }
    val coverReadingSurah = remember(today) {
        com.starception.submission.feature.quran.dailyReading(today)
    }
    val hasQiblaLocation = hasVerifiedLocation && latitude in -90.0..90.0 && longitude in -180.0..180.0
    val coverQiblaBearing = remember(hasQiblaLocation, latitude, longitude) {
        if (hasQiblaLocation) com.starception.submission.shared.qibla.qiblaBearing(latitude, longitude) else null
    }
    val coverQiblaDistance = remember(hasQiblaLocation, latitude, longitude) {
        if (hasQiblaLocation) com.starception.submission.shared.qibla.qiblaDistanceKm(latitude, longitude) else null
    }
    val suggestedReading = HomePageReflections.cards[4]
    val coverSkyInformation = HomeCoverSkyInformation(
        nextPrayerName = day.nextPrayer?.let { if (it == "Dhuhr" && day.isFriday) "Jumu'ah" else it },
        nextPrayerClock = day.slots.firstOrNull { it.name == day.nextPrayer }?.display,
        prayerCountdown = day.nextPrayer?.let {
            val name = if (it == "Dhuhr" && day.isFriday) "Jumu'ah" else it
            "$name in ${day.countdown}"
        },
        readingSurahName = coverReadingSurah.nameEnglish,
        salahTopic = HomePageReflections.cards[1]?.title?.takeIf { it.isNotBlank() && it != "Hadith" },
        prayerTime = day.slots.firstOrNull { it.name == day.currentPrayer }?.let { slot ->
            val name = if (slot.name == "Dhuhr" && day.isFriday) "Jumu'ah" else slot.name
            "$name began at ${slot.display}"
        },
        nextPrayerTime = day.slots.firstOrNull { it.name == day.nextPrayer }?.let { slot ->
            val name = if (slot.name == "Dhuhr" && day.isFriday) "Jumu'ah" else slot.name
            "$name starts at ${slot.display}"
        },
        completedPrayers = salah.completedCount,
        nextUnmarkedPrayer = salah.nextUnprayed?.let { if (it == "Dhuhr" && day.isFriday) "Jumu'ah" else it },
        revelationType = coverReadingSurah.revelationType,
        surahArabicName = coverReadingSurah.nameArabic,
        qiblaBearing = coverQiblaBearing,
        qiblaDistanceKm = coverQiblaDistance,
        suggestionSource = suggestedReading?.let { homeReadingCitation(it).first },
        suggestionTopic = suggestedReading?.title?.takeIf { it.isNotBlank() && it != "Hadith" },
        readingTime = readingContext.timeOfDay,
    )
    val automaticSky = remember(day.nowMinute, day.slots, today.month, latitude) {
        fun seconds(name: String) = day.slots.firstOrNull { it.name == name }?.let {
            it.hour * 3600 + it.minute * 60
        }
        com.starception.submission.feature.prayertimes.valleySky(
            day.nowMinute * 60, seconds("Sunrise"), seconds("Dhuhr"), seconds("Asr"), seconds("Maghrib"),
            season = com.starception.submission.feature.prayertimes.valleySeason(today.month.ordinal + 1, latitude),
        ).withPrayerActivity(
            day.nowMinute * 60, seconds("Fajr"), seconds("Dhuhr"), seconds("Asr"), seconds("Maghrib"), seconds("Isha"),
        )
    }
    var previewSky by rememberSaveable(automaticSky.night) { mutableStateOf(false) }
    val valleySky = automaticSky.withSkyPreview(previewSky)
    val coverNightArtwork = valleySky.night
    val contentStore = remember { SharedContentStore() }
    val downloadStatus by com.starception.submission.shared.assets.ContentDownloadBus.state.collectAsState()
    val playback by com.starception.submission.shared.media.QuranPlaybackBus.state.collectAsState()
    val isOnline by com.starception.submission.shared.connectivity.appConnectivity.isOnline.collectAsState()
    val homeCanvas = screenCanvasBrush()
    val homeFeed = homeFeedPalette(MaterialTheme.colorScheme)
    val nextPrayerState = remember(day, notifications) {
        day.prayerAlertState(notifications)
    }
    val nudgeDate = today.toString()
    var dismissedNudgeIds by remember(nudgeDate) {
        mutableStateOf(contentStore.dismissedNudgeIds(nudgeDate))
    }
    val rankedNudge = remember(day, salah.completed, dismissedNudgeIds, hasVerifiedLocation) {
        val currentSlot = day.currentPrayer?.let { name -> day.slots.firstOrNull { it.name == name } }
        val nextSlot = day.nextPrayer?.let { name -> day.slots.firstOrNull { it.name == name } }
        com.starception.submission.core.model.deenly.selectDeenlyNudge(
            com.starception.submission.core.model.deenly.DeenlyNudgeContext(
                nowMinute = day.nowMinute,
                currentPrayer = currentSlot?.name,
                currentPrayerMinute = currentSlot?.let { (it.hour * 60) + it.minute },
                nextPrayer = nextSlot?.name,
                nextPrayerMinute = nextSlot?.let { (it.hour * 60) + it.minute },
                completedPrayers = salah.completed,
                hasVerifiedLocation = hasVerifiedLocation,
                hasQuizAvailable = true,
                dismissedIds = dismissedNudgeIds,
            ),
        )
    }
    val deenlyNudge = nudgeOverride
        ?.takeUnless { it.id in dismissedNudgeIds }
        ?: rankedNudge

    fun dismissNudge(id: String) {
        dismissedNudgeIds = contentStore.dismissNudge(nudgeDate, id)
    }

    fun performNudgeAction(nudge: com.starception.submission.core.model.deenly.DeenlyNudge) {
        when (nudge.action) {
            com.starception.submission.core.model.deenly.DeenlyNudgeAction.MARK_PRAYED ->
                nudge.prayerName?.let(onTogglePrayer)
            com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_QIBLA ->
                onOpenQibla()
            com.starception.submission.core.model.deenly.DeenlyNudgeAction.PLAY_TRAVEL_DUA ->
                onOpenDrivingMode()
            com.starception.submission.core.model.deenly.DeenlyNudgeAction.PLAY_QUIZ ->
                showIslamicQuiz = true
            com.starception.submission.core.model.deenly.DeenlyNudgeAction.OPEN_CONTEXTUAL_RECOMMENDATION -> {
                // Typed Fortress answers carry the destination chapter in the
                // nudge id; open it directly instead of the generic insight.
                val fortressChapterId = nudge.typedFortressChapterId()
                when {
                    fortressChapterId != null -> onOpenFortressChapter(fortressChapterId)
                    else -> {
                        // Typed Bukhari answers open the exact hadith detail.
                        val bukhariHadithId = nudge.typedBukhariHadithId()
                        if (bukhariHadithId != null) {
                            onOpenBukhariHadith(bukhariHadithId)
                        } else {
                            onOpenRecommendation()
                        }
                    }
                }
            }
        }
        dismissNudge(nudge.id)
    }

    androidx.compose.runtime.DisposableEffect(deenlyNudge) {
        onNudgeChanged(deenlyNudge)
        onDispose { onNudgeChanged(null) }
    }

    LaunchedEffect(externalNudgeActionRequests) {
        externalNudgeActionRequests?.collect { requestedNudge ->
            performNudgeAction(requestedNudge)
        }
    }

    // The app-shell bot lives outside this screen; these are its platform
    // requests — opening the shared quiz for typed quiz commands, and
    // recording explicit dismissals of the presented nudge.
    LaunchedEffect(Unit) {
        com.starception.submission.shared.ui.NowNudgeBus.quizOpenRequests.collect {
            showIslamicQuiz = true
        }
    }
    LaunchedEffect(Unit) {
        com.starception.submission.shared.ui.NowNudgeBus.dismissRequests.collect { dismissedId ->
            dismissNudge(dismissedId)
        }
    }

    // The playing-item row in the pull-to-sync strip — the shared
    // counterpart of Android's MediaMiniBar: title, playing/paused state,
    // a play-pause toggle, and a progress sweep along the strip. Tapping the
    // title opens the playing surah.
    val mediaBar = playback?.let { playing ->
        com.starception.submission.feature.prayertimes.wobble.SyncBarRow(
            isVisible = true,
            minimumHeight = maxOf(
                44.dp,
                with(LocalDensity.current) {
                    MaterialTheme.typography.labelLarge.lineHeight.toDp() +
                        MaterialTheme.typography.labelMedium.lineHeight.toDp()
                } + 12.dp,
            ),
            progress = if (playing.durationSeconds > 0f) {
                (playing.positionSeconds / playing.durationSeconds).coerceIn(0f, 1f)
            } else {
                0f
            },
        ) { statusText ->
            val stripColor = MaterialTheme.colorScheme.onPrimaryContainer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .let { body ->
                            val surahNumber = playing.readerSurahNumber
                            if (surahNumber != null) {
                                body.clickable { onOpenQuran(surahNumber) }
                            } else {
                                body
                            }
                        },
                ) {
                    Text(
                        text = if (statusText != null) playing.bannerTitle else playing.title,
                        modifier = Modifier.fillMaxWidth().basicMarquee(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = stripColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = statusText ?: listOfNotNull(playing.reciterName,
                            if (playing.playing) "Playing" else "Paused").joinToString(" · "),
                        modifier = Modifier.fillMaxWidth().basicMarquee(),
                        style = MaterialTheme.typography.labelMedium,
                        color = stripColor.copy(alpha = 0.7f),
                        maxLines = 1,
                    )
                }
                IconButton(
                    onClick = { com.starception.submission.shared.media.QuranPlaybackBus.toggle() },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = if (playing.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing.playing) "Pause recitation" else "Play recitation",
                        tint = stripColor,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
    PullToSyncContainer(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        syncResultText = syncResultText,
        isOffline = !isOnline,
        prayerAlertState = nextPrayerState,
        downloadProgress = downloadStatus?.progress ?: 0f,
        // The sync strip renders its own "$label  $pct%"; appending the
        // percent here printed it twice.
        downloadLabel = downloadStatus?.label.orEmpty(),
        mediaBar = mediaBar,
        modifier = modifier.fillMaxSize(),
    ) { syncState ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().background(homeCanvas)) {
                // A persistent sync/status strip is implemented as top padding, which
                // reduces this child's measured height. Add that inset back for all
                // responsive sizing so cards do not shrink and reflow while the strip
                // opens; the LazyColumn remains responsible for the smaller viewport.
                val layoutHeight = maxHeight + syncState.heldContentInsetTop
                val windowLayout = homeWindowLayout(maxWidth.value, LocalDensity.current.fontScale,
                    desktop = LocalNativeDesktopNavigation.current)
                // Requiring room in both axes keeps wide, short phones out of tablet sizing.
                val isTablet = maxWidth >= 600.dp && layoutHeight >= 600.dp
                val useSideNavigation = isTablet && maxWidth > maxHeight
                val sideNavigationVisible = useSideNavigation && LocalShowBottomNavigation.current
                // iOS has taller status/navigation safe areas than Android. Reserving
                // their measured space keeps the location card above the floating bar.
                val portraitInsightHeight = if (isTablet) {
                    // Carousel pages keep the phone card's 250:288 aspect; the
                    // height just scales up so pages stay proportionate.
                    (layoutHeight * 0.34f).coerceIn(320.dp, 400.dp)
                } else {
                    // Breakpoints use the uncompressed height. A persistent
                    // banner only displaces content by its height BEYOND the
                    // status inset it absorbs (heldContentInsetNetTop), so the
                    // flexible tile shrinks by exactly that displacement —
                    // the rows, location, and bottom clearance stay pinned,
                    // leaving no dead gap above the navigation pill. The
                    // transient finger pull translates the sheet rigidly, so
                    // its full amount is absorbed here too.
                    (
                        // When the Prayer Now tile is expanded, reclaim the
                        // schedule's spare vertical budget for the tile rather
                        // than leaving it as empty space above/below the rows.
                        (layoutHeight - 627.dp)
                            .coerceIn(220.dp, 280.dp) -
                            syncState.heldContentInsetNetTop -
                            syncState.transientContentOffsetY
                        ).coerceAtLeast(180.dp)
                }
                // Tablets use their pane's viewport. Portrait phones supply a
                // separate maximum after measuring their header and navigation.
                val insightViewportHeight = (maxHeight - 96.dp).coerceAtLeast(220.dp)
                // The current Home design for phones, iPad and Designed-for-iPad Mac windows: a fixed full-screen
                // artwork backdrop behind the feed, the swipeable cover copy
                // as the first feed item, then the reflection prompt, the
                // explore rail, and the prayer dashboard. The insight reader
                // takes over the top slot when a cover page opens it.
                val isPagerRevealed = insightExpansionExtent > 0.001f
                val desktopHome = LocalNativeDesktopNavigation.current && !isPagerRevealed
                val usesArtworkHome = useArtworkHomeLayout(maxWidth.value, layoutHeight.value) && !desktopHome
                val showHomeCover = usesArtworkHome && !isPagerRevealed && !isInsightImmersive
                val homeIsDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                val homeSafeTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
                val homePortraitScroll = rememberScrollState()
                LaunchedEffect(homePortraitScroll, desktopHome) {
                    if (desktopHome) return@LaunchedEffect
                    snapshotFlow { homePortraitScroll.isScrollInProgress }.collect { homeScrolling.value = it }
                }
                var prayerScrollOrigin by remember { mutableStateOf<Int?>(null) }
                val prayerScrollThreshold = with(LocalDensity.current) { 32.dp.toPx() }
                val currentPrayerExpanded by rememberUpdatedState(exploreExpanded)
                val prayerCollapseConnection = remember(prayerScrollThreshold) {
                    PrayerScheduleAutoCollapse(prayerScrollThreshold, { currentPrayerExpanded }) {
                        prayerScrollOrigin = null
                        exploreExpanded = false
                    }
                }
                val prayerArrowInset = with(LocalDensity.current) { 56.dp.toPx() }
                LaunchedEffect(exploreExpanded) {
                    if (exploreExpanded && prayerArrowTopInWindow.isFinite()) {
                        prayerScrollOrigin = homePortraitScroll.value
                        val target = (homePortraitScroll.value + prayerArrowTopInWindow -
                            prayerViewportTopInWindow - prayerArrowInset).roundToInt().coerceAtLeast(0)
                        homePortraitScroll.animateScrollTo(target,
                            tween(PrayerScheduleExpandDurationMillis, easing = PrayerScheduleEasing))
                    } else if (!exploreExpanded) {
                        prayerScrollOrigin?.let { origin ->
                            prayerScrollOrigin = null
                            homePortraitScroll.animateScrollTo(origin,
                                tween(PrayerScheduleCollapseDurationMillis, easing = PrayerScheduleEasing))
                        }
                    }
                }

                LaunchedEffect(coverPage, today, readingContext, homeModelInstalled, desktopHome) {
                    if (desktopHome) return@LaunchedEffect
                    suspend fun awaitReadingIdle() {
                        do {
                            snapshotFlow { !homePortraitScroll.isScrollInProgress }.first { it }
                            delay(100)
                        } while (homePortraitScroll.isScrollInProgress)
                    }

                    snapshotFlow {
                        homePortraitScroll.value.takeIf { !homePortraitScroll.isScrollInProgress }
                    }.collect { offset ->
                        if (offset == null || offset == 0) return@collect
                        awaitReadingIdle()
                        val settledOffset = homePortraitScroll.value
                        if (settledOffset > 0) {
                            HomePageReflections.prepareReadings(
                                today,
                                coverPage,
                                readingContext,
                                modelAvailable = homeModelInstalled == true,
                                more = homePortraitScroll.maxValue - settledOffset < 360,
                                awaitIdle = ::awaitReadingIdle,
                            )
                        }
                    }
                }
                val homeCoverHeightPx = remember { mutableIntStateOf(0) }
                val coverCaptionHeightPx = remember { mutableIntStateOf(0) }
                val backdropTopInWindow = remember { mutableFloatStateOf(0f) }
                val feedTopInWindow = remember { mutableFloatStateOf(Float.NaN) }
                val feedViewportHeight = remember { mutableIntStateOf(0) }
                if (usesArtworkHome) {
                    val artworkIcons = homeStatusBarUsesLightIcons(
                        homeCoverHeaderUsesLightText(coverPage, coverNightArtwork),
                        with(LocalDensity.current) { homePortraitScroll.value.toDp().value },
                        with(LocalDensity.current) { homeCoverHeightPx.intValue.toDp().value },
                        homeFeed.background, isPagerRevealed)
                    NativeBarAppearance(
                        lightIcons = homeBannerUsesLightIcons(syncState.wobbleIntensity, MaterialTheme.colorScheme.tertiaryContainer) ?: artworkIcons)
                }
                val catState = rememberValleyCatState()
                val prayerLake = com.starception.submission.feature.prayertimes.rememberPrayerLake()
                val haramPanorama = com.starception.submission.feature.prayertimes.rememberMakkahPanorama()
                val coverScrollPosition = remember { mutableFloatStateOf(coverPage.toFloat()) }
                val coverSkyScene = remember { HomeCoverSkyScene() }
                val preferredCoverHeight = if (maxWidth >= 1000.dp)
                    (maxHeight * .50f).coerceIn(260.dp, 440.dp)
                else (maxHeight * .69f).coerceIn(320.dp, 640.dp)
                // The feed starts under the overlay header; the reader slot
                // opens at the very top of the safe area.
                val homeTopGap by animateDpAsState(
                    targetValue = if (showHomeCover) {
                        homeSafeTop + 4.dp
                    } else {
                        if (usesArtworkHome && isPagerRevealed) 0.dp else 8.dp
                    },
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    label = "homeCoverTopGap",
                )
                // The Android home scrolls the reader fully into view when a
                // cover page opens it.
                LaunchedEffect(isPagerRevealed) {
                    if (isPagerRevealed) homePortraitScroll.animateScrollTo(0)
                }
                val nativeDesktop = LocalNativeDesktopNavigation.current
                fun openHomeInsight(page: Int) {
                    showAllPrayers = false
                    coverPage = page
                    // Reveal the insight reader for this page; the pager
                    // refines its own extent after measuring.
                    insightExpansionExtent = if (usesArtworkHome || nativeDesktop) 1f else preferredInsightExpansionExtent(
                        page,
                        portraitInsightHeight,
                        insightViewportHeight,
                        null,
                    ).coerceIn(0.02f, 0.98f)
                    coverExpandRequest = page to ((coverExpandRequest?.second ?: 0) + 1)
                }
                fun openReading(card: DeenlyKnowledgeCard) {
                    when (val target = card.target) {
                        is DeenlyKnowledgeTarget.Surah -> onOpenQuran(target.number)
                        is DeenlyKnowledgeTarget.FortressDua -> target.openExact(onOpenFortressChapter, onOpenFortressInvocation)
                        is DeenlyKnowledgeTarget.BukhariHadith -> onOpenBukhariHadith(target.hadithId)
                        is DeenlyKnowledgeTarget.ShamayelBook -> onOpenShamayelBook(target.bookId)
                    }
                }
                fun openReflection() {
                    val card = HomePageReflections.cards[coverPage]
                    if (card == null || (coverPage == 2 &&
                            (card.target as? DeenlyKnowledgeTarget.Surah)?.number != coverReadingSurah.number)) {
                        openHomeInsight(coverPage)
                    } else {
                        openReading(card)
                    }
                }
                 @Composable
                 fun renderInsightPager(
                     restingHeight: Dp,
                     fullWidth: Boolean,
                     pageMaxWidth: Dp?,
                     maximumHeight: Dp = insightViewportHeight,
                     expandRequest: Pair<Int, Int>? = null,
                     initialPage: Int? = initialExpandedInsight,
                 ) {
                      InsightPager(
                          immersiveHome = usesArtworkHome,
                          useHomeArtwork = true,
                         expandRequest = expandRequest,
                         initialExpandedPage = initialPage,
                         forceMoonForTesting = forceMoonForTesting,
                         forceSunForTesting = forceSunForTesting,
                         expansionExtent = insightExpansionExtent,
                        onExpansionExtentChange = { insightExpansionExtent = it.coerceIn(0f, 1f) },
                        collapseExpanded = showAllPrayers,
                        onExpandedPageChange = { expandedInsightPage = it },
                        onOpenFortressChapter = onOpenFortressChapter,
                        onOpenFortressInvocation = onOpenFortressInvocation,
                        onOpenBukhariBook = onOpenBukhariBook,
                        onOpenBukhariHadith = onOpenBukhariHadith,
                        onOpenHadithSource = onOpenHadithSource,
                        onOpenShamayelBook = onOpenShamayelBook,
                        day = day,
                        placeName = placeName,
                        salah = salah,
                        onTogglePrayer = onTogglePrayer,
                        today = today,
                        prayerTimeZone = prayerTimeZone,
                        latitude = latitude,
                        longitude = longitude,
                        quranPlayer = quranPlayer,
                        onOpenQuran = onOpenQuran,
                        onOpenQibla = onOpenQibla,
                        onOpenRecommendation = onOpenRecommendation,
                        notifications = notifications,
                        tileHeight = restingHeight,
                        maxTileHeight = maximumHeight.coerceAtLeast(restingHeight),
                        fullWidthPage = fullWidth,
                        maxPageWidth = pageMaxWidth,
                    )
                }
                Box(
                    // Dashboards use the available tablet/Mac window; the
                    // child panes handle their own readable card dimensions.
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .onGloballyPositioned { backdropTopInWindow.floatValue = it.positionInWindow().y }
                        .background(if (usesArtworkHome) homeFeed.background else Color.Transparent),
                ) {
                    // The fixed full-screen artwork backdrop of the Android
                    // home: edge-to-edge under the status bar, fixed behind
                    // the scrolling feed, fading to the app surface once the
                    // cover scrolls out of view.
                    if (usesArtworkHome) {
                        HomeCoverArtworkBackdrop(
                            catState = catState,
                            lake = prayerLake,
                            panorama = haramPanorama,
                            valleySky = valleySky,
                            position = coverScrollPosition,
                            skyScene = coverSkyScene,
                            useNightArtwork = coverNightArtwork,
                            isDarkTheme = homeIsDark,
                            isExpanded = isPagerRevealed,
                            scrollOffsetPx = homePortraitScroll.value,
                            coverHeightPx = homeCoverHeightPx.intValue,
                            captionHeightPx = coverCaptionHeightPx.intValue,
                            // The fixed backdrop begins above the safe area and the overlay header.
                            // Use the stationary viewport, not the scrolling pager, as the origin.
                            coverTopPx = (feedTopInWindow.floatValue - backdropTopInWindow.floatValue)
                                .takeIf { it.isFinite() && it > 0f } ?: 0f,
                            modifier = Modifier.matchParentSize(),
                        )
                        // Paint outside the feed's clipped scrolling viewport
                        // so the same shading continues behind native tabs.
                        Canvas(Modifier.matchParentSize()) {
                            if (!isPagerRevealed && homeCoverHeightPx.intValue > 0 &&
                                feedTopInWindow.floatValue.isFinite()) {
                                val top = feedTopInWindow.floatValue - backdropTopInWindow.floatValue -
                                    homePortraitScroll.value
                                val scrollRange = homePortraitScroll.maxValue.takeUnless { it == Int.MAX_VALUE } ?: 0
                                val paintHeight = maxOf(feedViewportHeight.intValue.toFloat() + scrollRange, size.height - top)
                                inset(left = 0f, top = top, right = 0f, bottom = size.height - top - paintHeight) {
                                    val coverBottom = homeCoverHeightPx.intValue.toFloat()
                                    val start = (coverBottom - 150.dp.toPx()).coerceAtLeast(0f)
                                    drawRect(
                                        homeReflectionScrim(start, start + 450.dp.toPx(), homeFeed.background),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, start),
                                        size = androidx.compose.ui.geometry.Size(size.width,
                                            (size.height - start).coerceAtLeast(0f)),
                                    )
                                    drawHomeFeedGlow(homeFeed, coverBottom)
                                }
                            }
                        }
                    }
                    val hasBottomNavigation = LocalNativeBottomNavigationOverlay.current ||
                        (LocalShowBottomNavigation.current && !useSideNavigation)
                    val bottomNavigationClearance = if (hasBottomNavigation && !isInsightImmersive) 72.dp else 0.dp
                    val navigationOverlaysArtwork = usesArtworkHome && bottomNavigationClearance > 0.dp
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .then(syncState.directPullModifier)
                            // The Mac shell already bounds this canvas to its window.
                            // Mobile safe-drawing insets can reserve space for an on-screen keyboard.
                            .then(if (desktopHome || (usesArtworkHome && isPagerRevealed)) {
                                Modifier
                            } else {
                                Modifier.safeDrawingPadding()
                            })
                            .padding(bottom = if (navigationOverlaysArtwork) 0.dp else bottomNavigationClearance)
                            .clipToBounds()
                            .padding(
                                // Artwork fills the phone viewport. Rail layouts
                                // reserve horizontal space for navigation.
                                start = if (sideNavigationVisible) 80.dp else if (usesArtworkHome || desktopHome) 0.dp else 24.dp,
                                end = if (usesArtworkHome || desktopHome) 0.dp else 24.dp,
                            )
                            .padding(top = if (desktopHome) 0.dp else if (usesArtworkHome) homeTopGap else 8.dp),
                    ) {
                        if (!isInsightImmersive) {
                            if (!showHomeCover && !desktopHome) {
                                PrayerHomeHeader(
                                    onOpenSettings = onOpenSettings,
                                    onOpenProfile = onOpenProfile,
                                    onOpenSearch = { searchController?.open() ?: onOpenSearch() },
                                    searchTerm = day.nextPrayer ?: day.currentPrayer,
                                    onVoiceTap = { searchController?.openVoice() },
                                    onShowProfile = { showProfileSheet = true },
                                    searchController = searchController,
                                )
                            }
                            if (showProfileSheet) {
                                HomeProfileSheet(
                                    familyAccount = familyAccount(),
                                    onOpenFamily = onOpenFamilyAccount?.let { open -> { showProfileSheet = false; open() } },
                                    onOpenProfile = {
                                        showProfileSheet = false
                                        onOpenProfile()
                                    },
                                    onSelectSaved = {
                                        showProfileSheet = false
                                        onSelectBottom(2)
                                    },
                                    onOpenSettings = {
                                        showProfileSheet = false
                                        onOpenSettings()
                                    },
                                    onDismiss = { showProfileSheet = false },
                                )
                            }
                            if (!showHomeCover && !desktopHome) {
                                Spacer(Modifier.height(10.dp))
                            }
                        }

                            // Readers share the measured viewport at every window size.
                            BoxWithConstraints(Modifier.fillMaxSize()
                                .onGloballyPositioned { feedTopInWindow.floatValue = it.positionInWindow().y }
                                .onSizeChanged { feedViewportHeight.intValue = it.height }) {
                                val phoneDensity = LocalDensity.current
                                val phoneCoverSlotHeight = homeRestingCoverHeight(
                                    viewport = maxHeight.value,
                                    preferred = preferredCoverHeight.value,
                                    reflection = (homeReflectionHeight - prayerRevealHeight).coerceAtLeast(0.dp).value,
                                    spacing = 24f,
                                    navigationClearance = if (navigationOverlaysArtwork) bottomNavigationClearance.value else 0f,
                                ).dp
                                var phoneInsightHeight by remember { mutableStateOf(0.dp) }
                                var phoneLocationHeight by remember { mutableStateOf(58.dp) }
                                val scale = phoneDensity.fontScale.coerceAtLeast(1f)
                                // Keep two readable prayer rows. Location can fold into
                                // the existing pin beside Show All as the insight grows.
                                val minimumPrayerHeight = maxOf(
                                    88.dp,
                                    prayerContentHeights.values.maxOrNull() ?: (88f * scale).dp,
                                )
                                val minimumSchedule = minimumPrayerHeight * 2 + (100f * scale).dp
                                // Full expansion hides the schedule, so it must be
                                // allowed to fill the viewport, including the pager's
                                // 34dp heading and 8dp gap. Keep the compact budget
                                // separate so normal Home still fits its prayer rows.
                                val phoneMaximumInsight = (maxHeight - if (usesArtworkHome) 0.dp else 42.dp).coerceAtLeast(140.dp)
                                val phoneRestingInsight = minOf(
                                    portraitInsightHeight,
                                    maxHeight - minimumSchedule - 100.dp,
                                )
                                    .coerceAtLeast(96.dp)
                                val sectionGap = if (expandedInsightPage != null) 2.dp else 8.dp
                                val collapseLocation = (showAllPrayers && windowLayout.prayerColumns < 3) || homeLocationNeedsCollapse(
                                    insightExpanded = expandedInsightPage != null,
                                    availableHeight = (maxHeight - phoneInsightHeight - sectionGap * 3 - 4.dp).value,
                                    prayerSectionMinimumHeight = minimumSchedule.value,
                                    fullLocationHeight = 58f,
                                )
                                  val scheduleHeight = (maxHeight - phoneInsightHeight -
                                      (if (showAllPrayers) 0.dp else phoneLocationHeight) -
                                      sectionGap * 3 - 4.dp).coerceAtLeast(0.dp)
                                  // Captured for the scrolling column below: its content
                                  // lambda leaves the BoxWithConstraints receiver scope.
                                  val phoneViewportWidth = maxWidth - windowLayout.gutter.dp * 2
                                  val readingListWidth = minOf(maxWidth, windowLayout.contentWidth.dp + 32.dp)
                                  val feedScheme = androidx.compose.material3.darkColorScheme(
                                      primary = MaterialTheme.colorScheme.primaryContainer,
                                      background = homeFeed.background,
                                      surface = homeFeed.primarySurface,
                                  )
                                  if (desktopHome) {
                                      suspend fun loadDashboardReadings(more: Boolean) {
                                          HomePageReflections.prepareReadings(
                                              today, coverPage, readingContext,
                                              modelAvailable = homeModelInstalled == true, more = more,
                                              awaitIdle = { awaitHomeLayoutIdle { homeScrolling.value || inlineReadingOpen } },
                                          )
                                      }
                                      LaunchedEffect(today, coverPage, readingContext, homeModelInstalled) {
                                          loadDashboardReadings(more = false)
                                      }
                                      DesktopHome(
                                          onToggleSky = { previewSky = !previewSky },
                                          valleySky = valleySky,
                                          prayerClock = { modifier ->
                                              HomePrayerClock(day.slots, prayerTimeZone, modifier, dashboard = true)
                                          },
                                          page = coverPage,
                                          onPageChange = { coverPage = it },
                                          skyInformation = coverSkyInformation.copy(
                                              nextPrayerClock = day.slots.firstOrNull { it.name == day.nextPrayer }
                                                  ?.let { "${it.scheduleTime} ${it.schedulePeriod}" },
                                          ),
                                          currentPrayer = day.currentPrayer.orEmpty(),
                                          nextPrayer = day.nextPrayer.orEmpty(),
                                          countdown = day.countdown,
                                          prayerAlert = nextPrayerState,
                                          salahStatus = {
                                              DetectedPrayerStatus(salah.detectionSources, today, prayerTimeZone)
                                          },
                                          readingSurah = coverReadingSurah.nameEnglish,
                                          readingSurahNumber = coverReadingSurah.number,
                                          profileLabel = homeAccountGreetingLabel(familyAccount(), contentStore.profile().displayName),
                                          onOpenSearch = { searchController?.open() ?: onOpenSearch() },
                                          onOpenSettings = onOpenSettings,
                                          onOpenProfile = { showProfileSheet = true },
                                          onOpenInsight = ::openHomeInsight,
                                          onOpenQibla = onOpenQibla,
                                          onScrollingChange = { homeScrolling.value = it },
                                          readingCount = HomePageReflections.readings[coverPage].orEmpty().size,
                                          onLoadMore = { loadDashboardReadings(more = true) },
                                          schedule = { columns, rowHeight ->
                                              PrayerScheduleSection(
                                                  day = day, offsets = offsets, showAllPrayers = true,
                                                  onToggleExpanded = {}, onAdjustPrayer = onAdjustPrayer,
                                                  isTuning = isTuningSchedule, onToggleTuning = { isTuningSchedule = !isTuningSchedule },
                                                  notifications = notifications,
                                                  onTogglePrayerNotification = onTogglePrayerNotification,
                                                  onTogglePrayerAdhan = onTogglePrayerAdhan,
                                                  onAdhanVolumeChange = onAdhanVolumeChange,
                                                  onOpenAdhanVolume = { prayer, volume -> activeAdhanVolume = prayer to volume },
                                                  showExpandControl = false, compact = rowHeight < 112.dp, columns = columns,
                                                  dashboard = true,
                                                  cardMinHeight = maxOf(rowHeight, prayerContentHeights.values.maxOrNull() ?: 0.dp),
                                                  onMinimumCardHeightChange = { name, height -> prayerContentHeights[name] = height },
                                                  modifier = Modifier.fillMaxWidth().testTag("home-prayer-schedule"),
                                              )
                                          },
                                          reflection = {
                                              Surface(
                                                  onClick = ::openReflection,
                                                  modifier = Modifier.fillMaxWidth().testTag("desktop-home-reflection"),
                                                  color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .48f),
                                                  shape = RoundedCornerShape(16.dp),
                                              ) {
                                                  Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                                      HomeReflectionContent(
                                                          page = coverPage,
                                                          evidence = homeReflectionEvidence[coverPage],
                                                          readingSurahNumber = coverReadingSurah.number,
                                                          modifier = Modifier.weight(1f),
                                                      )
                                                      Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                  }
                                              }
                                          },
                                          readings = { columns, isScrolling ->
                                              HomeReadingRecommendations(
                                                  desktopColumns = columns,
                                                  isScrolling = isScrolling,
                                                  onReadingExpandedChange = { inlineReadingOpen = it },
                                                  day = today,
                                                  page = coverPage,
                                                  cards = HomePageReflections.readings[coverPage].orEmpty(),
                                                  preparing = HomePageReflections.loadingReadings[coverPage] == true,
                                                  showModelDownload = homeModelInstalled == false,
                                                  modifier = Modifier.fillMaxWidth().testTag("home-further-reading"),
                                                  onOpen = ::openReading,
                                              )
                                          },
                                          location = {
                                              val locationLine = listOfNotNull(
                                                  if (isLocating) "Locating…" else placeName.takeIf { it.isNotBlank() },
                                                  day.temperatureCelsius?.let { "${it.toInt()}°C" },
                                                  day.conditionLabel.takeIf { it.isNotBlank() },
                                              ).joinToString("  ·  ")
                                              Text(locationLine.ifBlank { "Set location" },
                                                  modifier = Modifier.testTag("home-location-weather").clickable(onClick = onRefresh)
                                                      .padding(vertical = 4.dp),
                                                  color = Color.White.copy(alpha = .92f), maxLines = 1,
                                                  overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                          },
                                      )
                                  } else MaterialTheme(colorScheme = feedScheme, typography = homeTypography(MaterialTheme.typography)) {
                                  val renderPrayerSchedule: @Composable (Boolean?) -> Unit = { morphExpanded ->
                                      val scheduleLayout = homePrayerScheduleLayout(
                                          scheduleHeight.value,
                                          showAllPrayers,
                                          day.dashboardSlots().size,
                                          scale,
                                          prayerContentHeights.values.maxOrNull()?.value ?: 0f,
                                      )
                                      PrayerScheduleSection(
                                          morphExpanded = morphExpanded,
                                          onDarkFeed = usesArtworkHome,
                                          modifier = Modifier.width(windowLayout.contentWidth.dp).testTag("home-prayer-schedule"),
                                          day = day,
                                          offsets = offsets,
                                          showAllPrayers = showAllPrayers,
                                          onToggleExpanded = { showAllPrayers = !showAllPrayers },
                                          onAdjustPrayer = onAdjustPrayer,
                                          onTogglePrayerAdhan = onTogglePrayerAdhan,
                                          onAdhanVolumeChange = onAdhanVolumeChange,
                                          onOpenAdhanVolume = { name, volume ->
                                              activeAdhanVolume = name to volume
                                          },
                                          isTuning = isTuningSchedule,
                                          onToggleTuning = { isTuningSchedule = !isTuningSchedule },
                                          notifications = notifications,
                                          onTogglePrayerNotification = onTogglePrayerNotification,
                                          showExpandControl = true,
                                          compact = true,
                                          columns = windowLayout.prayerColumns,
                                          cardMinHeight = scheduleLayout.rowHeight.dp,
                                          onMinimumCardHeightChange = { name, height ->
                                              if (prayerContentHeights[name] != height) {
                                                  prayerContentHeights[name] = height
                                              }
                                          },
                                          collapsedRows = scheduleLayout.rows,
                                          showFooterLocationPin = !usesArtworkHome && collapseLocation,
                                          onFooterLocationClick = {
                                              if (showAllPrayers) showAllPrayers = false else onRefresh()
                                          },
                                      )
                                  }

                                  val minimumFeedHeight = if (showHomeCover && navigationOverlaysArtwork)
                                      maxHeight else 0.dp
                                  Column(
                                      modifier = Modifier.fillMaxSize()
                                          .testTag("home-artwork-feed")
                                          .clipToBounds()
                                          .onGloballyPositioned { prayerViewportTopInWindow = it.positionInWindow().y }
                                          .nestedScroll(prayerCollapseConnection)
                                          .verticalScroll(homePortraitScroll)
                                          .heightIn(min = minimumFeedHeight)
                                          .padding(
                                              start = windowLayout.gutter.dp,
                                              end = windowLayout.gutter.dp,
                                              bottom = if (navigationOverlaysArtwork) bottomNavigationClearance + 12.dp else 0.dp,
                                          ),
                                      horizontalAlignment = Alignment.CenterHorizontally,
                                      verticalArrangement = Arrangement.spacedBy(sectionGap),
                                  ) {
                                      // The insight reader slot, Android home order: it
                                      // takes over the top of the feed when a cover page
                                      // or rail card opens it, and collapses back to zero
                                      // otherwise. The collapsed container reports zero
                                      // height, which keeps the schedule budget in sync.
                                      // Landscape phones keep the carousel in flow — the
                                      // cover is a portrait composition.
                                      AnimatedVisibility(
                                          visible = isPagerRevealed || !usesArtworkHome,
                                          enter = expandVertically(
                                              animationSpec = tween(
                                                  durationMillis = 420,
                                                  easing = FastOutSlowInEasing,
                                              ),
                                          ) + fadeIn(animationSpec = tween(durationMillis = 280)),
                                          exit = shrinkVertically(
                                              animationSpec = tween(
                                                  durationMillis = 360,
                                                  easing = FastOutSlowInEasing,
                                              ),
                                          ) + fadeOut(animationSpec = tween(durationMillis = 180)),
                                          // The reader supplies its own text insets.
                                          modifier = Modifier
                                              .align(Alignment.CenterHorizontally)
                                              .requiredWidth(windowLayout.readerWidth.dp)
                                              .testTag("home-insight-reader")
                                              .onSizeChanged {
                                                  phoneInsightHeight = with(phoneDensity) { it.height.toDp() }
                                              },
                                      ) {
                                          renderInsightPager(
                                              phoneRestingInsight,
                                              usesArtworkHome,
                                              null,
                                              phoneMaximumInsight,
                                              coverExpandRequest,
                                              coverPage,
                                          )
                                      }
                                      // The swipeable cover copy, full-bleed over the
                                      // fixed backdrop: requiredWidth overflows the feed
                                      // gutters symmetrically and the outer column clips
                                      // at the screen bounds.
                                      AnimatedVisibility(
                                          visible = !isPagerRevealed,
                                          modifier = Modifier
                                              .align(Alignment.CenterHorizontally)
                                              .requiredWidth(phoneViewportWidth + windowLayout.gutter.dp * 2)
                                              .height(phoneCoverSlotHeight)
                                              .testTag("home-artwork-cover")
                                              .onSizeChanged {
                                                  homeCoverHeightPx.intValue = it.height
                                              }
                                              .clipToBounds(),
                                      ) {
                                          ImmersiveHomeCover(
                                              skyDisc = valleySky,
                                              skyScrollOffset = { homePortraitScroll.value },
                                              onToggleSky = { previewSky = !previewSky },
                                              catState = catState,
                                              lake = prayerLake,
                                              panorama = haramPanorama,
                                              onCaptionHeight = { coverCaptionHeightPx.intValue = it },
                                              prayerClock = { modifier ->
                                              HomePrayerClock(day.slots, prayerTimeZone, modifier)
                                          },
                                              selectedPage = coverPage,
                                              isDarkTheme = homeIsDark,
                                              useNightArtwork = coverNightArtwork,
                                              nextPrayerName = day.nextPrayer.orEmpty(),
                                              nextPrayerCountdown = day.countdown,
                                              currentPrayerName = day.currentPrayer.orEmpty(),
                                              readingSurahName = coverReadingSurah.nameEnglish,
                                              readingSurahNumber = coverReadingSurah.number,
                                              onSelectionChanged = { coverPage = it },
                                              skyInformation = coverSkyInformation,
                                              skyScene = coverSkyScene,
                                              onScrollPositionChanged = {
                                                  coverScrollPosition.floatValue = it
                                              },
                                              onOpen = ::openHomeInsight,
                                          )
                                      }
                                      if (!isPagerRevealed) {
                                          HomeReflectionPrompt(
                                               modifier = Modifier.width(windowLayout.contentWidth.dp)
                                                   .onGloballyPositioned { prayerArrowTopInWindow = it.positionInWindow().y },
                                               onCoverHeightMeasured = { homeReflectionHeight = with(phoneDensity) { it.toDp() } },
                                              focusedPage = coverPage,
                                              scrollPosition = coverScrollPosition.floatValue,
                                              generatedInsights = homeReflectionEvidence,
                                              exploreExpanded = exploreExpanded,
                                              onExploreToggle = { exploreExpanded = !exploreExpanded },
                                              exploreContent = {
                                                  if (usesArtworkHome) {
                                                      Box(Modifier.onSizeChanged {
                                                          prayerRevealHeight = with(phoneDensity) { it.height.toDp() }
                                                      }) { renderPrayerSchedule(exploreExpanded) }
                                                  } else {
                                                      HomeArtworkRail(focusedPage = coverPage, useNightArtwork = coverNightArtwork,
                                                          bottomClearance = 96.dp, expanded = exploreExpanded,
                                                          onExpandedChange = { exploreExpanded = it }) { card, _ -> openHomeInsight(card.page) }
                                                  }
                                              },
                                              readingSurahNumber = coverReadingSurah.number,
                                              onSwipePage = { coverPage = it },
                                              onDarkCover = true,
                                              onClick = ::openReflection,
                                          )
                                          HomeReadingRecommendations(
                                              day = today,
                                              page = coverPage,
                                              isScrolling = { homePortraitScroll.isScrollInProgress },
                                              onReadingExpandedChange = { inlineReadingOpen = it },
                                              cards = HomePageReflections.readings[coverPage].orEmpty(),
                                              preparing = HomePageReflections.loadingReadings[coverPage] == true,
                                              showModelDownload = homeModelInstalled == false,
                                              modifier = Modifier.requiredWidth(readingListWidth)
                                                  .testTag("home-further-reading"),
                                              onOpen = ::openReading,
                                          )
                                      }
                                    if (!isInsightImmersive) {
                                        if (!usesArtworkHome) renderPrayerSchedule(null)
                                        if (minimumFeedHeight > 0.dp) Spacer(Modifier.weight(1f))
                                        // Keep location in normal flow directly below
                                        // the reduced schedule while resizing.
                                        AnimatedVisibility(
                                            modifier = Modifier.requiredWidth(
                                                if (usesArtworkHome) readingListWidth else windowLayout.contentWidth.dp,
                                            ).onSizeChanged {
                                                phoneLocationHeight = with(phoneDensity) { it.height.toDp() }
                                            },
                                            visible = usesArtworkHome || !collapseLocation,
                                            enter = expandVertically(
                                                animationSpec = tween(
                                                    durationMillis = 840,
                                                    easing = FastOutSlowInEasing,
                                                ),
                                            ) + fadeIn(animationSpec = tween(durationMillis = 280)),
                                            exit = shrinkVertically(
                                                animationSpec = tween(
                                                    durationMillis = 680,
                                                    easing = FastOutSlowInEasing,
                                                ),
                                            ) + fadeOut(animationSpec = tween(durationMillis = 180)),
                                        ) {
                                            LocationWeatherRow(
                                                modifier = Modifier.testTag("home-location-weather"),
                                                placeName = placeName,
                                                temperatureCelsius = day.temperatureCelsius,
                                                conditionLabel = day.conditionLabel,
                                                isLocating = isLocating,
                                                compact = false,
                                                onRefresh = onRefresh,
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                    }
                                }
                            }
                            }
                    }

                    // The header overlays the cover artwork, Android-home
                    // style: status-bar padded, fixed above the backdrop, and
                    // it fades away as the feed scrolls or a reader opens.
                    if (usesArtworkHome) {
                        val headerFadeDistancePx = with(LocalDensity.current) { 96.dp.toPx() }
                        val headerVisibility = if (isPagerRevealed) 0f else
                            (1f - homePortraitScroll.value / headerFadeDistancePx)
                                .coerceIn(0f, 1f)
                        AnimatedVisibility(
                            visible = showHomeCover,
                            enter = fadeIn(tween(durationMillis = 320, easing = FastOutSlowInEasing)),
                            exit = fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .widthIn(max = windowLayout.headerWidth.dp + windowLayout.gutter.dp * 2)
                                .fillMaxWidth()
                                .graphicsLayer { alpha = headerVisibility }
                                .windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
                                )
                                // The banner consumes the top safe inset. Keep
                                // a separate gap so the header clears its curve.
                                .padding(start = windowLayout.gutter.dp, end = windowLayout.gutter.dp, top = 12.dp),
                        ) {
                            PrayerHomeHeader(
                                lightHeaderInk = homeCoverHeaderUsesLightText(coverPage, coverNightArtwork),
                                greeting = homeAccountGreetingLabel(familyAccount(), contentStore.profile().displayName),
                                supportingTexts = listOfNotNull(
                                    HomeHeaderDetail("${today.dayOfMonth} ${today.month.name.lowercase().replaceFirstChar { it.uppercase() }}, ${today.year}", HomeHeaderDetailKind.Calendar),
                                    homeHeaderLocation(placeName, homeCountryName, homeCountryCode)
                                        .takeIf(String::isNotBlank)?.let { HomeHeaderDetail(it, HomeHeaderDetailKind.Location) },
                                    day.temperatureCelsius?.let { HomeHeaderDetail("${it.toInt()}°C · ${day.currentPrayer.orEmpty()}", HomeHeaderDetailKind.Weather) }),
                                onOpenSettings = onOpenSettings,
                                onOpenProfile = onOpenProfile,
                                onOpenSearch = { searchController?.open() ?: onOpenSearch() },
                                searchTerm = day.nextPrayer ?: day.currentPrayer,
                                onVoiceTap = { searchController?.openVoice() },
                                onShowProfile = { showProfileSheet = true },
                                searchController = searchController,
                                onOpenFamily = onOpenFamilyAccount,
                                onArtwork = true,
                                entranceAlreadyPlayed = homeHeaderEntrancePlayed,
                                onEntranceStarted = { homeHeaderEntrancePlayed = true },
                            )
                        }
                    }

                    // The search overlay itself lives at the NAV level
                    // (SharedSearchOverlay above every destination), so the
                    // home no longer renders a private copy.

                    // UIKit-backed per-prayer volume HUD. Hardware volume keys
                    // update the selected prayer while this native slider is open.
                    activeAdhanVolume?.let { active ->
                        val (prayerName, volume) = active
                        androidx.compose.runtime.key(prayerName) {
                            val capture = remember {
                                com.starception.submission.shared.voice.SystemVolumeCapture()
                            }
                            androidx.compose.runtime.DisposableEffect(prayerName) {
                                capture.start { percent ->
                                    onAdhanVolumeChange(prayerName, percent)
                                    activeAdhanVolume = prayerName to percent
                                }
                                onDispose { capture.stop() }
                            }
                            LaunchedEffect(prayerName, volume) {
                                kotlinx.coroutines.delay(2_400)
                                activeAdhanVolume = null
                            }
                            NativePrayerVolumeController(
                                prayerName = prayerName,
                                volume = volume,
                                onVolumeChange = { next ->
                                    onAdhanVolumeChange(prayerName, next)
                                    activeAdhanVolume = prayerName to next
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 116.dp)
                                    .zIndex(6f),
                            )
                        }
                    }

                    if (LocalShowBottomNavigation.current && !isInsightImmersive) {
                        if (useSideNavigation) {
                            FloatingSideBar(
                                items = SharedBottomBarItems,
                                selectedIndex = selectedBottomIndex,
                                onSelect = onSelectBottom,
                                modifier = Modifier.align(Alignment.CenterStart),
                            )
                        } else {
                            FloatingBottomBar(
                                items = SharedBottomBarItems,
                                selectedIndex = selectedBottomIndex,
                                onSelect = onSelectBottom,
                                // The floating voice button is voice SEARCH — the same
                                // shared surface as the header mic, matching Android.
                                onVoiceTap = { searchController?.openVoice() },
                                nudge = deenlyNudge,
                                onNudgeAction = {
                                    deenlyNudge?.let(::performNudgeAction)
                                },
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showIslamicQuiz) {
        IslamicQuizDialog(onDismiss = { showIslamicQuiz = false })
    }
}

@Composable
private fun NativePrayerVolumeController(
    prayerName: String,
    volume: Int,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CupertinoTheme.colorScheme
    CupertinoSurface(
        shape = RoundedCornerShape(20.dp),
        color = colors.secondarySystemGroupedBackground,
        contentColor = colors.label,
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth().widthIn(max = 420.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CupertinoText(
                    text = "$prayerName adhan volume",
                    style = CupertinoTheme.typography.subhead,
                    fontWeight = FontWeight.SemiBold,
                )
                CupertinoText(
                    text = if (volume == 0) "Muted" else "$volume%",
                    style = CupertinoTheme.typography.subhead,
                    color = colors.secondaryLabel,
                )
            }
            CupertinoSliderNative(
                value = volume.toFloat(),
                onValueChange = { onVolumeChange(it.roundToInt().coerceIn(0, 100)) },
                valueRange = 0f..100f,
                steps = 99,
                modifier = Modifier.fillMaxWidth(),
            )
            CupertinoText(
                text = "Drag the slider or use the volume buttons",
                style = CupertinoTheme.typography.footnote,
                color = colors.secondaryLabel,
            )
        }
    }
}

@Composable
internal fun screenCanvasBrush(): Brush {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = colorScheme.background.luminance() < 0.5f
    return Brush.verticalGradient(homeScreenCanvasColors(colorScheme, isDarkTheme))
}

internal fun homeScreenCanvasColors(colorScheme: androidx.compose.material3.ColorScheme, dark: Boolean): List<Color> {
    return if (dark) {
        listOf(
            colorScheme.background,
            colorScheme.surface,
            colorScheme.primary.copy(alpha = 0.05f).compositeOver(colorScheme.surface),
            colorScheme.background,
        )
    } else {
        listOf(
            colorScheme.background,
            colorScheme.surfaceContainerLow,
            colorScheme.secondary.copy(alpha = 0.14f)
                .compositeOver(colorScheme.surfaceContainerLow),
        )
    }
}

@Composable
private fun PrayerHomeHeader(
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSearch: () -> Unit,
    searchTerm: String?,
    onVoiceTap: (() -> Unit)? = null,
    onShowProfile: () -> Unit = {},
    searchController: SharedSearchController? = null,
    onOpenFamily: (() -> Unit)? = null,
    onArtwork: Boolean = false,
    lightHeaderInk: Boolean = true,
    greeting: String = "Peace be upon you",
    supportingTexts: List<HomeHeaderDetail> = emptyList(),
    entranceAlreadyPlayed: Boolean = false,
    onEntranceStarted: () -> Unit = {},
) {
    if (onArtwork) {
        Column {
        HomeArtworkHeader(
            signedIn = greeting != "Sign In",
            displayName = greeting.takeUnless { it == "Sign In" },
            supportingTexts = supportingTexts,
            ink = if (lightHeaderInk) Color.White else Color(0xFF101827),
            onDarkArtwork = lightHeaderInk,
            entranceAlreadyPlayed = entranceAlreadyPlayed,
            onEntranceStarted = onEntranceStarted,
            onProfileClick = onShowProfile,
            onSearchClick = onOpenSearch,
            onSettingsClick = onOpenSettings,
            modifier = Modifier.heightIn(min = 56.dp),
            guideHomeActions = true,
        )
        ForegroundPrayerEstimateLabel(if (lightHeaderInk) Color.White else Color(0xFF101827))
        }
        return
    }
    // In-place voice capture: the mic keeps the user on this page — the pill
    // hosts the listening wave, and the search page only opens when a final
    // transcript arrives.
    val inPlaceListening = searchController != null &&
        searchController.voiceActive && !searchController.active
    val pillListenProgress by animateFloatAsState(
        targetValue = if (inPlaceListening) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.7f,
            stiffness = Spring.StiffnessLow,
        ),
        label = "homeListenProgress",
    )
    val pillChromeAlpha = 1f - pillListenProgress
    val pillMicTint = if (inPlaceListening) {
        MaterialTheme.colorScheme.primary
    } else {
        androidx.compose.ui.graphics.Color.Unspecified
    }
    val pillMicTap: () -> Unit = {
        if (inPlaceListening) {
            searchController?.stopVoice()
        } else {
            onVoiceTap?.invoke()
        }
    }
    val pillSurfaceTap: () -> Unit = {
        if (inPlaceListening) {
            searchController?.stopVoice()
        } else {
            onOpenSearch()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .layout { measurable, constraints ->
                val bleed = 8.dp.roundToPx()
                val expanded = constraints.copy(
                    minWidth = constraints.minWidth + (bleed * 2),
                    maxWidth = constraints.maxWidth + (bleed * 2),
                )
                val placeable = measurable.measure(expanded)
                layout(constraints.maxWidth, placeable.height) {
                    placeable.placeRelative(-bleed, 0)
                }
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTapTarget(
            // Android's logged-out state uses its filled circular profile asset.
            icon = Icons.Filled.AccountCircle,
            contentDescription = "Open local profile",
            tint = if (onArtwork) Color.White else MaterialTheme.colorScheme.onBackground,
            visualSize = 34.dp,
            iconSize = 34.dp,
            showBackground = false,
            onClick = onShowProfile,
        )
        io.github.alexzhirkevich.cupertino.adaptive.AdaptiveWidget(
            material = {
                Surface(
                    onClick = pillSurfaceTap,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .appGuideAnchor(GuideSection.HOME.takeUnless { inPlaceListening }),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(propagateMinConstraints = true) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = if (onVoiceTap != null) 6.dp else 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = NiaIcons.Search,
                            contentDescription = null,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { alpha = pillChromeAlpha },
                        )
                        Text(
                            text = searchTerm?.let { "Search '$it'" } ?: "Search Quran, Hadith and more",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer { alpha = pillChromeAlpha },
                        )
                        if (onVoiceTap != null) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = pillMicTap),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = if (inPlaceListening) {
                                        "Stop voice search"
                                    } else {
                                        "Voice search"
                                    },
                                    tint = pillMicTint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    // Android's VoiceWaveOverlay: while the capture runs in
                    // place the chrome fades and the hill range rises here.
                    VoiceWave(
                        appearProgress = pillListenProgress,
                        modifier = Modifier.matchParentSize(),
                    )
                    }
                }
            },
            cupertino = {
                // Keep the search surface in the shared theme. The native
                // Cupertino search control can retain a light UIKit backing
                // view when the app forces dark mode.
                Surface(
                    onClick = pillSurfaceTap,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .appGuideAnchor(GuideSection.HOME.takeUnless { inPlaceListening }),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(propagateMinConstraints = true) {
                    Row(
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = if (onVoiceTap != null) 6.dp else 16.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = NiaIcons.Search,
                            contentDescription = null,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { alpha = pillChromeAlpha },
                        )
                        Text(
                            text = searchTerm?.let { "Search '$it'" } ?: "Search Quran, Hadith and more",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer { alpha = pillChromeAlpha },
                        )
                        if (onVoiceTap != null) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = pillMicTap),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = if (inPlaceListening) {
                                        "Stop voice search"
                                    } else {
                                        "Voice search"
                                    },
                                    tint = pillMicTint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    VoiceWave(
                        appearProgress = pillListenProgress,
                        modifier = Modifier.matchParentSize(),
                    )
                    }
                }
            },
        )
        Box(Modifier.size(48.dp).appGuideAnchor(GuideSection.SETTINGS).clip(CircleShape).background(
            if (onArtwork) Color.Black.copy(alpha = 0.32f) else Color.Transparent,
        )) {
            IconTapTarget(
                icon = Icons.Outlined.Settings,
                contentDescription = "Prayer settings",
                tint = if (onArtwork) Color.White else MaterialTheme.colorScheme.onBackground,
                visualSize = 44.dp,
                iconSize = 26.dp,
                showBackground = onArtwork,
                onClick = onOpenSettings,
            )
        }
    }
}

/** The SearchView overlay's scrollable suggestion list — Android's
 *  renderSuggestions sections: catalog names, full-text ayah and hadith
 *  matches, Fortress/Quranic duas, recent chips, and popular shortcuts. */
@Composable
internal fun SearchSuggestionsOverlayContent(
    query: String,
    onOpenSurah: (Int) -> Unit,
    onOpenBukhariBook: (Int) -> Unit,
    onOpenBukhariHadith: (Int) -> Unit,
    onOpenQuranicDua: (Int) -> Unit,
    onOpenFortressChapter: (Int) -> Unit,
    onOpenNews: (Int) -> Unit,
    onQuerySelected: (String) -> Unit,
    onRecordRecent: (String) -> Unit,
) {
    val trimmed = query.trim()
    val namedBukhari = remember(trimmed) { BukhariSearchReference.matchesQuery(trimmed) }
    var verifiedBukhari by remember(trimmed) { mutableStateOf(false) }
    val effectiveQuery = canonicalSearchQuery(trimmed)
    val expandedQueries = expandedSearchQueries(trimmed)
    val contentStore = remember { SharedContentStore() }
    val recents = remember { contentStore.recentSearches() }
    val newsRepository = remember { createSharedNewsRepository() }

    // Android's curated empty-state shortcuts, so the staples are one tap away.
    val popular = remember {
        listOf(
            SearchHighlight(
                "Ayatul Kursi",
                "آية الكرسي",
                2,
                255,
                "The Throne Verse — greatest verse in the Quran",
                "Protection",
            ),
            SearchHighlight("Al-Fatiha", "الفاتحة", 1, 1, "The Opening — essential prayer surah", "Prayer"),
            SearchHighlight("Ar-Rahman", "الرحمن", 55, 1, "The Most Merciful", "Mercy"),
            SearchHighlight("Surah Yasin", "يس", 36, 1, "The heart of the Quran", "Reflection"),
            SearchHighlight("Al-Kahf", "الكهف", 18, 1, "The Cave — recommended Friday reading", "Friday"),
            SearchHighlight("Al-Mulk", "الملك", 67, 1, "The Sovereignty", "Night"),
        )
    }

    // Catalog matches are synchronous; content searches run against the DBs.
    val catalog = remember(trimmed) {
        if (trimmed.isEmpty()) emptyList() else searchCatalog(effectiveQuery).take(4)
    }
    var verses by remember { mutableStateOf<List<QuranVerse>>(emptyList()) }
    var news by remember { mutableStateOf<List<SharedNewsResource>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    LaunchedEffect(trimmed) {
        if (trimmed.length < 2) {
            verses = emptyList()
            news = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        if (namedBukhari) {
            verifiedBukhari = try {
                com.starception.submission.shared.hadith.createSharedHadithRepository()
                    .getHadith(BukhariSearchReference.localId)
                    ?.let { BukhariSearchReference.verifies(it.id, it.arabic) } == true
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }
        news = runCatching {
            buildList {
                addAll(newsRepository.searchNewsByType(expandedQueries, "Dua", 6))
                addAll(newsRepository.searchNewsByType(expandedQueries, "Hadith", 8))
                addAll(newsRepository.searchNewsByType(expandedQueries, "Surah", 4))
            }.distinctBy(SharedNewsResource::id).filterNot {
                namedBukhari && it.url.startsWith("hadith-local://sahih_bukhari/")
            }
        }.getOrDefault(emptyList())
        runCatching {
            verses = createQuranVerseRepository().searchAyahs(effectiveQuery, 4)
        }
        isSearching = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
    ) {
        ReciterSearchResults(trimmed)
        if (trimmed.isEmpty()) {
            if (recents.isNotEmpty()) {
                SuggestionHeader("RECENT")
                SuggestionChips(
                    items = recents,
                    onClick = onQuerySelected,
                )
            }
            SuggestionHeader("POPULAR")
            SuggestionChips(
                items = popular.map { it.label },
                onClick = { label ->
                    onRecordRecent(label)
                    popular.firstOrNull { it.label == label }?.let {
                        onOpenSurah(it.surah)
                    }
                },
            )
            SuggestionHeader("SUGGESTED RESULTS")
            popular.forEach { suggestion ->
                val surah = QuranData.surahs.first { it.number == suggestion.surah }
                SuggestionRow(
                    badge = "${suggestion.surah}:${suggestion.ayah}",
                    title = suggestion.label,
                    arabic = suggestion.arabic.ifBlank { surah.nameArabic },
                    subtitle = suggestion.description,
                    tag = suggestion.category,
                    onClick = {
                        onRecordRecent(suggestion.label)
                        onOpenSurah(suggestion.surah)
                    },
                )
            }
        } else {
            if (verifiedBukhari) {
                SuggestionHeader("HADITH")
                SuggestionRow(
                    badge = "6306",
                    title = BukhariSearchReference.title,
                    subtitle = BukhariSearchReference.citation,
                    onClick = {
                        onRecordRecent(trimmed)
                        onOpenBukhariHadith(BukhariSearchReference.localId)
                    },
                )
            }
            if (catalog.isNotEmpty()) SuggestionHeader("SUGGESTED RESULTS")
            catalog.forEach { result ->
                when (result) {
                    is com.starception.submission.shared.content.CatalogResult.Quran -> {
                        SuggestionRow(
                            badge = "${result.surah.number}",
                            title = result.surah.nameEnglish,
                            arabic = result.surah.nameArabic,
                            tag = "Surah",
                            onClick = {
                                onRecordRecent(trimmed)
                                onOpenSurah(result.surah.number)
                            },
                        )
                    }
                    is com.starception.submission.shared.content.CatalogResult.Bukhari -> {
                        SuggestionRow(
                            badge = "${result.book.id}",
                            title = result.book.nameEnglish,
                            tag = "Hadith",
                            onClick = {
                                onRecordRecent(trimmed)
                                onOpenBukhariBook(result.book.id)
                            },
                        )
                    }
                }
            }
            if (news.isNotEmpty()) {
                listOf("Dua" to "DUAS", "Hadith" to "HADITHS", "Surah" to "SURAHS").forEach {
                        (type, heading) ->
                    val results = news.filter { displayNewsType(it.type) == type }
                    if (results.isNotEmpty()) {
                        SuggestionHeader(heading)
                        results.forEach { result ->
                            SuggestionRow(
                                badge = searchResultNumber(result),
                                title = result.title,
                                subtitle = result.source.takeIf(String::isNotBlank),
                                tag = type,
                                onClick = {
                                    onRecordRecent(trimmed)
                                    contentStore.markNewsViewed(result.id)
                                    onOpenNews(result.id)
                                },
                            )
                        }
                    }
                }
            }
            if (verses.isNotEmpty()) {
                SuggestionHeader("QURAN VERSES")
                verses.forEach { verse ->
                    SuggestionRow(
                        badge = "${verse.surahNumber}:${verse.numberInSurah}",
                        title = verse.arabicText,
                        titleArabic = true,
                        tag = "Quran",
                        onClick = {
                            onRecordRecent(trimmed)
                            onOpenSurah(verse.surahNumber)
                        },
                    )
                }
            }
            val noResults = !verifiedBukhari && catalog.isEmpty() && news.isEmpty() && verses.isEmpty()
            if (isSearching && noResults) {
                Text(
                    "Searching…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            } else if (noResults) {
                Text(
                    "No matches for \"$trimmed\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private fun searchResultNumber(news: SharedNewsResource): String =
    Regex("(?:Dua|Hadith|Surah)\\s+(\\d+)", RegexOption.IGNORE_CASE)
        .find(news.title)
        ?.groupValues
        ?.getOrNull(1)
        ?: news.id.toString()

private data class SearchHighlight(
    val label: String,
    val arabic: String,
    val surah: Int,
    val ayah: Int,
    val description: String,
    val category: String,
)

@Composable
private fun SuggestionHeader(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun SuggestionChips(items: List<String>, onClick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            Surface(
                onClick = { onClick(item) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ),
            ) {
                Text(
                    item,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SuggestionRow(
    badge: String,
    title: String,
    arabic: String? = null,
    subtitle: String? = null,
    tag: String? = null,
    titleArabic: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            .clickable { onClick() }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.width(48.dp),
        ) {
            Text(
                badge,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (titleArabic) TextAlign.End else null,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!arabic.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        arabic,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            AnimatedVisibility(
                visible = !subtitle.isNullOrBlank(),
                enter = fadeIn(tween(180)) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ),
                exit = fadeOut(tween(120)),
            ) {
                Text(
                    subtitle.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AnimatedVisibility(
            visible = !tag.isNullOrBlank(),
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMedium,
                ),
            ),
            exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.82f),
        ) {
            Row {
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        tag.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/** Android's ProfileSheet pattern: the avatar opens a sheet, not a page. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun HomeProfileSheet(
    familyAccount: String?,
    onOpenFamily: (() -> Unit)?,
    onOpenProfile: () -> Unit,
    onSelectSaved: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val store = remember { com.starception.submission.shared.content.SharedContentStore() }
    val profile = remember { store.profile() }
    androidx.compose.material3.ModalBottomSheet(
        sheetMaxWidth = readerSheetWidth(),
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    profile.displayName.trim().firstOrNull()?.uppercase() ?: "R",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                profile.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(20.dp))
            onOpenFamily?.let {
                com.starception.submission.feature.prayertimes.FamilyProfileEntry(familyAccount, it)
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.FilledTonalButton(
                    onClick = onSelectSaved,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(NiaIcons.Bookmark, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Saved")
                }
                androidx.compose.material3.FilledTonalButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Settings")
                }
            }
            Spacer(Modifier.height(10.dp))
            androidx.compose.material3.OutlinedButton(
                onClick = onOpenProfile,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open full profile")
            }
        }
    }
}

internal fun SharedPrayerDay.prayerAlertState(
    notifications: PrayerNotificationPreferences,
): PrayerAlertState {
    val prayers = slots.filterNot { it.name == "Sunrise" }
    currentPrayer
        ?.let { name -> prayers.firstOrNull { it.name == name } }
        ?.let { current ->
            val duration = notifications.getGoToMosqueDurationForPrayer(current.name)
            val elapsed = (nowMinute - (current.hour * 60 + current.minute))
                .mod(MINUTES_PER_DAY)
            val minutesLeft = duration - elapsed
            if (minutesLeft > 0) {
                return PrayerAlertState(
                    isActive = true,
                    prayerName = current.name,
                    phase = AlertPhase.GO_TO_MOSQUE,
                    countdownMinutes = minutesLeft,
                    totalMinutes = duration,
                    displayText = "${current.name} · Go now to mosque, ${minutesLeft}m left",
                )
            }
        }

    val next = nextPrayer
        ?.let { name -> prayers.firstOrNull { it.name == name } }
        ?: return PrayerAlertState()
    val minutesUntil = ((next.hour * 60 + next.minute) - nowMinute).mod(MINUTES_PER_DAY)
    val priorMinutes = notifications.getPriorMinutesForPrayer(next.name)
    if (minutesUntil !in 1..priorMinutes) {
        return PrayerAlertState()
    }

    return PrayerAlertState(
        isActive = true,
        prayerName = next.name,
        phase = AlertPhase.BEFORE_PRAYER,
        countdownMinutes = minutesUntil,
        totalMinutes = priorMinutes,
        displayText = "${next.name} in ${minutesUntil}m",
    )
}

private const val MINUTES_PER_DAY = 24 * 60

@Composable
private fun PrayerScheduleSection(
    day: SharedPrayerDay,
    offsets: PrayerTimeOffsets,
    showAllPrayers: Boolean,
    onToggleExpanded: () -> Unit,
    onAdjustPrayer: (prayer: String, delta: Int) -> Unit,
    isTuning: Boolean,
    onToggleTuning: () -> Unit,
    notifications: PrayerNotificationPreferences,
    onTogglePrayerNotification: (String) -> Unit,
    onTogglePrayerAdhan: (String) -> Unit,
    onAdhanVolumeChange: (String, Int) -> Unit = { _, _ -> },
    onOpenAdhanVolume: (String, Int) -> Unit = { _, _ -> },
    showExpandControl: Boolean,
    compact: Boolean,
    columns: Int = 2,
    cardMinHeight: Dp? = null,
    onMinimumCardHeightChange: (String, Dp) -> Unit = { _, _ -> },
    collapsedRows: Int = 2,
    showFooterLocationPin: Boolean = false,
    onFooterLocationClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onDarkFeed: Boolean = false,
    morphExpanded: Boolean? = null,
    showScheduleTitle: Boolean = true,
    dashboard: Boolean = false,
) {
    var revealedCard by remember { mutableStateOf<RevealedPrayerCard?>(null) }

    LaunchedEffect(isTuning) {
        if (!isTuning) revealedCard = null
    }

    val scheduleHeader: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = if (dashboard) 48.dp else 44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showScheduleTitle) Column(modifier = if (dashboard) Modifier.weight(1f) else Modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "Prayer times",
                    style = if (dashboard) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (onDarkFeed) Color.White else MaterialTheme.colorScheme.onBackground,
                )
                if (!dashboard) Text(
                    text = "Today's schedule",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (onDarkFeed) Color.White.copy(alpha = .7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!showScheduleTitle) Spacer(Modifier.weight(1f))
                // The button shrinks with the morph: "Done" is a short
                // confirmation, so it collapses to a compact pill instead
                // of wearing the wide "Tune schedule" footprint. A spring
                // hands velocity over if the user toggles mid-flight, in
                // step with the icon morph above.
                // The button shrinks horizontally with the morph: "Done" is
                // a short confirmation, so it collapses to a compact pill.
                // The height stays identical in both states — a pill that
                // also lost its height reads as a different control. The
                // spring hands velocity over if the user toggles mid-flight.
                val tuneButtonMinWidth by animateDpAsState(
                    targetValue = when {
                        isTuning || dashboard -> 88.dp
                        compact -> 126.dp
                        else -> 148.dp
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 550f,
                    ),
                    label = "tuneButtonWidth",
                )
                val tuneButtonMinHeight = if (compact) 40.dp else 44.dp
                Surface(
                    onClick = {
                        revealedCard = null
                        onToggleTuning()
                    },
                    shape = CircleShape,
                    color = if (isTuning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (isTuning) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier
                        .widthIn(min = tuneButtonMinWidth)
                        .heightIn(min = tuneButtonMinHeight)
                        .appGuideAnchor(GuideSection.PRAYER_SCHEDULE.takeUnless { isTuning }),
                ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (compact) 5.dp else 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 26.dp else 32.dp)
                            .clip(CircleShape)
                            .background(
                                if (isTuning) {
                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Same fade+scale morph as the bell <-> weather alert and
                        // the speaker/badge swaps on the tune tile.
                        androidx.compose.animation.AnimatedContent(
                            targetState = isTuning,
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
                            label = "tuneScheduleIconMorph",
                        ) { tuning ->
                            Icon(
                                imageVector = if (tuning) NiaIcons.Check else Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(if (compact) 16.dp else 18.dp),
                            )
                        }
                    }
                    // The label crossfades with the same fade+scale language
                    // as the icon instead of hard-swapping mid-shrink.
                    androidx.compose.animation.AnimatedContent(
                        targetState = isTuning,
                        transitionSpec = {
                            (
                                fadeIn(tween(180)) +
                                    scaleIn(
                                        initialScale = 0.86f,
                                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    )
                                ) togetherWith (
                                fadeOut(tween(140)) +
                                    scaleOut(
                                        targetScale = 0.9f,
                                        animationSpec = tween(170),
                                    )
                                )
                        },
                        label = "tuneScheduleLabelMorph",
                    ) { tuning ->
                        Text(
                            text = if (tuning) "Done" else if (dashboard) "Tune" else "Tune schedule",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
    val scheduleBody: @Composable () -> Unit = {

        // A desktop schedule always shows the full day in a stable order.
        val slots = if (dashboard) day.slots else day.dashboardSlots()
        val prayerRows = slots.chunked(columns.coerceIn(1, 3))
        // The first four prayers always stay visible; the rest sit behind the
        // Show All control, regardless of how many cards each row holds.
        val alwaysVisibleRows = collapsedRows.coerceAtLeast(1).coerceAtMost(prayerRows.size)
        prayerRows.take(alwaysVisibleRows).forEach { pair ->
            PrayerCardRow(
                slots = pair,
                columns = columns,
                offsets = offsets,
                onAdjustPrayer = onAdjustPrayer,
                isTuning = isTuning,
                revealedCard = revealedCard,
                onRevealChange = { revealedCard = it },
                notifications = notifications,
                onTogglePrayerNotification = onTogglePrayerNotification,
                onTogglePrayerAdhan = onTogglePrayerAdhan,
                onOpenAdhanVolume = onOpenAdhanVolume,
                compact = compact,
                cardMinHeight = cardMinHeight,
                onMinimumCardHeightChange = onMinimumCardHeightChange,
            )
        }
        if (prayerRows.size > alwaysVisibleRows) AnimatedVisibility(
            visible = showAllPrayers,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 840, easing = FastOutSlowInEasing),
            ) + fadeIn(animationSpec = tween(durationMillis = 280)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
            ) + fadeOut(animationSpec = tween(durationMillis = 180)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                prayerRows.drop(alwaysVisibleRows).forEach { pair ->
                    PrayerCardRow(
                        slots = pair,
                        columns = columns,
                        offsets = offsets,
                        onAdjustPrayer = onAdjustPrayer,
                        onTogglePrayerAdhan = onTogglePrayerAdhan,
                        isTuning = isTuning,
                        revealedCard = revealedCard,
                        onRevealChange = { revealedCard = it },
                        notifications = notifications,
                        onTogglePrayerNotification = onTogglePrayerNotification,
                        onOpenAdhanVolume = onOpenAdhanVolume,
                        compact = compact,
                        cardMinHeight = cardMinHeight,
                        onMinimumCardHeightChange = onMinimumCardHeightChange,
                    )
                }
            }
        }
        if (showExpandControl && prayerRows.size > alwaysVisibleRows) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 32.dp else 40.dp),
            ) {
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.align(Alignment.Center).height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = if (showAllPrayers) 180f else 0f },
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(if (showAllPrayers) "Show Less" else "Show All Prayers")
                }
                androidx.compose.animation.AnimatedContent(
                    targetState = showFooterLocationPin,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                    transitionSpec = {
                        fadeIn(tween(280)) + scaleIn(
                            initialScale = 0.72f,
                            animationSpec = tween(840, easing = FastOutSlowInEasing),
                        ) togetherWith fadeOut(tween(180)) + scaleOut(
                            targetScale = 0.72f,
                            animationSpec = tween(680, easing = FastOutSlowInEasing),
                        )
                    },
                    label = "locationPinMorph",
                ) { visible ->
                    if (visible) {
                        LocationPinButton(onClick = onFooterLocationClick ?: onToggleExpanded)
                    } else {
                        Spacer(Modifier.size(40.dp))
                    }
                }
            }
        }

    }
    if (morphExpanded != null) {
        PrayerScheduleReveal(
            expanded = morphExpanded,
            modifier = modifier,
            header = { Column(Modifier.fillMaxWidth().padding(top = 24.dp)) { scheduleHeader() } },
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scheduleBody()
            }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            scheduleHeader()
            scheduleBody()
        }
    }
}

internal val SharedPrayerSlot.scheduleTime: String
    get() = "${(hour % 12).takeUnless { it == 0 } ?: 12}:${minute.toString().padStart(2, '0')}"

internal val SharedPrayerSlot.schedulePeriod: String
    get() = if (hour < 12) "AM" else "PM"

@Composable
private fun PrayerCardRow(
    slots: List<SharedPrayerSlot>,
    columns: Int = 2,
    offsets: PrayerTimeOffsets,
    onAdjustPrayer: (prayer: String, delta: Int) -> Unit,
    isTuning: Boolean,
    revealedCard: RevealedPrayerCard?,
    onRevealChange: (RevealedPrayerCard?) -> Unit,
    notifications: PrayerNotificationPreferences,
    onTogglePrayerNotification: (String) -> Unit,
    onTogglePrayerAdhan: (String) -> Unit,
    onAdhanVolumeChange: (String, Int) -> Unit = { _, _ -> },
    onOpenAdhanVolume: (String, Int) -> Unit = { _, _ -> },
    compact: Boolean,
    cardMinHeight: Dp? = null,
    onMinimumCardHeightChange: (String, Dp) -> Unit = { _, _ -> },
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        slots.forEach { slot ->
            PrayerCard(
                slot = slot,
                offsetMinutes = offsets.getOffset(slot.name),
                onAdjust = { delta -> onAdjustPrayer(slot.name, delta) },
                isTuning = isTuning,
                revealedSide = revealedCard
                    ?.takeIf { it.prayerName == slot.name }
                    ?.side,
                onRevealChange = { side ->
                    onRevealChange(side?.let { RevealedPrayerCard(slot.name, it) })
                },
                notificationEnabled = notifications.isNotificationEnabledForPrayer(slot.name),
                onToggleNotification = { onTogglePrayerNotification(slot.name) },
                adhanEnabled = slot.name != "Sunrise" &&
                    notifications.isAdhanEnabledForPrayer(slot.name),
                onToggleAdhan = { onTogglePrayerAdhan(slot.name) },
                adhanVolume = notifications.getAdhanVolumeForPrayer(slot.name),
                onAdhanVolumeChange = { volume -> onAdhanVolumeChange(slot.name, volume) },
                onOpenAdhanVolume = onOpenAdhanVolume,
                compact = compact,
                minHeight = cardMinHeight,
                onMinimumHeightChange = { onMinimumCardHeightChange(slot.name, it) },
                modifier = Modifier.weight(1f).testTag("home-prayer-${slot.name}"),
            )
        }
        repeat((columns - slots.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun PrayerCard(
    slot: SharedPrayerSlot,
    offsetMinutes: Int,
    onAdjust: (Int) -> Unit,
    isTuning: Boolean,
    revealedSide: PrayerCardRevealSide?,
    onRevealChange: (PrayerCardRevealSide?) -> Unit,
    notificationEnabled: Boolean,
    onToggleNotification: () -> Unit,
    adhanEnabled: Boolean,
    onToggleAdhan: () -> Unit,
    adhanVolume: Int = 5,
    onAdhanVolumeChange: (Int) -> Unit = {},
    onOpenAdhanVolume: (String, Int) -> Unit = { _, _ -> },
    compact: Boolean,
    minHeight: Dp? = null,
    onMinimumHeightChange: (Dp) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val desktopControls = LocalNativeDesktopNavigation.current
    val accentColor = if (desktopControls) {
        if (slot.isNext) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    } else if (isDarkTheme) {
        when {
            slot.isCurrent -> MaterialTheme.colorScheme.tertiary
            slot.isNext -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.secondary
        }
    } else {
        when {
            slot.isCurrent -> PrayerReferenceRust
            slot.isNext -> PrayerReferenceBlue
            slot.name == "Sunrise" -> PrayerReferenceGold
            else -> PrayerReferenceSlate
        }
    }
    val container = if (desktopControls) {
        if (slot.isNext) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    } else if (isDarkTheme) {
        when {
            slot.isCurrent -> lerp(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.tertiary,
                0.12f,
            )
            slot.isNext -> lerp(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.primary,
                0.10f,
            )
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
    } else {
        when {
            slot.isCurrent -> lerp(PrayerReferenceCard, PrayerReferenceRust, 0.12f)
            slot.isNext -> lerp(PrayerReferenceCard, PrayerReferenceBlue, 0.11f)
            else -> PrayerReferenceCard
        }
    }
    val titleColor = when {
        desktopControls -> accentColor
        isDarkTheme -> MaterialTheme.colorScheme.onSurface
        else -> PrayerReferenceInk
    }
    val supportingColor = if (isDarkTheme) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        PrayerReferenceSlate
    }
    val displayTime = slot.scheduleTime
    val period = slot.schedulePeriod
    val offsetLabel = formatOffset(offsetMinutes).ifEmpty { "±0m" }
    val adjustWidth = 112.dp
    val resetWidth = 80.dp
    val density = LocalDensity.current
    val adjustWidthPx = with(density) { adjustWidth.toPx() }
    val resetWidthPx = with(density) { resetWidth.toPx() }
    var dragOffset by remember(slot.name) { mutableFloatStateOf(0f) }
    val restingOffset = when (revealedSide) {
        PrayerCardRevealSide.Adjust -> -adjustWidthPx
        PrayerCardRevealSide.Reset -> resetWidthPx
        null -> 0f
    }
    val animatedOffset by animateFloatAsState(
        targetValue = restingOffset + dragOffset,
        label = "${slot.name}SwipeOffset",
    )
    val cardShape = RoundedCornerShape(if (desktopControls) 16.dp else if (compact) 20.dp else 28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Fixed height: the card's reveal layers use fillMaxSize, which
            // would otherwise expand to any loose parent constraint.
            .height(minHeight ?: if (compact) 78.dp else 96.dp)
            .clip(cardShape),
        propagateMinConstraints = true,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = resetWidth, max = resetWidth)
                    .align(Alignment.CenterStart)
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .clickable(enabled = isTuning) {
                        onAdjust(-offsetMinutes)
                        onRevealChange(null)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Reset",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = adjustWidth, max = adjustWidth)
                    .align(Alignment.CenterEnd)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = isTuning) { onAdjust(-1) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Decrease ${slot.name} time",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(enabled = isTuning) { onAdjust(1) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Increase ${slot.name} time",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .pointerInput(slot.name, isTuning, revealedSide) {
                    if (!isTuning) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val threshold = when (revealedSide) {
                                PrayerCardRevealSide.Adjust -> adjustWidthPx * 0.25f
                                PrayerCardRevealSide.Reset -> resetWidthPx * 0.25f
                                null -> minOf(adjustWidthPx, resetWidthPx) * 0.25f
                            }
                            when {
                                revealedSide == PrayerCardRevealSide.Adjust &&
                                    dragOffset > threshold -> onRevealChange(null)
                                revealedSide == PrayerCardRevealSide.Reset &&
                                    dragOffset < -threshold -> onRevealChange(null)
                                revealedSide == null && dragOffset < -threshold ->
                                    onRevealChange(PrayerCardRevealSide.Adjust)
                                revealedSide == null && dragOffset > threshold ->
                                    onRevealChange(PrayerCardRevealSide.Reset)
                            }
                            dragOffset = 0f
                        },
                        onDragCancel = { dragOffset = 0f },
                    ) { _, dragAmount ->
                        dragOffset = when (revealedSide) {
                            PrayerCardRevealSide.Adjust ->
                                (dragOffset + dragAmount).coerceIn(0f, adjustWidthPx)
                            PrayerCardRevealSide.Reset ->
                                (dragOffset + dragAmount).coerceIn(-resetWidthPx, 0f)
                            null -> (dragOffset + dragAmount)
                                .coerceIn(-adjustWidthPx, resetWidthPx)
                        }
                    }
                }
                .combinedClickable(
                    enabled = isTuning,
                    onClickLabel = if (!desktopControls) null else if (revealedSide == null) {
                        "Adjust ${slot.name} time"
                    } else {
                        "Hide ${slot.name} controls"
                    },
                    onClick = {
                        if (revealedSide != null) onRevealChange(null)
                        else if (desktopControls) onRevealChange(PrayerCardRevealSide.Adjust)
                    },
                    onDoubleClick = {
                        onAdjust(-offsetMinutes)
                        onRevealChange(null)
                    },
                ),
            shape = cardShape,
            color = container,
            border = if (desktopControls) {
                BorderStroke(1.dp, if (slot.isNext) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            } else if (isDarkTheme) {
                BorderStroke(
                    width = 1.dp,
                    color = when {
                        slot.isCurrent -> accentColor.copy(alpha = 0.38f)
                        slot.isNext -> accentColor.copy(alpha = 0.32f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                    },
                )
            } else {
                null
            },
            tonalElevation = if (isDarkTheme) 1.dp else 0.dp,
        ) {
            PrayerTileContent(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (!desktopControls) drawCircle(
                            color = accentColor.copy(alpha = if (isDarkTheme) 0.13f else 0.065f),
                            radius = size.minDimension * 0.42f,
                            center = Offset(size.width * 0.96f, size.height * 0.98f),
                        )
                    }
                    .padding(
                        start = if (compact) 12.dp else 14.dp,
                        end = if (compact) 10.dp else 14.dp,
                        top = if (compact) 6.dp else 8.dp,
                        bottom = if (compact) 6.dp else 8.dp,
                    ),
                verticalPadding = if (compact) 12.dp else 16.dp,
                onMinimumHeightChange = onMinimumHeightChange,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = slot.name,
                            style = if (compact) {
                                MaterialTheme.typography.titleSmall
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (desktopControls && slot.isNext && !isTuning) {
                            Text("Next", style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold, color = accentColor)
                            Spacer(Modifier.size(4.dp))
                        }
                        if (slot.name != "Sunrise") {
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 28.dp else 32.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = isTuning, onClick = onToggleNotification),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.animation.AnimatedContent(
                                    targetState = notificationEnabled,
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
                                    label = "${slot.name}BellToggleMorph",
                                ) { bellEnabled ->
                                    FlaticonIcon(
                                        glyph = if (bellEnabled) {
                                            FlaticonIcons.NOTIFICATIONS_ACTIVE
                                        } else {
                                            FlaticonIcons.NOTIFICATIONS
                                        },
                                        contentDescription = if (bellEnabled) {
                                            "Disable ${slot.name} notification"
                                        } else {
                                            "Enable ${slot.name} notification"
                                        },
                                        tint = accentColor.copy(
                                            alpha = if (bellEnabled) 0.9f else 0.25f,
                                        ),
                                        fontSize = if (compact) 13.sp else 16.sp,
                                    )
                                }
                            }
                        }
                    }
                    // The Arabic/local prayer name rides under the English
                    // label in every card size — the compact 96dp expanded
                    // row and the 84dp Show All row both have room for it.
                    if (slot.localName.isNotEmpty()) {
                        Text(
                            text = slot.localName,
                            style = MaterialTheme.typography.bodySmall,
                            color = supportingColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = displayTime,
                            style = if (compact) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                        )
                        Spacer(Modifier.size(3.dp))
                        Text(
                            text = period,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = accentColor.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    // The offset badge spot: while tuning, it morphs into this
                    // prayer's adhan speaker toggle (mirroring the Android tile);
                    // outside tuning it is the "+Xm" offset badge.
                    androidx.compose.animation.AnimatedContent(
                        targetState = isTuning && slot.name != "Sunrise",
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
                            // iOS equivalent of Android's system volume bar: the
                            // tile cannot surface the OS volume HUD, so tapping
                            // the speaker opens an inline slider whose percent
                            // picks the pre-scaled adhan at scheduling.
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 28.dp else 32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        accentColor.copy(
                                            alpha = if (adhanVolume > 0) 0.12f else 0.04f,
                                        ),
                                    )
                                    .clickable { onOpenAdhanVolume(slot.name, adhanVolume) },
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.animation.AnimatedContent(
                                    targetState = adhanVolume > 0,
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
                                    label = "${slot.name}SpeakerToggleMorph",
                                ) { audible ->
                                    // The settings' on/mute flaticons — one set everywhere.
                                    androidx.compose.material3.Icon(
                                        painter = painterResource(
                                            if (audible) {
                                                ImageRes.drawable.flaticon_sound_14925297
                                            } else {
                                                ImageRes.drawable.flaticon_sound_14925198
                                            },
                                        ),
                                        contentDescription = if (audible) {
                                            "Adjust ${slot.name} adhan volume"
                                        } else {
                                            "${slot.name} adhan is muted — tap to raise the volume"
                                        },
                                        tint = accentColor.copy(alpha = if (audible) 0.9f else 0.45f),
                                        modifier = Modifier.size(if (compact) 15.dp else 18.dp),
                                    )
                                }
                            }
                        } else if (!desktopControls || offsetMinutes != 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.08f))
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = offsetLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accentColor.copy(alpha = 0.78f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A minus/plus control for nudging a prayer by a minute.
 *
 * The Android app does this with a long-press circular dial, which is a better
 * fit for a large adjustment. Steppers are the honest stand-in until that dial is
 * ported: they reach the same stored value, one minute at a time.
 */
@Composable
@OptIn(ExperimentalAdaptiveApi::class, ExperimentalCupertinoApi::class)
internal fun IconTapTarget(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    modifier: Modifier = Modifier,
    visualSize: Dp = 48.dp,
    iconSize: Dp = if (visualSize < 48.dp) 24.dp else 26.dp,
    showBackground: Boolean = true,
    onClick: () -> Unit,
) {
    AdaptiveWidget(
        material = {
            Box(
                modifier = modifier
                    .size(48.dp)
                    .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(visualSize)
                        .clip(CircleShape)
                        .background(if (showBackground) tint.copy(alpha = 0.08f) else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = tint,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        },
        cupertino = {
            CupertinoIconButton(
                onClick = onClick,
                modifier = modifier.size(48.dp),
                colors = plainButtonColors(),
            ) {
                CupertinoIcon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
            }
        },
    )
}

/**
 * Where the times are for, and what the sky is doing there.
 *
 * Sits below the schedule as on Android: it answers "where is this?", which only
 * matters once the times themselves have been read.
 */
@Composable
private fun LocationWeatherRow(
    placeName: String,
    temperatureCelsius: Double?,
    conditionLabel: String,
    isLocating: Boolean,
    compact: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (compact) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            LocationPinButton(onClick = onRefresh)
        }
        return
    }
    val placeParts = remember(placeName) { placeName.split(',', limit = 2).map(String::trim) }
    val placeTitle = placeParts.firstOrNull().orEmpty().ifEmpty { placeName }
    val placeDetail = placeParts.getOrNull(1).orEmpty()
    AdaptiveWidget(
        material = {
            Surface(
                onClick = onRefresh,
                modifier = modifier.fillMaxWidth().heightIn(min = 58.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)),
                shadowElevation = 0.dp,
            ) {
                LocationWeatherContent(
                    placeTitle = placeTitle,
                    placeDetail = placeDetail,
                    temperatureCelsius = temperatureCelsius,
                    conditionLabel = conditionLabel,
                    isLocating = isLocating,
                    cupertino = false,
                )
            }
        },
        cupertino = {
            CupertinoSurface(
                onClick = onRefresh,
                modifier = modifier.fillMaxWidth().heightIn(min = 58.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                LocationWeatherContent(
                    placeTitle = placeTitle,
                    placeDetail = placeDetail,
                    temperatureCelsius = temperatureCelsius,
                    conditionLabel = conditionLabel,
                    isLocating = isLocating,
                    cupertino = false,
                )
            }
        },
    )
}

@Composable
@OptIn(ExperimentalAdaptiveApi::class)
private fun LocationPinButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AdaptiveWidget(
        material = {
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = modifier.size(40.dp),
            ) {
                LocationMarkerArtwork(
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(9.dp),
                )
            }
        },
        cupertino = {
            val colors = CupertinoTheme.colorScheme
            CupertinoSurface(
                onClick = onClick,
                shape = CircleShape,
                color = colors.quaternarySystemFill,
                contentColor = colors.accent,
                modifier = modifier.size(40.dp),
            ) {
                LocationMarkerArtwork(
                    tint = colors.accent,
                    modifier = Modifier.padding(9.dp),
                )
            }
        },
    )
}

@Composable
private fun LocationWeatherContent(
    placeTitle: String,
    placeDetail: String,
    temperatureCelsius: Double?,
    conditionLabel: String,
    isLocating: Boolean,
    cupertino: Boolean,
) {
    val accent = if (cupertino) CupertinoTheme.colorScheme.accent else MaterialTheme.colorScheme.primary
    val primaryText = if (cupertino) CupertinoTheme.colorScheme.label else MaterialTheme.colorScheme.onSurface
    val secondaryText = if (cupertino) {
        CupertinoTheme.colorScheme.secondaryLabel
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LocationMarkerArtwork(
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.padding(start = 8.dp).weight(1f)) {
                    if (cupertino) {
                        CupertinoText(
                            text = if (isLocating) "$placeTitle · Locating" else placeTitle,
                            style = CupertinoTheme.typography.subhead,
                            fontWeight = FontWeight.Medium,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = if (isLocating) "$placeTitle · Locating" else placeTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 17.sp,
                            ),
                            fontWeight = FontWeight.Medium,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (placeDetail.isNotEmpty()) {
                        if (cupertino) {
                            CupertinoText(
                                text = placeDetail,
                                style = CupertinoTheme.typography.footnote,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = placeDetail,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                ),
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            // Only shown once the forecast has arrived; an empty slot reads
            // better than a placeholder temperature that might be wrong.
            if (temperatureCelsius != null) {
                Spacer(Modifier.size(12.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(32.dp)
                        .background(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.2f to accent.copy(alpha = 0.06f),
                                0.5f to accent.copy(alpha = 0.30f),
                                0.8f to accent.copy(alpha = 0.06f),
                                1f to Color.Transparent,
                            ),
                            shape = RoundedCornerShape(50),
                        ),
                )
                Spacer(Modifier.size(12.dp))
                Icon(
                    imageVector = Icons.Outlined.Thermostat,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Column(
                    modifier = Modifier.padding(start = 6.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    if (cupertino) {
                        CupertinoText(
                            text = "${temperatureCelsius.toInt()}\u00B0C",
                            style = CupertinoTheme.typography.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText,
                        )
                    } else {
                        Text(
                            text = "${temperatureCelsius.toInt()}\u00B0C",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText,
                        )
                    }
                    if (conditionLabel.isNotEmpty()) {
                        if (cupertino) {
                            CupertinoText(
                                text = conditionLabel,
                                style = CupertinoTheme.typography.footnote,
                                color = secondaryText,
                            )
                        } else {
                            Text(
                                text = conditionLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = secondaryText.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        }
}
