package com.example.ui.budgets

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.SavingsGoalEntity
import com.example.domain.BudgetProgress
import com.example.domain.BudgetStatus
import com.example.domain.MoneyFormatter
import com.example.domain.SplitCalculator
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.SpendPaceCard
import com.example.ui.reports.ReportCardData
import com.example.ui.reports.ReportCardRenderer
import kotlinx.coroutines.launch
import com.example.ui.components.AppleDisclosureChevron
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.AppleSheetHeader
import com.example.ui.components.BudgetProgressBar
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.CupertinoSegmentedControl
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.MoneySourceVisuals
import com.example.ui.components.PaymentMixCard
import com.example.ui.components.SixMonthTrendChart
import com.example.ui.components.SquircleIconBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TopExpensesCard
import com.example.ui.components.WeeklyRhythmCard
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyRowStyle
import com.example.ui.theme.MoneyTitleStyle

@Composable
fun BudgetsReportsScreen(
    state: BudgetsReportsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveBudget: (Long?, Long) -> Unit,
    onInspectExpense: (Long) -> Unit = {},
    onCopyFromPreviousMonth: () -> Unit = {},
    onClearFeedback: () -> Unit = {},
    modifier: Modifier = Modifier,
    onSaveSavingsGoal: (String, Long, Long) -> Unit = { _, _, _ -> },
    onContributeSavingsGoal: (Long, Long) -> Unit = { _, _ -> },
    onDeleteSavingsGoal: (Long) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Budgets, 1 = Reports
    var editingBudget by remember { mutableStateOf<BudgetProgress?>(null) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearFeedback()
    }

    if (showAddGoalDialog) {
        AddSavingsGoalDialog(
            onDismiss = { showAddGoalDialog = false },
            onSave = { title, targetPaise, savedPaise ->
                onSaveSavingsGoal(title, targetPaise, savedPaise)
                showAddGoalDialog = false
            }
        )
    }

    editingBudget?.let { target ->
        val previousLimit = target.limitPaise
        EditBudgetSheet(
            progress = target,
            monthTitle = state.selectedMonth.displayTitle(),
            onDismiss = { editingBudget = null },
            onSave = { limitPaise ->
                onSaveBudget(target.categoryId, limitPaise)
                editingBudget = null
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Budget updated for ${target.categoryName}",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        onSaveBudget(target.categoryId, previousLimit)
                    }
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppleLargeTitleHeader(title = "Budgets & Reports")
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                // Month Switcher Pill + Cupertino Segmented Control
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = onPreviousMonth, modifier = Modifier.testTag("budget_prev_month")) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month")
                            }
                            Text(
                                text = state.selectedMonth.displayTitle(),
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(onClick = onNextMonth, modifier = Modifier.testTag("budget_next_month")) {
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month")
                            }
                        }
                    }

                    CupertinoSegmentedControl(
                        items = listOf(0, 1),
                        selectedItem = selectedTab,
                        onSelect = { selectedTab = it },
                        labelProvider = { idx -> if (idx == 0) "Budgets" else "Reports" },
                        testTagProvider = { idx -> if (idx == 0) "budgets_tab_budgets" else "budgets_tab_reports" }
                    )
                }

                val summary = state.summary
                if (summary != null) {
                    if (selectedTab == 0) {
                        BudgetsListPane(
                            summary = summary,
                            savingsGoals = state.savingsGoals,
                            autoRolloverEnabled = state.autoRolloverEnabled,
                            onCopyFromPreviousMonth = onCopyFromPreviousMonth,
                            onEditBudget = { editingBudget = it },
                            onAddGoal = { showAddGoalDialog = true },
                            onContributeGoal = onContributeSavingsGoal,
                            onDeleteGoal = onDeleteSavingsGoal
                        )
                    } else {
                        ReportsPane(
                            state = state,
                            onInspectExpense = onInspectExpense
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetsListPane(
    summary: com.example.domain.MonthlyBudgetSummary,
    savingsGoals: List<SavingsGoalEntity>,
    autoRolloverEnabled: Boolean,
    onCopyFromPreviousMonth: () -> Unit,
    onEditBudget: (BudgetProgress) -> Unit,
    onAddGoal: () -> Unit,
    onContributeGoal: (Long, Long) -> Unit,
    onDeleteGoal: (Long) -> Unit
) {
    val ledgerColors = LocalLedgerColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "budget_carryover_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = if (autoRolloverEnabled) "Auto-Rollover On" else "Auto-Rollover Off",
                    containerColor = if (autoRolloverEnabled) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (autoRolloverEnabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Surface(
                    onClick = onCopyFromPreviousMonth,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("budgets_copy_prior_month")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Copy Prior Month",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item(key = "overall_budget") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppleSectionHeader("Overall Monthly Limit")
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    BudgetProgressRow(
                        progress = summary.overallBudget,
                        isOverall = true,
                        onEdit = { onEditBudget(summary.overallBudget) }
                    )
                }
            }
        }

        if (summary.categoryProgress.isNotEmpty()) {
            item(key = "category_budgets_group") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppleSectionHeader("Category Budgets")
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        summary.categoryProgress.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                AppleInsetDivider(startIndent = 68.dp)
                            }
                            BudgetProgressRow(
                                progress = item,
                                isOverall = false,
                                onEdit = { onEditBudget(item) }
                            )
                        }
                    }
                }
            }
        }
        item(key = "savings_goals_section") {
            SavingsGoalsCard(
                goals = savingsGoals,
                onAddGoal = onAddGoal,
                onContribute = onContributeGoal,
                onDelete = onDeleteGoal
            )
        }
    }
}

