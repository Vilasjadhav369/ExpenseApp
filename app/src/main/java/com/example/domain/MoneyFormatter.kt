package com.example.domain

import kotlin.math.abs

/**
 * Pure integer Indian Rupee formatter & parser.
 * All money values are strictly represented as Long paise (₹1.00 = 100L).
 */
object MoneyFormatter {

    private const val MAX_RUPEE_DIGITS = 11

    fun formatPaise(
        paise: Long,
        showSign: Boolean = false,
        trimZeroPaise: Boolean = false
    ): String {
        val isNegative = paise < 0L
        val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else abs(paise)
        val rupees = absPaise / 100L
        val remPaise = absPaise % 100L

        val formattedRupees = formatIndianGrouping(rupees)
        val prefix = when {
            isNegative -> "-₹"
            showSign && paise > 0L -> "+₹"
            else -> "₹"
        }

        return if (trimZeroPaise && remPaise == 0L) {
            "$prefix$formattedRupees"
        } else {
            val paiseStr = remPaise.toString().padStart(2, '0')
            "$prefix$formattedRupees.$paiseStr"
        }
    }

    fun formatInputDisplay(rawInput: String): String {
        if (rawInput.isBlank()) return "₹0"
        val parts = rawInput.split('.', limit = 2)
        val rupeePart = parts[0].filter { it.isDigit() }.trimStart('0').ifEmpty { "0" }
        val rupeesLong = rupeePart.toLongOrNull() ?: return "₹0"
        val grouped = formatIndianGrouping(rupeesLong)
        return if (parts.size == 2) {
            "₹$grouped.${parts[1].filter { it.isDigit() }.take(2)}"
        } else {
            "₹$grouped"
        }
    }

    fun formatCompactRupees(paise: Long): String {
        val isNegative = paise < 0L
        val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else abs(paise)
        val rupees = absPaise / 100L
        val sign = if (isNegative) "-" else ""
        return when {
            rupees >= 10_000_000L -> {
                val croresTenths = (rupees * 10L) / 10_000_000L
                val whole = croresTenths / 10L
                val frac = croresTenths % 10L
                if (frac == 0L) "${sign}₹${whole}Cr" else "${sign}₹${whole}.${frac}Cr"
            }
            rupees >= 100_000L -> {
                val lakhsTenths = (rupees * 10L) / 100_000L
                val whole = lakhsTenths / 10L
                val frac = lakhsTenths % 10L
                if (frac == 0L) "${sign}₹${whole}L" else "${sign}₹${whole}.${frac}L"
            }
            rupees >= 1_000L -> {
                val kTenths = (rupees * 10L) / 1_000L
                val whole = kTenths / 10L
                val frac = kTenths % 10L
                if (frac == 0L) "${sign}₹${whole}k" else "${sign}₹${whole}.${frac}k"
            }
            else -> "${sign}₹$rupees"
        }
    }

    fun parseRupeeInputToPaise(rawInput: String): Long? {
        val cleaned = rawInput.trim().replace(",", "").removePrefix("₹").trim()
        if (cleaned.isEmpty()) return 0L
        if (cleaned.count { it == '.' } > 1) return null
        val parts = cleaned.split('.', limit = 2)
        val rupeeStr = parts[0].ifEmpty { "0" }
        if (!rupeeStr.all { it.isDigit() }) return null
        if (rupeeStr.length > MAX_RUPEE_DIGITS) return null
        val rupees = rupeeStr.toLongOrNull() ?: return null

        val paise = if (parts.size == 2) {
            val frac = parts[1]
            if (!frac.all { it.isDigit() } || frac.length > 2) return null
            when (frac.length) {
                0 -> 0L
                1 -> (frac.toLong() * 10L)
                else -> frac.toLong()
            }
        } else {
            0L
        }
        return rupees * 100L + paise
    }

    fun paiseToEditableString(paise: Long): String {
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val rem = absPaise % 100L
        return if (rem == 0L) {
            rupees.toString()
        } else {
            "$rupees.${rem.toString().padStart(2, '0')}"
        }
    }

    fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val prefix = digits.dropLast(3)
        val sb = StringBuilder()
        var idx = prefix.length
        while (idx > 2) {
            sb.insert(0, "," + prefix.substring(idx - 2, idx))
            idx -= 2
        }
        sb.insert(0, prefix.substring(0, idx))
        sb.append(",").append(lastThree)
        return sb.toString()
    }
}
