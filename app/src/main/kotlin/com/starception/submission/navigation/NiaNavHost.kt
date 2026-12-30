/*
 * Copyright 2022 The Android Open Source Project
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

package com.starception.submission.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.composable
import androidx.navigation.compose.NavHost
import androidx.navigation.NavBackStackEntry
import com.starception.submission.MainActivityViewModel
import com.starception.submission.R
import com.starception.submission.core.designsystem.animation.NiaPageMotion
import com.starception.submission.core.designsystem.animation.NiaTransitions
import com.starception.submission.core.qurandatabase.QuranRepository
import com.starception.submission.feature.course.navigation.courseScreen
import com.starception.submission.feature.course.navigation.navigateToCourseDetail
import com.starception.submission.feature.dua.duaDetailScreen
import com.starception.submission.feature.dua.navigateToDuaDetail
import com.starception.submission.feature.hadith.bukhariBookScreen
import com.starception.submission.feature.hadith.hadithCollectionBookScreen
import com.starception.submission.feature.hadith.hadithDetailScreen
import com.starception.submission.feature.hadith.navigateToBukhariBook
import com.starception.submission.feature.hadith.navigateToBukhariBookPlayback
import com.starception.submission.feature.hadith.navigateToBukhariCollectionPlayback
import com.starception.submission.feature.hadith.navigateToHadithDetail
import com.starception.submission.feature.hadith.navigateToShamayelBook
import com.starception.submission.feature.hadith.navigateToShamayelBookPlayback
import com.starception.submission.feature.hadith.navigateToShamayelCollectionPlayback
import com.starception.submission.feature.hadith.shamayelBookScreen
import com.starception.submission.feature.hadith.navigateToHadithCollectionBook
import com.starception.submission.feature.hadith.navigateToHadithCollectionBook
import com.starception.submission.feature.hadith.navigateToHadithCollectionBookPlayback
import com.starception.submission.feature.hadith.navigateToHadithCollectionPlayback
import com.starception.submission.ml.HadithBookCategorizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.starception.submission.feature.prayertimes.navigation.PrayerTimesRoute
import com.starception.submission.feature.prayertimes.navigation.prayerTimesScreen
import com.starception.submission.feature.salah.datacollection.navigateToSalahDataCollection
import com.starception.submission.feature.salah.datacollection.navigateToSalahLiveRecording
import com.starception.submission.feature.salah.datacollection.navigateToSalahPrayerReview
import com.starception.submission.feature.salah.datacollection.salahDataCollectionScreen
import com.starception.submission.feature.salah.datacollection.salahLiveRecordingScreen
import com.starception.submission.feature.salah.datacollection.salahPrayerReviewScreen
import com.starception.submission.feature.search.SearchNote
import com.starception.submission.feature.search.navigation.searchScreen
import com.starception.submission.feature.surah.navigation.navigateToSurah
import com.starception.submission.feature.surah.navigation.surahScreen
import com.starception.submission.feature.topic.navigation.navigateToTopic
import com.starception.submission.feature.topic.navigation.topicScreen
import com.starception.submission.core.model.data.GeneratedHadithBooks
import com.starception.submission.navigation.TopLevelDestination.INTERESTS
import com.starception.submission.settings.navigation.settingsScreen
import com.starception.submission.ui.NiaAppState
import com.starception.submission.ui.bookmarks2pane.bookmarksListDetailScreen
import com.starception.submission.ui.foryou2pane.forYouListDetailScreen
import com.starception.submission.ui.interests2pane.interestsListDetailScreen

/**
 * Top-level navigation graph. Navigation is organized as explained at
 * https://d.android.com/jetpack/compose/nav-adaptive
 *
 * The navigation graph defined in this file defines the different top level routes. Navigation
 * within each route is handled using state and Back Handlers.
 */