@Composable
private fun BudgetProgressRow(
    progress: BudgetProgress,
    isOverall: Boolean,
    onEdit: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val catColor = Color(progress.colorArgb.toInt())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)
            .testTag(if (isOverall) "overall_budget_card" else "category_budget_${progress.categoryName}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                SquircleIconBadge(
                    icon = CategoryVisuals.iconForKey(progress.iconKey),
                    tint = catColor,
                    contentDescription = progress.categoryName,
                    size = 40.dp,
                    cornerRadius = 12.dp,
                    iconSize = 20.dp
                )
                Column {
                    Text(
                        text = progress.categoryName,
                        style = if (isOverall) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (progress.limitPaise > 0L) {
                            "${MoneyFormatter.formatPaise(progress.spentPaise, trimZeroPaise = true)} of ${MoneyFormatter.formatPaise(progress.limitPaise, trimZeroPaise = true)}"
                        } else {
                            "Spent ${MoneyFormatter.formatPaise(progress.spentPaise, trimZeroPaise = true)} · Tap to set limit"
                        },
                        style = MoneyCaptionStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (progress.status) {
                    BudgetStatus.OVER_BUDGET -> StatusPill(
                        text = "Over (${progress.percentUsed}%)",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                    BudgetStatus.WARNING -> StatusPill(
                        text = "${progress.percentUsed}%",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    BudgetStatus.ON_TRACK -> StatusPill(
                        text = "${progress.percentUsed}%",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    BudgetStatus.NO_BUDGET -> Unit
                }
                AppleDisclosureChevron()
            }
        }

        if (progress.limitPaise > 0L) {
            BudgetProgressBar(
                percentUsed = progress.percentUsed,
                status = progress.status
            )
            val remaining = progress.limitPaise - progress.spentPaise
            Text(
                text = if (remaining >= 0L) {
                    "${MoneyFormatter.formatPaise(remaining)} remaining"
                } else {
                    "Exceeded by ${MoneyFormatter.formatPaise(-remaining)}"
                },
                style = MoneyCaptionStyle,
                color = if (remaining >= 0L) ledgerColors.owesMe else ledgerColors.iOwe
            )
        }
    }
}

@Composable
private fun ReportsPane(
    state: BudgetsReportsUiState,
    onInspectExpense: (Long) -> Unit
) {
    val summary = state.summary ?: return
    val cashFlow = state.cashFlow
    val insights = state.insights
    val streak = state.streakSummary
    val ledgerColors = LocalLedgerColors.current
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Shareable Monthly Report Card + Zero-Spend Day Streak Banner
        item(key = "report_card_share_banner") {
            LedgerCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Monthly Report Card",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${streak?.zeroSpendDaysInMonth ?: 0} zero-spend days · Best streak ${streak?.bestZeroSpendStreakInMonth ?: 0}d",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val topSlice = summary.categorySlices.firstOrNull()
                                ReportCardRenderer.saveAndShare(
                                    context = context,
                                    data = ReportCardData(
                                        monthTitle = state.selectedMonth.displayTitle(),
                                        totalSpentPaise = summary.totalSpentPaise,
                                        totalReceivedPaise = cashFlow?.totalReceivedPaise ?: 0L,
                                        budgetLimitPaise = summary.overallBudget.limitPaise,
                                        savingsRatePercent = streak?.savingsRatePercent ?: 0,
                                        topCategoryName = topSlice?.categoryName.orEmpty(),
                                        topCategorySpentPaise = topSlice?.spentPaise ?: 0L,
                                        zeroSpendDays = streak?.zeroSpendDaysInMonth ?: 0,
                                        bestStreakDays = streak?.bestZeroSpendStreakInMonth ?: 0
                                    )
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("reports_share_card_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }

        // Spend Pace (moved from slim Home)
        if (insights != null) {
            item(key = "reports_spend_pace") {
                SpendPaceCard(
                    insights = insights,
                    onOpenReports = {}
                )
            }
        }

        // Category Donut Chart (moved from slim Home)
        if (summary.categorySlices.isNotEmpty()) {
            item(key = "reports_category_donut") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppleSectionHeader("Spending Breakdown")
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CategoryDonutChart(
                                slices = summary.categorySlices,
                                totalSpentPaise = summary.totalSpentPaise
                            )
                        }
                    }
                }
            }
        }

        // Monthly Cash Flow (Received vs Spent & Source Breakdown)
        if (cashFlow != null) {
            item(key = "monthly_cash_flow_report") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppleSectionHeader("Cash Flow · ${state.selectedMonth.displayTitle()}")
                        val savingsRate = insights?.pace?.savingsRatePercent
                        if (savingsRate != null) {
                            StatusPill(
                                text = if (savingsRate >= 0) "Saved $savingsRate%" else "Deficit",
                                containerColor = if (savingsRate >= 0) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                                contentColor = if (savingsRate >= 0) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                },
                                modifier = Modifier.testTag("reports_savings_rate_pill")
                            )
                        }
                    }
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Received",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "+${MoneyFormatter.formatPaise(cashFlow.totalReceivedPaise, trimZeroPaise = true)}",
                                        style = MoneyRowStyle,
                                        color = ledgerColors.owesMe
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "My Spend",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = MoneyFormatter.formatPaise(cashFlow.totalSpentPaise, trimZeroPaise = true),
                                        style = MoneyRowStyle
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Remaining",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val netText = if (cashFlow.remainingBalancePaise < 0L) {
                                        "-${MoneyFormatter.formatPaise(-cashFlow.remainingBalancePaise, trimZeroPaise = true)}"
                                    } else {
                                        MoneyFormatter.formatPaise(cashFlow.remainingBalancePaise, trimZeroPaise = true)
                                    }
                                    Text(
                                        text = netText,
                                        style = MoneyRowStyle,
                                        color = if (cashFlow.isDeficit) ledgerColors.iOwe else ledgerColors.owesMe
                                    )
                                }
                            }

                            if (cashFlow.receivedBySource.isNotEmpty()) {
                                HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.subtleSeparator)
                                Text(
                                    text = "Money Received by Source",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                cashFlow.receivedBySource.forEach { src ->
                                    val accent = MoneySourceVisuals.accentColorFor(src.source)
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
                                                icon = MoneySourceVisuals.iconFor(src.source),
                                                tint = accent,
                                                contentDescription = src.source.displayLabel,
                                                size = 34.dp,
                                                cornerRadius = 10.dp,
                                                iconSize = 17.dp
                                            )
                                            Column {
                                                Text(
                                                    text = src.source.displayLabel,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                Text(
                                                    text = "${SplitCalculator.formatBasisPoints(src.shareBasisPoints)}% of inflows",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = "+${MoneyFormatter.formatPaise(src.amountPaise, trimZeroPaise = true)}",
                                            style = MoneyRowStyle,
                                            color = ledgerColors.owesMe
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6-Month Trend Card (Vico Compose M3)
        item(key = "six_month_chart") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppleSectionHeader("6-Month Spending Trend")
                LedgerCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "6-Month Total",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = MoneyFormatter.formatPaise(state.sixMonthTotalPaise, trimZeroPaise = true),
                                    style = MoneyTitleStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Monthly Avg",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = MoneyFormatter.formatPaise(state.sixMonthAveragePaise, trimZeroPaise = true),
                                    style = MoneyTitleStyle
                                )
                            }
                        }

                        if (state.sixMonthTotalPaise == 0L) {
                            Text(
                                text = "No spending recorded in the past 6 months yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            SixMonthTrendChart(points = state.sixMonthTrend)
                        }
                    }
                }
            }
        }

        // Weekly Spend Rhythm & Peak Day
        if (insights != null && insights.pace.totalSpentPaise > 0L) {
            item(key = "weekly_rhythm_report") {
                WeeklyRhythmCard(
                    monthTitle = state.selectedMonth.displayTitle(),
                    weeklyBuckets = insights.weeklyBuckets,
                    peakDayOfWeekLabel = insights.peakDayOfWeekLabel,
                    peakDayOfWeekSpentPaise = insights.peakDayOfWeekSpentPaise
                )
            }

            item(key = "payment_mix_report") {
                PaymentMixCard(
                    paymentBreakdown = insights.paymentBreakdown,
                    sharedSpentPaise = insights.sharedSpentPaise,
                    soloSpentPaise = insights.soloSpentPaise
                )
            }

            if (insights.topExpenses.isNotEmpty()) {
                item(key = "top_expenses_report") {
                    TopExpensesCard(
                        topExpenses = insights.topExpenses,
                        onInspectExpense = onInspectExpense
                    )
                }
            }
        }

        // Category Breakdown for Selected Month
        item(key = "cat_breakdown_group") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppleSectionHeader("Category Breakdown · ${state.selectedMonth.displayTitle()}")
                if (summary.categorySlices.isEmpty()) {
                    LedgerEmptyState(
                        icon = Icons.Rounded.PieChart,
                        title = "No Spending in ${state.selectedMonth.displayTitle()}",
                        subtitle = "Only your share of personal and shared expenses appears in reports."
                    )
                } else {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        summary.categorySlices.forEachIndexed { idx, slice ->
                            if (idx > 0) {
                                AppleInsetDivider(startIndent = 68.dp)
                            }
                            val catColor = Color(slice.colorArgb.toInt())
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SquircleIconBadge(
                                        icon = CategoryVisuals.iconForKey(slice.iconKey),
                                        tint = catColor,
                                        contentDescription = slice.categoryName,
                                        size = 40.dp,
                                        cornerRadius = 12.dp,
                                        iconSize = 20.dp
                                    )
                                    Column {
                                        Text(slice.categoryName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${SplitCalculator.formatBasisPoints(slice.shareBasisPoints)}% of month",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = MoneyFormatter.formatPaise(slice.spentPaise),
                                    style = MoneyRowStyle
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditBudgetSheet(
    progress: BudgetProgress,
    monthTitle: String,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    var limitInput by remember(progress) {
        mutableStateOf(
            if (progress.limitPaise > 0L) MoneyFormatter.paiseToEditableString(progress.limitPaise)
            else ""
        )
    }
    val parsedPaise = MoneyFormatter.parseRupeeInputToPaise(limitInput)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AppleSheetHeader(
                title = progress.categoryName,
                subtitle = "Monthly limit for $monthTitle"
            )

            OutlinedTextField(
                value = limitInput,
                onValueChange = { limitInput = it },
                label = { Text("Monthly Limit (INR)") },
                prefix = { Text("₹") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_limit_input")
            )
            Text(
                text = "Leave blank or enter 0 to remove this monthly budget limit.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = parsedPaise != null,
                    onClick = { onSave(parsedPaise ?: 0L) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("budget_limit_save")
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun SavingsGoalsCard(
    goals: List<SavingsGoalEntity>,
    onAddGoal: () -> Unit,
    onContribute: (Long, Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleSectionHeader("Savings Goals")
            TextButton(onClick = onAddGoal, modifier = Modifier.testTag("budgets_add_goal_button")) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("New Goal")
            }
        }
        if (goals.isEmpty()) {
            LedgerEmptyState(
                icon = Icons.Rounded.PieChart,
                title = "No savings goals yet",
                subtitle = "Track an emergency buffer, trip fund, or gadget target offline.",
                actionLabel = "Create Goal",
                actionTestTag = "budgets_empty_add_goal",
                onAction = onAddGoal
            )
        } else {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                goals.forEachIndexed { idx, goal ->
                    if (idx > 0) AppleInsetDivider(startIndent = 72.dp)
                    val targetFraction = if (goal.targetPaise > 0L) {
                        (goal.savedPaise.toDouble() / goal.targetPaise.toDouble()).toFloat().coerceIn(0f, 1f)
                    } else 0f
                    val animatedSweep by animateFloatAsState(
                        targetValue = targetFraction * 360f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        label = "goal_ring"
                    )
                    val primary = MaterialTheme.colorScheme.primary
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    val pct = if (goal.targetPaise > 0L) ((goal.savedPaise * 100L) / goal.targetPaise).toInt().coerceAtMost(100) else 0

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(44.dp)) {
                                drawArc(
                                    color = track,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = primary,
                                    startAngle = -90f,
                                    sweepAngle = animatedSweep,
                                    useCenter = false,
                                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(goal.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${MoneyFormatter.formatPaise(goal.savedPaise, trimZeroPaise = true)} of ${MoneyFormatter.formatPaise(goal.targetPaise, trimZeroPaise = true)}",
                                style = MoneyCaptionStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { onContribute(goal.id, 50_000L) }, // +₹500 quick top-up
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("goal_add_500_${goal.id}")
                        ) {
                            Text("+₹500", style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { onDelete(goal.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete goal")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSavingsGoalDialog(
    onDismiss: () -> Unit,
    onSave: (String, Long, Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var savedText by remember { mutableStateOf("") }
    val targetPaise = MoneyFormatter.parseRupeeInputToPaise(targetText) ?: 0L
    val savedPaise = MoneyFormatter.parseRupeeInputToPaise(savedText) ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Savings Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal name") },
                    placeholder = { Text("e.g. Emergency buffer") },
                    singleLine = true,
                    modifier = Modifier.testTag("goal_title_input")
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("goal_target_input")
                )
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { savedText = it },
                    label = { Text("Already saved (₹, optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.trim().isNotEmpty() && targetPaise > 0L,
                onClick = { onSave(title.trim(), targetPaise, savedPaise) },
                modifier = Modifier.testTag("goal_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

