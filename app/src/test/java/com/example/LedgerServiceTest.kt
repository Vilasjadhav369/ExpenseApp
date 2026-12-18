package com.example

import com.example.domain.LedgerEntryType
import com.example.domain.LedgerRecord
import com.example.domain.LedgerService
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerServiceTest {

    @Test
    fun `lend borrow partial repay overpay and delete follow signed ledger convention`() {
        val entries = mutableListOf<LedgerRecord>()

        // 1. Lend ₹1,000 -> person owes me (+100000 paise)
        val lent = LedgerService.lentSignedAmount(100_000L)
        assertEquals(100_000L, lent)
        entries.add(LedgerRecord(1, 1L, lent, LedgerEntryType.LENT, 1000L))
        assertEquals(100_000L, LedgerService.computeBalance(entries))

        // 2. Borrow ₹400 -> I owe them (-40000 paise), net balance +60000
        val borrowed = LedgerService.borrowedSignedAmount(40_000L)
        assertEquals(-40_000L, borrowed)
        entries.add(LedgerRecord(2, 1L, borrowed, LedgerEntryType.BORROWED, 2000L))
        assertEquals(60_000L, LedgerService.computeBalance(entries))

        // 3. Partial repayment of ₹250 -> balance drops to +35000
        val partialSettle = LedgerService.settlementSignedAmount(
            currentBalancePaise = LedgerService.computeBalance(entries),
            settleAmountPaise = 25_000L
        )
        assertEquals(-25_000L, partialSettle)
        entries.add(LedgerRecord(3, 1L, partialSettle, LedgerEntryType.SETTLEMENT, 3000L))
        assertEquals(35_000L, LedgerService.computeBalance(entries))

        // 4. Overpay ₹500 when they only owed ₹350 -> flips sign to -15000 (I now owe ₹150)
        val overpaySettle = LedgerService.settlementSignedAmount(
            currentBalancePaise = LedgerService.computeBalance(entries),
            settleAmountPaise = 50_000L
        )
        assertEquals(-50_000L, overpaySettle)
        entries.add(LedgerRecord(4, 1L, overpaySettle, LedgerEntryType.SETTLEMENT, 4000L))
        assertEquals(-15_000L, LedgerService.computeBalance(entries))

        // 5. Running history is newest-first with exact cumulative running balances
        val history = LedgerService.computeRunningHistory(entries)
        assertEquals(4, history.size)
        assertEquals(-15_000L, history[0].runningBalancePaise)
        assertEquals(35_000L, history[1].runningBalancePaise)
        assertEquals(60_000L, history[2].runningBalancePaise)
        assertEquals(100_000L, history[3].runningBalancePaise)

        // 6. Soft-deleting the overpay entry restores balance back to +35000
        entries[3] = entries[3].copy(isDeleted = true)
        assertEquals(35_000L, LedgerService.computeBalance(entries))
    }

    @Test
    fun `overpaying when I owe someone flips balance positive so they owe me`() {
        val settleDelta = LedgerService.settlementSignedAmount(
            currentBalancePaise = -20_000L, // I owe ₹200
            settleAmountPaise = 30_000L     // I pay ₹300
        )
        assertEquals(30_000L, settleDelta)
        assertEquals(10_000L, -20_000L + settleDelta) // They now owe me ₹100
    }

    @Test
    fun `summarizeNetBalances aggregates owed to me and I owe separately`() {
        val summary = LedgerService.summarizeNetBalances(
            mapOf(1L to 50_000L, 2L to -20_000L, 3L to 10_000L, 4L to 0L)
        )
        assertEquals(60_000L, summary.totalOwedToMePaise)
        assertEquals(20_000L, summary.totalIOwePaise)
        assertEquals(40_000L, summary.netBalancePaise)
    }
}
