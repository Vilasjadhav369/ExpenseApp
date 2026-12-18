package com.example.domain

import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * API-24-safe Year-Month value object (avoids java.time desugaring requirements).
 * [month] is 1..12 (January = 1, December = 12).
 */
data class YearMonthKey(
    val year: Int,
    val month: Int
) : Comparable<YearMonthKey> {
    init {
        require(month in 1..12) { "Month must be 1..12, got $month" }
    }

    fun toStorageString(): String = "%04d-%02d".format(Locale.US, year, month)

    fun plusMonths(delta: Int): YearMonthKey {
        val totalMonths = (year * 12) + (month - 1) + delta
        val newYear = Math.floorDiv(totalMonths, 12)
        val newMonth = Math.floorMod(totalMonths, 12) + 1
        return YearMonthKey(newYear, newMonth)
    }

    fun minusMonths(delta: Int): YearMonthKey = plusMonths(-delta)

    fun shortMonthLabel(): String {
        val shortNames = DateFormatSymbols(Locale.ENGLISH).shortMonths
        return shortNames.getOrElse(month - 1) { month.toString() }
    }

    fun displayTitle(): String {
        val fullNames = DateFormatSymbols(Locale.ENGLISH).months
        val name = fullNames.getOrElse(month - 1) { month.toString() }
        return "$name $year"
    }

    override fun compareTo(other: YearMonthKey): Int {
        return if (year != other.year) year.compareTo(other.year) else month.compareTo(other.month)
    }

    companion object {
        fun now(timeZone: TimeZone = TimeZone.getDefault()): YearMonthKey {
            val cal = Calendar.getInstance(timeZone)
            return YearMonthKey(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1
            )
        }

        fun fromEpochMillis(
            millis: Long,
            timeZone: TimeZone = TimeZone.getDefault()
        ): YearMonthKey {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
            return YearMonthKey(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1
            )
        }

        fun parse(raw: String): YearMonthKey {
            val parts = raw.split('-')
            require(parts.size == 2) { "Invalid yearMonth: $raw" }
            return YearMonthKey(parts[0].toInt(), parts[1].toInt())
        }
    }
}

enum class BudgetStatus {
    NO_BUDGET,
    ON_TRACK,
    WARNING,
    OVER_BUDGET
}

data class ExpenseSpendRecord(
    val id: Long,
    val mySharePaise: Long,
    val totalAmountPaise: Long,
    val categoryId: Long,
    val timestampMillis: Long,
    val isDeleted: Boolean = false
)

data class BudgetTargetRecord(
    val yearMonth: String,
    val categoryId: Long?,
    val limitPaise: Long
)

data class CategoryInfo(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorArgb: Long
)

data class BudgetProgress(
    val categoryId: Long?,
    val categoryName: String,
    val iconKey: String,
    val colorArgb: Long,
    val spentPaise: Long,
    val limitPaise: Long,
    val percentUsed: Int,
    val status: BudgetStatus
)

data class CategorySpendSlice(
    val categoryId: Long,
    val categoryName: String,
    val iconKey: String,
    val colorArgb: Long,
    val spentPaise: Long,
    val shareBasisPoints: Int
)

data class MonthlyBudgetSummary(
    val yearMonth: YearMonthKey,
    val totalSpentPaise: Long,
    val overallBudget: BudgetProgress,
    val categoryProgress: List<BudgetProgress>,
    val categorySlices: List<CategorySpendSlice>
)

data class MonthlyTrendPoint(
    val yearMonth: YearMonthKey,
    val shortLabel: String,
    val spentPaise: Long
)

/**
 * Pure domain calculator for monthly budgets and spending reports.
 * Strictly counts ONLY [ExpenseSpendRecord.mySharePaise] from non-deleted expenses
 * inside exact local-timezone month boundaries. Lent/borrowed entries are never included.
 */
object BudgetCalculator {

    const val WARNING_THRESHOLD_PERCENT = 80L

