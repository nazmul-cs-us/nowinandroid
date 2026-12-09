package com.starception.submission.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.starception.submission.core.model.data.UserNewsResource
import com.starception.submission.core.designsystem.component.NiaButton

@Composable
fun TopicRecitationPlayAll(topicId: String, topicName: String, resources: List<UserNewsResource>, modifier: Modifier = Modifier) {
    val tracks = remember(resources) { newsRecitationPlaylist(resources) }
    if (tracks.isEmpty()) return
    val id = "topic:$topicId"
    val ownsPlaylist = ChapterAudioController.activePlaylistId == id
    val playing = ownsPlaylist && ChapterAudioController.isPlaying
    val preparing = ownsPlaylist && ChapterAudioController.loadingUrl != null
    val count = pluralStringResource(R.plurals.core_ui_recitation_count, tracks.size, tracks.size)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NiaButton(
            onClick = {
                if (ownsPlaylist && ChapterAudioController.currentUrl != null) ChapterAudioController.togglePlayPause()
                else ChapterAudioController.playAll(id, topicName, tracks)
            },
            enabled = !preparing,
            modifier = Modifier.testTag("topicRecitationPlayAll").semantics { stateDescription = count },
        ) {
            if (preparing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else if (playing) Icon(Icons.Default.Pause, null, Modifier.size(20.dp))
            else FlaticonPlayIcon(contentDescription = null, iconSize = 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(when {
                preparing -> R.string.core_ui_recitations_preparing
                playing -> R.string.core_ui_recitations_pause_all
                else -> R.string.core_ui_recitations_play_all
            }))
        }
        Text(count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
