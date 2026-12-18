package com.example.domain

data class FilterableExpense(
    val id: Long,
    val totalAmountPaise: Long,
    val mySharePaise: Long,
    val categoryId: Long,
    val categoryName: String,
    val timestampMillis: Long,
    val note: String,
    val paymentMethod: String,
    val isShared: Boolean,
    val isDeleted: Boolean = false
)

data class ExpenseFilterCriteria(
    val query: String = "",
    val categoryIds: Set<Long> = emptySet(),
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    val minAmountPaise: Long? = null,
    val maxAmountPaise: Long? = null,
    val sharedOnly: Boolean = false
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            categoryIds.isNotEmpty() ||
            startDateMillis != null ||
            endDateMillis != null ||
            minAmountPaise != null ||
            maxAmountPaise != null ||
            sharedOnly
}

object ExpenseFilterEngine {

    fun filter(
        expenses: List<FilterableExpense>,
        criteria: ExpenseFilterCriteria
    ): List<FilterableExpense> {
        val trimmedQuery = criteria.query.trim().lowercase()

        return expenses.filter { item ->
            if (item.isDeleted) return@filter false

            if (criteria.categoryIds.isNotEmpty() && item.categoryId !in criteria.categoryIds) {
                return@filter false
            }

            if (criteria.startDateMillis != null && item.timestampMillis < criteria.startDateMillis) {
                return@filter false
            }

            if (criteria.endDateMillis != null && item.timestampMillis > criteria.endDateMillis) {
                return@filter false
            }

            if (criteria.minAmountPaise != null && item.mySharePaise < criteria.minAmountPaise) {
                return@filter false
            }

            if (criteria.maxAmountPaise != null && item.mySharePaise > criteria.maxAmountPaise) {
                return@filter false
            }

            if (criteria.sharedOnly && !item.isShared) {
                return@filter false
            }

            if (trimmedQuery.isNotEmpty()) {
                val matchesNote = item.note.lowercase().contains(trimmedQuery)
                val matchesCategory = item.categoryName.lowercase().contains(trimmedQuery)
                val matchesPayment = item.paymentMethod.lowercase().contains(trimmedQuery)
                if (!matchesNote && !matchesCategory && !matchesPayment) {
                    return@filter false
                }
            }

            true
        }
    }
}
