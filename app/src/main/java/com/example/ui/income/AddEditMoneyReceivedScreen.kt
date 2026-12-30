package com.example.ui.income

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.MoneyFormatter
import com.example.domain.MoneyReceivedSource
import com.example.ui.components.AppleLargeTitleHeader
import com.example.ui.components.ApplePillChip
import com.example.ui.components.LedgerCard
import com.example.ui.components.MoneySourceVisuals
import com.example.ui.components.NumericKeypad
import com.example.ui.components.PaymentDateTimeRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyHeroStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditMoneyReceivedScreen(
    state: AddEditMoneyReceivedUiState,
    onBack: () -> Unit,
    onKeypadDigit: (Char) -> Unit,
    onKeypadDecimal: () -> Unit,
    onKeypadBackspace: () -> Unit,
    onSelectSource: (MoneyReceivedSource) -> Unit,
    onSelectPaymentMethod: (String) -> Unit,
    onSelectDate: (Long) -> Unit,
    onSelectTime: (Int, Int) -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ledgerColors = LocalLedgerColors.current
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
            text = { Text("Your edits to this entry will be lost if you go back now.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("received_discard_confirm_button")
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
            title = { Text("Delete this entry?") },
            text = { Text("This money received entry will be removed from your monthly totals.") },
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
                    modifier = Modifier.testTag("received_delete_confirm_button")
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
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AppleLargeTitleHeader(
                title = if (state.editingEntryId != null) "Edit Received" else "Money Received",
                navigationIcon = {
                    IconButton(
                        onClick = attemptBack,
                        modifier = Modifier.testTag("add_received_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.editingEntryId != null) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("edit_received_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete entry",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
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
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.fromRecurringRuleId != null) {
                    item(key = "recurring_prefill_banner") {
                        StatusPill(
                            text = "Logging scheduled allowance${state.recurringRuleTitle?.let { ": $it" } ?: ""} · advances next due date",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Amount Hero Display
                item(key = "amount_hero") {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "AMOUNT RECEIVED",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val displayAmount = if (state.amountInput.isEmpty()) {
                                "+₹0"
                            } else {
                                "+₹${state.amountInput}"
                            }
                            Text(
                                text = displayAmount,
                                style = MoneyHeroStyle,
                                color = ledgerColors.owesMe,
                                modifier = Modifier.testTag("add_received_amount_display")
                            )
                            if (state.amountPaise > 0L) {
                                Text(
                                    text = MoneyFormatter.formatPaise(state.amountPaise),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Source Picker (Parents, Allowance, Stipend, Gift, Refund, Other)
                item(key = "source_picker") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Received From / Source", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(MoneyReceivedSource.entries, key = { it.name }) { source ->
                                val selected = state.selectedSource == source
                                val accent = MoneySourceVisuals.accentColorFor(source)
                                Surface(
                                    onClick = { onSelectSource(source) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else ledgerColors.hairlineBorder
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("received_source_${source.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = MoneySourceVisuals.iconFor(source),
                                            contentDescription = null,
                                            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = source.displayLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Date & Time Pickers + Payment Mode
                item(key = "payment_and_date") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PaymentDateTimeRow(
                            timestampMillis = state.timestampMillis,
                            onDateSelectedUtcMillis = onSelectDate,
                            onTimeSelected = onSelectTime,
                            label = "Date & Time",
                            testTagPrefix = "add_received"
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Received Via", style = MaterialTheme.typography.titleSmall)
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(listOf("UPI", "Cash", "Bank", "Card"), key = { it }) { method ->
                                    ApplePillChip(
                                        label = method,
                                        selected = state.paymentMethod == method,
                                        onClick = { onSelectPaymentMethod(method) },
                                        modifier = Modifier.testTag("received_method_${method.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional Note Field
                item(key = "note_input") {
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = onNoteChange,
                        label = { Text("Note (optional)") },
                        placeholder = { Text("e.g., Papa UPI, Hostel allowance, Book refund") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_received_note_input")
                    )
                }

                // Validation Error
                if (state.saveError != null) {
                    item(key = "error_text") {
                        Text(
                            text = state.saveError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Tactile Numeric Keypad
                item(key = "numeric_keypad") {
                    NumericKeypad(
                        onDigit = onKeypadDigit,
                        onBackspace = onKeypadBackspace,
                        leftKeyLabel = ".",
                        onLeftKey = onKeypadDecimal,
                        enabled = !state.isSaving,
                        testTagPrefix = "received_keypad"
                    )
                }

                // Save Button
                item(key = "save_button") {
                    Button(
                        onClick = onSave,
                        enabled = !state.isSaving && state.amountPaise > 0L,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("add_received_save_button")
                    ) {
                        Icon(
                            imageVector = if (state.fromRecurringRuleId != null) Icons.Rounded.Repeat else Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            when {
                                state.editingEntryId != null -> "Update Entry"
                                state.fromRecurringRuleId != null -> "Log Allowance & Advance"
                                else -> "Save Money Received"
                            }
                        )
                    }
                }
            }
        }
    }
}
