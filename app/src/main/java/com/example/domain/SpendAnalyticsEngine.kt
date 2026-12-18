package com.example.domain

import java.util.Calendar
import java.util.TimeZone

enum class SpendPaceStatus {
    NO_DATA,
    UNDER_PACE,
    ON_PACE,
    OVER_PACE
}

data class AnalyticsExpenseRecord(
    val id: Long,
    val mySharePaise: Long,
    val totalAmountPaise: Long,
    val categoryId: Long,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorArgb: Long,
    val timestampMillis: Long,
    val note: String,
    val paymentMethod: String,
    val isShared: Boolean,
    val isDeleted: Boolean = false
)

data class WeeklySpendBucket(
    val weekIndex: Int,
    val weekLabel: String,
    val dayRangeLabel: String,
    val spentPaise: Long,
    val txCount: Int,
    val shareBasisPoints: Int
)

data class PaymentMethodBreakdown(
    val method: String,
    val spentPaise: Long,
    val txCount: Int,
    val shareBasisPoints: Int
)

data class CategoryIncreaseHighlight(
    val categoryId: Long,
    val categoryName: String,
    val currentSpentPaise: Long,
    val previousSpentPaise: Long,
    val deltaPaise: Long
)

data class SpendPaceSummary(
    val yearMonth: YearMonthKey,
    val isCurrentMonth: Boolean,
    val totalSpentPaise: Long,
    val totalReceivedPaise: Long,
    val overallBudgetLimitPaise: Long,
    val txCount: Int,
    val elapsedDays: Int,
    val totalDaysInMonth: Int,
    val remainingDays: Int,
    val monthProgressPercent: Int,
    val anchorLabel: String?,
    val anchorLimitPaise: Long,
    val anchorUsedPercent: Int,
    val dailyAveragePaise: Long,
    val safeDailyAllowancePaise: Long?,
    val projectedMonthEndPaise: Long,
    val previousPeriodSpentPaise: Long,
    val monthOverMonthDeltaPaise: Long,
    val monthOverMonthDeltaPercent: Int?,
    val isSameDayToDateComparison: Boolean,
    val savingsRatePercent: Int?,
    val noSpendDaysCount: Int,
    val paceStatus: SpendPaceStatus
)

data class MonthInsightsSummary(
    val pace: SpendPaceSummary,
    val weeklyBuckets: List<WeeklySpendBucket>,
    val paymentBreakdown: List<PaymentMethodBreakdown>,
    val sharedSpentPaise: Long,
    val soloSpentPaise: Long,
    val peakDayOfWeekLabel: String?,
    val peakDayOfWeekSpentPaise: Long,
    val topCategoryIncrease: CategoryIncreaseHighlight?,
    val topExpenses: List<AnalyticsExpenseRecord>
)

/**
 * Pure 100% offline, on-device analytics engine for Daily Spend Pace,
 * Safe-to-Spend allowances, same-day-to-date MoM comparisons, weekly spend rhythm,
 * and payment method mixes. Uses strictly Long paise & integer basis points (zero Float/Double).
 */
object SpendAnalyticsEngine {

