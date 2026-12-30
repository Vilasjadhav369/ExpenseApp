package com.example.domain

import com.example.data.db.TransactionEntity
import kotlin.math.abs

/**
 * Pure detector flagging likely accidental double-tap/duplicate expenses
 * (same total amount + same category logged within [windowMillis], default 60 seconds).
 */
object DuplicateExpenseDetector {

    const val DEFAULT_WINDOW_MILLIS = 60_000L

    fun findRecentDuplicate(
        amountPaise: Long,
        categoryId: Long,
        timestampMillis: Long,
        existingTransactions: List<TransactionEntity>,
        excludeTransactionId: Long? = null,
        windowMillis: Long = DEFAULT_WINDOW_MILLIS
    ): TransactionEntity? {
        if (amountPaise <= 0L) return null
        return existingTransactions.firstOrNull { tx ->
            !tx.isDeleted &&
                (excludeTransactionId == null || tx.id != excludeTransactionId) &&
                tx.totalAmountPaise == amountPaise &&
                tx.categoryId == categoryId &&
                abs(tx.timestampMillis - timestampMillis) <= windowMillis
        }
    }
}
