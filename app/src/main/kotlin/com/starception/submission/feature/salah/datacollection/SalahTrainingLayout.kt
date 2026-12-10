package com.starception.submission.feature.salah.datacollection

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.ui.FlaticonIcon
import com.starception.submission.core.ui.FlaticonIcons
import com.starception.submission.core.designsystem.theme.FloatingNavClearance

internal enum class SalahTrainingTab(val label: String) {
    RECORD("Record"), LIBRARY("Library"), TESTING("Testing"),
}

internal enum class SalahCaptureMode(val label: String) {
    MANUAL("Manual"), GUIDED("Voice guided"),
}

/** Each task keeps its own scroll position, with a viewport clear of floating navigation. */
@Composable
internal fun SalahTrainingPage(
    selected: SalahTrainingTab,
    onSelect: (SalahTrainingTab) -> Unit,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    val recordListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val testingListState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    Column(
        modifier = modifier.fillMaxSize()
            .padding(bottom = if (isLandscape) 0.dp else FloatingNavClearance)
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SalahTrainingTabs(selected, onSelect = {
            focusManager.clearFocus()
            onSelect(it)
        }, modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        LazyColumn(
            state = when (selected) {
                SalahTrainingTab.RECORD -> recordListState
                SalahTrainingTab.LIBRARY -> libraryListState
                SalahTrainingTab.TESTING -> testingListState
            },
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize().testTag("salah-training-content"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SalahTrainingTabs(
    selected: SalahTrainingTab,
    onSelect: (SalahTrainingTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    SecondaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
        divider = {},
        modifier = modifier.clip(RoundedCornerShape(16.dp)),
    ) {
        SalahTrainingTab.entries.forEach { tab ->
            Tab(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
            )
        }
    }
}

@Composable
internal fun SalahCaptureModePicker(
    selected: SalahCaptureMode,
    enabled: Boolean,
    onSelect: (SalahCaptureMode) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SalahCaptureMode.entries.forEach { mode ->
            FilterChip(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                enabled = enabled,
                label = { Text(mode.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun SalahTrainingDisclosure(
    title: String,
    summary: String,
    glyph: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        SalahTrainingDisclosureHeader(title, summary, glyph, expanded, onClick)
    }
}

@Composable
internal fun SalahTrainingDisclosureHeader(
    title: String,
    summary: String,
    glyph: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                stateDescription = if (expanded) "Expanded" else "Collapsed"
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlaticonIcon(
            glyph = glyph,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            fontSize = 20.sp,
            modifier = Modifier.size(24.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlaticonIcon(
            glyph = FlaticonIcons.ANGLE_RIGHT,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 16.sp,
            modifier = Modifier.rotate(if (expanded) 90f else 0f),
        )
    }
}
