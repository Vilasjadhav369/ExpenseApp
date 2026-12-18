package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AnalyticsExpenseRecord
import com.example.domain.MonthInsightsSummary
import com.example.domain.MoneyFormatter
import com.example.domain.PaymentMethodBreakdown
import com.example.domain.SpendPaceStatus
import com.example.domain.SplitCalculator
import com.example.domain.WeeklySpendBucket
import com.example.domain.YearMonthKey
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyRowStyle

/**
 * Interactive Apple-style capsule month switcher for the Home dashboard.
 * Enforces 48.dp minimum interactive touch targets on all chevron and reset actions.
 */
@Composable
fun HomeMonthSwitcherPill(
    selectedMonth: YearMonthKey,
    isCurrentMonth: Boolean,
    canGoNextMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetToCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ledgerColors.hairlineBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPreviousMonth)
                        .testTag("home_prev_month"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedContent(
                    targetState = selectedMonth.displayTitle(),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "home_month_title"
                ) { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .testTag("home_selected_month_label")
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canGoNextMonth, onClick = onNextMonth)
                        .testTag("home_next_month"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next month",
                        tint = if (canGoNextMonth) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (!isCurrentMonth) {
            Surface(
                onClick = onResetToCurrentMonth,
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("home_jump_current_month")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "This Month",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

private data class PaceInsightChip(
    val icon: ImageVector,
    val text: String,
    val tint: Color
)

/**
 * Smart Daily Spend Pace & Offline Insights card for the Home dashboard.
 */
@Composable
fun SpendPaceCard(
    insights: MonthInsightsSummary,
    onOpenReports: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    val pace = insights.pace

    val (badgeText, badgeContainer, badgeContent) = when (pace.paceStatus) {
        SpendPaceStatus.UNDER_PACE -> Triple(
            "Under Pace",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        SpendPaceStatus.ON_PACE -> Triple(
            "On Pace",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        SpendPaceStatus.OVER_PACE -> Triple(
            "Fast Pace",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        SpendPaceStatus.NO_DATA -> Triple(
            "Ready",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    val insightChips = buildList {
        if (pace.savingsRatePercent != null && pace.totalReceivedPaise > 0L) {
            val savedText = if (pace.savingsRatePercent >= 0) {
                "Saving ${pace.savingsRatePercent}% of inflows"
            } else {
                "Spending exceeds inflows"
            }
            add(
                PaceInsightChip(
                    icon = Icons.Rounded.Savings,
                    text = savedText,
                    tint = if (pace.savingsRatePercent >= 0) ledgerColors.owesMe else ledgerColors.iOwe
                )
            )
        }

        val topMethod = insights.paymentBreakdown.firstOrNull()
        if (topMethod != null && pace.totalSpentPaise > 0L) {
            val pct = topMethod.shareBasisPoints / 100
            add(
                PaceInsightChip(
                    icon = iconForPaymentMethod(topMethod.method),
                    text = "${topMethod.method} is $pct% of spend",
                    tint = MaterialTheme.colorScheme.primary
                )
            )
        }

        insights.topCategoryIncrease?.let { inc ->
            add(
                PaceInsightChip(
                    icon = Icons.AutoMirrored.Rounded.TrendingUp,
                    text = "${inc.categoryName} +${MoneyFormatter.formatCompactRupees(inc.deltaPaise)} vs last mo",
                    tint = ledgerColors.budgetWarning
                )
            )
        }

        if (pace.isCurrentMonth && pace.noSpendDaysCount > 0) {
            val label = if (pace.noSpendDaysCount == 1) "1 zero-spend day" else "${pace.noSpendDaysCount} zero-spend days"
            add(
                PaceInsightChip(
                    icon = Icons.Rounded.Schedule,
                    text = label,
                    tint = ledgerColors.owesMe
                )
            )
        }

        insights.peakDayOfWeekLabel?.let { dow ->
            add(
                PaceInsightChip(
                    icon = Icons.Rounded.Insights,
                    text = "Peak spend on $dow",
                    tint = MaterialTheme.colorScheme.tertiary
                )
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleSectionHeader("Smart Pace & Insights")
            TextButton(
                onClick = onOpenReports,
                modifier = Modifier.testTag("home_pace_open_reports")
            ) {
                Text("Full Report")
            }
        }

        LedgerCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_spend_pace_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header row with pace badge + day counter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (pace.isCurrentMonth) {
                                "Day ${pace.elapsedDays} of ${pace.totalDaysInMonth}"
                            } else {
                                "${pace.totalDaysInMonth} days · ${pace.txCount} expenses"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (pace.isCurrentMonth) {
                                "Projected: ${MoneyFormatter.formatPaise(pace.projectedMonthEndPaise, trimZeroPaise = true)} by month end"
                            } else {
                                "Completed month summary"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = badgeText,
                        containerColor = badgeContainer,
                        contentColor = badgeContent
                    )
                }

                // 3-Metric Apple Stat Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PaceMetricCell(
                        label = "Daily Avg",
                        value = MoneyFormatter.formatPaise(pace.dailyAveragePaise, trimZeroPaise = true),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pace_daily_avg")
                    )

                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        thickness = 0.5.dp,
                        color = ledgerColors.subtleSeparator
                    )

                    if (pace.isCurrentMonth && pace.safeDailyAllowancePaise != null) {
                        val safeVal = pace.safeDailyAllowancePaise
                        val safeDisplay = if (safeVal >= 0L) {
                            MoneyFormatter.formatPaise(safeVal, trimZeroPaise = true)
                        } else {
                            "₹0"
                        }
                        PaceMetricCell(
                            label = "Safe / Day",
                            value = safeDisplay,
                            valueColor = if (safeVal >= 0L) ledgerColors.owesMe else ledgerColors.iOwe,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pace_safe_daily")
                        )
                    } else {
                        PaceMetricCell(
                            label = if (pace.isCurrentMonth) "Projected" else "No-Spend Days",
                            value = if (pace.isCurrentMonth) {
                                MoneyFormatter.formatCompactRupees(pace.projectedMonthEndPaise)
                            } else {
                                "${pace.noSpendDaysCount}d"
                            },
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pace_projected_or_nospend")
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier.height(32.dp),
                        thickness = 0.5.dp,
                        color = ledgerColors.subtleSeparator
                    )

                    val momPercent = pace.monthOverMonthDeltaPercent
                    val momText = when {
                        momPercent != null -> {
                            val sign = if (momPercent > 0) "+" else ""
                            "$sign$momPercent%"
                        }
                        pace.monthOverMonthDeltaPaise > 0L ->
                            "+${MoneyFormatter.formatCompactRupees(pace.monthOverMonthDeltaPaise)}"
                        else -> "—"
                    }
                    val momColor = when {
                        pace.previousPeriodSpentPaise == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                        pace.monthOverMonthDeltaPaise <= 0L -> ledgerColors.owesMe
                        else -> ledgerColors.iOwe
                    }
                    PaceMetricCell(
                        label = if (pace.isSameDayToDateComparison) "vs Last Mo (Same Days)" else "vs Prior Mo",
                        value = momText,
                        valueColor = momColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pace_mom_delta")
                    )
                }

                // Dual-Track Pace Progress Bar (Calendar vs Budget/Inflow)
                if (pace.anchorLimitPaise > 0L && pace.anchorLabel != null) {
                    val spendFraction = (pace.anchorUsedPercent / 100f).coerceIn(0f, 1f)
                    val animatedSpend by animateFloatAsState(
                        targetValue = spendFraction,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "pace_spend_bar"
                    )
                    val calendarFraction = (pace.monthProgressPercent / 100f).coerceIn(0f, 1f)

                    val barColor = when (pace.paceStatus) {
                        SpendPaceStatus.OVER_PACE -> ledgerColors.iOwe
                        SpendPaceStatus.ON_PACE -> MaterialTheme.colorScheme.primary
                        SpendPaceStatus.UNDER_PACE -> ledgerColors.owesMe
                        SpendPaceStatus.NO_DATA -> MaterialTheme.colorScheme.primary
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${pace.anchorLabel} Used: ${pace.anchorUsedPercent}%",
                                style = MoneyCaptionStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Month Elapsed: ${pace.monthProgressPercent}%",
                                style = MoneyCaptionStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedSpend)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(barColor)
                            )
                            if (pace.isCurrentMonth && calendarFraction > 0f && calendarFraction < 1f) {
                                val markerX = maxWidth * calendarFraction
                                Box(
                                    modifier = Modifier
                                        .offset(x = (markerX - 1.5.dp).coerceAtLeast(0.dp))
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                )
                            }
                        }
                    }
                }

                // Offline Insight Pills
                if (insightChips.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(insightChips, key = { it.text }) { chip ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = chip.tint.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, chip.tint.copy(alpha = 0.22f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = chip.icon,
                                        contentDescription = null,
                                        tint = chip.tint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = chip.text,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaceMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MoneyRowStyle,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Reports Tab: Weekly Spending Rhythm (W1-W5) bar card + Peak Day highlight.
 */
@Composable
fun WeeklyRhythmCard(
    monthTitle: String,
    weeklyBuckets: List<WeeklySpendBucket>,
    peakDayOfWeekLabel: String?,
    peakDayOfWeekSpentPaise: Long,
    modifier: Modifier = Modifier
) {
    val maxWeekPaise = weeklyBuckets.maxOfOrNull { it.spentPaise }?.coerceAtLeast(1L) ?: 1L

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppleSectionHeader("Weekly Rhythm · $monthTitle")
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    weeklyBuckets.forEach { bucket ->
                        val ratio = if (bucket.spentPaise > 0L) {
                            (bucket.spentPaise.toFloat() / maxWeekPaise.toFloat()).coerceIn(0.08f, 1f)
                        } else {
                            0.04f
                        }
                        val animatedRatio by animateFloatAsState(
                            targetValue = ratio,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "week_bar_${bucket.weekIndex}"
                        )
                        val isPeak = bucket.spentPaise > 0L && bucket.spentPaise == maxWeekPaise

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            if (bucket.spentPaise > 0L) {
                                Text(
                                    text = MoneyFormatter.formatCompactRupees(bucket.spentPaise),
                                    style = MoneyCaptionStyle,
                                    color = if (isPeak) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.58f)
                                    .weight(1f, fill = false)
                                    .height(74.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animatedRatio)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                        .background(
                                            when {
                                                bucket.spentPaise == 0L -> MaterialTheme.colorScheme.surfaceVariant
                                                isPeak -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                                            }
                                        )
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = bucket.weekLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = bucket.dayRangeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (peakDayOfWeekLabel != null && peakDayOfWeekSpentPaise > 0L) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Highest spend day: $peakDayOfWeekLabel (${MoneyFormatter.formatPaise(peakDayOfWeekSpentPaise, trimZeroPaise = true)} total)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Reports Tab: Payment Mode Breakdown & Shared vs Solo Spend Mix.
 */
@Composable
fun PaymentMixCard(
    paymentBreakdown: List<PaymentMethodBreakdown>,
    sharedSpentPaise: Long,
    soloSpentPaise: Long,
    modifier: Modifier = Modifier
) {
    val totalSpend = sharedSpentPaise + soloSpentPaise
    if (paymentBreakdown.isEmpty() || totalSpend <= 0L) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppleSectionHeader("Payment Mix & Split Ratio")
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                paymentBreakdown.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        AppleInsetDivider(startIndent = 46.dp)
                    }
                    val pctText = SplitCalculator.formatBasisPoints(item.shareBasisPoints)
                    val ratio = (item.shareBasisPoints / 10_000f).coerceIn(0.03f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SquircleIconBadge(
                                    icon = iconForPaymentMethod(item.method),
                                    tint = MaterialTheme.colorScheme.primary,
                                    contentDescription = item.method,
                                    size = 34.dp,
                                    cornerRadius = 10.dp,
                                    iconSize = 17.dp
                                )
                                Column {
                                    Text(item.method, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${item.txCount} ${if (item.txCount == 1) "payment" else "payments"} · $pctText%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = MoneyFormatter.formatPaise(item.spentPaise, trimZeroPaise = true),
                                style = MoneyRowStyle
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                            )
                        }
                    }
                }

                // Solo vs Shared summary strip
                val sharedPct = ((sharedSpentPaise * 100L) / totalSpend).toInt()
                val soloPct = 100 - sharedPct
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Solo $soloPct% · Shared $sharedPct%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${MoneyFormatter.formatCompactRupees(sharedSpentPaise)} shared",
                            style = MoneyCaptionStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reports Tab: Top 3 Single Largest Expenses for the selected month.
 */
@Composable
fun TopExpensesCard(
    topExpenses: List<AnalyticsExpenseRecord>,
    onInspectExpense: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (topExpenses.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppleSectionHeader("Largest Expenses")
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
            topExpenses.forEachIndexed { idx, tx ->
                if (idx > 0) {
                    AppleInsetDivider(startIndent = 68.dp)
                }
                val catColor = Color(tx.categoryColorArgb.toInt())
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInspectExpense(tx.id) }
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                        .testTag("report_top_expense_${tx.id}"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SquircleIconBadge(
                        icon = CategoryVisuals.iconForKey(tx.categoryIconKey),
                        tint = catColor,
                        contentDescription = tx.categoryName,
                        size = 40.dp,
                        cornerRadius = 12.dp,
                        iconSize = 20.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = tx.note.ifBlank { tx.categoryName },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${tx.categoryName} · ${LedgerDateFormatter.formatRelativeDateTime12h(tx.timestampMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = MoneyFormatter.formatPaise(tx.mySharePaise, trimZeroPaise = true),
                        style = MoneyRowStyle
                    )
                    AppleDisclosureChevron()
                }
            }
        }
    }
}

private fun iconForPaymentMethod(method: String): ImageVector {
    return when (method.trim().lowercase()) {
        "upi" -> Icons.Rounded.QrCode2
        "cash" -> Icons.Rounded.Payments
        "card" -> Icons.Rounded.CreditCard
        "bank" -> Icons.Rounded.AccountBalance
        else -> Icons.AutoMirrored.Rounded.TrendingDown
    }
}
