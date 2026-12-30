package com.example.ui.expenses

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.MoneyFormatter
import com.example.domain.QuickExpenseTemplate
import com.example.domain.SplitMode
import com.example.ui.components.ApplePillChip
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.CupertinoSegmentedControl
import com.example.ui.components.LedgerCard
import com.example.ui.components.NumericKeypad
import com.example.ui.components.PaymentDateTimeRow
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyRowStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditExpenseScreen(
    state: AddEditExpenseUiState,
    onBack: () -> Unit,
    onKeypadDigit: (Char) -> Unit,
    onKeypadDecimal: () -> Unit,
    onKeypadBackspace: () -> Unit,
    onSelectCategory: (Long) -> Unit,
    onSelectPaymentMethod: (String) -> Unit,
    onSelectDate: (Long) -> Unit,
    onSelectTime: (Int, Int) -> Unit,
    onNoteChange: (String) -> Unit,
    onToggleShared: (Boolean) -> Unit,
    onSelectPaidBy: (Long?) -> Unit,
    onSelectSplitMode: (SplitMode) -> Unit,
    onToggleIncludeMe: (Boolean) -> Unit,
    onToggleParticipant: (Long) -> Unit,
    onExactInputChange: (Long, String) -> Unit,
    onPercentInputChange: (Long, String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onApplyQuickTemplate: (QuickExpenseTemplate) -> Unit = {},
    onSelectAccount: (Long) -> Unit = {}
) {
    val ledgerColors = LocalLedgerColors.current
    var showKeypad by remember { mutableStateOf(true) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val attemptBack: () -> Unit = {
        if (state.isDirty && !state.savedSuccessfully) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = state.isDirty && !state.savedSuccessfully) {
        showDiscardDialog = true
    }

    LaunchedEffect(state.savedSuccessfully) {
        if (state.savedSuccessfully) onBack()
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved changes?") },
            text = { Text("Your edits to this expense will be lost if you go back now.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("expense_discard_confirm_button")
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete this expense?") },
            text = { Text("This expense and any linked split entries will be removed from your totals.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("expense_delete_confirm_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(if (state.editingExpenseId != null && state.editingExpenseId > 0L) "Edit Expense" else "Add Expense")
                },
                navigationIcon = {
                    IconButton(onClick = attemptBack, modifier = Modifier.testTag("expense_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showKeypad = !showKeypad }) {
                        Icon(
                            imageVector = if (showKeypad) Icons.Rounded.KeyboardHide else Icons.Rounded.Dialpad,
                            contentDescription = "Toggle keypad"
                        )
                    }
                    if (state.editingExpenseId != null && state.editingExpenseId > 0L) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("expense_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete expense",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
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
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Amount Hero Display
                    LedgerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showKeypad = true }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "AMOUNT (INR)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = MoneyFormatter.formatInputDisplay(state.amountInput),
                                style = MoneyHeroStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("expense_amount_display")
                            )
                        }
                    }

                    // Quick Repeat Templates
                    if ((state.editingExpenseId == null || state.editingExpenseId <= 0L) && state.quickTemplates.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Quick Repeat",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(end = 8.dp)
                            ) {
                                items(state.quickTemplates, key = { it.sourceExpenseId }) { tpl ->
                                    val catColor = Color(tpl.categoryColorArgb.toInt())
                                    Surface(
                                        onClick = { onApplyQuickTemplate(tpl) },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("quick_repeat_chip_${tpl.sourceExpenseId}")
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
                                                text = "${tpl.title} · ${MoneyFormatter.formatPaise(tpl.amountPaise, trimZeroPaise = true)}",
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

                    // Recent-First Category Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Category (Recent First)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = 8.dp)
                        ) {
                            items(state.categories, key = { it.id }) { cat ->
                                val selected = state.selectedCategoryId == cat.id
                                val catColor = Color(cat.colorArgb.toInt())
                                ApplePillChip(
                                    selected = selected,
                                    onClick = { onSelectCategory(cat.id) },
                                    label = cat.name,
                                    leadingIcon = CategoryVisuals.iconForKey(cat.iconKey),
                                    unselectedIconTint = catColor,
                                    modifier = Modifier.testTag("category_chip_${cat.name}")
                                )
                            }
                        }
                    }

                    // Date & Time Pickers
                    PaymentDateTimeRow(
                        timestampMillis = state.timestampMillis,
                        onDateSelectedUtcMillis = onSelectDate,
                        onTimeSelected = onSelectTime,
                        label = "Date & Time",
                        testTagPrefix = "expense"
                    )

                    // Wallet / Payment Method Row
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (state.accounts.isNotEmpty()) "Paid from Wallet" else "Payment Method",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.accounts.isNotEmpty()) {
                                items(state.accounts, key = { it.id }) { account ->
                                    val selected = state.selectedAccountId == account.id
                                    ApplePillChip(
                                        selected = selected,
                                        onClick = { onSelectAccount(account.id) },
                                        label = account.name,
                                        modifier = Modifier.testTag("expense_wallet_chip_${account.id}")
                                    )
                                }
                            } else {
                                items(CategoryVisuals.paymentMethods) { (method, icon) ->
                                    ApplePillChip(
                                        selected = state.paymentMethod == method,
                                        onClick = { onSelectPaymentMethod(method) },
                                        label = method,
                                        leadingIcon = icon
                                    )
                                }
                            }
                        }
                    }

                    // Note Input
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = state.note,
                            onValueChange = onNoteChange,
                            label = { Text("Note (optional)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("expense_note_input")
                        )
                        val autoMatched = state.autoMatchedCategoryName
                        if (autoMatched != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .testTag("expense_auto_matched_category")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Auto-matched to $autoMatched",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Shared Expense Card
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = "Split Expense",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text("Split Expense", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "Only your share counts toward budgets",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = state.isShared,
                                    onCheckedChange = { checked ->
                                        onToggleShared(checked)
                                        if (checked) showKeypad = false
                                    },
                                    modifier = Modifier.testTag("expense_shared_switch")
                                )
                            }

                            AnimatedVisibility(visible = state.isShared) {
                                if (state.people.isEmpty()) {
                                    Text(
                                        text = "Add at least one person in the People tab before splitting expenses.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else {
                                    SharedSplitConfigurator(
                                        state = state,
                                        onSelectPaidBy = onSelectPaidBy,
                                        onSelectSplitMode = onSelectSplitMode,
                                        onToggleIncludeMe = onToggleIncludeMe,
                                        onToggleParticipant = onToggleParticipant,
                                        onExactInputChange = onExactInputChange,
                                        onPercentInputChange = onPercentInputChange
                                    )
                                }
                            }
                        }
                    }

                    if (state.saveError != null) {
                        Text(
                            text = state.saveError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("expense_save_error")
                        )
                    }
                }

                // Bottom Sticky Keypad & Save Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = showKeypad) {
                        NumericKeypad(
                            onDigit = onKeypadDigit,
                            onBackspace = onKeypadBackspace,
                            leftKeyLabel = ".",
                            onLeftKey = onKeypadDecimal,
                            testTagPrefix = "expense_key"
                        )
                    }

                    Button(
                        onClick = onSave,
                        enabled = !state.isSaving,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("expense_save_button")
                    ) {
                        Text(
                            text = if (state.isShared && state.previewResult != null) {
                                "Save Split · My Share ${MoneyFormatter.formatPaise(state.previewResult.mySharePaise)}"
                            } else {
                                "Save Expense"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedSplitConfigurator(
    state: AddEditExpenseUiState,
    onSelectPaidBy: (Long?) -> Unit,
    onSelectSplitMode: (SplitMode) -> Unit,
    onToggleIncludeMe: (Boolean) -> Unit,
    onToggleParticipant: (Long) -> Unit,
    onExactInputChange: (Long, String) -> Unit,
    onPercentInputChange: (Long, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Paid By selector
        Text("Who Paid?", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = state.paidByPersonId == null,
                    onClick = { onSelectPaidBy(null) },
                    label = { Text("I Paid") }
                )
            }
            items(state.people, key = { it.id }) { person ->
                FilterChip(
                    selected = state.paidByPersonId == person.id,
                    onClick = { onSelectPaidBy(person.id) },
                    label = { Text(person.name) }
                )
            }
        }

        // Split Mode Selector
        Text("Split Method", style = MaterialTheme.typography.labelMedium)
        CupertinoSegmentedControl(
            items = SplitMode.entries,
            selectedItem = state.splitMode,
            onSelect = onSelectSplitMode,
            labelProvider = { mode ->
                when (mode) {
                    SplitMode.EQUAL -> "Equal"
                    SplitMode.EXACT -> "Exact ₹"
                    SplitMode.PERCENTAGE -> "Percent %"
                }
            },
            testTagProvider = { mode -> "split_mode_${mode.name.lowercase()}" }
        )

        // Participants List
        Text("Participants", style = MaterialTheme.typography.labelMedium)
        ParticipantSplitRow(
            name = "Me",
            checked = state.includeMeInSplit,
            onCheckedChange = onToggleIncludeMe,
            splitMode = state.splitMode,
            computedPaise = state.previewResult?.splits?.firstOrNull { it.personId == null }?.sharePaise,
            exactInput = state.exactInputsByKey[AddEditExpenseViewModel.ME_KEY].orEmpty(),
            percentInput = state.percentInputsByKey[AddEditExpenseViewModel.ME_KEY].orEmpty(),
            onExactChange = { onExactInputChange(AddEditExpenseViewModel.ME_KEY, it) },
            onPercentChange = { onPercentInputChange(AddEditExpenseViewModel.ME_KEY, it) }
        )

        state.people.forEach { person ->
            ParticipantSplitRow(
                name = person.name,
                checked = person.id in state.selectedPersonIds,
                onCheckedChange = { onToggleParticipant(person.id) },
                splitMode = state.splitMode,
                computedPaise = state.previewResult?.splits?.firstOrNull { it.personId == person.id }?.sharePaise,
                exactInput = state.exactInputsByKey[person.id].orEmpty(),
                percentInput = state.percentInputsByKey[person.id].orEmpty(),
                onExactChange = { onExactInputChange(person.id, it) },
                onPercentChange = { onPercentInputChange(person.id, it) }
            )
        }

        if (state.splitError != null) {
            Text(
                text = state.splitError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (state.previewResult != null) {
            Text(
                text = "Your budget share: ${MoneyFormatter.formatPaise(state.previewResult.mySharePaise)}",
                style = MoneyCaptionStyle,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ParticipantSplitRow(
    name: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    splitMode: SplitMode,
    computedPaise: Long?,
    exactInput: String,
    percentInput: String,
    onExactChange: (String) -> Unit,
    onPercentChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (checked) {
            when (splitMode) {
                SplitMode.EQUAL -> {
                    Text(
                        text = computedPaise?.let { MoneyFormatter.formatPaise(it) } ?: "₹0.00",
                        style = MoneyRowStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                SplitMode.EXACT -> {
                    OutlinedTextField(
                        value = exactInput,
                        onValueChange = onExactChange,
                        prefix = { Text("₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.widthIn(min = 104.dp, max = 124.dp)
                    )
                }

                SplitMode.PERCENTAGE -> {
                    OutlinedTextField(
                        value = percentInput,
                        onValueChange = onPercentChange,
                        suffix = { Text("%") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.widthIn(min = 96.dp, max = 116.dp)
                    )
                }
            }
        }
    }
}
