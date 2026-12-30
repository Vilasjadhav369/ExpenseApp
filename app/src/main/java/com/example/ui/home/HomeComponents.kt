package com.example.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.AccountTypes
import com.example.data.db.TransactionWithCategory
import com.example.domain.AccountBalanceSummary
import com.example.domain.BudgetStatus
import com.example.domain.MoneyFormatter
import com.example.domain.MonthlyBudgetSummary
import com.example.domain.MonthlyCashFlowSummary
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import com.example.domain.YearMonthKey
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.SquircleIconBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyRowStyle
import com.example.data.repository.AutoBackupRunStatus
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToLong
import kotlin.random.Random

private const val MASKED_AMOUNT = "₹••••"

@Composable
fun HomeHeroCard(
    selectedMonth: YearMonthKey,
    summary: MonthlyBudgetSummary?,
    cashFlow: MonthlyCashFlowSummary?,
    balanceHidden: Boolean = false,
    onToggleBalanceHidden: () -> Unit = {},
    onOpenMoneyReceived: () -> Unit,
    onOpenBudgets: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    backupStatusLabel: String? = null,
    backupStatusAttention: Boolean = false,
    onOpenBackupSettings: () -> Unit = {}
) {
    val ledgerColors = LocalLedgerColors.current
    val overall = summary?.overallBudget
    val receivedPaise = cashFlow?.totalReceivedPaise ?: 0L
    val spentPaise = cashFlow?.totalSpentPaise ?: (overall?.spentPaise ?: 0L)
    val remainingPaise = cashFlow?.remainingBalancePaise ?: (receivedPaise - spentPaise)
    val limitPaise = overall?.limitPaise ?: 0L
    val status = overall?.status ?: BudgetStatus.NO_BUDGET

    // Subtle deterministic grain points computed once (zero per-frame allocations)
    val grainDots = remember {
        val rng = Random(20261223)
        List(85) {
            Triple(rng.nextFloat(), rng.nextFloat(), 0.025f + rng.nextFloat() * 0.045f)
        }
    }

    // Count-up animation on first load & month/amount changes (600ms)
    val animatedAmount = remember { Animatable(0f) }
    LaunchedEffect(remainingPaise) {
        if (balanceHidden) {
            animatedAmount.snapTo(remainingPaise.toFloat())
        } else {
            animatedAmount.animateTo(
                targetValue = remainingPaise.toFloat(),
                animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
            )
        }
    }
    val displayPaise = if (animatedAmount.isRunning) animatedAmount.value.roundToLong() else remainingPaise

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, ledgerColors.heroGlassBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            ledgerColors.heroStart,
                            ledgerColors.heroEnd
                        )
                    )
                )
                .drawBehind {
                    // Ambient corner glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ledgerColors.heroGlow.copy(alpha = 0.24f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.90f, size.height * 0.14f),
                            radius = size.maxDimension * 0.62f
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.14f),
                        radius = size.maxDimension * 0.62f
                    )
                    // Fine tactile grain overlay
                    grainDots.forEach { (fx, fy, alpha) ->
                        drawCircle(
                            color = Color.White.copy(alpha = alpha),
                            radius = 1.1.dp.toPx(),
                            center = Offset(size.width * fx, size.height * fy)
                        )
                    }
                    // Subtle metallic smart-card chip detail on top-right edge
                    val chipW = 28.dp.toPx()
                    val chipH = 20.dp.toPx()
                    val chipX = size.width - chipW - 22.dp.toPx()
                    val chipY = 66.dp.toPx()
                    drawRoundRect(
                        color = ledgerColors.heroChipGold.copy(alpha = 0.22f),
                        topLeft = Offset(chipX, chipY),
                        size = Size(chipW, chipH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = ledgerColors.heroChipGold.copy(alpha = 0.55f),
                        topLeft = Offset(chipX, chipY),
                        size = Size(chipW, chipH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawLine(
                        color = ledgerColors.heroChipGold.copy(alpha = 0.40f),
                        start = Offset(chipX + chipW * 0.35f, chipY),
                        end = Offset(chipX + chipW * 0.35f, chipY + chipH),
                        strokeWidth = 0.8.dp.toPx()
                    )
                    drawLine(
                        color = ledgerColors.heroChipGold.copy(alpha = 0.40f),
                        start = Offset(chipX, chipY + chipH * 0.5f),
                        end = Offset(chipX + chipW, chipY + chipH * 0.5f),
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "LEFT THIS MONTH",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                        color = ledgerColors.heroTextMuted
                    )
                    IconButton(
                        onClick = onToggleBalanceHidden,
                        modifier = Modifier.testTag("home_toggle_balance_visibility")
                    ) {
                        Icon(
                            imageVector = if (balanceHidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (balanceHidden) "Show balances" else "Hide balances",
                            tint = ledgerColors.heroTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ledgerColors.heroGlassSurface,
                    border = BorderStroke(1.dp, ledgerColors.heroGlassBorder)
                ) {
                    Text(
                        text = selectedMonth.displayTitle(),
                        style = MaterialTheme.typography.labelSmall,
                        color = ledgerColors.heroText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (backupStatusLabel != null) {
                Surface(
                    onClick = onOpenBackupSettings,
                    shape = RoundedCornerShape(999.dp),
                    color = if (backupStatusAttention) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.90f)
                    } else {
                        ledgerColors.heroGlassSurface
                    },
                    border = BorderStroke(1.dp, ledgerColors.heroGlassBorder),
                    modifier = Modifier.testTag("home_backup_status_pill")
                ) {
                    Text(
                        text = backupStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (backupStatusAttention) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            ledgerColors.heroPositive
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            val remainingDisplay = if (balanceHidden) {
                MASKED_AMOUNT
            } else {
                when {
                    displayPaise > 0L -> MoneyFormatter.formatPaise(displayPaise)
                    displayPaise < 0L -> "-${MoneyFormatter.formatPaise(-displayPaise)}"
                    else -> MoneyFormatter.formatPaise(0L)
                }
            }
            Text(
                text = remainingDisplay,
                style = MoneyHeroStyle,
                color = if (!balanceHidden && remainingPaise < 0L) ledgerColors.heroNegative else ledgerColors.heroText,
                modifier = Modifier
                    .semantics {
                        contentDescription = if (balanceHidden) "Balance hidden" else "Left this month $remainingDisplay"
                    }
                    .testTag("home_remaining_balance_text")
            )

            // Glassmorphic Received vs My Spend 2-Column Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onOpenMoneyReceived,
                    shape = RoundedCornerShape(16.dp),
                    color = ledgerColors.heroGlassSurface,
                    border = BorderStroke(1.dp, ledgerColors.heroGlassBorder),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_received_summary_tile")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                tint = ledgerColors.heroPositive,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Received",
                                style = MaterialTheme.typography.labelMedium,
                                color = ledgerColors.heroTextMuted
                            )
                        }
                        Text(
                            text = if (balanceHidden) MASKED_AMOUNT else "+${MoneyFormatter.formatPaise(receivedPaise, trimZeroPaise = true)}",
                            style = MoneyRowStyle,
                            color = ledgerColors.heroPositive,
                            modifier = Modifier.testTag("home_month_received_text")
                        )
                    }
                }

                Surface(
                    onClick = onOpenBudgets,
                    shape = RoundedCornerShape(16.dp),
                    color = ledgerColors.heroGlassSurface,
                    border = BorderStroke(1.dp, ledgerColors.heroGlassBorder),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_spent_summary_tile")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = ledgerColors.heroTextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "My Spend",
                                style = MaterialTheme.typography.labelMedium,
                                color = ledgerColors.heroTextMuted
                            )
                        }
                        Text(
                            text = if (balanceHidden) MASKED_AMOUNT else MoneyFormatter.formatPaise(spentPaise, trimZeroPaise = true),
                            style = MoneyRowStyle,
                            color = ledgerColors.heroText,
                            modifier = Modifier.testTag("home_month_spent_text")
                        )
                    }
                }
            }

            // Monthly Budget Progress Strip on Hero Surface
            if (limitPaise > 0L && overall != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenBudgets)
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (balanceHidden) {
                                "Monthly Budget"
                            } else {
                                "Monthly Budget · ${MoneyFormatter.formatPaise(limitPaise, trimZeroPaise = true)}"
                            },
                            style = MoneyCaptionStyle,
                            color = ledgerColors.heroTextMuted
                        )
                        when (status) {
                            BudgetStatus.OVER_BUDGET -> StatusPill(
                                text = "Over Budget",
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                            BudgetStatus.WARNING -> StatusPill(
                                text = "${overall.percentUsed}% Used",
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            BudgetStatus.ON_TRACK -> StatusPill(
                                text = "${overall.percentUsed}% Used",
                                containerColor = ledgerColors.heroGlassSurface,
                                contentColor = ledgerColors.heroPositive
                            )
                            BudgetStatus.NO_BUDGET -> Unit
                        }
                    }
                    BudgetProgressBar(
                        percentUsed = overall.percentUsed,
                        status = status,
                        trackColor = ledgerColors.heroGlassSurface,
                        onHeroSurface = true,
                        label = "Monthly budget progress"
                    )
                    if (!balanceHidden) {
                        val delta = limitPaise - spentPaise
                        Text(
                            text = if (delta >= 0L) {
                                "${MoneyFormatter.formatPaise(delta, trimZeroPaise = true)} left in monthly budget"
                            } else {
                                "${MoneyFormatter.formatPaise(-delta, trimZeroPaise = true)} over monthly budget"
                            },
                            style = MoneyCaptionStyle,
                            color = if (delta >= 0L) ledgerColors.heroPositive else ledgerColors.heroNegative
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenBudgets)
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Inflows & IOUs stay isolated from budgets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ledgerColors.heroTextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Set Budget →",
                        style = MaterialTheme.typography.labelMedium,
                        color = ledgerColors.heroPositive
                    )
                }
            }
        }
    }
}

