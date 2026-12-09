package com.starception.submission.feature.prayertimes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.starception.submission.R

/** A study entry, not another toolbar button: explain what opening the Surah offers. */
@Composable
internal fun TodayQuranStudyHeader(
    surahName: String,
    metadata: String,
    onOpenSurah: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val action = stringResource(R.string.today_reading_study_action, surahName)
    val features = stringResource(R.string.today_reading_study_features)
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 56.dp)
        .clickable(role = Role.Button, onClickLabel = action, onClick = onOpenSurah)
        .testTag("todayQuranStudyHeader").padding(vertical = 4.dp)) {
        val stackMetadata = maxWidth < 280.dp || fontScale > 1.3f
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(surahName, Modifier.weight(1f, fill = false), style = HomeTypography.section,
                        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                        tint = Color.White.copy(alpha = .8f), modifier = Modifier.padding(start = 4.dp).size(20.dp))
                }
                Text(features, color = Color.White.copy(alpha = .78f),
                    style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (stackMetadata) StudyMetadata(metadata)
            }
            if (!stackMetadata) {
                Spacer(Modifier.width(16.dp))
                StudyMetadata(metadata)
            }
        }
    }
}

@Composable
private fun StudyMetadata(text: String) {
    Text(text, style = HomeTypography.eyebrow, color = Color(0xFFE7C57B).copy(alpha = .94f),
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}
