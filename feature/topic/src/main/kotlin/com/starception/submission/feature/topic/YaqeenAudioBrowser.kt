package com.starception.submission.feature.topic

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.starception.submission.core.ui.FlaticonPlayIcon
import com.starception.submission.core.ui.FlaticonSearchIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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
    LaunchedEffect(source, ready, playOnLoad) {
        if (source != null && ready != null && playOnLoad) {
            ChapterAudioController.playAll("yaqeen:${source.name}", source.label,
                ready.episodes.map { ChapterAudioTrack(it.audioUrl, it.title) }, announceTitles = false)
            playOnLoad = false
        }
    }

    val candidates = if (source == null) YaqeenAudioSource.entries else emptyList()
    val filteredSources = candidates.filter { it.label.contains(query.trim(), ignoreCase = true) }
    val filteredEpisodes = ready?.episodes.orEmpty().filter { it.title.contains(query.trim(), ignoreCase = true) }
    val entries = if (source == null) filteredSources.size else filteredEpisodes.size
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
                if (source != null && ready != null) {
                    val playlistId = "yaqeen:${source.name}:${query.trim()}"
                    val owns = ChapterAudioController.activePlaylistId == playlistId
                    NiaButton(onClick = {
                        if (owns) ChapterAudioController.togglePlayPause()
                        else ChapterAudioController.playAll(playlistId, source.label,
                            filteredEpisodes.map { ChapterAudioTrack(it.audioUrl, it.title) }, announceTitles = false)
                    }, enabled = filteredEpisodes.isNotEmpty()) {
                        FlaticonPlayIcon(contentDescription = null, iconSize = 20.dp)
                        Text(stringResource(if (owns && ChapterAudioController.isPlaying) R.string.yaqeen_audio_pause_all else R.string.yaqeen_audio_play_all),
                            modifier = Modifier.padding(start = 8.dp))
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
            if (entries == 0) Text(stringResource(R.string.yaqeen_audio_no_results), modifier = Modifier.padding(16.dp))
            val visibleCount = minOf(entries, pageSize)
            for (start in 0 until visibleCount step 2) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (index in start until minOf(start + 2, visibleCount)) {
                        val position = if (start + 1 >= visibleCount) HadithBookCardPosition.Solo
                            else if (index == start) HadithBookCardPosition.Left else HadithBookCardPosition.Right
                        if (source == null) {
                            val item = filteredSources[index]
                            val itemState = catalogs[item] ?: CatalogState.Loading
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
                                footer = countLabel,
                                playDescription = stringResource(R.string.yaqeen_audio_play, item.label),
                                onClick = { playOnLoad = false; sourceName = item.name },
                                onPlayClick = { playOnLoad = true; sourceName = item.name }, position = position,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("yaqeen:collection:${item.name}"),
                            )
                        } else {
                            val episode = filteredEpisodes[index]
                            val playing = ChapterAudioController.currentUrl == episode.audioUrl && ChapterAudioController.isPlaying
                            val play = {
                                ChapterAudioController.currentTitle = episode.title
                                ChapterAudioController.currentTopic = source.label
                                if (ChapterAudioController.currentUrl == episode.audioUrl) ChapterAudioController.togglePlayPause()
                                else ChapterAudioController.playFromStart(episode.audioUrl, announceTitle = false)
                            }
                            InterestCollectionCard(
                                number = index + 1, title = episode.title, secondary = "", secondaryIsArabic = false,
                                footer = stringResource(R.string.yaqeen_audio_episode),
                                playDescription = stringResource(if (playing) R.string.yaqeen_audio_pause else R.string.yaqeen_audio_play, episode.title),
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
