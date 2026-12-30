package com.example.domain

import com.example.data.db.AccountEntity
import com.example.data.db.AccountTypes

data class QuickAddParseResult(
    val amountPaise: Long?,
    val note: String,
    val suggestedCategoryId: Long?,
    val suggestedAccountId: Long?,
    val suggestedPaymentMethod: String?
)

/**
 * Pure offline natural-text quick-add parser.
 * Examples:
 * - "200 chai" -> ₹200.00, note="chai", category=Food
 * - "450 uber cash" -> ₹450.00, note="uber", category=Transport, paymentMethod="Cash"
 * - "₹120.50 coffee card" -> ₹120.50, note="coffee", category=Food, paymentMethod="Card"
 * - "lunch 180 upi" -> ₹180.00, note="lunch", category=Food, paymentMethod="UPI"
 */
object QuickAddParser {

    private val amountRegex = Regex("""(?:₹\s*|rs\.?\s*|inr\s*)?(\d+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)

    fun parse(
        rawInput: String,
        categories: List<CategoryInfo>,
        accounts: List<AccountEntity> = emptyList()
    ): QuickAddParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return QuickAddParseResult(null, "", null, null, null)
        }

        val amountMatch = amountRegex.find(trimmed)
        val amountPaise = amountMatch?.groupValues?.getOrNull(1)
            ?.let { MoneyFormatter.parseRupeeInputToPaise(it) }
            ?.takeIf { it > 0L }

        val withoutAmount = if (amountMatch != null) {
            trimmed.removeRange(amountMatch.range).trim()
        } else {
            trimmed
        }

        val rawTokens = withoutAmount.split(Regex("""\s+""")).filter { it.isNotBlank() }

        var matchedMethod: String? = null
        var matchedAccountType: String? = null
        val remainingTokens = mutableListOf<String>()

        rawTokens.forEach { token ->
            val lower = token.lowercase()
            if (matchedMethod == null) {
                when (lower) {
                    "cash", "notes" -> {
                        matchedMethod = "Cash"
                        matchedAccountType = AccountTypes.CASH
                        return@forEach
                    }
                    "upi", "gpay", "phonepe", "paytm", "bank", "imps", "neft" -> {
                        matchedMethod = "UPI"
                        matchedAccountType = AccountTypes.UPI_BANK
                        return@forEach
                    }
                    "card", "credit", "debit", "cc", "dc" -> {
                        matchedMethod = "Card"
                        matchedAccountType = AccountTypes.CARD
                        return@forEach
                    }
                }
            }
            remainingTokens.add(token)
        }

        val note = remainingTokens.joinToString(" ").trim()
        val matchedCategoryId = AutoCategoryMatcher.suggestCategoryId(note.ifEmpty { withoutAmount }, categories)

        val matchedAccountId = if (matchedAccountType != null) {
            accounts.firstOrNull { !it.isArchived && it.type == matchedAccountType }?.id
        } else {
            val loweredNote = withoutAmount.lowercase()
            accounts.firstOrNull { !it.isArchived && loweredNote.contains(it.name.trim().lowercase()) }?.id
        }

        val resolvedMethod = matchedMethod ?: matchedAccountId?.let { id ->
            accounts.firstOrNull { it.id == id }?.let { AccountTypes.paymentMethodLabelForType(it.type) }
        }

        return QuickAddParseResult(
            amountPaise = amountPaise,
            note = note,
            suggestedCategoryId = matchedCategoryId,
            suggestedAccountId = matchedAccountId,
            suggestedPaymentMethod = resolvedMethod
        )
    }
}
