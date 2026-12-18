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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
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
import androidx.compose.ui.unit.dp
import com.example.data.db.CategoryEntity
import com.example.domain.BudgetCalculator
import com.example.domain.MoneyFormatter
import com.example.domain.YearMonthKey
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
    onSetDateRange: (Long?, Long?) -> Unit,
    onSetAmountRange: (Long?, Long?) -> Unit,
    onSetSharedOnly: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onSoftDelete: (Long) -> Unit,
    onRestore: (Long) -> Unit,
    onAddCategory: (String, String, Long) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onToggleArchiveCategory: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showFilters by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var minAmountText by remember { mutableStateOf("") }
    var maxAmountText by remember { mutableStateOf("") }
    var selectedDatePreset by remember { mutableStateOf("ALL") }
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
                            selected = selectedDatePreset == "ALL" && !state.filter.hasActiveFilters,
                            onClick = {
                                minAmountText = ""
                                maxAmountText = ""
                                selectedDatePreset = "ALL"
                                onClearFilters()
                            },
                            modifier = Modifier.testTag("expenses_quick_filter_all")
                        )
                    }
                    item {
                        ApplePillChip(
                            label = "This Month",
                            selected = selectedDatePreset == "THIS_MONTH",
                            onClick = {
                                if (selectedDatePreset == "THIS_MONTH") {
                                    selectedDatePreset = "ALL"
                                    onSetDateRange(null, null)
                                } else {
                                    selectedDatePreset = "THIS_MONTH"
                                    val (start, endExcl) = BudgetCalculator.monthBoundsMillis(YearMonthKey.now())
                                    onSetDateRange(start, endExcl - 1L)
                                }
                            },
                            modifier = Modifier.testTag("expenses_quick_filter_month")
                        )
                    }
                    item {
                        ApplePillChip(
                            label = "Last 7d",
                            selected = selectedDatePreset == "LAST_7",
                            onClick = {
                                if (selectedDatePreset == "LAST_7") {
                                    selectedDatePreset = "ALL"
                                    onSetDateRange(null, null)
                                } else {
                                    selectedDatePreset = "LAST_7"
                                    val now = System.currentTimeMillis()
                                    onSetDateRange(now - 7L * 24L * 3600L * 1000L, now)
                                }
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
                                    TextButton(
                                        onClick = {
                                            minAmountText = ""
                                            maxAmountText = ""
                                            selectedDatePreset = "ALL"
                                            onClearFilters()
                                        }
                                    ) {
                                        Text("Reset")
                                    }
                                }
                            }

                            // Date Presets + Shared Toggle
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    ApplePillChip(
                                        selected = selectedDatePreset == "ALL",
                                        onClick = {
                                            selectedDatePreset = "ALL"
                                            onSetDateRange(null, null)
                                        },
                                        label = "All Time"
                                    )
                                }
                                item {
                                    ApplePillChip(
                                        selected = selectedDatePreset == "THIS_MONTH",
                                        onClick = {
                                            selectedDatePreset = "THIS_MONTH"
                                            val (start, endExcl) = BudgetCalculator.monthBoundsMillis(YearMonthKey.now())
                                            onSetDateRange(start, endExcl - 1L)
                                        },
                                        label = "This Month"
                                    )
                                }
                                item {
                                    ApplePillChip(
                                        selected = selectedDatePreset == "LAST_30",
                                        onClick = {
                                            selectedDatePreset = "LAST_30"
                                            val now = System.currentTimeMillis()
                                            onSetDateRange(now - 30L * 24L * 3600L * 1000L, now)
                                        },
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
                                    value = minAmountText,
                                    onValueChange = { value ->
                                        minAmountText = value
                                        val minP = if (value.isBlank()) null else MoneyFormatter.parseRupeeInputToPaise(value)
                                        val maxP = if (maxAmountText.isBlank()) null else MoneyFormatter.parseRupeeInputToPaise(maxAmountText)
                                        onSetAmountRange(minP, maxP)
                                    },
                                    label = { Text("Min ₹") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = maxAmountText,
                                    onValueChange = { value ->
                                        maxAmountText = value
                                        val minP = if (minAmountText.isBlank()) null else MoneyFormatter.parseRupeeInputToPaise(minAmountText)
                                        val maxP = if (value.isBlank()) null else MoneyFormatter.parseRupeeInputToPaise(value)
                                        onSetAmountRange(minP, maxP)
                                    },
                                    label = { Text("Max ₹") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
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
                                                    if (value == SwipeToDismissBoxValue.EndToStart) {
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
                                                    } else false
                                                }
                                            )

                                            SwipeToDismissBox(
                                                state = dismissState,
                                                enableDismissFromStartToEnd = false,
                                                backgroundContent = {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(MaterialTheme.colorScheme.errorContainer)
                                                            .padding(horizontal = 20.dp),
                                                        contentAlignment = Alignment.CenterEnd
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Delete,
                                                            contentDescription = "Delete expense",
                                                            tint = MaterialTheme.colorScheme.onErrorContainer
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
