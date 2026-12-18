package com.example.domain

import java.math.BigInteger

enum class SplitMode {
    EQUAL,
    EXACT,
    PERCENTAGE
}

/**
 * Input for one participant in a shared expense.
 * [personId] == null represents "Me" (the app user).
 * [percentageBasisPoints] uses integer basis points where 10_000 == 100.00%.
 */
data class SplitParticipantInput(
    val personId: Long?,
    val exactPaise: Long = 0L,
    val percentageBasisPoints: Int = 0
)

data class ComputedSplit(
    val personId: Long?,
    val sharePaise: Long,
    val splitMode: SplitMode,
    val percentageBasisPoints: Int? = null
)

/**
 * Signed ledger delta generated from a shared expense.
 * Positive = person owes me, Negative = I owe them.
 */
data class SharedLedgerDraft(
    val personId: Long,
    val amountPaise: Long
)

data class SplitCalculationResult(
    val splits: List<ComputedSplit>,
    val mySharePaise: Long,
    val ledgerDrafts: List<SharedLedgerDraft>
)

object SplitCalculator {

    const val FULL_PERCENTAGE_BASIS_POINTS = 10_000

    fun calculate(
        totalAmountPaise: Long,
        mode: SplitMode,
        participants: List<SplitParticipantInput>,
        paidByPersonId: Long?
    ): SplitCalculationResult {
        require(totalAmountPaise > 0L) { "Total amount must be greater than zero." }
        require(participants.isNotEmpty()) { "At least one participant is required." }

        val uniqueIds = participants.map { it.personId }.toSet()
        require(uniqueIds.size == participants.size) { "Duplicate participants are not allowed." }

        // Deterministic ordering: Me (null) first, then ascending personId
        val ordered = participants.sortedWith(compareBy(nullsFirst()) { it.personId })

        val computed = when (mode) {
            SplitMode.EQUAL -> computeEqualSplits(totalAmountPaise, ordered)
            SplitMode.EXACT -> computeExactSplits(totalAmountPaise, ordered)
            SplitMode.PERCENTAGE -> computePercentageSplits(totalAmountPaise, ordered)
        }

        val totalCheck = computed.sumOf { it.sharePaise }
        check(totalCheck == totalAmountPaise) {
            "Split invariant violated: sum $totalCheck != total $totalAmountPaise"
        }

        val mySharePaise = computed.firstOrNull { it.personId == null }?.sharePaise ?: 0L
        val ledgerDrafts = generateLedgerDrafts(
            splits = computed,
            mySharePaise = mySharePaise,
            paidByPersonId = paidByPersonId
        )

        return SplitCalculationResult(
            splits = computed,
            mySharePaise = mySharePaise,
            ledgerDrafts = ledgerDrafts
        )
    }

    private fun computeEqualSplits(
        totalAmountPaise: Long,
        ordered: List<SplitParticipantInput>
    ): List<ComputedSplit> {
        val count = ordered.size.toLong()
        val baseShare = totalAmountPaise / count
        val remainder = (totalAmountPaise % count).toInt()

        return ordered.mapIndexed { index, input ->
            val extra = if (index < remainder) 1L else 0L
            ComputedSplit(
                personId = input.personId,
                sharePaise = baseShare + extra,
                splitMode = SplitMode.EQUAL,
                percentageBasisPoints = null
            )
        }
    }

    private fun computeExactSplits(
        totalAmountPaise: Long,
        ordered: List<SplitParticipantInput>
    ): List<ComputedSplit> {
        ordered.forEach {
            require(it.exactPaise >= 0L) { "Exact share cannot be negative." }
        }
        val exactSum = ordered.sumOf { it.exactPaise }
        require(exactSum == totalAmountPaise) {
            "Exact shares (${MoneyFormatter.formatPaise(exactSum)}) must equal total (${MoneyFormatter.formatPaise(totalAmountPaise)})."
        }
        return ordered.map { input ->
            ComputedSplit(
                personId = input.personId,
                sharePaise = input.exactPaise,
                splitMode = SplitMode.EXACT,
                percentageBasisPoints = null
            )
        }
    }

