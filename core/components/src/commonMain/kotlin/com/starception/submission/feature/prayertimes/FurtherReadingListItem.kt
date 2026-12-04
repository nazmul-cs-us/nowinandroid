package com.starception.submission.feature.prayertimes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaMotion
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.flaticon_open_email_5804404
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** Shared reading cards with the news-card shape and Material swipe-to-reveal interaction. */
enum class FurtherReadingKind { Quran, Hadith, Dua }

@Suppress("DEPRECATION") // The common clipboard manager supports text on both Android and iOS.
@Composable
fun FurtherReadingListItem(
    title: String,
    source: String,
    details: String?,
    excerpt: String?,
    kind: FurtherReadingKind,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    last: Boolean = false,
    headlineStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    captionStyle: TextStyle = MaterialTheme.typography.labelSmall,
    bodyStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    translationStatus: String? = null,
    onDelete: (() -> Unit)? = null,
    copyExcerpt: String? = excerpt,
    inlinePassage: String? = null,
) {
    val density = LocalDensity.current
    val revealWidth = if (onDelete != null) 152.dp else 100.dp
    val revealPx = with(density) { revealWidth.toPx() }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val offset = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableFloatStateOf(0f) }
    var primaryReadInProgress by remember { mutableStateOf(false) }
    var startedOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentOpen = rememberUpdatedState(onOpen)
    val currentExpanded = rememberUpdatedState(onExpandedChange)
    val requestRead: (Float) -> Unit = { side ->
        if (!primaryReadInProgress) {
            primaryReadInProgress = true
            scope.launch {
                try {
                    offset.animateTo(rowWidth * side, NiaMotion.gentleTween(400))
                    currentExpanded.value(false)
                    currentOpen.value()
                } finally {
                    offset.snapTo(0f)
                    primaryReadInProgress = false
                }
            }
        }
    }
    val clipboard = LocalClipboardManager.current
    val copy = {
        clipboard.setText(AnnotatedString(listOfNotNull(
            source, title.takeUnless { copyExcerpt?.startsWith(it) == true }, copyExcerpt, details, translationStatus,
        )
            .filter(String::isNotBlank).joinToString("\n\n")))
        onExpandedChange(false)
    }
    val delete = {
        onExpandedChange(false)
        onDelete?.invoke()
        Unit
    }
    LaunchedEffect(expanded, dragging, revealPx, primaryReadInProgress) {
        if (!dragging && !primaryReadInProgress) offset.animateTo(if (expanded) -revealPx else 0f, NiaMotion.gentleTween())
    }
    val currentOffset = if (dragging) dragOffset else offset.value
    val reveal = (abs(currentOffset) / revealPx).coerceIn(0f, 1f)
    val actionsReady = expanded && !dragging && !primaryReadInProgress && currentOffset <= -revealPx * .99f
    val shape = RoundedCornerShape(16.dp)
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface
    Box(modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width.toFloat() }.clipToBounds()) {
        if (currentOffset > 0f) {
            Row(Modifier.matchParentSize().clearAndSetSemantics {}, horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                ReadingAction(null, "Open $title", false,
                    Modifier.width(48.dp).height(48.dp), progress = 1f, primary = true) {}
            }
        }
        if (currentOffset <= 0f && (expanded || reveal > 0f)) {
            Row(
                Modifier.matchParentSize()
                    .then(if (actionsReady) Modifier else Modifier.clearAndSetSemantics {}),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.width(revealWidth * reveal).height(48.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp * reveal),
                ) {
                    if (onDelete != null) ReadingAction(
                        Icons.Outlined.Delete, "Delete recommendation: $title", actionsReady,
                        Modifier.weight(1f).height(48.dp), progress = actionMorphProgress(reveal, .24f),
                        primary = false, destructive = true, onClick = delete,
                    )
                    ReadingAction(
                        Icons.Outlined.ContentCopy,
                        "Copy excerpt from $title", actionsReady && !copyExcerpt.isNullOrBlank(),
                        Modifier.weight(1f).height(48.dp), progress = actionMorphProgress(reveal, .12f),
                        primary = false, onClick = copy,
                    )
                    ReadingAction(
                        null, "Open $title", actionsReady,
                        Modifier.weight(1f).height(48.dp), progress = actionMorphProgress(reveal, 0f), primary = true,
                    ) { onExpandedChange(false); onOpen() }
                }
            }
        }
        Surface(
            shape = shape,
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
                .offset { IntOffset((currentOffset * direction).roundToInt(), 0) }
                .draggable(
                    state = rememberDraggableState { delta -> dragOffset = (dragOffset + delta * direction).coerceIn(-rowWidth, rowWidth) },
                    orientation = Orientation.Horizontal,
                    enabled = !primaryReadInProgress,
                    onDragStarted = {
                        offset.stop()
                        dragOffset = offset.value
                        startedOpen = dragOffset <= -revealPx * .9f
                        dragging = true
                        onExpandedChange(true)
                    },
                    onDragStopped = { velocity ->
                        offset.snapTo(dragOffset)
                        val speed = velocity * direction
                        val readFromStart = dragOffset > 0f && (dragOffset > rowWidth * .5f || speed > 900f)
                        val readFromEnd = startedOpen && dragOffset < -(rowWidth + revealPx) / 2f
                        if (readFromStart || readFromEnd) {
                            requestRead(if (readFromStart) 1f else -1f)
                        } else {
                            val open = when {
                                dragOffset >= 0f -> false
                                speed < -900f -> true
                                speed > 900f -> false
                                else -> dragOffset < -revealPx * .5f
                            }
                            onExpandedChange(open)
                        }
                        dragging = false
                    },
                )
                .clickable(role = Role.Button, onClickLabel = "Read $title") {
                    if (expanded || reveal > .01f) onExpandedChange(false) else onOpen()
                }
                .semantics {
                    stateDescription = if (expanded) "Actions shown" else "Actions hidden"
                    customActions = buildList {
                        add(CustomAccessibilityAction("Read $title") { onOpen(); true })
                        if (!copyExcerpt.isNullOrBlank()) add(CustomAccessibilityAction("Copy excerpt") { copy(); true })
                        if (onDelete != null) add(CustomAccessibilityAction("Delete recommendation") { delete(); true })
                        add(CustomAccessibilityAction(if (expanded) "Hide actions" else "Show actions") {
                            onExpandedChange(!expanded); true
                        })
                    }
                },
        ) {
            Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(source, Modifier.weight(1f), style = captionStyle, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!details.isNullOrBlank()) Text(details, style = captionStyle,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            inlinePassage ?: title,
                            style = headlineStyle,
                            color = ink,
                            maxLines = if (inlinePassage == null) 3 else 7,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (inlinePassage == null && !excerpt.isNullOrBlank()) AnimatedContent(
                            targetState = excerpt,
                            modifier = Modifier.fillMaxWidth(),
                            transitionSpec = { (fadeIn(NiaMotion.gentleTween(300)) togetherWith fadeOut(NiaMotion.gentleTween(180))).using(null) },
                            label = "furtherReadingExcerpt",
                        ) { text ->
                            Text(text.orEmpty(), style = bodyStyle, color = colors.onSurfaceVariant, maxLines = 6, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(
                        onClick = { onExpandedChange(!expanded) },
                        modifier = Modifier.size(48.dp).semantics {
                            contentDescription = "${if (expanded) "Hide" else "Show"} actions for $title"
                        },
                    ) {
                        ReadingMenuToggle(if (currentOffset < 0f) reveal else 0f, colors.onSurfaceVariant)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 3.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(kind.name, style = captionStyle, color = colors.onSurfaceVariant)
                    if (!translationStatus.isNullOrBlank()) Text(
                        translationStatus, Modifier.weight(1f),
                        style = captionStyle, color = colors.onSurfaceVariant, textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingAction(
    icon: ImageVector?,
    description: String,
    enabled: Boolean,
    modifier: Modifier,
    progress: Float,
    primary: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (container, ink) = when {
        destructive -> colors.errorContainer to colors.onErrorContainer
        primary -> colors.primary to colors.onPrimary
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    FilledIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape((6 + 18 * progress).dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = container, contentColor = ink,
            disabledContainerColor = container, disabledContentColor = ink,
        ),
    ) {
        val iconModifier = Modifier.size(24.dp).graphicsLayer { alpha = progress }
        if (icon == null) Icon(painterResource(Res.drawable.flaticon_open_email_5804404), description, iconModifier)
        else Icon(icon, description, iconModifier)
    }
}


private fun actionMorphProgress(reveal: Float, delay: Float): Float {
    val progress = ((reveal - delay) / (1f - delay)).coerceIn(0f, 1f)
    return progress * progress * (3f - 2f * progress)
}

@Composable
private fun ReadingMenuToggle(reveal: Float, color: Color) {
    val progress = actionMorphProgress(reveal, 0f)
    Canvas(Modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun mix(start: Float, end: Float) = start + (end - start) * progress
        val radius = mix(1.7f, 1f) * unit
        if (progress < 1f) drawCircle(color, 1.7f * (1f - progress) * unit, point(12f, 12f))
        if (progress == 0f) {
            drawCircle(color, radius, point(6f, 12f))
            drawCircle(color, radius, point(18f, 12f))
        } else {
            drawLine(color, point(6f, mix(12f, 6f)), point(mix(6f, 18f), mix(12f, 18f)), radius * 2f, StrokeCap.Round)
            drawLine(color, point(18f, mix(12f, 6f)), point(mix(18f, 6f), mix(12f, 18f)), radius * 2f, StrokeCap.Round)
        }
    }
}
