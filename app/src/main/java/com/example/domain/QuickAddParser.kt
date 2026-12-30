package com.example.domain

import com.example.data.db.AccountEntity
import com.example.data.db.AccountTypes

data class QuickAddParseResult(
    val amountPaise: Long?,
    val note: String,
    val suggestedCategoryId: Long?,
    val suggestedAccountId: Long?,
    val suggestedPaymentMethod: String?,
    val isAmbiguous: Boolean = false,
    val amountCandidatesPaise: List<Long> = emptyList()
)

/**
 * Pure offline natural-text quick-add parser supporting Indian digit grouping and currency priority.
 * Examples:
 * - "₹1,250 groceries"      -> ₹1,250.00, note="groceries"
 * - "2 coffees ₹180"        -> ₹180.00, note="2 coffees" (prefers currency-prefixed token)
 * - "2 coffees 180"         -> ₹180.00, isAmbiguous=true, candidates=[₹2.00, ₹180.00]
 * - "450 uber cash"         -> ₹450.00, note="uber", category=Transport, paymentMethod="Cash"
 * - "₹120.50 coffee card"   -> ₹120.50, note="coffee", category=Food, paymentMethod="Card"
 * - "lunch 180 upi"         -> ₹180.00, note="lunch", category=Food, paymentMethod="UPI"
 */
object QuickAddParser {

    // Matches optional currency prefix (₹, Rs., INR) followed by Indian/standard grouped number + optional decimals.
    private val numberTokenRegex = Regex(
        """(?<prefix>₹\s*|rs\.?\s*|inr\s*)?(?<num>\d{1,3}(?:,\d{2,3})*(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        rawInput: String,
        categories: List<CategoryInfo>,
        accounts: List<AccountEntity> = emptyList()
    ): QuickAddParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return QuickAddParseResult(null, "", null, null, null)
        }

        val matches = numberTokenRegex.findAll(trimmed).mapNotNull { match ->
            val rawNum = match.groups["num"]?.value ?: return@mapNotNull null
            val hasPrefix = !match.groups["prefix"]?.value.isNullOrBlank()
            val cleaned = rawNum.replace(",", "")
            val paise = MoneyFormatter.parseRupeeInputToPaise(cleaned)?.takeIf { it > 0L }
                ?: return@mapNotNull null
            Triple(match, paise, hasPrefix)
        }.toList()

        val chosen: Triple<MatchResult, Long, Boolean>?
        val isAmbiguous: Boolean
        val candidates: List<Long>

        when {
            matches.isEmpty() -> {
                chosen = null
                isAmbiguous = false
                candidates = emptyList()
            }
            matches.size == 1 -> {
                chosen = matches.first()
                isAmbiguous = false
                candidates = listOf(chosen.second)
            }
            else -> {
                val prefixed = matches.filter { it.third }
                if (prefixed.size == 1) {
                    // Unambiguous currency-prefixed match like "2 coffees ₹180"
                    chosen = prefixed.first()
                    isAmbiguous = false
                    candidates = listOf(chosen.second)
                } else {
                    val pool = if (prefixed.isNotEmpty()) prefixed else matches
                    // Default suggestion = largest amount, but flag ambiguity so UI confirms
                    chosen = pool.maxByOrNull { it.second }
                    isAmbiguous = true
                    candidates = pool.map { it.second }.distinct()
                }
            }
        }

        val amountPaise = chosen?.second
        val withoutAmount = if (chosen != null) {
            trimmed.removeRange(chosen.first.range).replace(Regex("""\s{2,}"""), " ").trim()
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

        val matchedAccountId = run {
            val loweredNote = withoutAmount.lowercase()
            val byName = accounts.firstOrNull { !it.isArchived && loweredNote.contains(it.name.trim().lowercase()) }?.id
            byName ?: matchedAccountType?.let { type ->
                accounts.firstOrNull { !it.isArchived && it.type == type }?.id
            }
        }

        val resolvedMethod = matchedMethod ?: matchedAccountId?.let { id ->
            accounts.firstOrNull { it.id == id }?.let { AccountTypes.paymentMethodLabelForType(it.type) }
        }

        return QuickAddParseResult(
            amountPaise = amountPaise,
            note = note,
            suggestedCategoryId = matchedCategoryId,
            suggestedAccountId = matchedAccountId,
            suggestedPaymentMethod = resolvedMethod,
            isAmbiguous = isAmbiguous,
            amountCandidatesPaise = candidates
        )
    }
}
