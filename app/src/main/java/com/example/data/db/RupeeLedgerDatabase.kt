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
        PersonEntity::class,
        TransactionEntity::class,
        SplitEntity::class,
        LedgerEntryEntity::class,
        BudgetEntity::class,
        MoneyReceivedEntity::class,
        RecurringRuleEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class RupeeLedgerDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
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
    }

    companion object {
        private const val DB_NAME = "rupee_ledger.db"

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

        fun create(context: Context): RupeeLedgerDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                RupeeLedgerDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(seedCallback())
                .build()
        }

        fun createInMemory(context: Context): RupeeLedgerDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                RupeeLedgerDatabase::class.java
            )
                .allowMainThreadQueries()
                .addMigrations(MIGRATION_1_2)
                .addCallback(seedCallback())
                .build()
        }

        private fun seedCallback(): Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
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
            }
        }
    }
}
