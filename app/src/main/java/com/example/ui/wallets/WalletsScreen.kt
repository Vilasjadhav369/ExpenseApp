package com.example.ui.wallets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTransferEntity
import com.example.data.db.AccountTypes
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.TransactionEntity
import com.example.data.repository.LedgerRepository
import com.example.domain.AccountBalanceCalculator
import com.example.domain.AccountBalanceSummary
import com.example.domain.LedgerEntryType
import com.example.domain.MoneyFormatter
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.AppleSheetHeader
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerDateFormatter
import com.example.ui.components.LedgerEmptyState
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyRowStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WalletTimelineItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val signedPaise: Long,
    val timestampMillis: Long
)

data class WalletsUiState(
    val isLoading: Boolean = true,
    val walletSummaries: List<AccountBalanceSummary> = emptyList(),
    val totalBalancePaise: Long = 0L,
    val transfers: List<AccountTransferEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val inflows: List<MoneyReceivedEntity> = emptyList(),
    val ledgerEntries: List<LedgerEntryEntity> = emptyList(),
    val unassignedLedgerEntryCount: Int = 0,
    val accountNameMap: Map<Long, String> = emptyMap()
)

class WalletsViewModel(
    private val repository: LedgerRepository
) : ViewModel() {

    val uiState: StateFlow<WalletsUiState> = combine(
        repository.observeActiveAccounts(),
        repository.observeActiveTransactions(),
        repository.observeActiveMoneyReceived(),
        repository.observeActiveTransfers(),
        repository.observeAllActiveLedgerEntries()
    ) { accounts, transactions, inflows, transfers, ledgerEntries ->
        val summaries = AccountBalanceCalculator.calculateBalances(
            accounts = accounts,
            transactions = transactions,
            moneyReceived = inflows,
            transfers = transfers,
            ledgerEntries = ledgerEntries
        )
        val unassignedCount = ledgerEntries.count { entry ->
            !entry.isDeleted &&
                entry.entryType != LedgerEntryType.SHARED_EXPENSE.name &&
                entry.accountId == null
        }
        WalletsUiState(
            isLoading = false,
            walletSummaries = summaries,
            totalBalancePaise = AccountBalanceCalculator.totalNetBalancePaise(summaries),
            transfers = transfers,
            transactions = transactions,
            inflows = inflows,
            ledgerEntries = ledgerEntries,
            unassignedLedgerEntryCount = unassignedCount,
            accountNameMap = accounts.associate { it.id to it.name }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WalletsUiState()
    )

    fun addAccount(name: String, type: String, openingBalancePaise: Long) {
        viewModelScope.launch {
            runCatching {
                repository.addAccount(name, type, openingBalancePaise)
            }
        }
    }

    fun updateOpeningBalance(account: AccountEntity, openingBalancePaise: Long) {
        viewModelScope.launch {
            runCatching {
                repository.updateAccount(account.copy(openingBalancePaise = openingBalancePaise))
            }
        }
    }

    fun saveTransfer(fromId: Long, toId: Long, amountPaise: Long, note: String) {
        viewModelScope.launch {
            runCatching {
                repository.saveTransfer(fromId, toId, amountPaise, note)
            }
        }
    }

    fun softDeleteTransfer(transferId: Long) {
        viewModelScope.launch { repository.softDeleteTransfer(transferId) }
    }

    fun restoreTransfer(transferId: Long) {
        viewModelScope.launch { repository.restoreTransfer(transferId) }
    }

    class Factory(private val repository: LedgerRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WalletsViewModel(repository) as T
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletsScreen(
    viewModel: WalletsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current

    var showAddDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var inspectingAccount by remember { mutableStateOf<AccountBalanceSummary?>(null) }

    inspectingAccount?.let { summary ->
        val timeline = remember(summary.account.id, state.transactions, state.inflows, state.transfers, state.ledgerEntries) {
            buildWalletTimeline(
                accountId = summary.account.id,
                transactions = state.transactions,
                inflows = state.inflows,
                transfers = state.transfers,
                ledgerEntries = state.ledgerEntries,
                accountNameMap = state.accountNameMap
            )
        }
        WalletDetailBottomSheet(
            summary = summary,
            timeline = timeline,
            onDismiss = { inspectingAccount = null }
        )
    }

    if (showAddDialog) {
        AddWalletDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, type, opening ->
                viewModel.addAccount(name, type, opening)
                showAddDialog = false
            }
        )
    }

    editingAccount?.let { acc ->
        EditOpeningBalanceDialog(
            account = acc,
            onDismiss = { editingAccount = null },
            onSave = { nextOpening ->
                viewModel.updateOpeningBalance(acc, nextOpening)
                editingAccount = null
            }
        )
    }

    if (showTransferDialog && state.walletSummaries.size >= 2) {
        TransferDialog(
            accounts = state.walletSummaries.map { it.account },
            onDismiss = { showTransferDialog = false },
            onTransfer = { fromId, toId, amountPaise, note ->
                viewModel.saveTransfer(fromId, toId, amountPaise, note)
                showTransferDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar("Transfer recorded (excluded from expenses)")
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
            TopAppBar(
                title = { Text("Wallets & Transfers") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("wallets_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("wallets_add_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add wallet")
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
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "wallets_total_card") {
                    LedgerCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "NET ACROSS WALLETS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = MoneyFormatter.formatPaise(state.totalBalancePaise),
                                style = MoneyHeroStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.testTag("wallets_net_balance_text")
                            )
                            Text(
                                text = "Internal transfers move money between wallets without changing your monthly spend.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { showTransferDialog = true },
                                enabled = state.walletSummaries.size >= 2,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wallets_transfer_button")
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Transfer Between Wallets")
                            }
                        }
                    }
                }

                if (state.unassignedLedgerEntryCount > 0) {
                    item(key = "unassigned_banner") {
                        LedgerCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallets_unassigned_banner"),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "${state.unassignedLedgerEntryCount} historical IOU/settlement ${if (state.unassignedLedgerEntryCount == 1) "entry is" else "entries are"} unassigned to a wallet. Open a person in People to link them without guessing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                item(key = "wallets_header") {
                    AppleSectionHeader("Your Wallets")
                }

                items(state.walletSummaries, key = { "wallet_${it.account.id}" }) { item ->
                    val icon: ImageVector = when (item.account.type) {
                        AccountTypes.CASH -> Icons.Rounded.Payments
                        AccountTypes.CARD -> Icons.Rounded.CreditCard
                        AccountTypes.UPI_BANK -> Icons.Rounded.AccountBalance
                        else -> Icons.Rounded.AccountBalanceWallet
                    }
                    val accent = Color(item.account.colorArgb.toInt())
                    LedgerCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspectingAccount = item }
                            .testTag("wallet_card_${item.account.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, contentDescription = item.account.name, tint = accent)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.account.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Opening: ${MoneyFormatter.formatPaise(item.account.openingBalancePaise, trimZeroPaise = true)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = MoneyFormatter.formatPaise(item.currentBalancePaise, trimZeroPaise = true),
                                    style = MoneyRowStyle,
                                    color = if (item.currentBalancePaise < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(onClick = { editingAccount = item.account }) {
                                    Text("Edit Opening")
                                }
                            }
                        }
                    }
                }

                item(key = "transfers_header") {
                    AppleSectionHeader("Recent Transfers")
                }

                if (state.transfers.isEmpty()) {
                    item(key = "transfers_empty") {
                        LedgerEmptyState(
                            icon = Icons.Rounded.SwapHoriz,
                            title = "No transfers yet",
                            subtitle = "Track ATM withdrawals or bank-to-cash top-ups without inflating expenses."
                        )
                    }
                } else {
                    items(state.transfers, key = { "tr_${it.id}" }) { tr ->
                        val fromName = state.accountNameMap[tr.fromAccountId] ?: "Wallet"
                        val toName = state.accountNameMap[tr.toAccountId] ?: "Wallet"
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$fromName → $toName", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = buildString {
                                            if (tr.note.isNotBlank()) append("${tr.note} · ")
                                            append(LedgerDateFormatter.formatRelativeDateTime12h(tr.timestampMillis))
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = MoneyFormatter.formatPaise(tr.amountPaise, trimZeroPaise = true),
                                    style = MoneyRowStyle
                                )
                                IconButton(
                                    onClick = {
                                        viewModel.softDeleteTransfer(tr.id)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = "Transfer deleted",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                viewModel.restoreTransfer(tr.id)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete transfer")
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
private fun AddWalletDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountTypes.UPI_BANK) }
    var openingText by remember { mutableStateOf("") }
    val types = listOf(AccountTypes.UPI_BANK, AccountTypes.CASH, AccountTypes.CARD, AccountTypes.OTHER)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Wallet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(AccountTypes.displayLabel(t).substringBefore(" ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = openingText,
                    onValueChange = { openingText = it },
                    label = { Text("Opening balance (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val paise = MoneyFormatter.parseRupeeInputToPaise(openingText) ?: 0L
                    onSave(name.trim(), type, paise)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditOpeningBalanceDialog(
    account: AccountEntity,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    var openingText by remember { mutableStateOf(MoneyFormatter.paiseToEditableString(account.openingBalancePaise)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Opening balance · ${account.name}") },
        text = {
            OutlinedTextField(
                value = openingText,
                onValueChange = { openingText = it },
                label = { Text("Amount (₹)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = MoneyFormatter.parseRupeeInputToPaise(openingText) ?: 0L
                    onSave(paise)
                }
            ) { Text("Update") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TransferDialog(
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onTransfer: (Long, Long, Long, String) -> Unit
) {
    var fromId by remember { mutableStateOf(accounts.first().id) }
    var toId by remember { mutableStateOf(accounts.getOrNull(1)?.id ?: accounts.first().id) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val amountPaise = MoneyFormatter.parseRupeeInputToPaise(amountText) ?: 0L
    val canSubmit = fromId != toId && amountPaise > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transfer Money") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("From", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.take(3).forEach { acc ->
                        FilterChip(
                            selected = fromId == acc.id,
                            onClick = { fromId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
                Text("To", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.take(3).forEach { acc ->
                        FilterChip(
                            selected = toId == acc.id,
                            onClick = { toId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("transfer_amount_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (e.g. ATM withdrawal)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = { onTransfer(fromId, toId, amountPaise, note) },
                modifier = Modifier.testTag("transfer_confirm_button")
            ) {
                Text("Transfer")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun buildWalletTimeline(
    accountId: Long,
    transactions: List<TransactionEntity>,
    inflows: List<MoneyReceivedEntity>,
    transfers: List<AccountTransferEntity>,
    ledgerEntries: List<LedgerEntryEntity>,
    accountNameMap: Map<Long, String>
): List<WalletTimelineItem> {
    val items = mutableListOf<WalletTimelineItem>()
    transactions.filter { !it.isDeleted && it.accountId == accountId && it.paidByPersonId == null }.forEach { tx ->
        items += WalletTimelineItem(
            key = "tx_${tx.id}",
            title = tx.note.ifBlank { "Expense" },
            subtitle = if (tx.isShared) "Shared bill paid by you · ${LedgerDateFormatter.formatShortDate(tx.timestampMillis)}"
            else "Expense · ${LedgerDateFormatter.formatShortDate(tx.timestampMillis)}",
            signedPaise = -tx.totalAmountPaise,
            timestampMillis = tx.timestampMillis
        )
    }
    inflows.filter { !it.isDeleted && it.accountId == accountId }.forEach { entry ->
        items += WalletTimelineItem(
            key = "in_${entry.id}",
            title = entry.note.ifBlank { "Money received" },
            subtitle = "Inflow · ${LedgerDateFormatter.formatShortDate(entry.timestampMillis)}",
            signedPaise = entry.amountPaise,
            timestampMillis = entry.timestampMillis
        )
    }
    transfers.filter { !it.isDeleted && (it.fromAccountId == accountId || it.toAccountId == accountId) }.forEach { tr ->
        val outgoing = tr.fromAccountId == accountId
        val peerName = accountNameMap[if (outgoing) tr.toAccountId else tr.fromAccountId] ?: "Wallet"
        items += WalletTimelineItem(
            key = "tr_${tr.id}_$outgoing",
            title = if (outgoing) "Transfer to $peerName" else "Transfer from $peerName",
            subtitle = "Internal transfer · not spend/income · ${LedgerDateFormatter.formatShortDate(tr.timestampMillis)}",
            signedPaise = if (outgoing) -tr.amountPaise else tr.amountPaise,
            timestampMillis = tr.timestampMillis
        )
    }
    ledgerEntries.filter {
        !it.isDeleted &&
            it.entryType != LedgerEntryType.SHARED_EXPENSE.name &&
            it.accountId == accountId
    }.forEach { entry ->
        val walletDelta = -entry.amountPaise
        val label = when {
            entry.entryType == LedgerEntryType.LENT.name -> "Lent · not spend"
            entry.entryType == LedgerEntryType.BORROWED.name -> "Borrowed · not income"
            walletDelta >= 0L -> "IOU repayment · not income"
            else -> "IOU settlement · not spend"
        }
        items += WalletTimelineItem(
            key = "iou_${entry.id}",
            title = entry.note.ifBlank { label },
            subtitle = "$label · ${LedgerDateFormatter.formatShortDate(entry.timestampMillis)}",
            signedPaise = walletDelta,
            timestampMillis = entry.timestampMillis
        )
    }
    return items.sortedByDescending { it.timestampMillis }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletDetailBottomSheet(
    summary: AccountBalanceSummary,
    timeline: List<WalletTimelineItem>,
    onDismiss: () -> Unit
) {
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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("wallet_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppleSheetHeader(
                title = summary.account.name,
                subtitle = "Current balance: ${MoneyFormatter.formatPaise(summary.currentBalancePaise, trimZeroPaise = true)}"
            )
            Text(
                text = "Opening ${MoneyFormatter.formatPaise(summary.account.openingBalancePaise, trimZeroPaise = true)} · " +
                    "IOU movement ${MoneyFormatter.formatPaise(summary.netIouMovementPaise, showSign = true, trimZeroPaise = true)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (timeline.isEmpty()) {
                Text(
                    text = "No activity linked to this wallet yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                timeline.take(30).forEach { row ->
                    LedgerCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = row.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MoneyFormatter.formatPaise(row.signedPaise, showSign = true, trimZeroPaise = true),
                                style = MoneyRowStyle,
                                color = if (row.signedPaise >= 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
