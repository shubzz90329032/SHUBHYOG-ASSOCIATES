package com.example

import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.CompanyConstants
import com.example.data.DocumentCategory
import com.example.data.Holiday
import com.example.data.HolidayType
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.NotificationCategory
import com.example.data.OfficeLocationConfig
import com.example.data.PaymentStatus
import com.example.data.RegularisationStatus
import com.example.data.ResignationStatus
import com.example.data.UserRole
import com.example.data.WorkLocation
import com.example.util.addOneCalendarMonth
import com.example.util.buildEmployeeInviteMessage
import com.example.util.calculateDistanceMeters
import com.example.util.calculateHoursBetweenTimes
import com.example.util.calculateMonthlyPayrollSync
import com.example.util.daysBetweenDates
import com.example.util.daysBetweenInclusive
import com.example.util.evaluateGeofence
import com.example.util.formatApkSizeMb
import com.example.util.formatDistance
import com.example.util.formatFileSize
import com.example.util.formatHours
import com.example.util.isNoticePeriodSatisfied
import com.example.util.isValidDateKey
import com.example.util.isWithinOfficialHours
import com.example.util.normalizeDocumentMimeType
import com.example.util.parseCoordinatesInput
import com.example.util.sanitizeApkVersion
import com.example.util.sanitizeDocumentFileName
import com.example.util.splitBase64IntoChunks
import com.example.util.workingDaysBetweenInclusive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {

    @Test
    fun safeParseEnums_handleUnknownValuesWithoutCrashing() {
        assertEquals(UserRole.EMPLOYEE, UserRole.safeParse("UNKNOWN"))
        assertEquals(UserRole.ADMIN, UserRole.safeParse("ADMIN"))
        assertEquals(AttendanceStatus.PRESENT, AttendanceStatus.safeParse(null))
        assertEquals(WorkLocation.HEAD_OFFICE, WorkLocation.safeParse("BAD_LOC"))
        assertEquals(LeaveType.CASUAL, LeaveType.safeParse("FUTURE_TYPE"))
        assertEquals(LeaveStatus.PENDING, LeaveStatus.safeParse("UNKNOWN"))
        assertEquals(PaymentStatus.PAID, PaymentStatus.safeParse(null))
        assertEquals(NotificationCategory.SYSTEM, NotificationCategory.safeParse("NEW"))
    }

    @Test
    fun daysBetweenInclusive_calculatesRangesCorrectly() {
        assertEquals(1L, daysBetweenInclusive("2026-12-24", "2026-12-24"))
        assertEquals(3L, daysBetweenInclusive("2026-12-24", "2026-12-26"))
        assertEquals(1L, daysBetweenInclusive("2026-12-26", "2026-12-24"))
        assertEquals(1L, daysBetweenInclusive("invalid", "date"))
    }

    @Test
    fun formatHours_formatsHoursAndMinutes() {
        assertEquals("8h 30m", formatHours(8.5))
        assertEquals("0h 15m", formatHours(0.25))
        assertEquals("9h 0m", formatHours(9.0))
    }

    @Test
    fun workingDaysBetweenInclusive_excludesMondayWeeklyOff() {
        // 2026-12-28 is Monday
        assertEquals(0L, workingDaysBetweenInclusive("2026-12-28", "2026-12-28"))
        // Sun 27 Dec to Tue 29 Dec => 2 working days (Mon 28 excluded)
        assertEquals(2L, workingDaysBetweenInclusive("2026-12-27", "2026-12-29"))
        // Full 7-day week => 6 working days
        assertEquals(6L, workingDaysBetweenInclusive("2026-12-27", "2027-01-02"))
    }

    @Test
    fun regularisationStatus_andOfficialHoursWindow() {
        assertEquals(RegularisationStatus.PENDING, RegularisationStatus.safeParse("UNKNOWN"))
        assertEquals(RegularisationStatus.APPROVED, RegularisationStatus.safeParse("APPROVED"))

        fun timeAt(hour: Int, minute: Int) = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }.time

        assertFalse(isWithinOfficialHours(timeAt(9, 59)))
        assertTrue(isWithinOfficialHours(timeAt(10, 0)))
        assertTrue(isWithinOfficialHours(timeAt(14, 15)))
        assertTrue(isWithinOfficialHours(timeAt(19, 0)))
        assertFalse(isWithinOfficialHours(timeAt(19, 1)))

        assertEquals(9.0, calculateHoursBetweenTimes("2026-12-24", "10:00 AM", "07:00 PM"), 0.001)
        assertEquals(0.0, calculateHoursBetweenTimes("2026-12-24", "07:00 PM", "10:00 AM"), 0.001)
        assertEquals(0.0, calculateHoursBetweenTimes("2026-12-24", "10:00 AM", null), 0.001)
    }

    @Test
    fun officeGeofence_distanceEvaluationAndCoordinateParsing() {
        val defaultOffice = OfficeLocationConfig.defaultOffice()
        assertTrue(defaultOffice.isConfigured)
        assertTrue(defaultOffice.enforceGeofence)
        assertEquals(200.0, defaultOffice.radiusMeters, 0.001)
        assertEquals(18.608812, defaultOffice.latitude, 0.00001)
        assertEquals(73.751938, defaultOffice.longitude, 0.00001)

        val office = OfficeLocationConfig(
            officeName = "Head Office",
            latitude = 18.52043,
            longitude = 73.85674,
            radiusMeters = 200.0,
            enforceGeofence = true
        )
        assertTrue(office.isConfigured)

        // ~111 m north => inside 200 m circle
        val inside = evaluateGeofence(18.52143, 73.85674, office)
        assertTrue(inside.isInside)
        assertEquals(111.2, calculateDistanceMeters(18.52043, 73.85674, 18.52143, 73.85674), 1.5)

        // ~333 m north => outside 200 m circle
        val outside = evaluateGeofence(18.52343, 73.85674, office)
        assertFalse(outside.isInside)

        assertEquals("85 m", formatDistance(84.7))
        assertEquals("1.25 km", formatDistance(1250.0))

        // Direct coordinates & Google Maps URLs
        val direct = parseCoordinatesInput("18.52043, 73.85674")
        assertEquals(18.52043, direct?.first ?: 0.0, 0.00001)
        assertEquals(73.85674, direct?.second ?: 0.0, 0.00001)

        val mapsUrl = parseCoordinatesInput("https://www.google.com/maps/place/Office/@18.52043,73.85674,17z")
        assertEquals(18.52043, mapsUrl?.first ?: 0.0, 0.00001)
        assertEquals(73.85674, mapsUrl?.second ?: 0.0, 0.00001)

        val queryUrl = parseCoordinatesInput("https://maps.google.com/?q=18.52043,73.85674")
        assertEquals(18.52043, queryUrl?.first ?: 0.0, 0.00001)
        assertNull(parseCoordinatesInput("0, 0"))
        assertNull(parseCoordinatesInput("just a street name"))
    }

    @Test
    fun documentHelpers_validateMimeSanitizeNameFormatSizeAndChunk() {
        assertEquals(DocumentCategory.SALARY_SLIP, DocumentCategory.safeParse("SALARY_SLIP"))
        assertEquals(DocumentCategory.OTHER, DocumentCategory.safeParse("UNKNOWN"))

        assertEquals("0 B", formatFileSize(0))
        assertEquals("512 B", formatFileSize(512))
        assertEquals("142 KB", formatFileSize(142 * 1024L))
        assertEquals("2.0 MB", formatFileSize(2 * 1024L * 1024L))

        assertEquals("Offer_Letter_Dec.pdf", sanitizeDocumentFileName("Offer Letter/Dec", "application/pdf"))
        assertEquals("id_card.jpg", sanitizeDocumentFileName("id_card.jpg", "image/jpeg"))
        assertEquals("policy_2026.png", sanitizeDocumentFileName("policy 2026.png", "image/png"))

        assertEquals("application/pdf", normalizeDocumentMimeType("application/pdf", "a.pdf"))
        assertEquals("image/jpeg", normalizeDocumentMimeType("image/jpg", "photo.jpg"))
        assertEquals("image/png", normalizeDocumentMimeType(null, "scan.png"))
        assertNull(normalizeDocumentMimeType("application/x-msdownload", "evil.exe"))

        val chunks = splitBase64IntoChunks("ABCDEFGHIJ", chunkSize = 4)
        assertEquals(listOf("ABCD", "EFGH", "IJ"), chunks)
    }

    @Test
    fun resignationNoticePeriod_enforcesOneCalendarMonthRule() {
        assertEquals(ResignationStatus.PENDING, ResignationStatus.safeParse("UNKNOWN"))
        assertEquals(ResignationStatus.WITHDRAWN, ResignationStatus.safeParse("WITHDRAWN"))
        assertEquals(ResignationStatus.APPROVED, ResignationStatus.safeParse("APPROVED"))

        assertEquals("2027-01-27", addOneCalendarMonth("2026-12-27"))
        assertEquals("2027-02-28", addOneCalendarMonth("2027-01-31"))
        assertEquals("2028-02-29", addOneCalendarMonth("2028-01-31"))
        assertEquals("2027-04-15", addOneCalendarMonth("2027-03-15"))

        assertTrue(isValidDateKey("2027-01-27"))
        assertFalse(isValidDateKey("2027-02-30"))
        assertFalse(isValidDateKey("not-a-date"))

        assertFalse(isNoticePeriodSatisfied("2026-12-27", "2027-01-26"))
        assertTrue(isNoticePeriodSatisfied("2026-12-27", "2027-01-27"))
        assertTrue(isNoticePeriodSatisfied("2026-12-27", "2027-02-15"))
        assertEquals(31L, daysBetweenDates("2026-12-27", "2027-01-27"))
        assertEquals(0L, daysBetweenDates("2027-01-27", "2027-01-27"))
    }

    @Test
    fun holidayTypeAndPolicyConstants_areConsistent() {
        assertEquals(HolidayType.FESTIVAL, HolidayType.safeParse("FESTIVAL"))
        assertEquals(HolidayType.NATIONAL, HolidayType.safeParse("NATIONAL"))
        assertEquals(HolidayType.FESTIVAL, HolidayType.safeParse("UNKNOWN"))

        assertEquals(1, CompanyConstants.NOTICE_PERIOD_MONTHS)
        assertEquals(4, CompanyConstants.MAX_LATE_DAYS_PER_MONTH)
        assertEquals(15, CompanyConstants.TEA_BREAK_DURATION_MIN)
        assertEquals("11:00 AM", CompanyConstants.TEA_BREAK_1_TIME)
        assertEquals("4:00 PM", CompanyConstants.TEA_BREAK_2_TIME)
        assertEquals(30, CompanyConstants.LUNCH_BREAK_DURATION_MIN)
        assertEquals("1:30 PM", CompanyConstants.LUNCH_BREAK_TIME)
        assertTrue(CompanyConstants.REGULARISATION_CUTOFF_LABEL.contains("1:00 PM"))
    }

    @Test
    fun monthlyPayrollSync_countsPaidHolidaysWithoutDoubleCountingMondays() {
        // Dec 2026 has 31 days and 4 Mondays (7, 14, 21, 28) => 27 non-Monday days
        val holidays = listOf(
            Holiday(id = "h1", name = "Christmas", dateKey = "2026-12-25", type = "FESTIVAL"),       // Friday => paid holiday
            Holiday(id = "h2", name = "Duplicate Xmas", dateKey = "2026-12-25", type = "COMPANY"),   // Same day => deduplicated
            Holiday(id = "h3", name = "Monday Fest", dateKey = "2026-12-21", type = "FESTIVAL"),     // Monday => already weekly off
            Holiday(id = "h4", name = "Optional Day", dateKey = "2026-12-24", type = "RESTRICTED")   // Optional => not deducted
        )
        // 5 late days in Dec 2026 => exceeds 4 late/month policy
        val attendance = listOf(
            AttendanceRecord(userId = "u1", dateKey = "2026-12-01", status = "LATE"),
            AttendanceRecord(userId = "u1", dateKey = "2026-12-02", status = "LATE"),
            AttendanceRecord(userId = "u1", dateKey = "2026-12-03", status = "LATE"),
            AttendanceRecord(userId = "u1", dateKey = "2026-12-04", status = "LATE"),
            AttendanceRecord(userId = "u1", dateKey = "2026-12-05", status = "LATE"),
            AttendanceRecord(userId = "u1", dateKey = "2026-12-06", status = "PRESENT")
        )
        val summary = calculateMonthlyPayrollSync(
            periodKey = "2026-12",
            userId = "u1",
            monthlySalary = 26000.0,
            allHolidays = holidays,
            allAttendance = attendance,
            todayKey = "2026-12-08" // Elapsed non-Monday days through Dec 8: 1,2,3,4,5,6,8 = 7 (Dec 7 is Mon)
        )!!
        assertEquals(31, summary.totalDaysInMonth)
        assertEquals(4, summary.mondayWeeklyOffs)
        assertEquals(1, summary.paidHolidays.size)
        assertEquals("Christmas", summary.paidHolidays.first().name)
        assertEquals(1, summary.holidayOnMondayCount)
        assertEquals(1, summary.restrictedHolidayCount)
        assertEquals(26, summary.scheduledWorkingDays)
        assertEquals(7, summary.elapsedWorkingDays)
        assertEquals(6, summary.presentDays)
        assertEquals(5, summary.lateDays)
        assertTrue(summary.exceedsLateLimit)
        assertEquals(1, summary.suggestedAbsentDays)
        assertEquals(1000L, summary.suggestedLopDeduction) // 26000 * (1/26)
        assertTrue(summary.holidayNoteText.contains("Christmas"))
    }

    @Test
    fun appShareHelpers_formatSizeSanitizeVersionAndBuildInviteMessage() {
        assertEquals("APK", formatApkSizeMb(0L))
        assertEquals("12.5 MB", formatApkSizeMb((12.5 * 1024 * 1024).toLong()))
        assertEquals("1.0_beta_2", sanitizeApkVersion("1.0 beta/2"))
        assertEquals("1.0", sanitizeApkVersion(""))
        val msg = buildEmployeeInviteMessage("1.2")
        assertTrue(msg.contains("Shubhyog HR"))
        assertTrue(msg.contains("v1.2"))
        assertTrue(msg.contains(CompanyConstants.SHARED_APP_URL))
    }
}
