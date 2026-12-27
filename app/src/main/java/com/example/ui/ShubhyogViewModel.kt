package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppNotification
import com.example.data.AttendanceRecord
import com.example.data.CompanyConstants
import com.example.data.DocumentCategory
import com.example.data.EmployeeDocument
import com.example.data.Holiday
import com.example.data.HolidayType
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.OfficeLocationConfig
import com.example.data.PaymentStatus
import com.example.data.Payslip
import com.example.data.RegularisationRequest
import com.example.data.RegularisationStatus
import com.example.data.ResignationRequest
import com.example.data.ResignationStatus
import com.example.data.ShubhyogRepository
import com.example.data.SyncSnapshotInfo
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.WorkLocation
import com.example.data.friendlyErrorMessage
import com.example.util.DeviceLocationFix
import com.example.util.todayDateKey
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class HrAnalyticsSummary(
    val totalEmployees: Int = 0,
    val activeEmployees: Int = 0,
    val presentToday: Int = 0,
    val lateToday: Int = 0,
    val pendingLeaves: Int = 0,
    val approvedLeaves: Int = 0,
    val avgHoursWorked: Double = 0.0,
    val attendanceRatePercent: Int = 0,
    val productivityScore: Int = 0,
    val weeklyPresentCounts: List<Pair<String, Int>> = emptyList(),
    val departmentHeadcount: List<Pair<String, Int>> = emptyList(),
    val leaveBreakdown: List<Pair<String, Int>> = emptyList()
)