@Composable
fun NiaNavHost(
    appState: NiaAppState,
    onShowSnackbar: suspend (String, String?) -> Boolean,
    modifier: Modifier = Modifier,
    onTopAppBarActionClick: () -> Unit = {},
    mainViewModel: MainActivityViewModel? = null,
    deepLinkCourseId: String? = null,
) {
    val navController = appState.navController
    val context = LocalContext.current
    val recategorizeScope = androidx.compose.runtime.rememberCoroutineScope()
    val quranRepository = remember { QuranRepository(context) }

    val assistantEntry by com.starception.submission.voice.assistant.AssistantEntryBus.pending.collectAsStateWithLifecycle()
    LaunchedEffect(assistantEntry) {
        assistantEntry?.takeIf { !it.routed }?.let {
            appState.navigateToTopLevelDestination(TopLevelDestination.HOME)
            com.starception.submission.voice.assistant.AssistantEntryBus.routed(it)
        }
    }

    // A tap on the Daily Reminder widget lands here. MainActivity reads the hadith or dua
    // off the launch intent and posts it; this is the first place in the tree that holds a
    // NavController, so it is where the tap can finally be acted on.
    //
    // The bus buffers one request, which matters because the usual case is a cold start:
    // MainActivity posts during onCreate, well before this composable exists to collect.
    val widgetTarget by com.starception.submission.widget.WidgetNavigationBus.pending
        .collectAsStateWithLifecycle()
    LaunchedEffect(widgetTarget) {
        when (val target = widgetTarget) {
            null -> Unit

            com.starception.submission.widget.WidgetNavigationTarget.Search -> {
                appState.navigateToSearch()
                com.starception.submission.widget.WidgetNavigationBus.consumed(target)
            }
            com.starception.submission.widget.WidgetNavigationTarget.Settings -> {
                navController.navigate(com.starception.submission.settings.navigation.SettingsRoute)
                com.starception.submission.widget.WidgetNavigationBus.consumed(target)
            }

            is com.starception.submission.widget.WidgetNavigationTarget.AppTab -> {
                appState.navigateToTopLevelDestination(target.destination)
                com.starception.submission.widget.WidgetNavigationBus.consumed(target)
            }

            is com.starception.submission.widget.WidgetNavigationTarget.Hadith -> {
                navController.navigateToHadithDetail(
                    collectionName = target.collectionName.ifBlank { "Sahih Bukhari" },
                    hadithNumber = target.hadithNumber,
                    databaseFile = target.databaseFile,
                )
                com.starception.submission.widget.WidgetNavigationBus.consumed(target)
            }

            is com.starception.submission.widget.WidgetNavigationTarget.Surah -> {
                navController.navigateToSurah(
                    surahNumber = target.surahNumber,
                    scrollToAyah = target.ayahNumber,
                )
                com.starception.submission.widget.WidgetNavigationBus.consumed(target)
            }

            is com.starception.submission.widget.WidgetNavigationTarget.Dua -> {
                navController.navigateToDuaDetail(
                    title = target.title,
                    content = target.content,
                    duaNumber = target.duaNumber,
                )
                com.starception.submission.widget.WidgetNavigationBus.consumed(target)
            }
        }
    }
    // Home renders its own PullToSyncContainer instead of the app-level one, so it needs
    // the same fallback to AppTaskProgressBus — otherwise a long non-download task
    // (e.g. preparing guided voice) loses its banner the moment the user opens Home.
    val homeTaskProgress by com.starception.submission.ui.AppTaskProgressBus.state
        .collectAsStateWithLifecycle()
    // Collected unconditionally: gating a collectAsState on a flag that flips at runtime
    // tears down and re-subscribes the collector every time it changes.
    val homeIsDownloading = if (mainViewModel != null) {
        val isDownloading by mainViewModel.isContentDownloading.collectAsStateWithLifecycle()
        isDownloading
    } else {
        false
    }
    val homeCdnProgress = if (mainViewModel != null) {
        val downloadProgress by mainViewModel.contentDownloadProgress.collectAsStateWithLifecycle()
        downloadProgress
    } else {
        0f
    }
    val homeCdnLabel = if (mainViewModel != null) {
        val label by mainViewModel.contentDownloadLabel.collectAsStateWithLifecycle()
        label
    } else {
        ""
    }
    val homeDownloadProgress = if (homeIsDownloading) homeCdnProgress else homeTaskProgress?.progress ?: 0f
    val homeDownloadLabel = if (homeIsDownloading) homeCdnLabel else homeTaskProgress?.label.orEmpty()
    val homeMediaState = if (mainViewModel != null) {
        val state by mainViewModel.globalMedia.bannerState.collectAsStateWithLifecycle()
        state
    } else {
        com.starception.submission.media.MediaControllerUiState()
    }
    val homePrayerAlertOverride = if (mainViewModel != null) {
        val override by mainViewModel.prayerAlertState.collectAsStateWithLifecycle()
        override
    } else {
        com.starception.submission.feature.prayertimes.wobble.PrayerAlertState()
    }
    val homeForbiddenPrayerTime = if (mainViewModel != null) {
        val warning by mainViewModel.forbiddenPrayerTimeState.collectAsStateWithLifecycle()
        warning
    } else {
        com.starception.submission.feature.prayertimes.wobble.ForbiddenPrayerTimeState()
    }
    val homeAutoMarkedPrayerFeedback = if (mainViewModel != null) {
        val feedback by mainViewModel.autoMarkedPrayerFeedback.collectAsStateWithLifecycle()
        feedback
    } else {
        null
    }
    val homeIsSyncing = if (mainViewModel != null) {
        val s by mainViewModel.isSyncing.collectAsStateWithLifecycle()
        s
    } else {
        false
    }
    val homeTtsPreparing = if (mainViewModel != null) {
        val p by mainViewModel.isTtsPreparing.collectAsStateWithLifecycle()
        p
    } else {
        false
    }
    // Home renders its own PullToSyncContainer, so the offline banner must be routed
    // here (the app-level container suppresses it on Home to avoid a double top inset).
    val homeIsOffline by appState.isOffline.collectAsStateWithLifecycle()
    val homeOfflineText = stringResource(R.string.not_connected)

    // Handle deep link for course
    var deepLinkHandled by remember { mutableStateOf(false) }
    LaunchedEffect(deepLinkCourseId) {
        if (deepLinkCourseId != null && !deepLinkHandled) {
            deepLinkHandled = true
            // Navigate to course detail after a short delay to ensure NavHost is ready
            kotlinx.coroutines.delay(300)
            navController.navigateToCourseDetail(deepLinkCourseId)
        }
    }

    // SearchView tap-target callbacks reach every top-level scaffold via this
    // CompositionLocal so we don't thread the same 4 lambdas through each
    // 2-pane wrapper. Defined once around the NavHost so all routes share them.
    val searchNavCallbacks = com.starception.submission.ui.SearchNavCallbacks(
        onTopicClick = navController::navigateToTopic,
        onNewsClick = { userNewsResource ->
            // Route by article type like the For You feed does: surah articles
            // open the Surah reader, hadith articles the Hadith detail; only
            // actual dua articles fall through to the Dua detail pager.
            val surahNumber = com.starception.submission.core.ui.extractSurahNumber(
                title = userNewsResource.title,
                url = userNewsResource.url,
                type = userNewsResource.type,
            )
            val hadithInfo = com.starception.submission.core.ui.extractHadithInfo(userNewsResource.url)
            when {
                surahNumber != null -> {
                    navController.navigateToSurah(surahNumber, userNewsResource.id)
                }
                hadithInfo != null -> {
                    val (databaseFile, hadithNumber) = hadithInfo
                    val collectionName = databaseFile.removeSuffix(".db")
                        .replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                }
                else -> {
                    val duaNumber = Regex("Dua (\\d+)").find(userNewsResource.title)
                        ?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("#(\\d+)").find(userNewsResource.title)
                            ?.groupValues?.get(1)?.toIntOrNull()
                        ?: 1
                    navController.navigateToDuaDetail(
                        title = userNewsResource.title,
                        content = userNewsResource.content,
                        quranReference = null,
                        duaNumber = duaNumber,
                        newsResourceId = userNewsResource.id,
                        topicId = "",
                    )
                }
            }
        },
        onFortressDuaClick = navController::navigateToFortressDua,
        onQuranicDuaClick = { dua ->
            navController.navigateToDuaDetail(
                title = "Dua ${dua.duaNumber}: ${dua.title}",
                content = dua.translation ?: dua.explanation ?: "",
                quranReference = dua.surahReference,
                duaNumber = dua.duaNumber,
                newsResourceId = "",
                topicId = "",
            )
        },
        onBukhariHadithClick = { hadithNumber ->
            navController.navigateToHadithDetail(
                collectionName = "Sahih Bukhari",
                hadithNumber = hadithNumber,
                databaseFile = "sahih_bukhari.db",
            )
        },
        onVerseClick = { surah, ayah ->
            navController.navigateToSurah(surahNumber = surah, scrollToAyah = ayah)
        },
    )

    // Statting the 1.1 GB categorizer GGUF on the graph-builder/main thread
    // stalled every NiaNavHost graph rebuild (StrictMode logged ~2 s
    // DiskReadViolations); resolve it off-thread and refresh it periodically
    // so a completed download is still picked up.
    var hadithCategorizerReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            hadithCategorizerReady = withContext(Dispatchers.IO) {
                HadithBookCategorizer.isModelDownloaded(context)
            }
            delay(30_000L)
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        com.starception.submission.ui.LocalSearchNavCallbacks provides searchNavCallbacks,
    ) {
        NavHost(
            navController = navController,
            startDestination = PrayerTimesRoute,
            modifier = modifier,
            enterTransition = {
                if (initialState.isTopLevelRoute() && targetState.isTopLevelRoute()) {
                    NiaPageMotion.enter()
                } else {
                    NiaTransitions.detailEnter()
                }
            },
            exitTransition = {
                if (initialState.isTopLevelRoute() && targetState.isTopLevelRoute()) {
                    NiaPageMotion.exit()
                } else {
                    NiaTransitions.detailExit()
                }
            },
            popEnterTransition = {
                if (initialState.isTopLevelRoute() && targetState.isTopLevelRoute()) {
                    NiaPageMotion.enter()
                } else {
                    NiaTransitions.detailPopEnter()
                }
            },
            popExitTransition = {
                if (initialState.isTopLevelRoute() && targetState.isTopLevelRoute()) {
                    NiaPageMotion.exit()
                } else {
                    NiaTransitions.detailPopExit()
                }
            },
        ) {
            // ForYou two-pane layout (similar to Interests)
            forYouListDetailScreen(
                titleRes = TopLevelDestination.FOR_YOU.titleTextId,
                onSearchClick = { appState.navigateToSearch() },
                onSearchSubmit = { query -> appState.navigateToSearch(query) },
                onSettingsClick = onTopAppBarActionClick,
                onTopicClick = navController::navigateToTopic,
                onSurahClick = { surahNumber, newsResourceId -> navController.navigateToSurah(surahNumber, newsResourceId) },
                onDuaClick = { userNewsResource, topicId ->
                    // Extract dua number from title (e.g., "Quranic Dua 1:" or "Quranic Dua #1")
                    val duaNumber = Regex("Dua (\\d+)").find(userNewsResource.title)
                        ?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("#(\\d+)").find(userNewsResource.title)
                            ?.groupValues?.get(1)?.toIntOrNull()
                        ?: 1
                    navController.navigateToDuaDetail(
                        title = userNewsResource.title,
                        content = userNewsResource.content,
                        quranReference = null,
                        duaNumber = duaNumber,
                        newsResourceId = userNewsResource.id,
                        topicId = topicId,
                    )
                },
                onHadithClick = { databaseFile, hadithNumber ->
                    val collectionName = databaseFile.removeSuffix(".db")
                        .replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
                // Empty For You feed → switch to the Interests tab to follow topics.
                onBrowseTopicsClick = { appState.navigateToTopLevelDestination(INTERESTS) },
            )
            // Topic screen for ForYou
            topicScreen(
                showBackButton = true,
                onBackClick = navController::popBackStack,
                onTopicClick = navController::navigateToTopic,
                onSurahClick = { surahNumber, newsResourceId -> navController.navigateToSurah(surahNumber, newsResourceId) },
                onDuaClick = { userNewsResource, topicId ->
                    val duaNumber = Regex("#(\\d+)").find(userNewsResource.title)
                        ?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("Dua (\\d+)").find(userNewsResource.title)
                            ?.groupValues?.get(1)?.toIntOrNull()
                        ?: 1
                    navController.navigateToDuaDetail(
                        title = userNewsResource.title,
                        content = userNewsResource.content,
                        quranReference = null,
                        duaNumber = duaNumber,
                        newsResourceId = userNewsResource.id,
                        topicId = topicId,
                    )
                },
                onHadithClick = { databaseFile, hadithNumber ->
                    val collectionName = databaseFile.removeSuffix(".db")
                        .replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
                onBukhariBookClick = navController::navigateToBukhariBook,
                onBukhariBookPlayClick = navController::navigateToBukhariBookPlayback,
                onBukhariCollectionPlayClick = navController::navigateToBukhariCollectionPlayback,
                onShamayelBookClick = navController::navigateToShamayelBook,
                onShamayelBookPlayClick = navController::navigateToShamayelBookPlayback,
                onShamayelCollectionPlayClick = navController::navigateToShamayelCollectionPlayback,
                onHadithCollectionBookClick = navController::navigateToHadithCollectionBook,
                onHadithCollectionBookPlayClick = navController::navigateToHadithCollectionBookPlayback,
                onHadithCollectionPlayClick = navController::navigateToHadithCollectionPlayback,
                canRecategorizeHadithBooks = hadithCategorizerReady,
                onHadithCollectionRecategorize = { databaseFile ->
                    recategorizeScope.launch {
                        if (
                            HadithBookCategorizer(context).generateBooks(databaseFile) != null
                        ) {
                            GeneratedHadithBooks.notifyChanged()
                        }
                    }
                },
                // Show a download card under the header for downloadable Quran/Hadith topics.
                // whose database isn't downloaded yet.
                belowHeaderContent = { topic ->
                    com.starception.submission.download.TopicMissingContentCard(topic)
                },
            )
            // Dua detail screen for ForYou
            duaDetailScreen(
                onBackClick = navController::popBackStack,
                onNavigateToSurah = { surahNumber, ayahNumber ->
                    navController.navigateToSurah(surahNumber, scrollToAyah = ayahNumber)
                },
                isBookmarked = { newsResourceId ->
                    mainViewModel?.isNewsResourceBookmarked(newsResourceId) ?: false
                },
                onToggleBookmark = { newsResourceId ->
                    mainViewModel?.toggleNewsResourceBookmark(newsResourceId)
                },
                onTopicClick = navController::navigateToTopic,
                onHadithClick = { collectionName, hadithNumber, databaseFile ->
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
            )
            // Bookmarks two-pane layout (similar to ForYou)
            bookmarksListDetailScreen(
                titleRes = TopLevelDestination.BOOKMARKS.titleTextId,
                onSearchClick = { appState.navigateToSearch() },
                onSearchSubmit = { query -> appState.navigateToSearch(query) },
                onSettingsClick = onTopAppBarActionClick,
                onTopicClick = navController::navigateToTopic,
                onShowSnackbar = onShowSnackbar,
                onSurahClick = { surahNumber, newsResourceId -> navController.navigateToSurah(surahNumber, newsResourceId) },
                onDuaClick = { userNewsResource, topicId ->
                    // Extract dua number from title (e.g., "Quranic Dua 1:" or "Quranic Dua #1")
                    val duaNumber = Regex("Dua (\\d+)").find(userNewsResource.title)
                        ?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("#(\\d+)").find(userNewsResource.title)
                            ?.groupValues?.get(1)?.toIntOrNull()
                        ?: 1
                    navController.navigateToDuaDetail(
                        title = userNewsResource.title,
                        content = userNewsResource.content,
                        quranReference = null,
                        duaNumber = duaNumber,
                        newsResourceId = userNewsResource.id,
                        topicId = topicId,
                    )
                },
                onHadithClick = { databaseFile, hadithNumber ->
                    val collectionName = databaseFile.removeSuffix(".db")
                        .replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
            )
            searchScreen(
                onBackClick = navController::popBackStack,
                onInterestsClick = { appState.navigateToTopLevelDestination(INTERESTS) },
                onTopicClick = navController::navigateToTopic,
                onSurahClick = { surahNumber, newsResourceId -> navController.navigateToSurah(surahNumber, newsResourceId) },
                onDuaClick = { userNewsResource ->
                    val duaNumber = Regex("#(\\d+)").find(userNewsResource.title)
                        ?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("Dua (\\d+)").find(userNewsResource.title)
                            ?.groupValues?.get(1)?.toIntOrNull()
                        ?: 1
                    navController.navigateToDuaDetail(
                        title = userNewsResource.title,
                        content = userNewsResource.content,
                        quranReference = null,
                        duaNumber = duaNumber,
                        newsResourceId = userNewsResource.id,
                    )
                },
                onNoteClick = { surahNumber, ayahNumber ->
                    navController.navigateToSurah(surahNumber, scrollToAyah = ayahNumber)
                },
                searchNotes = { query ->
                    quranRepository.searchNotes(query).map { note ->
                        SearchNote(
                            id = note.id,
                            surahNumber = note.surahNumber,
                            ayahNumber = note.ayahNumber,
                            noteText = note.noteText,
                            updatedAt = note.updatedAt,
                        )
                    }
                },
            )
            interestsListDetailScreen(
                titleRes = TopLevelDestination.INTERESTS.titleTextId,
                onSearchClick = { appState.navigateToSearch() },
                onSearchSubmit = { query -> appState.navigateToSearch(query) },
                onSettingsClick = onTopAppBarActionClick,
                onSurahClick = { surahNumber, newsResourceId -> navController.navigateToSurah(surahNumber, newsResourceId) },
                onDuaClick = { userNewsResource, topicId ->
                    val duaNumber = Regex("#(\\d+)").find(userNewsResource.title)
                        ?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("Dua (\\d+)").find(userNewsResource.title)
                            ?.groupValues?.get(1)?.toIntOrNull()
                        ?: 1
                    navController.navigateToDuaDetail(
                        title = userNewsResource.title,
                        content = userNewsResource.content,
                        quranReference = null,
                        duaNumber = duaNumber,
                        newsResourceId = userNewsResource.id,
                        topicId = topicId,
                    )
                },
                onHadithClick = { databaseFile, hadithNumber ->
                    val collectionName = databaseFile.removeSuffix(".db")
                        .replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
                onBukhariBookClick = navController::navigateToBukhariBook,
                onBukhariBookPlayClick = navController::navigateToBukhariBookPlayback,
                onBukhariCollectionPlayClick = navController::navigateToBukhariCollectionPlayback,
                onShamayelBookClick = navController::navigateToShamayelBook,
                onShamayelBookPlayClick = navController::navigateToShamayelBookPlayback,
                onShamayelCollectionPlayClick = navController::navigateToShamayelCollectionPlayback,
                onHadithCollectionBookClick = navController::navigateToHadithCollectionBook,
                onHadithCollectionBookPlayClick = navController::navigateToHadithCollectionBookPlayback,
                onHadithCollectionPlayClick = navController::navigateToHadithCollectionPlayback,
                canRecategorizeHadithBooks = hadithCategorizerReady,
                onHadithCollectionRecategorize = { databaseFile ->
                    recategorizeScope.launch {
                        if (
                            HadithBookCategorizer(context).generateBooks(databaseFile) != null
                        ) {
                            GeneratedHadithBooks.notifyChanged()
                        }
                    }
                },
            )
            prayerTimesScreen(
                onSearchClick = { appState.navigateToSearch() },
                onSearchSubmit = { query -> appState.navigateToSearch(query) },
                onSettingsClick = onTopAppBarActionClick,
                onSurahClick = { surahNumber -> navController.navigateToSurah(surahNumber, null) },
                onSurahClickWithAyah = { surahNumber, ayahNumber -> navController.navigateToSurah(surahNumber, scrollToAyah = ayahNumber) },
                onHadithClick = { collectionName, databaseFile, hadithNumber ->
                    navController.navigateToHadithDetail(
                        collectionName = collectionName,
                        hadithNumber = hadithNumber,
                        databaseFile = databaseFile,
                    )
                },
                onFortressDuaClick = navController::navigateToFortressDua,
                onBukhariBookPlayClick = navController::navigateToBukhariBookPlayback,
                onShamayelBookPlayClick = navController::navigateToShamayelBookPlayback,
                onBukhariFeelingBlessedClick = {
                    navController.navigateToBukhariCollectionPlayback(shuffle = true)
                },
                onShamayelFeelingBlessedClick = {
                    navController.navigateToShamayelCollectionPlayback(shuffle = true)
                },
                onMediaSourceClick = { source -> navController.navigateToMediaSourceDetail(source) },
                downloadProgress = homeDownloadProgress,
                downloadLabel = homeDownloadLabel,
                mediaState = homeMediaState,
                mediaProgress = mainViewModel?.globalMedia?.playbackProgress,
                onMediaAction = { action -> mainViewModel?.globalMedia?.handleAction(action) },
                isTtsPreparing = homeTtsPreparing,
                onPrayerAlertChanged = { state -> mainViewModel?.updatePrayerAlert(state) },
                prayerAlertOverride = homePrayerAlertOverride,
                forbiddenPrayerTimeState = homeForbiddenPrayerTime,
                autoMarkedPrayerFeedback = homeAutoMarkedPrayerFeedback,
                isSyncingExternal = homeIsSyncing,
                onSetSyncing = { syncing -> mainViewModel?.setSyncing(syncing) },
                isOffline = homeIsOffline,
                offlineText = homeOfflineText,
            )
            composable<com.starception.submission.family.FamilyRoute> {
                com.starception.submission.family.FamilyScreen()
            }
            courseScreen(
                titleRes = TopLevelDestination.COURSE.titleTextId,
                onSearchClick = { appState.navigateToSearch() },
                onSearchSubmit = { query -> appState.navigateToSearch(query) },
                onSettingsClick = onTopAppBarActionClick,
                onSurahClick = { surahNumber -> navController.navigateToSurah(surahNumber, null) },
                onHadithClick = { databaseFile, hadithNumber ->
                    val collectionName = databaseFile.removeSuffix(".db")
                        .replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
                onCourseClick = { courseId ->
                    navController.navigateToCourseDetail(courseId)
                },
                onBackClick = navController::popBackStack,
            )
            // Surah screen accessible from Prayer Times (Noble Quran tile)
            surahScreen(
                onBackClick = navController::popBackStack,
                onTopicClick = navController::navigateToTopic,
                onNavigateToPreviousSurah = { currentSurahNumber ->
                    if (currentSurahNumber > 1) {
                        navController.popBackStack()
                        navController.navigateToSurah(currentSurahNumber - 1, null)
                    }
                },
                onNavigateToNextSurah = { currentSurahNumber ->
                    if (currentSurahNumber < 114) {
                        navController.popBackStack()
                        navController.navigateToSurah(currentSurahNumber + 1, null)
                    }
                },
            )
            // Unified Settings screen
            settingsScreen(
                onBackClick = navController::popBackStack,
                onNavigateToSalahDataCollection = navController::navigateToSalahDataCollection,
            )
            // Salah data collection screen (developer tool)
            salahDataCollectionScreen(
                onBackClick = navController::popBackStack,
                onNavigateToLiveRecording = navController::navigateToSalahLiveRecording,
                onNavigateToReview = { filePath ->
                    navController.navigateToSalahPrayerReview(filePath)
                },
            )
            // Live prayer recording screen
            salahLiveRecordingScreen(
                onNavigateToReview = { filePath ->
                    navController.navigateToSalahPrayerReview(filePath)
                },
                onBackClick = navController::popBackStack,
            )
            // Prayer review & labeling screen
            salahPrayerReviewScreen(
                onBackClick = navController::popBackStack,
            )
            bukhariBookScreen(
                onBackClick = navController::popBackStack,
                onHadithClick = { hadithNumber ->
                    navController.navigateToHadithDetail(
                        collectionName = "Sahih Bukhari",
                        hadithNumber = hadithNumber,
                        databaseFile = "sahih_bukhari.db",
                    )
                },
                onPlayAllClick = navController::navigateToBukhariBookPlayback,
            )
            shamayelBookScreen(
                onBackClick = navController::popBackStack,
                onHadithClick = { hadithNumber ->
                    navController.navigateToHadithDetail(
                        collectionName = "Shamai'l At-Tirmidhi",
                        hadithNumber = hadithNumber,
                        databaseFile = "shamayele_tirmidhi_complete.db",
                    )
                },
                onPlayAllClick = navController::navigateToShamayelBookPlayback,
            )
            // Book browser for every other registry collection (Muslim, Tirmidhi,
            // Abu Dawud, Nasa'i, Ibn Majah, Malik, Darimi, Ahmad, …)
            hadithCollectionBookScreen(
                onBackClick = navController::popBackStack,
                onHadithClick = { collectionName, hadithNumber, databaseFile ->
                    navController.navigateToHadithDetail(collectionName, hadithNumber, databaseFile)
                },
                onPlayAllClick = { databaseFile, bookId ->
                    navController.navigateToHadithCollectionBookPlayback(databaseFile, bookId)
                },
            )
            // Hadith detail screen
            hadithDetailScreen(
                onBackClick = navController::popBackStack,
                onNavigateToPreviousHadith = { collectionName, currentHadithNumber, databaseFile ->
                    if (currentHadithNumber > 1) {
                        // Replace the current hadith entry in a single navigate call so only
                        // the forward enter/exit transition plays (no chained pop+push jank).
                        navController.navigateToHadithDetail(
                            collectionName,
                            currentHadithNumber - 1,
                            databaseFile,
                            navOptions = androidx.navigation.navOptions {
                                popUpTo<com.starception.submission.feature.hadith.HadithDetailRoute> {
                                    inclusive = true
                                }
                            },
                        )
                    }
                },
                onNavigateToNextHadith = { collectionName, currentHadithNumber, databaseFile ->
                    navController.navigateToHadithDetail(
                        collectionName,
                        currentHadithNumber + 1,
                        databaseFile,
                        navOptions = androidx.navigation.navOptions {
                            popUpTo<com.starception.submission.feature.hadith.HadithDetailRoute> {
                                inclusive = true
                            }
                        },
                    )
                },
            )
        }
    }
}

private val topLevelRouteNames = TopLevelDestination.entries.mapNotNull { it.route.qualifiedName }

private fun NavBackStackEntry.isTopLevelRoute(): Boolean {
    val routeName = destination.route ?: return false
    return topLevelRouteNames.any(routeName::startsWith)
}

/** Opens the exact Fortress invocation in the Dua pager. */
private fun androidx.navigation.NavController.navigateToFortressDua(
    dua: com.starception.submission.core.duadatabase.Dua,
) {
    // The pager recognises the "{Chapter}: Dua N" title and resolves the
    // database invocation independently of its position in Quranic Duas.
    val chapter = dua.chapterTitle.ifBlank { "Dua" }
    // A blank chapterTitle still produces a "Dua: Dua N" string that looks like a Fortress
    // title to the pager but matches no row, so it silently lands on a Quranic dua of the
    // same number. Log the inputs so that case is identifiable rather than invisible.
    android.util.Log.d(
        "FortressNav",
        "chapterId=${dua.chapterId} chapterTitle='${dua.chapterTitle}' position=${dua.position} " +
            "-> title='$chapter: Dua ${dua.position}'",
    )
    navigateToDuaDetail(
        title = "$chapter: Dua ${dua.position}",
        content = dua.translation ?: dua.transliteration ?: "",
        quranReference = null,
        duaNumber = dua.position,
        newsResourceId = "",
        topicId = "",
    )
}

/**
 * Resolves the hadith database file for a playing collection's display name.
 *
 * The media mini-bar only knows the collection name the playback service
 * publishes ("Shamai'l At-Tirmidhi", "Sahih Muslim", …). Shama'il must match
 * before Tirmidhi because its display name contains both.
 */
internal fun hadithDatabaseFileForCollection(collectionName: String): String {
    val name = collectionName.lowercase()
    return when {
        "shamai" in name || "shamay" in name -> "shamayele_tirmidhi_complete.db"
        "bukhari" in name -> "sahih_bukhari.db"
        "muslim" in name -> "sahih_muslim.db"
        "abu dawud" in name || "abudawud" in name -> "sunan_abu_dawud.db"
        "nasa" in name -> "sunan_nasai.db"
        "ibn majah" in name || "ibnmajah" in name -> "sunan_ibn_majah.db"
        "muwatta" in name || "malik" in name -> "muwatta_malik.db"
        "musnad" in name || "ahmad" in name -> "musnad_ahmad.db"
        "darimi" in name -> "sunan_darimi.db"
        "tirmidhi" in name -> "sunan_tirmidhi.db"
        else -> "sahih_bukhari.db"
    }
}

/**
 * Opens the detail page for whatever the media mini-bar is playing — Quran
 * surah, hadith TTS, or a Fortress dua recitation. Shared by the app-level
 * PullToSyncContainer (NiaApp) and the Home screen's inner container.
 */
fun androidx.navigation.NavController.navigateToMediaSourceDetail(
    source: com.starception.submission.media.MediaSource,
) {
    when (source) {
        is com.starception.submission.media.MediaSource.Quran -> {
            navigateToSurah(source.surahIndex + 1)
        }
        is com.starception.submission.media.MediaSource.Tafsir -> navigateToSurah(source.surahNumber)
        is com.starception.submission.media.MediaSource.Hadith -> {
            // Play All / Feeling Blessed chains run from the playback service for
            // every collection now, so resolve the database file from the
            // published collection name instead of assuming Bukhari.
            navigateToHadithDetail(
                collectionName = source.collectionName,
                hadithNumber = source.hadithNumber,
                databaseFile = hadithDatabaseFileForCollection(source.collectionName),
            )
        }
        is com.starception.submission.media.MediaSource.Fortress -> {
            // Title is the "{Chapter}: Dua N" format the DuaDetail pager's
            // title-match fallback recognizes.
            val duaNumber = Regex("Dua (\\d+)").find(source.title)
                ?.groupValues?.get(1)?.toIntOrNull() ?: 1
            navigateToDuaDetail(
                title = source.title,
                content = "",
                quranReference = null,
                duaNumber = duaNumber,
                newsResourceId = "",
                topicId = "",
            )
        }
        else -> Unit
    }
}
