package com.example.ui.expenses

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryEntity
import com.example.domain.MoneyFormatter
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.ApplePillChip
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerEmptyState
import com.example.ui.home.CompactTransactionRow
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    state: ExpensesUiState,
    onAddExpense: () -> Unit,
    onEditExpense: (Long) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleCategory: (Long) -> Unit,
    onSelectDatePreset: (ExpenseDatePreset) -> Unit,
    onMinAmountTextChange: (String) -> Unit,
    onMaxAmountTextChange: (String) -> Unit,
    onSetSharedOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onSoftDelete: (Long) -> Unit,
    onRestore: (Long) -> Unit,
    onAddCategory: (String, String, Long) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onToggleArchiveCategory: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onToggleCalendarView: () -> Unit = {},
    onSelectCalendarDay: (Int?) -> Unit = {},
    onPreviousCalendarMonth: () -> Unit = {},
    onNextCalendarMonth: () -> Unit = {},
    onDuplicateExpense: (Long) -> Unit = onEditExpense
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showFilters by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    val ledgerColors = LocalLedgerColors.current

    if (showCategoryManager) {
        CategoryManagerDialog(
            categories = state.allCategories,
            onDismiss = { showCategoryManager = false },
            onAddCategory = onAddCategory,
            onUpdateCategory = onUpdateCategory,
            onToggleArchived = onToggleArchiveCategory
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppleLargeTitleHeader(
                title = "Expenses",
                actions = {
                    IconButton(
                        onClick = onToggleCalendarView,
                        modifier = Modifier.testTag("expenses_calendar_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "Calendar view",
                            tint = if (state.showCalendarView) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    IconButton(
                        onClick = { showFilters = !showFilters },
                        modifier = Modifier.testTag("expenses_filter_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = "Filters",
                            tint = if (state.filter.hasActiveFilters) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    IconButton(
                        onClick = { showCategoryManager = true },
                        modifier = Modifier.testTag("expenses_manage_categories")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Category,
                            contentDescription = "Manage Categories"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddExpense,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.testTag("expenses_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Expense")
            }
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
                // Search Bar
                OutlinedTextField(
                    value = state.filter.query,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search notes, categories, UPI…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (state.filter.query.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = ledgerColors.hairlineBorder,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("expenses_search_input")
                )

                // Always-visible Quick Filter Strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        ApplePillChip(
                            label = "All",
                            selected = state.selectedDatePreset == ExpenseDatePreset.ALL && !state.filter.hasActiveFilters,
                            onClick = onClearFilters,
                            modifier = Modifier.testTag("expenses_quick_filter_all")
                        )
                    }
                    item {
                        ApplePillChip(
                            label = "This Month",
                            selected = state.selectedDatePreset == ExpenseDatePreset.THIS_MONTH,
                            onClick = {
                                val next = if (state.selectedDatePreset == ExpenseDatePreset.THIS_MONTH) {
                                    ExpenseDatePreset.ALL
                                } else {
                                    ExpenseDatePreset.THIS_MONTH
                                }
                                onSelectDatePreset(next)
                            },
                            modifier = Modifier.testTag("expenses_quick_filter_month")
                        )
                    }
                    item {
                        ApplePillChip(
                            label = "Last 7d",
                            selected = state.selectedDatePreset == ExpenseDatePreset.LAST_7,
                            onClick = {
                                val next = if (state.selectedDatePreset == ExpenseDatePreset.LAST_7) {
                                    ExpenseDatePreset.ALL
                                } else {
                                    ExpenseDatePreset.LAST_7
                                }
                                onSelectDatePreset(next)
                            },
                            modifier = Modifier.testTag("expenses_quick_filter_7d")
                        )
                    }
                    item {
                        ApplePillChip(
                            label = "Shared",
                            selected = state.filter.sharedOnly,
                            onClick = { onSetSharedOnly(!state.filter.sharedOnly) },
                            modifier = Modifier.testTag("expenses_quick_filter_shared")
                        )
                    }
                    item {
                        ApplePillChip(
                            label = "Filters",
                            selected = showFilters,
                            leadingIcon = Icons.Rounded.FilterList,
                            onClick = { showFilters = !showFilters },
                            modifier = Modifier.testTag("expenses_quick_filter_more")
                        )
                    }
                }

                // Expandable Filter Drawer
                AnimatedVisibility(
                    visible = showFilters,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LedgerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Filters", style = MaterialTheme.typography.titleSmall)
                                if (state.filter.hasActiveFilters) {
                                    TextButton(onClick = onClearFilters) {
                                        Text("Reset")
                                    }
                                }
                            }

                            // Date Presets + Shared Toggle
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    ApplePillChip(
                                        selected = state.selectedDatePreset == ExpenseDatePreset.ALL,
                                        onClick = { onSelectDatePreset(ExpenseDatePreset.ALL) },
                                        label = "All Time"
                                    )
                                }
                                item {
                                    ApplePillChip(
                                        selected = state.selectedDatePreset == ExpenseDatePreset.THIS_MONTH,
                                        onClick = { onSelectDatePreset(ExpenseDatePreset.THIS_MONTH) },
                                        label = "This Month"
                                    )
                                }
                                item {
                                    ApplePillChip(
                                        selected = state.selectedDatePreset == ExpenseDatePreset.LAST_30,
                                        onClick = { onSelectDatePreset(ExpenseDatePreset.LAST_30) },
                                        label = "Last 30 Days"
                                    )
                                }
                                item {
                                    ApplePillChip(
                                        selected = state.filter.sharedOnly,
                                        onClick = { onSetSharedOnly(!state.filter.sharedOnly) },
                                        label = "Shared Only"
                                    )
                                }
                            }

                            // Category Filter Chips
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.categories, key = { it.id }) { cat ->
                                    ApplePillChip(
                                        selected = cat.id in state.filter.categoryIds,
                                        onClick = { onToggleCategory(cat.id) },
                                        label = cat.name
                                    )
                                }
                            }

                            // Min / Max Rupee Amount
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.minAmountText,
                                    onValueChange = onMinAmountTextChange,
                                    label = { Text("Min ₹") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("expenses_min_amount_input")
                                )
                                OutlinedTextField(
                                    value = state.maxAmountText,
                                    onValueChange = onMaxAmountTextChange,
                                    label = { Text("Max ₹") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("expenses_max_amount_input")
                                )
                            }
                        }
                    }
                }

                // Toggleable Calendar Month Grid
                AnimatedVisibility(
                    visible = state.showCalendarView && state.calendarGrid != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    state.calendarGrid?.let { grid ->
                        ExpensesCalendarCard(
                            grid = grid,
                            selectedDay = state.selectedCalendarDay,
                            onSelectDay = onSelectCalendarDay,
                            onPreviousMonth = onPreviousCalendarMonth,
                            onNextMonth = onNextCalendarMonth,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                // Active Filter Result Count
                if (state.filteredCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${state.filteredCount} ${if (state.filteredCount == 1) "expense" else "expenses"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "My Share: ${MoneyFormatter.formatPaise(state.filteredMyShareTotalPaise)}",
                                style = MoneyCaptionStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Grouped List or Empty State
                if (state.groups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        LedgerEmptyState(
                            icon = Icons.Rounded.ReceiptLong,
                            title = if (state.filter.hasActiveFilters) "No Matching Expenses" else "No Expenses Logged",
                            subtitle = if (state.filter.hasActiveFilters) {
                                "Try clearing or loosening your search and filter criteria."
                            } else {
                                "Tap + to add your first expense with fast keypad input."
                            },
                            actionLabel = if (state.filter.hasActiveFilters) "Clear Filters" else "Add Expense",
                            onAction = if (state.filter.hasActiveFilters) onClearFilters else onAddExpense
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        state.groups.forEach { group ->
                            item(key = "group_${group.dayBucketMillis}") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = group.headerLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = MoneyFormatter.formatPaise(group.dayMyShareTotalPaise),
                                                style = MoneyCaptionStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                                        group.items.forEachIndexed { idx, tx ->
                                            if (idx > 0) {
                                                AppleInsetDivider(startIndent = 72.dp)
                                            }
                                            val dismissState = rememberSwipeToDismissBoxState(
                                                confirmValueChange = { value ->
                                                    when (value) {
                                                        SwipeToDismissBoxValue.EndToStart -> {
                                                            onSoftDelete(tx.id)
                                                            scope.launch {
                                                                val res = snackbarHostState.showSnackbar(
                                                                    message = "Deleted ${tx.note.ifBlank { tx.categoryName }}",
                                                                    actionLabel = "Undo",
                                                                    duration = SnackbarDuration.Short
                                                                )
                                                                if (res == SnackbarResult.ActionPerformed) {
                                                                    onRestore(tx.id)
                                                                }
                                                            }
                                                            true
                                                        }
                                                        SwipeToDismissBoxValue.StartToEnd -> {
                                                            onDuplicateExpense(tx.id)
                                                            false
                                                        }
                                                        else -> false
                                                    }
                                                }
                                            )

                                            SwipeToDismissBox(
                                                state = dismissState,
                                                enableDismissFromStartToEnd = true,
                                                backgroundContent = {
                                                    val isStart = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                if (isStart) MaterialTheme.colorScheme.primaryContainer
                                                                else MaterialTheme.colorScheme.errorContainer
                                                            )
                                                            .padding(horizontal = 20.dp),
                                                        contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isStart) Icons.Rounded.Edit else Icons.Rounded.Delete,
                                                            contentDescription = if (isStart) "Duplicate or edit expense" else "Delete expense",
                                                            tint = if (isStart) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                                        )
                                                    }
                                                }
                                            ) {
                                                Box(
                                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                                ) {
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
    }
}

@Composable
private fun ExpensesCalendarCard(
    grid: com.example.domain.CalendarMonthGrid,
    selectedDay: Int?,
    onSelectDay: (Int?) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val weekHeaders = listOf("S", "M", "T", "W", "T", "F", "S")
    val totalCells = grid.firstDayOfWeekOffset + grid.daysInMonth
    val rows = (totalCells + 6) / 7

    LedgerCard(modifier = modifier.fillMaxWidth().testTag("expenses_calendar_card")) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(grid.yearMonth.displayTitle(), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Total: ${MoneyFormatter.formatCompactRupees(grid.monthTotalPaise)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weekHeaders.forEach { d ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = d,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0..6) {
                        val cellIdx = r * 7 + c
                        val day = cellIdx - grid.firstDayOfWeekOffset + 1
                        if (day in 1..grid.daysInMonth) {
                            val total = grid.dayTotals[day]?.totalSpentPaise ?: 0L
                            val isSelected = selectedDay == day
                            val bg = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                total > 0L -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            }
                            val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bg,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable { onSelectDay(day) }
                                    .testTag("calendar_day_$day")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fg
                                    )
                                    if (total > 0L) {
                                        Text(
                                            text = MoneyFormatter.formatCompactRupees(total).removePrefix("₹"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        }
                    }
                }
            }
        }
    }
}

