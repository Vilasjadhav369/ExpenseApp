package com.example

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.RupeeLedgerDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class StartupDiagnosticsTest {

    @Test
    fun `fresh v5 Room database opens and validates cleanly`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            context.deleteDatabase("rupee_ledger.db")
            val db = RupeeLedgerDatabase.create(context)
            try {
                db.ensureDefaultCategoriesSeeded()
                assertTrue(db.categoryDao().count() > 0)
                db.budgetDao().getAllSync()
            } finally {
                db.close()
                context.deleteDatabase("rupee_ledger.db")
            }
        }
    }

    @Test
    fun `room v2 to v3 migration succeeds through Room transaction and validator with foreign keys enabled`() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v2_v3_room.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `categories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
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
                    CREATE TABLE IF NOT EXISTS `people` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phoneNote` TEXT NOT NULL,
                        `avatarColorArgb` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `totalAmountPaise` INTEGER NOT NULL,
                        `mySharePaise` INTEGER NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `timestampMillis` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `isShared` INTEGER NOT NULL,
                        `paidByPersonId` INTEGER,
                        `isDeleted` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`paidByPersonId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_paidByPersonId` ON `transactions` (`paidByPersonId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestampMillis` ON `transactions` (`timestampMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isDeleted` ON `transactions` (`isDeleted`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `splits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `transactionId` INTEGER NOT NULL,
                        `personId` INTEGER,
                        `sharePaise` INTEGER NOT NULL,
                        `splitMode` TEXT NOT NULL,
                        `percentageBasisPoints` INTEGER,
                        FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_personId` ON `splits` (`personId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ledger_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `personId` INTEGER NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `entryType` TEXT NOT NULL,
                        `sourceTransactionId` INTEGER,
                        `timestampMillis` INTEGER NOT NULL,
                        `dueDateMillis` INTEGER,
                        `note` TEXT NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`sourceTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_personId` ON `ledger_entries` (`personId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_sourceTransactionId` ON `ledger_entries` (`sourceTransactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_timestampMillis` ON `ledger_entries` (`timestampMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_isDeleted` ON `ledger_entries` (`isDeleted`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budgets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `yearMonth` TEXT NOT NULL,
                        `categoryId` INTEGER,
                        `limitPaise` INTEGER NOT NULL,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_yearMonth_categoryId` ON `budgets` (`yearMonth`, `categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")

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

                // Realistic v2 rows with duplicate category names and FK references
                db.execSQL("INSERT INTO categories (id, name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES (1, 'Food', 'food', 0, 1, 0, 0, 0)")
                db.execSQL("INSERT INTO categories (id, name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES (2, 'food', 'food', 0, 0, 0, 0, 1)")
                db.execSQL("INSERT INTO transactions (id, totalAmountPaise, mySharePaise, categoryId, timestampMillis, note, paymentMethod, isShared, isDeleted, updatedAt) VALUES (1, 1000, 1000, 2, 100, 'Tea', 'UPI', 0, 0, 100)")
                db.execSQL("INSERT INTO budgets (id, yearMonth, categoryId, limitPaise) VALUES (1, '2026-12', 2, 10000)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val roomDb = androidx.room.Room.databaseBuilder(
            context,
            RupeeLedgerDatabase::class.java,
            dbName
        )
            .addMigrations(
                RupeeLedgerDatabase.MIGRATION_1_2,
                RupeeLedgerDatabase.MIGRATION_2_3,
                RupeeLedgerDatabase.MIGRATION_3_4,
                RupeeLedgerDatabase.MIGRATION_4_5
            )
            .build()
        try {
            assertTrue(roomDb.categoryDao().count() == 1)
            assertTrue(roomDb.transactionDao().getAllSync().single().categoryId == 1L)
            assertTrue(roomDb.budgetDao().getAllSync().single().categoryId == 1L)
            assertTrue(roomDb.accountDao().getAllSync().size >= 3)

            val raw = roomDb.openHelper.writableDatabase
            raw.execSQL("INSERT INTO budgets (yearMonth, categoryId, limitPaise) VALUES ('2026-12', NULL, 50000)")
            var duplicateOverallRejected = false
            try {
                raw.execSQL("INSERT INTO budgets (yearMonth, categoryId, limitPaise) VALUES ('2026-12', NULL, 60000)")
            } catch (_: Exception) {
                duplicateOverallRejected = true
            }
            assertTrue("Expected duplicate overall monthly budget trigger to reject insert", duplicateOverallRejected)

            var duplicateCategoryRejected = false
            try {
                raw.execSQL("INSERT INTO categories (name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES ('FOOD', 'food', 0, 0, 0, 0, 2)")
            } catch (_: Exception) {
                duplicateCategoryRejected = true
            }
            assertTrue("Expected case-insensitive unique category index to reject insert", duplicateCategoryRejected)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
        }
    }

    @Test
    fun `room v3 to v4 migration seeds wallets and backfills accountId cleanly`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_v3_v4_room.db"
            context.deleteDatabase(dbName)

            val callback = object : SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `categories` (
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
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `people` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `phoneNote` TEXT NOT NULL,
                            `avatarColorArgb` INTEGER NOT NULL,
                            `isArchived` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `transactions` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `totalAmountPaise` INTEGER NOT NULL,
                            `mySharePaise` INTEGER NOT NULL,
                            `categoryId` INTEGER NOT NULL,
                            `timestampMillis` INTEGER NOT NULL,
                            `note` TEXT NOT NULL,
                            `paymentMethod` TEXT NOT NULL,
                            `isShared` INTEGER NOT NULL,
                            `paidByPersonId` INTEGER,
                            `isDeleted` INTEGER NOT NULL,
                            `deletedAt` INTEGER,
                            `updatedAt` INTEGER NOT NULL,
                            FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                            FOREIGN KEY(`paidByPersonId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_paidByPersonId` ON `transactions` (`paidByPersonId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestampMillis` ON `transactions` (`timestampMillis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isDeleted` ON `transactions` (`isDeleted`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `splits` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `transactionId` INTEGER NOT NULL,
                            `personId` INTEGER,
                            `sharePaise` INTEGER NOT NULL,
                            `splitMode` TEXT NOT NULL,
                            `percentageBasisPoints` INTEGER,
                            FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_personId` ON `splits` (`personId`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `ledger_entries` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `personId` INTEGER NOT NULL,
                            `amountPaise` INTEGER NOT NULL,
                            `entryType` TEXT NOT NULL,
                            `sourceTransactionId` INTEGER,
                            `timestampMillis` INTEGER NOT NULL,
                            `dueDateMillis` INTEGER,
                            `note` TEXT NOT NULL,
                            `isDeleted` INTEGER NOT NULL,
                            FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`sourceTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_personId` ON `ledger_entries` (`personId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_sourceTransactionId` ON `ledger_entries` (`sourceTransactionId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_timestampMillis` ON `ledger_entries` (`timestampMillis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_isDeleted` ON `ledger_entries` (`isDeleted`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `budgets` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `yearMonth` TEXT NOT NULL,
                            `categoryId` INTEGER,
                            `limitPaise` INTEGER NOT NULL,
                            FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_yearMonth_categoryId` ON `budgets` (`yearMonth`, `categoryId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")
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

                    db.execSQL("INSERT INTO categories (id, name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES (1, 'Food', 'food', 0, 1, 0, 0, 0)")
                    db.execSQL("INSERT INTO transactions (id, totalAmountPaise, mySharePaise, categoryId, timestampMillis, note, paymentMethod, isShared, isDeleted, updatedAt) VALUES (1, 15000, 15000, 1, 1000, 'Cash chai', 'Cash', 0, 0, 1000)")
                    db.execSQL("INSERT INTO transactions (id, totalAmountPaise, mySharePaise, categoryId, timestampMillis, note, paymentMethod, isShared, isDeleted, updatedAt) VALUES (2, 45000, 45000, 1, 2000, 'Card lunch', 'Card', 0, 0, 2000)")
                    db.execSQL("INSERT INTO money_received (id, amountPaise, source, paymentMethod, timestampMillis, note, isDeleted, updatedAt) VALUES (1, 500000, 'SALARY', 'UPI', 500, 'Salary', 0, 500)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }

            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(callback)
                    .build()
            )
            helper.writableDatabase.close()
            helper.close()

            val roomDb = androidx.room.Room.databaseBuilder(
                context,
                RupeeLedgerDatabase::class.java,
                dbName
            )
                .addMigrations(
                    RupeeLedgerDatabase.MIGRATION_1_2,
                    RupeeLedgerDatabase.MIGRATION_2_3,
                    RupeeLedgerDatabase.MIGRATION_3_4,
                    RupeeLedgerDatabase.MIGRATION_4_5
                )
                .build()
            try {
                val accounts = roomDb.accountDao().getAllSync()
                val cashId = accounts.first { it.type == com.example.data.db.AccountTypes.CASH }.id
                val cardId = accounts.first { it.type == com.example.data.db.AccountTypes.CARD }.id
                val upiId = accounts.first { it.type == com.example.data.db.AccountTypes.UPI_BANK }.id

                val txs = roomDb.transactionDao().getAllSync().associateBy { it.id }
                assertTrue(txs[1L]?.accountId == cashId)
                assertTrue(txs[2L]?.accountId == cardId)

                val inflows = roomDb.moneyReceivedDao().getAllSync()
                assertTrue(inflows.single().accountId == upiId)

                assertTrue(roomDb.accountTransferDao().getAllSync().isEmpty())
                assertTrue(roomDb.savingsGoalDao().getAllSync().isEmpty())
            } finally {
                roomDb.close()
                context.deleteDatabase(dbName)
            }
        }
    }

    @Test
    fun `room v4 to v5 migration preserves historical ledger_entries accountId as null`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "migration_v4_v5_room.db"
            context.deleteDatabase(dbName)

            val callback = object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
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
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `categories` (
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
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `people` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `phoneNote` TEXT NOT NULL,
                            `avatarColorArgb` INTEGER NOT NULL,
                            `isArchived` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `transactions` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `totalAmountPaise` INTEGER NOT NULL,
                            `mySharePaise` INTEGER NOT NULL,
                            `categoryId` INTEGER NOT NULL,
                            `timestampMillis` INTEGER NOT NULL,
                            `note` TEXT NOT NULL,
                            `paymentMethod` TEXT NOT NULL,
                            `isShared` INTEGER NOT NULL,
                            `paidByPersonId` INTEGER,
                            `isDeleted` INTEGER NOT NULL,
                            `deletedAt` INTEGER,
                            `updatedAt` INTEGER NOT NULL,
                            `accountId` INTEGER,
                            FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                            FOREIGN KEY(`paidByPersonId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_paidByPersonId` ON `transactions` (`paidByPersonId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_timestampMillis` ON `transactions` (`timestampMillis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_isDeleted` ON `transactions` (`isDeleted`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `splits` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `transactionId` INTEGER NOT NULL,
                            `personId` INTEGER,
                            `sharePaise` INTEGER NOT NULL,
                            `splitMode` TEXT NOT NULL,
                            `percentageBasisPoints` INTEGER,
                            FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_personId` ON `splits` (`personId`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `ledger_entries` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `personId` INTEGER NOT NULL,
                            `amountPaise` INTEGER NOT NULL,
                            `entryType` TEXT NOT NULL,
                            `sourceTransactionId` INTEGER,
                            `timestampMillis` INTEGER NOT NULL,
                            `dueDateMillis` INTEGER,
                            `note` TEXT NOT NULL,
                            `isDeleted` INTEGER NOT NULL,
                            FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                            FOREIGN KEY(`sourceTransactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_personId` ON `ledger_entries` (`personId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_sourceTransactionId` ON `ledger_entries` (`sourceTransactionId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_timestampMillis` ON `ledger_entries` (`timestampMillis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_entries_isDeleted` ON `ledger_entries` (`isDeleted`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `budgets` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `yearMonth` TEXT NOT NULL,
                            `categoryId` INTEGER,
                            `limitPaise` INTEGER NOT NULL,
                            FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_yearMonth_categoryId` ON `budgets` (`yearMonth`, `categoryId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")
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
                            `updatedAt` INTEGER NOT NULL,
                            `accountId` INTEGER
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_timestampMillis` ON `money_received` (`timestampMillis`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_source` ON `money_received` (`source`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_isDeleted` ON `money_received` (`isDeleted`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_money_received_accountId` ON `money_received` (`accountId`)")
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

                    db.execSQL("INSERT INTO accounts (id, name, type, openingBalancePaise, iconKey, colorArgb, isDefault, isArchived, sortOrder, createdAt) VALUES (1, 'UPI-1', 'UPI_BANK', 0, 'bank', 0, 1, 0, 1, 1000)")
                    db.execSQL("INSERT INTO people (id, name, phoneNote, avatarColorArgb, isArchived, createdAt) VALUES (1, 'Asha', '', 0, 0, 1000)")
                    db.execSQL("INSERT INTO ledger_entries (id, personId, amountPaise, entryType, sourceTransactionId, timestampMillis, dueDateMillis, note, isDeleted) VALUES (1, 1, 50000, 'LENT', NULL, 1000, NULL, 'Historical loan', 0)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }

            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(callback)
                    .build()
            )
            helper.writableDatabase.close()
            helper.close()

            val roomDb = androidx.room.Room.databaseBuilder(
                context,
                RupeeLedgerDatabase::class.java,
                dbName
            )
                .addMigrations(RupeeLedgerDatabase.MIGRATION_4_5)
                .build()
            try {
                val entry = roomDb.ledgerDao().getAllSync().single()
                assertTrue("Historical ledger entry accountId must stay NULL", entry.accountId == null)
                assertTrue(entry.amountPaise == 50000L)
                assertTrue(entry.note == "Historical loan")
            } finally {
                roomDb.close()
                context.deleteDatabase(dbName)
            }
        }
    }

    @Test
    fun `MainActivity launches cleanly under Robolectric`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(!activity.isFinishing)
            }
        }
    }
}
