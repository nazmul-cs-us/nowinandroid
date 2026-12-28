package com.starception.submission.feature.prayertimes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaMotion
import com.starception.submission.core.designsystem.theme.arabicContentText
import com.starception.submission.core.images.resources.Res
import com.starception.submission.core.images.resources.flaticon_open_email_5804404
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** Shared reading cards with the news-card shape and Material swipe-to-reveal interaction. */
enum class FurtherReadingKind { Quran, Hadith, Dua }

@Suppress("DEPRECATION") // The common clipboard manager supports text on both Android and iOS.
@OptIn(ExperimentalFoundationApi::class)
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
    previewContent: ReadingDetailContent = ReadingDetailContent(inlinePassage ?: copyExcerpt.orEmpty()),
    loadPreviewContent: (suspend () -> ReadingDetailContent?)? = null,
    onPreviewVisibleChange: (Boolean) -> Unit = {},
    paragraphTextAlign: TextAlign? = null,
    compactPreview: Boolean = false,
) {
    val density = LocalDensity.current
    val revealWidth = if (onDelete != null) 152.dp else 100.dp
    val revealPx = with(density) { revealWidth.toPx() }
    val measurer = rememberTextMeasurer()
    val deleteLabel = measurer.measure(AnnotatedString("Delete"), style = MaterialTheme.typography.labelLarge)
    val deleteRevealWidth = with(density) { deleteLabel.size.width.toDp() } + 24.dp + 8.dp + 32.dp
    val deleteRevealPx = with(density) { deleteRevealWidth.toPx() }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val offset = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableFloatStateOf(0f) }
    var primaryReadInProgress by remember { mutableStateOf(false) }
    var startedOpen by remember { mutableStateOf(false) }
    var gestureOriginSide by remember { mutableIntStateOf(0) }
    var startActions by remember { mutableStateOf(false) }
    var previewVisible by remember { mutableStateOf(false) }
    val previewObserver = rememberUpdatedState(onPreviewVisibleChange)
    LaunchedEffect(previewVisible) { previewObserver.value(previewVisible) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { previewObserver.value(false) } }
    val canPreview = kind != FurtherReadingKind.Quran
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
    LaunchedEffect(expanded, dragging, revealPx, deleteRevealPx, startActions, primaryReadInProgress) {
        if (!dragging && !primaryReadInProgress) offset.animateTo(
            if (!expanded) 0f else if (startActions && onDelete != null) deleteRevealPx else -revealPx,
            NiaMotion.spatialSlow())
    }
    val currentOffset = if (dragging) dragOffset else offset.value
    val reveal = (abs(currentOffset) / if (currentOffset > 0f && onDelete != null) deleteRevealPx else revealPx).coerceIn(0f, 1f)
    val actionsReady = expanded && !dragging && !primaryReadInProgress && currentOffset <= -revealPx * .99f
    val shape = RoundedCornerShape((16f + 8f * reveal).dp)
    val colors = MaterialTheme.colorScheme
    val ink = colors.onSurface
    Box(modifier.fillMaxWidth().onSizeChanged { rowWidth = it.width.toFloat() }.clipToBounds()) {
        if (currentOffset > 0f) {
            val deleteReady = onDelete != null && expanded && !dragging && currentOffset >= deleteRevealPx * .99f
            Row(Modifier.matchParentSize().then(if (deleteReady) Modifier else Modifier.clearAndSetSemantics {}),
                horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) FilledTonalButton(
                    onClick = delete, enabled = deleteReady,
                    modifier = Modifier.width(deleteRevealWidth).height(48.dp)
                        .semantics { contentDescription = "Delete recommendation: $title" },
                    shape = RoundedCornerShape((6f + 18f * reveal).dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.errorContainer, contentColor = colors.onErrorContainer,
                        disabledContainerColor = colors.errorContainer, disabledContentColor = colors.onErrorContainer),
                ) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete", style = MaterialTheme.typography.labelLarge)
                } else ReadingAction(null, "Open $title", false,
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
                    state = rememberDraggableState { delta ->
                        dragOffset = (dragOffset + delta * direction).coerceIn(
                            if (gestureOriginSide > 0) 0f else -rowWidth,
                            if (gestureOriginSide < 0) 0f else if (onDelete != null) deleteRevealPx * 1.08f else rowWidth)
                    },
                    orientation = Orientation.Horizontal,
                    enabled = !primaryReadInProgress,
                    onDragStarted = {
                        offset.stop()
                        dragOffset = offset.value
                        gestureOriginSide = when {
                            dragOffset > .5f -> 1
                            dragOffset < -.5f -> -1
                            else -> 0
                        }
                        startActions = dragOffset > 0f
                        startedOpen = dragOffset <= -revealPx * .9f
                        dragging = true
                        onExpandedChange(true)
                    },
                    onDragStopped = { velocity ->
                        offset.snapTo(dragOffset)
                        val speed = velocity * direction
                        val readFromStart = onDelete == null && dragOffset > 0f && (dragOffset > rowWidth * .5f || speed > 900f)
                        val readFromEnd = startedOpen && dragOffset < -(rowWidth + revealPx) / 2f
                        if (readFromStart || readFromEnd) {
                            requestRead(if (readFromStart) 1f else -1f)
                        } else if (onDelete != null && dragOffset > 0f) {
                            startActions = true
                            onExpandedChange(when {
                                speed < -900f -> false
                                speed > 900f -> true
                                else -> dragOffset > deleteRevealPx * .5f
                            })
                        } else {
                            startActions = false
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
                .combinedClickable(role = Role.Button, onClickLabel = "Read $title",
                    onClick = { if (expanded || reveal > .01f) onExpandedChange(false) else onOpen() },
                    onLongClickLabel = if (canPreview) "Preview details for $title" else null,
                    onLongClick = if (canPreview) ({ onExpandedChange(false); previewVisible = true }) else null)
                .semantics {
                    stateDescription = if (expanded) "Actions shown" else "Actions hidden"
                    customActions = buildList {
                        add(CustomAccessibilityAction("Read $title") { onOpen(); true })
                        if (canPreview) add(CustomAccessibilityAction("Preview details") {
                            onExpandedChange(false); previewVisible = true; true
                        })
                        if (!copyExcerpt.isNullOrBlank()) add(CustomAccessibilityAction("Copy excerpt") { copy(); true })
                        if (onDelete != null) add(CustomAccessibilityAction("Delete recommendation") { delete(); true })
                        add(CustomAccessibilityAction(if (expanded) "Hide actions" else "Show actions") {
                            onExpandedChange(!expanded); true
                        })
                    }
                },
        ) {
            val inset = if (compactPreview) 20.dp else 10.dp
            val sourceColor = when (kind) {
                FurtherReadingKind.Quran -> colors.primary
                FurtherReadingKind.Hadith -> colors.tertiary
                FurtherReadingKind.Dua -> colors.secondary
            }
            Column(Modifier.padding(start = 16.dp, end = 4.dp, top = inset, bottom = inset)) {
                Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(source, Modifier.weight(1f), style = captionStyle,
                        color = if (compactPreview) sourceColor else colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!details.isNullOrBlank()) Text(details, style = captionStyle,
                        color = colors.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (compactPreview) androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            arabicContentText(inlinePassage ?: title),
                            modifier = if (inlinePassage != null && paragraphTextAlign != null) Modifier.fillMaxWidth() else Modifier,
                            textAlign = paragraphTextAlign.takeIf { inlinePassage != null },
                            style = headlineStyle,
                            color = ink,
                            maxLines = when {
                                compactPreview && inlinePassage != null -> 4
                                compactPreview -> 1
                                inlinePassage == null -> 3
                                else -> 7
                            },
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (inlinePassage == null && !excerpt.isNullOrBlank()) AnimatedContent(
                            targetState = excerpt,
                            modifier = Modifier.fillMaxWidth(),
                            transitionSpec = { (fadeIn(NiaMotion.gentleTween(300)) togetherWith fadeOut(NiaMotion.gentleTween(180))).using(null) },
                            label = "furtherReadingExcerpt",
                        ) { text ->
                            Text(arabicContentText(text.orEmpty()), modifier = if (paragraphTextAlign != null) Modifier.fillMaxWidth() else Modifier, textAlign = paragraphTextAlign,
                                style = bodyStyle, color = colors.onSurfaceVariant, maxLines = if (compactPreview) 3 else 6, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(
                        onClick = { startActions = false; onExpandedChange(!expanded) },
                        modifier = Modifier.size(48.dp).semantics {
                            contentDescription = "${if (expanded) "Hide" else "Show"} actions for $title"
                        },
                    ) {
                        ReadingMenuToggle(if (currentOffset < 0f) reveal else 0f, colors.onSurfaceVariant)
                    }
                }
                if (!compactPreview || !translationStatus.isNullOrBlank()) Row(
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
    if (previewVisible) ReadingDetailsPopup(title, source, details, translationStatus, previewContent,
        onDismiss = { previewVisible = false }, onOpen = onOpen, loadContent = loadPreviewContent)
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
        val radius = (1.7f + .15f * progress) * unit
        val spacing = 6f + .5f * progress
        for (x in listOf(12f - spacing, 12f, 12f + spacing)) drawCircle(color, radius, point(x, 12f))
    }
}
