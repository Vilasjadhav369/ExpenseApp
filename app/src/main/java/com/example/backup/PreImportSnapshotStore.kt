package com.example.backup

import android.content.Context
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class PersistedUndoSnapshot(
    val createdAtMillis: Long,
    val schemaVersion: Int = 4,
    val categories: List<CategoryEntity> = emptyList(),
    val people: List<PersonEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val splits: List<SplitEntity> = emptyList(),
    val ledgerEntries: List<LedgerEntryEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val moneyReceived: List<MoneyReceivedEntity> = emptyList(),
    val recurringRules: List<RecurringRuleEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val accountTransfers: List<AccountTransferEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList()
)

data class StoredUndoSnapshot(
    val createdAtMillis: Long,
    val snapshot: DatabaseSnapshot
)

/**
 * Persists a pre-import safety snapshot in app-private storage with a 7-day TTL
 * so users can undo a backup restore even after closing or restarting the app.
 */
class PreImportSnapshotStore(
    private val directory: File,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS
) {
    constructor(context: Context, ttlMillis: Long = DEFAULT_TTL_MILLIS) : this(
        directory = context.applicationContext.filesDir,
        ttlMillis = ttlMillis
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val targetFile: File
        get() = File(directory, FILE_NAME)

    private val tempFile: File
        get() = File(directory, "$FILE_NAME.tmp")

    fun save(snapshot: DatabaseSnapshot, createdAtMillis: Long = System.currentTimeMillis()): Long {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val payload = PersistedUndoSnapshot(
            createdAtMillis = createdAtMillis,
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
        val encoded = json.encodeToString(payload)
        tempFile.writeText(encoded, Charsets.UTF_8)
        if (!tempFile.renameTo(targetFile)) {
            targetFile.writeText(encoded, Charsets.UTF_8)
            runCatching { tempFile.delete() }
        }
        return createdAtMillis
    }

    fun hasValidSnapshot(nowMillis: Long = System.currentTimeMillis()): Boolean =
        load(nowMillis) != null

    fun load(nowMillis: Long = System.currentTimeMillis()): StoredUndoSnapshot? {
        if (!targetFile.exists()) return null
        val decoded = runCatching {
            val raw = targetFile.readText(Charsets.UTF_8)
            json.decodeFromString<PersistedUndoSnapshot>(raw)
        }.getOrNull() ?: run {
            clear()
            return null
        }

        if (nowMillis - decoded.createdAtMillis > ttlMillis || decoded.createdAtMillis > nowMillis + FUTURE_SKEW_MILLIS) {
            clear()
            return null
        }

        return StoredUndoSnapshot(
            createdAtMillis = decoded.createdAtMillis,
            snapshot = DatabaseSnapshot(
                categories = decoded.categories,
                people = decoded.people,
                transactions = decoded.transactions,
                splits = decoded.splits,
                ledgerEntries = decoded.ledgerEntries,
                budgets = decoded.budgets,
                moneyReceived = decoded.moneyReceived,
                recurringRules = decoded.recurringRules,
                accounts = decoded.accounts,
                accountTransfers = decoded.accountTransfers,
                savingsGoals = decoded.savingsGoals
            )
        )
    }

    fun clear() {
        runCatching {
            if (targetFile.exists()) targetFile.delete()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    companion object {
        const val FILE_NAME = "pre_import_undo_snapshot.json"
        const val DEFAULT_TTL_MILLIS = 7L * 24L * 60L * 60L * 1000L
        private const val FUTURE_SKEW_MILLIS = 24L * 60L * 60L * 1000L
    }
}
