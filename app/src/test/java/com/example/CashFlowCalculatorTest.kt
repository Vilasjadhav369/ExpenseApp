package com.example

import com.example.domain.CashFlowCalculator
import com.example.domain.ExpenseSpendRecord
import com.example.domain.MoneyReceivedRecord
import com.example.domain.MoneyReceivedSource
import com.example.domain.YearMonthKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CashFlowCalculatorTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 10): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
        }.timeInMillis
    }

    @Test
    fun `computes received minus myShare spent and source breakdown accurately`() {
        val month = YearMonthKey(2026, 11)
        val inflows = listOf(
            MoneyReceivedRecord(1L, 1_000_000L, MoneyReceivedSource.PARENTS, utcMillis(2026, 11, 2)), // ₹10,000
            MoneyReceivedRecord(2L, 250_000L, MoneyReceivedSource.STIPEND, utcMillis(2026, 11, 10)),  // ₹2,500
            MoneyReceivedRecord(3L, 250_000L, MoneyReceivedSource.PARENTS, utcMillis(2026, 11, 15)),  // ₹2,500
            // Soft-deleted & out-of-month entries must be ignored
            MoneyReceivedRecord(4L, 500_000L, MoneyReceivedSource.GIFT, utcMillis(2026, 11, 16), isDeleted = true),
            MoneyReceivedRecord(5L, 800_000L, MoneyReceivedSource.PARENTS, utcMillis(2026, 10, 31))
        )
        val expenses = listOf(
            // Personal expense ₹3,000
            ExpenseSpendRecord(1L, mySharePaise = 300_000L, totalAmountPaise = 300_000L, categoryId = 1L, timestampMillis = utcMillis(2026, 11, 5)),
            // Shared expense: paid ₹4,000 total, but my share is only ₹1,000
            ExpenseSpendRecord(2L, mySharePaise = 100_000L, totalAmountPaise = 400_000L, categoryId = 2L, timestampMillis = utcMillis(2026, 11, 8)),
            // Soft-deleted & prior month ignored
            ExpenseSpendRecord(3L, mySharePaise = 200_000L, totalAmountPaise = 200_000L, categoryId = 1L, timestampMillis = utcMillis(2026, 11, 9), isDeleted = true),
            ExpenseSpendRecord(4L, mySharePaise = 200_000L, totalAmountPaise = 200_000L, categoryId = 1L, timestampMillis = utcMillis(2026, 12, 1))
        )

        val result = CashFlowCalculator.calculateMonthlyCashFlow(
            yearMonth = month,
            inflows = inflows,
            expenses = expenses,
            timeZone = utc
        )

        assertEquals(1_500_000L, result.totalReceivedPaise) // ₹15,000
        assertEquals(400_000L, result.totalSpentPaise)      // ₹4,000 (myShare only)
        assertEquals(1_100_000L, result.remainingBalancePaise) // ₹11,000
        assertFalse(result.isDeficit)

        assertEquals(2, result.receivedBySource.size)
        assertEquals(MoneyReceivedSource.PARENTS, result.receivedBySource[0].source)
        assertEquals(1_250_000L, result.receivedBySource[0].amountPaise)
        assertEquals(8333, result.receivedBySource[0].shareBasisPoints) // 83.33%

        assertEquals(MoneyReceivedSource.STIPEND, result.receivedBySource[1].source)
        assertEquals(250_000L, result.receivedBySource[1].amountPaise)
        assertEquals(1666, result.receivedBySource[1].shareBasisPoints) // 16.66%
    }

    @Test
    fun `marks deficit when spending exceeds money received`() {
        val month = YearMonthKey(2026, 11)
        val inflows = listOf(
            MoneyReceivedRecord(1L, 500_000L, MoneyReceivedSource.ALLOWANCE, utcMillis(2026, 11, 1))
        )
        val expenses = listOf(
            ExpenseSpendRecord(1L, mySharePaise = 650_000L, totalAmountPaise = 650_000L, categoryId = 1L, timestampMillis = utcMillis(2026, 11, 12))
        )

        val result = CashFlowCalculator.calculateMonthlyCashFlow(month, inflows, expenses, utc)
        assertEquals(500_000L, result.totalReceivedPaise)
        assertEquals(650_000L, result.totalSpentPaise)
        assertEquals(-150_000L, result.remainingBalancePaise)
        assertTrue(result.isDeficit)
    }

    @Test
    fun `parses stored source strings safely with fallback to OTHER`() {
        assertEquals(MoneyReceivedSource.PARENTS, MoneyReceivedSource.fromStorage("PARENTS"))
        assertEquals(MoneyReceivedSource.REFUND, MoneyReceivedSource.fromStorage("refund"))
        assertEquals(MoneyReceivedSource.OTHER, MoneyReceivedSource.fromStorage("UNKNOWN_VALUE"))
        assertEquals(MoneyReceivedSource.OTHER, MoneyReceivedSource.fromStorage(null))
    }
}
