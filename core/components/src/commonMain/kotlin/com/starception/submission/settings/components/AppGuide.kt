package com.starception.submission.settings.components

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/** Stable IDs are also used by the native iOS Family screen. Visits never leave this device. */
enum class GuideSection(val label: String, val tip: String, val icon: ImageVector, val tipKey: String? = null) {
    HOME("Home", "Tap Search to find a surah, hadith, or dua.", Icons.Outlined.Search, tipKey = "HOME_SEARCH"),
    PRAYER_SCHEDULE("Prayer times", "Tap Tune schedule to adjust prayer times for your location.", Icons.Outlined.Tune),
    BOOKMARK("Reading", "Tap the bookmark to find this surah later in Saved.", Icons.Outlined.BookmarkBorder),
    READING("Reading", "Open Tafsir to see the explanation beside the ayah.", Icons.Outlined.MenuBook),
    SEARCH("Search", "Search by a name, a phrase or a topic.", Icons.Outlined.Search),
    FAMILY("Family", "Tap + to invite a family member. You can chat or call after they accept.", Icons.Outlined.FavoriteBorder, tipKey = "FAMILY_INVITE"),
    SAVED("Saved", "Tap the bookmark while reading. Find the surah here later.", Icons.Outlined.BookmarkBorder),
    RECITERS("Reciters", "Search by name, then tap Play to preview a reciter.", Icons.Outlined.Headphones),
    SETTINGS("Settings", "Tap Settings to change your theme, prayer preferences, or downloads.", Icons.Outlined.Settings, tipKey = "HOME_SETTINGS"),
}


interface AppGuideStore {
    fun visited(section: GuideSection): Boolean
    fun visit(section: GuideSection)
    fun tipSeen(section: GuideSection): Boolean
    fun markTipSeen(section: GuideSection)
    fun tipsEnabled(): Boolean
    fun setTipsEnabled(enabled: Boolean)
    fun resetTips()
}

@Composable expect fun rememberAppGuideStore(): AppGuideStore
@Composable internal expect fun AppGuideBackHandler(enabled: Boolean, onBack: () -> Unit)

val LocalAppGuideEnabled = staticCompositionLocalOf { true }
internal const val APP_GUIDE_TIP_PREFIX = "walkthrough_v2_seen_"

private object GuidePresentation {
    var owner by mutableStateOf<Any?>(null)
    var revision by mutableIntStateOf(0)
    var onControlActivated: ((GuideSection) -> Unit)? = null
}

fun recordAppGuideAction(section: GuideSection) {
    GuidePresentation.onControlActivated?.invoke(section)
}

internal fun restartAppGuide(store: AppGuideStore) {
    store.resetTips()
    store.setTipsEnabled(true)
    GuidePresentation.revision++
}

internal fun setAppGuideEnabled(store: AppGuideStore, enabled: Boolean) {
    store.setTipsEnabled(enabled)
    GuidePresentation.revision++
}

private val guideAnchors = mutableStateMapOf<Any, Pair<GuideSection, Rect>>()

fun Modifier.appGuideAnchor(section: GuideSection?): Modifier = if (section == null) this else composed {
    val key = remember(section) { Any() }
    DisposableEffect(key) { onDispose { guideAnchors.remove(key) } }
    Modifier.onGloballyPositioned { guideAnchors[key] = section to it.boundsInWindow() }
        .pointerInput(section) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var moved = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (change.changedToUpIgnoreConsumed()) {
                        if (!moved) recordAppGuideAction(section)
                        break
                    }
                    if (!change.pressed) break
                }
            }
        }
}

internal val GuideSection.guideTitle: String get() = when (this) {
    GuideSection.HOME -> "Find a reading"
    GuideSection.PRAYER_SCHEDULE -> "Prayer times"
    GuideSection.BOOKMARK -> "Save a surah"
    GuideSection.READING -> "Explore Tafsir"
    GuideSection.SEARCH -> "Search the app"
    GuideSection.FAMILY -> "Connect with family"
    GuideSection.SAVED -> "Your saved readings"
    GuideSection.RECITERS -> "Choose a reciter"
    GuideSection.SETTINGS -> "Your settings"
}

private fun guideSections(section: GuideSection?): List<GuideSection> = when (section) {
    GuideSection.HOME -> listOf(GuideSection.HOME, GuideSection.SETTINGS, GuideSection.PRAYER_SCHEDULE)
    GuideSection.READING -> listOf(GuideSection.READING, GuideSection.BOOKMARK)
    else -> listOfNotNull(section)
}

