/*
 * Copyright 2026 The Android Open Source Project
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

package com.starception.submission.settings.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.core.designsystem.animation.NiaMotion
import com.starception.submission.core.designsystem.component.MorphingDisclosureIcon
import com.starception.submission.core.ui.FlaticonIcon
import io.github.alexzhirkevich.cupertino.CupertinoSurface
import io.github.alexzhirkevich.cupertino.adaptive.AdaptiveWidget
import io.github.alexzhirkevich.cupertino.adaptive.ExperimentalAdaptiveApi
import io.github.alexzhirkevich.cupertino.theme.CupertinoTheme

@OptIn(ExperimentalAdaptiveApi::class)
@Composable
fun SettingsSection(
    title: String,
    icon: ImageVector? = null,
    iconGlyph: String? = null,
    iconContent: (@Composable () -> Unit)? = null,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val expansion by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = NiaMotion.gentleTween(),
        label = "settingsSectionMorph",
    )

    AdaptiveSettingsCard(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = (2f * expansion).dp,
                shape = RoundedCornerShape((16f + 4f * expansion).dp),
                ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            ),
        expansion = expansion,
    ) {
        Column {
            // Header - clickable to expand/collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { stateDescription = if (isExpanded) "Expanded" else "Collapsed" }
                    .clickable(role = Role.Button, onClickLabel = if (isExpanded) "Collapse $title" else "Expand $title", onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Icon with gradient background
                if (icon != null || iconGlyph != null || iconContent != null) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape((14f + 8f * expansion).dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (iconContent != null) {
                            iconContent()
                        } else if (iconGlyph != null) {
                            FlaticonIcon(
                                glyph = iconGlyph,
                                contentDescription = null,
                                fontSize = 21.sp,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        } else if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(13.dp))
                }

                // Title and subtitle
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Expand/collapse chevron with circular background
                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = RoundedCornerShape((10f + 5f * expansion).dp),
                    color = lerp(MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.primaryContainer, expansion),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        MorphingDisclosureIcon(
                            expanded = isExpanded,
                            color = lerp(MaterialTheme.colorScheme.onSurfaceVariant,
                                MaterialTheme.colorScheme.primary, expansion),
                        )
                    }
                }
            }

            // Animated content
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(
                    animationSpec = NiaMotion.gentleTween(),
                ) + fadeIn(
                    animationSpec = NiaMotion.gentleTween(NiaMotion.Duration.MEDIUM_2),
                ),
                exit = shrinkVertically(
                    animationSpec = NiaMotion.gentleTween(NiaMotion.Duration.MEDIUM_4),
                ) + fadeOut(
                    animationSpec = NiaMotion.gentleTween(NiaMotion.Duration.SHORT_4),
                ),
            ) {
                Column(Modifier.then(if (isExpanded) Modifier else Modifier.clearAndSetSemantics {})) {
                    // Modern divider with gradient
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            Color.Transparent,
                                        ),
                                    ),
                                )
                                .padding(vertical = 0.5.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 16.dp,
                        ),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalAdaptiveApi::class)
@Composable
private fun AdaptiveSettingsCard(
    modifier: Modifier,
    expansion: Float,
    content: @Composable ColumnScope.() -> Unit,
) {
    AdaptiveWidget(
        material = {
            Card(
                modifier = modifier,
                shape = RoundedCornerShape((16f + 4f * expansion).dp),
                colors = CardDefaults.cardColors(
                    containerColor = lerp(MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.surface, expansion),
                ),
                border = BorderStroke(
                    1.dp,
                    lerp(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), expansion),
                ),
                content = content,
            )
        },
        cupertino = {
            CupertinoSurface(
                modifier = modifier,
                shape = RoundedCornerShape((16f + 4f * expansion).dp),
                color = lerp(CupertinoTheme.colorScheme.tertiarySystemGroupedBackground,
                    CupertinoTheme.colorScheme.secondarySystemGroupedBackground, expansion),
            ) {
                Column(Modifier.fillMaxWidth(), content = content)
            }
        },
    )
}
