package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.TransactionWithCategory
import com.example.domain.BudgetStatus
import com.example.domain.MoneyFormatter
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import com.example.ui.components.AppleDisclosureChevron
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.HomeMonthSwitcherPill
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.SpendPaceCard
import com.example.ui.components.SquircleIconBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyRowStyle

@Composable
fun HomeScreen(
    state: HomeUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetToCurrentMonth: () -> Unit,
    onQuickAddExpense: () -> Unit,
    onQuickAddReceived: () -> Unit,
    onOpenMoneyReceived: () -> Unit,
    onOpenRecurringRules: () -> Unit,
    onLogDueRuleNow: (Long, String) -> Unit,
    onEditDueExpenseRule: (Long) -> Unit,
    onEditDueReceivedRule: (Long) -> Unit,
    onSkipDueRule: (Long, String) -> Unit,
    onClearFeedback: () -> Unit,
    onEditExpense: (Long) -> Unit,
    onViewAllExpenses: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onQuickRepeatExpense: (Long) -> Unit = {}
) {
    val ledgerColors = LocalLedgerColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearFeedback()
    }

    val groupedRecent = remember(state.recentTransactions) {
        state.recentTransactions
            .groupBy { LedgerDateFormatter.dayBucketKey(it.timestampMillis) }
            .toList()
            .sortedByDescending { it.first }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppleLargeTitleHeader(
                title = "RupeeLedger",
                actions = {
                    IconButton(
                        onClick = onOpenRecurringRules,
                        modifier = Modifier.testTag("home_recurring_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = "Recurring & Reminders"
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onQuickAddExpense,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.testTag("home_quick_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Expense")
            }
        }
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val summary = state.monthlySummary
        val cashFlow = state.cashFlow

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 0. Interactive Home Month Switcher
                item(key = "home_month_switcher") {
                    HomeMonthSwitcherPill(
                        selectedMonth = state.selectedMonth,
                        isCurrentMonth = state.isCurrentMonth,
                        canGoNextMonth = state.canGoNextMonth,
                        onPreviousMonth = onPreviousMonth,
                        onNextMonth = onNextMonth,
                        onResetToCurrentMonth = onResetToCurrentMonth
                    )
                }

                // 0b. Contextual Due Recurring & Allowance Reminders Banner (current month only)
                item(key = "due_reminders_banner") {
                    AnimatedVisibility(
                        visible = state.isCurrentMonth && state.dueRecurringRules.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        DueRemindersCard(
                            dueRules = state.dueRecurringRules,
                            onLogNow = onLogDueRuleNow,
                            onEditAndLog = { rule ->
                                if (rule.ruleType == RecurringRuleType.EXPENSE) {
                                    onEditDueExpenseRule(rule.entity.id)
                                } else {
                                    onEditDueReceivedRule(rule.entity.id)
                                }
                            },
                            onSkip = onSkipDueRule,
                            onManageAll = onOpenRecurringRules
                        )
                    }
                }

                // 1. Apple Wallet Hero Card + Dual Quick-Add Pill Actions
                item(key = "hero_cash_flow") {
                    val overall = summary?.overallBudget
                    val receivedPaise = cashFlow?.totalReceivedPaise ?: 0L
                    val spentPaise = cashFlow?.totalSpentPaise ?: (overall?.spentPaise ?: 0L)
                    val remainingPaise = cashFlow?.remainingBalancePaise ?: (receivedPaise - spentPaise)
                    val limitPaise = overall?.limitPaise ?: 0L
                    val status = overall?.status ?: BudgetStatus.NO_BUDGET

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            border = BorderStroke(1.dp, ledgerColors.heroGlassBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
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
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    ledgerColors.heroGlow.copy(alpha = 0.25f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(size.width * 0.90f, size.height * 0.12f),
                                                radius = size.maxDimension * 0.62f
                                            ),
                                            center = Offset(size.width * 0.90f, size.height * 0.12f),
                                            radius = size.maxDimension * 0.62f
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
                                    Text(
                                        text = "REMAINING BALANCE",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                                        color = ledgerColors.heroTextMuted
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = ledgerColors.heroGlassSurface,
                                        border = BorderStroke(1.dp, ledgerColors.heroGlassBorder)
                                    ) {
                                        Text(
                                            text = "Wallet · ${state.selectedMonth.displayTitle()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ledgerColors.heroText,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                val remainingDisplay = when {
                                    remainingPaise > 0L -> MoneyFormatter.formatPaise(remainingPaise)
                                    remainingPaise < 0L -> "-${MoneyFormatter.formatPaise(-remainingPaise)}"
                                    else -> MoneyFormatter.formatPaise(0L)
                                }
                                Text(
                                    text = remainingDisplay,
                                    style = MoneyHeroStyle,
                                    color = if (remainingPaise < 0L) ledgerColors.heroNegative else ledgerColors.heroText,
                                    modifier = Modifier.testTag("home_remaining_balance_text")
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
                                                text = "+${MoneyFormatter.formatPaise(receivedPaise, trimZeroPaise = true)}",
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
                                                text = MoneyFormatter.formatPaise(spentPaise, trimZeroPaise = true),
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
                                                text = "Monthly Budget · ${MoneyFormatter.formatPaise(limitPaise, trimZeroPaise = true)}",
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
                                            onHeroSurface = true
                                        )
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
                                            text = "Inflows & IOUs stay isolated from spending limits.",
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

                        // Apple Capsule Dual Quick-Add Dock
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = onQuickAddExpense,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_quick_add_expense")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Add Expense",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            FilledTonalButton(
                                onClick = onQuickAddReceived,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("home_quick_add_received")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Money Received",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (state.isCurrentMonth && state.quickTemplates.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(end = 6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(state.quickTemplates, key = { it.sourceExpenseId }) { tpl ->
                                    val catColor = Color(tpl.categoryColorArgb.toInt())
                                    Surface(
                                        onClick = { onQuickRepeatExpense(tpl.sourceExpenseId) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("home_quick_repeat_${tpl.sourceExpenseId}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                tint = catColor,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Repeat · ${tpl.title} ${MoneyFormatter.formatPaise(tpl.amountPaise, trimZeroPaise = true)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Inset Grouped Overview (People Ledger & Recurring Reminders)
                item(key = "overview_grouped") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Overview")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenPeople)
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("home_people_summary_card"),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SquircleIconBadge(
                                    icon = Icons.Rounded.Groups,
                                    tint = MaterialTheme.colorScheme.primary,
                                    contentDescription = "People Ledger"
                                )

                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Owed to You",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = MoneyFormatter.formatPaise(
                                                state.peopleSummary.totalOwedToMePaise,
                                                trimZeroPaise = true
                                            ),
                                            style = MoneyRowStyle,
                                            color = ledgerColors.owesMe
                                        )
                                    }

                                    VerticalDivider(
                                        modifier = Modifier
                                            .height(30.dp)
                                            .padding(horizontal = 10.dp),
                                        color = ledgerColors.hairlineBorder
                                    )

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(
                                            text = "You Owe",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = MoneyFormatter.formatPaise(
                                                state.peopleSummary.totalIOwePaise,
                                                trimZeroPaise = true
                                            ),
                                            style = MoneyRowStyle,
                                            color = ledgerColors.iOwe
                                        )
                                    }
                                }

                                AppleDisclosureChevron()
                            }

                            AppleInsetDivider(startIndent = 72.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenRecurringRules)
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("home_recurring_summary_card"),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SquircleIconBadge(
                                    icon = Icons.Rounded.Repeat,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    contentDescription = "Recurring & Allowances"
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Recurring & Allowances",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    val subText = when {
                                        state.dueRecurringRules.isNotEmpty() ->
                                            "${state.dueRecurringRules.size} due now · ${state.activeRecurringCount} active"
                                        state.nextUpcomingRule != null ->
                                            "Next: ${state.nextUpcomingRule.entity.title} (${RecurringScheduleEngine.formatDueBadge(state.nextUpcomingRule.dueStatus)})"
                                        else ->
                                            "Rent, mess fees & parent allowance reminders"
                                    }
                                    Text(
                                        text = subText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                AppleDisclosureChevron()
                            }
                        }
                    }
                }

                // 2b. Smart Daily Spend Pace & Offline Insights
                state.insights?.let { monthInsights ->
                    item(key = "smart_spend_pace") {
                        SpendPaceCard(
                            insights = monthInsights,
                            onOpenReports = onOpenBudgets
                        )
                    }
                }

                // 3. Interactive Category Donut Chart Card
                item(key = "category_donut") {
                    val slices = summary?.categorySlices.orEmpty()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppleSectionHeader("Spending Breakdown")
                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "By Category",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (slices.isNotEmpty()) {
                                            Text(
                                                text = "Tap any slice or row to inspect",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TextButton(onClick = onOpenBudgets) {
                                        Text("Reports")
                                    }
                                }
                                if (slices.isEmpty()) {
                                    Text(
                                        text = "Your monthly category breakdown will appear once you add expenses.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else {
                                    CategoryDonutChart(
                                        slices = slices,
                                        totalSpentPaise = summary?.totalSpentPaise ?: 0L
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Date-Grouped Recent Activity
                item(key = "recent_transactions") {
                    if (state.recentTransactions.isEmpty()) {
                        if (state.isCurrentMonth) {
                            LedgerEmptyState(
                                icon = Icons.Rounded.ReceiptLong,
                                title = "No Expenses Yet",
                                subtitle = "Track daily spending or split bills with friends in under 5 seconds.",
                                actionLabel = "Log First Expense",
                                actionTestTag = "home_empty_add_expense",
                                onAction = onQuickAddExpense
                            )
                        } else {
                            LedgerEmptyState(
                                icon = Icons.Rounded.ReceiptLong,
                                title = "No Activity in ${state.selectedMonth.displayTitle()}",
                                subtitle = "Jump back to the current month or log an expense dated in this month.",
                                actionLabel = "Back to This Month",
                                actionTestTag = "home_empty_jump_current",
                                onAction = onResetToCurrentMonth
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppleSectionHeader("Recent Activity")
                                TextButton(
                                    onClick = onViewAllExpenses,
                                    modifier = Modifier.testTag("home_view_all_expenses")
                                ) {
                                    Text("View All")
                                }
                            }

                            groupedRecent.forEach { (dayBucket, itemsForDay) ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = LedgerDateFormatter.formatDateGroupHeader(dayBucket),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = MoneyFormatter.formatPaise(
                                                itemsForDay.sumOf { it.mySharePaise },
                                                trimZeroPaise = true
                                            ),
                                            style = MoneyCaptionStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                                        itemsForDay.forEachIndexed { idx, tx ->
                                            if (idx > 0) {
                                                AppleInsetDivider(startIndent = 72.dp)
                                            }
                                            CompactTransactionRow(
                                                tx = tx,
                                                onClick = { onEditExpense(tx.id) }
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
    }
}

@Composable
private fun DueRemindersCard(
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
                        modifier = Modifier.size(11.dp)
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
                    text = "of ${MoneyFormatter.formatPaise(tx.totalAmountPaise, trimZeroPaise = true)}",
                    style = MoneyCaptionStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
