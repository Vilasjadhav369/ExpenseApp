package com.example

import com.example.domain.MoneyFormatter
import com.example.domain.SplitCalculator
import com.example.domain.SplitMode
import com.example.domain.SplitParticipantInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SplitCalculatorTest {

    @Test
    fun `equal split 100 rupees among 3 distributes leftover paise deterministically`() {
        val result = SplitCalculator.calculate(
            totalAmountPaise = 10_000L, // ₹100.00
            mode = SplitMode.EQUAL,
            participants = listOf(
                SplitParticipantInput(personId = null), // Me
                SplitParticipantInput(personId = 1L),
                SplitParticipantInput(personId = 2L)
            ),
            paidByPersonId = null // I paid
        )

        assertEquals(10_000L, result.splits.sumOf { it.sharePaise })
        assertEquals(listOf(3_334L, 3_333L, 3_333L), result.splits.map { it.sharePaise })
        assertEquals(3_334L, result.mySharePaise)
        assertEquals(2, result.ledgerDrafts.size)
        assertEquals(3_333L, result.ledgerDrafts.first { it.personId == 1L }.amountPaise)
        assertEquals(3_333L, result.ledgerDrafts.first { it.personId == 2L }.amountPaise)
    }

    @Test
    fun `equal split 1 rupee among 3 sums to exact 100 paise`() {
        val result = SplitCalculator.calculate(
            totalAmountPaise = 100L, // ₹1.00
            mode = SplitMode.EQUAL,
            participants = listOf(
                SplitParticipantInput(personId = 2L),
                SplitParticipantInput(personId = null),
                SplitParticipantInput(personId = 1L)
            ),
            paidByPersonId = 1L // Person 1 paid
        )

        assertEquals(100L, result.splits.sumOf { it.sharePaise })
        assertEquals(listOf(34L, 33L, 33L), result.splits.map { it.sharePaise })
        assertEquals(34L, result.mySharePaise)
        // Since Person 1 paid, I owe Person 1 my share (-34 paise)
        assertEquals(1, result.ledgerDrafts.size)
        assertEquals(1L, result.ledgerDrafts[0].personId)
        assertEquals(-34L, result.ledgerDrafts[0].amountPaise)
    }

    @Test
    fun `exact split for 3 people validates exact sum`() {
        val result = SplitCalculator.calculate(
            totalAmountPaise = 25_000L, // ₹250.00
            mode = SplitMode.EXACT,
            participants = listOf(
                SplitParticipantInput(personId = null, exactPaise = 10_000L),
                SplitParticipantInput(personId = 10L, exactPaise = 7_500L),
                SplitParticipantInput(personId = 20L, exactPaise = 7_500L)
            ),
            paidByPersonId = null
        )

        assertEquals(10_000L, result.mySharePaise)
        assertEquals(25_000L, result.splits.sumOf { it.sharePaise })
        assertEquals(7_500L, result.ledgerDrafts.first { it.personId == 10L }.amountPaise)
        assertEquals(7_500L, result.ledgerDrafts.first { it.personId == 20L }.amountPaise)

        assertThrows(IllegalArgumentException::class.java) {
            SplitCalculator.calculate(
                totalAmountPaise = 25_000L,
                mode = SplitMode.EXACT,
                participants = listOf(
                    SplitParticipantInput(personId = null, exactPaise = 10_000L),
                    SplitParticipantInput(personId = 10L, exactPaise = 10_000L)
                ),
                paidByPersonId = null
            )
        }
    }

    @Test
    fun `percentage split summing to 100 percent handles remainders accurately`() {
        val result = SplitCalculator.calculate(
            totalAmountPaise = 10_001L, // ₹100.01
            mode = SplitMode.PERCENTAGE,
            participants = listOf(
                SplitParticipantInput(personId = null, percentageBasisPoints = 5_000), // 50%
                SplitParticipantInput(personId = 1L, percentageBasisPoints = 3_000),   // 30%
                SplitParticipantInput(personId = 2L, percentageBasisPoints = 2_000)    // 20%
            ),
            paidByPersonId = null
        )

        assertEquals(10_001L, result.splits.sumOf { it.sharePaise })
        assertEquals(5_001L, result.mySharePaise) // largest remainder 5000/10000 gets the +1 paisa
        assertEquals(3_000L, result.splits.first { it.personId == 1L }.sharePaise)
        assertEquals(2_000L, result.splits.first { it.personId == 2L }.sharePaise)

        // Must reject percentages not summing to 100%
        assertThrows(IllegalArgumentException::class.java) {
            SplitCalculator.calculate(
                totalAmountPaise = 10_000L,
                mode = SplitMode.PERCENTAGE,
                participants = listOf(
                    SplitParticipantInput(personId = null, percentageBasisPoints = 5_000),
                    SplitParticipantInput(personId = 1L, percentageBasisPoints = 4_000)
                ),
                paidByPersonId = null
            )
        }
    }

    @Test
    fun `money formatter formats Indian lakhs grouping and parses paise without floats`() {
        assertEquals("₹1,25,450.50", MoneyFormatter.formatPaise(12_545_050L))
        assertEquals("₹10,00,000.00", MoneyFormatter.formatPaise(100_000_000L))
        assertEquals("-₹999.05", MoneyFormatter.formatPaise(-99_905L))
        assertEquals("+₹500", MoneyFormatter.formatPaise(50_000L, showSign = true, trimZeroPaise = true))
        assertEquals(12_550L, MoneyFormatter.parseRupeeInputToPaise("125.5"))
        assertEquals(12_505L, MoneyFormatter.parseRupeeInputToPaise("125.05"))
        assertEquals(100_000L, MoneyFormatter.parseRupeeInputToPaise("1,000"))
    }
}