    fun calculateMonthInsights(
        yearMonth: YearMonthKey,
        expenses: List<AnalyticsExpenseRecord>,
        totalReceivedPaise: Long,
        overallBudgetLimitPaise: Long,
        referenceNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): MonthInsightsSummary {
        val nowMonth = YearMonthKey.fromEpochMillis(referenceNowMillis, timeZone)
        val isCurrentMonth = yearMonth == nowMonth
        val isFutureMonth = yearMonth > nowMonth

        val (monthStartMillis, monthEndExclMillis) = BudgetCalculator.monthBoundsMillis(yearMonth, timeZone)
        val totalDaysInMonth = daysInMonth(yearMonth, timeZone)

        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = referenceNowMillis }
        val elapsedDays = when {
            isFutureMonth -> 0
            isCurrentMonth -> nowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, totalDaysInMonth)
            else -> totalDaysInMonth
        }
        val remainingDays = (totalDaysInMonth - elapsedDays).coerceAtLeast(0)
        val monthProgressPercent = if (totalDaysInMonth > 0) {
            ((elapsedDays.toLong() * 100L) / totalDaysInMonth.toLong()).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val activeMonthExpenses = expenses.filter { tx ->
            !tx.isDeleted &&
                tx.mySharePaise > 0L &&
                tx.timestampMillis >= monthStartMillis &&
                tx.timestampMillis < monthEndExclMillis
        }

        val totalSpentPaise = activeMonthExpenses.sumOf { it.mySharePaise }
        val txCount = activeMonthExpenses.size

        // Same-day-to-date window for previous month when viewing current month, full month otherwise
        val prevMonth = yearMonth.minusMonths(1)
        val (prevStartMillis, prevFullEndExclMillis) = BudgetCalculator.monthBoundsMillis(prevMonth, timeZone)
        val prevDaysInMonth = daysInMonth(prevMonth, timeZone)
        val prevComparisonEndExclMillis = if (isCurrentMonth) {
            val compDays = elapsedDays.coerceIn(1, prevDaysInMonth)
            if (compDays >= prevDaysInMonth) {
                prevFullEndExclMillis
            } else {
                Calendar.getInstance(timeZone).apply {
                    timeInMillis = prevStartMillis
                    add(Calendar.DAY_OF_MONTH, compDays)
                }.timeInMillis
            }
        } else {
            prevFullEndExclMillis
        }

        val prevComparisonExpenses = expenses.filter { tx ->
            !tx.isDeleted &&
                tx.mySharePaise > 0L &&
                tx.timestampMillis >= prevStartMillis &&
                tx.timestampMillis < prevComparisonEndExclMillis
        }
        val prevPeriodSpentPaise = prevComparisonExpenses.sumOf { it.mySharePaise }

        val prevFullMonthSpentPaise = expenses
            .asSequence()
            .filter { tx ->
                !tx.isDeleted &&
                    tx.mySharePaise > 0L &&
                    tx.timestampMillis >= prevStartMillis &&
                    tx.timestampMillis < prevFullEndExclMillis
            }
            .sumOf { it.mySharePaise }

        val dailyAveragePaise = if (elapsedDays > 0) {
            totalSpentPaise / elapsedDays.toLong()
        } else {
            0L
        }

        val projectedMonthEndPaise = if (isCurrentMonth && elapsedDays > 0) {
            (totalSpentPaise * totalDaysInMonth.toLong()) / elapsedDays.toLong()
        } else {
            totalSpentPaise
        }

        val (anchorLabel, anchorLimitPaise) = when {
            overallBudgetLimitPaise > 0L -> "Budget" to overallBudgetLimitPaise
            totalReceivedPaise > 0L -> "Inflow" to totalReceivedPaise
            else -> null to 0L
        }

        val anchorUsedPercent = if (anchorLimitPaise > 0L) {
            ((totalSpentPaise * 100L) / anchorLimitPaise).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val safeDailyAllowancePaise = if (isCurrentMonth && anchorLimitPaise > 0L) {
            val divisor = if (remainingDays > 0) remainingDays.toLong() else 1L
            (anchorLimitPaise - totalSpentPaise) / divisor
        } else {
            null
        }

        val monthOverMonthDeltaPaise = totalSpentPaise - prevPeriodSpentPaise
        val monthOverMonthDeltaPercent = if (prevPeriodSpentPaise > 0L) {
            ((monthOverMonthDeltaPaise * 100L) / prevPeriodSpentPaise).toInt()
        } else {
            null
        }

        val savingsRatePercent = if (totalReceivedPaise > 0L) {
            (((totalReceivedPaise - totalSpentPaise) * 100L) / totalReceivedPaise).toInt()
        } else {
            null
        }

        // Count active spend days in elapsedDays
        val cal = Calendar.getInstance(timeZone)
        val daysWithSpend = HashSet<Int>()
        val dayOfWeekSums = LongArray(8) // 1 = Calendar.SUNDAY .. 7 = Calendar.SATURDAY
        val weekBucketsTotals = LongArray(5)
        val weekBucketsCounts = IntArray(5)

        activeMonthExpenses.forEach { tx ->
            cal.timeInMillis = tx.timestampMillis
            val dom = cal.get(Calendar.DAY_OF_MONTH)
            if (dom in 1..elapsedDays) {
                daysWithSpend.add(dom)
            }
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            if (dow in Calendar.SUNDAY..Calendar.SATURDAY) {
                dayOfWeekSums[dow] += tx.mySharePaise
            }
            val wIdx = ((dom - 1) / 7).coerceIn(0, 4)
            weekBucketsTotals[wIdx] += tx.mySharePaise
            weekBucketsCounts[wIdx] += 1
        }
        val noSpendDaysCount = (elapsedDays - daysWithSpend.size).coerceAtLeast(0)

        val paceStatus = when {
            isFutureMonth || (totalSpentPaise == 0L && anchorLimitPaise == 0L) -> SpendPaceStatus.NO_DATA
            anchorLimitPaise > 0L -> {
                when {
                    totalSpentPaise > anchorLimitPaise || anchorUsedPercent > monthProgressPercent + 10 ->
                        SpendPaceStatus.OVER_PACE
                    anchorUsedPercent + 5 < monthProgressPercent ->
                        SpendPaceStatus.UNDER_PACE
                    else -> SpendPaceStatus.ON_PACE
                }
            }
            prevFullMonthSpentPaise > 0L -> {
                when {
                    projectedMonthEndPaise > (prevFullMonthSpentPaise * 110L) / 100L ->
                        SpendPaceStatus.OVER_PACE
                    projectedMonthEndPaise < (prevFullMonthSpentPaise * 90L) / 100L ->
                        SpendPaceStatus.UNDER_PACE
                    else -> SpendPaceStatus.ON_PACE
                }
            }
            else -> SpendPaceStatus.ON_PACE
        }

        val pace = SpendPaceSummary(
            yearMonth = yearMonth,
            isCurrentMonth = isCurrentMonth,
            totalSpentPaise = totalSpentPaise,
            totalReceivedPaise = totalReceivedPaise,
            overallBudgetLimitPaise = overallBudgetLimitPaise,
            txCount = txCount,
            elapsedDays = elapsedDays,
            totalDaysInMonth = totalDaysInMonth,
            remainingDays = remainingDays,
            monthProgressPercent = monthProgressPercent,
            anchorLabel = anchorLabel,
            anchorLimitPaise = anchorLimitPaise,
            anchorUsedPercent = anchorUsedPercent,
            dailyAveragePaise = dailyAveragePaise,
            safeDailyAllowancePaise = safeDailyAllowancePaise,
            projectedMonthEndPaise = projectedMonthEndPaise,
            previousPeriodSpentPaise = prevPeriodSpentPaise,
            monthOverMonthDeltaPaise = monthOverMonthDeltaPaise,
            monthOverMonthDeltaPercent = monthOverMonthDeltaPercent,
            isSameDayToDateComparison = isCurrentMonth,
            savingsRatePercent = savingsRatePercent,
            noSpendDaysCount = noSpendDaysCount,
            paceStatus = paceStatus
        )

        val maxWeekCount = if (totalDaysInMonth > 28) 5 else 4
        val weeklyBuckets = (0 until maxWeekCount).map { idx ->
            val startDay = idx * 7 + 1
            val endDay = minOf((idx + 1) * 7, totalDaysInMonth)
            val spent = weekBucketsTotals[idx]
            val shareBp = if (totalSpentPaise > 0L) {
                ((spent * 10_000L) / totalSpentPaise).toInt()
            } else {
                0
            }
            WeeklySpendBucket(
                weekIndex = idx + 1,
                weekLabel = "W${idx + 1}",
                dayRangeLabel = if (startDay == endDay) "$startDay" else "$startDay–$endDay",
                spentPaise = spent,
                txCount = weekBucketsCounts[idx],
                shareBasisPoints = shareBp
            )
        }

        val paymentBreakdown = activeMonthExpenses
            .groupBy { it.paymentMethod.trim().ifEmpty { "Other" } }
            .map { (method, list) ->
                val sum = list.sumOf { it.mySharePaise }
                val shareBp = if (totalSpentPaise > 0L) {
                    ((sum * 10_000L) / totalSpentPaise).toInt()
                } else {
                    0
                }
                PaymentMethodBreakdown(
                    method = method,
                    spentPaise = sum,
                    txCount = list.size,
                    shareBasisPoints = shareBp
                )
            }
            .sortedWith(
                compareByDescending<PaymentMethodBreakdown> { it.spentPaise }
                    .thenBy { it.method }
            )

        var sharedSpentPaise = 0L
        var soloSpentPaise = 0L
        activeMonthExpenses.forEach { tx ->
            if (tx.isShared) sharedSpentPaise += tx.mySharePaise else soloSpentPaise += tx.mySharePaise
        }

        var peakDow = -1
        var peakDowSpent = 0L
        for (dow in Calendar.SUNDAY..Calendar.SATURDAY) {
            if (dayOfWeekSums[dow] > peakDowSpent) {
                peakDowSpent = dayOfWeekSums[dow]
                peakDow = dow
            }
        }
        val peakDayOfWeekLabel = if (peakDow != -1 && peakDowSpent > 0L) {
            pluralDayOfWeek(peakDow)
        } else {
            null
        }

        // Category increase vs previous comparison period
        val currentByCat = activeMonthExpenses.groupBy { it.categoryId }
        val prevByCat = prevComparisonExpenses
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.mySharePaise } }

        val topCategoryIncrease = currentByCat
            .mapNotNull { (catId, list) ->
                val curSum = list.sumOf { it.mySharePaise }
                val prevSum = prevByCat[catId] ?: 0L
                val delta = curSum - prevSum
                if (delta > 0L && prevSum > 0L) {
                    CategoryIncreaseHighlight(
                        categoryId = catId,
                        categoryName = list.first().categoryName,
                        currentSpentPaise = curSum,
                        previousSpentPaise = prevSum,
                        deltaPaise = delta
                    )
                } else {
                    null
                }
            }
            .maxByOrNull { it.deltaPaise }

        val topExpenses = activeMonthExpenses
            .sortedWith(
                compareByDescending<AnalyticsExpenseRecord> { it.mySharePaise }
                    .thenByDescending { it.timestampMillis }
            )
            .take(3)

        return MonthInsightsSummary(
            pace = pace,
            weeklyBuckets = weeklyBuckets,
            paymentBreakdown = paymentBreakdown,
            sharedSpentPaise = sharedSpentPaise,
            soloSpentPaise = soloSpentPaise,
            peakDayOfWeekLabel = peakDayOfWeekLabel,
            peakDayOfWeekSpentPaise = peakDowSpent,
            topCategoryIncrease = topCategoryIncrease,
            topExpenses = topExpenses
        )
    }

    private fun daysInMonth(yearMonth: YearMonthKey, timeZone: TimeZone): Int {
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    private fun pluralDayOfWeek(dayOfWeek: Int): String {
        return when (dayOfWeek) {
            Calendar.SUNDAY -> "Sundays"
            Calendar.MONDAY -> "Mondays"
            Calendar.TUESDAY -> "Tuesdays"
            Calendar.WEDNESDAY -> "Wednesdays"
            Calendar.THURSDAY -> "Thursdays"
            Calendar.FRIDAY -> "Fridays"
            Calendar.SATURDAY -> "Saturdays"
            else -> "Weekdays"
        }
    }
}
