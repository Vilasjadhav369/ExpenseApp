package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.PersonEntity
import com.example.data.db.PersonWithBalance
import com.example.data.db.RecurringRuleEntity
import com.example.data.db.RupeeLedgerDatabase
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
    val recurringRules: List<RecurringRuleEntity> = emptyList()
)

data class EditableExpenseData(
    val transaction: TransactionEntity,
    val splits: List<SplitEntity>
)

class LedgerRepository(
    private val db: RupeeLedgerDatabase
) {
    private val categoryDao = db.categoryDao()
    private val personDao = db.personDao()
    private val transactionDao = db.transactionDao()
    private val splitDao = db.splitDao()
    private val ledgerDao = db.ledgerDao()
    private val budgetDao = db.budgetDao()
    private val moneyReceivedDao = db.moneyReceivedDao()
    private val recurringRuleDao = db.recurringRuleDao()

    fun observeActiveCategories(): Flow<List<CategoryEntity>> = categoryDao.observeActiveCategories()
    fun observeAllCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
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
        dueDateMillis: Long? = null
    ): Long {
        val signed = LedgerService.lentSignedAmount(amountPaise)
        return ledgerDao.insert(
            LedgerEntryEntity(
                personId = personId,
                amountPaise = signed,
                entryType = LedgerEntryType.LENT.name,
                sourceTransactionId = null,
                timestampMillis = timestampMillis,
                dueDateMillis = dueDateMillis,
                note = note.trim()
            )
        )
    }

    suspend fun addBorrowedEntry(
        personId: Long,
        amountPaise: Long,
        note: String,
        timestampMillis: Long = System.currentTimeMillis(),
        dueDateMillis: Long? = null
    ): Long {
        val signed = LedgerService.borrowedSignedAmount(amountPaise)
        return ledgerDao.insert(
            LedgerEntryEntity(
                personId = personId,
                amountPaise = signed,
                entryType = LedgerEntryType.BORROWED.name,
                sourceTransactionId = null,
                timestampMillis = timestampMillis,
                dueDateMillis = dueDateMillis,
                note = note.trim()
            )
        )
    }

    suspend fun settleUp(
        personId: Long,
        settleAmountPaise: Long,
        note: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): Long {
        return db.withTransaction {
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
                    note = note.trim().ifEmpty { "Settlement" }
                )
            )
        }
    }

    suspend fun softDeleteLedgerEntry(entryId: Long) {
        ledgerDao.softDeleteById(entryId)
    }

    suspend fun restoreLedgerEntry(entryId: Long) {
        ledgerDao.restoreById(entryId)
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
        advanceRecurringRuleId: Long? = null
    ): Long {
        require(amountPaise > 0L) { "Expense amount must be greater than zero." }
        val now = System.currentTimeMillis()
        return db.withTransaction {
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
                    updatedAt = now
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
                        updatedAt = now
                    )
                )
            }
            categoryDao.touchLastUsed(categoryId, now)
            if (advanceRecurringRuleId != null && advanceRecurringRuleId > 0L) {
                advanceRuleInsideTransaction(advanceRecurringRuleId, now, markTriggered = true)
            }
            txId
        }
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
        advanceRecurringRuleId: Long? = null
    ): Long {
        val calc = SplitCalculator.calculate(
            totalAmountPaise = totalAmountPaise,
            mode = splitMode,
            participants = participants,
            paidByPersonId = paidByPersonId
        )
        val now = System.currentTimeMillis()
        val cleanNote = note.trim()

        return db.withTransaction {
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
                        updatedAt = now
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
                        updatedAt = now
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
                            note = cleanNote.ifEmpty { "Shared expense" }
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
    }

    suspend fun softDeleteExpense(transactionId: Long) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionDao.softDelete(transactionId, now)
            ledgerDao.softDeleteBySourceTransaction(transactionId)
        }
    }

    suspend fun restoreExpense(transactionId: Long) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionDao.restore(transactionId, now)
            ledgerDao.restoreBySourceTransaction(transactionId)
        }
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
        advanceRecurringRuleId: Long? = null
    ): Long {
        require(amountPaise > 0L) { "Amount received must be greater than zero." }
        val now = System.currentTimeMillis()
        val cleanNote = note.trim()
        return db.withTransaction {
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
                        updatedAt = now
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
                        updatedAt = now
                    )
                )
            }
            if (advanceRecurringRuleId != null && advanceRecurringRuleId > 0L) {
                advanceRuleInsideTransaction(advanceRecurringRuleId, now, markTriggered = true)
            }
            savedId
        }
    }

    suspend fun softDeleteMoneyReceived(id: Long) {
        moneyReceivedDao.softDelete(id, System.currentTimeMillis())
    }

    suspend fun restoreMoneyReceived(id: Long) {
        moneyReceivedDao.restore(id, System.currentTimeMillis())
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
                recurringRules = recurringRuleDao.getAllSync()
            )
        }
    }

    suspend fun wipeAllData() {
        db.withTransaction {
            ledgerDao.deleteAll()
            splitDao.deleteAll()
            budgetDao.deleteAll()
            transactionDao.deleteAll()
            moneyReceivedDao.deleteAll()
            recurringRuleDao.deleteAll()
            personDao.deleteAll()
            categoryDao.deleteAll()
        }
    }

    suspend fun replaceAllData(snapshot: DatabaseSnapshot) {
        db.withTransaction {
            ledgerDao.deleteAll()
            splitDao.deleteAll()
            budgetDao.deleteAll()
            transactionDao.deleteAll()
            moneyReceivedDao.deleteAll()
            recurringRuleDao.deleteAll()
            personDao.deleteAll()
            categoryDao.deleteAll()

            if (snapshot.categories.isNotEmpty()) categoryDao.insertAll(snapshot.categories)
            if (snapshot.people.isNotEmpty()) personDao.insertAll(snapshot.people)
            if (snapshot.transactions.isNotEmpty()) transactionDao.insertAll(snapshot.transactions)
            if (snapshot.splits.isNotEmpty()) splitDao.insertAll(snapshot.splits)
            if (snapshot.ledgerEntries.isNotEmpty()) ledgerDao.insertAll(snapshot.ledgerEntries)
            if (snapshot.budgets.isNotEmpty()) budgetDao.insertAll(snapshot.budgets)
            if (snapshot.moneyReceived.isNotEmpty()) moneyReceivedDao.insertAll(snapshot.moneyReceived)
            if (snapshot.recurringRules.isNotEmpty()) recurringRuleDao.insertAll(snapshot.recurringRules)
        }
    }
}
