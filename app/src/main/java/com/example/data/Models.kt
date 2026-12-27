package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole(val label: String) {
    ADMIN("HR Admin"),
    EMPLOYEE("Employee");

    companion object {
        fun safeParse(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: EMPLOYEE
    }
}

enum class AttendanceStatus(val label: String) {
    PRESENT("Present"),
    LATE("Late"),
    HALF_DAY("Half Day"),
    ABSENT("Absent");

    companion object {
        fun safeParse(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: PRESENT
    }
}

enum class WorkLocation(val label: String) {
    HEAD_OFFICE("Head Office"),
    SITE_VISIT("Site Visit"),
    REMOTE("Remote");

    companion object {
        fun safeParse(raw: String?): WorkLocation =
            entries.firstOrNull { it.name == raw } ?: HEAD_OFFICE
    }
}

enum class LeaveType(val label: String) {
    ANNUAL("Annual Leave"),
    CASUAL("Casual Leave"),
    SICK("Sick Leave"),
    UNPAID("Unpaid Leave");

    companion object {
        fun safeParse(raw: String?): LeaveType =
            entries.firstOrNull { it.name == raw } ?: CASUAL
    }
}

enum class LeaveStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CANCELLED("Cancelled");

    companion object {
        fun safeParse(raw: String?): LeaveStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class RegularisationStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CANCELLED("Cancelled");

    companion object {
        fun safeParse(raw: String?): RegularisationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PaymentStatus(val label: String) {
    PAID("Paid"),
    PROCESSING("Processing");

    companion object {
        fun safeParse(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PAID
    }
}

enum class NotificationCategory(val label: String) {
    LEAVE("Time Off"),
    PAYSLIP("Payroll"),
    ATTENDANCE("Attendance"),
    SYSTEM("System");

    companion object {
        fun safeParse(raw: String?): NotificationCategory =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class DocumentCategory(val label: String) {
    SALARY_SLIP("Salary Slip"),
    OFFER_LETTER("Offer Letter"),
    APPOINTMENT_LETTER("Appointment Letter"),
    ID_PROOF("ID / KYC Proof"),
    POLICY("Company Policy"),
    OTHER("Other Document");

    companion object {
        fun safeParse(raw: String?): DocumentCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ResignationStatus(val label: String) {
    PENDING("Pending HR Review"),
    APPROVED("Accepted (Serving Notice)"),
    REJECTED("Declined"),
    WITHDRAWN("Withdrawn");

    companion object {
        fun safeParse(raw: String?): ResignationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class HolidayType(val label: String) {
    FESTIVAL("Festival"),
    NATIONAL("National"),
    COMPANY("Company"),
    RESTRICTED("Optional / Restricted");

    companion object {
        fun safeParse(raw: String?): HolidayType =
            entries.firstOrNull { it.name == raw } ?: FESTIVAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val email: String = "",
    val role: String = "EMPLOYEE",
    val department: String = "General",
    val designation: String = "Associate",
    val phone: String = "",
    val address: String = "",
    val emergencyContact: String = "",
    val joinDate: String = "",
    val monthlySalary: Double = 0.0,
    val annualLeaveBalance: Long = 18L,
    val sickLeaveBalance: Long = 12L,
    val activeStatus: String = "ACTIVE",
    val photoUrl: String? = null,
    val reportingManagerId: String? = null,
    val reportingManagerName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedRole: UserRole get() = UserRole.safeParse(role)

    @get:Exclude
    val hasAdminAccess: Boolean get() = parsedRole == UserRole.ADMIN

    @get:Exclude
    val isPreRegistered: Boolean get() = userId.startsWith("pre_")
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val department: String = "",
    val dateKey: String = "",
    val status: String = "PRESENT",
    val workLocation: String = "HEAD_OFFICE",
    val clockInTime: Timestamp? = null,
    val clockOutTime: Timestamp? = null,
    val clockInDisplay: String = "",
    val clockOutDisplay: String? = null,
    val hoursWorked: Double = 0.0,
    val note: String? = null,
    val checkInLatitude: Double? = null,
    val checkInLongitude: Double? = null,
    val distanceFromOfficeMeters: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedStatus: AttendanceStatus get() = AttendanceStatus.safeParse(status)

    @get:Exclude
    val parsedLocation: WorkLocation get() = WorkLocation.safeParse(workLocation)
}

@Keep
@IgnoreExtraProperties
data class RegularisationRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val department: String = "",
    val dateKey: String = "",
    val requestedClockIn: String = "10:00 AM",
    val requestedClockOut: String? = null,
    val workLocation: String = "HEAD_OFFICE",
    val reason: String = "",
    val reportingManagerId: String? = null,
    val reportingManagerName: String? = null,
    val status: String = "PENDING",
    val managerComment: String? = null,
    val reviewedBy: String? = null,
    val reviewedByName: String? = null,
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedStatus: RegularisationStatus get() = RegularisationStatus.safeParse(status)

    @get:Exclude
    val parsedLocation: WorkLocation get() = WorkLocation.safeParse(workLocation)
}

@Keep
@IgnoreExtraProperties
data class LeaveRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val department: String = "",
    val leaveType: String = "CASUAL",
    val startDate: String = "",
    val endDate: String = "",
    val daysCount: Long = 1L,
    val reason: String = "",
    val status: String = "PENDING",
    val managerComment: String? = null,
    val reviewedBy: String? = null,
    val reviewedByName: String? = null,
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedType: LeaveType get() = LeaveType.safeParse(leaveType)

    @get:Exclude
    val parsedStatus: LeaveStatus get() = LeaveStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class Payslip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val employeeCode: String = "",
    val department: String = "",
    val designation: String = "",
    val periodMonth: String = "",
    val periodKey: String = "",
    val basicPay: Double = 0.0,
    val hra: Double = 0.0,
    val allowances: Double = 0.0,
    val deductions: Double = 0.0,
    val netPay: Double = 0.0,
    val daysPresent: Long = 0L,
    val daysAbsent: Long = 0L,
    val paymentStatus: String = "PAID",
    val notes: String? = null,
    val issuedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedPaymentStatus: PaymentStatus get() = PaymentStatus.safeParse(paymentStatus)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val targetRole: String = "USER",
    val senderName: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "SYSTEM",
    val readState: String = "UNREAD",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedCategory: NotificationCategory get() = NotificationCategory.safeParse(category)

    @get:Exclude
    val unread: Boolean get() = readState == "UNREAD"
}

data class SyncSnapshotInfo(
    val hasPendingWrites: Boolean = false,
    val fromCache: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class OfficeLocationConfig(
    @DocumentId val id: String = "",
    val officeName: String = CompanyConstants.DEFAULT_OFFICE_NAME,
    val officeAddress: String = CompanyConstants.DEFAULT_OFFICE_ADDRESS,
    val latitude: Double = CompanyConstants.DEFAULT_OFFICE_LATITUDE,
    val longitude: Double = CompanyConstants.DEFAULT_OFFICE_LONGITUDE,
    val radiusMeters: Double = CompanyConstants.DEFAULT_GEOFENCE_RADIUS_METERS,
    val enforceGeofence: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val isConfigured: Boolean
        get() = !(latitude == 0.0 && longitude == 0.0) &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            radiusMeters in 25.0..5000.0

    companion object {
        fun defaultOffice(): OfficeLocationConfig = OfficeLocationConfig(
            id = CompanyConstants.OFFICE_GEOFENCE_DOC_ID,
            officeName = CompanyConstants.DEFAULT_OFFICE_NAME,
            officeAddress = CompanyConstants.DEFAULT_OFFICE_ADDRESS,
            latitude = CompanyConstants.DEFAULT_OFFICE_LATITUDE,
            longitude = CompanyConstants.DEFAULT_OFFICE_LONGITUDE,
            radiusMeters = CompanyConstants.DEFAULT_GEOFENCE_RADIUS_METERS,
            enforceGeofence = true
        )
    }
}

@Keep
@IgnoreExtraProperties
data class EmployeeDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val category: String = "OTHER",
    val title: String = "",
    val fileName: String = "",
    val mimeType: String = "application/pdf",
    val sizeBytes: Long = 0L,
    val chunkCount: Long = 1L,
    val uploadedBy: String = "",
    val uploadedByName: String = "",
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedCategory: DocumentCategory get() = DocumentCategory.safeParse(category)

    @get:Exclude
    val isCompanyWide: Boolean get() = userId == CompanyConstants.ALL_EMPLOYEES_DOC_TARGET
}

@Keep
@IgnoreExtraProperties
data class ResignationRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val employeeCode: String = "",
    val department: String = "",
    val designation: String = "",
    val resignationDate: String = "",
    val minLastWorkingDay: String = "",
    val proposedLastWorkingDay: String = "",
    val approvedLastWorkingDay: String? = null,
    val reason: String = "",
    val handoverNotes: String? = null,
    val reportingManagerId: String? = null,
    val reportingManagerName: String? = null,
    val status: String = "PENDING",
    val managerComment: String? = null,
    val reviewedBy: String? = null,
    val reviewedByName: String? = null,
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedStatus: ResignationStatus get() = ResignationStatus.safeParse(status)

    @get:Exclude
    val effectiveLastWorkingDay: String
        get() = approvedLastWorkingDay?.takeIf { it.isNotBlank() } ?: proposedLastWorkingDay
}

@Keep
@IgnoreExtraProperties
data class Holiday(
    @DocumentId val id: String = "",
    val name: String = "",
    val dateKey: String = "",
    val type: String = "FESTIVAL",
    val description: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val parsedType: HolidayType get() = HolidayType.safeParse(type)
}

object CompanyConstants {
    const val BOOTSTRAPPED_ADMIN_EMAIL = "admin.shubhyogassociates@gmail.com"
    const val SHARED_APP_URL = "https://ais-pre-35bwerjqe4epxfie3wl6cp-302630505973.asia-northeast1.run.app"
    const val ADMIN_GROUP_RECIPIENT = "ADMIN_GROUP"
    const val ALL_EMPLOYEES_DOC_TARGET = "ALL_EMPLOYEES"
    const val MAX_DOCUMENT_BYTES = 4 * 1024 * 1024
    const val DOCUMENT_CHUNK_CHARS = 600_000
    const val OFFICE_GEOFENCE_DOC_ID = "office_location"
    const val DEFAULT_OFFICE_NAME = "Shubhyog Associates Head Office"
    const val DEFAULT_OFFICE_ADDRESS = "JQ52+GQ Pimpri-Chinchwad, Maharashtra"
    const val DEFAULT_OFFICE_LATITUDE = 18.608812
    const val DEFAULT_OFFICE_LONGITUDE = 73.751938
    const val DEFAULT_GEOFENCE_RADIUS_METERS = 200.0
    const val SHIFT_START_HOUR = 10
    const val SHIFT_START_MINUTE = 0
    const val SHIFT_END_HOUR = 19
    const val SHIFT_END_MINUTE = 0
    const val SHIFT_DURATION_HOURS = 9.0
    const val SHIFT_HOURS_LABEL = "10:00 AM – 7:00 PM"
    const val WEEKLY_OFF_LABEL = "Every Monday"
    const val NOTICE_PERIOD_MONTHS = 1
    const val NOTICE_PERIOD_LABEL = "1 Month Mandatory Notice Period"
    const val MAX_LATE_DAYS_PER_MONTH = 4
    const val TEA_BREAK_1_TIME = "11:00 AM"
    const val TEA_BREAK_2_TIME = "4:00 PM"
    const val TEA_BREAK_DURATION_MIN = 15
    const val LUNCH_BREAK_TIME = "1:30 PM"
    const val LUNCH_BREAK_DURATION_MIN = 30
    const val REGULARISATION_CUTOFF_LABEL = "Before 1:00 PM on the last working day of every month"
    val DEPARTMENTS = listOf(
        "Management",
        "Architecture",
        "Site Engineering",
        "Sales & Advisory",
        "Legal & Compliance",
        "Finance & Payroll",
        "Operations"
    )
}
