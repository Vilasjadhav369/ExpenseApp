package com.example.domain

import java.util.Calendar
import java.util.TimeZone

data class CalendarDayTotal(
    val dayOfMonth: Int,
    val totalSpentPaise: Long,
    val expenseCount: Int
)

data class CalendarMonthGrid(
    val yearMonth: YearMonthKey,
    val firstDayOfWeekOffset: Int, // 0 = Sunday .. 6 = Saturday
    val daysInMonth: Int,
    val dayTotals: Map<Int, CalendarDayTotal>,
    val monthTotalPaise: Long,
    val maxDaySpendPaise: Long
)

/**
 * Pure integer-paise aggregator producing daily spending totals for the Expenses Calendar view.
 */
object CalendarAggregator {

    fun aggregateMonth(
        yearMonth: YearMonthKey,
        transactions: List<ExpenseSpendRecord>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): CalendarMonthGrid {
        val (startMillis, endExclusiveMillis) = BudgetCalculator.monthBoundsMillis(yearMonth, timeZone)
        val firstDayCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOffset = firstDayCal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        val daysInMonth = firstDayCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val sums = mutableMapOf<Int, Long>()
        val counts = mutableMapOf<Int, Int>()
        val cursor = Calendar.getInstance(timeZone)

        transactions.forEach { tx ->
            if (!tx.isDeleted &&
                tx.mySharePaise > 0L &&
                tx.timestampMillis >= startMillis &&
                tx.timestampMillis < endExclusiveMillis
            ) {
                cursor.timeInMillis = tx.timestampMillis
                val day = cursor.get(Calendar.DAY_OF_MONTH)
                sums[day] = (sums[day] ?: 0L) + tx.mySharePaise
                counts[day] = (counts[day] ?: 0) + 1
            }
        }

        val dayTotals = sums.mapValues { (day, sum) ->
            CalendarDayTotal(
                dayOfMonth = day,
                totalSpentPaise = sum,
                expenseCount = counts[day] ?: 0
            )
        }

        return CalendarMonthGrid(
            yearMonth = yearMonth,
            firstDayOfWeekOffset = firstDayOffset,
            daysInMonth = daysInMonth,
            dayTotals = dayTotals,
            monthTotalPaise = sums.values.sum(),
            maxDaySpendPaise = sums.values.maxOrNull() ?: 0L
        )
    }

    fun isSameLocalDay(
        epochMillis: Long,
        yearMonth: YearMonthKey,
        dayOfMonth: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        return cal.get(Calendar.YEAR) == yearMonth.year &&
            (cal.get(Calendar.MONTH) + 1) == yearMonth.month &&
            cal.get(Calendar.DAY_OF_MONTH) == dayOfMonth
    }
}
