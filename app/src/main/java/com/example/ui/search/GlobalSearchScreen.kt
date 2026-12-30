package com.example.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.AccountEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.PersonWithBalance
import com.example.data.db.TransactionWithCategory
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.MoneyFormatter
import com.example.ui.components.AppleInsetDivider
import com.example.ui.components.AppleSectionHeader
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.LedgerCard
import com.example.ui.components.LedgerEmptyState
import com.example.ui.components.SquircleIconBadge
import com.example.ui.home.CompactTransactionRow
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyRowStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    repository: LedgerRepository,
    preferencesRepository: PreferencesRepository,
    onBack: () -> Unit,
    onOpenExpense: (Long) -> Unit,
    onOpenPerson: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val ledgerColors = LocalLedgerColors.current

    var query by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var minAmountText by remember { mutableStateOf("") }
    var maxAmountText by remember { mutableStateOf("") }
    var recentSearches by remember { mutableStateOf<List<String>>(emptyList()) }

    var transactions by remember { mutableStateOf<List<TransactionWithCategory>>(emptyList()) }
    var people by remember { mutableStateOf<List<PersonWithBalance>>(emptyList()) }
    var categories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<AccountEntity>>(emptyList()) }

    LaunchedEffect(Unit) {
        transactions = repository.observeActiveTransactionsWithCategory().first()
        people = repository.observeActivePeopleWithBalances().first()
        categories = repository.observeActiveCategories().first()
        accounts = repository.observeActiveAccounts().first()
        recentSearches = preferencesRepository.preferencesFlow.first().recentSearches
    }

    val cleanQuery = query.trim().lowercase()
    val minPaise = minAmountText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseRupeeInputToPaise(it) }
    val maxPaise = maxAmountText.takeIf { it.isNotBlank() }?.let { MoneyFormatter.parseRupeeInputToPaise(it) }

    val matchedCategories = remember(cleanQuery, categories) {
        if (cleanQuery.isEmpty()) emptyList()
        else categories.filter { it.name.lowercase().contains(cleanQuery) }
    }
    val matchedPeople = remember(cleanQuery, people) {
        if (cleanQuery.isEmpty()) emptyList()
        else people.filter {
            it.name.lowercase().contains(cleanQuery) || it.phoneNote.lowercase().contains(cleanQuery)
        }
    }
    val matchedTransactions = remember(cleanQuery, transactions, selectedAccountId, minPaise, maxPaise) {
        transactions.filter { tx ->
            val qMatch = cleanQuery.isEmpty() ||
                tx.note.lowercase().contains(cleanQuery) ||
                tx.categoryName.lowercase().contains(cleanQuery) ||
                tx.paymentMethod.lowercase().contains(cleanQuery) ||
                (tx.paidByPersonName?.lowercase()?.contains(cleanQuery) == true)
            val accMatch = selectedAccountId == null || tx.accountId == selectedAccountId
            val minMatch = minPaise == null || tx.mySharePaise >= minPaise
            val maxMatch = maxPaise == null || tx.mySharePaise <= maxPaise
            qMatch && accMatch && minMatch && maxMatch
        }.take(40)
    }

    fun recordRecentIfNeeded(term: String) {
        val clean = term.trim()
        if (clean.length >= 2) {
            scope.launch {
                preferencesRepository.addRecentSearch(clean)
                recentSearches = preferencesRepository.preferencesFlow.first().recentSearches
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Search") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 680.dp)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search expenses, people, categories…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_search_input")
            )

            // Wallet filter chips
            if (accounts.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedAccountId == null,
                            onClick = { selectedAccountId = null },
                            label = { Text("All wallets") }
                        )
                    }
                    items(accounts, key = { it.id }) { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = {
                                selectedAccountId = if (selectedAccountId == acc.id) null else acc.id
                            },
                            label = { Text(acc.name) }
                        )
                    }
                }
            }

            // Min / Max rupee range
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = minAmountText,
                    onValueChange = { minAmountText = it },
                    label = { Text("Min ₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxAmountText,
                    onValueChange = { maxAmountText = it },
                    label = { Text("Max ₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            // Recent searches when empty
            if (cleanQuery.isEmpty() && recentSearches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppleSectionHeader("Recent Searches")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentSearches, key = { it }) { term ->
                            Surface(
                                onClick = { query = term },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ledgerColors.hairlineBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text(term, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (matchedPeople.isNotEmpty()) {
                    item(key = "people_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppleSectionHeader("People")
                            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                                matchedPeople.forEachIndexed { idx, p ->
                                    if (idx > 0) AppleInsetDivider(startIndent = 64.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                recordRecentIfNeeded(query)
                                                onOpenPerson(p.id)
                                            }
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SquircleIconBadge(
                                            icon = Icons.Rounded.Person,
                                            tint = Color(p.avatarColorArgb.toInt()),
                                            contentDescription = p.name
                                        )
                                        Text(
                                            text = p.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = when {
                                                p.balancePaise > 0L -> "+${MoneyFormatter.formatPaise(p.balancePaise, trimZeroPaise = true)}"
                                                p.balancePaise < 0L -> MoneyFormatter.formatPaise(p.balancePaise, trimZeroPaise = true)
                                                else -> "Settled"
                                            },
                                            style = MoneyRowStyle,
                                            color = when {
                                                p.balancePaise > 0L -> ledgerColors.owesMe
                                                p.balancePaise < 0L -> ledgerColors.iOwe
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (matchedCategories.isNotEmpty()) {
                    item(key = "categories_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppleSectionHeader("Categories")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(matchedCategories, key = { it.id }) { cat ->
                                    Surface(
                                        onClick = { query = cat.name },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, ledgerColors.hairlineBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = CategoryVisuals.iconForKey(cat.iconKey),
                                                contentDescription = null,
                                                tint = Color(cat.colorArgb.toInt()),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(cat.name, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "expenses_section") {
                    if (matchedTransactions.isEmpty() && matchedPeople.isEmpty() && matchedCategories.isEmpty()) {
                        Spacer(Modifier.size(8.dp))
                        LedgerEmptyState(
                            icon = Icons.Rounded.Search,
                            title = "No matches found",
                            subtitle = "Try another note, category name, wallet, or amount range."
                        )
                    } else if (matchedTransactions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppleSectionHeader("Expenses (${matchedTransactions.size})")
                            LedgerCard(modifier = Modifier.fillMaxWidth()) {
                                matchedTransactions.forEachIndexed { idx, tx ->
                                    if (idx > 0) AppleInsetDivider(startIndent = 72.dp)
                                    CompactTransactionRow(
                                        tx = tx,
                                        onClick = {
                                            recordRecentIfNeeded(query)
                                            onOpenExpense(tx.id)
                                        }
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
