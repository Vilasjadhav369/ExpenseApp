package com.example.backup

import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.PersonEntity
import com.example.data.db.RecurringRuleEntity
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
    val schemaVersion: Int = 2,
    val exportedAtMillis: Long,
    val categories: List<CategoryEntity>,
    val people: List<PersonEntity>,
    val transactions: List<TransactionEntity>,
    val splits: List<SplitEntity>,
    val ledgerEntries: List<LedgerEntryEntity>,
    val budgets: List<BudgetEntity>,
    val moneyReceived: List<MoneyReceivedEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList()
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
            schemaVersion = 2,
            exportedAtMillis = System.currentTimeMillis(),
            categories = snapshot.categories,
            people = snapshot.people,
            transactions = snapshot.transactions,
            splits = snapshot.splits,
            ledgerEntries = snapshot.ledgerEntries,
            budgets = snapshot.budgets,
            moneyReceived = snapshot.moneyReceived,
            recurringRules = snapshot.recurringRules
        )
        val rawJson = json.encodeToString(payload)
        return AesGcmBackupCrypto.encrypt(rawJson, password)
    }

    suspend fun importEncryptedJson(encryptedJson: String, password: String): BackupPayload {
        val rawJson = AesGcmBackupCrypto.decrypt(encryptedJson, password)
        val payload = try {
            json.decodeFromString<BackupPayload>(rawJson)
        } catch (e: Exception) {
            throw BackupDecryptionException("Backup payload is malformed.", e)
        }

        if (payload.schemaVersion !in 1..2) {
            throw BackupDecryptionException("Unsupported backup schema version ${payload.schemaVersion}.")
        }

        repository.replaceAllData(
            DatabaseSnapshot(
                categories = payload.categories,
                people = payload.people,
                transactions = payload.transactions,
                splits = payload.splits,
                ledgerEntries = payload.ledgerEntries,
                budgets = payload.budgets,
                moneyReceived = payload.moneyReceived,
                recurringRules = payload.recurringRules
            )
        )
        return payload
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

    private fun escapeCsvField(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
