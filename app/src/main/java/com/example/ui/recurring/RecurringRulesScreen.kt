package com.example.ui.recurring

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.backup.RecurringReminderWorker
import com.example.data.db.CategoryEntity
import com.example.data.db.RecurringRuleEntity
import com.example.domain.MoneyFormatter
import com.example.domain.MoneyReceivedSource
import com.example.domain.RecurringCadence
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.MoneySourceVisuals
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyRowStyle
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringRulesScreen(
    state: RecurringRulesUiState,
    onBack: () -> Unit,
    onSaveRule: (
        existingId: Long?,
        ruleType: RecurringRuleType,
        title: String,
        amountPaise: Long,
        categoryId: Long?,
        incomeSource: MoneyReceivedSource?,
        paymentMethod: String,
        cadence: RecurringCadence,
        dayOfMonth: Int?,
        dayOfWeek: Int?,
        note: String,
        isActive: Boolean
    ) -> Unit,
    onToggleRuleActive: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onLogNow: (Long, String) -> Unit,
    onEditAndLogExpense: (Long) -> Unit,
    onEditAndLogReceived: (Long) -> Unit,
    onSkipRule: (Long, String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Expenses, 1 = Allowances
    var showEditorForRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
    var showNewEditor by remember { mutableStateOf(false) }
    var rulePendingDelete by remember { mutableStateOf<RecurringRuleEntity?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleNotifications(true)
        } else {
            onToggleNotifications(false)
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearFeedback()
    }

    if (showNewEditor || showEditorForRule != null) {
        val initialType = showEditorForRule?.let { RecurringRuleType.fromStorage(it.ruleType) }
            ?: if (selectedTab == 1) RecurringRuleType.MONEY_RECEIVED else RecurringRuleType.EXPENSE

        RecurringRuleEditorDialog(
            existing = showEditorForRule,
            defaultType = initialType,
            categories = state.categories,
            onDismiss = {
                showNewEditor = false
                showEditorForRule = null
            },
            onSave = { ruleType, title, amountPaise, categoryId, incomeSource, paymentMethod, cadence, dom, dow, note ->
                onSaveRule(
                    showEditorForRule?.id,
                    ruleType,
                    title,
                    amountPaise,
                    categoryId,
                    incomeSource,
                    paymentMethod,
                    cadence,
                    dom,
                    dow,
                    note,
                    showEditorForRule?.isActive ?: true
                )
                showNewEditor = false
                showEditorForRule = null
            }
        )
    }

    rulePendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { rulePendingDelete = null },
            title = { Text("Delete reminder?") },
            text = { Text("Remove \"${pending.title}\" from your recurring schedule? Already logged entries stay intact.") },
            confirmButton = {
                Button(
                    onClick = {
                        rulePendingDelete = null
                        onDeleteRule(pending.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("recurring_delete_confirm_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { rulePendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val activeList = if (selectedTab == 0) state.expenseRules else state.allowanceRules

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Recurring & Reminders", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Monthly bills & expected allowances",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("recurring_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            Button(
                onClick = { showNewEditor = true },
                modifier = Modifier
                    .height(52.dp)
                    .testTag("recurring_add_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add reminder")
                Spacer(Modifier.size(6.dp))
                Text(if (selectedTab == 1) "Add Allowance" else "Add Recurring")
            }
        }
    ) { innerPadding ->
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "notification_toggle_card") {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Daily Due Notifications",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Alert once daily when bills or allowances are due. Home banners always work.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = state.remindersNotificationEnabled,
                                onCheckedChange = { enable ->
                                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !RecurringReminderWorker.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onToggleNotifications(enable)
                                    }
                                },
                                modifier = Modifier.testTag("recurring_notifications_switch")
                            )
                        }
                    }
                }

                item(key = "recurring_segment") {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val tabs = listOf(
                            "Expenses (${state.expenseRules.size})",
                            "Allowances (${state.allowanceRules.size})"
                        )
                        tabs.forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                modifier = Modifier.testTag(if (idx == 0) "recurring_tab_expenses" else "recurring_tab_allowances")
                            ) {
                                Text(label)
                            }
                        }
                    }
                }

                if (activeList.isEmpty()) {
                    item(key = "recurring_empty") {
                        LedgerEmptyState(
                            icon = Icons.Rounded.Repeat,
                            title = if (selectedTab == 0) {
                                "No Recurring Expenses Yet"
                            } else {
                                "No Allowance Reminders Yet"
                            },
                            subtitle = if (selectedTab == 0) {
                                "Schedule hostel rent, mess fees, Wi-Fi, or recharges to log them in one tap when due."
                            } else {
                                "Set a monthly reminder for money from parents or your stipend so you never forget to log it."
                            },
                            actionLabel = if (selectedTab == 0) "Add Recurring Expense" else "Add Allowance Reminder",
                            actionTestTag = "recurring_empty_add",
                            onAction = { showNewEditor = true }
                        )
                    }
                } else {
                    items(activeList, key = { it.entity.id }) { item ->
                        RecurringRuleCard(
                            item = item,
                            onToggleActive = { onToggleRuleActive(item.entity.id, it) },
                            onLogNow = { onLogNow(item.entity.id, item.entity.title) },
                            onEditAndLog = {
                                if (item.ruleType == RecurringRuleType.EXPENSE) {
                                    onEditAndLogExpense(item.entity.id)
                                } else {
                                    onEditAndLogReceived(item.entity.id)
                                }
                            },
                            onSkip = { onSkipRule(item.entity.id, item.entity.title) },
                            onEditRule = { showEditorForRule = item.entity },
                            onDeleteRule = { rulePendingDelete = item.entity }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringRuleCard(
    item: RecurringRuleDisplayItem,
    onToggleActive: (Boolean) -> Unit,
    onLogNow: () -> Unit,
    onEditAndLog: () -> Unit,
    onSkip: () -> Unit,
    onEditRule: () -> Unit,
    onDeleteRule: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val rule = item.entity
    val isInflow = item.ruleType == RecurringRuleType.MONEY_RECEIVED
    val accentColor = if (isInflow) {
        MoneySourceVisuals.accentColorFor(item.incomeSource ?: MoneyReceivedSource.PARENTS)
    } else {
        Color((item.categoryColorArgb ?: 0xFF0B6E4FL).toInt())
    }
    val icon = if (isInflow) {
        MoneySourceVisuals.iconFor(item.incomeSource ?: MoneyReceivedSource.PARENTS)
    } else {
        CategoryVisuals.iconForKey(item.categoryIconKey ?: "other")
    }

    val dueBadgeText = if (!rule.isActive) "Paused" else RecurringScheduleEngine.formatDueBadge(item.dueStatus)
    val (pillBg, pillFg) = when {
        !rule.isActive -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        item.dueStatus.daysUntilDue < 0 -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        item.dueStatus.daysUntilDue == 0 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }

    LedgerCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = rule.title,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val tag = if (isInflow) {
                        item.incomeSource?.displayLabel ?: "Parents"
                    } else {
                        item.categoryName ?: "Expense"
                    }
                    val cadenceText = RecurringScheduleEngine.formatCadenceSummary(
                        cadence = item.cadence,
                        dayOfMonth = rule.dayOfMonth,
                        dayOfWeek = rule.dayOfWeek
                    )
                    Text(
                        text = "$tag · $cadenceText · ${rule.paymentMethod}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = if (isInflow) {
                        "+${MoneyFormatter.formatPaise(rule.amountPaise, trimZeroPaise = true)}"
                    } else {
                        MoneyFormatter.formatPaise(rule.amountPaise, trimZeroPaise = true)
                    },
                    style = MoneyRowStyle,
                    color = if (isInflow) ledgerColors.owesMe else MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(text = dueBadgeText, containerColor = pillBg, contentColor = pillFg)
                    Text(
                        text = "Next: ${LedgerDateFormatter.formatShortDate(rule.nextDueMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEditRule, modifier = Modifier.testTag("recurring_edit_${rule.id}")) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit rule",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDeleteRule, modifier = Modifier.testTag("recurring_delete_${rule.id}")) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete rule",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = rule.isActive,
                        onCheckedChange = onToggleActive,
                        modifier = Modifier.testTag("recurring_active_${rule.id}")
                    )
                }
            }

            if (rule.isActive && item.dueStatus.isDue) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onLogNow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recurring_log_now_${rule.id}")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Log Now")
                    }
                    FilledTonalButton(
                        onClick = onEditAndLog,
                        modifier = Modifier.testTag("recurring_edit_log_${rule.id}")
                    ) {
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier.testTag("recurring_skip_${rule.id}")
                    ) {
                        Text("Skip")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringRuleEditorDialog(
    existing: RecurringRuleEntity?,
    defaultType: RecurringRuleType,
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (
        ruleType: RecurringRuleType,
        title: String,
        amountPaise: Long,
        categoryId: Long?,
        incomeSource: MoneyReceivedSource?,
        paymentMethod: String,
        cadence: RecurringCadence,
        dayOfMonth: Int?,
        dayOfWeek: Int?,
        note: String
    ) -> Unit
) {
    var ruleType by remember(existing, defaultType) {
        mutableStateOf(existing?.let { RecurringRuleType.fromStorage(it.ruleType) } ?: defaultType)
    }
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var amountInput by remember(existing) {
        mutableStateOf(existing?.let { MoneyFormatter.paiseToEditableString(it.amountPaise) }.orEmpty())
    }
    var selectedCategoryId by remember(existing, categories) {
        mutableStateOf(existing?.categoryId ?: categories.firstOrNull()?.id)
    }
    var selectedSource by remember(existing) {
        mutableStateOf(MoneyReceivedSource.fromStorage(existing?.incomeSource ?: MoneyReceivedSource.PARENTS.name))
    }
    var paymentMethod by remember(existing) { mutableStateOf(existing?.paymentMethod ?: "UPI") }
    var cadence by remember(existing) {
        mutableStateOf(existing?.let { RecurringCadence.fromStorage(it.cadence) } ?: RecurringCadence.MONTHLY)
    }
    var dayOfMonth by remember(existing) {
        mutableIntStateOf(existing?.dayOfMonth ?: Calendar.getInstance().get(Calendar.DAY_OF_MONTH).coerceIn(1, 28))
    }
    var dayOfWeek by remember(existing) {
        mutableIntStateOf(existing?.dayOfWeek ?: Calendar.MONDAY)
    }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }

    val parsedPaise = MoneyFormatter.parseRupeeInputToPaise(amountInput) ?: 0L
    val isValid = title.trim().isNotEmpty() &&
        parsedPaise > 0L &&
        (ruleType == RecurringRuleType.MONEY_RECEIVED || selectedCategoryId != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing != null) "Edit Reminder" else "New Recurring Reminder")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = ruleType == RecurringRuleType.EXPENSE,
                        onClick = { ruleType = RecurringRuleType.EXPENSE },
                        label = { Text("Expense") },
                        modifier = Modifier.testTag("rule_type_expense")
                    )
                    FilterChip(
                        selected = ruleType == RecurringRuleType.MONEY_RECEIVED,
                        onClick = { ruleType = RecurringRuleType.MONEY_RECEIVED },
                        label = { Text("Allowance") },
                        modifier = Modifier.testTag("rule_type_allowance")
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = {
                        Text(
                            if (ruleType == RecurringRuleType.EXPENSE) "e.g., Hostel Rent, Mess Fee"
                            else "e.g., Parents Monthly Allowance"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_title_input")
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Amount (INR)") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_amount_input")
                )

                if (ruleType == RecurringRuleType.EXPENSE) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                } else {
                    Text("Source", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MoneyReceivedSource.entries, key = { it.name }) { src ->
                            FilterChip(
                                selected = selectedSource == src,
                                onClick = { selectedSource = src },
                                label = { Text(src.displayLabel) }
                            )
                        }
                    }
                }

                Text("Payment Method", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("UPI", "Cash", "Bank", "Card").forEach { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method },
                            label = { Text(method) }
                        )
                    }
                }

                Text("Repeat Schedule", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cadence == RecurringCadence.MONTHLY,
                        onClick = { cadence = RecurringCadence.MONTHLY },
                        label = { Text("Monthly") }
                    )
                    FilterChip(
                        selected = cadence == RecurringCadence.WEEKLY,
                        onClick = { cadence = RecurringCadence.WEEKLY },
                        label = { Text("Weekly") }
                    )
                }

                if (cadence == RecurringCadence.MONTHLY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Day of month: ${RecurringScheduleEngine.formatDayOfMonthOrdinal(dayOfMonth)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { dayOfMonth = (dayOfMonth - 1).coerceAtLeast(1) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) { Text("−") }
                            OutlinedButton(
                                onClick = { dayOfMonth = (dayOfMonth + 1).coerceAtMost(28) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) { Text("+") }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(1, 5, 10, 15, 20, 25, 28)) { preset ->
                            FilterChip(
                                selected = dayOfMonth == preset,
                                onClick = { dayOfMonth = preset },
                                label = { Text(RecurringScheduleEngine.formatDayOfMonthOrdinal(preset)) }
                            )
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val days = listOf(
                            Calendar.MONDAY,
                            Calendar.TUESDAY,
                            Calendar.WEDNESDAY,
                            Calendar.THURSDAY,
                            Calendar.FRIDAY,
                            Calendar.SATURDAY,
                            Calendar.SUNDAY
                        )
                        items(days) { dow ->
                            FilterChip(
                                selected = dayOfWeek == dow,
                                onClick = { dayOfWeek = dow },
                                label = { Text(RecurringScheduleEngine.dayOfWeekLabel(dow)) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = {
                    onSave(
                        ruleType,
                        title,
                        parsedPaise,
                        selectedCategoryId,
                        selectedSource,
                        paymentMethod,
                        cadence,
                        if (cadence == RecurringCadence.MONTHLY) dayOfMonth else null,
                        if (cadence == RecurringCadence.WEEKLY) dayOfWeek else null,
                        note
                    )
                },
                modifier = Modifier.testTag("rule_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
