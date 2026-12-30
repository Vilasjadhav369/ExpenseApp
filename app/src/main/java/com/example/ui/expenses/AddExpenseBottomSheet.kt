package com.example.ui.expenses

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.R
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTypes
import com.example.data.db.CategoryEntity
import com.example.data.db.TransactionEntity
import com.example.data.repository.ExpenseDraft
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.AutoCategoryMatcher
import com.example.domain.CategoryInfo
import com.example.domain.DuplicateExpenseDetector
import com.example.domain.MoneyFormatter
import com.example.domain.QuickAddParseResult
import com.example.domain.QuickAddParser
import com.example.ui.components.AmountInputBuffer
import com.example.ui.components.NumericKeypad
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MoneyHeroStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Amount-first rapid-entry expense sheet.
 * Supports:
 * - Natural-text quick parser ("200 chai cash")
 * - Smart defaults (last category + wallet)
 * - Draft autosave & restore chip
 * - 60-second duplicate warning banner
 * - Lottie checkmark confirmation + haptic feedback
 * - Rapid-entry mode (keeps sheet open showing "Saved ✓")
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseBottomSheet(
    repository: LedgerRepository,
    preferencesRepository: PreferencesRepository,
    onDismiss: () -> Unit,
    onOpenFullEditor: (amountText: String?, note: String?) -> Unit,
    onSavedExpense: (savedId: Long, amountPaise: Long) -> Unit = { _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val ledgerColors = LocalLedgerColors.current

    var categories by remember { mutableStateOf<List<CategoryEntity>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<AccountEntity>>(emptyList()) }
    var recentTx by remember { mutableStateOf<List<TransactionEntity>>(emptyList()) }

    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var rapidEntryMode by remember { mutableStateOf(false) }
    var pendingDraft by remember { mutableStateOf<ExpenseDraft?>(null) }
    var duplicateWarningText by remember { mutableStateOf<String?>(null) }
    var savedBanner by remember { mutableStateOf(false) }
    var playSuccessLottie by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var lastParseResult by remember { mutableStateOf<QuickAddParseResult?>(null) }

    val lottieComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.lottie_check_success))
    val lottieProgress by animateLottieCompositionAsState(
        composition = lottieComposition,
        isPlaying = playSuccessLottie,
        iterations = 1,
        restartOnPlay = true
    )

    LaunchedEffect(Unit) {
        categories = repository.observeActiveCategories().first()
        accounts = repository.observeActiveAccounts().first()
        recentTx = repository.observeActiveTransactions().first().take(25)
        val prefs = preferencesRepository.preferencesFlow.first()
        selectedCategoryId = prefs.lastUsedCategoryId?.takeIf { id -> categories.any { it.id == id } }
            ?: categories.firstOrNull()?.id
        selectedAccountId = prefs.lastUsedAccountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id
        pendingDraft = prefs.expenseDraft
    }

    // Autosave draft whenever user enters amount or note
    LaunchedEffect(amountText, noteText, selectedCategoryId, selectedAccountId) {
        if (amountText.isNotBlank() || noteText.isNotBlank()) {
            preferencesRepository.saveExpenseDraft(
                ExpenseDraft(
                    amountInput = amountText,
                    note = noteText,
                    categoryId = selectedCategoryId,
                    accountId = selectedAccountId
                )
            )
        }
    }

    // Reset duplicate warning when inputs change
    LaunchedEffect(amountText, selectedCategoryId) {
        duplicateWarningText = null
    }

    fun applySmartParse(input: String) {
        noteText = input
        val catInfos = categories.map { CategoryInfo(it.id, it.name, it.iconKey, it.colorArgb) }
        val parsed = QuickAddParser.parse(input, catInfos, accounts)
        lastParseResult = if (input.isBlank()) null else parsed
        if (!parsed.isAmbiguous && parsed.amountPaise != null && parsed.amountPaise > 0L && amountText.isBlank()) {
            amountText = MoneyFormatter.paiseToEditableString(parsed.amountPaise)
        }
        parsed.suggestedCategoryId?.let { selectedCategoryId = it }
        parsed.suggestedAccountId?.let { selectedAccountId = it }
    }

    fun performSave(allowDuplicate: Boolean) {
        val catId = selectedCategoryId ?: categories.firstOrNull()?.id
        val amountPaise = MoneyFormatter.parseRupeeInputToPaise(amountText) ?: 0L
        if (amountPaise <= 0L) {
            errorText = "Enter an amount above ₹0."
            return
        }
        if (catId == null) {
            errorText = "Pick a category."
            return
        }
        val now = System.currentTimeMillis()
        if (!allowDuplicate) {
            val dup = DuplicateExpenseDetector.findRecentDuplicate(
                amountPaise = amountPaise,
                categoryId = catId,
                timestampMillis = now,
                existingTransactions = recentTx
            )
            if (dup != null) {
                duplicateWarningText = "Same amount & category logged just now. Tap Save Again to keep both."
                return
            }
        }

        val selectedAcc = accounts.firstOrNull { it.id == selectedAccountId }
        val methodLabel = selectedAcc?.let { AccountTypes.paymentMethodLabelForType(it.type) } ?: "UPI"

        scope.launch {
            isSaving = true
            errorText = null
            duplicateWarningText = null
            runCatching {
                val savedId = repository.savePersonalExpense(
                    amountPaise = amountPaise,
                    categoryId = catId,
                    timestampMillis = now,
                    note = noteText.trim(),
                    paymentMethod = methodLabel,
                    accountId = selectedAcc?.id
                )
                preferencesRepository.recordSmartExpenseDefaults(
                    categoryId = catId,
                    accountId = selectedAcc?.id,
                    paymentMethod = methodLabel
                )
                preferencesRepository.clearExpenseDraft()
                pendingDraft = null
                savedId
            }.onSuccess { savedId ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                playSuccessLottie = true
                savedBanner = true
                recentTx = repository.observeActiveTransactions().first().take(25)
                onSavedExpense(savedId, amountPaise)
                if (rapidEntryMode) {
                    amountText = ""
                    noteText = ""
                    delay(1200L)
                    playSuccessLottie = false
                    savedBanner = false
                } else {
                    delay(650L)
                    onDismiss()
                }
            }.onFailure { err ->
                errorText = err.message ?: "Could not save expense."
            }
            isSaving = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Add Expense",
                    style = MaterialTheme.typography.titleLarge
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenFullEditor(amountText.takeIf { it.isNotBlank() }, noteText.takeIf { it.isNotBlank() })
                    },
                    modifier = Modifier.testTag("sheet_open_full_editor")
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Split / More")
                }
            }

            // Restore autosaved draft chip if available
            val draft = pendingDraft
            if (draft != null && draft.hasContent && amountText.isBlank() && noteText.isBlank()) {
                Surface(
                    onClick = {
                        amountText = draft.amountInput
                        noteText = draft.note
                        draft.categoryId?.let { selectedCategoryId = it }
                        draft.accountId?.let { selectedAccountId = it }
                        pendingDraft = null
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.testTag("sheet_restore_draft_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Restore draft · ₹${draft.amountInput.ifBlank { "0" }} ${draft.note}".trim(),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Amount Display + Lottie Check Overlay
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, ledgerColors.hairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = MoneyFormatter.formatInputDisplay(amountText),
                            style = MoneyHeroStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("sheet_amount_display")
                        )
                        AnimatedVisibility(visible = savedBanner, enter = fadeIn(), exit = fadeOut()) {
                            Text(
                                text = "Saved ✓",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (playSuccessLottie) {
                        LottieAnimation(
                            composition = lottieComposition,
                            progress = { lottieProgress },
                            modifier = Modifier
                                .size(44.dp)
                                .align(Alignment.CenterEnd)
                        )
                    }
                }
            }

            // Natural-language quick-add note field ("200 chai cash")
            OutlinedTextField(
                value = noteText,
                onValueChange = { applySmartParse(it) },
                placeholder = { Text("Note or \"₹1,250 groceries upi\"") },
                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_note_input")
            )

            // Live Quick Add parse preview / ambiguous multi-number confirmation
            lastParseResult?.let { parsed ->
                val catName = parsed.suggestedCategoryId?.let { id -> categories.firstOrNull { it.id == id }?.name }
                val accName = parsed.suggestedAccountId?.let { id -> accounts.firstOrNull { it.id == id }?.name }
                if (parsed.isAmbiguous && parsed.amountCandidatesPaise.size >= 2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_parse_ambiguous_prompt"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Multiple numbers found — pick the amount:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(parsed.amountCandidatesPaise, key = { it }) { candidatePaise ->
                                FilterChip(
                                    selected = MoneyFormatter.parseRupeeInputToPaise(amountText) == candidatePaise,
                                    onClick = {
                                        amountText = MoneyFormatter.paiseToEditableString(candidatePaise)
                                        errorText = null
                                    },
                                    label = { Text(MoneyFormatter.formatPaise(candidatePaise, trimZeroPaise = true)) },
                                    modifier = Modifier.testTag("sheet_parse_candidate_$candidatePaise")
                                )
                            }
                        }
                    }
                } else if (parsed.amountPaise != null || catName != null || accName != null) {
                    val previewParts = buildList {
                        parsed.amountPaise?.let { add(MoneyFormatter.formatPaise(it, trimZeroPaise = true)) }
                        catName?.let { add(it) }
                        accName?.let { add(it) }
                    }
                    if (previewParts.isNotEmpty()) {
                        Text(
                            text = "Parsed: ${previewParts.joinToString(" · ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("sheet_parse_preview_text")
                        )
                    }
                }
            }

            // Category chips row (above keypad for 2-tap ergonomics)
            if (categories.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCategoryId = cat.id
                            },
                            label = { Text(cat.name) },
                            modifier = Modifier.testTag("sheet_cat_${cat.id}")
                        )
                    }
                }
            }

            // Wallet selector chips
            if (accounts.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(accounts, key = { it.id }) { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedAccountId = acc.id
                            },
                            label = { Text(acc.name) },
                            modifier = Modifier.testTag("sheet_account_${acc.id}")
                        )
                    }
                }
            }

            // Duplicate warning banner
            if (duplicateWarningText != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sheet_duplicate_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Warning,
                            contentDescription = "Duplicate warning",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = duplicateWarningText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Amount-first tactile numeric keypad
            NumericKeypad(
                onDigit = { digit ->
                    errorText = null
                    amountText = AmountInputBuffer.appendDigit(amountText, digit)
                },
                onBackspace = {
                    amountText = AmountInputBuffer.backspace(amountText)
                },
                leftKeyLabel = ".",
                onLeftKey = {
                    amountText = AmountInputBuffer.appendDecimal(amountText)
                },
                testTagPrefix = "sheet_keypad"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rapid entry mode",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "Keep sheet open to log back-to-back",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = rapidEntryMode,
                    onCheckedChange = { rapidEntryMode = it },
                    modifier = Modifier.testTag("sheet_rapid_entry_switch")
                )
            }

            Button(
                onClick = { performSave(allowDuplicate = duplicateWarningText != null) },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sheet_save_expense_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (duplicateWarningText != null) "Save Again" else "Save Expense",
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}
