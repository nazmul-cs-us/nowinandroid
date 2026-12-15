package com.starception.submission.settings.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.starception.submission.download.AssetDownloadViewModel
import com.starception.submission.feature.quran.ReciterCatalog
import com.starception.submission.feature.quran.DEFAULT_RECITER_NAME
import com.starception.submission.feature.quran.ReciterChoiceRow
import com.starception.submission.feature.quran.ReciterPreviewButton
import com.starception.submission.feature.quran.ReciterDownloadManager
import com.starception.submission.feature.quran.ReciterGroup
import com.starception.submission.feature.quran.ReciterGroupFilters
import com.starception.submission.feature.quran.ReciterSelectionStore
import com.starception.submission.feature.quran.reciterGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings opens a dedicated library; the reader can embed the browser in its own sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReciterStorageSection(
    initiallyExpanded: Boolean = false,
    manageDownloads: Boolean = true,
    surahNumber: Int? = null,
    onReciterSelected: () -> Unit = {},
    sectionTitle: String = "Quran recitations",
    onPreviewStart: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (initiallyExpanded) {
        ReciterBrowser(manageDownloads, surahNumber, onReciterSelected, onPreviewStart, modifier)
        return
    }

    val context = LocalContext.current
    val store = remember(context) { ReciterSelectionStore(context) }
    val selection by store.selections.collectAsStateWithLifecycle(initialValue = store.current())
    val translationAudioSelected = store.hasTranslationAudioSelection()
    val manager = remember(context) { ReciterDownloadManager.get(context.applicationContext) }
    val revision by manager.changes.collectAsStateWithLifecycle()
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    val offlineReciters by produceState(emptyList<ReciterCatalog.Reciter>(), context, revision, showLibrary) {
        value = ReciterCatalog.offline(context)
    }
    val completedIds by produceState(emptySet<String>(), offlineReciters, revision) {
        value = withContext(Dispatchers.IO) {
            val savedIds = manager.localReciterIds()
            offlineReciters.filter { reciter ->
                if (reciter.id !in savedIds) return@filter false
                val status = manager.snapshot(reciter)
                status.totalSurahs > 0 && status.downloadedSurahs == status.totalSurahs
            }.map(ReciterCatalog.Reciter::id).toSet()
        }
    }
    val completedNames = offlineReciters.filter { it.id in completedIds }.map { it.name }.distinct()
    Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.clickable(role = Role.Button) { showLibrary = true }.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(sectionTitle, style = MaterialTheme.typography.titleSmall)
                Text(if (translationAudioSelected) DEFAULT_RECITER_NAME else selection.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (completedNames.isNotEmpty()) {
                    Text("Available offline: ${completedNames.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
    if (showLibrary) {
        ModalBottomSheet(onDismissRequest = { showLibrary = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (manageDownloads) "Reciters & offline audio" else "Choose reciter",
                        style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showLibrary = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close reciters")
                    }
                }
                ReciterBrowser(manageDownloads, surahNumber, onReciterSelected = {
                    if (!manageDownloads) showLibrary = false
                    onReciterSelected()
                }, onPreviewStart = onPreviewStart, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun ReciterBrowser(
    manageDownloads: Boolean,
    surahNumber: Int?,
    onReciterSelected: () -> Unit,
    onPreviewStart: () -> Unit,
    modifier: Modifier = Modifier,
    loadReciters: suspend (android.content.Context, Boolean) -> List<ReciterCatalog.Reciter> = { context, refresh ->
        ReciterCatalog.fetch(context, forceRefresh = refresh)
    },
    loadTimingCoverage: suspend (android.content.Context) -> Map<Int, Set<Int>>? = { context ->
        com.starception.submission.core.qurandatabase.QdcMirrorCatalog.get(context).timingCoverage()
    },
) {
    val context = LocalContext.current
    val manager = remember(context) { ReciterDownloadManager.get(context.applicationContext) }
    val revision by manager.changes.collectAsStateWithLifecycle()
    val offlineReciters by produceState(emptyList<ReciterCatalog.Reciter>(), context, revision) {
        value = ReciterCatalog.offline(context)
    }
    val store = remember(context) { ReciterSelectionStore(context) }
    val selection by store.selections.collectAsStateWithLifecycle(initialValue = store.current())
    val translationAudioSelected = store.hasTranslationAudioSelection()
    var reciters by remember { mutableStateOf<List<ReciterCatalog.Reciter>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<ReciterGroup?>(null) }
    var expandedReciterId by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var syncedOnly by rememberSaveable { mutableStateOf(false) }
    val timingCoverage by produceState<Map<Int, Set<Int>>?>(null, context, refresh) {
        value = withContext(Dispatchers.IO) {
            try { loadTimingCoverage(context) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { null }
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboard = { focusManager.clearFocus(); keyboard?.hide(); Unit }
    val preview = remember(context) { ReciterPreviewPlayer(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(preview, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) preview.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            preview.stop()
        }
    }
    LaunchedEffect(refresh) {
        loading = true
        error = null
        try {
            if (reciters.isEmpty()) reciters = (ReciterCatalog.offline(context) +
                ReciterCatalog.cached(context).orEmpty()).distinctBy(ReciterCatalog.Reciter::id)
            val latest = loadReciters(context, refresh > 0)
            reciters = (latest + ReciterCatalog.offline(context, latest)).distinctBy(ReciterCatalog.Reciter::id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Couldn’t load reciters. Check your connection and try again."
        } finally {
            loading = false
        }
    }
    val allReciters = remember(reciters, offlineReciters) {
        (reciters + offlineReciters).distinctBy(ReciterCatalog.Reciter::id)
    }
    val completedIds by produceState(emptySet<String>(), allReciters, revision) {
        value = withContext(Dispatchers.IO) {
            val savedIds = manager.localReciterIds()
            allReciters.filter { reciter ->
                if (reciter.id !in savedIds) return@filter false
                val status = manager.snapshot(reciter)
                status.totalSurahs > 0 && status.downloadedSurahs == status.totalSurahs
            }.map(ReciterCatalog.Reciter::id).toSet()
        }
    }
    val filtered = remember(allReciters, completedIds, offlineReciters, manageDownloads, surahNumber, query, group, selection.id, syncedOnly, timingCoverage) {
        com.starception.submission.feature.quran.distinctReciterRecordings(allReciters,
            id = { it.id }, name = { it.name }, server = { it.server }, style = { it.riwaya }, surahs = { it.surahs },
            selectedId = selection.id, downloadedIds = offlineReciters.mapTo(mutableSetOf()) { it.id })
            .filter { (com.starception.submission.feature.quran.hasCompleteQuran(it.surahs) ||
                (manageDownloads && offlineReciters.any { saved -> saved.id == it.id })) &&
                (surahNumber == null || surahNumber in it.surahs) &&
             (group == null || reciterGroup(it.name) == group) && ReciterCatalog.matchesSearch(it, query) &&
                 (!syncedOnly || com.starception.submission.feature.quran.reciterTimingSupport(it, timingCoverage, surahNumber).available) }
            .sortedWith(compareByDescending<ReciterCatalog.Reciter> { it.id in completedIds }
                .thenBy { it.name })
    }
    val defaultReciter = remember { ReciterCatalog.Reciter("default-cdn", "Mishary Rashid Al-Alafasy",
        "https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/", (1..114).toSet(), "Default recording · Hafs · Murattal") }
    val showDefault = !syncedOnly && (group == null || group == ReciterGroup.CONTEMPORARY) && ReciterCatalog.matchesSearch(defaultReciter, query)
    val savedIds = offlineReciters.mapTo(mutableSetOf()) { it.id }
    // Selecting a voice must not reorder rows or move the scroll anchor.
    val people = com.starception.submission.feature.quran.groupReciters(
        (if (showDefault) listOf(defaultReciter) else emptyList()) + filtered, { it.id }, { it.name })
        .sortedWith(compareByDescending<com.starception.submission.feature.quran.ReciterPerson<ReciterCatalog.Reciter>> { person -> person.recordings.any { com.starception.submission.feature.quran.hasCompleteQuran(it.surahs) } }
            .thenByDescending { person -> person.recordings.any { it.id in completedIds } }
            .thenBy { it.name })
    val downloadedCount = people.count { person -> person.recordings.any { com.starception.submission.feature.quran.hasCompleteQuran(it.surahs) } && person.recordings.any { it.id in completedIds } }
    val legacyStart = people.indexOfFirst { person -> person.recordings.none { com.starception.submission.feature.quran.hasCompleteQuran(it.surahs) } }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(query, group, syncedOnly) { listState.scrollToItem(0) }
    val selectReciter: (ReciterCatalog.Reciter) -> Unit = { reciter ->
        preview.stop(); dismissKeyboard()
        store.select(if (reciter.id == "default-cdn") null else reciter.copy(name = com.starception.submission.core.images.reciterDisplayName(reciter.name)))
        onReciterSelected()
    }

    // Only search is fixed. Filters and rows share the remaining viewport, even
    // at large font scales or when the keyboard leaves very little height.
    com.starception.submission.ui.AppGuideGlassLayer(modifier.fillMaxWidth().heightIn(max = 720.dp), guide = {
        com.starception.submission.settings.components.AppGuideHost(com.starception.submission.settings.components.GuideSection.RECITERS, modifier = Modifier.matchParentSize())
    }) {
        Column(Modifier.fillMaxWidth().heightIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextField(value = query, onValueChange = { preview.stop(); query = it },
                placeholder = { Text("Search reciters") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { preview.stop(); query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { dismissKeyboard() }),
                shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().appGuideAnchor(GuideSection.RECITERS), singleLine = true,
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().selectableGroup().testTag("reciter-list"), state = listState,
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Complete recordings · All 114 surahs", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ReciterGroupFilters(group) { preview.stop(); group = it; dismissKeyboard() }
                        FilterChip(selected = syncedOnly, onClick = { preview.stop(); syncedOnly = !syncedOnly; dismissKeyboard() },
                            label = { Text("Ayah-synced only") }, modifier = Modifier.testTag("ayah-sync-filter"))
                        if (syncedOnly) Text("Based on matching audio/timing pairs${if (surahNumber != null) " for this Surah" else ""}. Downloads are verified before use.",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (loading) item(key = "loading") {
                    LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Loading reciters" })
                }
                error?.let { message -> item(key = "error") {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { refresh++ }) { Text("Try again") }
                } }
                preview.error?.let { message -> item(key = "preview-error") {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } }
                if (!loading && filtered.isEmpty() && !showDefault) item(key = "empty") {
                    Text("No matching reciters", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { query = ""; group = null; syncedOnly = false }) { Text("Clear filters") }
                }
                if (downloadedCount > 0) item(key = "offline-heading") {
                    Text("Downloaded reciters", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                }
                itemsIndexed(people, key = { _, person -> person.key }) { index, person ->
                    if (index == legacyStart) Text("Previously saved partial recordings", style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    if (index == downloadedCount && downloadedCount > 0 && index != legacyStart) {
                        Text("More reciters", style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    }
                    com.starception.submission.feature.quran.ReciterRecordingChooser(person,
                        id = { it.id }, style = { it.riwaya }, preferredId = selection.id ?: "default-cdn", savedIds = savedIds,
                        subtitle = { com.starception.submission.feature.quran.reciterTimingSupport(it, timingCoverage, surahNumber).label + " · " + (if (!com.starception.submission.feature.quran.hasCompleteQuran(it.surahs)) "Saved partial recording · " else "") + (if (it.id in completedIds) "Available offline · " else if (it.id in savedIds) "Some audio saved · " else "") + "${it.surahs.size} surahs" },
                        onChange = { preview.stop(); expandedReciterId = null; if (!manageDownloads) selectReciter(it) }) { recording ->
                        val reciter = recording.copy(name = person.name)
                        val timing = com.starception.submission.feature.quran.reciterTimingSupport(reciter, timingCoverage, surahNumber)
                        val completeCatalog = com.starception.submission.feature.quran.hasCompleteQuran(reciter.surahs)
                        if (!completeCatalog) Text("Previously saved · ${reciter.surahs.size} of 114 surahs available",
                            Modifier.padding(start = 72.dp, end = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.labelSmall)
                        if (reciter.id == "default-cdn") {
                            // The default row and the ayah-synced source share the same
                            // reciter name, so the row must state which mode is active
                            // and that tapping it returns to standard audio.
                            ReciterChoiceRow(name = person.name,
                                description = when {
                                    !translationAudioSelected && selection.matchedAudio ->
                                        "Ayah-synced recitation · tap for standard audio"
                                    manageDownloads -> "Default · Downloads in Audio"
                                    else -> "Standard audio · no ayah highlighting"
                                },
                                selected = !translationAudioSelected && selection.id == null,
                                onPreview = { dismissKeyboard(); preview.toggle("default-cdn",
                                    "https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/${surahNumber ?: 1}.mp3", onPreviewStart) },
                                previewing = preview.activeId == "default-cdn", previewLoading = preview.activeId == "default-cdn" && preview.loading,
                                onSelect = { selectReciter(reciter) })
                        } else {
                            val onPreview = {
                                dismissKeyboard()
                                val sample = surahNumber ?: reciter.surahs.minOrNull() ?: 1
                                val source = ReciterCatalog.previewUrl(context, reciter, sample)
                                if (source != null) preview.toggle(reciter.id, source, onPreviewStart)
                                else android.widget.Toast.makeText(context, "Connect to preview this recording.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            if (manageDownloads) {
                                val status by produceState(ReciterDownloadManager.DownloadStatus(totalSurahs = reciter.surahs.size), reciter.id) {
                                    withContext(Dispatchers.IO) { manager.observe(reciter).collect { value = it } }
                                }
                                val expanded = expandedReciterId == reciter.id
                                ReciterLibraryRow(reciter, status, !translationAudioSelected && selection.id == reciter.id, expanded,
                                    onSelect = { selectReciter(reciter) }, onToggleDownloads = {
                                        dismissKeyboard()
                                        expandedReciterId = if (expanded) null else reciter.id
                                        if (completeCatalog && !expanded && shouldStartReciterDownload(status, expanded)) manager.download(reciter)
                                    }, onDownload = { manager.download(reciter) }, onCancel = { manager.cancel(reciter.id) },
                                    onRemove = { if (preview.activeId == reciter.id) preview.stop(); manager.delete(reciter) },
                                    onPreview = onPreview, previewing = preview.activeId == reciter.id,
                                    previewLoading = preview.activeId == reciter.id && preview.loading,
                                     selectionEnabled = completeCatalog, allowDownload = completeCatalog,
                                     timingSupport = timing)
                            } else {
                                 ReciterChoiceRow(name = person.name,
                                    description = (if (reciter.id in completedIds) "Available offline · " else "") + reciterDescription(reciter),
                                    selected = !translationAudioSelected && selection.id == reciter.id,
                                     onSelect = { selectReciter(reciter) }, onPreview = onPreview,
                                     previewing = preview.activeId == reciter.id, previewLoading = preview.activeId == reciter.id && preview.loading,
                                     statusText = timing.label, statusPositive = timing.available)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun reciterDescription(reciter: ReciterCatalog.Reciter) =
    com.starception.submission.feature.quran.reciterRecordingLabel(reciter.riwaya)

internal fun shouldStartReciterDownload(
    status: ReciterDownloadManager.DownloadStatus,
    expanded: Boolean,
): Boolean = !expanded && !status.downloading && status.totalSurahs > 0 &&
    status.downloadedSurahs < status.totalSurahs

@Composable
internal fun ReciterLibraryRow(
    reciter: ReciterCatalog.Reciter,
    status: ReciterDownloadManager.DownloadStatus,
    selected: Boolean,
    expanded: Boolean,
    onSelect: () -> Unit,
    onToggleDownloads: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onPreview: () -> Unit,
    previewing: Boolean,
    previewLoading: Boolean,
    selectionEnabled: Boolean = true,
    allowDownload: Boolean = true,
    timingSupport: com.starception.submission.feature.quran.ReciterTimingSupport? = null,
) {
    Surface(shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = .06f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .25f)) else null) {
        Column {
            Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).selectable(selected, enabled = selectionEnabled, role = Role.RadioButton, onClick = onSelect)
                    .padding(start = 14.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    com.starception.submission.feature.quran.ReciterAvatar(reciter.name)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(reciter.name, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold)
                        Text(reciterDescription(reciter), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        timingSupport?.let { Text(it.label, style = MaterialTheme.typography.labelSmall,
                            color = if (it.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                        when {
                            status.downloading -> Text("Saving offline · ${(status.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            status.error != null -> Text("Download paused", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error)
                            status.totalSurahs > 0 && status.downloadedSurahs == status.totalSurahs ->
                                Text("Available offline · ${status.totalSurahs} surahs",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            status.downloadedSurahs > 0 -> Text("${status.downloadedSurahs} of ${status.totalSurahs} saved offline",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            else -> Text("Available to download", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                ReciterPreviewButton(reciter.name, onPreview, previewing, previewLoading)
                IconButton(onClick = onToggleDownloads, modifier = Modifier.size(48.dp)) {
                    Icon(when {
                        expanded -> Icons.Filled.ExpandLess
                        !allowDownload -> Icons.Filled.ExpandMore
                        status.downloading || (status.totalSurahs > 0 &&
                            status.downloadedSurahs >= status.totalSurahs) -> Icons.Filled.ExpandMore
                        else -> Icons.Filled.Download
                    }, contentDescription = when {
                        expanded -> "Hide downloads for ${reciter.name}"
                        !allowDownload -> "Show offline details for ${reciter.name}"
                        status.downloading -> "Show download progress for ${reciter.name}"
                        status.totalSurahs > 0 && status.downloadedSurahs >= status.totalSurahs ->
                            "Show offline details for ${reciter.name}"
                        else -> "Download remaining audio for ${reciter.name}"
                    })
                }
            }
            if (status.downloading && !expanded) {
                LinearProgressIndicator(progress = { status.progress },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(4.dp))
            }
            if (expanded) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
                com.starception.submission.feature.quran.ReciterDownloadPanel {
                    ReciterOfflineActions(status, onDownload, onCancel, onRemove, allowDownload)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReciterOfflineActions(
    status: ReciterDownloadManager.DownloadStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    allowDownload: Boolean = true,
) {
    val complete = status.totalSurahs > 0 && status.downloadedSurahs >= status.totalSurahs
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (complete) "Available offline" else "${status.downloadedSurahs} of ${status.totalSurahs} surahs saved",
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (status.downloading) {
            LinearProgressIndicator(progress = { status.progress },
                modifier = Modifier.fillMaxWidth().height(5.dp))
        }
        if (status.downloadedBytes > 0) Text("${AssetDownloadViewModel.formatSize(status.downloadedBytes)} on this device",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        status.error?.let {
            Text(if (status.failedSurahs.isNotEmpty()) it else "Download paused. Your saved surahs are safe.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (status.downloading) {
                FilledTonalButton(onClick = onCancel, shape = RoundedCornerShape(12.dp)) {
                    Text("Cancel download")
                }
            } else if (allowDownload && !complete) {
                FilledTonalButton(onClick = onDownload, enabled = status.totalSurahs > 0,
                    shape = RoundedCornerShape(12.dp)) {
                    Text(when {
                        status.error != null -> "Retry download"
                        status.downloadedSurahs > 0 -> "Download remaining"
                        else -> "Download all"
                    })
                }
            }
            if (status.downloadedSurahs > 0) TextButton(onClick = onRemove,
                enabled = !status.downloading,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Text("Remove audio")
            }
        }
    }
}
