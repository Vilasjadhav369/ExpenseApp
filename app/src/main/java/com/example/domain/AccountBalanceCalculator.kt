package com.example.domain

import com.example.data.db.AccountEntity
import com.example.data.db.AccountTransferEntity
import com.example.data.db.AccountTypes
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.TransactionEntity

data class AccountBalanceSummary(
    val account: AccountEntity,
    val currentBalancePaise: Long,
    val totalInflowPaise: Long,
    val totalOutflowPaise: Long,
    val netTransferPaise: Long,
    val netIouMovementPaise: Long = 0L
)

/**
 * Pure integer-paise calculator for wallet/account balances.
 * Balance = openingBalancePaise + inflows - paidOutExpenses + transfersIn - transfersOut + iouCashNet.
 *
 * For shared expenses:
 * - If [TransactionEntity.paidByPersonId] == null ("Me"), my wallet paid the full totalAmountPaise.
 * - If [TransactionEntity.paidByPersonId] != null (a friend paid), 0 leaves my wallets.
 *
 * For ledger entries (LENT / BORROWED / SETTLEMENT):
 * - Only applied when [LedgerEntryEntity.accountId] is explicitly assigned (never guessed for old records).
 * - SHARED_EXPENSE ledger rows are skipped because the parent TransactionEntity already carries the cash flow.
 * - Sign rule: walletDelta = -entry.amountPaise:
 *     * LENT (+amountPaise)       -> cash leaves my wallet (-amount)
 *     * BORROWED (-amountPaise)   -> cash enters my wallet (+amount)
 *     * SETTLEMENT (-amountPaise) -> friend repaid me into my wallet (+amount)
 *     * SETTLEMENT (+amountPaise) -> I repaid friend out of my wallet (-amount)
 *
 * Internal transfers never affect monthly spending or income totals.
 */
object AccountBalanceCalculator {

    fun calculateBalances(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        moneyReceived: List<MoneyReceivedEntity>,
        transfers: List<AccountTransferEntity>,
        ledgerEntries: List<LedgerEntryEntity> = emptyList()
    ): List<AccountBalanceSummary> {
        if (accounts.isEmpty()) return emptyList()

        val activeAccountIds = accounts.map { it.id }.toSet()
        val fallbackByType = accounts
            .filter { !it.isArchived }
            .groupBy { it.type }
            .mapValues { (_, list) -> list.minByOrNull { it.sortOrder }?.id }
        val defaultFallbackId = accounts.firstOrNull { !it.isArchived }?.id ?: accounts.first().id

        fun resolveAccountId(explicitId: Long?, paymentMethod: String): Long {
            if (explicitId != null && explicitId in activeAccountIds) return explicitId
            val normalized = paymentMethod.trim().lowercase()
            val guessedType = when {
                normalized.contains("cash") -> AccountTypes.CASH
                normalized.contains("card") -> AccountTypes.CARD
                normalized.contains("upi") || normalized.contains("bank") -> AccountTypes.UPI_BANK
                else -> null
            }
            return guessedType?.let { fallbackByType[it] } ?: defaultFallbackId
        }

        val inflowByAccount = mutableMapOf<Long, Long>()
        moneyReceived.forEach { entry ->
            if (!entry.isDeleted && entry.amountPaise > 0L) {
                val targetId = resolveAccountId(entry.accountId, entry.paymentMethod)
                inflowByAccount[targetId] = (inflowByAccount[targetId] ?: 0L) + entry.amountPaise
            }
        }

        val outflowByAccount = mutableMapOf<Long, Long>()
        transactions.forEach { tx ->
            if (!tx.isDeleted && tx.paidByPersonId == null && tx.totalAmountPaise > 0L) {
                val targetId = resolveAccountId(tx.accountId, tx.paymentMethod)
                outflowByAccount[targetId] = (outflowByAccount[targetId] ?: 0L) + tx.totalAmountPaise
            }
        }

        val transferInByAccount = mutableMapOf<Long, Long>()
        val transferOutByAccount = mutableMapOf<Long, Long>()
        transfers.forEach { tr ->
            if (!tr.isDeleted && tr.amountPaise > 0L) {
                if (tr.toAccountId in activeAccountIds) {
                    transferInByAccount[tr.toAccountId] =
                        (transferInByAccount[tr.toAccountId] ?: 0L) + tr.amountPaise
                }
                if (tr.fromAccountId in activeAccountIds) {
                    transferOutByAccount[tr.fromAccountId] =
                        (transferOutByAccount[tr.fromAccountId] ?: 0L) + tr.amountPaise
                }
            }
        }

        val iouNetByAccount = mutableMapOf<Long, Long>()
        ledgerEntries.forEach { entry ->
            if (!entry.isDeleted &&
                entry.entryType != LedgerEntryType.SHARED_EXPENSE.name &&
                entry.accountId != null &&
                entry.accountId in activeAccountIds
            ) {
                val walletDelta = -entry.amountPaise
                iouNetByAccount[entry.accountId] =
                    (iouNetByAccount[entry.accountId] ?: 0L) + walletDelta
            }
        }

        return accounts.map { acc ->
            val inflow = inflowByAccount[acc.id] ?: 0L
            val outflow = outflowByAccount[acc.id] ?: 0L
            val tIn = transferInByAccount[acc.id] ?: 0L
            val tOut = transferOutByAccount[acc.id] ?: 0L
            val netTransfer = tIn - tOut
            val netIou = iouNetByAccount[acc.id] ?: 0L
            val balance = acc.openingBalancePaise + inflow - outflow + netTransfer + netIou
            AccountBalanceSummary(
                account = acc,
                currentBalancePaise = balance,
                totalInflowPaise = inflow,
                totalOutflowPaise = outflow,
                netTransferPaise = netTransfer,
                netIouMovementPaise = netIou
            )
        }
    }

    fun totalNetBalancePaise(summaries: List<AccountBalanceSummary>): Long =
        summaries.filter { !it.account.isArchived }.sumOf { it.currentBalancePaise }
}
