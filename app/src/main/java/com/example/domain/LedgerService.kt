package com.example.domain

enum class LedgerEntryType {
    LENT,
    BORROWED,
    SHARED_EXPENSE,
    SETTLEMENT
}

data class LedgerRecord(
    val id: Long,
    val personId: Long,
    val amountPaise: Long,
    val entryType: LedgerEntryType,
    val timestampMillis: Long,
    val dueDateMillis: Long? = null,
    val note: String = "",
    val sourceTransactionId: Long? = null,
    val isDeleted: Boolean = false
)

data class RunningLedgerItem(
    val record: LedgerRecord,
    val runningBalancePaise: Long
)

data class NetLedgerSummary(
    val totalOwedToMePaise: Long,
    val totalIOwePaise: Long,
    val netBalancePaise: Long
)

/**
 * Pure domain rules for the signed personal ledger.
 * Sign convention:
 *  - Positive (+) = person owes me
 *  - Negative (-) = I owe person
 * Person balance is ALWAYS SUM(active entries). Never stored separately.
 */
object LedgerService {

    fun computeBalance(entries: List<LedgerRecord>): Long {
        return entries.asSequence()
            .filter { !it.isDeleted }
            .sumOf { it.amountPaise }
    }

    fun computeRunningHistory(entries: List<LedgerRecord>): List<RunningLedgerItem> {
        val chronological = entries
            .filter { !it.isDeleted }
            .sortedWith(compareBy<LedgerRecord> { it.timestampMillis }.thenBy { it.id })

        var running = 0L
        val forward = chronological.map { record ->
            running += record.amountPaise
            RunningLedgerItem(record = record, runningBalancePaise = running)
        }
        return forward.reversed()
    }

    fun lentSignedAmount(amountPaise: Long): Long {
        require(amountPaise > 0L) { "Lent amount must be positive." }
        return amountPaise
    }

    fun borrowedSignedAmount(amountPaise: Long): Long {
        require(amountPaise > 0L) { "Borrowed amount must be positive." }
        return -amountPaise
    }

    /**
     * Computes the signed ledger delta for a settlement of [settleAmountPaise].
     * - If currentBalance > 0 (person owes me), they pay me -> negative delta (-settleAmountPaise).
     *   If settleAmountPaise > currentBalance, the resulting sum flips negative (I now owe them the overpayment).
     * - If currentBalance < 0 (I owe person), I pay them -> positive delta (+settleAmountPaise).
     *   If settleAmountPaise > |currentBalance|, the resulting sum flips positive (they now owe me the overpayment).
     * - If currentBalance == 0, [iPaidThem] decides direction (+ if I paid them, - if they paid me).
     */
    fun settlementSignedAmount(
        currentBalancePaise: Long,
        settleAmountPaise: Long,
        iPaidThemWhenZero: Boolean = true
    ): Long {
        require(settleAmountPaise > 0L) { "Settlement amount must be positive." }
        return when {
            currentBalancePaise > 0L -> -settleAmountPaise
            currentBalancePaise < 0L -> settleAmountPaise
            iPaidThemWhenZero -> settleAmountPaise
            else -> -settleAmountPaise
        }
    }

    fun summarizeNetBalances(balancesByPerson: Map<Long, Long>): NetLedgerSummary {
        var owedToMe = 0L
        var iOwe = 0L
        balancesByPerson.values.forEach { balance ->
            if (balance > 0L) owedToMe += balance
            else if (balance < 0L) iOwe += -balance
        }
        return NetLedgerSummary(
            totalOwedToMePaise = owedToMe,
            totalIOwePaise = iOwe,
            netBalancePaise = owedToMe - iOwe
        )
    }
}