@Composable
internal fun WalletsSummaryStrip(
    wallets: List<AccountBalanceSummary>,
    balanceHidden: Boolean,
    onOpenWallets: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "WALLETS",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onOpenWallets,
                modifier = Modifier.testTag("home_wallets_transfer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Transfer")
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(wallets, key = { it.account.id }) { item ->
                val icon: ImageVector = when (item.account.type) {
                    AccountTypes.CASH -> Icons.Rounded.Payments
                    AccountTypes.CARD -> Icons.Rounded.CreditCard
                    AccountTypes.UPI_BANK -> Icons.Rounded.AccountBalance
                    else -> Icons.Rounded.AccountBalanceWallet
                }
                val accent = Color(item.account.colorArgb.toInt())
                Surface(
                    onClick = onOpenWallets,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                    modifier = Modifier
                        .width(146.dp)
                        .testTag("home_wallet_card_${item.account.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = item.account.name,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = item.account.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = if (balanceHidden) MASKED_AMOUNT else MoneyFormatter.formatPaise(
                                item.currentBalancePaise,
                                trimZeroPaise = true
                            ),
                            style = MoneyRowStyle,
                            color = if (!balanceHidden && item.currentBalancePaise < 0L) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TodaySpendCard(
    todaySpentPaise: Long,
    todayExpenseCount: Int,
    zeroSpendStreakDays: Int,
    balanceHidden: Boolean,
    onOpenExpenses: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
    LedgerCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenExpenses)
            .testTag("home_today_spend_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "TODAY'S SPEND",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (balanceHidden) MASKED_AMOUNT else MoneyFormatter.formatPaise(todaySpentPaise, trimZeroPaise = true),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        todayExpenseCount == 0 -> "Zero-spend day so far"
                        todayExpenseCount == 1 -> "1 expense logged today"
                        else -> "$todayExpenseCount expenses logged today"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (todayExpenseCount == 0) ledgerColors.owesMe else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (zeroSpendStreakDays > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$zeroSpendStreakDays-day streak",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DueRemindersCard(
    dueRules: List<HomeDueRule>,
    onLogNow: (Long, String) -> Unit,
    onEditAndLog: (HomeDueRule) -> Unit,
    onSkip: (Long, String) -> Unit,
    onManageAll: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current

    LedgerCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_due_reminders_card"),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
        borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (dueRules.size == 1) "1 Due Reminder" else "${dueRules.size} Due Reminders",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                TextButton(onClick = onManageAll) {
                    Text("See All")
                }
            }

            dueRules.take(3).forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(color = ledgerColors.hairlineBorder)
                }
                val isInflow = item.ruleType == RecurringRuleType.MONEY_RECEIVED
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.entity.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (isInflow) "Allowance" else "Expense"} · ${RecurringScheduleEngine.formatDueBadge(item.dueStatus)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isInflow) {
                                "+${MoneyFormatter.formatPaise(item.entity.amountPaise, trimZeroPaise = true)}"
                            } else {
                                MoneyFormatter.formatPaise(item.entity.amountPaise, trimZeroPaise = true)
                            },
                            style = MoneyRowStyle,
                            color = if (isInflow) ledgerColors.owesMe else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onLogNow(item.entity.id, item.entity.title) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_due_log_${item.entity.id}")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Log")
                        }
                        FilledTonalButton(
                            onClick = { onEditAndLog(item) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("home_due_edit_${item.entity.id}")
                        ) {
                            Text("Edit")
                        }
                        OutlinedButton(
                            onClick = { onSkip(item.entity.id, item.entity.title) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("home_due_skip_${item.entity.id}")
                        ) {
                            Text("Skip")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactTransactionRow(
    tx: TransactionWithCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val catColor = Color(tx.categoryColorArgb.toInt())
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            SquircleIconBadge(
                icon = CategoryVisuals.iconForKey(tx.categoryIconKey),
                tint = catColor,
                contentDescription = tx.categoryName
            )
            if (tx.isShared) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "Shared expense",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = tx.note.ifBlank { tx.categoryName },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${tx.categoryName} · ${tx.paymentMethod}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (tx.isShared) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Shared",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = LedgerDateFormatter.formatRelativeDateTime12h(tx.timestampMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = MoneyFormatter.formatPaise(tx.mySharePaise),
                style = MoneyRowStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (tx.isShared && tx.totalAmountPaise != tx.mySharePaise) {
                Text(
                    text = "Your share · Paid ${MoneyFormatter.formatPaise(tx.totalAmountPaise, trimZeroPaise = true)}",
                    style = MoneyCaptionStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
