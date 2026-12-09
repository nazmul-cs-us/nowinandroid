package com.starception.submission.family

import com.starception.submission.settings.components.GuideSection
import com.starception.submission.settings.components.appGuideAnchor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.starception.submission.R
import com.starception.submission.core.designsystem.animation.NiaMotion
import kotlin.math.roundToInt

/** Colors with a fixed meaning in media overlays and presence indicators. */
internal object FamilyVisuals {
    val forest = Color(0xFF1C3932)
    val mint = Color(0xFFD2E7E0)
    val peach = Color(0xFFF3D3AB)
    val online = Color(0xFF00BFA0)
}

/** Apply Family typography over the active app color scheme. */
@Composable
internal fun FamilyDesign(content: @Composable () -> Unit) {
    val original = MaterialTheme.typography
    val typography = remember(original) {
        fun androidx.compose.ui.text.TextStyle.family() = copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.sp)
        original.copy(displayLarge = original.displayLarge.family(), displayMedium = original.displayMedium.family(), displaySmall = original.displaySmall.family(),
            headlineLarge = original.headlineLarge.family(), headlineMedium = original.headlineMedium.family(), headlineSmall = original.headlineSmall.family(),
            titleLarge = original.titleLarge.family(), titleMedium = original.titleMedium.family(), titleSmall = original.titleSmall.family(),
            bodyLarge = original.bodyLarge.family(), bodyMedium = original.bodyMedium.family(), bodySmall = original.bodySmall.family(),
            labelLarge = original.labelLarge.family(), labelMedium = original.labelMedium.family(), labelSmall = original.labelSmall.family())
    }
    MaterialTheme(typography = typography) {
        CompositionLocalProvider(LocalTextStyle provides typography.bodyLarge, content = content)
    }
}

/** Feature navigation replaces the app-wide bar while signed into Family. */
@Composable
internal fun FamilyBottomBar(directory: Boolean, unread: Int, contacts: () -> Unit, chats: () -> Unit,
    invite: () -> Unit, alerts: () -> Unit, settings: () -> Unit, modifier: Modifier = Modifier,
    navigationInsets: WindowInsets = WindowInsets.navigationBars,
    guideInvite: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth()) {
        Column {
            Spacer(Modifier.height(24.dp))
            // Include the gesture area inside the elevated surface. Padding the
            // whole bar instead leaves its bottom shadow visible in that area.
            Surface(Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = colors.surface, shadowElevation = 6.dp) {
                var contactsCenter by remember { mutableFloatStateOf(Float.NaN) }
                var chatsCenter by remember { mutableFloatStateOf(Float.NaN) }
                val contactsTint by animateColorAsState(
                    if (directory) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    label = "Contacts icon tint",
                )
                val chatsTint by animateColorAsState(
                    if (!directory) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    label = "Chats icon tint",
                )
                Box(
                    Modifier.fillMaxWidth().windowInsetsPadding(navigationInsets).height(72.dp)
                        .padding(horizontal = 16.dp),
                ) {
                    if (contactsCenter.isFinite() && chatsCenter.isFinite()) {
                        val center = animateFloatAsState(
                            targetValue = if (directory) contactsCenter else chatsCenter,
                            animationSpec = NiaMotion.spatialDefault(visibilityThreshold = 0.5f),
                            label = "Family navigation selection",
                        )
                        // Stretch while travelling, then settle back into the existing circle.
                        // Derive from remaining distance so a rapid reversal never jumps shape.
                        val density = LocalDensity.current
                        val targetCenter = if (directory) contactsCenter else chatsCenter
                        val stretch by animateDpAsState(
                            targetValue = with(density) {
                                (kotlin.math.abs(targetCenter - center.value) * .22f).toDp().coerceAtMost(20.dp)
                            },
                            animationSpec = NiaMotion.spatialDefault(),
                            label = "Family selection stretch",
                        )
                        val indicatorWidth = 36.dp + stretch
                        Box(
                            Modifier.align(AbsoluteAlignment.CenterLeft)
                                 .absoluteOffset { IntOffset((center.value - indicatorWidth.toPx() / 2f).roundToInt(), 0) }
                                 .size(width = indicatorWidth, height = 36.dp)
                                .background(colors.primaryContainer, CircleShape)
                                .testTag("familyNavigationSelection"),
                        )
                    }
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = contacts,
                            modifier = Modifier.onPlaced { contactsCenter = it.positionInParent().x + it.size.width / 2f }
                                .semantics { selected = directory },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.family_icon_contacts),
                                contentDescription = "Family contacts",
                                modifier = Modifier.size(24.dp),
                                tint = contactsTint,
                            )
                        }
                        IconButton(
                            onClick = chats,
                            modifier = Modifier.onPlaced { chatsCenter = it.positionInParent().x + it.size.width / 2f }
                                .semantics { selected = !directory },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.family_icon_chats),
                                contentDescription = "Family chats",
                                modifier = Modifier.size(24.dp),
                                tint = chatsTint,
                            )
                        }
                        Spacer(Modifier.width(64.dp))
                        IconButton(onClick = alerts) {
                            BadgedBox(badge = { if (unread > 0) Badge { Text(unread.coerceAtMost(99).toString()) } }) {
                                Icon(
                                    painter = painterResource(R.drawable.family_icon_notifications),
                                    contentDescription = "Family notifications",
                                    modifier = Modifier.size(24.dp),
                                    tint = if (unread > 0) colors.primary else colors.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = settings) {
                            Icon(
                                painter = painterResource(R.drawable.family_icon_settings),
                                contentDescription = "Family settings",
                                modifier = Modifier.size(24.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.TopCenter).size(76.dp).background(colors.surface, CircleShape).padding(7.dp)) {
            FilledIconButton(
                onClick = invite,
                modifier = Modifier.fillMaxSize().appGuideAnchor(GuideSection.FAMILY.takeIf { guideInvite }),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                ),
            ) {
                Icon(Icons.Rounded.PersonAdd, "Invite a member", Modifier.size(26.dp))
            }
        }
    }
}
