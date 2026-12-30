package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTransferEntity
import com.example.data.db.AccountTypes
import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.PersonEntity
import com.example.data.db.PersonWithBalance
import com.example.data.db.RecurringRuleEntity
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.db.SavingsGoalEntity
import com.example.data.db.SplitEntity
import com.example.data.db.TransactionEntity
import com.example.data.db.TransactionWithCategory
import com.example.domain.LedgerEntryType
import com.example.domain.LedgerService
import com.example.domain.MoneyReceivedSource
import com.example.domain.RecurringCadence
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import com.example.domain.SplitCalculator
import com.example.domain.SplitMode
import com.example.domain.SplitParticipantInput
import com.example.domain.YearMonthKey
import kotlinx.coroutines.flow.Flow

data class DatabaseSnapshot(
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

data class DataHealthStats(
    val categoryCount: Int = 0,
    val accountCount: Int = 0,
    val transferCount: Int = 0,
    val transactionCount: Int = 0,
    val moneyReceivedCount: Int = 0,
    val peopleCount: Int = 0,
    val ledgerEntryCount: Int = 0,
    val budgetCount: Int = 0,
    val recurringRuleCount: Int = 0,
    val savingsGoalCount: Int = 0
)

data class EditableExpenseData(
    val transaction: TransactionEntity,
    val splits: List<SplitEntity>
)

class LedgerRepository(
    private val db: RupeeLedgerDatabase
) {
    private val categoryDao = db.categoryDao()
    private val accountDao = db.accountDao()
    private val accountTransferDao = db.accountTransferDao()
    private val savingsGoalDao = db.savingsGoalDao()
    private val personDao = db.personDao()
    private val transactionDao = db.transactionDao()
    private val splitDao = db.splitDao()
    private val ledgerDao = db.ledgerDao()
    private val budgetDao = db.budgetDao()
    private val moneyReceivedDao = db.moneyReceivedDao()
    private val recurringRuleDao = db.recurringRuleDao()

    @Volatile
    var onDataCommitted: (() -> Unit)? = null

    private fun notifyDataCommitted() {
        onDataCommitted?.invoke()
    }

    fun observeAllActiveLedgerEntries(): Flow<List<LedgerEntryEntity>> =
        ledgerDao.observeAllActiveEntries()

    fun observeActiveCategories(): Flow<List<CategoryEntity>> = categoryDao.observeActiveCategories()
    fun observeAllCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
    fun observeActiveAccounts(): Flow<List<AccountEntity>> = accountDao.observeActiveAccounts()
    fun observeAllAccounts(): Flow<List<AccountEntity>> = accountDao.observeAllAccounts()
    fun observeActiveTransfers(): Flow<List<AccountTransferEntity>> = accountTransferDao.observeActiveTransfers()
    fun observeAllGoals(): Flow<List<SavingsGoalEntity>> = savingsGoalDao.observeAllGoals()
    fun observeActivePeopleWithBalances(): Flow<List<PersonWithBalance>> = personDao.observeActivePeopleWithBalances()
    fun observePerson(personId: Long): Flow<PersonEntity?> = personDao.observePersonById(personId)
    fun observeActiveTransactionsWithCategory(): Flow<List<TransactionWithCategory>> =
        transactionDao.observeActiveTransactionsWithCategory()
    fun observeActiveTransactions(): Flow<List<TransactionEntity>> = transactionDao.observeActiveTransactions()
    fun observePersonLedgerEntries(personId: Long): Flow<List<LedgerEntryEntity>> =
        ledgerDao.observeActiveEntriesForPerson(personId)
    fun observeAllBudgets(): Flow<List<BudgetEntity>> = budgetDao.observeAllBudgets()
    fun observeActiveMoneyReceived(): Flow<List<MoneyReceivedEntity>> =
        moneyReceivedDao.observeActiveMoneyReceived()
    fun observeAllRecurringRules(): Flow<List<RecurringRuleEntity>> =
        recurringRuleDao.observeAllRules()
    fun observeActiveRecurringRules(): Flow<List<RecurringRuleEntity>> =
        recurringRuleDao.observeActiveRules()

    suspend fun ensureSeeded() {
        db.ensureDefaultCategoriesSeeded()
    }

    // --- Accounts / Wallets & Internal Transfers ---

    suspend fun addAccount(
        name: String,
        type: String,
        openingBalancePaise: Long,
        iconKey: String = AccountTypes.defaultIconKey(type),
        colorArgb: Long = AccountTypes.defaultColorArgb(type)
    ): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Wallet name cannot be empty." }
        val id = accountDao.insert(
            AccountEntity(
                name = cleanName,
                type = type,
                openingBalancePaise = openingBalancePaise,
                iconKey = iconKey,
                colorArgb = colorArgb,
                isDefault = false,
                isArchived = false,
                sortOrder = 50
            )
        )
        notifyDataCommitted()
        return id
    }

    suspend fun updateAccount(account: AccountEntity) {
        val cleanName = account.name.trim()
        require(cleanName.isNotEmpty()) { "Wallet name cannot be empty." }
        accountDao.update(account.copy(name = cleanName))
        notifyDataCommitted()
    }

    suspend fun archiveAccount(accountId: Long, archived: Boolean) {
        accountDao.setArchived(accountId, archived)
        notifyDataCommitted()
    }

    suspend fun saveTransfer(
        fromAccountId: Long,
        toAccountId: Long,
        amountPaise: Long,
        note: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): Long {
        require(fromAccountId != toAccountId) { "Choose two different wallets for a transfer." }
        require(amountPaise > 0L) { "Transfer amount must be greater than zero." }
        val id = db.withTransaction {
            val from = accountDao.getById(fromAccountId)
            val to = accountDao.getById(toAccountId)
            require(from != null && to != null) { "Selected wallet no longer exists." }
            accountTransferDao.insert(
                AccountTransferEntity(
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amountPaise = amountPaise,
                    timestampMillis = timestampMillis,
                    note = note.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        notifyDataCommitted()
        return id
    }

    suspend fun softDeleteTransfer(transferId: Long) {
        accountTransferDao.softDelete(transferId, System.currentTimeMillis())
        notifyDataCommitted()
    }

    suspend fun restoreTransfer(transferId: Long) {
        accountTransferDao.restore(transferId, System.currentTimeMillis())
        notifyDataCommitted()
    }

    // --- Savings Goals ---

    suspend fun saveSavingsGoal(
        existingId: Long? = null,
        title: String,
        targetPaise: Long,
        savedPaise: Long = 0L,
        targetMonthKey: String? = null,
        colorArgb: Long = 0xFF0A7B52L
    ): Long {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Goal title cannot be empty." }
        require(targetPaise > 0L) { "Target amount must be greater than zero." }
        val safeSaved = savedPaise.coerceAtLeast(0L)
        val completed = safeSaved >= targetPaise
        val entity = SavingsGoalEntity(
            id = existingId?.takeIf { it > 0L } ?: 0L,
            title = cleanTitle,
            targetPaise = targetPaise,
            savedPaise = safeSaved,
            targetMonthKey = targetMonthKey?.takeIf { it.isNotBlank() },
            colorArgb = colorArgb,
            isCompleted = completed
        )
        val id = if (entity.id > 0L) {
            savingsGoalDao.update(entity)
            entity.id
        } else {
            savingsGoalDao.insert(entity)
        }
        notifyDataCommitted()
        return id
    }

    suspend fun contributeSavingsGoal(goalId: Long, deltaPaise: Long) {
        db.withTransaction {
            val goal = savingsGoalDao.getAllSync().firstOrNull { it.id == goalId } ?: return@withTransaction
            val nextSaved = (goal.savedPaise + deltaPaise).coerceAtLeast(0L)
            savingsGoalDao.update(
                goal.copy(
                    savedPaise = nextSaved,
                    isCompleted = nextSaved >= goal.targetPaise
                )
            )
        }
        notifyDataCommitted()
    }

    suspend fun deleteSavingsGoal(goalId: Long) {
        savingsGoalDao.deleteById(goalId)
        notifyDataCommitted()
    }

    suspend fun getDataHealthStats(): DataHealthStats = db.withTransaction {
        DataHealthStats(
            categoryCount = categoryDao.getAllSync().size,
            accountCount = accountDao.getAllSync().size,
            transferCount = accountTransferDao.getAllSync().count { !it.isDeleted },
            transactionCount = transactionDao.getAllSync().count { !it.isDeleted },
            moneyReceivedCount = moneyReceivedDao.getAllSync().count { !it.isDeleted },
            peopleCount = personDao.getAllSync().size,
            ledgerEntryCount = ledgerDao.getAllSync().count { !it.isDeleted },
            budgetCount = budgetDao.getAllSync().size,
            recurringRuleCount = recurringRuleDao.getAllSync().size,
            savingsGoalCount = savingsGoalDao.getAllSync().size
        )
    }

    // --- Categories ---

    suspend fun addCategory(name: String, iconKey: String, colorArgb: Long): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Category name cannot be empty." }
        return categoryDao.insert(
            CategoryEntity(
                name = cleanName,
                iconKey = iconKey,
                colorArgb = colorArgb,
                isDefault = false,
                isArchived = false,
                lastUsedAt = System.currentTimeMillis(),
                sortOrder = 100
            )
        )
    }

    suspend fun updateCategory(category: CategoryEntity) {
        val cleanName = category.name.trim()
        require(cleanName.isNotEmpty()) { "Category name cannot be empty." }
        categoryDao.update(category.copy(name = cleanName))
    }

    suspend fun archiveCategory(categoryId: Long, archived: Boolean) {
        categoryDao.setArchived(categoryId, archived)
    }

    // --- People & Personal Ledger ---

    suspend fun addPerson(name: String, phoneNote: String, avatarColorArgb: Long): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Person name cannot be empty." }
        return personDao.insert(
            PersonEntity(
                name = cleanName,
                phoneNote = phoneNote.trim(),
                avatarColorArgb = avatarColorArgb
            )
        )
    }

    suspend fun updatePerson(person: PersonEntity) {
        val cleanName = person.name.trim()
        require(cleanName.isNotEmpty()) { "Person name cannot be empty." }
        personDao.update(person.copy(name = cleanName, phoneNote = person.phoneNote.trim()))
    }

    suspend fun archivePerson(personId: Long) {
        personDao.setArchived(personId, true)
    }

    suspend fun addLentEntry(
        personId: Long,
        amountPaise: Long,
        note: String,
        timestampMillis: Long = System.currentTimeMillis(),
        dueDateMillis: Long? = null,
        accountId: Long? = null
    ): Long {
        val signed = LedgerService.lentSignedAmount(amountPaise)
        val id = ledgerDao.insert(
            LedgerEntryEntity(
                personId = personId,
                amountPaise = signed,
                entryType = LedgerEntryType.LENT.name,
                sourceTransactionId = null,
                timestampMillis = timestampMillis,
                dueDateMillis = dueDateMillis,
                note = note.trim(),
                accountId = accountId
            )
        )
        notifyDataCommitted()
        return id
    }

    suspend fun addBorrowedEntry(
        personId: Long,
        amountPaise: Long,
        note: String,
        timestampMillis: Long = System.currentTimeMillis(),
        dueDateMillis: Long? = null,
        accountId: Long? = null
    ): Long {
        val signed = LedgerService.borrowedSignedAmount(amountPaise)
        val id = ledgerDao.insert(
            LedgerEntryEntity(
                personId = personId,
                amountPaise = signed,
                entryType = LedgerEntryType.BORROWED.name,
                sourceTransactionId = null,
                timestampMillis = timestampMillis,
                dueDateMillis = dueDateMillis,
                note = note.trim(),
                accountId = accountId
            )
        )
        notifyDataCommitted()
        return id
    }

    suspend fun settleUp(
        personId: Long,
        settleAmountPaise: Long,
        note: String,
        timestampMillis: Long = System.currentTimeMillis(),
        accountId: Long? = null
    ): Long {
        val id = db.withTransaction {
            val currentBalance = ledgerDao.getPersonBalanceSync(personId)
            val signedDelta = LedgerService.settlementSignedAmount(
                currentBalancePaise = currentBalance,
                settleAmountPaise = settleAmountPaise
            )
            ledgerDao.insert(
                LedgerEntryEntity(
                    personId = personId,
                    amountPaise = signedDelta,
                    entryType = LedgerEntryType.SETTLEMENT.name,
                    sourceTransactionId = null,
                    timestampMillis = timestampMillis,
                    note = note.trim().ifEmpty { "Settlement" },
                    accountId = accountId
                )
            )
        }
        notifyDataCommitted()
        return id
    }

    suspend fun assignLedgerEntryAccount(entryId: Long, accountId: Long?) {
        ledgerDao.assignAccount(entryId, accountId)
        notifyDataCommitted()
    }

    suspend fun softDeleteLedgerEntry(entryId: Long) {
        ledgerDao.softDeleteById(entryId)
        notifyDataCommitted()
    }

    suspend fun restoreLedgerEntry(entryId: Long) {
        ledgerDao.restoreById(entryId)
        notifyDataCommitted()
    }

    suspend fun getPersonBalanceSync(personId: Long): Long = ledgerDao.getPersonBalanceSync(personId)

    // --- Personal & Shared Expenses (Atomic Room @Transaction) ---

    suspend fun getEditableExpense(transactionId: Long): EditableExpenseData? {
        val tx = transactionDao.getById(transactionId) ?: return null
        val splits = splitDao.getSplitsForTransaction(transactionId)
        return EditableExpenseData(tx, splits)
    }

    suspend fun savePersonalExpense(
        existingId: Long? = null,
        amountPaise: Long,
        categoryId: Long,
        timestampMillis: Long,
        note: String,
        paymentMethod: String,
        advanceRecurringRuleId: Long? = null,
        accountId: Long? = null
    ): Long {
        require(amountPaise > 0L) { "Expense amount must be greater than zero." }
        val now = System.currentTimeMillis()
        val committedId = db.withTransaction {
            val existingTx = existingId?.takeIf { it > 0L }?.let { transactionDao.getById(it) }
            val resolvedAccountId = accountId ?: existingTx?.accountId ?: resolveAccountIdSync(paymentMethod)
            val txId = if (existingId != null && existingId > 0L) {
                val updated = TransactionEntity(
                    id = existingId,
                    totalAmountPaise = amountPaise,
                    mySharePaise = amountPaise,
                    categoryId = categoryId,
                    timestampMillis = timestampMillis,
                    note = note.trim(),
                    paymentMethod = paymentMethod,
                    isShared = false,
                    paidByPersonId = null,
                    isDeleted = false,
                    deletedAt = null,
                    updatedAt = now,
                    accountId = resolvedAccountId
                )
                transactionDao.update(updated)
                splitDao.deleteForTransaction(existingId)
                ledgerDao.hardDeleteBySourceTransaction(existingId)
                existingId
            } else {
                transactionDao.insert(
                    TransactionEntity(
                        totalAmountPaise = amountPaise,
                        mySharePaise = amountPaise,
                        categoryId = categoryId,
                        timestampMillis = timestampMillis,
                        note = note.trim(),
                        paymentMethod = paymentMethod,
                        isShared = false,
                        paidByPersonId = null,
                        updatedAt = now,
                        accountId = resolvedAccountId
                    )
                )
            }
            categoryDao.touchLastUsed(categoryId, now)
            if (advanceRecurringRuleId != null && advanceRecurringRuleId > 0L) {
                advanceRuleInsideTransaction(advanceRecurringRuleId, now, markTriggered = true)
            }
            txId
        }
        notifyDataCommitted()
        return committedId
    }

    /**
     * Atomically writes/updates a shared expense along with its Split rows and LedgerEntry rows
     * inside a single Room @Transaction.
     */
    suspend fun saveSharedExpense(
        existingId: Long? = null,
        totalAmountPaise: Long,
        categoryId: Long,
        timestampMillis: Long,
        note: String,
        paymentMethod: String,
        paidByPersonId: Long?,
        splitMode: SplitMode,
        participants: List<SplitParticipantInput>,
        advanceRecurringRuleId: Long? = null,
        accountId: Long? = null
    ): Long {
        val calc = SplitCalculator.calculate(
            totalAmountPaise = totalAmountPaise,
            mode = splitMode,
            participants = participants,
            paidByPersonId = paidByPersonId
        )
        val now = System.currentTimeMillis()
        val cleanNote = note.trim()

        val committedId = db.withTransaction {
            val existingTx = existingId?.takeIf { it > 0L }?.let { transactionDao.getById(it) }
            val resolvedAccountId = accountId ?: existingTx?.accountId ?: resolveAccountIdSync(paymentMethod)
            val txId = if (existingId != null && existingId > 0L) {
                transactionDao.update(
                    TransactionEntity(
                        id = existingId,
                        totalAmountPaise = totalAmountPaise,
                        mySharePaise = calc.mySharePaise,
                        categoryId = categoryId,
                        timestampMillis = timestampMillis,
                        note = cleanNote,
                        paymentMethod = paymentMethod,
                        isShared = true,
                        paidByPersonId = paidByPersonId,
                        isDeleted = false,
                        deletedAt = null,
                        updatedAt = now,
                        accountId = resolvedAccountId
                    )
                )
                splitDao.deleteForTransaction(existingId)
                ledgerDao.hardDeleteBySourceTransaction(existingId)
                existingId
            } else {
                transactionDao.insert(
                    TransactionEntity(
                        totalAmountPaise = totalAmountPaise,
                        mySharePaise = calc.mySharePaise,
                        categoryId = categoryId,
                        timestampMillis = timestampMillis,
                        note = cleanNote,
                        paymentMethod = paymentMethod,
                        isShared = true,
                        paidByPersonId = paidByPersonId,
                        updatedAt = now,
                        accountId = resolvedAccountId
                    )
                )
            }

            splitDao.insertAll(
                calc.splits.map { split ->
                    SplitEntity(
                        transactionId = txId,
                        personId = split.personId,
                        sharePaise = split.sharePaise,
                        splitMode = split.splitMode.name,
                        percentageBasisPoints = split.percentageBasisPoints
                    )
                }
            )

            if (calc.ledgerDrafts.isNotEmpty()) {
                ledgerDao.insertAll(
                    calc.ledgerDrafts.map { draft ->
                        LedgerEntryEntity(
                            personId = draft.personId,
                            amountPaise = draft.amountPaise,
                            entryType = LedgerEntryType.SHARED_EXPENSE.name,
                            sourceTransactionId = txId,
                            timestampMillis = timestampMillis,
                            note = cleanNote.ifEmpty { "Shared expense" },
                            accountId = null
                        )
                    }
                )
            }

            categoryDao.touchLastUsed(categoryId, now)
            if (advanceRecurringRuleId != null && advanceRecurringRuleId > 0L) {
                advanceRuleInsideTransaction(advanceRecurringRuleId, now, markTriggered = true)
            }
            txId
        }
        notifyDataCommitted()
        return committedId
    }

    suspend fun softDeleteExpense(transactionId: Long) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionDao.softDelete(transactionId, now)
            ledgerDao.softDeleteBySourceTransaction(transactionId)
        }
        notifyDataCommitted()
    }

    suspend fun restoreExpense(transactionId: Long) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionDao.restore(transactionId, now)
            ledgerDao.restoreBySourceTransaction(transactionId)
        }
        notifyDataCommitted()
    }

    // --- Budgets ---

    suspend fun saveBudget(yearMonth: String, categoryId: Long?, limitPaise: Long) {
        db.withTransaction {
            if (categoryId == null) {
                budgetDao.deleteOverallBudget(yearMonth)
            } else {
                budgetDao.deleteCategoryBudget(yearMonth, categoryId)
            }
            if (limitPaise > 0L) {
                budgetDao.insert(
                    BudgetEntity(
                        yearMonth = yearMonth,
                        categoryId = categoryId,
                        limitPaise = limitPaise
                    )
                )
            }
        }
        notifyDataCommitted()
    }

    data class BudgetCopyResult(
        val copiedCount: Int,
        val sourceMonth: YearMonthKey?
    )

    /**
     * Copies budget limits (overall + categories) from the latest earlier month before [targetMonth].
     * When [overwriteExisting] is false (auto-rollover), skips if [targetMonth] already has budgets.
     */
    suspend fun copyBudgetsFromLatestPriorMonth(
        targetMonth: YearMonthKey,
        overwriteExisting: Boolean = false
    ): BudgetCopyResult {
        val targetKey = targetMonth.toStorageString()
        return db.withTransaction {
            val all = budgetDao.getAllSync()
            val existingTarget = all.filter { it.yearMonth == targetKey }
            if (!overwriteExisting && existingTarget.isNotEmpty()) {
                return@withTransaction BudgetCopyResult(0, null)
            }

            val parsedPrior = all
                .filter { it.limitPaise > 0L }
                .mapNotNull { entity ->
                    val ym = runCatching { YearMonthKey.parse(entity.yearMonth) }.getOrNull()
                    if (ym != null && ym < targetMonth) ym to entity else null
                }

            val latestSourceMonth = parsedPrior.maxByOrNull { it.first }?.first
                ?: return@withTransaction BudgetCopyResult(0, null)

            val sourceKey = latestSourceMonth.toStorageString()
            val sourceBudgets = all.filter { it.yearMonth == sourceKey && it.limitPaise > 0L }
            if (sourceBudgets.isEmpty()) {
                return@withTransaction BudgetCopyResult(0, null)
            }

            if (overwriteExisting) {
                existingTarget.forEach { old ->
                    if (old.categoryId == null) budgetDao.deleteOverallBudget(targetKey)
                    else budgetDao.deleteCategoryBudget(targetKey, old.categoryId)
                }
            }

            budgetDao.insertAll(
                sourceBudgets.map { src ->
                    BudgetEntity(
                        yearMonth = targetKey,
                        categoryId = src.categoryId,
                        limitPaise = src.limitPaise
                    )
                }
            )
            BudgetCopyResult(copiedCount = sourceBudgets.size, sourceMonth = latestSourceMonth)
        }
    }

    // --- Money Received (Parents, Allowance, Stipend, Gift, Refund, Other) ---

    suspend fun getMoneyReceivedById(id: Long): MoneyReceivedEntity? = moneyReceivedDao.getById(id)

    suspend fun saveMoneyReceived(
        existingId: Long? = null,
        amountPaise: Long,
        source: MoneyReceivedSource,
        paymentMethod: String,
        timestampMillis: Long,
        note: String,
        recurringRuleId: Long? = null,
        advanceRecurringRuleId: Long? = null,
        accountId: Long? = null
    ): Long {
        require(amountPaise > 0L) { "Amount received must be greater than zero." }
        val now = System.currentTimeMillis()
        val cleanNote = note.trim()
        val committedId = db.withTransaction {
            val resolvedAccountId = accountId ?: resolveAccountIdSync(paymentMethod)
            val savedId = if (existingId != null && existingId > 0L) {
                moneyReceivedDao.update(
                    MoneyReceivedEntity(
                        id = existingId,
                        amountPaise = amountPaise,
                        source = source.name,
                        paymentMethod = paymentMethod,
                        timestampMillis = timestampMillis,
                        note = cleanNote,
                        recurringRuleId = recurringRuleId,
                        isDeleted = false,
                        deletedAt = null,
                        updatedAt = now,
                        accountId = resolvedAccountId
                    )
                )
                existingId
            } else {
                moneyReceivedDao.insert(
                    MoneyReceivedEntity(
                        amountPaise = amountPaise,
                        source = source.name,
                        paymentMethod = paymentMethod,
                        timestampMillis = timestampMillis,
                        note = cleanNote,
                        recurringRuleId = recurringRuleId ?: advanceRecurringRuleId,
                        updatedAt = now,
                        accountId = resolvedAccountId
                    )
                )
            }
            if (advanceRecurringRuleId != null && advanceRecurringRuleId > 0L) {
                advanceRuleInsideTransaction(advanceRecurringRuleId, now, markTriggered = true)
            }
            savedId
        }
        notifyDataCommitted()
        return committedId
    }

    suspend fun softDeleteMoneyReceived(id: Long) {
        moneyReceivedDao.softDelete(id, System.currentTimeMillis())
        notifyDataCommitted()
    }

    suspend fun restoreMoneyReceived(id: Long) {
        moneyReceivedDao.restore(id, System.currentTimeMillis())
        notifyDataCommitted()
    }

    // --- Recurring Expenses & Monthly Allowance Reminders ---

    suspend fun getRecurringRuleById(id: Long): RecurringRuleEntity? = recurringRuleDao.getById(id)

    suspend fun getDueRecurringRulesSync(nowMillis: Long = System.currentTimeMillis()): List<RecurringRuleEntity> {
        val endExclusive = RecurringScheduleEngine.endOfDayExclusiveMillis(nowMillis)
        return recurringRuleDao.getDueActiveRulesSync(endExclusive)
    }

    suspend fun saveRecurringRule(
        existingId: Long? = null,
        ruleType: RecurringRuleType,
        title: String,
        amountPaise: Long,
        categoryId: Long?,
        incomeSource: MoneyReceivedSource?,
        paymentMethod: String,
        cadence: RecurringCadence,
        dayOfMonth: Int?,
        dayOfWeek: Int?,
        nextDueMillis: Long,
        note: String,
        isActive: Boolean = true
    ): Long {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
        require(amountPaise > 0L) { "Amount must be greater than zero." }
        if (ruleType == RecurringRuleType.EXPENSE) {
            require(categoryId != null && categoryId > 0L) { "Select an expense category." }
        }
        val normalizedDayOfMonth = if (cadence == RecurringCadence.MONTHLY) {
            RecurringScheduleEngine.clampDayOfMonth(dayOfMonth ?: 1)
        } else null
        val normalizedDayOfWeek = if (cadence == RecurringCadence.WEEKLY) {
            dayOfWeek
        } else null

        val entity = RecurringRuleEntity(
            id = existingId?.takeIf { it > 0L } ?: 0L,
            ruleType = ruleType.name,
            title = cleanTitle,
            amountPaise = amountPaise,
            categoryId = if (ruleType == RecurringRuleType.EXPENSE) categoryId else null,
            incomeSource = if (ruleType == RecurringRuleType.MONEY_RECEIVED) {
                (incomeSource ?: MoneyReceivedSource.PARENTS).name
            } else null,
            paymentMethod = paymentMethod,
            cadence = cadence.name,
            dayOfMonth = normalizedDayOfMonth,
            dayOfWeek = normalizedDayOfWeek,
            nextDueMillis = nextDueMillis,
            note = note.trim(),
            isActive = isActive
        )
        return if (entity.id > 0L) {
            recurringRuleDao.update(entity)
            entity.id
        } else {
            recurringRuleDao.insert(entity)
        }
    }

    suspend fun setRecurringRuleActive(ruleId: Long, isActive: Boolean) {
        recurringRuleDao.setActive(ruleId, isActive)
    }

    suspend fun deleteRecurringRule(ruleId: Long) {
        recurringRuleDao.deleteById(ruleId)
    }

    /**
     * Atomically logs a due recurring rule as either a personal TransactionEntity or a MoneyReceivedEntity
     * and advances its nextDueMillis to the next cycle inside a single Room @Transaction.
     */
    suspend fun logDueRecurringRuleNow(
        ruleId: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        return db.withTransaction {
            val rule = recurringRuleDao.getById(ruleId) ?: return@withTransaction null
            val type = RecurringRuleType.fromStorage(rule.ruleType)
            val entryNote = rule.note.ifBlank { rule.title }

            val createdId = when (type) {
                RecurringRuleType.EXPENSE -> {
                    val catId = rule.categoryId ?: categoryDao.getAllSync().firstOrNull()?.id
                        ?: return@withTransaction null
                    val txId = transactionDao.insert(
                        TransactionEntity(
                            totalAmountPaise = rule.amountPaise,
                            mySharePaise = rule.amountPaise,
                            categoryId = catId,
                            timestampMillis = nowMillis,
                            note = entryNote,
                            paymentMethod = rule.paymentMethod,
                            isShared = false,
                            paidByPersonId = null,
                            updatedAt = nowMillis
                        )
                    )
                    categoryDao.touchLastUsed(catId, nowMillis)
                    txId
                }

                RecurringRuleType.MONEY_RECEIVED -> {
                    moneyReceivedDao.insert(
                        MoneyReceivedEntity(
                            amountPaise = rule.amountPaise,
                            source = MoneyReceivedSource.fromStorage(rule.incomeSource).name,
                            paymentMethod = rule.paymentMethod,
                            timestampMillis = nowMillis,
                            note = entryNote,
                            recurringRuleId = rule.id,
                            updatedAt = nowMillis
                        )
                    )
                }
            }

            advanceRuleInsideTransaction(rule.id, nowMillis, markTriggered = true)
            createdId
        }
    }

    /**
     * Advances a recurring rule to its next scheduled occurrence without creating a financial entry.
     */
    suspend fun skipDueRecurringRule(
        ruleId: Long,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        db.withTransaction {
            advanceRuleInsideTransaction(ruleId, nowMillis, markTriggered = false)
        }
    }

    private suspend fun advanceRuleInsideTransaction(
        ruleId: Long,
        referenceMillis: Long,
        markTriggered: Boolean
    ) {
        val rule = recurringRuleDao.getById(ruleId) ?: return
        val cadence = RecurringCadence.fromStorage(rule.cadence)
        val nextDue = RecurringScheduleEngine.advanceNextDueMillis(
            currentDueMillis = rule.nextDueMillis,
            cadence = cadence,
            dayOfMonth = rule.dayOfMonth,
            dayOfWeek = rule.dayOfWeek,
            referenceMillis = referenceMillis
        )
        recurringRuleDao.updateScheduleAfterTrigger(
            id = rule.id,
            nextDueMillis = nextDue,
            lastTriggeredMillis = if (markTriggered) referenceMillis else rule.lastTriggeredMillis
        )
    }

    private suspend fun resolveAccountIdSync(paymentMethod: String): Long? {
        val accounts = accountDao.getAllSync().filter { !it.isArchived }
        if (accounts.isEmpty()) return null
        val normalized = paymentMethod.trim().lowercase()
        val targetType = when {
            normalized.contains("cash") -> AccountTypes.CASH
            normalized.contains("card") -> AccountTypes.CARD
            normalized.contains("upi") || normalized.contains("bank") -> AccountTypes.UPI_BANK
            else -> null
        }
        return accounts.firstOrNull { targetType != null && it.type == targetType }?.id
            ?: accounts.firstOrNull()?.id
    }

    /**
     * Opt-in realistic INR sample data loader invoked only when the user taps
     * "Load Sample Data" during onboarding. No-ops if transactions already exist.
     */
    suspend fun loadSampleData() {
        db.ensureDefaultCategoriesSeeded()
        db.withTransaction {
            if (transactionDao.getAllSync().isNotEmpty()) return@withTransaction

            val categories = categoryDao.getAllSync()
            val accounts = accountDao.getAllSync()
            val foodId = categories.firstOrNull { it.name.contains("Food", true) }?.id ?: categories.first().id
            val travelId = categories.firstOrNull { it.name.contains("Travel", true) || it.name.contains("Transport", true) }?.id ?: foodId
            val billsId = categories.firstOrNull { it.name.contains("Bill", true) || it.name.contains("Utilities", true) }?.id ?: foodId
            val groceriesId = categories.firstOrNull { it.name.contains("Grocer", true) || it.name.contains("Shopping", true) }?.id ?: foodId

            val upiId = accounts.firstOrNull { it.type == AccountTypes.UPI_BANK }?.id
            val cashId = accounts.firstOrNull { it.type == AccountTypes.CASH }?.id
            val cardId = accounts.firstOrNull { it.type == AccountTypes.CARD }?.id

            val now = System.currentTimeMillis()
            val day = 86_400_000L
            val monthKey = YearMonthKey.fromEpochMillis(now).toStorageString()

            moneyReceivedDao.insert(
                MoneyReceivedEntity(
                    amountPaise = 1_800_000L, // ₹18,000
                    source = MoneyReceivedSource.PARENTS.name,
                    paymentMethod = "UPI",
                    timestampMillis = now - 6 * day,
                    note = "Monthly allowance",
                    accountId = upiId,
                    updatedAt = now
                )
            )
            val rohanId = personDao.insert(PersonEntity(name = "Rohan", phoneNote = "Roommate"))
            val priyaId = personDao.insert(PersonEntity(name = "Priya", phoneNote = "Study group"))

            transactionDao.insert(
                TransactionEntity(
                    totalAmountPaise = 42_000L,
                    mySharePaise = 42_000L,
                    categoryId = groceriesId,
                    timestampMillis = now - 5 * day,
                    note = "Fruits & milk",
                    paymentMethod = "UPI",
                    accountId = upiId,
                    updatedAt = now
                )
            )
            transactionDao.insert(
                TransactionEntity(
                    totalAmountPaise = 16_000L,
                    mySharePaise = 16_000L,
                    categoryId = travelId,
                    timestampMillis = now - 4 * day,
                    note = "Metro smart card",
                    paymentMethod = "Card",
                    accountId = cardId,
                    updatedAt = now
                )
            )
            val sharedTxId = transactionDao.insert(
                TransactionEntity(
                    totalAmountPaise = 90_000L,
                    mySharePaise = 45_000L,
                    categoryId = foodId,
                    timestampMillis = now - 2 * day,
                    note = "Dinner at cafe",
                    paymentMethod = "UPI",
                    isShared = true,
                    paidByPersonId = null,
                    accountId = upiId,
                    updatedAt = now
                )
            )
            splitDao.insertAll(
                listOf(
                    SplitEntity(transactionId = sharedTxId, personId = null, sharePaise = 45_000L, splitMode = SplitMode.EQUAL.name),
                    SplitEntity(transactionId = sharedTxId, personId = rohanId, sharePaise = 45_000L, splitMode = SplitMode.EQUAL.name)
                )
            )
            ledgerDao.insert(
                LedgerEntryEntity(
                    personId = rohanId,
                    amountPaise = 45_000L,
                    entryType = LedgerEntryType.SHARED_EXPENSE.name,
                    sourceTransactionId = sharedTxId,
                    timestampMillis = now - 2 * day,
                    note = "Dinner at cafe"
                )
            )
            ledgerDao.insert(
                LedgerEntryEntity(
                    personId = priyaId,
                    amountPaise = -20_000L,
                    entryType = LedgerEntryType.BORROWED.name,
                    timestampMillis = now - 3 * day,
                    note = "Notes photocopy"
                )
            )
            transactionDao.insert(
                TransactionEntity(
                    totalAmountPaise = 6_000L,
                    mySharePaise = 6_000L,
                    categoryId = foodId,
                    timestampMillis = now - 2 * 3_600_000L,
                    note = "Cutting chai & samosa",
                    paymentMethod = "Cash",
                    accountId = cashId,
                    updatedAt = now
                )
            )
            if (upiId != null && cashId != null) {
                accountTransferDao.insert(
                    AccountTransferEntity(
                        fromAccountId = upiId,
                        toAccountId = cashId,
                        amountPaise = 100_000L,
                        timestampMillis = now - 5 * day,
                        note = "ATM withdrawal",
                        updatedAt = now
                    )
                )
            }
            if (budgetDao.getAllSync().none { it.yearMonth == monthKey && it.categoryId == null }) {
                budgetDao.insert(
                    BudgetEntity(
                        yearMonth = monthKey,
                        categoryId = null,
                        limitPaise = 1_200_000L
                    )
                )
            }
            budgetDao.insert(
                BudgetEntity(
                    yearMonth = monthKey,
                    categoryId = foodId,
                    limitPaise = 350_000L
                )
            )
            budgetDao.insert(
                BudgetEntity(
                    yearMonth = monthKey,
                    categoryId = billsId,
                    limitPaise = 250_000L
                )
            )
            if (savingsGoalDao.getAllSync().isEmpty()) {
                savingsGoalDao.insert(
                    SavingsGoalEntity(
                        title = "Emergency buffer",
                        targetPaise = 1_000_000L,
                        savedPaise = 350_000L,
                        targetMonthKey = monthKey
                    )
                )
            }
        }
    }

    // --- Backup & Restore Snapshot ---

    suspend fun exportSnapshot(): DatabaseSnapshot {
        return db.withTransaction {
            DatabaseSnapshot(
                categories = categoryDao.getAllSync(),
                people = personDao.getAllSync(),
                transactions = transactionDao.getAllSync(),
                splits = splitDao.getAllSync(),
                ledgerEntries = ledgerDao.getAllSync(),
                budgets = budgetDao.getAllSync(),
                moneyReceived = moneyReceivedDao.getAllSync(),
                recurringRules = recurringRuleDao.getAllSync(),
                accounts = accountDao.getAllSync(),
                accountTransfers = accountTransferDao.getAllSync(),
                savingsGoals = savingsGoalDao.getAllSync()
            )
        }
    }

    suspend fun wipeAllData() {
        db.withTransaction {
            ledgerDao.deleteAll()
            splitDao.deleteAll()
            budgetDao.deleteAll()
            accountTransferDao.deleteAll()
            savingsGoalDao.deleteAll()
            transactionDao.deleteAll()
            moneyReceivedDao.deleteAll()
            recurringRuleDao.deleteAll()
            personDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.deleteAll()
        }
    }

    suspend fun replaceAllData(snapshot: DatabaseSnapshot) {
        db.withTransaction {
            ledgerDao.deleteAll()
            splitDao.deleteAll()
            budgetDao.deleteAll()
            accountTransferDao.deleteAll()
            savingsGoalDao.deleteAll()
            transactionDao.deleteAll()
            moneyReceivedDao.deleteAll()
            recurringRuleDao.deleteAll()
            personDao.deleteAll()
            categoryDao.deleteAll()
            accountDao.deleteAll()

            if (snapshot.accounts.isNotEmpty()) accountDao.insertAll(snapshot.accounts)
            if (snapshot.categories.isNotEmpty()) categoryDao.insertAll(snapshot.categories)
            if (snapshot.people.isNotEmpty()) personDao.insertAll(snapshot.people)
            if (snapshot.transactions.isNotEmpty()) transactionDao.insertAll(snapshot.transactions)
            if (snapshot.splits.isNotEmpty()) splitDao.insertAll(snapshot.splits)
            if (snapshot.ledgerEntries.isNotEmpty()) ledgerDao.insertAll(snapshot.ledgerEntries)
            if (snapshot.budgets.isNotEmpty()) budgetDao.insertAll(snapshot.budgets)
            if (snapshot.moneyReceived.isNotEmpty()) moneyReceivedDao.insertAll(snapshot.moneyReceived)
            if (snapshot.recurringRules.isNotEmpty()) recurringRuleDao.insertAll(snapshot.recurringRules)
            if (snapshot.accountTransfers.isNotEmpty()) accountTransferDao.insertAll(snapshot.accountTransfers)
            if (snapshot.savingsGoals.isNotEmpty()) savingsGoalDao.insertAll(snapshot.savingsGoals)
        }
    }
}
