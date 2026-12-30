package com.example.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.MoneyFormatter
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import com.example.ui.components.AppleDisclosureChevron
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.HomeMonthSwitcherPill
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.SquircleIconBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyRowStyle
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalFoundationApi::class)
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
    onQuickRepeatExpense: (Long) -> Unit = {},
    onToggleBalanceHidden: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenWallets: () -> Unit = {},
    hazeState: HazeState? = null
) {
    val ledgerColors = LocalLedgerColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current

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
                title = if (state.displayName.isNotBlank()) "Hi, ${state.displayName}" else "RupeeLedger",
                actions = {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("home_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search expenses, people, and categories"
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
        var swipeAccum by remember { mutableFloatStateOf(0f) }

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
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "home_month_switcher", contentType = "switcher") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(state.canGoNextMonth) {
                                detectHorizontalDragGestures(
                                    onDragStart = { swipeAccum = 0f },
                                    onHorizontalDrag = { _, dragAmount -> swipeAccum += dragAmount },
                                    onDragEnd = {
                                        if (swipeAccum > 64f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPreviousMonth()
                                        } else if (swipeAccum < -64f && state.canGoNextMonth) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onNextMonth()
                                        }
                                        swipeAccum = 0f
                                    }
                                )
                            }
                    ) {
                        HomeMonthSwitcherPill(
                            selectedMonth = state.selectedMonth,
                            isCurrentMonth = state.isCurrentMonth,
                            canGoNextMonth = state.canGoNextMonth,
                            onPreviousMonth = onPreviousMonth,
                            onNextMonth = onNextMonth,
                            onResetToCurrentMonth = onResetToCurrentMonth
                        )
                    }
                }

                // Quick repeat strip right at the top for 2-tap daily logging
                if (state.isCurrentMonth && state.quickTemplates.isNotEmpty()) {
                    item(key = "home_quick_repeat_strip", contentType = "quick_repeat") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(state.quickTemplates, key = { it.sourceExpenseId }) { tpl ->
                                val catColor = Color(tpl.categoryColorArgb.toInt())
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onQuickRepeatExpense(tpl.sourceExpenseId)
                                    },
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
                                            text = "${tpl.title} ${MoneyFormatter.formatPaise(tpl.amountPaise, trimZeroPaise = true)}",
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

                item(key = "hero_cash_flow", contentType = "hero") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val backupLabel = when {
                            state.autoBackupStatus == com.example.data.repository.AutoBackupRunStatus.BACKING_UP ->
                                "Backup verifying…"
                            state.autoBackupStatus == com.example.data.repository.AutoBackupRunStatus.FAILED ->
                                "Backup needs attention"
                            state.autoBackupStatus == com.example.data.repository.AutoBackupRunStatus.RETRYING ->
                                "Backup retrying"
                            state.hasPendingBackupChanges && state.weeklyAutoBackupEnabled ->
                                "Backup pending"
                            state.lastVerifiedBackupAtMillis > 0L ->
                                "Backup verified"
                            else ->
                                "No verified backup"
                        }
                        val backupAttention = state.autoBackupStatus == com.example.data.repository.AutoBackupRunStatus.FAILED ||
                            state.autoBackupStatus == com.example.data.repository.AutoBackupRunStatus.RETRYING ||
                            state.lastVerifiedBackupAtMillis == 0L ||
                            state.hasPendingBackupChanges

                        HomeHeroCard(
                            selectedMonth = state.selectedMonth,
                            summary = summary,
                            cashFlow = state.cashFlow,
                            balanceHidden = state.balanceHidden,
                            onToggleBalanceHidden = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleBalanceHidden()
                            },
                            backupStatusLabel = backupLabel,
                            backupStatusAttention = backupAttention,
                            onOpenBackupSettings = onOpenSettings,
                            onOpenMoneyReceived = onOpenMoneyReceived,
                            onOpenBudgets = onOpenBudgets,
                            hazeState = hazeState
                        )

                        // Single primary quick-add capsule dock (long-press repeats last expense)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .combinedClickable(
                                        role = Role.Button,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onQuickAddExpense()
                                        },
                                        onLongClick = {
                                            val lastId = state.lastExpenseId
                                            if (lastId != null) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onQuickRepeatExpense(lastId)
                                            }
                                        },
                                        onLongClickLabel = "Repeat last expense"
                                    )
                                    .testTag("home_quick_add_expense")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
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
                                    .minimumInteractiveComponentSize()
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
                    }
                }

                if (state.isCurrentMonth) {
                    item(key = "today_spend_card", contentType = "today") {
                        TodaySpendCard(
                            todaySpentPaise = state.todaySpentPaise,
                            todayExpenseCount = state.todayExpenseCount,
                            zeroSpendStreakDays = state.streakSummary?.currentZeroSpendStreakDays ?: 0,
                            balanceHidden = state.balanceHidden,
                            onOpenExpenses = onViewAllExpenses
                        )
                    }
                }

                item(key = "due_reminders_banner", contentType = "reminders") {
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

                if (state.walletSummaries.isNotEmpty()) {
                    item(key = "wallets_strip", contentType = "wallets") {
                        WalletsSummaryStrip(
                            wallets = state.walletSummaries,
                            balanceHidden = state.balanceHidden,
                            onOpenWallets = onOpenWallets
                        )
                    }
                }

                item(key = "overview_grouped", contentType = "overview") {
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
                                            text = if (state.balanceHidden) "₹••••" else MoneyFormatter.formatPaise(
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
                                            text = if (state.balanceHidden) "₹••••" else MoneyFormatter.formatPaise(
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
                                            "Rent, mess fees & allowance reminders"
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

                item(key = "recent_transactions", contentType = "recent") {
                    if (state.recentTransactions.isEmpty()) {
                        if (state.isCurrentMonth) {
                            LedgerEmptyState(
                                icon = Icons.Rounded.ReceiptLong,
                                title = "No Expenses Yet",
                                subtitle = "Log daily spending in 2 taps or split bills with friends.",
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
                                    .padding(horizontal = 2.dp),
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
                                            text = if (state.balanceHidden) "₹••••" else MoneyFormatter.formatPaise(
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
