package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CategorySpendSlice
import com.example.domain.MoneyFormatter
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyRowStyle
import kotlin.math.atan2
import kotlin.math.hypot

private data class ArcSegment(
    val slice: CategorySpendSlice,
    val startAngle: Float,
    val sweepAngle: Float
)

@Composable
fun CategoryDonutChart(
    slices: List<CategorySpendSlice>,
    totalSpentPaise: Long,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    var selectedCategoryId by remember(slices) { mutableStateOf<Long?>(null) }

    val sweepScale by animateFloatAsState(
        targetValue = if (slices.isNotEmpty()) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "donut_sweep"
    )

    val segments = remember(slices, totalSpentPaise) {
        if (totalSpentPaise <= 0L || slices.isEmpty()) {
            emptyList()
        } else {
            val gapDegrees = if (slices.size > 1) 2.5f else 0f
            val availableDegrees = 360f - gapDegrees * slices.size
            var cursor = -90f
            slices.map { slice ->
                val ratio = slice.shareBasisPoints / 10_000f
                val sweep = (ratio * availableDegrees).coerceAtLeast(2f)
                val seg = ArcSegment(
                    slice = slice,
                    startAngle = cursor,
                    sweepAngle = sweep
                )
                cursor += sweep + gapDegrees
                seg
            }
        }
    }

    val selectedSlice = remember(slices, selectedCategoryId) {
        slices.firstOrNull { it.categoryId == selectedCategoryId }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val chartSummary = remember(slices, totalSpentPaise) {
            if (slices.isEmpty() || totalSpentPaise <= 0L) {
                "Spending breakdown chart: no spending recorded"
            } else {
                val top = slices.take(3).joinToString(", ") {
                    "${it.categoryName} ${it.shareBasisPoints / 100} percent"
                }
                "Spending breakdown chart, total ${MoneyFormatter.formatPaise(totalSpentPaise, trimZeroPaise = true)}. Top categories: $top"
            }
        }

        Box(
            modifier = Modifier.size(152.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(152.dp)
                    .semantics {
                        contentDescription = chartSummary
                    }
                    .pointerInput(segments) {
                        detectTapGestures { offset ->
                            if (segments.isEmpty()) return@detectTapGestures
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            val outerRadius = size.width / 2f
                            val innerRadius = outerRadius - 32.dp.toPx()
                            if (dist < innerRadius || dist > outerRadius) {
                                selectedCategoryId = null
                                return@detectTapGestures
                            }
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (angle < -90f) angle += 360f
                            val hit = segments.firstOrNull { seg ->
                                angle >= seg.startAngle && angle <= (seg.startAngle + seg.sweepAngle)
                            }
                            selectedCategoryId = if (hit != null && selectedCategoryId != hit.slice.categoryId) {
                                hit.slice.categoryId
                            } else {
                                null
                            }
                        }
                    }
            ) {
                val baseStrokeWidth = 20.dp.toPx()
                val activeStrokeWidth = 25.dp.toPx()
                val inset = activeStrokeWidth / 2f
                val arcSize = Size(size.width - activeStrokeWidth, size.height - activeStrokeWidth)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStrokeWidth, cap = StrokeCap.Butt)
                )

                segments.forEach { seg ->
                    val isSelected = selectedCategoryId == seg.slice.categoryId
                    val hasSelection = selectedCategoryId != null
                    val alpha = if (!hasSelection || isSelected) 1f else 0.32f
                    val strokeW = if (isSelected) activeStrokeWidth else baseStrokeWidth
                    drawArc(
                        color = Color(seg.slice.colorArgb.toInt()).copy(alpha = alpha),
                        startAngle = seg.startAngle,
                        sweepAngle = seg.sweepAngle * sweepScale,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                }
            }

            AnimatedContent(
                targetState = selectedSlice,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "donut_center_label"
            ) { active ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    if (active == null) {
                        Text(
                            text = "My Share",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = MoneyFormatter.formatCompactRupees(totalSpentPaise),
                            style = MoneyRowStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        val pct = active.shareBasisPoints / 100
                        Text(
                            text = active.categoryName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(active.colorArgb.toInt()),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = MoneyFormatter.formatCompactRupees(active.spentPaise),
                            style = MoneyRowStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            slices.take(5).forEach { slice ->
                val isSelected = selectedCategoryId == slice.categoryId
                val hasSelection = selectedCategoryId != null
                val rowAlpha = if (!hasSelection || isSelected) 1f else 0.45f
                val sliceColor = Color(slice.colorArgb.toInt())
                val shareRatio = (slice.shareBasisPoints / 10_000f).coerceIn(0.04f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) sliceColor.copy(alpha = 0.12f) else Color.Transparent
                        )
                        .minimumInteractiveComponentSize()
                        .semantics {
                            this.selected = isSelected
                            this.role = Role.Button
                            this.stateDescription = "${slice.shareBasisPoints / 100} percent of spending"
                        }
                        .clickable {
                            selectedCategoryId = if (isSelected) null else slice.categoryId
                        }
                        .heightIn(min = 38.dp)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(sliceColor.copy(alpha = rowAlpha))
                            )
                            Text(
                                text = slice.categoryName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = rowAlpha),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = MoneyFormatter.formatPaise(slice.spentPaise, trimZeroPaise = true),
                            style = MoneyCaptionStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = rowAlpha),
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(shareRatio * sweepScale)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(sliceColor.copy(alpha = rowAlpha))
                        )
                    }
                }
            }
        }
    }
}
