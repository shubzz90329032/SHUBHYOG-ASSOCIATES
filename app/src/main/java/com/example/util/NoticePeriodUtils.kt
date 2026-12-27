package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val DATE_KEY_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

private fun utcDateFormat(): SimpleDateFormat =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }

/**
 * Adds one calendar month to a YYYY-MM-DD date string (e.g., 2026-12-27 -> 2027-01-27,
 * 2027-01-31 -> 2027-02-28).
 */
fun addOneCalendarMonth(dateKey: String): String {
    val sdf = utcDateFormat()
    val parsed = sdf.parse(dateKey) ?: throw IllegalArgumentException("Invalid date format (expected YYYY-MM-DD).")
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        time = parsed
        add(Calendar.MONTH, 1)
    }
    return sdf.format(cal.time)
}

fun isValidDateKey(dateKey: String): Boolean {
    if (!DATE_KEY_REGEX.matches(dateKey)) return false
    return try {
        utcDateFormat().parse(dateKey) != null
    } catch (_: Exception) {
        false
    }
}

/**
 * Returns true if proposedLastWorkingDay satisfies the mandatory 1-month notice period.
 */
fun isNoticePeriodSatisfied(resignationDateKey: String, proposedLastWorkingDayKey: String): Boolean {
    if (!isValidDateKey(resignationDateKey) || !isValidDateKey(proposedLastWorkingDayKey)) return false
    val minLwd = addOneCalendarMonth(resignationDateKey)
    return proposedLastWorkingDayKey >= minLwd
}

/**
 * Computes signed day delta (targetDate - fromDate) in UTC calendar days.
 */
fun daysBetweenDates(fromDateKey: String, targetDateKey: String): Long {
    return try {
        val sdf = utcDateFormat()
        val from = sdf.parse(fromDateKey)?.time ?: return 0L
        val target = sdf.parse(targetDateKey)?.time ?: return 0L
        (target - from) / 86_400_000L
    } catch (_: Exception) {
        0L
    }
}

fun formatNoticeDateReadable(dateKey: String): String {
    return try {
        val parsed = utcDateFormat().parse(dateKey) ?: return dateKey
        SimpleDateFormat("dd MMM yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(parsed)
    } catch (_: Exception) {
        dateKey
    }
}
