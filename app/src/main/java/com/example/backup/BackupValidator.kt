package com.example.backup

import com.example.domain.LedgerEntryType
import com.example.domain.MoneyReceivedSource
import com.example.domain.RecurringCadence
import com.example.domain.RecurringRuleType
import com.example.domain.SplitMode
import com.example.domain.YearMonthKey

class BackupValidationException(message: String) : Exception(message)

data class BackupImportSummary(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val categoryCount: Int,
    val peopleCount: Int,
    val transactionCount: Int,
    val activeTransactionCount: Int,
    val splitCount: Int,
    val ledgerEntryCount: Int,
    val budgetCount: Int,
    val moneyReceivedCount: Int,
    val recurringRuleCount: Int,
    val earliestActivityMillis: Long?,
    val latestActivityMillis: Long?,
    val accountCount: Int = 0,
    val transferCount: Int = 0,
    val savingsGoalCount: Int = 0
)

/**
 * Pure-Kotlin semantic validator for decrypted BackupPayload objects.
 * Verifies schema version, ID uniqueness, foreign-key references, valid enums,
 * and positive/non-negative integer-paise monetary invariants before any DB mutation.
 */
object BackupValidator {

    fun validateAndSummarize(payload: BackupPayload): BackupImportSummary {
        if (payload.schemaVersion !in 1..4) {
            throw BackupValidationException("Unsupported backup schema version ${payload.schemaVersion}.")
        }

        // 1. Categories
        val categoryIds = mutableSetOf<Long>()
        val categoryNamesLower = mutableSetOf<String>()
        payload.categories.forEach { cat ->
            if (!categoryIds.add(cat.id)) {
                throw BackupValidationException("Duplicate category ID (${cat.id}) in backup.")
            }
            val normalizedName = cat.name.trim().lowercase()
            if (normalizedName.isEmpty()) {
                throw BackupValidationException("Category ID ${cat.id} has an empty name.")
            }
            if (!categoryNamesLower.add(normalizedName)) {
                throw BackupValidationException("Duplicate category name \"${cat.name.trim()}\" in backup.")
            }
        }

        // 2. People
        val peopleIds = mutableSetOf<Long>()
        payload.people.forEach { person ->
            if (!peopleIds.add(person.id)) {
                throw BackupValidationException("Duplicate person ID (${person.id}) in backup.")
            }
            if (person.name.trim().isEmpty()) {
                throw BackupValidationException("Person ID ${person.id} has an empty name.")
            }
        }

        // 3. Transactions
        val txIds = mutableSetOf<Long>()
        payload.transactions.forEach { tx ->
            if (!txIds.add(tx.id)) {
                throw BackupValidationException("Duplicate transaction ID (${tx.id}) in backup.")
            }
            if (tx.categoryId !in categoryIds) {
                throw BackupValidationException("Expense ${tx.id} references missing category ${tx.categoryId}.")
            }
            if (tx.paidByPersonId != null && tx.paidByPersonId !in peopleIds) {
                throw BackupValidationException("Expense ${tx.id} references missing payer ${tx.paidByPersonId}.")
            }
            if (tx.totalAmountPaise <= 0L) {
                throw BackupValidationException("Expense ${tx.id} has a non-positive total amount.")
            }
            if (tx.mySharePaise < 0L || tx.mySharePaise > tx.totalAmountPaise) {
                throw BackupValidationException("Expense ${tx.id} has an invalid personal share amount.")
            }
        }

        // 4. Splits
        val splitIds = mutableSetOf<Long>()
        val validSplitModes = SplitMode.entries.map { it.name }.toSet()
        payload.splits.forEach { split ->
            if (!splitIds.add(split.id)) {
                throw BackupValidationException("Duplicate split ID (${split.id}) in backup.")
            }
            if (split.transactionId !in txIds) {
                throw BackupValidationException("Split ${split.id} references missing expense ${split.transactionId}.")
            }
            if (split.personId != null && split.personId !in peopleIds) {
                throw BackupValidationException("Split ${split.id} references missing person ${split.personId}.")
            }
            if (split.sharePaise < 0L) {
                throw BackupValidationException("Split ${split.id} has a negative share amount.")
            }
            if (split.splitMode !in validSplitModes) {
                throw BackupValidationException("Split ${split.id} has unknown split mode \"${split.splitMode}\".")
            }
        }

        // 5. Ledger Entries
        val ledgerIds = mutableSetOf<Long>()
        val validLedgerTypes = LedgerEntryType.entries.map { it.name }.toSet()
        payload.ledgerEntries.forEach { entry ->
            if (!ledgerIds.add(entry.id)) {
                throw BackupValidationException("Duplicate ledger entry ID (${entry.id}) in backup.")
            }
            if (entry.personId !in peopleIds) {
                throw BackupValidationException("Ledger entry ${entry.id} references missing person ${entry.personId}.")
            }
            if (entry.sourceTransactionId != null && entry.sourceTransactionId !in txIds) {
                throw BackupValidationException("Ledger entry ${entry.id} references missing expense ${entry.sourceTransactionId}.")
            }
            if (entry.entryType !in validLedgerTypes) {
                throw BackupValidationException("Ledger entry ${entry.id} has unknown type \"${entry.entryType}\".")
            }
        }

        // 6. Budgets
        val budgetIds = mutableSetOf<Long>()
        val budgetKeys = mutableSetOf<Pair<String, Long?>>()
        payload.budgets.forEach { budget ->
            if (!budgetIds.add(budget.id)) {
                throw BackupValidationException("Duplicate budget ID (${budget.id}) in backup.")
            }
            val parsedYm = runCatching { YearMonthKey.parse(budget.yearMonth) }.getOrNull()
                ?: throw BackupValidationException("Budget ${budget.id} has invalid month \"${budget.yearMonth}\".")
            if (budget.categoryId != null && budget.categoryId !in categoryIds) {
                throw BackupValidationException("Budget ${budget.id} references missing category ${budget.categoryId}.")
            }
            if (budget.limitPaise <= 0L) {
                throw BackupValidationException("Budget ${budget.id} has a non-positive limit.")
            }
            val uniqueKey = parsedYm.toStorageString() to budget.categoryId
            if (!budgetKeys.add(uniqueKey)) {
                throw BackupValidationException("Duplicate budget entry for ${budget.yearMonth} in backup.")
            }
        }

        // 7. Money Received
        val inflowIds = mutableSetOf<Long>()
        val validSources = MoneyReceivedSource.entries.map { it.name }.toSet()
        payload.moneyReceived.forEach { entry ->
            if (!inflowIds.add(entry.id)) {
                throw BackupValidationException("Duplicate money-received ID (${entry.id}) in backup.")
            }
            if (entry.amountPaise <= 0L) {
                throw BackupValidationException("Money-received entry ${entry.id} has a non-positive amount.")
            }
            if (entry.source !in validSources) {
                throw BackupValidationException("Money-received entry ${entry.id} has unknown source \"${entry.source}\".")
            }
        }

        // 8. Recurring Rules
        val ruleIds = mutableSetOf<Long>()
        val validRuleTypes = RecurringRuleType.entries.map { it.name }.toSet()
        val validCadences = RecurringCadence.entries.map { it.name }.toSet()
        payload.recurringRules.forEach { rule ->
            if (!ruleIds.add(rule.id)) {
                throw BackupValidationException("Duplicate recurring rule ID (${rule.id}) in backup.")
            }
            if (rule.title.trim().isEmpty()) {
                throw BackupValidationException("Recurring rule ${rule.id} has an empty title.")
            }
            if (rule.amountPaise <= 0L) {
                throw BackupValidationException("Recurring rule ${rule.id} has a non-positive amount.")
            }
            if (rule.ruleType !in validRuleTypes) {
                throw BackupValidationException("Recurring rule ${rule.id} has unknown type \"${rule.ruleType}\".")
            }
            if (rule.cadence !in validCadences) {
                throw BackupValidationException("Recurring rule ${rule.id} has unknown cadence \"${rule.cadence}\".")
            }
            if (rule.ruleType == RecurringRuleType.EXPENSE.name && rule.categoryId != null && rule.categoryId !in categoryIds) {
                throw BackupValidationException("Recurring rule ${rule.id} references missing category ${rule.categoryId}.")
            }
        }

        // 9. Accounts / Wallets (v3+, optional for v1/v2)
        val accountIds = mutableSetOf<Long>()
        val accountNamesLower = mutableSetOf<String>()
        payload.accounts.forEach { acc ->
            if (!accountIds.add(acc.id)) {
                throw BackupValidationException("Duplicate wallet ID (${acc.id}) in backup.")
            }
            val clean = acc.name.trim().lowercase()
            if (clean.isEmpty()) {
                throw BackupValidationException("Wallet ID ${acc.id} has an empty name.")
            }
            if (!accountNamesLower.add(clean)) {
                throw BackupValidationException("Duplicate wallet name \"${acc.name.trim()}\" in backup.")
            }
        }
        if (accountIds.isNotEmpty()) {
            payload.ledgerEntries.forEach { entry ->
                if (entry.accountId != null && entry.accountId !in accountIds) {
                    throw BackupValidationException("Ledger entry ${entry.id} references missing wallet ${entry.accountId}.")
                }
            }
        }

        // 10. Account Transfers (v3+, optional for v1/v2)
        val transferIds = mutableSetOf<Long>()
        payload.accountTransfers.forEach { tr ->
            if (!transferIds.add(tr.id)) {
                throw BackupValidationException("Duplicate transfer ID (${tr.id}) in backup.")
            }
            if (tr.fromAccountId !in accountIds || tr.toAccountId !in accountIds) {
                throw BackupValidationException("Transfer ${tr.id} references a missing wallet.")
            }
            if (tr.fromAccountId == tr.toAccountId) {
                throw BackupValidationException("Transfer ${tr.id} cannot target the same wallet.")
            }
            if (tr.amountPaise <= 0L) {
                throw BackupValidationException("Transfer ${tr.id} has a non-positive amount.")
            }
        }

        // 11. Savings Goals (v3+, optional for v1/v2)
        val goalIds = mutableSetOf<Long>()
        payload.savingsGoals.forEach { goal ->
            if (!goalIds.add(goal.id)) {
                throw BackupValidationException("Duplicate savings goal ID (${goal.id}) in backup.")
            }
            if (goal.title.trim().isEmpty()) {
                throw BackupValidationException("Savings goal ${goal.id} has an empty title.")
            }
            if (goal.targetPaise <= 0L || goal.savedPaise < 0L) {
                throw BackupValidationException("Savings goal ${goal.id} has invalid amounts.")
            }
        }

        val activityTimestamps = buildList {
            payload.transactions.filter { !it.isDeleted }.forEach { add(it.timestampMillis) }
            payload.moneyReceived.filter { !it.isDeleted }.forEach { add(it.timestampMillis) }
            payload.ledgerEntries.filter { !it.isDeleted }.forEach { add(it.timestampMillis) }
            payload.accountTransfers.filter { !it.isDeleted }.forEach { add(it.timestampMillis) }
        }

        return BackupImportSummary(
            schemaVersion = payload.schemaVersion,
            exportedAtMillis = payload.exportedAtMillis,
            categoryCount = payload.categories.size,
            peopleCount = payload.people.size,
            transactionCount = payload.transactions.size,
            activeTransactionCount = payload.transactions.count { !it.isDeleted },
            splitCount = payload.splits.size,
            ledgerEntryCount = payload.ledgerEntries.size,
            budgetCount = payload.budgets.size,
            moneyReceivedCount = payload.moneyReceived.size,
            recurringRuleCount = payload.recurringRules.size,
            earliestActivityMillis = activityTimestamps.minOrNull(),
            latestActivityMillis = activityTimestamps.maxOrNull(),
            accountCount = payload.accounts.size,
            transferCount = payload.accountTransfers.size,
            savingsGoalCount = payload.savingsGoals.size
        )
    }
}
