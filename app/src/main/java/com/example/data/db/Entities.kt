package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["name"], unique = true)
    ]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val iconKey: String,
    val colorArgb: Long,
    val isDefault: Boolean = false,
    val isArchived: Boolean = false,
    val lastUsedAt: Long = 0L,
    val sortOrder: Int = 0
)

/**
 * Payment account / wallet (Cash, UPI/Bank, Card, or custom).
 * Current balance is NEVER stored — always computed from openingBalancePaise,
 * active inflows, expenses paid from this account, and internal transfers.
 */
@Serializable
@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["name"], unique = true)
    ]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
    val type: String = AccountTypes.UPI_BANK,
    val openingBalancePaise: Long = 0L,
    val iconKey: String = "account_balance",
    val colorArgb: Long = 0xFF0A7B52L,
    val isDefault: Boolean = false,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Internal transfer between two user accounts (e.g., ATM withdrawal from UPI/Bank to Cash).
 * Never counted as an expense or money received.
 */
@Serializable
@Entity(
    tableName = "account_transfers",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromAccountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["toAccountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["fromAccountId"]),
        Index(value = ["toAccountId"]),
        Index(value = ["timestampMillis"]),
        Index(value = ["isDeleted"])
    ]
)
data class AccountTransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amountPaise: Long,
    val timestampMillis: Long,
    val note: String = "",
    val isDeleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Personal savings goal with animated progress ring.
 */
@Serializable
@Entity(
    tableName = "savings_goals",
    indices = [
        Index(value = ["isCompleted"]),
        Index(value = ["targetMonthKey"])
    ]
)
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val targetPaise: Long,
    val savedPaise: Long = 0L,
    val targetMonthKey: String? = null,
    val iconKey: String = "savings",
    val colorArgb: Long = 0xFF0A7B52L,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Person in the personal ledger.
 * Balance is NEVER stored here — always computed as SUM(LedgerEntryEntity.amountPaise).
 */
@Serializable
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phoneNote: String = "",
    val avatarColorArgb: Long = 0xFF0A7B52L,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Expense transaction (personal or shared).
 * Money is ALWAYS stored as Long paise.
 * Lending/borrowing entries NEVER appear in this table.
 */
@Serializable
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["paidByPersonId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["paidByPersonId"]),
        Index(value = ["timestampMillis"]),
        Index(value = ["isDeleted"]),
        Index(value = ["accountId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val totalAmountPaise: Long,
    val mySharePaise: Long,
    val categoryId: Long,
    val timestampMillis: Long,
    val note: String = "",
    val paymentMethod: String = "UPI",
    val isShared: Boolean = false,
    val paidByPersonId: Long? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val accountId: Long? = null
)

@Serializable
@Entity(
    tableName = "splits",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["personId"])
    ]
)
data class SplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val transactionId: Long,
    val personId: Long?, // null = Me
    val sharePaise: Long,
    val splitMode: String,
    val percentageBasisPoints: Int? = null
)

/**
 * Signed ledger entry for People & Shared Expenses.
 * Positive amountPaise = person owes me; Negative amountPaise = I owe person.
 */
@Serializable
@Entity(
    tableName = "ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceTransactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["personId"]),
        Index(value = ["sourceTransactionId"]),
        Index(value = ["timestampMillis"]),
        Index(value = ["isDeleted"]),
        Index(value = ["accountId"])
    ]
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val personId: Long,
    val amountPaise: Long,
    val entryType: String,
    val sourceTransactionId: Long? = null,
    val timestampMillis: Long,
    val dueDateMillis: Long? = null,
    val note: String = "",
    val isDeleted: Boolean = false,
    val accountId: Long? = null
)

@Serializable
@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["yearMonth", "categoryId"], unique = true),
        Index(value = ["categoryId"])
    ]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val yearMonth: String,
    val categoryId: Long?, // null = overall monthly budget
    val limitPaise: Long
)

data class PersonWithBalance(
    val id: Long,
    val name: String,
    val phoneNote: String,
    val avatarColorArgb: Long,
    val isArchived: Boolean,
    val createdAt: Long,
    val balancePaise: Long,
    val nextDueDateMillis: Long?
)

data class TransactionWithCategory(
    val id: Long,
    val totalAmountPaise: Long,
    val mySharePaise: Long,
    val categoryId: Long,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorArgb: Long,
    val timestampMillis: Long,
    val note: String,
    val paymentMethod: String,
    val isShared: Boolean,
    val paidByPersonId: Long?,
    val paidByPersonName: String?,
    val isDeleted: Boolean,
    val accountId: Long? = null
)

/**
 * Non-repayable money received (e.g., from Parents, Allowance, Stipend, Gift, Refund, Other).
 * Stored strictly in Long paise and completely isolated from People IOU debts and Expense budgets.
 */
@Serializable
@Entity(
    tableName = "money_received",
    indices = [
        Index(value = ["timestampMillis"]),
        Index(value = ["source"]),
        Index(value = ["isDeleted"]),
        Index(value = ["accountId"])
    ]
)
data class MoneyReceivedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val amountPaise: Long,
    val source: String, // MoneyReceivedSource.name
    val paymentMethod: String = "UPI",
    val timestampMillis: Long,
    val note: String = "",
    val recurringRuleId: Long? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val accountId: Long? = null
)

/**
 * Recurring schedule rule for either an outgoing recurring expense (rent, mess, recharge)
 * or an expected incoming allowance reminder (monthly money from parents, stipend).
 */
@Serializable
@Entity(
    tableName = "recurring_rules",
    indices = [
        Index(value = ["isActive"]),
        Index(value = ["nextDueMillis"]),
        Index(value = ["ruleType"])
    ]
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ruleType: String, // RecurringRuleType.name (EXPENSE / MONEY_RECEIVED)
    val title: String,
    val amountPaise: Long,
    val categoryId: Long? = null, // non-null when ruleType == EXPENSE
    val incomeSource: String? = null, // MoneyReceivedSource.name when ruleType == MONEY_RECEIVED
    val paymentMethod: String = "UPI",
    val cadence: String = "MONTHLY", // RecurringCadence.name (MONTHLY / WEEKLY)
    val dayOfMonth: Int? = 1, // 1..28 when MONTHLY
    val dayOfWeek: Int? = null, // Calendar.SUNDAY..SATURDAY when WEEKLY
    val nextDueMillis: Long,
    val note: String = "",
    val isActive: Boolean = true,
    val lastTriggeredMillis: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