    fun monthBoundsMillis(
        yearMonth: YearMonthKey,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val startCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, yearMonth.year)
            set(Calendar.MONTH, yearMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nextMonth = yearMonth.plusMonths(1)
        val endCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(Calendar.YEAR, nextMonth.year)
            set(Calendar.MONTH, nextMonth.month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun evaluateStatus(spentPaise: Long, limitPaise: Long): BudgetStatus {
        if (limitPaise <= 0L) return BudgetStatus.NO_BUDGET
        if (spentPaise > limitPaise) return BudgetStatus.OVER_BUDGET
        if (spentPaise * 100L >= limitPaise * WARNING_THRESHOLD_PERCENT) {
            return BudgetStatus.WARNING
        }
        return BudgetStatus.ON_TRACK
    }

    fun computePercentUsed(spentPaise: Long, limitPaise: Long): Int {
        if (limitPaise <= 0L) return 0
        return ((spentPaise * 100L) / limitPaise).toInt()
    }

    fun calculateMonthlySummary(
        yearMonth: YearMonthKey,
        transactions: List<ExpenseSpendRecord>,
        budgets: List<BudgetTargetRecord>,
        categories: List<CategoryInfo>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): MonthlyBudgetSummary {
        val (startMillis, endExclusiveMillis) = monthBoundsMillis(yearMonth, timeZone)
        val monthKey = yearMonth.toStorageString()

        val activeMonthExpenses = transactions.filter { tx ->
            !tx.isDeleted &&
                tx.timestampMillis >= startMillis &&
                tx.timestampMillis < endExclusiveMillis &&
                tx.mySharePaise > 0L
        }

        val totalSpentPaise = activeMonthExpenses.sumOf { it.mySharePaise }
        val spentByCategory = activeMonthExpenses
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.mySharePaise } }

        val monthBudgets = budgets.filter { it.yearMonth == monthKey }
        val overallLimit = monthBudgets.firstOrNull { it.categoryId == null }?.limitPaise ?: 0L
        val categoryBudgetMap = monthBudgets
            .filter { it.categoryId != null }
            .associate { it.categoryId!! to it.limitPaise }

        val overallProgress = BudgetProgress(
            categoryId = null,
            categoryName = "Overall Monthly Budget",
            iconKey = "wallet",
            colorArgb = 0xFF0B6E4FL,
            spentPaise = totalSpentPaise,
            limitPaise = overallLimit,
            percentUsed = computePercentUsed(totalSpentPaise, overallLimit),
            status = evaluateStatus(totalSpentPaise, overallLimit)
        )

        val categoryProgress = categories.map { cat ->
            val spent = spentByCategory[cat.id] ?: 0L
            val limit = categoryBudgetMap[cat.id] ?: 0L
            BudgetProgress(
                categoryId = cat.id,
                categoryName = cat.name,
                iconKey = cat.iconKey,
                colorArgb = cat.colorArgb,
                spentPaise = spent,
                limitPaise = limit,
                percentUsed = computePercentUsed(spent, limit),
                status = evaluateStatus(spent, limit)
            )
        }.sortedWith(
            compareByDescending<BudgetProgress> { it.limitPaise > 0L }
                .thenByDescending { it.spentPaise }
                .thenBy { it.categoryName }
        )

        val categorySlices = categories.mapNotNull { cat ->
            val spent = spentByCategory[cat.id] ?: 0L
            if (spent <= 0L) null
            else {
                val shareBp = if (totalSpentPaise > 0L) {
                    ((spent * 10_000L) / totalSpentPaise).toInt()
                } else 0
                CategorySpendSlice(
                    categoryId = cat.id,
                    categoryName = cat.name,
                    iconKey = cat.iconKey,
                    colorArgb = cat.colorArgb,
                    spentPaise = spent,
                    shareBasisPoints = shareBp
                )
            }
        }.sortedByDescending { it.spentPaise }

        return MonthlyBudgetSummary(
            yearMonth = yearMonth,
            totalSpentPaise = totalSpentPaise,
            overallBudget = overallProgress,
            categoryProgress = categoryProgress,
            categorySlices = categorySlices
        )
    }

    fun calculateSixMonthTrend(
        endMonth: YearMonthKey,
        transactions: List<ExpenseSpendRecord>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<MonthlyTrendPoint> {
        return (5 downTo 0).map { offset ->
            val ym = endMonth.minusMonths(offset)
            val (start, endExcl) = monthBoundsMillis(ym, timeZone)
            val spent = transactions
                .asSequence()
                .filter { !it.isDeleted && it.timestampMillis >= start && it.timestampMillis < endExcl }
                .sumOf { it.mySharePaise }
            MonthlyTrendPoint(
                yearMonth = ym,
                shortLabel = ym.shortMonthLabel(),
                spentPaise = spent
            )
        }
    }
}
