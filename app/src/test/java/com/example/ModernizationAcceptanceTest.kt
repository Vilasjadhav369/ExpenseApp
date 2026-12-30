package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupPayload
import com.example.backup.BackupService
import com.example.backup.BackupValidationException
import com.example.backup.BackupValidator
import com.example.backup.PreImportSnapshotStore
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTypes
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.PersonEntity
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.repository.DatabaseSnapshot
import com.example.data.repository.LedgerRepository
import com.example.domain.AccountBalanceCalculator
import com.example.domain.CategoryInfo
import com.example.domain.LedgerEntryType
import com.example.domain.QuickAddParser
import com.example.domain.SplitMode
import com.example.domain.SplitParticipantInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModernizationAcceptanceTest {

    @Test
    fun `two UPI wallet 900 dinner flow preserves wallet link on note edit and isolates repayment income`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = RupeeLedgerDatabase.createInMemory(context)
            val repo = LedgerRepository(db)
            try {
                val catId = repo.addCategory("Food", "food", 0xFF0A7B52L)
                val upi1Id = repo.addAccount("UPI-1", AccountTypes.UPI_BANK, openingBalancePaise = 0L)
                val upi2Id = repo.addAccount("UPI-2", AccountTypes.UPI_BANK, openingBalancePaise = 200_000L) // ₹2,000
                val friendA = repo.addPerson("Friend A", "", 0xFF2E7D32L)
                val friendB = repo.addPerson("Friend B", "", 0xFF1565C0L)
                val now = 1_767_000_000_000L

                // Pay ₹900 dinner split 3 ways (Me + A + B = ₹300 each) from UPI-2
                val dinnerId = repo.saveSharedExpense(
                    totalAmountPaise = 90_000L,
                    categoryId = catId,
                    timestampMillis = now,
                    note = "Dinner",
                    paymentMethod = "UPI",
                    paidByPersonId = null,
                    splitMode = SplitMode.EQUAL,
                    participants = listOf(
                        SplitParticipantInput(personId = null),
                        SplitParticipantInput(personId = friendA),
                        SplitParticipantInput(personId = friendB)
                    ),
                    accountId = upi2Id
                )

                // Edit ONLY the dinner note without passing accountId; UPI-2 must be preserved.
                repo.saveSharedExpense(
                    existingId = dinnerId,
                    totalAmountPaise = 90_000L,
                    categoryId = catId,
                    timestampMillis = now,
                    note = "Team dinner at cafe",
                    paymentMethod = "UPI",
                    paidByPersonId = null,
                    splitMode = SplitMode.EQUAL,
                    participants = listOf(
                        SplitParticipantInput(personId = null),
                        SplitParticipantInput(personId = friendA),
                        SplitParticipantInput(personId = friendB)
                    ),
                    accountId = null
                )

                val editedTx = db.transactionDao().getById(dinnerId)
                assertNotNull(editedTx)
                assertEquals("Editing note must preserve UPI-2 accountId", upi2Id, editedTx?.accountId)
                assertEquals("Team dinner at cafe", editedTx?.note)
                assertEquals(30_000L, editedTx?.mySharePaise)

                // Friend A and Friend B each repay ₹300 into UPI-2
                repo.settleUp(friendA, settleAmountPaise = 30_000L, note = "A repaid", timestampMillis = now + 1000L, accountId = upi2Id)
                repo.settleUp(friendB, settleAmountPaise = 30_000L, note = "B repaid", timestampMillis = now + 2000L, accountId = upi2Id)

                val accounts = repo.observeActiveAccounts().first()
                val txs = repo.observeActiveTransactions().first()
                val inflows = repo.observeActiveMoneyReceived().first()
                val transfers = repo.observeActiveTransfers().first()
                val ledgerEntries = repo.observeAllActiveLedgerEntries().first()

                val balances = AccountBalanceCalculator.calculateBalances(
                    accounts = accounts,
                    transactions = txs,
                    moneyReceived = inflows,
                    transfers = transfers,
                    ledgerEntries = ledgerEntries
                ).associateBy { it.account.id }

                // Final assertions: UPI-2 = ₹1,700, UPI-1 = ₹0, personal spend = ₹300, IOUs = ₹0, repayment income = ₹0
                assertEquals(170_000L, balances[upi2Id]?.currentBalancePaise)
                assertEquals(0L, balances[upi1Id]?.currentBalancePaise)
                assertEquals(30_000L, txs.sumOf { it.mySharePaise })
                assertEquals(0L, repo.getPersonBalanceSync(friendA))
                assertEquals(0L, repo.getPersonBalanceSync(friendB))
                assertEquals(0L, inflows.sumOf { it.amountPaise })
                assertEquals(60_000L, balances[upi2Id]?.netIouMovementPaise)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `QuickAddParser handles Indian grouping currency priority and flags ambiguous numbers`() {
        val categories = listOf(
            CategoryInfo(1L, "Groceries", "shopping", 0xFF0A7B52L),
            CategoryInfo(2L, "Food", "food", 0xFF0A7B52L)
        )
        val accounts = listOf(
            AccountEntity(id = 10L, name = "UPI-2", type = AccountTypes.UPI_BANK, openingBalancePaise = 0L, iconKey = "bank", colorArgb = 0xFF0A7B52L)
        )

        val grouped = QuickAddParser.parse("₹1,250 groceries upi-2", categories, accounts)
        assertEquals(125_000L, grouped.amountPaise)
        assertEquals(1L, grouped.suggestedCategoryId)
        assertEquals(10L, grouped.suggestedAccountId)
        assertFalse(grouped.isAmbiguous)

        val prefixed = QuickAddParser.parse("2 coffees ₹180", categories, accounts)
        assertEquals(18_000L, prefixed.amountPaise)
        assertFalse(prefixed.isAmbiguous)

        val ambiguous = QuickAddParser.parse("2 coffees 180", categories, accounts)
        assertTrue(ambiguous.isAmbiguous)
        assertTrue(ambiguous.amountCandidatesPaise.contains(200L))
        assertTrue(ambiguous.amountCandidatesPaise.contains(18_000L))
    }

    @Test
    fun `backup v4 round trip preserves ledger accountId and rejects dangling wallet reference`() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = RupeeLedgerDatabase.createInMemory(context)
            val repo = LedgerRepository(db)
            val service = BackupService(repo)
            try {
                val upi2 = repo.addAccount("UPI-2", AccountTypes.UPI_BANK, 50_000L)
                val friend = repo.addPerson("Rohan", "", 0xFF0A7B52L)
                repo.addLentEntry(friend, 25_000L, "Train ticket", accountId = upi2)

                val encrypted = service.exportEncryptedJson("StrongPass123!")
                val validated = service.decryptAndValidate(encrypted, "StrongPass123!")
                assertEquals(4, validated.payload.schemaVersion)
                assertEquals(upi2, validated.payload.ledgerEntries.single().accountId)

                val broken = validated.payload.copy(
                    ledgerEntries = validated.payload.ledgerEntries.map { it.copy(accountId = 999L) }
                )
                var threw = false
                try {
                    BackupValidator.validateAndSummarize(broken)
                } catch (_: BackupValidationException) {
                    threw = true
                }
                assertTrue("Expected BackupValidationException for dangling ledgerEntries.accountId", threw)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `PreImportSnapshotStore persists across restart and enforces 7 day TTL`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "rl_undo_test_${System.nanoTime()}")
        try {
            val store1 = PreImportSnapshotStore(tempDir)
            val snapshot = DatabaseSnapshot(
                categories = listOf(CategoryEntity(id = 1L, name = "Food", iconKey = "food", colorArgb = 0xFF0A7B52L)),
                people = listOf(PersonEntity(id = 1L, name = "Maya", phoneNote = "", avatarColorArgb = 0L)),
                transactions = emptyList(),
                splits = emptyList(),
                ledgerEntries = listOf(
                    LedgerEntryEntity(
                        id = 1L,
                        personId = 1L,
                        amountPaise = 10_000L,
                        entryType = LedgerEntryType.LENT.name,
                        sourceTransactionId = null,
                        timestampMillis = 1_000L,
                        dueDateMillis = null,
                        note = "Saved",
                        accountId = null
                    )
                ),
                budgets = emptyList()
            )
            val createdAt = 1_767_000_000_000L
            store1.save(snapshot, createdAt)

            // Simulate fresh process instance reading back the saved snapshot
            val store2 = PreImportSnapshotStore(tempDir)
            val loaded = store2.load(nowMillis = createdAt + 1_000L)
            assertNotNull(loaded)
            assertEquals("Maya", loaded?.snapshot?.people?.single()?.name)
            assertEquals(10_000L, loaded?.snapshot?.ledgerEntries?.single()?.amountPaise)

            // Past 7-day TTL should expire and auto-clean
            val expired = store2.load(nowMillis = createdAt + PreImportSnapshotStore.DEFAULT_TTL_MILLIS + 10_000L)
            assertNull(expired)
            assertFalse(store2.hasValidSnapshot(nowMillis = createdAt + 1_000L))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