    private fun computePercentageSplits(
        totalAmountPaise: Long,
        ordered: List<SplitParticipantInput>
    ): List<ComputedSplit> {
        ordered.forEach {
            require(it.percentageBasisPoints >= 0) { "Percentage cannot be negative." }
        }
        val sumBp = ordered.sumOf { it.percentageBasisPoints }
        require(sumBp == FULL_PERCENTAGE_BASIS_POINTS) {
            "Percentages must sum to 100.00% (currently ${formatBasisPoints(sumBp)}%)."
        }

        val totalBig = BigInteger.valueOf(totalAmountPaise)
        val divisor = BigInteger.valueOf(FULL_PERCENTAGE_BASIS_POINTS.toLong())

        data class FloorWithRemainder(
            val index: Int,
            val input: SplitParticipantInput,
            val floorShare: Long,
            val remainderNum: Long
        )

        val preliminary = ordered.mapIndexed { index, input ->
            val product = totalBig.multiply(BigInteger.valueOf(input.percentageBasisPoints.toLong()))
            val floorVal = product.divide(divisor).longValueExact()
            val remVal = product.remainder(divisor).longValueExact()
            FloorWithRemainder(index, input, floorVal, remVal)
        }

        val leftoverPaise = (totalAmountPaise - preliminary.sumOf { it.floorShare }).toInt()
        val extraIndices = preliminary
            .sortedWith(
                compareByDescending<FloorWithRemainder> { it.remainderNum }
                    .thenBy { it.index }
            )
            .take(leftoverPaise)
            .map { it.index }
            .toSet()

        return preliminary.map { item ->
            val extra = if (item.index in extraIndices) 1L else 0L
            ComputedSplit(
                personId = item.input.personId,
                sharePaise = item.floorShare + extra,
                splitMode = SplitMode.PERCENTAGE,
                percentageBasisPoints = item.input.percentageBasisPoints
            )
        }
    }

    private fun generateLedgerDrafts(
        splits: List<ComputedSplit>,
        mySharePaise: Long,
        paidByPersonId: Long?
    ): List<SharedLedgerDraft> {
        return if (paidByPersonId == null) {
            // I paid -> every other participant owes me their share (+sharePaise)
            splits
                .filter { it.personId != null && it.sharePaise > 0L }
                .map { SharedLedgerDraft(personId = it.personId!!, amountPaise = it.sharePaise) }
        } else {
            // Someone else paid -> I owe the payer my share (-mySharePaise)
            if (mySharePaise > 0L) {
                listOf(SharedLedgerDraft(personId = paidByPersonId, amountPaise = -mySharePaise))
            } else {
                emptyList()
            }
        }
    }

    fun parsePercentToBasisPoints(rawInput: String): Int? {
        val cleaned = rawInput.trim().removeSuffix("%").trim()
        if (cleaned.isEmpty()) return 0
        if (cleaned.count { it == '.' } > 1) return null
        val parts = cleaned.split('.', limit = 2)
        val wholeStr = parts[0].ifEmpty { "0" }
        if (!wholeStr.all { it.isDigit() } || wholeStr.length > 3) return null
        val whole = wholeStr.toIntOrNull() ?: return null
        val frac = if (parts.size == 2) {
            val f = parts[1]
            if (!f.all { it.isDigit() } || f.length > 2) return null
            when (f.length) {
                0 -> 0
                1 -> f.toInt() * 10
                else -> f.toInt()
            }
        } else {
            0
        }
        val bp = whole * 100 + frac
        return if (bp in 0..FULL_PERCENTAGE_BASIS_POINTS) bp else null
    }

    fun formatBasisPoints(bp: Int): String {
        val whole = bp / 100
        val frac = bp % 100
        return if (frac == 0) "$whole" else "$whole.${frac.toString().padStart(2, '0')}"
    }
}
