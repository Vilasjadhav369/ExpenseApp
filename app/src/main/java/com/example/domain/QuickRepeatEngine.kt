package com.example.domain

/**
 * A reusable one-tap expense template synthesized purely on-device from past transactions.
 */
data class QuickExpenseTemplate(
    val sourceExpenseId: Long,
    val title: String,
    val amountPaise: Long,
    val categoryId: Long,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorArgb: Long,
    val paymentMethod: String,
    val isShared: Boolean,
    val frequencyCount: Int,
    val lastUsedMillis: Long
)

/**
 * Pure domain builder for Quick Repeat Templates.
 * Groups non-deleted transactions by (normalized note/category, amountPaise, categoryId, paymentMethod)
 * and ranks repeated everyday expenses first, then most recently logged.
 */
object QuickRepeatEngine {

    fun buildTemplates(
        records: List<AnalyticsExpenseRecord>,
        limit: Int = 6
    ): List<QuickExpenseTemplate> {
        if (records.isEmpty() || limit <= 0) return emptyList()

        data class TemplateKey(
            val titleKey: String,
            val amountPaise: Long,
            val categoryId: Long,
            val paymentMethod: String
        )

        val active = records.filter { !it.isDeleted && it.totalAmountPaise > 0L }
        if (active.isEmpty()) return emptyList()

        val grouped = active.groupBy { tx ->
            val displayTitle = tx.note.trim().ifEmpty { tx.categoryName }
            TemplateKey(
                titleKey = displayTitle.lowercase(),
                amountPaise = tx.totalAmountPaise,
                categoryId = tx.categoryId,
                paymentMethod = tx.paymentMethod
            )
        }

        return grouped.values
            .map { group ->
                val latest = group.maxByOrNull { it.timestampMillis } ?: group.first()
                QuickExpenseTemplate(
                    sourceExpenseId = latest.id,
                    title = latest.note.trim().ifEmpty { latest.categoryName },
                    amountPaise = latest.totalAmountPaise,
                    categoryId = latest.categoryId,
                    categoryName = latest.categoryName,
                    categoryIconKey = latest.categoryIconKey,
                    categoryColorArgb = latest.categoryColorArgb,
                    paymentMethod = latest.paymentMethod,
                    isShared = latest.isShared,
                    frequencyCount = group.size,
                    lastUsedMillis = latest.timestampMillis
                )
            }
            .sortedWith(
                compareByDescending<QuickExpenseTemplate> { it.frequencyCount > 1 }
                    .thenByDescending { it.frequencyCount }
                    .thenByDescending { it.lastUsedMillis }
            )
            .take(limit)
    }
}
