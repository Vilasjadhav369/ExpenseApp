package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.BudgetStatus
import com.example.ui.theme.LocalLedgerColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalLedgerColors.current.hairlineBorder,
    elevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = elevation),
        content = content
    )
}

@Composable
fun SquircleIconBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 22.dp,
    containerAlpha: Float = 0.14f,
    borderAlpha: Float = 0.24f
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = containerAlpha))
            .border(1.dp, tint.copy(alpha = borderAlpha), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun LedgerEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    LedgerCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SquircleIconBadge(
                icon = icon,
                tint = MaterialTheme.colorScheme.primary,
                contentDescription = null,
                size = 60.dp,
                cornerRadius = 18.dp,
                iconSize = 28.dp
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun BudgetProgressBar(
    percentUsed: Int,
    status: BudgetStatus,
    modifier: Modifier = Modifier,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    onHeroSurface: Boolean = false,
    label: String = "Budget progress"
) {
    val ledgerColors = LocalLedgerColors.current
    val fillColor = if (onHeroSurface) {
        when (status) {
            BudgetStatus.OVER_BUDGET -> ledgerColors.heroNegative
            BudgetStatus.WARNING -> MaterialTheme.colorScheme.tertiaryContainer
            BudgetStatus.ON_TRACK -> ledgerColors.heroPositive
            BudgetStatus.NO_BUDGET -> ledgerColors.heroTextMuted
        }
    } else {
        when (status) {
            BudgetStatus.OVER_BUDGET -> ledgerColors.iOwe
            BudgetStatus.WARNING -> ledgerColors.budgetWarning
            BudgetStatus.ON_TRACK -> ledgerColors.owesMe
            BudgetStatus.NO_BUDGET -> MaterialTheme.colorScheme.outline
        }
    }
    val clamped = (percentUsed.coerceIn(0, 100)) / 100f
    val animatedFraction by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "budget_bar_progress"
    )
    val statusText = when (status) {
        BudgetStatus.OVER_BUDGET -> "over budget"
        BudgetStatus.WARNING -> "approaching limit"
        BudgetStatus.ON_TRACK -> "on track"
        BudgetStatus.NO_BUDGET -> "no budget set"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .semantics {
                contentDescription = "$label: $percentUsed percent used, $statusText"
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedFraction)
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(fillColor)
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor
        )
    }
}

object LedgerDateFormatter {
    fun formatDateGroupHeader(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val today = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val yesterday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return when {
            isSameDay(target, today) -> "Today"
            isSameDay(target, yesterday) -> "Yesterday"
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
                SimpleDateFormat("EEE, dd MMM", Locale.ENGLISH).format(Date(timestampMillis))
            else ->
                SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(timestampMillis))
        }
    }

    fun formatShortDate(timestampMillis: Long): String {
        return com.example.domain.PaymentDateTimeUtils.formatShortDate(timestampMillis)
    }

    fun formatTime(timestampMillis: Long): String {
        return com.example.domain.PaymentDateTimeUtils.formatTime12h(timestampMillis)
    }

    fun formatDateTime12h(timestampMillis: Long): String {
        return com.example.domain.PaymentDateTimeUtils.formatDateTime12h(timestampMillis)
    }

    fun formatRelativeDateTime12h(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        return com.example.domain.PaymentDateTimeUtils.formatRelativeDateTime12h(
            epochMillis = timestampMillis,
            nowMillis = nowMillis
        )
    }

    fun dayBucketKey(timestampMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timestampMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
