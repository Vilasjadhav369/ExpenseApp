package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE isArchived = 0 ORDER BY lastUsedAt DESC, sortOrder ASC, name ASC")
    fun observeActiveCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllSync(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET lastUsedAt = :usedAt WHERE id = :categoryId")
    suspend fun touchLastUsed(categoryId: Long, usedAt: Long)

    @Query("UPDATE categories SET isArchived = :archived WHERE id = :categoryId")
    suspend fun setArchived(categoryId: Long, archived: Boolean)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActiveAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY sortOrder ASC, id ASC")
    fun observeAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllSync(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(accounts: List<AccountEntity>)

    @Update
    suspend fun update(account: AccountEntity)

    @Query("UPDATE accounts SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface AccountTransferDao {
    @Query("SELECT * FROM account_transfers WHERE isDeleted = 0 ORDER BY timestampMillis DESC, id DESC")
    fun observeActiveTransfers(): Flow<List<AccountTransferEntity>>

    @Query("SELECT * FROM account_transfers ORDER BY id ASC")
    suspend fun getAllSync(): List<AccountTransferEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transfer: AccountTransferEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transfers: List<AccountTransferEntity>)

    @Query("UPDATE account_transfers SET isDeleted = 1, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE account_transfers SET isDeleted = 0, updatedAt = :restoredAt WHERE id = :id")
    suspend fun restore(id: Long, restoredAt: Long)

    @Query("DELETE FROM account_transfers")
    suspend fun deleteAll()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY isCompleted ASC, createdAt DESC, id DESC")
    fun observeAllGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY id ASC")
    suspend fun getAllSync(): List<SavingsGoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(goal: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(goals: List<SavingsGoalEntity>)

    @Update
    suspend fun update(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface PersonDao {
    @Query(
        """
        SELECT p.id, p.name, p.phoneNote, p.avatarColorArgb, p.isArchived, p.createdAt,
               COALESCE(SUM(CASE WHEN l.isDeleted = 0 THEN l.amountPaise ELSE 0 END), 0) AS balancePaise,
               MIN(CASE WHEN l.isDeleted = 0 AND l.dueDateMillis IS NOT NULL THEN l.dueDateMillis ELSE NULL END) AS nextDueDateMillis
        FROM people p
        LEFT JOIN ledger_entries l ON l.personId = p.id
        WHERE p.isArchived = 0
        GROUP BY p.id
        ORDER BY ABS(balancePaise) DESC, p.name ASC
        """
    )
    fun observeActivePeopleWithBalances(): Flow<List<PersonWithBalance>>

    @Query("SELECT * FROM people WHERE id = :personId LIMIT 1")
    fun observePersonById(personId: Long): Flow<PersonEntity?>

    @Query("SELECT * FROM people WHERE id = :personId LIMIT 1")
    suspend fun getById(personId: Long): PersonEntity?

    @Query("SELECT * FROM people ORDER BY id ASC")
    suspend fun getAllSync(): List<PersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(person: PersonEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(people: List<PersonEntity>)

    @Update
    suspend fun update(person: PersonEntity)

    @Query("UPDATE people SET isArchived = :archived WHERE id = :personId")
    suspend fun setArchived(personId: Long, archived: Boolean)

    @Query("DELETE FROM people")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT t.id, t.totalAmountPaise, t.mySharePaise, t.categoryId,
               c.name AS categoryName, c.iconKey AS categoryIconKey, c.colorArgb AS categoryColorArgb,
               t.timestampMillis, t.note, t.paymentMethod, t.isShared,
               t.paidByPersonId, p.name AS paidByPersonName, t.isDeleted, t.accountId
        FROM transactions t
        INNER JOIN categories c ON c.id = t.categoryId
        LEFT JOIN people p ON p.id = t.paidByPersonId
        WHERE t.isDeleted = 0
        ORDER BY t.timestampMillis DESC, t.id DESC
        """
    )
    fun observeActiveTransactionsWithCategory(): Flow<List<TransactionWithCategory>>

    @Query("SELECT * FROM transactions WHERE isDeleted = 0 ORDER BY timestampMillis DESC, id DESC")
    fun observeActiveTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions ORDER BY id ASC")
    suspend fun getAllSync(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET isDeleted = 1, deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE transactions SET isDeleted = 0, deletedAt = NULL, updatedAt = :restoredAt WHERE id = :id")
    suspend fun restore(id: Long, restoredAt: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface SplitDao {
    @Query("SELECT * FROM splits WHERE transactionId = :transactionId ORDER BY id ASC")
    suspend fun getSplitsForTransaction(transactionId: Long): List<SplitEntity>

    @Query("SELECT * FROM splits ORDER BY id ASC")
    suspend fun getAllSync(): List<SplitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(splits: List<SplitEntity>)

    @Query("DELETE FROM splits WHERE transactionId = :transactionId")
    suspend fun deleteForTransaction(transactionId: Long)

    @Query("DELETE FROM splits")
    suspend fun deleteAll()
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger_entries WHERE personId = :personId AND isDeleted = 0 ORDER BY timestampMillis DESC, id DESC")
    fun observeActiveEntriesForPerson(personId: Long): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries WHERE isDeleted = 0 ORDER BY timestampMillis DESC, id DESC")
    fun observeAllActiveEntries(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM ledger_entries WHERE personId = :personId AND isDeleted = 0")
    suspend fun getPersonBalanceSync(personId: Long): Long

    @Query("SELECT * FROM ledger_entries WHERE sourceTransactionId = :transactionId")
    suspend fun getBySourceTransactionSync(transactionId: Long): List<LedgerEntryEntity>

    @Query("SELECT * FROM ledger_entries ORDER BY id ASC")
    suspend fun getAllSync(): List<LedgerEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LedgerEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Query("UPDATE ledger_entries SET isDeleted = 1 WHERE id = :id")
    suspend fun softDeleteById(id: Long)

    @Query("UPDATE ledger_entries SET isDeleted = 0 WHERE id = :id")
    suspend fun restoreById(id: Long)

    @Query("UPDATE ledger_entries SET isDeleted = 1 WHERE sourceTransactionId = :transactionId")
    suspend fun softDeleteBySourceTransaction(transactionId: Long)

    @Query("UPDATE ledger_entries SET isDeleted = 0 WHERE sourceTransactionId = :transactionId")
    suspend fun restoreBySourceTransaction(transactionId: Long)

    @Query("DELETE FROM ledger_entries WHERE sourceTransactionId = :transactionId")
    suspend fun hardDeleteBySourceTransaction(transactionId: Long)

    @Query("UPDATE ledger_entries SET accountId = :accountId WHERE id = :id")
    suspend fun assignAccount(id: Long, accountId: Long?)

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth")
    fun observeBudgetsForMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC")
    fun observeAllBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    suspend fun getAllSync(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE yearMonth = :yearMonth AND categoryId IS NULL")
    suspend fun deleteOverallBudget(yearMonth: String)

    @Query("DELETE FROM budgets WHERE yearMonth = :yearMonth AND categoryId = :categoryId")
    suspend fun deleteCategoryBudget(yearMonth: String, categoryId: Long)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface MoneyReceivedDao {
    @Query("SELECT * FROM money_received WHERE isDeleted = 0 ORDER BY timestampMillis DESC, id DESC")
    fun observeActiveMoneyReceived(): Flow<List<MoneyReceivedEntity>>

    @Query("SELECT * FROM money_received WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MoneyReceivedEntity?

    @Query("SELECT * FROM money_received ORDER BY id ASC")
    suspend fun getAllSync(): List<MoneyReceivedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MoneyReceivedEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<MoneyReceivedEntity>)

    @Update
    suspend fun update(entry: MoneyReceivedEntity)

    @Query("UPDATE money_received SET isDeleted = 1, deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE money_received SET isDeleted = 0, deletedAt = NULL, updatedAt = :restoredAt WHERE id = :id")
    suspend fun restore(id: Long, restoredAt: Long)

    @Query("DELETE FROM money_received")
    suspend fun deleteAll()
}

@Dao
interface RecurringRuleDao {
    @Query("SELECT * FROM recurring_rules ORDER BY isActive DESC, nextDueMillis ASC, id ASC")
    fun observeAllRules(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1 ORDER BY nextDueMillis ASC, id ASC")
    fun observeActiveRules(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1 AND nextDueMillis < :endOfTodayExclusiveMillis ORDER BY nextDueMillis ASC, id ASC")
    suspend fun getDueActiveRulesSync(endOfTodayExclusiveMillis: Long): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules ORDER BY id ASC")
    suspend fun getAllSync(): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: RecurringRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<RecurringRuleEntity>)

    @Update
    suspend fun update(rule: RecurringRuleEntity)

    @Query("UPDATE recurring_rules SET isActive = :isActive WHERE id = :id")
    suspend fun setActive(id: Long, isActive: Boolean)

    @Query("UPDATE recurring_rules SET nextDueMillis = :nextDueMillis, lastTriggeredMillis = :lastTriggeredMillis WHERE id = :id")
    suspend fun updateScheduleAfterTrigger(id: Long, nextDueMillis: Long, lastTriggeredMillis: Long?)

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAll()
}
