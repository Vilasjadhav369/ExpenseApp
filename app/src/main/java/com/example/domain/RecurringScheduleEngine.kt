package com.example.domain

import java.util.Calendar
import java.util.TimeZone

enum class RecurringRuleType(val displayLabel: String) {
    EXPENSE("Recurring Expense"),
    MONEY_RECEIVED("Allowance Reminder");

    companion object {
        fun fromStorage(raw: String?): RecurringRuleType {
            if (raw.isNullOrBlank()) return EXPENSE
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: EXPENSE
        }
    }
}

enum class RecurringCadence(val displayLabel: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly");

    companion object {
        fun fromStorage(raw: String?): RecurringCadence {
            if (raw.isNullOrBlank()) return MONTHLY
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: MONTHLY
        }
    }
}

data class DueStatus(
    val isDue: Boolean,
    val daysUntilDue: Int
)

/**
 * Pure API-24-safe scheduling engine for recurring expenses and monthly allowance reminders.
 * Uses Calendar and integer arithmetic only (no java.time API 26+ dependencies).
 */
object RecurringScheduleEngine {

    const val MIN_DAY_OF_MONTH = 1
    const val MAX_DAY_OF_MONTH = 28

    fun clampDayOfMonth(day: Int): Int = day.coerceIn(MIN_DAY_OF_MONTH, MAX_DAY_OF_MONTH)

    fun startOfDayMillis(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfDayExclusiveMillis(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfDayMillis(epochMillis, timeZone)
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }

    /**
     * Computes the initial next-due timestamp (at 09:00 local time) for a newly configured rule.
     * If the chosen day falls on today or later in the current cycle, schedules this cycle;
     * otherwise rolls forward to the next cycle.
     */
    fun computeInitialNextDueMillis(
        cadence: RecurringCadence,
        dayOfMonth: Int?,
        dayOfWeek: Int?,
        referenceMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val todayStart = startOfDayMillis(referenceMillis, timeZone)
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStart
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        return when (cadence) {
            RecurringCadence.MONTHLY -> {
                val safeDay = clampDayOfMonth(dayOfMonth ?: cal.get(Calendar.DAY_OF_MONTH))
                val maxDayThisMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, minOf(safeDay, maxDayThisMonth))
                if (startOfDayMillis(cal.timeInMillis, timeZone) < todayStart) {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.add(Calendar.MONTH, 1)
                    val maxNext = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    cal.set(Calendar.DAY_OF_MONTH, minOf(safeDay, maxNext))
                }
                cal.timeInMillis
            }

            RecurringCadence.WEEKLY -> {
                val targetDow = (dayOfWeek ?: cal.get(Calendar.DAY_OF_WEEK))
                    .coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
                val currentDow = cal.get(Calendar.DAY_OF_WEEK)
                val deltaDays = (targetDow - currentDow + 7) % 7
                cal.add(Calendar.DAY_OF_YEAR, deltaDays)
                cal.timeInMillis
            }
        }
    }

    /**
     * Advances [currentDueMillis] by one or more cadence cycles until it is strictly after
     * both [currentDueMillis]'s calendar day and [referenceMillis]'s calendar day (so logging
     * or skipping an overdue item cleanly schedules the next upcoming occurrence).
     */
    fun advanceNextDueMillis(
        currentDueMillis: Long,
        cadence: RecurringCadence,
        dayOfMonth: Int?,
        dayOfWeek: Int?,
        referenceMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val currentDueDay = startOfDayMillis(currentDueMillis, timeZone)
        val todayStart = startOfDayMillis(referenceMillis, timeZone)
        val minimumExclusiveDay = maxOf(currentDueDay, todayStart)

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = currentDueDay
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        when (cadence) {
            RecurringCadence.MONTHLY -> {
                val safeDay = clampDayOfMonth(dayOfMonth ?: cal.get(Calendar.DAY_OF_MONTH))
                var guard = 0
                do {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.add(Calendar.MONTH, 1)
                    val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                    cal.set(Calendar.DAY_OF_MONTH, minOf(safeDay, maxDay))
                    guard++
                } while (startOfDayMillis(cal.timeInMillis, timeZone) <= minimumExclusiveDay && guard < 1200)
            }

            RecurringCadence.WEEKLY -> {
                val targetDow = (dayOfWeek ?: cal.get(Calendar.DAY_OF_WEEK))
                    .coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
                val diff = (targetDow - cal.get(Calendar.DAY_OF_WEEK) + 7) % 7
                if (diff > 0) {
                    cal.add(Calendar.DAY_OF_YEAR, diff)
                }
                var guard = 0
                while (startOfDayMillis(cal.timeInMillis, timeZone) <= minimumExclusiveDay && guard < 5200) {
                    cal.add(Calendar.DAY_OF_YEAR, 7)
                    guard++
                }
            }
        }
        return cal.timeInMillis
    }

    /**
     * Evaluates whether a rule is due on or before [nowMillis]'s local calendar day,
     * along with the exact signed calendar day difference (`dueDay - today`).
     */
    fun evaluateDueStatus(
        nextDueMillis: Long,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): DueStatus {
        val daysDiff = calendarDaysBetween(
            fromMillis = nowMillis,
            toMillis = nextDueMillis,
            timeZone = timeZone
        )
        return DueStatus(
            isDue = daysDiff <= 0,
            daysUntilDue = daysDiff
        )
    }

    fun calendarDaysBetween(
        fromMillis: Long,
        toMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val fromCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = fromMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val toCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = toMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Noon-to-noon integer division avoids DST 23h/25h edge drift cleanly.
        val diffMillis = toCal.timeInMillis - fromCal.timeInMillis
        val halfDay = 12L * 60L * 60L * 1000L
        val fullDay = 24L * 60L * 60L * 1000L
        return if (diffMillis >= 0L) {
            ((diffMillis + halfDay) / fullDay).toInt()
        } else {
            ((diffMillis - halfDay) / fullDay).toInt()
        }
    }

    fun formatDueBadge(status: DueStatus): String {
        return when {
            status.daysUntilDue < -1 -> "Overdue ${-status.daysUntilDue}d"
            status.daysUntilDue == -1 -> "Overdue 1d"
            status.daysUntilDue == 0 -> "Due Today"
            status.daysUntilDue == 1 -> "Tomorrow"
            else -> "In ${status.daysUntilDue} days"
        }
    }

    fun formatDayOfMonthOrdinal(day: Int): String {
        val safe = clampDayOfMonth(day)
        val suffix = when {
            safe in 11..13 -> "th"
            safe % 10 == 1 -> "st"
            safe % 10 == 2 -> "nd"
            safe % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$safe$suffix"
    }

    fun dayOfWeekLabel(dayOfWeek: Int): String {
        return when (dayOfWeek) {
            Calendar.SUNDAY -> "Sun"
            Calendar.MONDAY -> "Mon"
            Calendar.TUESDAY -> "Tue"
            Calendar.WEDNESDAY -> "Wed"
            Calendar.THURSDAY -> "Thu"
            Calendar.FRIDAY -> "Fri"
            Calendar.SATURDAY -> "Sat"
            else -> "Mon"
        }
    }

    fun formatCadenceSummary(cadence: RecurringCadence, dayOfMonth: Int?, dayOfWeek: Int?): String {
        return when (cadence) {
            RecurringCadence.MONTHLY -> "Monthly · ${formatDayOfMonthOrdinal(dayOfMonth ?: 1)}"
            RecurringCadence.WEEKLY -> "Weekly · ${dayOfWeekLabel(dayOfWeek ?: Calendar.MONDAY)}"
        }
    }
}
