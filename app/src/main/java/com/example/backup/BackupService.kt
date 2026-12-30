package com.example.backup

import com.example.data.db.AccountEntity
import com.example.data.db.AccountTransferEntity
import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.PersonEntity
import com.example.data.db.RecurringRuleEntity
import com.example.data.db.SavingsGoalEntity
import com.example.data.db.SplitEntity
import com.example.data.db.TransactionEntity
import com.example.data.repository.DatabaseSnapshot
import com.example.data.repository.LedgerRepository
import com.example.domain.MoneyFormatter
import com.example.domain.MoneyReceivedSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 3,
    val exportedAtMillis: Long,
    val categories: List<CategoryEntity>,
    val people: List<PersonEntity>,
    val transactions: List<TransactionEntity>,
    val splits: List<SplitEntity>,
    val ledgerEntries: List<LedgerEntryEntity>,
    val budgets: List<BudgetEntity>,
    val moneyReceived: List<MoneyReceivedEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val accountTransfers: List<AccountTransferEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList()
)

data class ValidatedBackup(
    val payload: BackupPayload,
    val summary: BackupImportSummary
)

class BackupService(
    private val repository: LedgerRepository
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportEncryptedJson(password: String): String {
        val snapshot = repository.exportSnapshot()
        val payload = BackupPayload(
            schemaVersion = 3,
            exportedAtMillis = System.currentTimeMillis(),
            categories = snapshot.categories,
            people = snapshot.people,
            transactions = snapshot.transactions,
            splits = snapshot.splits,
            ledgerEntries = snapshot.ledgerEntries,
            budgets = snapshot.budgets,
            moneyReceived = snapshot.moneyReceived,
            recurringRules = snapshot.recurringRules,
            accounts = snapshot.accounts,
            accountTransfers = snapshot.accountTransfers,
            savingsGoals = snapshot.savingsGoals
        )
        val rawJson = json.encodeToString(payload)
        return AesGcmBackupCrypto.encrypt(rawJson, password)
    }

    /**
     * Decrypts and semantically validates a backup without modifying any database table.
     * Used to render the two-step import confirmation summary sheet.
     */
    fun decryptAndValidate(encryptedJson: String, password: String): ValidatedBackup {
        val rawJson = AesGcmBackupCrypto.decrypt(encryptedJson, password)
        val payload = try {
            json.decodeFromString<BackupPayload>(rawJson)
        } catch (e: Exception) {
            throw BackupDecryptionException("Backup payload is malformed.", e)
        }
        val summary = BackupValidator.validateAndSummarize(payload)
        return ValidatedBackup(payload = payload, summary = summary)
    }

    /**
     * Captures a pre-import safety snapshot of existing data before atomically applying
     * a validated backup payload. Returns the pre-import snapshot for instant Undo/Rollback.
     */
    suspend fun applyValidatedBackupWithSnapshot(payload: BackupPayload): DatabaseSnapshot {
        BackupValidator.validateAndSummarize(payload)
        val previousSnapshot = repository.exportSnapshot()
        try {
            repository.replaceAllData(payload.toSnapshot())
        } catch (e: Exception) {
            // Best-effort safety restore if database replacement failed unexpectedly
            runCatching { repository.replaceAllData(previousSnapshot) }
            throw e
        }
        return previousSnapshot
    }

    suspend fun restoreSnapshot(snapshot: DatabaseSnapshot) {
        repository.replaceAllData(snapshot)
    }

    suspend fun importEncryptedJson(encryptedJson: String, password: String): BackupPayload {
        val validated = decryptAndValidate(encryptedJson, password)
        applyValidatedBackupWithSnapshot(validated.payload)
        return validated.payload
    }

    suspend fun exportTransactionsCsv(): String {
        val snapshot = repository.exportSnapshot()
        val categoryMap = snapshot.categories.associateBy { it.id }
        val peopleMap = snapshot.people.associateBy { it.id }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)

        val sb = StringBuilder()
        sb.appendLine("Date,Category,Note,Payment Method,Total (INR),My Share (INR),Shared,Paid By")

        snapshot.transactions
            .filter { !it.isDeleted }
            .sortedByDescending { it.timestampMillis }
            .forEach { tx ->
                val date = dateFormat.format(Date(tx.timestampMillis))
                val category = categoryMap[tx.categoryId]?.name ?: "Other"
                val paidBy = tx.paidByPersonId?.let { peopleMap[it]?.name ?: "Someone" } ?: "Me"
                val totalRupees = MoneyFormatter.paiseToEditableString(tx.totalAmountPaise)
                val myShareRupees = MoneyFormatter.paiseToEditableString(tx.mySharePaise)

                val row = listOf(
                    date,
                    category,
                    tx.note,
                    tx.paymentMethod,
                    totalRupees,
                    myShareRupees,
                    if (tx.isShared) "Yes" else "No",
                    paidBy
                ).joinToString(",") { escapeCsvField(it) }
                sb.appendLine(row)
            }
        return sb.toString()
    }

    suspend fun exportMoneyReceivedCsv(): String {
        val snapshot = repository.exportSnapshot()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)

        val sb = StringBuilder()
        sb.appendLine("Date,Source,Note,Payment Method,Amount Received (INR)")

        snapshot.moneyReceived
            .filter { !it.isDeleted }
            .sortedByDescending { it.timestampMillis }
            .forEach { entry ->
                val date = dateFormat.format(Date(entry.timestampMillis))
                val source = MoneyReceivedSource.fromStorage(entry.source).displayLabel
                val amountRupees = MoneyFormatter.paiseToEditableString(entry.amountPaise)

                val row = listOf(
                    date,
                    source,
                    entry.note,
                    entry.paymentMethod,
                    amountRupees
                ).joinToString(",") { escapeCsvField(it) }
                sb.appendLine(row)
            }
        return sb.toString()
    }

    private fun BackupPayload.toSnapshot(): DatabaseSnapshot = DatabaseSnapshot(
        categories = categories,
        people = people,
        transactions = transactions,
        splits = splits,
        ledgerEntries = ledgerEntries,
        budgets = budgets,
        moneyReceived = moneyReceived,
        recurringRules = recurringRules,
        accounts = accounts,
        accountTransfers = accountTransfers,
        savingsGoals = savingsGoals
    )

    companion object {
        /**
         * Neutralizes spreadsheet formula injection (leading =, +, -, @, tab, CR)
         * and properly escapes RFC 4180 CSV quotes/commas/newlines.
         */
        fun escapeCsvField(value: String): String {
            val firstChar = value.firstOrNull()
            val neutralized = if (firstChar != null && firstChar in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$value"
            } else {
                value
            }
            val needsQuotes = neutralized.contains(',') ||
                neutralized.contains('"') ||
                neutralized.contains('\n') ||
                neutralized.contains('\r')
            return if (needsQuotes) {
                "\"${neutralized.replace("\"", "\"\"")}\""
            } else {
                neutralized
            }
        }
    }
}
