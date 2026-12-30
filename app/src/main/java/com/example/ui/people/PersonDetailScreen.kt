package com.example.ui.people

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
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
import com.example.data.db.AccountEntity
import com.example.domain.LedgerEntryType
import com.example.domain.MoneyFormatter
import com.example.domain.PaymentDateTimeUtils
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.PaymentDateTimeRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyCaptionStyle
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyRowStyle
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class LedgerDialogMode {
    NONE, LENT, BORROWED, SETTLE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
    state: PersonDetailUiState,
    onBack: () -> Unit,
    onAddLent: (Long, String, Long, Long?, Long?) -> Unit,
    onAddBorrowed: (Long, String, Long, Long?, Long?) -> Unit,
    onSettleUp: (Long, String, Long, Long?) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onRestoreEntry: (Long) -> Unit,
    onAssignEntryAccount: (Long, Long?) -> Unit = { _, _ -> }
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current
    val context = LocalContext.current
    var dialogMode by remember { mutableStateOf(LedgerDialogMode.NONE) }
    var assignEntryId by remember { mutableStateOf<Long?>(null) }

    val accountNamesById = remember(state.accounts) {
        state.accounts.associate { it.id to it.name }
    }

    if (assignEntryId != null) {
        val targetId = assignEntryId!!
        val currentAccId = state.entryAccountIds[targetId]
        AssignWalletDialog(
            accounts = state.accounts,
            currentAccountId = currentAccId,
            onDismiss = { assignEntryId = null },
            onSelect = { chosenAccountId ->
                onAssignEntryAccount(targetId, chosenAccountId)
                assignEntryId = null
            }
        )
    }

    if (dialogMode != LedgerDialogMode.NONE) {
        LedgerAmountDialog(
            mode = dialogMode,
            currentBalancePaise = state.currentBalancePaise,
            accounts = state.accounts,
            onDismiss = { dialogMode = LedgerDialogMode.NONE },
            onConfirm = { amountPaise, note, timestampMillis, dueDateMillis, accountId ->
                when (dialogMode) {
                    LedgerDialogMode.LENT -> onAddLent(amountPaise, note, timestampMillis, dueDateMillis, accountId)
                    LedgerDialogMode.BORROWED -> onAddBorrowed(amountPaise, note, timestampMillis, dueDateMillis, accountId)
                    LedgerDialogMode.SETTLE -> onSettleUp(amountPaise, note, timestampMillis, accountId)
                    LedgerDialogMode.NONE -> Unit
                }
                dialogMode = LedgerDialogMode.NONE
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(state.person?.name ?: "Ledger") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("person_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.currentBalancePaise != 0L) {
                        IconButton(
                            onClick = {
                                val personName = state.person?.name ?: "there"
                                val absFormatted = MoneyFormatter.formatPaise(abs(state.currentBalancePaise), trimZeroPaise = true)
                                val msg = if (state.currentBalancePaise > 0L) {
                                    "Hi $personName, quick friendly reminder — pending amount on RupeeLedger is $absFormatted whenever you're free. Thanks!"
                                } else {
                                    "Hi $personName, noting that I owe you $absFormatted on RupeeLedger — will settle soon!"
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Send reminder via WhatsApp or Messages"))
                            },
                            modifier = Modifier.testTag("person_detail_share_reminder")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share settle reminder")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        val balance = state.currentBalancePaise
        val balanceColor = when {
            balance > 0L -> ledgerColors.owesMe
            balance < 0L -> ledgerColors.iOwe
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        val balanceStatus = when {
            balance > 0L -> "${state.person?.name ?: "They"} owes you"
            balance < 0L -> "You owe ${state.person?.name ?: "them"}"
            else -> "All settled up"
        }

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
                // Hero Balance Card
                item(key = "balance_hero") {
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = balanceStatus,
                                style = MaterialTheme.typography.titleSmall,
                                color = balanceColor
                            )
                            Text(
                                text = MoneyFormatter.formatPaise(abs(balance)),
                                style = MoneyHeroStyle,
                                color = balanceColor,
                                modifier = Modifier.testTag("person_detail_balance")
                            )
                            Text(
                                text = "Lent & borrowed entries never count toward monthly budgets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Action Buttons Row
                item(key = "ledger_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { dialogMode = LedgerDialogMode.LENT },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("person_lent_button")
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Lent")
                        }
                        FilledTonalButton(
                            onClick = { dialogMode = LedgerDialogMode.BORROWED },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("person_borrowed_button")
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Borrowed")
                        }
                        Button(
                            onClick = { dialogMode = LedgerDialogMode.SETTLE },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("person_settle_button")
                        ) {
                            Icon(Icons.Rounded.Handshake, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Settle")
                        }
                    }
                }

                if (state.history.isEmpty()) {
                    item(key = "history_empty") {
                        LedgerEmptyState(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "No Ledger Entries",
                            subtitle = "Record money lent, borrowed, or split an expense with ${state.person?.name ?: "this person"}."
                        )
                    }
                } else {
                    item(key = "history_header") {
                        Text(
                            text = "Ledger History",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(state.history, key = { it.record.id }) { item ->
                        val rec = item.record
                        val isPositive = rec.amountPaise >= 0L
                        val entryColor = if (isPositive) ledgerColors.owesMe else ledgerColors.iOwe
                        val typeLabel = when (rec.entryType) {
                            LedgerEntryType.LENT -> "Lent"
                            LedgerEntryType.BORROWED -> "Borrowed"
                            LedgerEntryType.SHARED_EXPENSE -> "Shared Bill"
                            LedgerEntryType.SETTLEMENT -> "Settlement"
                        }

                        LedgerCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StatusPill(
                                            text = typeLabel,
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = LedgerDateFormatter.formatDateTime12h(rec.timestampMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (rec.note.isNotBlank()) {
                                        Text(
                                            text = rec.note,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    if (rec.dueDateMillis != null) {
                                        Text(
                                            text = "Due: ${LedgerDateFormatter.formatShortDate(rec.dueDateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    if (rec.entryType != LedgerEntryType.SHARED_EXPENSE) {
                                        val linkedAccountId = state.entryAccountIds[rec.id]
                                        val linkedAccountName = linkedAccountId?.let { accountNamesById[it] }
                                        Text(
                                            text = linkedAccountName?.let { "Wallet: $it · not spend/income" }
                                                ?: "Unassigned wallet · Tap to link",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (linkedAccountName != null) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.tertiary
                                            },
                                            modifier = Modifier
                                                .clickable { assignEntryId = rec.id }
                                                .padding(vertical = 2.dp)
                                                .testTag("ledger_entry_wallet_${rec.id}")
                                        )
                                    } else {
                                        Text(
                                            text = "From shared bill",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MoneyFormatter.formatPaise(rec.amountPaise, showSign = true),
                                        style = MoneyRowStyle,
                                        color = entryColor
                                    )
                                    Text(
                                        text = "Bal: ${MoneyFormatter.formatPaise(item.runningBalancePaise, showSign = true)}",
                                        style = MoneyCaptionStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (rec.sourceTransactionId == null) {
                                    IconButton(
                                        onClick = {
                                            onDeleteEntry(rec.id)
                                            scope.launch {
                                                val res = snackbarHostState.showSnackbar(
                                                    message = "$typeLabel entry deleted",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (res == SnackbarResult.ActionPerformed) {
                                                    onRestoreEntry(rec.id)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete ledger entry",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerAmountDialog(
    mode: LedgerDialogMode,
    currentBalancePaise: Long,
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, Long, Long?, Long?) -> Unit
) {
    val defaultAmount = if (mode == LedgerDialogMode.SETTLE && currentBalancePaise != 0L) {
        MoneyFormatter.paiseToEditableString(abs(currentBalancePaise))
    } else ""

    var amountText by remember(mode) { mutableStateOf(defaultAmount) }
    var noteText by remember(mode) { mutableStateOf("") }
    var paymentTimestampMillis by remember(mode) { mutableStateOf(System.currentTimeMillis()) }
    var dueDateMillis by remember(mode) { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember(mode, accounts) { mutableStateOf(accounts.firstOrNull()?.id) }
    var showDueDatePicker by remember { mutableStateOf(false) }

    if (showDueDatePicker) {
        val initialDueUtc = PaymentDateTimeUtils.localDateToUtcMidnightMillis(
            dueDateMillis ?: System.currentTimeMillis()
        )
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialDueUtc)
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utc ->
                        dueDateMillis = PaymentDateTimeUtils.mergeUtcDatePreservingLocalTime(
                            currentMillis = dueDateMillis ?: System.currentTimeMillis(),
                            selectedUtcDateMillis = utc
                        )
                    }
                    showDueDatePicker = false
                }) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    val title = when (mode) {
        LedgerDialogMode.LENT -> "Record Money Lent"
        LedgerDialogMode.BORROWED -> "Record Money Borrowed"
        LedgerDialogMode.SETTLE -> "Settle Up"
        LedgerDialogMode.NONE -> ""
    }

    val parsedPaise = MoneyFormatter.parseRupeeInputToPaise(amountText) ?: 0L
    val overpayHint = if (mode == LedgerDialogMode.SETTLE && currentBalancePaise != 0L && parsedPaise > abs(currentBalancePaise)) {
        val excess = parsedPaise - abs(currentBalancePaise)
        "Overpayment of ${MoneyFormatter.formatPaise(excess)} will flip the remaining balance."
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (INR)") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ledger_dialog_amount")
                )
                if (overpayHint != null) {
                    Text(
                        text = overpayHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (accounts.isNotEmpty()) {
                    val selectedWalletName = accounts.firstOrNull { it.id == selectedAccountId }?.name
                    val directionText = when {
                        selectedWalletName == null -> "No wallet linked · affects IOU balance only"
                        mode == LedgerDialogMode.LENT -> "Pays out from $selectedWalletName (not spend)"
                        mode == LedgerDialogMode.BORROWED -> "Received into $selectedWalletName (not income)"
                        currentBalancePaise > 0L -> "Received into $selectedWalletName (repayment, not income)"
                        currentBalancePaise < 0L -> "Pays out from $selectedWalletName (repayment, not spend)"
                        else -> "Links to $selectedWalletName (IOU settlement)"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "WALLET",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            accounts.forEach { account ->
                                FilterChip(
                                    selected = selectedAccountId == account.id,
                                    onClick = { selectedAccountId = account.id },
                                    label = { Text(account.name) },
                                    modifier = Modifier.testTag("ledger_wallet_chip_${account.id}")
                                )
                            }
                            FilterChip(
                                selected = selectedAccountId == null,
                                onClick = { selectedAccountId = null },
                                label = { Text("No wallet") },
                                modifier = Modifier.testTag("ledger_wallet_chip_none")
                            )
                        }
                        Text(
                            text = directionText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PaymentDateTimeRow(
                    timestampMillis = paymentTimestampMillis,
                    onDateSelectedUtcMillis = { utc ->
                        paymentTimestampMillis = PaymentDateTimeUtils.mergeUtcDatePreservingLocalTime(
                            currentMillis = paymentTimestampMillis,
                            selectedUtcDateMillis = utc
                        )
                    },
                    onTimeSelected = { hour24, minute ->
                        paymentTimestampMillis = PaymentDateTimeUtils.mergeLocalTimePreservingDate(
                            currentMillis = paymentTimestampMillis,
                            hour24 = hour24,
                            minute = minute
                        )
                    },
                    label = "Payment Date & Time",
                    testTagPrefix = "ledger_dialog"
                )
                if (mode == LedgerDialogMode.LENT || mode == LedgerDialogMode.BORROWED) {
                    OutlinedButton(
                        onClick = { showDueDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            dueDateMillis?.let { "Return Due: ${LedgerDateFormatter.formatShortDate(it)}" }
                                ?: "Optional Return Due Date"
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsedPaise > 0L,
                onClick = {
                    onConfirm(
                        parsedPaise,
                        noteText.trim(),
                        paymentTimestampMillis,
                        dueDateMillis,
                        selectedAccountId
                    )
                },
                modifier = Modifier.testTag("ledger_dialog_save")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AssignWalletDialog(
    accounts: List<AccountEntity>,
    currentAccountId: Long?,
    onDismiss: () -> Unit,
    onSelect: (Long?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link wallet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose which wallet this entry used. Historical entries stay unassigned until you confirm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                accounts.forEach { account ->
                    OutlinedButton(
                        onClick = { onSelect(account.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("assign_wallet_${account.id}")
                    ) {
                        Text(if (currentAccountId == account.id) "${account.name} (Current)" else account.name)
                    }
                }
                TextButton(
                    onClick = { onSelect(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Keep unassigned")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
