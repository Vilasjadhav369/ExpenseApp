package com.example

import com.example.domain.ExpenseFilterCriteria
import com.example.domain.ExpenseFilterEngine
import com.example.domain.FilterableExpense
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseFilterEngineTest {

    private val sample = listOf(
        FilterableExpense(1, 50_000, 50_000, 1, "Food", 1_000L, "Swiggy dinner", "UPI", isShared = false),
        FilterableExpense(2, 120_000, 40_000, 1, "Food", 2_000L, "Team lunch", "Card", isShared = true),
        FilterableExpense(3, 25_000, 25_000, 2, "Transport", 3_000L, "Metro card", "Cash", isShared = false),
        FilterableExpense(4, 99_000, 99_000, 2, "Transport", 4_000L, "Deleted cab", "UPI", isShared = false, isDeleted = true)
    )

    @Test
    fun `excludes soft-deleted expenses by default`() {
        val result = ExpenseFilterEngine.filter(sample, ExpenseFilterCriteria())
        assertEquals(listOf(1L, 2L, 3L), result.map { it.id })
    }

    @Test
    fun `filters by query category date range amount and shared flag`() {
        val byQuery = ExpenseFilterEngine.filter(sample, ExpenseFilterCriteria(query = "metro"))
        assertEquals(listOf(3L), byQuery.map { it.id })

        val byCategoryAndShared = ExpenseFilterEngine.filter(
            sample,
            ExpenseFilterCriteria(categoryIds = setOf(1L), sharedOnly = true)
        )
        assertEquals(listOf(2L), byCategoryAndShared.map { it.id })

        val byAmountAndDate = ExpenseFilterEngine.filter(
            sample,
            ExpenseFilterCriteria(
                startDateMillis = 1_500L,
                endDateMillis = 3_500L,
                minAmountPaise = 30_000L,
                maxAmountPaise = 50_000L
            )
        )
        assertEquals(listOf(2L), byAmountAndDate.map { it.id })
    }
}
