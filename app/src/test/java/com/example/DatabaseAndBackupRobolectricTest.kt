package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupDecryptionException
import com.example.backup.BackupService
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.repository.LedgerRepository
import com.example.domain.SplitMode
import com.example.domain.SplitParticipantInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseAndBackupRobolectricTest {

    private lateinit var db: RupeeLedgerDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var backupService: BackupService

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = RupeeLedgerDatabase.createInMemory(context)
        repository = LedgerRepository(db)
        backupService = BackupService(repository)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `default 8 categories are seeded on database creation`() = runTest {
        repository.ensureSeeded()
        val categories = repository.observeActiveCategories().first()
        assertEquals(8, categories.size)
        val names = categories.map { it.name }.toSet()
        assertEquals(
            setOf("Food", "Transport", "Rent", "Bills", "Shopping", "Health", "Entertainment", "Other"),
            names
        )
    }

    @Test
    fun `shared expense edit changing participants and soft delete rewrite ledger atomically`() = runTest {
        repository.ensureSeeded()
        val foodId = repository.observeActiveCategories().first().first { it.name == "Food" }.id
        val aliceId = repository.addPerson("Alice", "", 0xFF0B6E4FL)
        val bobId = repository.addPerson("Bob", "", 0xFF3D7A9EL)
        val charlieId = repository.addPerson("Charlie", "", 0xFFE07A5FL)

        // 1. I paid ₹100 split equally between Me, Alice, Bob -> Alice +3333, Bob +3333
        val txId = repository.saveSharedExpense(
            totalAmountPaise = 10_000L,
            categoryId = foodId,
            timestampMillis = 1_700_000_000_000L,
            note = "Dinner",
            paymentMethod = "UPI",
            paidByPersonId = null,
            splitMode = SplitMode.EQUAL,
            participants = listOf(
                SplitParticipantInput(null),
                SplitParticipantInput(aliceId),
                SplitParticipantInput(bobId)
            )
        )
        assertEquals(3_333L, repository.getPersonBalanceSync(aliceId))
        assertEquals(3_333L, repository.getPersonBalanceSync(bobId))
        assertEquals(0L, repository.getPersonBalanceSync(charlieId))

        // 2. Edit shared expense: remove Bob, add Charlie, exact split ₹100 -> Me ₹40, Alice ₹35, Charlie ₹25
        repository.saveSharedExpense(
            existingId = txId,
            totalAmountPaise = 10_000L,
            categoryId = foodId,
            timestampMillis = 1_700_000_000_000L,
            note = "Dinner edited",
            paymentMethod = "UPI",
            paidByPersonId = null,
            splitMode = SplitMode.EXACT,
            participants = listOf(
                SplitParticipantInput(null, exactPaise = 4_000L),
                SplitParticipantInput(aliceId, exactPaise = 3_500L),
                SplitParticipantInput(charlieId, exactPaise = 2_500L)
            )
        )
        assertEquals(3_500L, repository.getPersonBalanceSync(aliceId))
        assertEquals(0L, repository.getPersonBalanceSync(bobId))
        assertEquals(2_500L, repository.getPersonBalanceSync(charlieId))

        // 3. Soft-delete removes both expense and linked ledger balances
        repository.softDeleteExpense(txId)
        assertEquals(0L, repository.getPersonBalanceSync(aliceId))
        assertEquals(0L, repository.getPersonBalanceSync(charlieId))
        assertTrue(repository.observeActiveTransactions().first().isEmpty())

        // 4. Undo restore brings both back
        repository.restoreExpense(txId)
        assertEquals(3_500L, repository.getPersonBalanceSync(aliceId))
        assertEquals(2_500L, repository.getPersonBalanceSync(charlieId))
    }

    @Test
    fun `encrypted backup round trip export wipe import restores identical database`() = runTest {
        repository.ensureSeeded()
        val categories = repository.observeActiveCategories().first()
        val foodId = categories.first { it.name == "Food" }.id
        val rentId = categories.first { it.name == "Rent" }.id

        val personId = repository.addPerson("Rohan", "9876543210", 0xFF0B6E4FL)
        repository.savePersonalExpense(
            amountPaise = 45_000L,
            categoryId = foodId,
            timestampMillis = 1_730_000_000_000L,
            note = "Groceries",
            paymentMethod = "UPI"
        )
        repository.saveSharedExpense(
            totalAmountPaise = 100_000L,
            categoryId = rentId,
            timestampMillis = 1_730_100_000_000L,
            note = "Flat utilities",
            paymentMethod = "Bank",
            paidByPersonId = null,
            splitMode = SplitMode.EQUAL,
            participants = listOf(SplitParticipantInput(null), SplitParticipantInput(personId))
        )
        repository.addLentEntry(personId, 20_000L, "Cab fare")
        repository.saveBudget("2026-11", null, 500_000L)
        repository.saveBudget("2026-11", foodId, 150_000L)

        val beforeSnapshot = repository.exportSnapshot()

        // Export encrypted JSON
        val encrypted = backupService.exportEncryptedJson("StrongPass#2026")
        assertTrue(!encrypted.contains("Groceries"))
        assertTrue(!encrypted.contains("Rohan"))

        // Verify CSV export includes non-deleted transactions
        val csv = backupService.exportTransactionsCsv()
        assertTrue(csv.contains("Groceries"))
        assertTrue(csv.contains("Flat utilities"))

        // Wipe database completely
        repository.wipeAllData()
        val emptySnapshot = repository.exportSnapshot()
        assertTrue(emptySnapshot.categories.isEmpty())
        assertTrue(emptySnapshot.people.isEmpty())
        assertTrue(emptySnapshot.transactions.isEmpty())

        // Wrong password fails cleanly without modifying DB
        var failedWithWrongPassword = false
        try {
            backupService.importEncryptedJson(encrypted, "WrongPassword")
        } catch (_: BackupDecryptionException) {
            failedWithWrongPassword = true
        }
        assertTrue(failedWithWrongPassword)
        assertTrue(repository.exportSnapshot().transactions.isEmpty())

        // Import with correct password restores identical snapshot
        backupService.importEncryptedJson(encrypted, "StrongPass#2026")
        val afterSnapshot = repository.exportSnapshot()

        assertEquals(beforeSnapshot.categories, afterSnapshot.categories)
        assertEquals(beforeSnapshot.people, afterSnapshot.people)
        assertEquals(beforeSnapshot.transactions, afterSnapshot.transactions)
        assertEquals(beforeSnapshot.splits, afterSnapshot.splits)
        assertEquals(beforeSnapshot.ledgerEntries, afterSnapshot.ledgerEntries)
        assertEquals(beforeSnapshot.budgets, afterSnapshot.budgets)
    }

    @Test
    fun `money received stays isolated from people IOUs and recurring rules log and advance atomically`() = runTest {
        repository.ensureSeeded()
        val rentId = repository.observeActiveCategories().first().first { it.name == "Rent" }.id
        val friendId = repository.addPerson("Kabir", "", 0xFF0B6E4FL)

        // Log money from parents — must NOT create any person ledger entry or expense
        val inflowId = repository.saveMoneyReceived(
            amountPaise = 1_200_000L,
            source = com.example.domain.MoneyReceivedSource.PARENTS,
            paymentMethod = "UPI",
            timestampMillis = 1_762_000_000_000L,
            note = "Papa monthly UPI"
        )
        assertTrue(inflowId > 0L)
        assertEquals(0L, repository.getPersonBalanceSync(friendId))
        assertTrue(repository.observeActiveTransactions().first().isEmpty())
        assertEquals(1, repository.observeActiveMoneyReceived().first().size)

        // Create a due recurring allowance rule and log it atomically
        val dueNow = 1_762_000_000_000L
        val allowanceRuleId = repository.saveRecurringRule(
            ruleType = com.example.domain.RecurringRuleType.MONEY_RECEIVED,
            title = "Parents Allowance",
            amountPaise = 1_000_000L,
            categoryId = null,
            incomeSource = com.example.domain.MoneyReceivedSource.PARENTS,
            paymentMethod = "UPI",
            cadence = com.example.domain.RecurringCadence.MONTHLY,
            dayOfMonth = 5,
            dayOfWeek = null,
            nextDueMillis = dueNow,
            note = "Monthly support"
        )
        val loggedInflowId = repository.logDueRecurringRuleNow(allowanceRuleId, nowMillis = dueNow)
        assertTrue(loggedInflowId != null && loggedInflowId > 0L)
        assertEquals(2, repository.observeActiveMoneyReceived().first().size)
        val updatedAllowanceRule = repository.getRecurringRuleById(allowanceRuleId)!!
        assertTrue(updatedAllowanceRule.nextDueMillis > dueNow)

        // Create a due recurring expense rule, log it, and verify expense created & rule advanced
        val rentRuleId = repository.saveRecurringRule(
            ruleType = com.example.domain.RecurringRuleType.EXPENSE,
            title = "Hostel Rent",
            amountPaise = 650_000L,
            categoryId = rentId,
            incomeSource = null,
            paymentMethod = "Bank",
            cadence = com.example.domain.RecurringCadence.MONTHLY,
            dayOfMonth = 1,
            dayOfWeek = null,
            nextDueMillis = dueNow,
            note = "Room rent"
        )
        val loggedExpenseId = repository.logDueRecurringRuleNow(rentRuleId, nowMillis = dueNow)
        assertTrue(loggedExpenseId != null && loggedExpenseId > 0L)
        assertEquals(1, repository.observeActiveTransactions().first().size)

        // Verify Money Received CSV export and v2 encrypted backup round-trip
        val receivedCsv = backupService.exportMoneyReceivedCsv()
        assertTrue(receivedCsv.contains("Papa monthly UPI"))
        assertTrue(receivedCsv.contains("Parents"))

        val before = repository.exportSnapshot()
        val encryptedV2 = backupService.exportEncryptedJson("SecurePass#2")
        repository.wipeAllData()
        backupService.importEncryptedJson(encryptedV2, "SecurePass#2")
        val after = repository.exportSnapshot()
        assertEquals(before.moneyReceived, after.moneyReceived)
        assertEquals(before.recurringRules, after.recurringRules)
    }
}

