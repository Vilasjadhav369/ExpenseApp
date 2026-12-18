package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure API-24-safe date & 12-hour AM/PM time utilities for all payments.
 * Preserves time-of-day when picking a new calendar date (avoiding Material 3 DatePicker
 * UTC-midnight drift) and preserves calendar date when picking a new time-of-day.
 */
object PaymentDateTimeUtils {

    private val utcZone: TimeZone = TimeZone.getTimeZone("UTC")

    /**
     * Converts [epochMillis]'s local calendar day to UTC midnight millis for initializing
     * Material 3 DatePicker without off-by-one timezone shifts.
     */
    fun localDateToUtcMidnightMillis(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val localCal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        return Calendar.getInstance(utcZone).apply {
            clear()
            set(Calendar.YEAR, localCal.get(Calendar.YEAR))
            set(Calendar.MONTH, localCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, localCal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /**
     * Extracts (year, month, day) in UTC from Material 3 DatePicker's [selectedUtcDateMillis]
     * and applies it to [currentMillis] in [timeZone], preserving local hour, minute, and second.
     */
    fun mergeUtcDatePreservingLocalTime(
        currentMillis: Long,
        selectedUtcDateMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val utcDate = Calendar.getInstance(utcZone).apply { timeInMillis = selectedUtcDateMillis }
        val local = Calendar.getInstance(timeZone).apply {
            timeInMillis = currentMillis
            set(Calendar.YEAR, utcDate.get(Calendar.YEAR))
            set(Calendar.MONTH, utcDate.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcDate.get(Calendar.DAY_OF_MONTH))
        }
        return local.timeInMillis
    }

    /**
     * Applies [hour24] (0..23) and [minute] (0..59) in [timeZone] to [currentMillis],
     * preserving the local year, month, and day-of-month.
     */
    fun mergeLocalTimePreservingDate(
        currentMillis: Long,
        hour24: Int,
        minute: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val safeHour = hour24.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val local = Calendar.getInstance(timeZone).apply {
            timeInMillis = currentMillis
            set(Calendar.HOUR_OF_DAY, safeHour)
            set(Calendar.MINUTE, safeMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return local.timeInMillis
    }

    fun extractLocalHourAndMinute(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Int, Int> {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    }

    fun formatTime12h(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("hh:mm a", Locale.ENGLISH).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatShortDate(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatDateTime12h(
        epochMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(epochMillis))
    }

    fun formatRelativeDateTime12h(
        epochMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val target = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        val today = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val yesterday = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val timePart = formatTime12h(epochMillis, timeZone)
        val datePart = when {
            isSameDay(target, today) -> "Today"
            isSameDay(target, yesterday) -> "Yesterday"
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> {
                SimpleDateFormat("dd MMM", Locale.ENGLISH).apply {
                    this.timeZone = timeZone
                }.format(Date(epochMillis))
            }
            else -> formatShortDate(epochMillis, timeZone)
        }
        return "$datePart, $timePart"
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
