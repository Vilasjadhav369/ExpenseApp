package com.example

import com.example.domain.BudgetCalculator
import com.example.domain.BudgetStatus
import com.example.domain.BudgetTargetRecord
import com.example.domain.CategoryInfo
import com.example.domain.ExpenseSpendRecord
import com.example.domain.YearMonthKey
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BudgetCalculatorTest {

    @Test
    fun `budget uses strictly mySharePaise and evaluates 80 percent warning and over-budget`() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val ym = YearMonthKey(2026, 11)
        val midNov = Calendar.getInstance(ist).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 15, 12, 0, 0)
        }.timeInMillis

        val categories = listOf(
            CategoryInfo(1L, "Food", "restaurant", 0xFFE07A5FL),
            CategoryInfo(2L, "Rent", "home", 0xFF0B6E4FL)
        )

        // Shared bill total ₹3,000, but MY share is ₹1,000; plus deleted expense ₹5,000 ignored
        val expenses = listOf(
            ExpenseSpendRecord(1L, mySharePaise = 100_000L, totalAmountPaise = 300_000L, categoryId = 1L, timestampMillis = midNov),
            ExpenseSpendRecord(2L, mySharePaise = 80_000L, totalAmountPaise = 80_000L, categoryId = 2L, timestampMillis = midNov),
            ExpenseSpendRecord(3L, mySharePaise = 500_000L, totalAmountPaise = 500_000L, categoryId = 1L, timestampMillis = midNov, isDeleted = true)
        )

        val budgets = listOf(
            BudgetTargetRecord("2026-11", categoryId = null, limitPaise = 200_000L), // ₹2,000 overall -> spent ₹1,800 (90% WARNING)
            BudgetTargetRecord("2026-11", categoryId = 1L, limitPaise = 90_000L),    // ₹900 Food -> spent ₹1,000 (OVER_BUDGET)
            BudgetTargetRecord("2026-11", categoryId = 2L, limitPaise = 100_000L)    // ₹1,000 Rent -> spent ₹800 (80% WARNING)
        )

        val summary = BudgetCalculator.calculateMonthlySummary(ym, expenses, budgets, categories, ist)

        assertEquals(180_000L, summary.totalSpentPaise)
        assertEquals(90, summary.overallBudget.percentUsed)
        assertEquals(BudgetStatus.WARNING, summary.overallBudget.status)

        val foodProgress = summary.categoryProgress.first { it.categoryId == 1L }
        assertEquals(100_000L, foodProgress.spentPaise)
        assertEquals(BudgetStatus.OVER_BUDGET, foodProgress.status)

        val rentProgress = summary.categoryProgress.first { it.categoryId == 2L }
        assertEquals(80, rentProgress.percentUsed)
        assertEquals(BudgetStatus.WARNING, rentProgress.status)
    }

    @Test
    fun `month boundaries respect timezone offsets accurately`() {
        val utc = TimeZone.getTimeZone("UTC")
        val ist = TimeZone.getTimeZone("Asia/Kolkata") // UTC+05:30

        // 2026-03-31 20:00:00 UTC == 2026-04-01 01:30:00 IST
        val boundaryInstant = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.MARCH, 31, 20, 0, 0)
        }.timeInMillis

        val tx = listOf(
            ExpenseSpendRecord(1L, mySharePaise = 50_000L, totalAmountPaise = 50_000L, categoryId = 1L, timestampMillis = boundaryInstant)
        )
        val cats = listOf(CategoryInfo(1L, "Food", "restaurant", 0xFFE07A5FL))

        val marchUtc = BudgetCalculator.calculateMonthlySummary(YearMonthKey(2026, 3), tx, emptyList(), cats, utc)
        val aprilUtc = BudgetCalculator.calculateMonthlySummary(YearMonthKey(2026, 4), tx, emptyList(), cats, utc)
        assertEquals(50_000L, marchUtc.totalSpentPaise)
        assertEquals(0L, aprilUtc.totalSpentPaise)

        val marchIst = BudgetCalculator.calculateMonthlySummary(YearMonthKey(2026, 3), tx, emptyList(), cats, ist)
        val aprilIst = BudgetCalculator.calculateMonthlySummary(YearMonthKey(2026, 4), tx, emptyList(), cats, ist)
        assertEquals(0L, marchIst.totalSpentPaise)
        assertEquals(50_000L, aprilIst.totalSpentPaise)
    }

    @Test
    fun `six month trend spans 6 consecutive months`() {
        val utc = TimeZone.getTimeZone("UTC")
        val endMonth = YearMonthKey(2026, 6)
        val janTs = BudgetCalculator.monthBoundsMillis(YearMonthKey(2026, 1), utc).first + 1000L
        val junTs = BudgetCalculator.monthBoundsMillis(YearMonthKey(2026, 6), utc).first + 1000L

        val txs = listOf(
            ExpenseSpendRecord(1L, 12_000L, 12_000L, 1L, janTs),
            ExpenseSpendRecord(2L, 34_000L, 34_000L, 1L, junTs)
        )

        val trend = BudgetCalculator.calculateSixMonthTrend(endMonth, txs, utc)
        assertEquals(6, trend.size)
        assertEquals(YearMonthKey(2026, 1), trend.first().yearMonth)
        assertEquals(12_000L, trend.first().spentPaise)
        assertEquals(YearMonthKey(2026, 6), trend.last().yearMonth)
        assertEquals(34_000L, trend.last().spentPaise)
    }
}
