package com.example

import com.example.data.AttendanceStatus
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.NotificationCategory
import com.example.data.PaymentStatus
import com.example.data.UserRole
import com.example.data.WorkLocation
import com.example.util.daysBetweenInclusive
import com.example.util.formatHours
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
