package com.example.util

import com.example.data.AttendanceRecord
import com.example.data.CompanyConstants
import com.example.data.Holiday
import com.example.data.HolidayType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

data class MonthlyPayrollSyncSummary(
    val periodKey: String,
    val totalDaysInMonth: Int,
    val mondayWeeklyOffs: Int,
    val paidHolidays: List<Holiday>,
    val holidayOnMondayCount: Int,
    val restrictedHolidayCount: Int,
    val scheduledWorkingDays: Int,
    val elapsedWorkingDays: Int,
    val presentDays: Int,
    val lateDays: Int,
    val suggestedAbsentDays: Int,
    val suggestedLopDeduction: Long,
    val exceedsLateLimit: Boolean,
    val holidayNoteText: String
)

/**
 * Computes payroll attendance & paid holiday breakdown for a given YYYY-MM pay period.
 * - Excludes every Monday (official weekly off).
 * - Excludes non-Monday FESTIVAL, NATIONAL, and COMPANY holidays so they are always paid
 *   and never counted as absent days.
 * - Deduplicates multiple holiday entries on the same date and multiple attendance logs per day.
 */
fun calculateMonthlyPayrollSync(
    periodKey: String,
    userId: String,
    monthlySalary: Double,
    allHolidays: List<Holiday>,
    allAttendance: List<AttendanceRecord>,
    todayKey: String = todayDateKey()
): MonthlyPayrollSyncSummary? {
    if (!periodKey.matches(Regex("^\\d{4}-\\d{2}$"))) return null
    val year = periodKey.substring(0, 4).toIntOrNull() ?: return null
    val monthZeroBased = (periodKey.substring(5, 7).toIntOrNull() ?: return null) - 1
    if (monthZeroBased !in 0..11) return null

    val tz = TimeZone.getTimeZone("UTC")
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
    val cal = Calendar.getInstance(tz).apply {
        clear()
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val prefix = "$periodKey-"

    val monthHolidays = allHolidays.filter { it.dateKey.startsWith(prefix) }
    val restrictedCount = monthHolidays.count { it.parsedType == HolidayType.RESTRICTED }

    // Deduplicate paid holiday entries by dateKey (FESTIVAL / NATIONAL / COMPANY)
    val paidByDate = monthHolidays
        .filter { it.parsedType != HolidayType.RESTRICTED }
        .sortedBy { it.dateKey }
        .distinctBy { it.dateKey }
        .associateBy { it.dateKey }

    var mondayOffs = 0
    var holidayOnMonday = 0
    var scheduledWorking = 0
    var elapsedWorking = 0
    val nonMondayPaidHolidays = mutableListOf<Holiday>()

    for (day in 1..totalDays) {
        cal.set(Calendar.DAY_OF_MONTH, day)
        val dKey = keyFmt.format(cal.time)
        val isMonday = cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY
        val hol = paidByDate[dKey]

        if (isMonday) {
            mondayOffs++
            if (hol != null) holidayOnMonday++
        } else if (hol != null) {
            nonMondayPaidHolidays.add(hol)
        } else {
            scheduledWorking++
            if (dKey <= todayKey) elapsedWorking++
        }
    }

    val safeWorkingDays = scheduledWorking.coerceAtLeast(1)
    val userMonthRecs = allAttendance.filter {
        it.userId == userId && it.dateKey.startsWith(prefix)
    }
    val presentDays = userMonthRecs
        .filter { it.status != "ABSENT" }
        .map { it.dateKey }
        .distinct()
        .size
    val lateDays = userMonthRecs
        .filter { it.status == "LATE" }
        .map { it.dateKey }
        .distinct()
        .size

    // Count absences against elapsed working days for current/past months so future days aren't flagged absent
    val absentDays = if (periodKey > todayKey.take(7)) {
        0
    } else {
        (elapsedWorking - presentDays).coerceAtLeast(0)
    }

    val suggestedLop = if (monthlySalary > 0.0 && absentDays > 0) {
        (monthlySalary * (absentDays.toDouble() / safeWorkingDays.toDouble())).roundToLong()
    } else {
        0L
    }

    val holidayNames = nonMondayPaidHolidays.joinToString(", ") { it.name }
    val holidayNote = if (nonMondayPaidHolidays.isNotEmpty()) {
        "Paid holidays (${nonMondayPaidHolidays.size}): $holidayNames • $scheduledWorking working days"
    } else {
        ""
    }

    return MonthlyPayrollSyncSummary(
        periodKey = periodKey,
        totalDaysInMonth = totalDays,
        mondayWeeklyOffs = mondayOffs,
        paidHolidays = nonMondayPaidHolidays,
        holidayOnMondayCount = holidayOnMonday,
        restrictedHolidayCount = restrictedCount,
        scheduledWorkingDays = safeWorkingDays,
        elapsedWorkingDays = elapsedWorking,
        presentDays = presentDays,
        lateDays = lateDays,
        suggestedAbsentDays = absentDays,
        suggestedLopDeduction = suggestedLop,
        exceedsLateLimit = lateDays > CompanyConstants.MAX_LATE_DAYS_PER_MONTH,
        holidayNoteText = holidayNote
    )
}
