package com.starception.submission.feature.topic

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.designsystem.component.NiaButton
import com.starception.submission.core.designsystem.icon.topicIconResFor
import com.starception.submission.core.ui.ChapterAudioController
import com.starception.submission.core.ui.ChapterAudioTrack
import com.starception.submission.core.ui.YaqeenHistory
import com.starception.submission.core.ui.YaqeenProgress
import androidx.compose.ui.platform.LocalContext
import com.starception.submission.core.ui.FlaticonPlayIcon
import com.starception.submission.core.ui.FlaticonSearchIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun YaqeenProgress.elapsedLabel(): String =
    android.text.format.DateUtils.formatElapsedTime(resumeMs.toLong() / 1000)

private fun toggleEpisode(source: YaqeenAudioSource, episode: YaqeenAudioEpisode, history: YaqeenHistory) {
    if (ChapterAudioController.loadingUrl == episode.audioUrl) return
    if (history.loadedUrl.value == episode.audioUrl) ChapterAudioController.togglePlayPause()
    else ChapterAudioController.playAll(
        "yaqeen:episode:${source.name}", source.label,
        listOf(ChapterAudioTrack(episode.audioUrl, episode.title)), announceTitles = false,
    )
}

private sealed interface CatalogState {
    data object Loading : CatalogState
    data object Error : CatalogState
    data class Ready(val source: YaqeenAudioSource, val episodes: List<YaqeenAudioEpisode>) : CatalogState
}

