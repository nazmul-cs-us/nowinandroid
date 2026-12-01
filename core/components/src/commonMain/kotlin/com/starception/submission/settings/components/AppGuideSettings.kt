package com.starception.submission.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaMotion

/** A discoverable way to review the app's features and replay its contextual walkthroughs. */
@Composable
fun AppGuideSettings(
    onShowWalkthrough: () -> Unit,
    modifier: Modifier = Modifier,
    store: AppGuideStore = rememberAppGuideStore(),
) {
    var enabled by remember(store) { mutableStateOf(store.tipsEnabled()) }
    var topicsExpanded by rememberSaveable { mutableStateOf(false) }
    Card(modifier.fillMaxWidth().testTag("appGuideSettings"), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Outlined.HelpOutline, null, Modifier.padding(10.dp).size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("User guide", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("Learn Search, prayer times, reading, and more.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Show guided help", style = MaterialTheme.typography.bodyLarge)
                    Text("Highlight controls as you explore a feature.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = enabled, onCheckedChange = {
                    enabled = it
                    setAppGuideEnabled(store, it)
                }, modifier = Modifier.testTag("appGuideEnabled").semantics { contentDescription = "Show guided help" })
            }
            AnimatedVisibility(topicsExpanded,
                enter = expandVertically(NiaMotion.gentleTween()) + fadeIn(NiaMotion.gentleTween()),
                exit = shrinkVertically(NiaMotion.gentleTween()) + fadeOut(NiaMotion.gentleTween())) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    GuideSection.entries.forEach { section ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(section.icon, null, Modifier.padding(top = 2.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(section.guideTitle, style = MaterialTheme.typography.titleSmall)
                                Text(section.tip, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { topicsExpanded = !topicsExpanded }) {
                    Text(if (topicsExpanded) "Hide topics" else "Browse topics")
                }
                Button(onClick = {
                    enabled = true
                    restartAppGuide(store)
                    onShowWalkthrough()
                }, modifier = Modifier.testTag("appGuideRestart")) { Text("Start guide") }
            }
        }
    }
}
