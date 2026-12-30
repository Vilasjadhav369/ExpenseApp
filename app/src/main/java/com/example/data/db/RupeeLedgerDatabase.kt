package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        AccountEntity::class,
        AccountTransferEntity::class,
        SavingsGoalEntity::class,
        PersonEntity::class,
        TransactionEntity::class,
        SplitEntity::class,
        LedgerEntryEntity::class,
        BudgetEntity::class,
        MoneyReceivedEntity::class,
        RecurringRuleEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class RupeeLedgerDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun accountDao(): AccountDao
    abstract fun accountTransferDao(): AccountTransferDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun personDao(): PersonDao
    abstract fun transactionDao(): TransactionDao
    abstract fun splitDao(): SplitDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun budgetDao(): BudgetDao
    abstract fun moneyReceivedDao(): MoneyReceivedDao
    abstract fun recurringRuleDao(): RecurringRuleDao

    suspend fun ensureDefaultCategoriesSeeded() {
        if (categoryDao().count() == 0) {
            categoryDao().insertAll(DefaultCategories.seedList)
        }
        if (accountDao().count() == 0) {
            accountDao().insertAll(DefaultAccounts.seedList)
        }
    }

    companion object {
        const val DB_NAME = "rupee_ledger.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `money_received` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `recurringRuleId` INTEGER,
                        `isDeleted` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_timestampMillis` ON `money_received` (`timestampMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_source` ON `money_received` (`source`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_isDeleted` ON `money_received` (`isDeleted`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ruleType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `categoryId` INTEGER,
                        `incomeSource` TEXT,
                        `paymentMethod` TEXT NOT NULL,
                        `cadence` TEXT NOT NULL,
                        `dayOfMonth` INTEGER,
                        `dayOfWeek` INTEGER,
                        `nextDueMillis` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `lastTriggeredMillis` INTEGER,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_isActive` ON `recurring_rules` (`isActive`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_nextDueMillis` ON `recurring_rules` (`nextDueMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_ruleType` ON `recurring_rules` (`ruleType`)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("PRAGMA defer_foreign_keys = ON")
                db.execSQL("UPDATE categories SET name = TRIM(name)")
                db.execSQL(
                    """
                    UPDATE transactions
                    SET categoryId = (
                        SELECT MIN(c2.id) FROM categories c2
                        WHERE LOWER(TRIM(c2.name)) = LOWER(TRIM((SELECT c1.name FROM categories c1 WHERE c1.id = transactions.categoryId)))
                    )
                    WHERE EXISTS (
                        SELECT 1 FROM categories c1 WHERE c1.id = transactions.categoryId
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE budgets
                    SET categoryId = (
                        SELECT MIN(c2.id) FROM categories c2
                        WHERE LOWER(TRIM(c2.name)) = LOWER(TRIM((SELECT c1.name FROM categories c1 WHERE c1.id = budgets.categoryId)))
                    )
                    WHERE categoryId IS NOT NULL AND EXISTS (
                        SELECT 1 FROM categories c1 WHERE c1.id = budgets.categoryId
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE recurring_rules
                    SET categoryId = (
                        SELECT MIN(c2.id) FROM categories c2
                        WHERE LOWER(TRIM(c2.name)) = LOWER(TRIM((SELECT c1.name FROM categories c1 WHERE c1.id = recurring_rules.categoryId)))
                    )
                    WHERE categoryId IS NOT NULL AND EXISTS (
                        SELECT 1 FROM categories c1 WHERE c1.id = recurring_rules.categoryId
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `categories_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL COLLATE NOCASE,
                        `iconKey` TEXT NOT NULL,
                        `colorArgb` INTEGER NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `categories_new` (`id`, `name`, `iconKey`, `colorArgb`, `isDefault`, `isArchived`, `lastUsedAt`, `sortOrder`)
                    SELECT `id`, `name`, `iconKey`, `colorArgb`, `isDefault`, `isArchived`, `lastUsedAt`, `sortOrder`
                    FROM `categories`
                    WHERE `id` IN (
                        SELECT MIN(`id`) FROM `categories` GROUP BY LOWER(TRIM(`name`))
                    )
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `categories`")
                db.execSQL("ALTER TABLE `categories_new` RENAME TO `categories`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)")

                db.execSQL(
                    """
                    DELETE FROM `budgets`
                    WHERE `categoryId` IS NULL AND `id` NOT IN (
                        SELECT MAX(`id`) FROM `budgets` WHERE `categoryId` IS NULL GROUP BY `yearMonth`
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM `budgets`
                    WHERE `categoryId` IS NOT NULL AND `id` NOT IN (
                        SELECT MAX(`id`) FROM `budgets` WHERE `categoryId` IS NOT NULL GROUP BY `yearMonth`, `categoryId`
                    )
                    """.trimIndent()
                )
                db.execSQL("DROP INDEX IF EXISTS `index_budgets_yearMonth_categoryId`")
                db.execSQL("DROP INDEX IF EXISTS `index_budgets_overall_month`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_yearMonth_categoryId` ON `budgets` (`yearMonth`, `categoryId`)")
                createOverallBudgetUniquenessTriggers(db)
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Accounts / Wallets
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `accounts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL COLLATE NOCASE,
                        `type` TEXT NOT NULL,
                        `openingBalancePaise` INTEGER NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `colorArgb` INTEGER NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_accounts_name` ON `accounts` (`name`)")
                seedAccountsInto(db)

                // 2. Internal account transfers
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `account_transfers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fromAccountId` INTEGER NOT NULL,
                        `toAccountId` INTEGER NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`fromAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_account_transfers_fromAccountId` ON `account_transfers` (`fromAccountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_account_transfers_toAccountId` ON `account_transfers` (`toAccountId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_account_transfers_timestampMillis` ON `account_transfers` (`timestampMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_account_transfers_isDeleted` ON `account_transfers` (`isDeleted`)")

                // 3. Savings goals
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `targetPaise` INTEGER NOT NULL,
                        `savedPaise` INTEGER NOT NULL,
                        `targetMonthKey` TEXT,
                        `iconKey` TEXT NOT NULL,
                        `colorArgb` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_isCompleted` ON `savings_goals` (`isCompleted`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_targetMonthKey` ON `savings_goals` (`targetMonthKey`)")

                // 4. Additive nullable accountId on transactions and money_received
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `accountId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
                db.execSQL("ALTER TABLE `money_received` ADD COLUMN `accountId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_accountId` ON `money_received` (`accountId`)")

                // Map existing paymentMethod labels to seeded default wallets
                db.execSQL(
                    """
                    UPDATE `transactions`
                    SET `accountId` = CASE
                        WHEN LOWER(`paymentMethod`) LIKE '%cash%' THEN (SELECT `id` FROM `accounts` WHERE `type` = 'CASH' LIMIT 1)
                        WHEN LOWER(`paymentMethod`) LIKE '%card%' THEN (SELECT `id` FROM `accounts` WHERE `type` = 'CARD' LIMIT 1)
                        ELSE (SELECT `id` FROM `accounts` WHERE `type` = 'UPI_BANK' LIMIT 1)
                    END
                    WHERE `accountId` IS NULL
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE `money_received`
                    SET `accountId` = CASE
                        WHEN LOWER(`paymentMethod`) LIKE '%cash%' THEN (SELECT `id` FROM `accounts` WHERE `type` = 'CASH' LIMIT 1)
                        WHEN LOWER(`paymentMethod`) LIKE '%card%' THEN (SELECT `id` FROM `accounts` WHERE `type` = 'CARD' LIMIT 1)
                        ELSE (SELECT `id` FROM `accounts` WHERE `type` = 'UPI_BANK' LIMIT 1)
                    END
                    WHERE `accountId` IS NULL
                    """.trimIndent()
                )

                db.execSQL("DROP INDEX IF EXISTS `index_budgets_overall_month`")
                createOverallBudgetUniquenessTriggers(db)
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Additive nullable accountId on ledger_entries.
                // Historical LENT/BORROWED/SETTLEMENT rows intentionally remain NULL (never guessed).
                db.execSQL("ALTER TABLE `ledger_entries` ADD COLUMN `accountId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_accountId` ON `ledger_entries` (`accountId`)")
            }
        }

        private fun seedAccountsInto(db: SupportSQLiteDatabase) {
            DefaultAccounts.seedList.forEach { acc ->
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `accounts` (`name`, `type`, `openingBalancePaise`, `iconKey`, `colorArgb`, `isDefault`, `isArchived`, `sortOrder`, `createdAt`)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(
                        acc.name,
                        acc.type,
                        acc.openingBalancePaise,
                        acc.iconKey,
                        acc.colorArgb,
                        if (acc.isDefault) 1 else 0,
                        if (acc.isArchived) 1 else 0,
                        acc.sortOrder,
                        acc.createdAt
                    )
                )
            }
        }

        private fun createOverallBudgetUniquenessTriggers(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS `trg_budgets_overall_unique_insert`
                BEFORE INSERT ON `budgets`
                WHEN NEW.`categoryId` IS NULL
                BEGIN
                    SELECT RAISE(ABORT, 'Only one overall monthly budget is allowed per month')
                    WHERE EXISTS (
                        SELECT 1 FROM `budgets`
                        WHERE `yearMonth` = NEW.`yearMonth` AND `categoryId` IS NULL
                    );
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS `trg_budgets_overall_unique_update`
                BEFORE UPDATE ON `budgets`
                WHEN NEW.`categoryId` IS NULL
                BEGIN
                    SELECT RAISE(ABORT, 'Only one overall monthly budget is allowed per month')
                    WHERE EXISTS (
                        SELECT 1 FROM `budgets`
                        WHERE `yearMonth` = NEW.`yearMonth` AND `categoryId` IS NULL AND `id` != NEW.`id`
                    );
                END
                """.trimIndent()
            )
        }

        fun create(context: Context): RupeeLedgerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                RupeeLedgerDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .addCallback(seedCallback())
                .build()
        }

        fun createInMemory(context: Context): RupeeLedgerDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                RupeeLedgerDatabase::class.java
            )
                .allowMainThreadQueries()
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .addCallback(seedCallback())
                .build()
        }

        private fun seedCallback(): Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                createOverallBudgetUniquenessTriggers(db)
                DefaultCategories.seedList.forEach { cat ->
                    db.execSQL(
                        """
                        INSERT INTO categories (name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                        arrayOf<Any>(
                            cat.name,
                            cat.iconKey,
                            cat.colorArgb,
                            if (cat.isDefault) 1 else 0,
                            if (cat.isArchived) 1 else 0,
                            cat.lastUsedAt,
                            cat.sortOrder
                        )
                    )
                }
                seedAccountsInto(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("DROP INDEX IF EXISTS `index_budgets_overall_month`")
                createOverallBudgetUniquenessTriggers(db)
            }
        }
    }
}