@Composable
internal fun YaqeenAudioBrowser(
    load: suspend (YaqeenAudioSource) -> List<YaqeenAudioEpisode> = YaqeenAudioCatalog::load,
) {
    var sourceName by rememberSaveable { mutableStateOf<String?>(null) }
    val source = sourceName?.let(YaqeenAudioSource::valueOf)
    var query by rememberSaveable(sourceName) { mutableStateOf("") }
    var pageSize by rememberSaveable(sourceName, query) { mutableIntStateOf(25) }
    var playOnLoad by rememberSaveable { mutableStateOf(false) }
    val catalogs = remember { mutableStateMapOf<YaqeenAudioSource, CatalogState>() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("yaqeen_catalog", 0) }
    var order by remember { mutableStateOf(EpisodeOrder.entries.firstOrNull {
        it.name == preferences.getString("order", null)
    } ?: EpisodeOrder.SERIES) }
    var sortMenu by remember { mutableStateOf(false) }
    val history = remember(context) { YaqeenHistory.getInstance(context) }
    val loadingUrl = ChapterAudioController.loadingUrl
    val loaded = history.loadedUrl.value
    val playingUrl = loaded.takeIf { ChapterAudioController.isPlaying }
    suspend fun refresh(item: YaqeenAudioSource) {
        catalogs[item] = CatalogState.Loading
        catalogs[item] = try {
            CatalogState.Ready(item, load(item))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogState.Error
        }
    }
    LaunchedEffect(Unit) {
        YaqeenAudioSource.entries.forEach { item -> launch { refresh(item) } }
    }
    val state = source?.let { catalogs[it] } ?: CatalogState.Loading
    val ready = (state as? CatalogState.Ready)?.takeIf { it.source == source }
    val ordered = remember(ready, order) {
        ready?.let { orderedEpisodes(it.source, it.episodes, order) }.orEmpty()
    }
    val playlistKey = "yaqeen:${source?.name}:${order.name}:"
    LaunchedEffect(source, ready, playOnLoad) {
        if (source != null && ready != null && playOnLoad) {
            ChapterAudioController.playAll(playlistKey, source.label,
                ordered.map { ChapterAudioTrack(it.audioUrl, it.title) }, announceTitles = false)
            playOnLoad = false
        }
    }

    // Rebuild searchable titles only when feeds arrive, independently of playback ticks.
    val searchIndex by remember {
        derivedStateOf {
            YaqeenAudioSource.entries.flatMap { collection ->
                (catalogs[collection] as? CatalogState.Ready)?.episodes.orEmpty().map {
                    EpisodeMatch(collection, it)
                }
            }
        }
    }
    val inCollectionSearch = source != null && query.isNotBlank()
    val globalSearch = source == null && query.isNotBlank()
    val searchAcrossFeeds = globalSearch || inCollectionSearch
    val filteredSources = if (source != null) emptyList() else YaqeenAudioSource.entries.filter {
        query.isBlank() || (searchKey(query).isNotEmpty() && searchKey(query) in searchKey(it.label))
    }
    val matches = remember(searchIndex, source, query) {
        if (query.isBlank()) emptyList()
        else searchEpisodes(if (source == null || inCollectionSearch) searchIndex else searchIndex.filter { it.collection == source }, query)
    }
    val filteredEpisodes = remember(ordered, matches, query, source) {
        when {
            query.isBlank() -> ordered
            searchAcrossFeeds -> matches.map { it.episode }
            else -> {
                val hits = matches.mapTo(mutableSetOf()) { it.episode.audioUrl }
                ordered.filter { it.audioUrl in hits }
            }
        }
    }
    val pending = searchAcrossFeeds && YaqeenAudioSource.entries.any { catalogs[it] == null || catalogs[it] == CatalogState.Loading }
    val unavailable = if (searchAcrossFeeds) YaqeenAudioSource.entries.filter { catalogs[it] == CatalogState.Error } else emptyList()
    val recentBySource = catalogs.values.filterIsInstance<CatalogState.Ready>()
        .filter { source == null || it.source == source }
        .associate { group ->
            group.source to group.episodes.asSequence().mapNotNull { episode ->
                history[episode.audioUrl]?.takeIf { it.resumeMs > 0 }?.let { episode to it }
            }.maxByOrNull { it.second.updated }
        }
    val latest = if (query.isBlank()) recentBySource.entries.mapNotNull { (collection, recent) ->
        recent?.let { Triple(collection, it.first, it.second) }
    }.maxByOrNull { it.third.updated } else null
    val entries = filteredSources.size + filteredEpisodes.size
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("yaqeen:audio-browser")) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomEnd = 28.dp, bottomStart = 10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (source != null) {
                    TextButton(onClick = { sourceName = null; playOnLoad = false }) {
                        Text(stringResource(R.string.yaqeen_audio_collections))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    topicIconResFor("Yaqeen Institute")?.let { icon ->
                        Image(painterResource(icon), contentDescription = null,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                    }
                    Column {
                        Text("YAQEEN INSTITUTE", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Text(source?.label ?: stringResource(R.string.yaqeen_audio_browse),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(source?.attribution ?: stringResource(R.string.yaqeen_audio_collections_attribution),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                latest?.let { (collection, episode, progress) ->
                    val active = episode.audioUrl == playingUrl
                    val loading = episode.audioUrl == loadingUrl
                    Surface(
                        onClick = { toggleEpisode(collection, episode, history) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("yaqeen:continue"),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else EpisodeProgressIcon(progress, active, null)
                            Column(Modifier.weight(1f)) {
                                Text(if (loading) stringResource(R.string.yaqeen_buffering) else stringResource(if (active) R.string.yaqeen_playing else R.string.yaqeen_resume,
                                    progress.elapsedLabel()), style = MaterialTheme.typography.labelLarge)
                                Text(episode.title, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (source != null && ready != null) {
                    val playlistId = playlistKey + query.trim()
                    val owns = loaded != null && ChapterAudioController.activePlaylistId == playlistId
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        NiaButton(onClick = {
                            if (owns) ChapterAudioController.togglePlayPause()
                            else ChapterAudioController.playAll(playlistId, source.label,
                                filteredEpisodes.map { ChapterAudioTrack(it.audioUrl, it.title) }, announceTitles = false)
                        }, enabled = filteredEpisodes.isNotEmpty()) {
                            if (owns && ChapterAudioController.isPlaying) androidx.compose.material3.Icon(
                                com.starception.submission.core.designsystem.icon.NiaIcons.Pause, null)
                            else if (owns) Icon(painterResource(R.drawable.ic_yaqeen_resume), contentDescription = null)
                            else FlaticonPlayIcon(contentDescription = null, iconSize = 20.dp)
                            Text(stringResource(when {
                                owns && ChapterAudioController.isPlaying -> R.string.yaqeen_audio_pause_all
                                owns -> R.string.yaqeen_resume_all
                                else -> R.string.yaqeen_audio_play_all
                            }),
                                modifier = Modifier.padding(start = 8.dp))
                        }
                        if (source != YaqeenAudioSource.ARCHIVE) Box {
                            TextButton(onClick = { sortMenu = true }) { Text(order.label + " ▾") }
                            androidx.compose.material3.DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                EpisodeOrder.entries.forEach { choice ->
                                    androidx.compose.material3.DropdownMenuItem(text = { Text(choice.label) }, onClick = {
                                        order = choice
                                        preferences.edit().putString("order", choice.name).apply()
                                        sortMenu = false
                                    })
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(24.dp), leadingIcon = { FlaticonSearchIcon(contentDescription = null) },
                    placeholder = { Text(stringResource(if (source == null) R.string.yaqeen_audio_search_collections else R.string.yaqeen_audio_search)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = Color.Transparent,
                    ),
                )
                if (source != null) Text(stringResource(R.string.yaqeen_audio_streaming), style = MaterialTheme.typography.bodySmall)
            }
        }

        if (source != null && ready == null) {
            when (state) {
                CatalogState.Error -> {
                    Text(stringResource(R.string.yaqeen_audio_error), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { scope.launch { refresh(source) } }) { Text(stringResource(R.string.yaqeen_audio_retry)) }
                }
                else -> CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp))
            }
        } else {
            if (pending) Text(stringResource(R.string.yaqeen_search_loading), style = MaterialTheme.typography.bodySmall)
            unavailable.forEach { collection ->
                TextButton(onClick = { scope.launch { refresh(collection) } }) {
                    Text(stringResource(R.string.yaqeen_retry_collection, collection.label))
                }
            }
            if (entries == 0 && !pending && unavailable.isEmpty()) Text(stringResource(R.string.yaqeen_audio_no_results), modifier = Modifier.padding(16.dp))
            val visibleCount = minOf(entries, pageSize)
            for (start in 0 until visibleCount step 2) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (index in start until minOf(start + 2, visibleCount)) {
                        val position = if (start + 1 >= visibleCount) HadithBookCardPosition.Solo
                            else if (index == start) HadithBookCardPosition.Left else HadithBookCardPosition.Right
                        if (index < filteredSources.size) {
                            val item = filteredSources[index]
                            val itemState = catalogs[item] ?: CatalogState.Loading
                            val recent = recentBySource[item]
                            val active = playingUrl != null && (itemState as? CatalogState.Ready)?.episodes
                                ?.any { it.audioUrl == playingUrl } == true
                            val loading = loadingUrl != null && (itemState as? CatalogState.Ready)?.episodes
                                ?.any { it.audioUrl == loadingUrl } == true
                            val countLabel = when (itemState) {
                                is CatalogState.Ready -> pluralStringResource(
                                    R.plurals.yaqeen_audio_episode_count,
                                    itemState.episodes.size,
                                    itemState.episodes.size,
                                )
                                CatalogState.Loading -> stringResource(R.string.yaqeen_audio_count_loading)
                                CatalogState.Error -> stringResource(R.string.yaqeen_audio_count_unavailable)
                            }
                            InterestCollectionCard(
                                number = YaqeenAudioSource.entries.indexOf(item) + 1,
                                title = item.label,
                                secondary = if (item == YaqeenAudioSource.ARCHIVE) stringResource(R.string.yaqeen_audio_archive_source) else "",
                                secondaryIsArabic = false,
                                secondaryIsCaption = true,
                                footer = when {
                                    loading -> stringResource(R.string.yaqeen_buffering)
                                    active -> stringResource(R.string.yaqeen_now_playing)
                                    recent != null -> stringResource(R.string.yaqeen_resume, recent.second.elapsedLabel())
                                    else -> countLabel
                                },
                                episodeProgress = recent?.second, episodeLoading = loading,
                                isPlaying = active,
                                playDescription = when {
                                    loading -> stringResource(R.string.yaqeen_buffering)
                                    active -> stringResource(R.string.yaqeen_audio_pause, item.label)
                                    recent != null -> stringResource(R.string.yaqeen_resume, recent.second.elapsedLabel()) + " · " + recent.first.title
                                    else -> stringResource(R.string.yaqeen_audio_play, item.label)
                                },
                                onClick = { playOnLoad = false; sourceName = item.name },
                                onPlayClick = {
                                    when {
                                        loading -> Unit
                                        active -> ChapterAudioController.togglePlayPause()
                                        recent != null -> toggleEpisode(item, recent.first, history)
                                        else -> { playOnLoad = true; sourceName = item.name }
                                    }
                                }, position = position,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("yaqeen:collection:${item.name}"),
                            )
                        } else {
                            val episodeIndex = index - filteredSources.size
                            val episode = filteredEpisodes[episodeIndex]
                            val collection = source ?: matches[episodeIndex].collection
                            val playing = playingUrl == episode.audioUrl
                            val loading = loadingUrl == episode.audioUrl
                            val progress = history[episode.audioUrl]
                            val play = { toggleEpisode(collection, episode, history) }
                            val status = when {
                                loading -> stringResource(R.string.yaqeen_buffering)
                                playing -> stringResource(R.string.yaqeen_now_playing)
                                progress?.completed == true -> stringResource(R.string.yaqeen_played)
                                progress != null -> stringResource(R.string.yaqeen_resume, progress.elapsedLabel())
                                else -> stringResource(R.string.yaqeen_audio_episode)
                            }
                            InterestCollectionCard(
                                number = episode.number ?: episodeIndex + 1, title = episode.title,
                                secondary = if (searchAcrossFeeds) collection.label else "",
                                secondaryIsArabic = false, secondaryIsCaption = true,
                                footer = status, episodeProgress = progress, episodeLoading = loading,
                                playDescription = when {
                                    loading -> stringResource(R.string.yaqeen_buffering)
                                    playing -> stringResource(R.string.yaqeen_audio_pause, episode.title)
                                    progress?.completed == true -> stringResource(R.string.yaqeen_replay, episode.title)
                                    progress != null -> "$status · ${episode.title}"
                                    else -> stringResource(R.string.yaqeen_audio_play, episode.title)
                                },
                                onClick = play, onPlayClick = play, isPlaying = playing, position = position,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                    if (start + 1 >= visibleCount) Spacer(Modifier.weight(1f))
                }
            }
            if (visibleCount < entries) TextButton(onClick = { pageSize += 25 }) { Text(stringResource(R.string.yaqeen_audio_show_more)) }
        }
    }
}

@Composable
internal fun EpisodeProgressIcon(progress: YaqeenProgress, playing: Boolean, description: String?) {
    val ink = LocalContentColor.current
    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier.size(36.dp),
            strokeWidth = 2.5.dp,
            color = ink,
            trackColor = ink.copy(alpha = .24f),
        )
        if (playing) {
            Icon(com.starception.submission.core.designsystem.icon.NiaIcons.Pause, description)
        } else {
            Icon(painterResource(R.drawable.ic_yaqeen_resume), description, Modifier.size(22.dp))
        }
    }
}
