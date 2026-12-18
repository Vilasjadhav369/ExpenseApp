package com.example

import com.example.domain.PaymentDateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PaymentDateTimeUtilsTest {

    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val pstZone: TimeZone = TimeZone.getTimeZone("America/Los_Angeles")
    private val utcZone: TimeZone = TimeZone.getTimeZone("UTC")

    private fun buildMillis(
        year: Int,
        monthZeroBased: Int,
        day: Int,
        hour24: Int,
        minute: Int,
        second: Int = 0,
        zone: TimeZone
    ): Long = Calendar.getInstance(zone).apply {
        clear()
        set(year, monthZeroBased, day, hour24, minute, second)
    }.timeInMillis

    @Test
    fun localDateToUtcMidnight_preservesLocalCalendarDayAcrossPositiveAndNegativeZones() {
        // 2026-11-25 00:30 IST is 2026-11-24 19:00 UTC -> must map to 2026-11-25 00:00 UTC
        val earlyIst = buildMillis(2026, Calendar.NOVEMBER, 25, 0, 30, zone = istZone)
        val utcFromIst = PaymentDateTimeUtils.localDateToUtcMidnightMillis(earlyIst, istZone)
        assertEquals(
            buildMillis(2026, Calendar.NOVEMBER, 25, 0, 0, zone = utcZone),
            utcFromIst
        )

        // 2026-11-25 23:45 PST is 2026-11-26 07:45 UTC -> must still map to 2026-11-25 00:00 UTC
        val latePst = buildMillis(2026, Calendar.NOVEMBER, 25, 23, 45, zone = pstZone)
        val utcFromPst = PaymentDateTimeUtils.localDateToUtcMidnightMillis(latePst, pstZone)
        assertEquals(
            buildMillis(2026, Calendar.NOVEMBER, 25, 0, 0, zone = utcZone),
            utcFromPst
        )
    }

    @Test
    fun mergeUtcDatePreservingLocalTime_preservesTimeAcrossTimezonesAndMonthLengths() {
        // Positive offset: IST 2026-01-31 14:35:20 -> pick 2026-02-10 UTC
        val currentIst = buildMillis(2026, Calendar.JANUARY, 31, 14, 35, 20, istZone)
        val pickedUtc = buildMillis(2026, Calendar.FEBRUARY, 10, 0, 0, zone = utcZone)
        val mergedIst = PaymentDateTimeUtils.mergeUtcDatePreservingLocalTime(currentIst, pickedUtc, istZone)
        assertEquals("10 Feb 2026, 02:35 PM", PaymentDateTimeUtils.formatDateTime12h(mergedIst, istZone))
        assertEquals(14 to 35, PaymentDateTimeUtils.extractLocalHourAndMinute(mergedIst, istZone))

        // Negative offset: PST 2026-11-25 22:15:00 -> pick 2026-11-20 UTC
        val currentPst = buildMillis(2026, Calendar.NOVEMBER, 25, 22, 15, 0, pstZone)
        val pickedPstUtc = buildMillis(2026, Calendar.NOVEMBER, 20, 0, 0, zone = utcZone)
        val mergedPst = PaymentDateTimeUtils.mergeUtcDatePreservingLocalTime(currentPst, pickedPstUtc, pstZone)
        assertEquals("20 Nov 2026, 10:15 PM", PaymentDateTimeUtils.formatDateTime12h(mergedPst, pstZone))
        assertEquals(22 to 15, PaymentDateTimeUtils.extractLocalHourAndMinute(mergedPst, pstZone))
    }

    @Test
    fun mergeLocalTimePreservingDate_handlesMidnightNoonAndEveningIn12HourFormat() {
        val base = buildMillis(2026, Calendar.NOVEMBER, 25, 9, 10, 45, istZone)

        val midnight = PaymentDateTimeUtils.mergeLocalTimePreservingDate(base, 0, 0, istZone)
        assertEquals("25 Nov 2026, 12:00 AM", PaymentDateTimeUtils.formatDateTime12h(midnight, istZone))
        assertEquals("12:00 AM", PaymentDateTimeUtils.formatTime12h(midnight, istZone))

        val noon = PaymentDateTimeUtils.mergeLocalTimePreservingDate(base, 12, 0, istZone)
        assertEquals("25 Nov 2026, 12:00 PM", PaymentDateTimeUtils.formatDateTime12h(noon, istZone))
        assertEquals("12:00 PM", PaymentDateTimeUtils.formatTime12h(noon, istZone))

        val afternoon = PaymentDateTimeUtils.mergeLocalTimePreservingDate(base, 14, 35, istZone)
        assertEquals("25 Nov 2026, 02:35 PM", PaymentDateTimeUtils.formatDateTime12h(afternoon, istZone))
        assertEquals(14 to 35, PaymentDateTimeUtils.extractLocalHourAndMinute(afternoon, istZone))

        val lateNight = PaymentDateTimeUtils.mergeLocalTimePreservingDate(base, 23, 59, istZone)
        assertEquals("25 Nov 2026, 11:59 PM", PaymentDateTimeUtils.formatDateTime12h(lateNight, istZone))
    }

    @Test
    fun formatRelativeDateTime12h_formatsTodayYesterdaySameYearAndPriorYear() {
        val now = buildMillis(2026, Calendar.NOVEMBER, 25, 16, 0, zone = istZone)

        val todayPayment = buildMillis(2026, Calendar.NOVEMBER, 25, 14, 35, zone = istZone)
        assertEquals(
            "Today, 02:35 PM",
            PaymentDateTimeUtils.formatRelativeDateTime12h(todayPayment, now, istZone)
        )

        val yesterdayPayment = buildMillis(2026, Calendar.NOVEMBER, 24, 9, 10, zone = istZone)
        assertEquals(
            "Yesterday, 09:10 AM",
            PaymentDateTimeUtils.formatRelativeDateTime12h(yesterdayPayment, now, istZone)
        )

        val earlierThisYear = buildMillis(2026, Calendar.NOVEMBER, 20, 20, 15, zone = istZone)
        assertEquals(
            "20 Nov, 08:15 PM",
            PaymentDateTimeUtils.formatRelativeDateTime12h(earlierThisYear, now, istZone)
        )

        val priorYear = buildMillis(2025, Calendar.NOVEMBER, 20, 20, 15, zone = istZone)
        assertEquals(
            "20 Nov 2025, 08:15 PM",
            PaymentDateTimeUtils.formatRelativeDateTime12h(priorYear, now, istZone)
        )
    }
}