sealed interface FeedbackEvent {
    data class Success(val message: String) : FeedbackEvent
    data class Error(val message: String) : FeedbackEvent
    data class NewNotificationAlert(val notification: AppNotification) : FeedbackEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShubhyogViewModel(
    private val repository: ShubhyogRepository,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedback = MutableSharedFlow<FeedbackEvent>(extraBufferCapacity = 8)
    val feedback: SharedFlow<FeedbackEvent> = _feedback.asSharedFlow()

    private val _profileBootstrapped = MutableStateFlow(false)
    val profileBootstrapped: StateFlow<Boolean> = _profileBootstrapped.asStateFlow()

    val syncInfo: StateFlow<SyncSnapshotInfo> = repository.syncInfo

    // Track seen notification IDs to fire local alert only for newly arriving unread items
    private var initialNotifLoadDone = false
    private val seenNotificationIds = mutableSetOf<String>()

    init {
        retryProfileBootstrap()
    }

    fun retryProfileBootstrap() {
        viewModelScope.launch {
            _profileBootstrapped.value = false
            val res = repository.ensureUserProfileExists(firebaseUser)
            res.onFailure { e ->
                Log.w(TAG, "Profile bootstrap failed", e)
                _feedback.emit(FeedbackEvent.Error(friendlyErrorMessage(e, "Could not initialize profile")))
            }
            _profileBootstrapped.value = true
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(friendlyErrorMessage(rootError, fallbackError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiState("Failed to load user profile")

    val currentProfile: StateFlow<UserProfile?> = profileState
        .map { (it as? UiState.Success)?.data }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val isAdminFlow: Flow<Boolean> = currentProfile
        .map { it?.hasAdminAccess == true }
        .distinctUntilChanged()

    val officeLocationState: StateFlow<UiState<OfficeLocationConfig?>> =
        repository.observeOfficeLocationConfig(currentUserId)
            .toUiState("Failed to load office location settings")

    val holidaysState: StateFlow<UiState<List<Holiday>>> =
        repository.observeHolidays(currentUserId)
            .toUiState("Failed to load holidays")

    val myAttendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        repository.observeMyAttendance(currentUserId)
            .toUiState("Failed to load attendance records")

    val myRegularisationsState: StateFlow<UiState<List<RegularisationRequest>>> =
        repository.observeMyRegularisationRequests(currentUserId)
            .toUiState("Failed to load regularisation requests")

    val managedRegularisationsState: StateFlow<UiState<List<RegularisationRequest>>> =
        repository.observeManagedRegularisationRequests(currentUserId)
            .toUiState("Failed to load team regularisation requests")

    val myLeaveRequestsState: StateFlow<UiState<List<LeaveRequest>>> =
        repository.observeMyLeaveRequests(currentUserId)
            .toUiState("Failed to load time-off requests")

    val myPayslipsState: StateFlow<UiState<List<Payslip>>> =
        repository.observeMyPayslips(currentUserId)
            .toUiState("Failed to load payslips")

    val myDocumentsState: StateFlow<UiState<List<EmployeeDocument>>> =
        repository.observeMyDocuments(currentUserId)
            .toUiState("Failed to load documents")

    val myResignationsState: StateFlow<UiState<List<ResignationRequest>>> =
        repository.observeMyResignations(currentUserId)
            .toUiState("Failed to load resignation status")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                repository.observeNotifications(currentUserId, isAdmin)
            }
            .map { list ->
                if (initialNotifLoadDone) {
                    list.firstOrNull { it.unread && it.id !in seenNotificationIds }?.let { newest ->
                        _feedback.tryEmit(FeedbackEvent.NewNotificationAlert(newest))
                    }
                } else {
                    initialNotifLoadDone = true
                }
                list.forEach { if (it.id.isNotBlank()) seenNotificationIds.add(it.id) }
                list
            }
            .toUiState("Failed to load notifications")

    // Admin-only real-time streams (strictly gated behind isAdminFlow == true)
    val allEmployeesState: StateFlow<UiState<List<UserProfile>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllEmployees(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load employee roster")

    val allAttendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllAttendance(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load company attendance")

    val allLeaveRequestsState: StateFlow<UiState<List<LeaveRequest>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllLeaveRequests(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load team time-off requests")

    val allRegularisationsState: StateFlow<UiState<List<RegularisationRequest>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllRegularisationRequests(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load company regularisation requests")

    val allPayslipsState: StateFlow<UiState<List<Payslip>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllPayslips(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load payroll records")

    val allDocumentsState: StateFlow<UiState<List<EmployeeDocument>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllDocuments(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load uploaded documents")

    val allResignationsState: StateFlow<UiState<List<ResignationRequest>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllResignations(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load resignation requests")

    fun computeAnalytics(
        employees: List<UserProfile>,
        attendance: List<AttendanceRecord>,
        leaves: List<LeaveRequest>
    ): HrAnalyticsSummary {
        val today = todayDateKey()
        val activeEmps = employees.filter { it.activeStatus == "ACTIVE" }
        val todayRecs = attendance.filter { it.dateKey == today }
        val presentToday = todayRecs.count { it.status == "PRESENT" || it.status == "LATE" || it.status == "HALF_DAY" }
        val lateToday = todayRecs.count { it.status == "LATE" }
        val pendingLeaves = leaves.count { it.parsedStatus == LeaveStatus.PENDING }
        val approvedLeaves = leaves.count { it.parsedStatus == LeaveStatus.APPROVED }

        val completedShifts = attendance.filter { it.hoursWorked > 0.0 }
        val avgHours = if (completedShifts.isNotEmpty()) {
            completedShifts.map { it.hoursWorked }.average()
        } else 0.0

        val baseHeadcount = activeEmps.size.coerceAtLeast(1)
        val attendanceRate = ((presentToday.toDouble() / baseHeadcount) * 100.0).toInt().coerceIn(0, 100)
        val onTimeFactor = if (presentToday > 0) {
            ((presentToday - lateToday).toDouble() / presentToday * 100.0).toInt()
        } else 100
        val hoursFactor = ((avgHours / CompanyConstants.SHIFT_DURATION_HOURS) * 100.0).toInt().coerceIn(0, 100)
        val productivityScore = if (attendance.isEmpty()) 0 else {
            (attendanceRate * 0.45 + onTimeFactor * 0.25 + hoursFactor * 0.30).toInt().coerceIn(0, 100)
        }

        // Last 7 days attendance trend
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = SimpleDateFormat("EEE", Locale.US)
        val weeklyCounts = mutableListOf<Pair<String, Int>>()
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        repeat(7) {
            val dKey = keyFmt.format(cal.time)
            val dLabel = labelFmt.format(cal.time).take(3)
            val count = attendance.count { it.dateKey == dKey && it.status != "ABSENT" }
            weeklyCounts.add(dLabel to count)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val deptCounts = activeEmps
            .groupingBy { it.department.ifBlank { "General" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        val leaveBreakdown = listOf(
            "Pending" to pendingLeaves,
            "Approved" to approvedLeaves,
            "Rejected" to leaves.count { it.parsedStatus == LeaveStatus.REJECTED }
        ).filter { it.second > 0 }

        return HrAnalyticsSummary(
            totalEmployees = employees.size,
            activeEmployees = activeEmps.size,
            presentToday = presentToday,
            lateToday = lateToday,
            pendingLeaves = pendingLeaves,
            approvedLeaves = approvedLeaves,
            avgHoursWorked = avgHours,
            attendanceRatePercent = attendanceRate,
            productivityScore = productivityScore,
            weeklyPresentCounts = weeklyCounts,
            departmentHeadcount = deptCounts,
            leaveBreakdown = leaveBreakdown
        )
    }

    // --- ACTIONS ---

    private fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _busy.value = true
            val result = block()
            _busy.value = false
            result.onSuccess {
                _feedback.emit(FeedbackEvent.Success(successMessage))
            }.onFailure { e ->
                _feedback.emit(FeedbackEvent.Error(friendlyErrorMessage(e)))
            }
        }
    }

    fun clockIn(location: WorkLocation, note: String, verifiedFix: DeviceLocationFix? = null) {
        val profile = currentProfile.value ?: return
        val officeConfig = (officeLocationState.value as? UiState.Success)?.data
            ?: OfficeLocationConfig.defaultOffice()
        runAction("Clocked in at ${location.label}") {
            repository.clockIn(profile, location, note, verifiedFix, officeConfig)
        }
    }

    fun saveOfficeLocation(
        officeName: String,
        officeAddress: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        enforceGeofence: Boolean
    ) {
        runAction("Office attendance circle saved (${radiusMeters.toInt()} m)") {
            repository.saveOfficeLocationConfig(
                officeName = officeName,
                officeAddress = officeAddress,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                enforceGeofence = enforceGeofence
            )
        }
    }

    fun clockOut(record: AttendanceRecord, note: String) {
        runAction("Clocked out • Shift logged") {
            repository.clockOut(record, note)
        }
    }

    fun submitRegularisationRequest(
        dateKey: String,
        requestedClockIn: String,
        requestedClockOut: String?,
        workLocation: WorkLocation,
        reason: String
    ) {
        val profile = currentProfile.value ?: return
        val approver = profile.reportingManagerName?.takeIf { it.isNotBlank() } ?: "HR Admin"
        runAction("Regularisation sent to $approver for approval") {
            repository.submitRegularisationRequest(
                profile = profile,
                dateKey = dateKey,
                requestedClockIn = requestedClockIn,
                requestedClockOut = requestedClockOut,
                workLocation = workLocation,
                reason = reason
            )
        }
    }

    fun cancelRegularisationRequest(requestId: String) {
        runAction("Regularisation request withdrawn") {
            repository.cancelRegularisationRequest(requestId)
        }
    }

    fun reviewRegularisationRequest(
        request: RegularisationRequest,
        decision: RegularisationStatus,
        comment: String
    ) {
        val reviewer = currentProfile.value ?: return
        val label = if (decision == RegularisationStatus.APPROVED) "approved & attendance updated" else "declined"
        runAction("Regularisation $label") {
            repository.reviewRegularisationRequest(request, decision, comment, reviewer)
        }
    }

    fun submitLeaveRequest(
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        daysCount: Long,
        reason: String
    ) {
        val profile = currentProfile.value ?: return
        runAction("Time-off request submitted for approval") {
            repository.submitLeaveRequest(profile, leaveType, startDate, endDate, daysCount, reason)
        }
    }

    fun cancelLeaveRequest(requestId: String) {
        runAction("Leave request cancelled") {
            repository.cancelLeaveRequest(requestId)
        }
    }

    fun reviewLeaveRequest(
        request: LeaveRequest,
        decision: LeaveStatus,
        comment: String,
        employeeProfile: UserProfile?
    ) {
        val reviewer = currentProfile.value ?: return
        val label = if (decision == LeaveStatus.APPROVED) "approved" else "declined"
        runAction("Request $label & employee notified") {
            repository.reviewLeaveRequest(request, decision, comment, reviewer, employeeProfile)
        }
    }

    fun updateMyProfile(fullName: String, phone: String, address: String, emergencyContact: String) {
        runAction("Profile updated") {
            repository.updatePersonalProfile(currentUserId, fullName, phone, address, emergencyContact)
        }
    }

    fun adminCreateEmployee(
        fullName: String,
        email: String,
        employeeCode: String,
        role: UserRole,
        department: String,
        designation: String,
        phone: String,
        address: String,
        emergencyContact: String,
        joinDate: String,
        monthlySalary: Double,
        annualLeaveBalance: Long,
        sickLeaveBalance: Long,
        activeStatus: String,
        reportingManagerId: String? = null,
        reportingManagerName: String? = null
    ) {
        runAction("Employee added to roster") {
            repository.adminCreateEmployee(
                fullName = fullName,
                email = email,
                employeeCode = employeeCode,
                role = role,
                department = department,
                designation = designation,
                phone = phone,
                address = address,
                emergencyContact = emergencyContact,
                joinDate = joinDate,
                monthlySalary = monthlySalary,
                annualLeaveBalance = annualLeaveBalance,
                sickLeaveBalance = sickLeaveBalance,
                activeStatus = activeStatus,
                reportingManagerId = reportingManagerId,
                reportingManagerName = reportingManagerName
            )
        }
    }

    fun adminUpdateEmployee(
        targetEmployee: UserProfile,
        fullName: String,
        phone: String,
        address: String,
        emergencyContact: String,
        joinDate: String,
        role: UserRole,
        department: String,
        designation: String,
        employeeCode: String,
        monthlySalary: Double,
        annualLeaveBalance: Long,
        sickLeaveBalance: Long,
        activeStatus: String,
        reportingManagerId: String? = null,
        reportingManagerName: String? = null
    ) {
        runAction("Employee record updated") {
            repository.adminUpdateEmployee(
                targetUserId = targetEmployee.userId,
                targetEmail = targetEmployee.email,
                previousRole = targetEmployee.parsedRole,
                fullName = fullName,
                phone = phone,
                address = address,
                emergencyContact = emergencyContact,
                joinDate = joinDate,
                role = role,
                department = department,
                designation = designation,
                employeeCode = employeeCode,
                monthlySalary = monthlySalary,
                annualLeaveBalance = annualLeaveBalance,
                sickLeaveBalance = sickLeaveBalance,
                activeStatus = activeStatus,
                reportingManagerId = reportingManagerId,
                reportingManagerName = reportingManagerName
            )
        }
    }

    fun adminDeletePreAddedEmployee(targetEmployee: UserProfile) {
        runAction("Removed ${targetEmployee.fullName} from roster") {
            repository.adminDeletePreAddedEmployee(targetEmployee.userId)
        }
    }

    fun adminLinkPreAddedToSignedInUser(
        preAdded: UserProfile,
        realUser: UserProfile,
        subordinates: List<UserProfile> = emptyList()
    ) {
        runAction("Merged details into ${realUser.fullName}'s signed-in account") {
            repository.adminLinkPreAddedToSignedInUser(preAdded, realUser, subordinates)
        }
    }

    fun publishPayslip(
        employee: UserProfile,
        periodMonth: String,
        periodKey: String,
        basicPay: Double,
        hra: Double,
        allowances: Double,
        deductions: Double,
        daysPresent: Long,
        daysAbsent: Long,
        paymentStatus: PaymentStatus,
        notes: String,
        existingPayslip: Payslip? = null
    ) {
        val admin = currentProfile.value ?: return
        val label = if (existingPayslip != null) "updated" else "published"
        runAction("Payslip $label for ${employee.fullName}") {
            repository.publishPayslip(
                employee = employee,
                periodMonth = periodMonth,
                periodKey = periodKey,
                basicPay = basicPay,
                hra = hra,
                allowances = allowances,
                deductions = deductions,
                daysPresent = daysPresent,
                daysAbsent = daysAbsent,
                paymentStatus = paymentStatus,
                notes = notes,
                adminProfile = admin,
                existingPayslip = existingPayslip
            )
        }
    }

    fun uploadEmployeeDocument(
        targetUserId: String,
        targetEmployeeName: String,
        category: DocumentCategory,
        title: String,
        fileName: String,
        mimeType: String,
        rawBytes: ByteArray,
        notes: String
    ) {
        val admin = currentProfile.value ?: return
        runAction("Uploaded \"$title\" for $targetEmployeeName") {
            repository.uploadEmployeeDocument(
                targetUserId = targetUserId,
                targetEmployeeName = targetEmployeeName,
                category = category,
                title = title,
                fileName = fileName,
                mimeType = mimeType,
                rawBytes = rawBytes,
                notes = notes,
                adminProfile = admin
            )
        }
    }

    fun deleteEmployeeDocument(doc: EmployeeDocument) {
        runAction("Deleted \"${doc.title}\"") {
            repository.deleteEmployeeDocument(doc)
        }
    }

    fun downloadEmployeeDocument(doc: EmployeeDocument, onReady: (ByteArray) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.downloadDocumentBytes(doc.id)
            _busy.value = false
            result.onSuccess { bytes ->
                onReady(bytes)
            }.onFailure { e ->
                _feedback.emit(FeedbackEvent.Error(friendlyErrorMessage(e, "Failed to download document")))
            }
        }
    }

    fun submitResignationRequest(
        proposedLastWorkingDay: String,
        reason: String,
        handoverNotes: String
    ) {
        val profile = currentProfile.value ?: return
        runAction("Resignation submitted to HR (1-month notice period)") {
            repository.submitResignationRequest(
                profile = profile,
                proposedLastWorkingDay = proposedLastWorkingDay,
                reason = reason,
                handoverNotes = handoverNotes
            )
        }
    }

    fun withdrawResignationRequest(requestId: String) {
        runAction("Resignation request withdrawn") {
            repository.withdrawResignationRequest(requestId)
        }
    }

    fun reviewResignationRequest(
        request: ResignationRequest,
        decision: ResignationStatus,
        approvedLastWorkingDay: String?,
        comment: String
    ) {
        val reviewer = currentProfile.value ?: return
        val label = if (decision == ResignationStatus.APPROVED) "accepted" else "declined"
        runAction("Resignation $label & employee notified") {
            repository.reviewResignationRequest(
                request = request,
                decision = decision,
                approvedLastWorkingDay = approvedLastWorkingDay,
                comment = comment,
                reviewerProfile = reviewer
            )
        }
    }

    fun saveHoliday(
        existingHoliday: Holiday?,
        name: String,
        dateKey: String,
        type: HolidayType,
        description: String
    ) {
        val actionLabel = if (existingHoliday == null) "Holiday added: $name" else "Holiday updated: $name"
        runAction(actionLabel) {
            repository.saveHoliday(
                existingHoliday = existingHoliday,
                name = name,
                dateKey = dateKey,
                type = type,
                description = description
            )
        }
    }

    fun deleteHoliday(holiday: Holiday) {
        runAction("Removed holiday: ${holiday.name}") {
            repository.deleteHoliday(holiday.id)
        }
    }

    fun showMessage(message: String, isError: Boolean = false) {
        viewModelScope.launch {
            _feedback.emit(if (isError) FeedbackEvent.Error(message) else FeedbackEvent.Success(message))
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun markAllNotificationsRead(list: List<AppNotification>) {
        viewModelScope.launch {
            repository.markAllNotificationsRead(list)
        }
    }

    fun requestAccountDeletion(reason: String) {
        val profile = currentProfile.value ?: return
        runAction("Account deletion request sent to HR Admin") {
            repository.requestAccountDeletion(profile, reason)
        }
    }

    companion object {
        private const val TAG = "ShubhyogVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
