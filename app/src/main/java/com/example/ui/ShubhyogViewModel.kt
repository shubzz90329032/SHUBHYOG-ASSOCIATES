package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppNotification
import com.example.data.AttendanceRecord
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.PaymentStatus
import com.example.data.Payslip
import com.example.data.ShubhyogRepository
import com.example.data.SyncSnapshotInfo
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.WorkLocation
import com.example.data.friendlyErrorMessage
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

    val myAttendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        repository.observeMyAttendance(currentUserId)
            .toUiState("Failed to load attendance records")

    val myLeaveRequestsState: StateFlow<UiState<List<LeaveRequest>>> =
        repository.observeMyLeaveRequests(currentUserId)
            .toUiState("Failed to load time-off requests")

    val myPayslipsState: StateFlow<UiState<List<Payslip>>> =
        repository.observeMyPayslips(currentUserId)
            .toUiState("Failed to load payslips")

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

    val allPayslipsState: StateFlow<UiState<List<Payslip>>> =
        isAdminFlow
            .flatMapLatest { isAdmin ->
                if (isAdmin) repository.observeAllPayslips(currentUserId) else flowOf(emptyList())
            }
            .toUiState("Failed to load payroll records")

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
        val hoursFactor = ((avgHours / 8.0) * 100.0).toInt().coerceIn(0, 100)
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

    fun clockIn(location: WorkLocation, note: String) {
        val profile = currentProfile.value ?: return
        runAction("Clocked in at ${location.label}") {
            repository.clockIn(profile, location, note)
        }
    }

    fun clockOut(record: AttendanceRecord, note: String) {
        runAction("Clocked out • Shift logged") {
            repository.clockOut(record, note)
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

    fun adminUpdateEmployee(
        targetEmployee: UserProfile,
        role: UserRole,
        department: String,
        designation: String,
        employeeCode: String,
        monthlySalary: Double,
        annualLeaveBalance: Long,
        sickLeaveBalance: Long,
        activeStatus: String
    ) {
        runAction("Employee record updated") {
            repository.adminUpdateEmployee(
                targetUserId = targetEmployee.userId,
                targetEmail = targetEmployee.email,
                previousRole = targetEmployee.parsedRole,
                role = role,
                department = department,
                designation = designation,
                employeeCode = employeeCode,
                monthlySalary = monthlySalary,
                annualLeaveBalance = annualLeaveBalance,
                sickLeaveBalance = sickLeaveBalance,
                activeStatus = activeStatus
            )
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
