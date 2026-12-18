package com.example

import com.example.domain.AnalyticsExpenseRecord
import com.example.domain.SpendAnalyticsEngine
import com.example.domain.SpendPaceStatus
import com.example.domain.YearMonthKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SpendAnalyticsEngineTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int = 12): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
        }.timeInMillis
    }

    private fun expense(
        id: Long,
        mySharePaise: Long,
        year: Int,
        month: Int,
        day: Int,
        catId: Long = 1L,
        catName: String = "Food",
        method: String = "UPI",
        isShared: Boolean = false,
        isDeleted: Boolean = false
    ) = AnalyticsExpenseRecord(
        id = id,
        mySharePaise = mySharePaise,
        totalAmountPaise = if (isShared) mySharePaise * 2 else mySharePaise,
        categoryId = catId,
        categoryName = catName,
        categoryIconKey = "restaurant",
        categoryColorArgb = 0xFFE07A5FL,
        timestampMillis = utcMillis(year, month, day),
        note = "$catName #$id",
        paymentMethod = method,
        isShared = isShared,
        isDeleted = isDeleted
    )

    @Test
    fun `computes current month daily pace safe allowance and same-day MoM comparison`() {
        val dec = YearMonthKey(2026, 12)
        // Reference: Dec 10, 2026 (elapsed = 10, totalDays = 31, remaining = 21)
        val nowMillis = utcMillis(2026, 12, 10, hour = 15)

        val expenses = listOf(
            // Dec 1..10 total = ₹3,000 (300,000 paise) across 2 active days (8 zero-spend days)
            expense(1L, 200_000L, 2026, 12, 2, catId = 1L, catName = "Food", method = "UPI"),
            expense(2L, 100_000L, 2026, 12, 8, catId = 2L, catName = "Transport", method = "Cash", isShared = true),
            // Soft-deleted ignored
            expense(3L, 500_000L, 2026, 12, 9, isDeleted = true),
            // Nov 1..10 total = ₹2,000 (should be included in same-day MoM)
            expense(4L, 150_000L, 2026, 11, 3, catId = 1L, catName = "Food"),
            expense(5L, 50_000L, 2026, 11, 10, catId = 2L, catName = "Transport"),
            // Nov 25 expense MUST NOT count in Dec 10 same-day-to-date MoM window!
            expense(6L, 900_000L, 2026, 11, 25, catId = 1L, catName = "Food")
        )

        val result = SpendAnalyticsEngine.calculateMonthInsights(
            yearMonth = dec,
            expenses = expenses,
            totalReceivedPaise = 1_000_000L, // ₹10,000
            overallBudgetLimitPaise = 930_000L, // ₹9,300
            referenceNowMillis = nowMillis,
            timeZone = utc
        )

        val pace = result.pace
        assertTrue(pace.isCurrentMonth)
        assertEquals(10, pace.elapsedDays)
        assertEquals(31, pace.totalDaysInMonth)
        assertEquals(21, pace.remainingDays)
        assertEquals(32, pace.monthProgressPercent) // 10*100/31
        assertEquals(300_000L, pace.totalSpentPaise) // ₹3,000
        assertEquals(30_000L, pace.dailyAveragePaise) // ₹300/day
        assertEquals(930_000L, pace.projectedMonthEndPaise) // 300k * 31 / 10
        assertEquals(30_000L, pace.safeDailyAllowancePaise) // (930k - 300k) / 21 = 30k
        assertEquals(8, pace.noSpendDaysCount)
        assertEquals(70, pace.savingsRatePercent) // (1,000k - 300k) * 100 / 1,000k

        // Same-day MoM: 300k vs 200k (+50%)
        assertTrue(pace.isSameDayToDateComparison)
        assertEquals(200_000L, pace.previousPeriodSpentPaise)
        assertEquals(100_000L, pace.monthOverMonthDeltaPaise)
        assertEquals(50, pace.monthOverMonthDeltaPercent)

        // Category increase: Food (200k - 150k = +50k) == Transport (100k - 50k = +50k)
        assertEquals(50_000L, result.topCategoryIncrease?.deltaPaise)
        // Payment & Shared mix
        assertEquals(2, result.paymentBreakdown.size)
        assertEquals("UPI", result.paymentBreakdown[0].method)
        assertEquals(100_000L, result.sharedSpentPaise)
        assertEquals(200_000L, result.soloSpentPaise)
    }

    @Test
    fun `handles historical leap february and weekly rhythm accurately`() {
        val febLeap = YearMonthKey(2024, 2) // 29 days -> 5 weekly buckets
        val nowInDec = utcMillis(2026, 12, 17)

        val expenses = listOf(
            expense(1L, 100_000L, 2024, 2, 1, method = "UPI"),
            expense(2L, 400_000L, 2024, 2, 29, method = "Card"),
            // Jan full month = ₹2,500
            expense(3L, 250_000L, 2024, 1, 28, method = "UPI")
        )

        val result = SpendAnalyticsEngine.calculateMonthInsights(
            yearMonth = febLeap,
            expenses = expenses,
            totalReceivedPaise = 0L,
            overallBudgetLimitPaise = 0L,
            referenceNowMillis = nowInDec,
            timeZone = utc
        )

        assertFalse(result.pace.isCurrentMonth)
        assertFalse(result.pace.isSameDayToDateComparison)
        assertEquals(29, result.pace.totalDaysInMonth)
        assertEquals(29, result.pace.elapsedDays)
        assertEquals(0, result.pace.remainingDays)
        assertNull(result.pace.safeDailyAllowancePaise)
        assertNull(result.pace.savingsRatePercent)
        assertEquals(250_000L, result.pace.previousPeriodSpentPaise)
        assertEquals(100, result.pace.monthOverMonthDeltaPercent)

        assertEquals(5, result.weeklyBuckets.size)
        assertEquals("1–7", result.weeklyBuckets[0].dayRangeLabel)
        assertEquals(100_000L, result.weeklyBuckets[0].spentPaise)
        assertEquals("29", result.weeklyBuckets[4].dayRangeLabel)
        assertEquals(400_000L, result.weeklyBuckets[4].spentPaise)

        assertEquals(2, result.topExpenses.size)
        assertEquals(400_000L, result.topExpenses[0].mySharePaise)
    }

    @Test
    fun `guards last day of month and marks fast pace when over budget`() {
        val dec = YearMonthKey(2026, 12)
        val lastDayMillis = utcMillis(2026, 12, 31, hour = 20)

        val expenses = listOf(
            expense(1L, 600_000L, 2026, 12, 15)
        )

        val result = SpendAnalyticsEngine.calculateMonthInsights(
            yearMonth = dec,
            expenses = expenses,
            totalReceivedPaise = 500_000L,
            overallBudgetLimitPaise = 400_000L,
            referenceNowMillis = lastDayMillis,
            timeZone = utc
        )

        assertEquals(SpendPaceStatus.OVER_PACE, result.pace.paceStatus)
        assertEquals(-200_000L, result.pace.safeDailyAllowancePaise) // Uses divisor=1 on last day
        assertEquals(150, result.pace.anchorUsedPercent)
    }
}
