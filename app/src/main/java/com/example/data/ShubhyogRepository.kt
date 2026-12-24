package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

class ShubhyogRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    private val _syncInfo = MutableStateFlow(SyncSnapshotInfo())
    val syncInfo: StateFlow<SyncSnapshotInfo> = _syncInfo.asStateFlow()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun updateSyncMetadata(hasPendingWrites: Boolean, fromCache: Boolean) {
        _syncInfo.value = SyncSnapshotInfo(
            hasPendingWrites = hasPendingWrites,
            fromCache = fromCache
        )
    }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- USER PROFILE & RBAC ---

    suspend fun ensureUserProfileExists(user: FirebaseUser): Result<UserProfile> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Authenticated user mismatch." }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existingProfile = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existingProfile != null) {
                    return Result.success(existingProfile)
                }
            }

            val email = user.email?.takeIf { it.trim().length >= 3 } ?: "no-email@shubhyog.local"
            val isBootstrappedAdmin = user.email.equals(
                CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                ignoreCase = true
            ) && user.isEmailVerified
            val assignedRole = if (isBootstrappedAdmin) "ADMIN" else "EMPLOYEE"
            val empCode = if (isBootstrappedAdmin) {
                "SA-ADMIN"
            } else {
                "SA-${1000 + abs(uid.hashCode() % 9000)}"
            }
            val displayName = user.displayName?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@").replaceFirstChar { it.uppercase() }.ifBlank { "Team Member" }
            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "employeeCode" to empCode,
                "fullName" to displayName.take(100),
                "email" to email.take(150),
                "role" to assignedRole,
                "department" to if (isBootstrappedAdmin) "Management" else "Operations",
                "designation" to if (isBootstrappedAdmin) "Managing Director" else "Associate",
                "phone" to "",
                "address" to "",
                "emergencyContact" to "",
                "joinDate" to todayKey,
                "monthlySalary" to if (isBootstrappedAdmin) 0.0 else 45000.0,
                "annualLeaveBalance" to 18L,
                "sickLeaveBalance" to 12L,
                "activeStatus" to "ACTIVE",
                "photoUrl" to user.photoUrl?.toString()?.take(600),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            val created = docRef.get().await().toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(
                id = uid,
                userId = uid,
                employeeCode = empCode,
                fullName = displayName,
                email = email,
                role = assignedRole,
                department = if (isBootstrappedAdmin) "Management" else "Operations",
                designation = if (isBootstrappedAdmin) "Managing Director" else "Associate",
                joinDate = todayKey,
                monthlySalary = if (isBootstrappedAdmin) 0.0 else 45000.0
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeAllEmployees(adminUid: String): Flow<List<UserProfile>> = flow {
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName.lowercase(Locale.ROOT) }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun updatePersonalProfile(
        userId: String,
        fullName: String,
        phone: String,
        address: String,
        emergencyContact: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cannot edit another user's profile." }
            val trimmedName = fullName.trim()
            require(trimmedName.length in 1..100) { "Full name must be between 1 and 100 characters." }
            val payload = mapOf(
                "fullName" to trimmedName,
                "phone" to phone.trim().take(30),
                "address" to address.trim().take(300),
                "emergencyContact" to emergencyContact.trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(userId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateEmployee(
        targetUserId: String,
        targetEmail: String,
        previousRole: UserRole,
        role: UserRole,
        department: String,
        designation: String,
        employeeCode: String,
        monthlySalary: Double,
        annualLeaveBalance: Long,
        sickLeaveBalance: Long,
        activeStatus: String
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            val adminUid = requireUserId()
            require(department.trim().length in 1..80) { "Department is required." }
            require(designation.trim().length in 1..80) { "Designation is required." }
            require(employeeCode.trim().length in 2..32) { "Employee code must be at least 2 characters." }
            require(monthlySalary in 0.0..100_000_000.0) { "Invalid monthly salary amount." }

            val isTargetBootstrapped = targetEmail.equals(
                CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                ignoreCase = true
            )
            val safeRole = if (targetUserId == adminUid || isTargetBootstrapped) UserRole.ADMIN else role

            val updates = mapOf(
                "role" to safeRole.name,
                "department" to department.trim(),
                "designation" to designation.trim(),
                "employeeCode" to employeeCode.trim().uppercase(Locale.ROOT),
                "monthlySalary" to monthlySalary,
                "annualLeaveBalance" to annualLeaveBalance.coerceIn(0L, 365L),
                "sickLeaveBalance" to sickLeaveBalance.coerceIn(0L, 365L),
                "activeStatus" to if (activeStatus == "INACTIVE") "INACTIVE" else "ACTIVE",
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.update(db.collection("users").document(targetUserId), updates)

            // Keep /admins/{uid} RBAC registry strictly in sync with /users/{uid}.role
            if (safeRole != previousRole && targetUserId != adminUid && !isTargetBootstrapped) {
                val adminRef = db.collection("admins").document(targetUserId)
                if (safeRole == UserRole.ADMIN) {
                    val existsAlready = try {
                        adminRef.get().await().exists()
                    } catch (_: Exception) {
                        false
                    }
                    if (!existsAlready) {
                        batch.set(
                            adminRef,
                            mapOf(
                                "userId" to targetUserId,
                                "grantedBy" to adminUid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    batch.delete(adminRef)
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ATTENDANCE ---

    fun observeMyAttendance(userId: String): Flow<List<AttendanceRecord>> = flow {
        val path = "attendance"
        emitAll(
            db.collection("attendance")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateKey }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeAllAttendance(adminUid: String): Flow<List<AttendanceRecord>> = flow {
        val path = "attendance"
        emitAll(
            db.collection("attendance")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.clockInTime ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun clockIn(
        profile: UserProfile,
        location: WorkLocation,
        note: String?
    ): Result<Unit> {
        val dateCompact = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val timeDisplay = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
        val recordId = "${profile.userId}_$dateCompact"
        val path = "attendance/$recordId"

        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Session mismatch." }

            val cal = Calendar.getInstance()
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val minute = cal.get(Calendar.MINUTE)
            val status = if (hour > 9 || (hour == 9 && minute > 30)) "LATE" else "PRESENT"

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "employeeName" to profile.fullName.ifBlank { "Team Member" }.take(100),
                "department" to profile.department.ifBlank { "Operations" }.take(80),
                "dateKey" to dateKey,
                "status" to status,
                "workLocation" to location.name,
                "clockInTime" to FieldValue.serverTimestamp(),
                "clockInDisplay" to timeDisplay,
                "hoursWorked" to 0.0,
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("attendance").document(recordId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clockOut(
        record: AttendanceRecord,
        note: String?
    ): Result<Unit> {
        val recordId = record.id.ifBlank {
            "${record.userId}_${record.dateKey.replace("-", "")}"
        }
        val path = "attendance/$recordId"
        return try {
            val uid = requireUserId()
            check(uid == record.userId) { "Cannot clock out for another employee." }
            val nowMs = System.currentTimeMillis()
            val inMs = record.clockInTime?.toDate()?.time ?: (nowMs - 3600_000L)
            val elapsedHours = max(0.01, (nowMs - inMs) / 3_600_000.0).coerceAtMost(24.0)
            val roundedHours = Math.round(elapsedHours * 100.0) / 100.0
            val outDisplay = SimpleDateFormat("hh:mm a", Locale.US).format(Date(nowMs))

            val updates = mutableMapOf<String, Any?>(
                "clockOutTime" to FieldValue.serverTimestamp(),
                "clockOutDisplay" to outDisplay,
                "hoursWorked" to roundedHours,
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("attendance").document(recordId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- LEAVE REQUESTS & APPROVALS ---

    fun observeMyLeaveRequests(userId: String): Flow<List<LeaveRequest>> = flow {
        val path = "leave_requests"
        emitAll(
            db.collection("leave_requests")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(LeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeAllLeaveRequests(adminUid: String): Flow<List<LeaveRequest>> = flow {
        val path = "leave_requests"
        emitAll(
            db.collection("leave_requests")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(LeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun submitLeaveRequest(
        profile: UserProfile,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        daysCount: Long,
        reason: String
    ): Result<Unit> {
        val path = "leave_requests"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Session mismatch." }
            val cleanReason = reason.trim()
            require(cleanReason.length in 2..500) { "Please provide a brief reason (2–500 characters)." }
            require(daysCount in 1L..90L) { "Leave duration must be between 1 and 90 days." }
            require(startDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Invalid start date format." }
            require(endDate.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Invalid end date format." }

            val batch = db.batch()
            val reqRef = db.collection("leave_requests").document()
            val reqPayload = mapOf(
                "userId" to uid,
                "employeeName" to profile.fullName.ifBlank { "Team Member" }.take(100),
                "department" to profile.department.ifBlank { "Operations" }.take(80),
                "leaveType" to leaveType.name,
                "startDate" to startDate,
                "endDate" to endDate,
                "daysCount" to daysCount,
                "reason" to cleanReason,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(reqRef, reqPayload)

            // Real-time notification to HR Admin queue
            val notifRef = db.collection("notifications").document()
            val notifPayload = mapOf(
                "recipientUid" to CompanyConstants.ADMIN_GROUP_RECIPIENT,
                "targetRole" to "ADMIN",
                "senderName" to profile.fullName.ifBlank { "Employee" }.take(100),
                "title" to "New ${leaveType.label} Request",
                "message" to "${profile.fullName} requested $daysCount day(s) from $startDate to $endDate.",
                "category" to "LEAVE",
                "readState" to "UNREAD",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(notifRef, notifPayload)

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelLeaveRequest(requestId: String): Result<Unit> {
        val path = "leave_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Invalid request ID." }
            db.collection("leave_requests").document(requestId).update(
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewLeaveRequest(
        request: LeaveRequest,
        decision: LeaveStatus,
        comment: String,
        reviewerProfile: UserProfile,
        employeeProfile: UserProfile?
    ): Result<Unit> {
        val path = "leave_requests/${request.id}"
        return try {
            val adminUid = requireUserId()
            require(decision == LeaveStatus.APPROVED || decision == LeaveStatus.REJECTED) {
                "Decision must be Approved or Rejected."
            }
            val batch = db.batch()
            val reqRef = db.collection("leave_requests").document(request.id)
            val updates = mutableMapOf<String, Any?>(
                "status" to decision.name,
                "managerComment" to comment.trim().takeIf { it.isNotEmpty() }?.take(500),
                "reviewedBy" to adminUid,
                "reviewedByName" to reviewerProfile.fullName.ifBlank { "HR Admin" }.take(100),
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.update(reqRef, updates)

            // Deduct leave balance atomically when approving for first time
            if (decision == LeaveStatus.APPROVED && request.parsedStatus == LeaveStatus.PENDING && employeeProfile != null) {
                val empRef = db.collection("users").document(employeeProfile.userId)
                when (request.parsedType) {
                    LeaveType.ANNUAL, LeaveType.CASUAL -> {
                        val nextBal = (employeeProfile.annualLeaveBalance - request.daysCount).coerceAtLeast(0L)
                        batch.update(empRef, mapOf("annualLeaveBalance" to nextBal, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    LeaveType.SICK -> {
                        val nextBal = (employeeProfile.sickLeaveBalance - request.daysCount).coerceAtLeast(0L)
                        batch.update(empRef, mapOf("sickLeaveBalance" to nextBal, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    LeaveType.UNPAID -> Unit
                }
            }

            // Send real-time notification back to employee
            val notifRef = db.collection("notifications").document()
            val statusWord = if (decision == LeaveStatus.APPROVED) "Approved" else "Declined"
            val commentSuffix = if (comment.isNotBlank()) " — \"${comment.trim().take(120)}\"" else ""
            batch.set(
                notifRef,
                mapOf(
                    "recipientUid" to request.userId,
                    "targetRole" to "USER",
                    "senderName" to reviewerProfile.fullName.ifBlank { "HR Admin" }.take(100),
                    "title" to "${request.parsedType.label} $statusWord",
                    "message" to "Your request for ${request.startDate} to ${request.endDate} was $statusWord$commentSuffix",
                    "category" to "LEAVE",
                    "readState" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PAYSLIPS ---

    fun observeMyPayslips(userId: String): Flow<List<Payslip>> = flow {
        val path = "payslips"
        emitAll(
            db.collection("payslips")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(Payslip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.periodKey }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeAllPayslips(adminUid: String): Flow<List<Payslip>> = flow {
        val path = "payslips"
        emitAll(
            db.collection("payslips")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(Payslip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.periodKey }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun publishPayslip(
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
        notes: String?,
        adminProfile: UserProfile,
        existingPayslip: Payslip? = null
    ): Result<Unit> {
        val path = "payslips"
        return try {
            val adminUid = requireUserId()
            val netPay = (basicPay + hra + allowances - deductions).coerceAtLeast(0.0)
            require(periodMonth.trim().length in 3..40) { "Please enter a valid pay month label." }
            require(periodKey.matches(Regex("^\\d{4}-\\d{2}$"))) { "Invalid period key (expected YYYY-MM)." }
            val docId = "${employee.userId}_${periodKey.replace("-", "")}"
            val batch = db.batch()
            val payRef = db.collection("payslips").document(docId)

            val isUpdate = existingPayslip != null || try {
                payRef.get().await().exists()
            } catch (_: Exception) {
                false
            }

            if (isUpdate) {
                // Partial update preserves immutable userId, issuedBy, and createdAt
                val updatePayload = mutableMapOf<String, Any?>(
                    "basicPay" to basicPay.coerceAtLeast(0.0),
                    "hra" to hra.coerceAtLeast(0.0),
                    "allowances" to allowances.coerceAtLeast(0.0),
                    "deductions" to deductions.coerceAtLeast(0.0),
                    "netPay" to netPay,
                    "daysPresent" to daysPresent.coerceIn(0L, 31L),
                    "daysAbsent" to daysAbsent.coerceIn(0L, 31L),
                    "paymentStatus" to paymentStatus.name,
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(payRef, updatePayload)
            } else {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to employee.userId,
                    "employeeName" to employee.fullName.take(100),
                    "employeeCode" to employee.employeeCode.take(32),
                    "department" to employee.department.take(80),
                    "designation" to employee.designation.take(80),
                    "periodMonth" to periodMonth.trim().take(40),
                    "periodKey" to periodKey,
                    "basicPay" to basicPay.coerceAtLeast(0.0),
                    "hra" to hra.coerceAtLeast(0.0),
                    "allowances" to allowances.coerceAtLeast(0.0),
                    "deductions" to deductions.coerceAtLeast(0.0),
                    "netPay" to netPay,
                    "daysPresent" to daysPresent.coerceIn(0L, 31L),
                    "daysAbsent" to daysAbsent.coerceIn(0L, 31L),
                    "paymentStatus" to paymentStatus.name,
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                    "issuedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(payRef, createPayload)
            }

            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                mapOf(
                    "recipientUid" to employee.userId,
                    "targetRole" to "USER",
                    "senderName" to adminProfile.fullName.ifBlank { "Shubhyog Payroll" }.take(100),
                    "title" to (if (isUpdate) "Payslip Updated • $periodMonth" else "Payslip Ready • $periodMonth"),
                    "message" to "Your $periodMonth payslip is available to view and download as PDF.",
                    "category" to "PAYSLIP",
                    "readState" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- REAL-TIME NOTIFICATIONS ---

    fun observeNotifications(userId: String, isAdmin: Boolean): Flow<List<AppNotification>> = flow {
        val personalFlow = db.collection("notifications")
            .whereEqualTo("recipientUid", userId)
            .snapshots()
            .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(userId, OperationType.LIST, "notifications")

        if (!isAdmin) {
            emitAll(personalFlow.map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } })
        } else {
            val adminGroupFlow = db.collection("notifications")
                .whereEqualTo("targetRole", "ADMIN")
                .snapshots()
                .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(userId, OperationType.LIST, "notifications")

            emitAll(
                combine(personalFlow, adminGroupFlow) { personal, adminList ->
                    (personal + adminList)
                        .distinctBy { it.id }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
            )
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "readState" to "READ",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> {
        return try {
            requireUserId()
            val unread = notifications.filter { it.unread && it.id.isNotBlank() }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unread.take(50).forEach { notif ->
                val ref = db.collection("notifications").document(notif.id)
                batch.update(ref, mapOf("readState" to "READ", "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun requestAccountDeletion(
        profile: UserProfile,
        reason: String
    ): Result<Unit> {
        val path = "notifications"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Session mismatch." }
            val cleanReason = reason.trim().take(200)
            val reasonSuffix = if (cleanReason.isNotEmpty()) " Reason: $cleanReason" else ""
            val batch = db.batch()

            val adminNotifRef = db.collection("notifications").document()
            batch.set(
                adminNotifRef,
                mapOf(
                    "recipientUid" to CompanyConstants.ADMIN_GROUP_RECIPIENT,
                    "targetRole" to "ADMIN",
                    "senderName" to profile.fullName.ifBlank { "Employee" }.take(100),
                    "title" to "Account Deletion Request",
                    "message" to "${profile.fullName} (${profile.email}, ${profile.employeeCode}) requested account and data deletion.$reasonSuffix".take(500),
                    "category" to "SYSTEM",
                    "readState" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val userNotifRef = db.collection("notifications").document()
            batch.set(
                userNotifRef,
                mapOf(
                    "recipientUid" to uid,
                    "targetRole" to "USER",
                    "senderName" to "Shubhyog Privacy Desk",
                    "title" to "Deletion Request Received",
                    "message" to "Your account deletion request has been submitted to HR Admin (${CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL}).",
                    "category" to "SYSTEM",
                    "readState" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    companion object {
        @Volatile
        private var configured = false

        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            val dbId = context.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(dbId)
            if (!configured) {
                synchronized(this) {
                    if (!configured) {
                        try {
                            val settings = FirebaseFirestoreSettings.Builder()
                                .setLocalCacheSettings(
                                    PersistentCacheSettings.newBuilder()
                                        .setSizeBytes(50L * 1024L * 1024L) // 50 MB offline cache
                                        .build()
                                )
                                .build()
                            instance.firestoreSettings = settings
                        } catch (_: Exception) {
                            // Already initialized by an earlier call
                        }
                        configured = true
                    }
                }
            }
            return instance
        }
    }
}
