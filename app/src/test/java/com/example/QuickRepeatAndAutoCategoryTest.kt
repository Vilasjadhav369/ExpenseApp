package com.example

import com.example.domain.AnalyticsExpenseRecord
import com.example.domain.AutoCategoryMatcher
import com.example.domain.CategoryInfo
import com.example.domain.QuickRepeatEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickRepeatAndAutoCategoryTest {

    private fun tx(
        id: Long,
        note: String,
        amountPaise: Long,
        catId: Long = 1L,
        catName: String = "Food",
        method: String = "UPI",
        timestampMillis: Long = id * 1_000L,
        isShared: Boolean = false,
        isDeleted: Boolean = false
    ) = AnalyticsExpenseRecord(
        id = id,
        mySharePaise = amountPaise,
        totalAmountPaise = amountPaise,
        categoryId = catId,
        categoryName = catName,
        categoryIconKey = "restaurant",
        categoryColorArgb = 0xFFE07A5FL,
        timestampMillis = timestampMillis,
        note = note,
        paymentMethod = method,
        isShared = isShared,
        isDeleted = isDeleted
    )

    @Test
    fun `quick repeat ranks repeated expenses above single recent ones and deduplicates`() {
        val records = listOf(
            tx(id = 1L, note = "Chai", amountPaise = 2_000L, catId = 1L, catName = "Food", timestampMillis = 100L),
            tx(id = 2L, note = "chai ", amountPaise = 2_000L, catId = 1L, catName = "Food", timestampMillis = 300L),
            tx(id = 3L, note = "Metro", amountPaise = 4_000L, catId = 2L, catName = "Transport", timestampMillis = 200L),
            tx(id = 4L, note = "Metro", amountPaise = 4_000L, catId = 2L, catName = "Transport", timestampMillis = 400L),
            tx(id = 5L, note = "Metro", amountPaise = 4_000L, catId = 2L, catName = "Transport", timestampMillis = 500L),
            tx(id = 6L, note = "Dinner", amountPaise = 35_000L, catId = 1L, catName = "Food", timestampMillis = 9_999L),
            tx(id = 7L, note = "Deleted", amountPaise = 10_000L, catId = 1L, catName = "Food", timestampMillis = 9_999L, isDeleted = true)
        )

        val templates = QuickRepeatEngine.buildTemplates(records, limit = 6)

        assertEquals(3, templates.size)
        // Metro repeated 3x comes first, Chai 2x second, Dinner 1x third
        assertEquals("Metro", templates[0].title)
        assertEquals(3, templates[0].frequencyCount)
        assertEquals(5L, templates[0].sourceExpenseId)

        assertEquals("chai", templates[1].title.lowercase())
        assertEquals(2, templates[1].frequencyCount)
        assertEquals(2L, templates[1].sourceExpenseId)

        assertEquals("Dinner", templates[2].title)
        assertEquals(1, templates[2].frequencyCount)
        assertTrue(templates.none { it.title == "Deleted" })
    }

    @Test
    fun `quick repeat falls back to category name when note is blank and respects limit`() {
        val records = (1L..10L).map { idx ->
            tx(
                id = idx,
                note = if (idx == 10L) "   " else "Item $idx",
                amountPaise = idx * 1_000L,
                catId = 3L,
                catName = "Transport",
                timestampMillis = idx * 100L
            )
        }

        val templates = QuickRepeatEngine.buildTemplates(records, limit = 4)
        assertEquals(4, templates.size)
        assertEquals("Transport", templates.first().title)
    }

    @Test
    fun `auto category matcher matches everyday keywords and direct category names`() {
        val categories = listOf(
            CategoryInfo(1L, "Food", "restaurant", 0L),
            CategoryInfo(2L, "Transport", "directions_car", 0L),
            CategoryInfo(3L, "Rent", "home", 0L),
            CategoryInfo(4L, "Bills & Recharge", "receipt", 0L),
            CategoryInfo(5L, "Shopping", "shopping_bag", 0L),
            CategoryInfo(6L, "Health", "medical_services", 0L),
            CategoryInfo(7L, "Entertainment", "movie", 0L)
        )

        assertEquals(1L, AutoCategoryMatcher.suggestCategoryId("Evening chai & samosa", categories))
        assertEquals(1L, AutoCategoryMatcher.suggestCategoryId("Swiggy dinner", categories))
        assertEquals(2L, AutoCategoryMatcher.suggestCategoryId("Uber auto to station", categories))
        assertEquals(3L, AutoCategoryMatcher.suggestCategoryId("PG rent November", categories))
        assertEquals(4L, AutoCategoryMatcher.suggestCategoryId("Jio wifi recharge", categories))
        assertEquals(5L, AutoCategoryMatcher.suggestCategoryId("Amazon charger cable", categories))
        assertEquals(6L, AutoCategoryMatcher.suggestCategoryId("Apollo pharmacy meds", categories))
        assertEquals(7L, AutoCategoryMatcher.suggestCategoryId("PVR movie ticket", categories))
        assertNull(AutoCategoryMatcher.suggestCategoryId("a", categories))
        assertNull(AutoCategoryMatcher.suggestCategoryId("Random miscellaneous thing", categories))
    }
}
