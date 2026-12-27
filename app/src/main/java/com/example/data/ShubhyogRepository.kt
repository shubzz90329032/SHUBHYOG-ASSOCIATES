package com.example.data

import android.content.Context
import com.example.R
import com.example.util.ALLOWED_DOCUMENT_MIME_TYPES
import com.example.util.DeviceLocationFix
import com.example.util.addOneCalendarMonth
import com.example.util.calculateHoursBetweenTimes
import com.example.util.decodeDocumentChunksToBytes
import com.example.util.encodeDocumentBytesToChunks
import com.example.util.evaluateGeofence
import com.example.util.isNoticePeriodSatisfied
import com.example.util.isValidDateKey
import com.example.util.isWithinOfficialHours
import com.example.util.parseDisplayTimeToDate
import com.example.util.sanitizeDocumentFileName
import com.example.util.todayDateKey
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
import java.security.MessageDigest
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

    private fun buildPreRegisteredUserId(email: String): String {
        val normalized = email.trim().lowercase(Locale.ROOT)
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(20)
        return "pre_$hex"
    }

    suspend fun adminCreateEmployee(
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
    ): Result<Unit> {
        val normalizedEmail = email.trim().lowercase(Locale.ROOT)
        val preId = buildPreRegisteredUserId(normalizedEmail)
        val path = "users/$preId"
        return try {
            requireUserId()
            val cleanName = fullName.trim()
            require(cleanName.length in 1..100) { "Full name is required (max 100 characters)." }
            require(normalizedEmail.length in 3..150 && normalizedEmail.contains("@")) {
                "Enter a valid email address."
            }
            val cleanCode = employeeCode.trim().uppercase(Locale.ROOT)
            require(cleanCode.length in 2..32) { "Employee code must be at least 2 characters." }
            require(department.trim().length in 1..80) { "Department is required." }
            require(designation.trim().length in 1..80) { "Designation is required." }
            require(monthlySalary in 0.0..100_000_000.0) { "Invalid monthly salary amount." }

            val docRef = db.collection("users").document(preId)
            val alreadyExists = try {
                docRef.get().await().exists()
            } catch (_: Exception) {
                false
            }
            if (alreadyExists) {
                return Result.failure(IllegalStateException("An employee with email $normalizedEmail already exists in your roster."))
            }

            val cleanJoinDate = joinDate.trim().takeIf { it.length in 4..20 }
                ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val cleanMgrId = reportingManagerId?.trim()?.takeIf { it.isNotEmpty() && it != preId }?.take(128)
            val cleanMgrName = if (cleanMgrId != null) {
                reportingManagerName?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
            } else null

            val payload = mutableMapOf<String, Any?>(
                "userId" to preId,
                "employeeCode" to cleanCode,
                "fullName" to cleanName,
                "email" to normalizedEmail,
                "role" to role.name,
                "department" to department.trim().take(80),
                "designation" to designation.trim().take(80),
                "phone" to phone.trim().take(30),
                "address" to address.trim().take(300),
                "emergencyContact" to emergencyContact.trim().take(120),
                "joinDate" to cleanJoinDate,
                "monthlySalary" to monthlySalary,
                "annualLeaveBalance" to annualLeaveBalance.coerceIn(0L, 365L),
                "sickLeaveBalance" to sickLeaveBalance.coerceIn(0L, 365L),
                "activeStatus" to if (activeStatus == "INACTIVE") "INACTIVE" else "ACTIVE",
                "reportingManagerId" to cleanMgrId,
                "reportingManagerName" to cleanMgrName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateEmployee(
        targetUserId: String,
        targetEmail: String,
        previousRole: UserRole,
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
    ): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            val adminUid = requireUserId()
            val cleanName = fullName.trim()
            require(cleanName.length in 1..100) { "Full name is required." }
            require(department.trim().length in 1..80) { "Department is required." }
            require(designation.trim().length in 1..80) { "Designation is required." }
            require(employeeCode.trim().length in 2..32) { "Employee code must be at least 2 characters." }
            require(monthlySalary in 0.0..100_000_000.0) { "Invalid monthly salary amount." }

            val isPreAdded = targetUserId.startsWith("pre_")
            val isTargetBootstrapped = targetEmail.equals(
                CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                ignoreCase = true
            )
            val safeRole = if (targetUserId == adminUid || isTargetBootstrapped) UserRole.ADMIN else role
            val cleanJoinDate = joinDate.trim().takeIf { it.length in 4..20 }
                ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val cleanMgrId = reportingManagerId?.trim()?.takeIf { it.isNotEmpty() && it != targetUserId }?.take(128)
            val cleanMgrName = if (cleanMgrId != null) {
                reportingManagerName?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
            } else null

            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "phone" to phone.trim().take(30),
                "address" to address.trim().take(300),
                "emergencyContact" to emergencyContact.trim().take(120),
                "joinDate" to cleanJoinDate,
                "role" to safeRole.name,
                "department" to department.trim(),
                "designation" to designation.trim(),
                "employeeCode" to employeeCode.trim().uppercase(Locale.ROOT),
                "monthlySalary" to monthlySalary,
                "annualLeaveBalance" to annualLeaveBalance.coerceIn(0L, 365L),
                "sickLeaveBalance" to sickLeaveBalance.coerceIn(0L, 365L),
                "activeStatus" to if (activeStatus == "INACTIVE") "INACTIVE" else "ACTIVE",
                "reportingManagerId" to (cleanMgrId ?: FieldValue.delete()),
                "reportingManagerName" to (cleanMgrName ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.update(db.collection("users").document(targetUserId), updates)

            // Keep /admins/{uid} RBAC registry strictly in sync with /users/{uid}.role for real signed-in users
            if (!isPreAdded && safeRole != previousRole && targetUserId != adminUid && !isTargetBootstrapped) {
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

    suspend fun adminDeletePreAddedEmployee(targetUserId: String): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            val adminUid = requireUserId()
            require(targetUserId.startsWith("pre_") && targetUserId != adminUid) {
                "Only pre-added employee records can be removed here."
            }
            db.collection("users").document(targetUserId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminLinkPreAddedToSignedInUser(
        preAdded: UserProfile,
        realUser: UserProfile,
        subordinates: List<UserProfile> = emptyList()
    ): Result<Unit> {
        val path = "users/${realUser.userId}"
        return try {
            val adminUid = requireUserId()
            require(preAdded.isPreRegistered && !realUser.isPreRegistered) {
                "Invalid employee records for linking."
            }
            val isRealBootstrapped = realUser.email.equals(
                CompanyConstants.BOOTSTRAPPED_ADMIN_EMAIL,
                ignoreCase = true
            )
            val targetRole = if (realUser.userId == adminUid || isRealBootstrapped) {
                UserRole.ADMIN
            } else {
                preAdded.parsedRole
            }

            val mergedName = preAdded.fullName.ifBlank { realUser.fullName }
            val mergedMgrId = preAdded.reportingManagerId?.takeIf { it.isNotBlank() && it != realUser.userId }
                ?: realUser.reportingManagerId?.takeIf { it.isNotBlank() && it != realUser.userId }
            val mergedMgrName = if (mergedMgrId != null) {
                preAdded.reportingManagerName?.takeIf { it.isNotBlank() }
                    ?: realUser.reportingManagerName?.takeIf { it.isNotBlank() }
            } else null

            val batch = db.batch()
            val updatePayload = mutableMapOf<String, Any>(
                "employeeCode" to preAdded.employeeCode.ifBlank { realUser.employeeCode },
                "fullName" to mergedName,
                "role" to targetRole.name,
                "department" to preAdded.department.ifBlank { realUser.department },
                "designation" to preAdded.designation.ifBlank { realUser.designation },
                "phone" to preAdded.phone.ifBlank { realUser.phone },
                "address" to preAdded.address.ifBlank { realUser.address },
                "emergencyContact" to preAdded.emergencyContact.ifBlank { realUser.emergencyContact },
                "joinDate" to preAdded.joinDate.ifBlank { realUser.joinDate },
                "monthlySalary" to preAdded.monthlySalary,
                "annualLeaveBalance" to preAdded.annualLeaveBalance.coerceIn(0L, 365L),
                "sickLeaveBalance" to preAdded.sickLeaveBalance.coerceIn(0L, 365L),
                "activeStatus" to if (preAdded.activeStatus == "INACTIVE") "INACTIVE" else "ACTIVE",
                "reportingManagerId" to (mergedMgrId ?: FieldValue.delete()),
                "reportingManagerName" to (mergedMgrName ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.update(db.collection("users").document(realUser.userId), updatePayload)

            // Re-point any employees who reported to the pre-added record onto the real signed-in UID
            subordinates.filter { it.userId != realUser.userId && it.reportingManagerId == preAdded.userId }.forEach { sub ->
                batch.update(
                    db.collection("users").document(sub.userId),
                    mapOf(
                        "reportingManagerId" to realUser.userId,
                        "reportingManagerName" to mergedName.take(100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (targetRole == UserRole.ADMIN && realUser.parsedRole != UserRole.ADMIN && realUser.userId != adminUid) {
                val adminRef = db.collection("admins").document(realUser.userId)
                val existsAlready = try {
                    adminRef.get().await().exists()
                } catch (_: Exception) {
                    false
                }
                if (!existsAlready) {
                    batch.set(
                        adminRef,
                        mapOf(
                            "userId" to realUser.userId,
                            "grantedBy" to adminUid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.delete(db.collection("users").document(preAdded.userId))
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

    // --- OFFICE GEOFENCE SETTINGS ---

    fun observeOfficeLocationConfig(userId: String): Flow<OfficeLocationConfig?> = flow {
        val path = "company_settings/${CompanyConstants.OFFICE_GEOFENCE_DOC_ID}"
        emitAll(
            db.collection("company_settings")
                .document(CompanyConstants.OFFICE_GEOFENCE_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    if (!snapshot.exists()) OfficeLocationConfig.defaultOffice()
                    else snapshot.toObject(
                        OfficeLocationConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: OfficeLocationConfig.defaultOffice()
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    suspend fun saveOfficeLocationConfig(
        officeName: String,
        officeAddress: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        enforceGeofence: Boolean
    ): Result<Unit> {
        val path = "company_settings/${CompanyConstants.OFFICE_GEOFENCE_DOC_ID}"
        return try {
            val uid = requireUserId()
            val cleanName = officeName.trim().take(120)
            if (cleanName.isEmpty()) {
                return Result.failure(IllegalArgumentException("Office name is required."))
            }
            if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0 || (latitude == 0.0 && longitude == 0.0)) {
                return Result.failure(IllegalArgumentException("Valid office latitude and longitude are required."))
            }
            val cleanRadius = radiusMeters.coerceIn(25.0, 5000.0)
            val payload = mapOf(
                "officeName" to cleanName,
                "officeAddress" to officeAddress.trim().take(300),
                "latitude" to latitude,
                "longitude" to longitude,
                "radiusMeters" to cleanRadius,
                "enforceGeofence" to enforceGeofence,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("company_settings")
                .document(CompanyConstants.OFFICE_GEOFENCE_DOC_ID)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clockIn(
        profile: UserProfile,
        location: WorkLocation,
        note: String?,
        verifiedFix: DeviceLocationFix? = null,
        officeConfig: OfficeLocationConfig? = null
    ): Result<Unit> {
        val dateCompact = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val timeDisplay = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
        val recordId = "${profile.userId}_$dateCompact"
        val path = "attendance/$recordId"

        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Session mismatch." }

            val now = Date()
            if (!isWithinOfficialHours(now)) {
                return Result.failure(
                    IllegalStateException(
                        "Login is only allowed during official hours (${CompanyConstants.SHIFT_HOURS_LABEL}). " +
                            "If you missed login, please submit a Regularisation request."
                    )
                )
            }

            var recordedLat: Double? = null
            var recordedLng: Double? = null
            var recordedDistance: Double? = null

            if (officeConfig != null && officeConfig.enforceGeofence && officeConfig.isConfigured) {
                if (verifiedFix == null) {
                    return Result.failure(
                        IllegalStateException(
                            "GPS verification is required to mark attendance within ${officeConfig.radiusMeters.toInt()} m of ${officeConfig.officeName}."
                        )
                    )
                }
                if (verifiedFix.isMock) {
                    return Result.failure(
                        IllegalStateException("Mock / spoofed GPS detected. Disable mock location apps to mark attendance.")
                    )
                }
                val geofence = evaluateGeofence(verifiedFix.latitude, verifiedFix.longitude, officeConfig)
                if (!geofence.isInside) {
                    return Result.failure(
                        IllegalStateException(
                            "${geofence.message} If you are on a site visit, submit a Regularisation request."
                        )
                    )
                }
                recordedLat = verifiedFix.latitude
                recordedLng = verifiedFix.longitude
                recordedDistance = geofence.distanceMeters
            } else if (verifiedFix != null && !verifiedFix.isMock) {
                recordedLat = verifiedFix.latitude
                recordedLng = verifiedFix.longitude
            }

            val cal = Calendar.getInstance().apply { time = now }
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val minute = cal.get(Calendar.MINUTE)
            val status = if (
                hour > CompanyConstants.SHIFT_START_HOUR ||
                (hour == CompanyConstants.SHIFT_START_HOUR && minute > CompanyConstants.SHIFT_START_MINUTE)
            ) "LATE" else "PRESENT"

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
                "checkInLatitude" to recordedLat,
                "checkInLongitude" to recordedLng,
                "distanceFromOfficeMeters" to recordedDistance,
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

    // --- ATTENDANCE REGULARISATION ---

    fun observeMyRegularisationRequests(userId: String): Flow<List<RegularisationRequest>> = flow {
        val path = "regularisation_requests"
        emitAll(
            db.collection("regularisation_requests")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(RegularisationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeManagedRegularisationRequests(managerUid: String): Flow<List<RegularisationRequest>> = flow {
        val path = "regularisation_requests"
        emitAll(
            db.collection("regularisation_requests")
                .whereEqualTo("reportingManagerId", managerUid)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(RegularisationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(managerUid, OperationType.LIST, path)
        )
    }

    fun observeAllRegularisationRequests(adminUid: String): Flow<List<RegularisationRequest>> = flow {
        val path = "regularisation_requests"
        emitAll(
            db.collection("regularisation_requests")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(RegularisationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun submitRegularisationRequest(
        profile: UserProfile,
        dateKey: String,
        requestedClockIn: String,
        requestedClockOut: String?,
        workLocation: WorkLocation,
        reason: String
    ): Result<Unit> {
        val path = "regularisation_requests"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Session mismatch." }
            require(dateKey.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) { "Invalid date format." }
            require(dateKey <= todayDateKey()) { "Cannot regularise a future date." }
            val cleanIn = requestedClockIn.trim().take(30)
            require(cleanIn.isNotEmpty() && parseDisplayTimeToDate(dateKey, cleanIn) != null) {
                "Enter a valid login time (e.g., 10:00 AM)."
            }
            val cleanOut = requestedClockOut?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
            if (cleanOut != null) {
                require(parseDisplayTimeToDate(dateKey, cleanOut) != null) {
                    "Enter a valid logout time (e.g., 07:00 PM)."
                }
                val hoursCheck = calculateHoursBetweenTimes(dateKey, cleanIn, cleanOut)
                require(hoursCheck > 0.0) { "Logout time must be after login time." }
            }
            val cleanReason = reason.trim()
            require(cleanReason.length in 2..500) { "Please provide a brief reason (2–500 characters)." }

            val mgrId = profile.reportingManagerId?.trim()?.takeIf { it.isNotEmpty() && it != uid }?.take(128)
            val mgrName = if (mgrId != null) profile.reportingManagerName?.trim()?.takeIf { it.isNotEmpty() }?.take(100) else null

            val batch = db.batch()
            val reqRef = db.collection("regularisation_requests").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "employeeName" to profile.fullName.ifBlank { "Team Member" }.take(100),
                "department" to profile.department.ifBlank { "Operations" }.take(80),
                "dateKey" to dateKey,
                "requestedClockIn" to cleanIn,
                "requestedClockOut" to cleanOut,
                "workLocation" to workLocation.name,
                "reason" to cleanReason,
                "reportingManagerId" to mgrId,
                "reportingManagerName" to mgrName,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(reqRef, payload)

            // Always notify HR Admin queue
            val adminNotifRef = db.collection("notifications").document()
            val timeSummary = if (cleanOut != null) "$cleanIn – $cleanOut" else cleanIn
            batch.set(
                adminNotifRef,
                mapOf(
                    "recipientUid" to CompanyConstants.ADMIN_GROUP_RECIPIENT,
                    "targetRole" to "ADMIN",
                    "senderName" to profile.fullName.ifBlank { "Employee" }.take(100),
                    "title" to "Attendance Regularisation Request",
                    "message" to "${profile.fullName} requested regularisation for $dateKey ($timeSummary).".take(500),
                    "category" to "ATTENDANCE",
                    "readState" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Also notify assigned real Reporting Manager directly
            if (mgrId != null && !mgrId.startsWith("pre_")) {
                val mgrNotifRef = db.collection("notifications").document()
                batch.set(
                    mgrNotifRef,
                    mapOf(
                        "recipientUid" to mgrId,
                        "targetRole" to "USER",
                        "senderName" to profile.fullName.ifBlank { "Employee" }.take(100),
                        "title" to "Regularisation Pending Your Approval",
                        "message" to "${profile.fullName} requested attendance regularisation for $dateKey ($timeSummary).".take(500),
                        "category" to "ATTENDANCE",
                        "readState" to "UNREAD",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelRegularisationRequest(requestId: String): Result<Unit> {
        val path = "regularisation_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Invalid request ID." }
            db.collection("regularisation_requests").document(requestId).update(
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

    suspend fun reviewRegularisationRequest(
        request: RegularisationRequest,
        decision: RegularisationStatus,
        comment: String,
        reviewerProfile: UserProfile
    ): Result<Unit> {
        val path = "regularisation_requests/${request.id}"
        return try {
            val reviewerUid = requireUserId()
            require(decision == RegularisationStatus.APPROVED || decision == RegularisationStatus.REJECTED) {
                "Decision must be Approved or Rejected."
            }
            val cleanComment = comment.trim().take(500)
            val reviewerName = reviewerProfile.fullName.ifBlank { "Reporting Manager" }.take(100)
            val statusWord = if (decision == RegularisationStatus.APPROVED) "Approved" else "Declined"
            val commentSuffix = if (cleanComment.isNotEmpty()) " — \"${cleanComment.take(120)}\"" else ""

            suspend fun commitReview(createAttendanceDoc: Boolean) {
                val batch = db.batch()
                val reqRef = db.collection("regularisation_requests").document(request.id)
                val reqUpdates = mutableMapOf<String, Any?>(
                    "status" to decision.name,
                    "managerComment" to cleanComment.takeIf { it.isNotEmpty() },
                    "reviewedBy" to reviewerUid,
                    "reviewedByName" to reviewerName,
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(reqRef, reqUpdates)

                if (decision == RegularisationStatus.APPROVED) {
                    val recordId = "${request.userId}_${request.dateKey.replace("-", "")}"
                    val attRef = db.collection("attendance").document(recordId)
                    val safeNowMs = System.currentTimeMillis() - 60_000L
                    val parsedIn = parseDisplayTimeToDate(request.dateKey, request.requestedClockIn)
                    val clockInValue: Any = if (parsedIn != null && parsedIn.time <= safeNowMs) {
                        Timestamp(parsedIn)
                    } else {
                        FieldValue.serverTimestamp()
                    }
                    val cleanOut = request.requestedClockOut?.trim()?.takeIf { it.isNotEmpty() }
                    val parsedOut = if (cleanOut != null) parseDisplayTimeToDate(request.dateKey, cleanOut) else null
                    val clockOutValue: Any? = if (cleanOut != null) {
                        if (parsedOut != null && parsedOut.time <= safeNowMs) Timestamp(parsedOut) else FieldValue.serverTimestamp()
                    } else null
                    val hoursWorked = calculateHoursBetweenTimes(request.dateKey, request.requestedClockIn, cleanOut)
                    val regNote = "Regularised: ${request.reason.take(160)} (Approved by $reviewerName)".take(300)

                    if (createAttendanceDoc) {
                        val attCreatePayload = mutableMapOf<String, Any?>(
                            "userId" to request.userId,
                            "employeeName" to request.employeeName.ifBlank { "Team Member" }.take(100),
                            "department" to request.department.ifBlank { "Operations" }.take(80),
                            "dateKey" to request.dateKey,
                            "status" to "PRESENT",
                            "workLocation" to request.workLocation,
                            "clockInTime" to clockInValue,
                            "clockInDisplay" to request.requestedClockIn.take(30),
                            "clockOutTime" to clockOutValue,
                            "clockOutDisplay" to cleanOut?.take(30),
                            "hoursWorked" to hoursWorked,
                            "note" to regNote,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(attRef, attCreatePayload)
                    } else {
                        val attUpdatePayload = mutableMapOf<String, Any?>(
                            "status" to "PRESENT",
                            "workLocation" to request.workLocation,
                            "clockInTime" to clockInValue,
                            "clockInDisplay" to request.requestedClockIn.take(30),
                            "clockOutTime" to clockOutValue,
                            "clockOutDisplay" to cleanOut?.take(30),
                            "hoursWorked" to hoursWorked,
                            "note" to regNote,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.update(attRef, attUpdatePayload)
                    }
                }

                val notifRef = db.collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientUid" to request.userId,
                        "targetRole" to "USER",
                        "senderName" to reviewerName,
                        "title" to "Regularisation $statusWord • ${request.dateKey}",
                        "message" to "Your attendance regularisation for ${request.dateKey} was $statusWord$commentSuffix".take(500),
                        "category" to "ATTENDANCE",
                        "readState" to "UNREAD",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            }

            if (decision == RegularisationStatus.APPROVED) {
                try {
                    commitReview(createAttendanceDoc = false)
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        commitReview(createAttendanceDoc = true)
                    } else {
                        throw e
                    }
                }
            } else {
                commitReview(createAttendanceDoc = false)
            }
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

    // --- EMPLOYEE DOCUMENTS (Chunked Base64 in Firestore, zero Storage billing required) ---

    fun observeMyDocuments(userId: String): Flow<List<EmployeeDocument>> = flow {
        val path = "employee_documents"
        emitAll(
            db.collection("employee_documents")
                .whereIn("userId", listOf(userId, CompanyConstants.ALL_EMPLOYEES_DOC_TARGET))
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(EmployeeDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeAllDocuments(adminUid: String): Flow<List<EmployeeDocument>> = flow {
        val path = "employee_documents"
        emitAll(
            db.collection("employee_documents")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(EmployeeDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun uploadEmployeeDocument(
        targetUserId: String,
        targetEmployeeName: String,
        category: DocumentCategory,
        title: String,
        fileName: String,
        mimeType: String,
        rawBytes: ByteArray,
        notes: String?,
        adminProfile: UserProfile
    ): Result<Unit> {
        val path = "employee_documents"
        return try {
            val adminUid = requireUserId()
            val cleanUserId = targetUserId.trim().take(128)
            require(cleanUserId.isNotEmpty()) { "Please select an employee or All Employees." }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Document title is required." }
            require(mimeType in ALLOWED_DOCUMENT_MIME_TYPES) { "Only PDF, JPG, and PNG files are allowed." }
            require(rawBytes.isNotEmpty() && rawBytes.size <= CompanyConstants.MAX_DOCUMENT_BYTES) {
                "File must be between 1 byte and 4 MB."
            }

            val cleanFileName = sanitizeDocumentFileName(fileName, mimeType)
            val chunks = encodeDocumentBytesToChunks(rawBytes)
            require(chunks.size in 1..10) { "File exceeds maximum supported chunk count." }

            val docRef = db.collection("employee_documents").document()
            val cleanRecipientName = targetEmployeeName.trim().ifBlank {
                if (cleanUserId == CompanyConstants.ALL_EMPLOYEES_DOC_TARGET) "All Employees" else "Employee"
            }.take(100)
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            val metadataPayload = mutableMapOf<String, Any?>(
                "userId" to cleanUserId,
                "employeeName" to cleanRecipientName,
                "category" to category.name,
                "title" to cleanTitle,
                "fileName" to cleanFileName,
                "mimeType" to mimeType,
                "sizeBytes" to rawBytes.size.toLong(),
                "chunkCount" to chunks.size.toLong(),
                "uploadedBy" to adminUid,
                "uploadedByName" to adminProfile.fullName.ifBlank { "HR Admin" }.take(100),
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(metadataPayload).await()

            chunks.forEachIndexed { idx, chunkData ->
                docRef.collection("chunks").document("chunk_$idx").set(
                    mapOf(
                        "index" to idx.toLong(),
                        "data" to chunkData
                    )
                ).await()
            }

            if (cleanUserId != CompanyConstants.ALL_EMPLOYEES_DOC_TARGET && !cleanUserId.startsWith("pre_")) {
                val notifCategory = if (category == DocumentCategory.SALARY_SLIP) "PAYSLIP" else "SYSTEM"
                db.collection("notifications").document().set(
                    mapOf(
                        "recipientUid" to cleanUserId,
                        "targetRole" to "USER",
                        "senderName" to adminProfile.fullName.ifBlank { "HR Admin" }.take(100),
                        "title" to "New Document: ${category.label}",
                        "message" to "\"$cleanTitle\" has been uploaded and is ready to download in your app.".take(500),
                        "category" to notifCategory,
                        "readState" to "UNREAD",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun downloadDocumentBytes(docId: String): Result<ByteArray> {
        val path = "employee_documents/$docId/chunks"
        return try {
            requireUserId()
            require(docId.isNotBlank()) { "Invalid document ID." }
            val snap = db.collection("employee_documents")
                .document(docId)
                .collection("chunks")
                .get()
                .await()
            val chunks = snap.documents.mapNotNull { chunkDoc ->
                val idx = chunkDoc.getLong("index")?.toInt()
                val data = chunkDoc.getString("data")
                if (idx != null && !data.isNullOrEmpty()) idx to data else null
            }
            if (chunks.isEmpty()) {
                return Result.failure(IllegalStateException("File content is still syncing or unavailable."))
            }
            Result.success(decodeDocumentChunksToBytes(chunks))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployeeDocument(doc: EmployeeDocument): Result<Unit> {
        val path = "employee_documents/${doc.id}"
        return try {
            requireUserId()
            require(doc.id.isNotBlank()) { "Invalid document ID." }
            val docRef = db.collection("employee_documents").document(doc.id)
            val chunksSnap = docRef.collection("chunks").get().await()
            val batch = db.batch()
            chunksSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(docRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- RESIGNATION REQUESTS (1-Month Mandatory Notice Period Rule) ---

    fun observeMyResignations(userId: String): Flow<List<ResignationRequest>> = flow {
        val path = "resignation_requests"
        emitAll(
            db.collection("resignation_requests")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(ResignationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeAllResignations(adminUid: String): Flow<List<ResignationRequest>> = flow {
        val path = "resignation_requests"
        emitAll(
            db.collection("resignation_requests")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(ResignationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(adminUid, OperationType.LIST, path)
        )
    }

    suspend fun submitResignationRequest(
        profile: UserProfile,
        proposedLastWorkingDay: String,
        reason: String,
        handoverNotes: String?
    ): Result<Unit> {
        val path = "resignation_requests"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Session mismatch." }

            val resignationDate = todayDateKey()
            val minLwd = addOneCalendarMonth(resignationDate)
            val cleanProposed = proposedLastWorkingDay.trim()
            require(isValidDateKey(cleanProposed)) { "Enter a valid last working day (YYYY-MM-DD)." }
            require(isNoticePeriodSatisfied(resignationDate, cleanProposed)) {
                "Mandatory 1-month notice period applies. Earliest last working day is $minLwd."
            }
            val cleanReason = reason.trim()
            require(cleanReason.length in 5..500) { "Please provide a brief reason (5–500 characters)." }
            val cleanHandover = handoverNotes?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val mgrId = profile.reportingManagerId?.trim()?.takeIf { it.isNotEmpty() && it != uid }?.take(128)
            val mgrName = if (mgrId != null) profile.reportingManagerName?.trim()?.takeIf { it.isNotEmpty() }?.take(100) else null

            val batch = db.batch()
            val reqRef = db.collection("resignation_requests").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "employeeName" to profile.fullName.ifBlank { "Team Member" }.take(100),
                "employeeCode" to profile.employeeCode.ifBlank { "SA-EMP" }.take(32),
                "department" to profile.department.ifBlank { "Operations" }.take(80),
                "designation" to profile.designation.ifBlank { "Associate" }.take(80),
                "resignationDate" to resignationDate,
                "minLastWorkingDay" to minLwd,
                "proposedLastWorkingDay" to cleanProposed,
                "reason" to cleanReason,
                "handoverNotes" to cleanHandover,
                "reportingManagerId" to mgrId,
                "reportingManagerName" to mgrName,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(reqRef, payload)

            val adminNotifRef = db.collection("notifications").document()
            batch.set(
                adminNotifRef,
                mapOf(
                    "recipientUid" to CompanyConstants.ADMIN_GROUP_RECIPIENT,
                    "targetRole" to "ADMIN",
                    "senderName" to profile.fullName.ifBlank { "Employee" }.take(100),
                    "title" to "Resignation Submitted",
                    "message" to "${profile.fullName} (${profile.employeeCode}) submitted a resignation. Proposed LWD: $cleanProposed (1-month notice min: $minLwd).".take(500),
                    "category" to "SYSTEM",
                    "readState" to "UNREAD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (mgrId != null && !mgrId.startsWith("pre_")) {
                val mgrNotifRef = db.collection("notifications").document()
                batch.set(
                    mgrNotifRef,
                    mapOf(
                        "recipientUid" to mgrId,
                        "targetRole" to "USER",
                        "senderName" to profile.fullName.ifBlank { "Employee" }.take(100),
                        "title" to "Team Member Resignation Notice",
                        "message" to "${profile.fullName} submitted a resignation with proposed last working day $cleanProposed (1-month notice).".take(500),
                        "category" to "SYSTEM",
                        "readState" to "UNREAD",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun withdrawResignationRequest(requestId: String): Result<Unit> {
        val path = "resignation_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Invalid resignation ID." }
            db.collection("resignation_requests").document(requestId).update(
                mapOf(
                    "status" to "WITHDRAWN",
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

    suspend fun reviewResignationRequest(
        request: ResignationRequest,
        decision: ResignationStatus,
        approvedLastWorkingDay: String?,
        comment: String,
        reviewerProfile: UserProfile
    ): Result<Unit> {
        val path = "resignation_requests/${request.id}"
        return try {
            val adminUid = requireUserId()
            require(decision == ResignationStatus.APPROVED || decision == ResignationStatus.REJECTED) {
                "Decision must be Accepted or Declined."
            }
            val cleanComment = comment.trim().take(500)
            val finalLwd = approvedLastWorkingDay?.trim()?.takeIf { it.isNotEmpty() }
            if (decision == ResignationStatus.APPROVED && finalLwd != null) {
                require(isValidDateKey(finalLwd)) { "Final last working day must be YYYY-MM-DD." }
                require(finalLwd >= request.minLastWorkingDay) {
                    "Last working day must satisfy the 1-month notice period (on or after ${request.minLastWorkingDay})."
                }
            }

            val batch = db.batch()
            val reqRef = db.collection("resignation_requests").document(request.id)
            val updates = mutableMapOf<String, Any?>(
                "status" to decision.name,
                "approvedLastWorkingDay" to if (decision == ResignationStatus.APPROVED) (finalLwd ?: request.proposedLastWorkingDay) else null,
                "managerComment" to cleanComment.takeIf { it.isNotEmpty() },
                "reviewedBy" to adminUid,
                "reviewedByName" to reviewerProfile.fullName.ifBlank { "HR Admin" }.take(100),
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.update(reqRef, updates)

            val notifRef = db.collection("notifications").document()
            val statusWord = if (decision == ResignationStatus.APPROVED) "Accepted" else "Declined"
            val exitInfo = if (decision == ResignationStatus.APPROVED) " Final last working day: ${finalLwd ?: request.proposedLastWorkingDay}." else ""
            val commentSuffix = if (cleanComment.isNotEmpty()) " — \"${cleanComment.take(120)}\"" else ""
            batch.set(
                notifRef,
                mapOf(
                    "recipientUid" to request.userId,
                    "targetRole" to "USER",
                    "senderName" to reviewerProfile.fullName.ifBlank { "HR Admin" }.take(100),
                    "title" to "Resignation $statusWord",
                    "message" to "Your resignation request was $statusWord.$exitInfo$commentSuffix".take(500),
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
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- COMPANY & FESTIVAL HOLIDAYS ---

    fun observeHolidays(userId: String): Flow<List<Holiday>> = flow {
        val path = "holidays"
        emitAll(
            db.collection("holidays")
                .snapshots()
                .map { snapshot ->
                    updateSyncMetadata(snapshot.metadata.hasPendingWrites(), snapshot.metadata.isFromCache)
                    snapshot.toObjects(Holiday::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dateKey }
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun saveHoliday(
        existingHoliday: Holiday?,
        name: String,
        dateKey: String,
        type: HolidayType,
        description: String
    ): Result<Unit> {
        val isNew = existingHoliday == null || existingHoliday.id.isBlank()
        val path = if (isNew) "holidays" else "holidays/${existingHoliday!!.id}"
        return try {
            val adminUid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.length >= 2) { "Holiday name must be at least 2 characters." }
            val cleanDate = dateKey.trim()
            require(isValidDateKey(cleanDate)) { "Select a valid holiday date (YYYY-MM-DD)." }
            val cleanDesc = description.trim().take(300)

            if (isNew) {
                val payload = mutableMapOf<String, Any?>(
                    "name" to cleanName,
                    "dateKey" to cleanDate,
                    "type" to type.name,
                    "description" to cleanDesc.takeIf { it.isNotEmpty() },
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                db.collection("holidays").document().set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any?>(
                    "name" to cleanName,
                    "dateKey" to cleanDate,
                    "type" to type.name,
                    "description" to if (cleanDesc.isNotEmpty()) cleanDesc else FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("holidays").document(existingHoliday!!.id).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHoliday(holidayId: String): Result<Unit> {
        val path = "holidays/$holidayId"
        return try {
            requireUserId()
            require(holidayId.isNotBlank()) { "Invalid holiday ID." }
            db.collection("holidays").document(holidayId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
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
