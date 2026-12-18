package com.example

import com.example.domain.RecurringCadence
import com.example.domain.RecurringScheduleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RecurringScheduleEngineTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun utcDate(year: Int, month: Int, day: Int, hour: Int = 10): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
        }.timeInMillis
    }

    private fun toYmd(millis: Long): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(utc).apply { timeInMillis = millis }
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    @Test
    fun `initial monthly schedule picks current month if day is today or later, else next month`() {
        val nov10 = utcDate(2026, 11, 10)

        val sameDay = RecurringScheduleEngine.computeInitialNextDueMillis(
            cadence = RecurringCadence.MONTHLY,
            dayOfMonth = 10,
            dayOfWeek = null,
            referenceMillis = nov10,
            timeZone = utc
        )
        assertEquals(Triple(2026, 11, 10), toYmd(sameDay))

        val laterThisMonth = RecurringScheduleEngine.computeInitialNextDueMillis(
            cadence = RecurringCadence.MONTHLY,
            dayOfMonth = 25,
            dayOfWeek = null,
            referenceMillis = nov10,
            timeZone = utc
        )
        assertEquals(Triple(2026, 11, 25), toYmd(laterThisMonth))

        val earlierInMonthRollsNext = RecurringScheduleEngine.computeInitialNextDueMillis(
            cadence = RecurringCadence.MONTHLY,
            dayOfMonth = 5,
            dayOfWeek = null,
            referenceMillis = nov10,
            timeZone = utc
        )
        assertEquals(Triple(2026, 12, 5), toYmd(earlierInMonthRollsNext))
    }

    @Test
    fun `monthly advance handles December to January year boundary and overdue catch-up`() {
        val dec5 = utcDate(2026, 12, 5)
        val nextJan = RecurringScheduleEngine.advanceNextDueMillis(
            currentDueMillis = dec5,
            cadence = RecurringCadence.MONTHLY,
            dayOfMonth = 5,
            dayOfWeek = null,
            referenceMillis = dec5,
            timeZone = utc
        )
        assertEquals(Triple(2027, 1, 5), toYmd(nextJan))

        // If a rule was overdue since Oct 5 and logged on Dec 20, next due skips cleanly to Jan 5
        val oct5 = utcDate(2026, 10, 5)
        val dec20 = utcDate(2026, 12, 20)
        val caughtUp = RecurringScheduleEngine.advanceNextDueMillis(
            currentDueMillis = oct5,
            cadence = RecurringCadence.MONTHLY,
            dayOfMonth = 5,
            dayOfWeek = null,
            referenceMillis = dec20,
            timeZone = utc
        )
        assertEquals(Triple(2027, 1, 5), toYmd(caughtUp))
    }

    @Test
    fun `weekly cadence schedules and advances by 7 days cleanly`() {
        // 2026-11-23 is Monday
        val monNov23 = utcDate(2026, 11, 23)
        val wedInitial = RecurringScheduleEngine.computeInitialNextDueMillis(
            cadence = RecurringCadence.WEEKLY,
            dayOfMonth = null,
            dayOfWeek = Calendar.WEDNESDAY,
            referenceMillis = monNov23,
            timeZone = utc
        )
        assertEquals(Triple(2026, 11, 25), toYmd(wedInitial))

        val nextWed = RecurringScheduleEngine.advanceNextDueMillis(
            currentDueMillis = wedInitial,
            cadence = RecurringCadence.WEEKLY,
            dayOfMonth = null,
            dayOfWeek = Calendar.WEDNESDAY,
            referenceMillis = wedInitial,
            timeZone = utc
        )
        assertEquals(Triple(2026, 12, 2), toYmd(nextWed))
    }

    @Test
    fun `due status evaluation and badge labels match calendar day difference`() {
        val today = utcDate(2026, 11, 23, hour = 18)

        val overdue = RecurringScheduleEngine.evaluateDueStatus(utcDate(2026, 11, 20, hour = 9), today, utc)
        assertTrue(overdue.isDue)
        assertEquals(-3, overdue.daysUntilDue)
        assertEquals("Overdue 3d", RecurringScheduleEngine.formatDueBadge(overdue))

        val dueToday = RecurringScheduleEngine.evaluateDueStatus(utcDate(2026, 11, 23, hour = 9), today, utc)
        assertTrue(dueToday.isDue)
        assertEquals(0, dueToday.daysUntilDue)
        assertEquals("Due Today", RecurringScheduleEngine.formatDueBadge(dueToday))

        val tomorrow = RecurringScheduleEngine.evaluateDueStatus(utcDate(2026, 11, 24, hour = 9), today, utc)
        assertFalse(tomorrow.isDue)
        assertEquals(1, tomorrow.daysUntilDue)
        assertEquals("Tomorrow", RecurringScheduleEngine.formatDueBadge(tomorrow))

        val upcoming = RecurringScheduleEngine.evaluateDueStatus(utcDate(2026, 11, 28, hour = 9), today, utc)
        assertFalse(upcoming.isDue)
        assertEquals(5, upcoming.daysUntilDue)
        assertEquals("In 5 days", RecurringScheduleEngine.formatDueBadge(upcoming))
    }

    @Test
    fun `day of month ordinal clamps safely to 1 through 28`() {
        assertEquals("1st", RecurringScheduleEngine.formatDayOfMonthOrdinal(1))
        assertEquals("2nd", RecurringScheduleEngine.formatDayOfMonthOrdinal(2))
        assertEquals("3rd", RecurringScheduleEngine.formatDayOfMonthOrdinal(3))
        assertEquals("11th", RecurringScheduleEngine.formatDayOfMonthOrdinal(11))
        assertEquals("21st", RecurringScheduleEngine.formatDayOfMonthOrdinal(21))
        assertEquals("28th", RecurringScheduleEngine.formatDayOfMonthOrdinal(31))
    }
}
