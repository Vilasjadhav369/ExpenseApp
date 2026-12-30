package com.example.domain

import java.util.Calendar
import java.util.TimeZone

data class StreakAndSavingsSummary(
    val currentZeroSpendStreakDays: Int,
    val bestZeroSpendStreakInMonth: Int,
    val zeroSpendDaysInMonth: Int,
    val elapsedDaysInMonth: Int,
    val savedPaise: Long,
    val savingsRatePercent: Int
)

/**
 * Pure integer-paise calculator for zero-spend day streaks and monthly savings rate.
 * Uses local calendar day keys (YYYYMMDD integer) to avoid DST drift and java.time issues on API 24+.
 */
object StreakCalculator {

    private val defaultIstZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    fun calculate(
        yearMonth: YearMonthKey,
        transactions: List<ExpenseSpendRecord>,
        totalReceivedPaise: Long,
        totalSpentPaise: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = defaultIstZone
    ): StreakAndSavingsSummary {
        val activeSpendDays = mutableSetOf<Int>()
        transactions.forEach { tx ->
            if (!tx.isDeleted && tx.mySharePaise > 0L) {
                activeSpendDays.add(dayKey(tx.timestampMillis, timeZone))
            }
        }

        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val currentMonth = YearMonthKey(nowCal.get(Calendar.YEAR), nowCal.get(Calendar.MONTH) + 1)

        val monthStartCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = monthStartCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val elapsedDays = when {
            yearMonth == currentMonth -> nowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth)
            yearMonth < currentMonth -> daysInMonth
            else -> 0
        }

        var zeroSpendCount = 0
        var bestRun = 0
        var running = 0
        for (day in 1..elapsedDays) {
            val key = yearMonth.year * 10_000 + yearMonth.month * 100 + day
            if (key !in activeSpendDays) {
                zeroSpendCount++
                running++
                if (running > bestRun) bestRun = running
            } else {
                running = 0
            }
        }

        // Current streak counts backwards from today (only meaningful if there is at least some history,
        // otherwise returns consecutive zero-spend days in the current elapsed month up to today).
        val currentStreak = if (yearMonth == currentMonth) {
            var streak = 0
            val cursor = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMillis
            }
            val floor = if (transactions.any { !it.isDeleted && it.mySharePaise > 0L }) {
                transactions
                    .filter { !it.isDeleted && it.mySharePaise > 0L }
                    .minOf { dayKey(it.timestampMillis, timeZone) }
            } else {
                yearMonth.year * 10_000 + yearMonth.month * 100 + 1
            }

            var guard = 0
            while (guard < 366) {
                val key = cursor.get(Calendar.YEAR) * 10_000 +
                    (cursor.get(Calendar.MONTH) + 1) * 100 +
                    cursor.get(Calendar.DAY_OF_MONTH)
                if (key < floor) break
                if (key !in activeSpendDays) {
                    streak++
                } else {
                    break
                }
                cursor.add(Calendar.DAY_OF_YEAR, -1)
                guard++
            }
            streak
        } else {
            running
        }

        val savedPaise = totalReceivedPaise - totalSpentPaise
        val savingsRatePercent = if (totalReceivedPaise > 0L) {
            ((savedPaise * 100L) / totalReceivedPaise).toInt().coerceIn(-999, 100)
        } else {
            0
        }

        return StreakAndSavingsSummary(
            currentZeroSpendStreakDays = currentStreak,
            bestZeroSpendStreakInMonth = bestRun,
            zeroSpendDaysInMonth = zeroSpendCount,
            elapsedDaysInMonth = elapsedDays,
            savedPaise = savedPaise,
            savingsRatePercent = savingsRatePercent
        )
    }

    fun dayKey(epochMillis: Long, timeZone: TimeZone = defaultIstZone): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        return cal.get(Calendar.YEAR) * 10_000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }
}