private class GuideSession {
    var steps by mutableStateOf<List<GuideSection>>(emptyList())
    var index by mutableIntStateOf(0)
    var refresh by mutableIntStateOf(0)
    val current: GuideSection? get() = steps.getOrNull(index)
}

/** Embedded readers record real use without covering the reading surface. */
@Composable
fun AppGuideRecordVisit(section: GuideSection, active: Boolean, store: AppGuideStore = rememberAppGuideStore()) {
    LaunchedEffect(section, active) { if (active) store.visit(section) }
}

/** Contextual, replayable walkthroughs. The highlighted control remains usable. */
@Composable
fun AppGuideHost(
    section: GuideSection?,
    enabled: Boolean = true,
    store: AppGuideStore = rememberAppGuideStore(),
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val allowed = enabled && LocalAppGuideEnabled.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val revision = GuidePresentation.revision
    val session = remember(section, store, revision) { GuideSession() }
    val owner = remember { Any() }
    val candidates = remember(section) { guideSections(section) }
    // The refresh counter invalidates plain preference reads after an explicit guide action.
    val unseen = remember(section, store, revision, session.refresh) { candidates.filterNot(store::tipSeen) }
    val windowSize = LocalWindowInfo.current.containerSize
    val window = Rect(0f, 0f, windowSize.width.toFloat(), windowSize.height.toFloat())
    val visibleAnchors = guideAnchors.values.filter { !it.second.isEmpty && it.second.overlaps(window) }
        .associate { it.first to it.second.intersect(window) }
    val pending = unseen.filter { it in visibleAnchors }
    val current = session.current
    val anchor = visibleAnchors[current]
    val tipsEnabled = store.tipsEnabled()

    fun claimPresentation() {
        GuidePresentation.owner = owner
        GuidePresentation.onControlActivated = { activated ->
            if (session.current == activated) {
                store.markTipSeen(activated)
                session.steps = emptyList()
                session.index = 0
                session.refresh++
                if (GuidePresentation.owner === owner) {
                    GuidePresentation.owner = null
                    GuidePresentation.onControlActivated = null
                }
            }
        }
    }
    LaunchedEffect(section, allowed, resumed) {
        if (section != null && allowed && resumed) store.visit(section)
    }
    DisposableEffect(session) {
        onDispose {
            if (GuidePresentation.owner === owner) {
                GuidePresentation.owner = null
                GuidePresentation.onControlActivated = null
            }
        }
    }
    LaunchedEffect(allowed, resumed, tipsEnabled, anchor != null) {
        if ((!allowed || !resumed || !tipsEnabled || current != null && anchor == null) && GuidePresentation.owner === owner) {
            GuidePresentation.owner = null
            GuidePresentation.onControlActivated = null
        }
        if (current != null && anchor == null) {
            session.steps = emptyList()
            session.index = 0
        }
    }
    LaunchedEffect(section, allowed, resumed, tipsEnabled, pending, current, anchor != null, GuidePresentation.owner) {
        if (!allowed || !resumed || !tipsEnabled || section == null) return@LaunchedEffect
        if (GuidePresentation.owner != null && GuidePresentation.owner !== owner) return@LaunchedEffect
        if (current != null) {
            if (anchor != null) claimPresentation()
        } else if (pending.isNotEmpty()) {
            delay(800)
            if (GuidePresentation.owner == null || GuidePresentation.owner === owner) {
                session.steps = pending
                session.index = 0
                claimPresentation()
            }
        }
    }
    fun finish(skip: Boolean) {
        (if (skip) candidates else listOfNotNull(session.current)).forEach(store::markTipSeen)
        session.steps = emptyList()
        session.index = 0
        session.refresh++
        if (GuidePresentation.owner === owner) {
            GuidePresentation.owner = null
            GuidePresentation.onControlActivated = null
        }
    }
    val showing = current != null && anchor != null && allowed && resumed && tipsEnabled && GuidePresentation.owner === owner
    AppGuideBackHandler(showing) { finish(skip = true) }
    if (showing) {
        AppGuideOverlay(
            section = requireNotNull(current),
            targetInWindow = requireNotNull(anchor),
            step = session.index,
            stepCount = session.steps.size,
            onBack = { if (session.index > 0) session.index-- },
            onNext = {
                session.current?.let(store::markTipSeen)
                if (session.index < session.steps.lastIndex) session.index++ else finish(skip = false)
            },
            onSkip = { finish(skip = true) },
            modifier = modifier,
        )
    }
}
