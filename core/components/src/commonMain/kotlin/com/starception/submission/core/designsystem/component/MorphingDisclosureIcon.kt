package com.starception.submission.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.starception.submission.core.designsystem.animation.NiaMotion

/** A continuous stroke: down chevron to minus, or a reversible sideways chevron. */
@Composable
fun MorphingDisclosureIcon(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    horizontal: Boolean = false,
) {
    val progress by animateFloatAsState(
        if (expanded) 1f else 0f,
        NiaMotion.gentleTween(NiaMotion.Duration.LONG_2),
        label = "disclosureMorph",
    )
    Canvas(modifier.size(20.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val reach = size.minDimension * .23f
        val points = if (horizontal) {
            val x = reach * (1f - 2f * progress)
            listOf(Offset(-x, -reach), Offset(x, 0f), Offset(-x, reach))
        } else {
            val y = reach * (1f - progress)
            listOf(Offset(-reach, -y / 2f), Offset(0f, y / 2f), Offset(reach, -y / 2f))
        }
        val path = Path().apply {
            points.forEachIndexed { index, offset ->
                val point = center + offset
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
        }
        drawPath(path, color, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
