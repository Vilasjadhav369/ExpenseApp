package com.example.domain

import java.util.TimeZone

/**
 * Built-in non-repayable inflow sources for Money Received.
 * Kept strictly isolated from People IOU debts so receiving money from parents
 * never creates a negative balance or debt entry.
 */
enum class MoneyReceivedSource(val displayLabel: String) {
    PARENTS("Parents"),
    ALLOWANCE("Allowance"),
    STIPEND("Stipend"),
    GIFT("Gift"),
    REFUND("Refund"),
    OTHER("Other");

    companion object {
        fun fromStorage(raw: String?): MoneyReceivedSource {
            if (raw.isNullOrBlank()) return OTHER
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: OTHER
        }
    }
}

data class MoneyReceivedRecord(
    val id: Long,
    val amountPaise: Long,
    val source: MoneyReceivedSource,
    val timestampMillis: Long,
    val isDeleted: Boolean = false
)

data class SourceInflowBreakdown(
    val source: MoneyReceivedSource,
    val amountPaise: Long,
    val shareBasisPoints: Int
)

data class MonthlyCashFlowSummary(
    val yearMonth: YearMonthKey,
    val totalReceivedPaise: Long,
    val totalSpentPaise: Long,
    val remainingBalancePaise: Long,
    val receivedBySource: List<SourceInflowBreakdown>
) {
    val isDeficit: Boolean get() = remainingBalancePaise < 0L
}

/**
 * Pure domain calculator for monthly Cash Flow (Received vs. My Share Spent).
 * Money is strictly Long paise (zero Float/Double).
 * Lending/borrowing entries are never included in inflows or spending.
 */
object CashFlowCalculator {

    fun calculateMonthlyCashFlow(
        yearMonth: YearMonthKey,
        inflows: List<MoneyReceivedRecord>,
        expenses: List<ExpenseSpendRecord>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): MonthlyCashFlowSummary {
        val (startMillis, endExclusiveMillis) = BudgetCalculator.monthBoundsMillis(yearMonth, timeZone)

        val activeInflows = inflows.filter { entry ->
            !entry.isDeleted &&
                entry.amountPaise > 0L &&
                entry.timestampMillis >= startMillis &&
                entry.timestampMillis < endExclusiveMillis
        }

        val activeExpenses = expenses.filter { tx ->
            !tx.isDeleted &&
                tx.mySharePaise > 0L &&
                tx.timestampMillis >= startMillis &&
                tx.timestampMillis < endExclusiveMillis
        }

        val totalReceivedPaise = activeInflows.sumOf { it.amountPaise }
        val totalSpentPaise = activeExpenses.sumOf { it.mySharePaise }
        val remainingBalancePaise = totalReceivedPaise - totalSpentPaise

        val receivedBySource = activeInflows
            .groupBy { it.source }
            .map { (source, list) ->
                val sum = list.sumOf { it.amountPaise }
                val shareBp = if (totalReceivedPaise > 0L) {
                    ((sum * 10_000L) / totalReceivedPaise).toInt()
                } else {
                    0
                }
                SourceInflowBreakdown(
                    source = source,
                    amountPaise = sum,
                    shareBasisPoints = shareBp
                )
            }
            .sortedWith(
                compareByDescending<SourceInflowBreakdown> { it.amountPaise }
                    .thenBy { it.source.ordinal }
            )

        return MonthlyCashFlowSummary(
            yearMonth = yearMonth,
            totalReceivedPaise = totalReceivedPaise,
            totalSpentPaise = totalSpentPaise,
            remainingBalancePaise = remainingBalancePaise,
            receivedBySource = receivedBySource
        )
    }
}
