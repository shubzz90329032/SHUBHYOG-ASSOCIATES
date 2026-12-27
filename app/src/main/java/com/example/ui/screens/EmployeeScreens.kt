package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.CompanyConstants
import com.example.data.EmployeeDocument
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.OfficeLocationConfig
import com.example.data.Payslip
import com.example.data.RegularisationRequest
import com.example.data.RegularisationStatus
import com.example.data.UserProfile
import com.example.data.WorkLocation
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.StatusTone
import com.example.ui.theme.BronzeLight
import com.example.ui.theme.BronzePrimary
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.StatusEmerald
import com.example.util.DeviceLocationFix
import com.example.util.GeofenceCheckResult
import com.example.util.evaluateGeofence
import com.example.util.fetchCurrentDeviceLocation
import com.example.util.formatDistance
import com.example.util.hasPreciseLocationPermission
import com.example.util.isMondayWeeklyOff
import com.example.util.isWithinOfficialHours
import com.example.util.officialHoursStatusMessage
import com.example.util.workingDaysBetweenInclusive
import com.example.util.exportAndSharePayslipPdf
import com.example.util.formatCurrency
import com.example.util.formatHours
import com.example.util.todayDateKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.mutableIntStateOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun EmployeeHomeScreen(
    profile: UserProfile,
    attendance: List<AttendanceRecord>,
    leaves: List<LeaveRequest>,
    payslips: List<Payslip>,
    officeLocation: OfficeLocationConfig? = null,
    isBusy: Boolean,
    onClockIn: (WorkLocation, String, DeviceLocationFix?) -> Unit,
    onClockOut: (AttendanceRecord, String) -> Unit,
    onOpenLeaves: () -> Unit,
    onOpenPayslips: () -> Unit,
    onOpenAttendance: () -> Unit,
    onRequestRegularisation: (String) -> Unit = {},
    onOpenOfficeSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayKey = todayDateKey()
    val todayRecord = attendance.firstOrNull { it.dateKey == todayKey }
    val monthPrefix = todayKey.take(7)
    val monthPresentCount = attendance.count {
        it.dateKey.startsWith(monthPrefix) && it.status != "ABSENT"
    }
    val monthHours = attendance
        .filter { it.dateKey.startsWith(monthPrefix) }
        .sumOf { it.hoursWorked }
    val pendingLeaves = leaves.count { it.parsedStatus == LeaveStatus.PENDING }

    var liveClock by remember { mutableStateOf("") }
    var liveDate by remember { mutableStateOf("") }
    var selectedLocation by remember { mutableStateOf(WorkLocation.HEAD_OFFICE) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteText by remember { mutableStateOf("") }
    var pendingClockAction by remember { mutableStateOf<String?>(null) }

    val geofenceActive = officeLocation != null && officeLocation.isConfigured && officeLocation.enforceGeofence
    var isCheckingGps by remember { mutableStateOf(false) }
    var lastGpsFix by remember { mutableStateOf<DeviceLocationFix?>(null) }
    var geofenceCheck by remember { mutableStateOf<GeofenceCheckResult?>(null) }
    var gpsError by remember { mutableStateOf<String?>(null) }
    var openDialogAfterGps by remember { mutableStateOf(false) }

    fun verifyOfficeLocation(openClockInIfInside: Boolean) {
        val cfg = officeLocation ?: return
        if (!cfg.isConfigured) return
        scope.launch {
            isCheckingGps = true
            gpsError = null
            val res = fetchCurrentDeviceLocation(context)
            res.onSuccess { fix ->
                lastGpsFix = fix
                val eval = evaluateGeofence(fix.latitude, fix.longitude, cfg)
                geofenceCheck = eval
                if (openClockInIfInside) {
                    if (eval.isInside || !cfg.enforceGeofence) {
                        noteText = todayRecord?.note.orEmpty()
                        pendingClockAction = "IN"
                        showNoteDialog = true
                    } else {
                        gpsError = eval.message
                    }
                }
            }.onFailure { e ->
                geofenceCheck = null
                lastGpsFix = null
                gpsError = e.message ?: "Unable to verify your location."
            }
            isCheckingGps = false
            openDialogAfterGps = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val fineGranted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (fineGranted) {
            verifyOfficeLocation(openClockInIfInside = openDialogAfterGps)
        } else {
            openDialogAfterGps = false
            gpsError = "Allow Precise Location to verify you are inside the ${officeLocation?.radiusMeters?.toInt() ?: 200} m office circle."
        }
    }

    LaunchedEffect(officeLocation?.latitude, officeLocation?.longitude, officeLocation?.radiusMeters, officeLocation?.enforceGeofence) {
        if (geofenceActive && todayRecord == null && hasPreciseLocationPermission(context)) {
            verifyOfficeLocation(openClockInIfInside = false)
        }
    }

    LaunchedEffect(Unit) {
        val tFmt = SimpleDateFormat("hh:mm:ss a", Locale.US)
        val dFmt = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.US)
        while (true) {
            val now = Date()
            liveClock = tFmt.format(now)
            liveDate = dFmt.format(now)
            delay(1000L)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Welcome back, ${profile.fullName.substringBefore(" ")}",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${profile.designation} • ${profile.department} • ${profile.employeeCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Hero Clock-In / Clock-Out Card
        item {
            val isClockedIn = todayRecord != null && todayRecord.clockOutTime == null
            val shiftCompleted = todayRecord != null && todayRecord.clockOutTime != null
            val isWeeklyOffToday = remember(liveDate) { isMondayWeeklyOff() }
            val withinOfficialHours = remember(liveClock) { isWithinOfficialHours() }
            val hoursHint = remember(liveClock) { officialHoursStatusMessage() }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.dp, BronzePrimary.copy(alpha = 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(NavyDeep, NavyElevated)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = liveDate,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BronzeLight
                                )
                                Text(
                                    text = liveClock,
                                    style = MaterialTheme.typography.displayMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Shift: ${CompanyConstants.SHIFT_HOURS_LABEL} • Off: ${CompanyConstants.WEEKLY_OFF_LABEL}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                            StatusChip(
                                text = when {
                                    isClockedIn -> "CLOCKED IN"
                                    shiftCompleted -> "SHIFT DONE"
                                    isWeeklyOffToday -> "WEEKLY OFF"
                                    else -> "NOT STARTED"
                                },
                                tone = when {
                                    isClockedIn -> StatusTone.EMERALD
                                    shiftCompleted -> StatusTone.BRONZE
                                    isWeeklyOffToday -> StatusTone.BRONZE
                                    else -> StatusTone.SLATE
                                }
                            )
                        }

                        if (isWeeklyOffToday && !isClockedIn && !shiftCompleted) {
                            Text(
                                text = "Monday is the official weekly off. Clock in only if you are on scheduled duty.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BronzeLight
                            )
                        }
                        if (!isClockedIn && !shiftCompleted && !withinOfficialHours) {
                            Text(
                                text = hoursHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFFD6A5)
                            )
                        }

                        // Office 200m Geofence status strip
                        if (!isClockedIn && !shiftCompleted) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        !geofenceActive -> Color.White.copy(alpha = 0.16f)
                                        geofenceCheck?.isInside == true -> Color(0xFF66D19E).copy(alpha = 0.55f)
                                        geofenceCheck?.isInside == false || gpsError != null -> Color(0xFFFFB4A2).copy(alpha = 0.55f)
                                        else -> BronzeLight.copy(alpha = 0.35f)
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (isCheckingGps) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = BronzeLight
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.MyLocation,
                                            contentDescription = "Office location check",
                                            tint = when {
                                                !geofenceActive -> BronzeLight
                                                geofenceCheck?.isInside == true -> Color(0xFF66D19E)
                                                geofenceCheck?.isInside == false || gpsError != null -> Color(0xFFFFB4A2)
                                                else -> BronzeLight
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = when {
                                                officeLocation == null || !officeLocation.isConfigured ->
                                                    "Office 200 m Circle Not Set"
                                                !officeLocation.enforceGeofence ->
                                                    "${officeLocation.officeName} (Geofence Paused)"
                                                isCheckingGps ->
                                                    "Checking GPS for ${officeLocation.radiusMeters.toInt()} m circle…"
                                                geofenceCheck?.isInside == true ->
                                                    "Inside Office Circle (${formatDistance(geofenceCheck!!.distanceMeters)} / ${officeLocation.radiusMeters.toInt()} m)"
                                                geofenceCheck?.isInside == false ->
                                                    "Outside Circle (${formatDistance(geofenceCheck!!.distanceMeters)} / ${officeLocation.radiusMeters.toInt()} m)"
                                                else ->
                                                    "Restricted to ${officeLocation.radiusMeters.toInt()} m around ${officeLocation.officeName}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                        val subText = when {
                                            gpsError != null -> gpsError
                                            officeLocation != null && officeLocation.isConfigured && officeLocation.officeAddress.isNotBlank() ->
                                                officeLocation.officeAddress
                                            officeLocation == null || !officeLocation.isConfigured ->
                                                "Ask HR Admin to save the office address."
                                            else -> null
                                        }
                                        if (!subText.isNullOrBlank()) {
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (gpsError != null) Color(0xFFFFD6A5) else Color.White.copy(alpha = 0.72f),
                                                maxLines = 2
                                            )
                                        }
                                    }
                                    if (geofenceActive) {
                                        TextButton(
                                            enabled = !isCheckingGps,
                                            onClick = {
                                                if (hasPreciseLocationPermission(context)) {
                                                    verifyOfficeLocation(openClockInIfInside = false)
                                                } else {
                                                    openDialogAfterGps = false
                                                    locationPermissionLauncher.launch(
                                                        arrayOf(
                                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                                        )
                                                    )
                                                }
                                            },
                                            modifier = Modifier.testTag("refresh_gps_button")
                                        ) {
                                            Text(
                                                text = if (hasPreciseLocationPermission(context)) "Check" else "Allow",
                                                color = BronzeLight,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else if (onOpenOfficeSettings != null) {
                                        TextButton(
                                            onClick = onOpenOfficeSettings,
                                            modifier = Modifier.testTag("home_setup_office_button")
                                        ) {
                                            Text("Set", color = BronzeLight, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        if (!isClockedIn && !shiftCompleted) {
                            Text(
                                text = "Select Work Mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WorkLocation.entries) { loc ->
                                    FilterChip(
                                        selected = selectedLocation == loc,
                                        onClick = { selectedLocation = loc },
                                        label = {
                                            Text(
                                                text = loc.label,
                                                color = if (selectedLocation == loc) NavyDeep else Color.White
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.LocationOn,
                                                contentDescription = null,
                                                tint = if (selectedLocation == loc) NavyDeep else BronzeLight,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BronzeLight,
                                            containerColor = Color.White.copy(alpha = 0.1f)
                                        )
                                    )
                                }
                            }
                        } else if (todayRecord != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.10f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = "CHECK IN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                        Text(
                                            text = todayRecord.clockInDisplay,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "LOCATION",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                        Text(
                                            text = todayRecord.parsedLocation.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = BronzeLight
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "CHECK OUT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                        Text(
                                            text = todayRecord.clockOutDisplay ?: "--:--",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        if (!shiftCompleted) {
                            val clockActionAllowed = isClockedIn || withinOfficialHours
                            Button(
                                onClick = {
                                    if (isClockedIn) {
                                        noteText = todayRecord?.note.orEmpty()
                                        pendingClockAction = "OUT"
                                        showNoteDialog = true
                                    } else if (geofenceActive) {
                                        if (!hasPreciseLocationPermission(context)) {
                                            openDialogAfterGps = true
                                            locationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        } else {
                                            verifyOfficeLocation(openClockInIfInside = true)
                                        }
                                    } else {
                                        noteText = todayRecord?.note.orEmpty()
                                        pendingClockAction = "IN"
                                        showNoteDialog = true
                                    }
                                },
                                enabled = !isBusy && !isCheckingGps && clockActionAllowed,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag(if (isClockedIn) "clock_out_button" else "clock_in_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isClockedIn) Color(0xFFE07A5F) else BronzePrimary,
                                    contentColor = Color.White,
                                    disabledContainerColor = Color.White.copy(alpha = 0.16f),
                                    disabledContentColor = Color.White.copy(alpha = 0.6f)
                                )
                            ) {
                                Icon(
                                    imageVector = if (isClockedIn) Icons.Rounded.Logout else Icons.Rounded.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        isClockedIn -> "Mark Logout (Clock Out)"
                                        isCheckingGps -> "Verifying Office Location…"
                                        withinOfficialHours && geofenceActive -> "Verify GPS & Mark Login"
                                        withinOfficialHours -> "Mark Login (Clock In)"
                                        else -> "Login Closed (${CompanyConstants.SHIFT_HOURS_LABEL})"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (!isClockedIn && (!withinOfficialHours || geofenceCheck?.isInside == false || gpsError != null)) {
                                OutlinedButton(
                                    onClick = { onRequestRegularisation(todayKey) },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("home_request_regularisation_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, BronzeLight)
                                ) {
                                    Text(
                                        text = if (geofenceCheck?.isInside == false) {
                                            "Away on Site? Request Regularisation"
                                        } else {
                                            "Missed Login? Request Regularisation"
                                        },
                                        color = BronzeLight,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Today's shift completed (${formatHours(todayRecord?.hoursWorked ?: 0.0)} logged).",
                                style = MaterialTheme.typography.bodySmall,
                                color = BronzeLight
                            )
                        }
                    }
                }
            }
        }

        // KPI Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiMetricCard(
                    title = "Days Present",
                    value = "$monthPresentCount",
                    subtitle = "This month",
                    icon = Icons.Outlined.EventAvailable,
                    accentColor = StatusEmerald,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Hours Logged",
                    value = String.format(Locale.US, "%.1f", monthHours),
                    subtitle = "Total shift hrs",
                    icon = Icons.Outlined.Timer,
                    accentColor = BronzePrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KpiMetricCard(
                    title = "Annual Leave",
                    value = "${profile.annualLeaveBalance}",
                    subtitle = "${profile.sickLeaveBalance} sick left",
                    icon = Icons.Outlined.CalendarToday,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Pending Requests",
                    value = "$pendingLeaves",
                    subtitle = "Awaiting manager",
                    icon = Icons.Outlined.EventBusy,
                    accentColor = Color(0xFF9E6211),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick shortcuts
        item {
            SectionHeader(title = "Quick Access")
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenLeaves,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Request Leave", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenPayslips,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Payslips (${payslips.size})", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { onRequestRegularisation(todayKey) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Request Attendance Regularisation", maxLines = 1)
                }
            }
        }

        // Recent attendance preview
        item {
            SectionHeader(
                title = "Recent Attendance",
                trailing = {
                    TextButton(onClick = onOpenAttendance) { Text("View all") }
                }
            )
        }
        if (attendance.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.Schedule,
                    title = "No attendance logs yet",
                    message = "Tap Clock In above to record your first shift. Works even when you're offline on a site visit."
                )
            }
        } else {
            items(attendance.take(4), key = { it.id.ifBlank { it.dateKey } }) { rec ->
                AttendanceRecordCard(rec)
            }
        }
    }

    if (showNoteDialog && pendingClockAction != null) {
        val isClockInAction = pendingClockAction == "IN"
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text(if (isClockInAction) "Clock In Confirmation" else "Clock Out Confirmation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isClockInAction) {
                            val dist = geofenceCheck?.distanceMeters
                            if (geofenceActive && dist != null) {
                                "Verified ${formatDistance(dist)} from ${officeLocation?.officeName ?: "office"}. Marking login (${selectedLocation.label})."
                            } else {
                                "Marking login from ${selectedLocation.label}."
                            }
                        } else {
                            "Ending today's shift and calculating hours worked."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it.take(300) },
                        label = { Text("Optional Note (e.g., Site name)") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNoteDialog = false
                        if (isClockInAction) {
                            onClockIn(selectedLocation, noteText, lastGpsFix)
                        } else if (todayRecord != null) {
                            onClockOut(todayRecord, noteText)
                        }
                    },
                    modifier = Modifier.testTag("confirm_clock_action")
                ) {
                    Text(if (isClockInAction) "Confirm Login" else "Confirm Logout")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AttendanceRecordsScreen(
    records: List<AttendanceRecord>,
    showEmployeeName: Boolean = false,
    myRegularisations: List<RegularisationRequest> = emptyList(),
    managedRegularisations: List<RegularisationRequest> = emptyList(),
    showRegularisationTabs: Boolean = false,
    isBusy: Boolean = false,
    onRequestRegularisation: (String) -> Unit = {},
    onCancelRegularisation: (String) -> Unit = {},
    onReviewRegularisation: (RegularisationRequest, RegularisationStatus, String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var filterStatus by remember { mutableStateOf<AttendanceStatus?>(null) }
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var activeRegReview by remember { mutableStateOf<Pair<RegularisationRequest, RegularisationStatus>?>(null) }

    val filtered = remember(records, filterStatus) {
        if (filterStatus == null) records else records.filter { it.parsedStatus == filterStatus }
    }
    val hasManagedTab = showRegularisationTabs && managedRegularisations.isNotEmpty()
    val pendingManagedCount = managedRegularisations.count { it.parsedStatus == RegularisationStatus.PENDING }

    Column(modifier = modifier.fillMaxSize()) {
        if (showRegularisationTabs) {
            SecondaryTabRow(selectedTabIndex = selectedSubTab.coerceIn(0, if (hasManagedTab) 2 else 1)) {
                Tab(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    text = { Text("Logs (${records.size})") }
                )
                Tab(
                    selected = selectedSubTab == 1,
                    onClick = { selectedSubTab = 1 },
                    text = { Text("Regularise (${myRegularisations.size})") }
                )
                if (hasManagedTab) {
                    Tab(
                        selected = selectedSubTab == 2,
                        onClick = { selectedSubTab = 2 },
                        text = {
                            Text(
                                if (pendingManagedCount > 0) "Team ($pendingManagedCount)" else "Team"
                            )
                        }
                    )
                }
            }
        }

        when {
            showRegularisationTabs && selectedSubTab == 1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Button(
                            onClick = { onRequestRegularisation(todayDateKey()) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("attendance_request_regularisation_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Request Regularisation")
                        }
                    }
                    if (myRegularisations.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Schedule,
                                title = "No regularisation requests",
                                message = "Missed logging in during official hours (${CompanyConstants.SHIFT_HOURS_LABEL})? Submit a request for your reporting manager to approve."
                            )
                        }
                    } else {
                        items(myRegularisations, key = { it.id.ifBlank { it.dateKey + it.requestedClockIn } }) { req ->
                            RegularisationRequestCard(
                                request = req,
                                canCancel = req.parsedStatus == RegularisationStatus.PENDING && req.id.isNotBlank(),
                                onCancel = { onCancelRegularisation(req.id) }
                            )
                        }
                    }
                }
            }
            showRegularisationTabs && hasManagedTab && selectedSubTab == 2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Team Regularisation Approvals",
                            subtitle = "$pendingManagedCount pending your review"
                        )
                    }
                    items(managedRegularisations, key = { it.id.ifBlank { it.userId + it.dateKey } }) { req ->
                        RegularisationRequestCard(
                            request = req,
                            showEmployeeName = true,
                            reviewerActions = {
                                if (req.parsedStatus == RegularisationStatus.PENDING) {
                                    RegularisationApproveDeclineRow(
                                        isBusy = isBusy,
                                        onDecline = { activeRegReview = req to RegularisationStatus.REJECTED },
                                        onApprove = { activeRegReview = req to RegularisationStatus.APPROVED }
                                    )
                                }
                            }
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Attendance Records",
                            subtitle = "${records.size} total shift logs synced"
                        )
                    }
                    if (showRegularisationTabs) {
                        item {
                            OutlinedButton(
                                onClick = { onRequestRegularisation(todayDateKey()) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Missed Login? Request Regularisation")
                            }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = filterStatus == null,
                                    onClick = { filterStatus = null },
                                    label = { Text("All (${records.size})") }
                                )
                            }
                            items(AttendanceStatus.entries) { status ->
                                FilterChip(
                                    selected = filterStatus == status,
                                    onClick = { filterStatus = if (filterStatus == status) null else status },
                                    label = { Text(status.label) }
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Schedule,
                                title = "No matching records",
                                message = "Your daily login and logout timestamps appear here in real time."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id.ifBlank { "${it.userId}_${it.dateKey}" } }) { rec ->
                            AttendanceRecordCard(rec, showEmployeeName = showEmployeeName)
                        }
                    }
                }
            }
        }
    }

    activeRegReview?.let { (req, decision) ->
        RegularisationReviewDialog(
            request = req,
            decision = decision,
            isBusy = isBusy,
            onDismiss = { activeRegReview = null },
            onConfirm = { comment ->
                activeRegReview = null
                onReviewRegularisation(req, decision, comment)
            }
        )
    }
}

@Composable
fun AttendanceRecordCard(
    record: AttendanceRecord,
    showEmployeeName: Boolean = false
) {
    val tone = when (record.parsedStatus) {
        AttendanceStatus.PRESENT -> StatusTone.EMERALD
        AttendanceStatus.LATE, AttendanceStatus.HALF_DAY -> StatusTone.AMBER
        AttendanceStatus.ABSENT -> StatusTone.CRIMSON
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showEmployeeName) record.employeeName else record.dateKey,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (showEmployeeName) {
                            "${record.dateKey} • ${record.department} • ${record.parsedLocation.label}"
                        } else {
                            record.parsedLocation.label
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusChip(text = record.parsedStatus.label.uppercase(Locale.US), tone = tone)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniInfoColumn("IN", record.clockInDisplay)
                MiniInfoColumn("OUT", record.clockOutDisplay ?: "Active")
                MiniInfoColumn(
                    "HOURS",
                    if (record.hoursWorked > 0) formatHours(record.hoursWorked) else "In progress"
                )
            }
            if (record.distanceFromOfficeMeters != null) {
                Text(
                    text = "GPS verified • ${formatDistance(record.distanceFromOfficeMeters)} from office",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusEmerald
                )
            }
            if (!record.note.isNullOrBlank()) {
                Text(
                    text = "Note: ${record.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MiniInfoColumn(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveRequestsScreen(
    profile: UserProfile,
    requests: List<LeaveRequest>,
    isBusy: Boolean,
    onSubmit: (LeaveType, String, String, Long, String) -> Unit,
    onCancel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("request_leave_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Apply for time off")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    title = "Time Off Requests",
                    subtitle = "Balances update automatically upon manager approval"
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiMetricCard(
                        title = "Annual / Casual",
                        value = "${profile.annualLeaveBalance}d",
                        subtitle = "Available balance",
                        icon = Icons.Outlined.EventAvailable,
                        accentColor = StatusEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Sick Leave",
                        value = "${profile.sickLeaveBalance}d",
                        subtitle = "Available balance",
                        icon = Icons.Outlined.CalendarToday,
                        accentColor = BronzePrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (requests.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.EventBusy,
                        title = "No leave requests yet",
                        message = "Tap + to request annual, casual, sick, or unpaid time off. Managers are notified instantly.",
                        action = {
                            Button(onClick = { showCreateSheet = true }) {
                                Text("Apply for Leave")
                            }
                        }
                    )
                }
            } else {
                items(requests, key = { it.id.ifBlank { it.startDate + it.reason } }) { req ->
                    LeaveRequestCard(
                        request = req,
                        canCancel = req.parsedStatus == LeaveStatus.PENDING && req.id.isNotBlank(),
                        onCancel = { onCancel(req.id) }
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        LeaveRequestFormSheet(
            isBusy = isBusy,
            onDismiss = { showCreateSheet = false },
            onSubmit = { type, start, end, days, reason ->
                onSubmit(type, start, end, days, reason)
                showCreateSheet = false
            }
        )
    }
}

@Composable
fun LeaveRequestCard(
    request: LeaveRequest,
    showEmployeeName: Boolean = false,
    canCancel: Boolean = false,
    onCancel: () -> Unit = {},
    adminActions: (@Composable () -> Unit)? = null
) {
    val tone = when (request.parsedStatus) {
        LeaveStatus.APPROVED -> StatusTone.EMERALD
        LeaveStatus.PENDING -> StatusTone.AMBER
        LeaveStatus.REJECTED -> StatusTone.CRIMSON
        LeaveStatus.CANCELLED -> StatusTone.SLATE
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (showEmployeeName) request.employeeName else request.parsedType.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (showEmployeeName) {
                            "${request.parsedType.label} • ${request.department}"
                        } else {
                            "${request.startDate} to ${request.endDate} (${request.daysCount} day${if (request.daysCount > 1) "s" else ""})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusChip(text = request.parsedStatus.label.uppercase(Locale.US), tone = tone)
            }
            if (showEmployeeName) {
                Text(
                    text = "${request.startDate} → ${request.endDate} (${request.daysCount} day${if (request.daysCount > 1) "s" else ""})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                text = request.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!request.managerComment.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Manager note: ${request.managerComment}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
            }
            if (canCancel) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Outlined.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Withdraw")
                    }
                }
            }
            adminActions?.invoke()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeaveRequestFormSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (LeaveType, String, String, Long, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(LeaveType.ANNUAL) }
    var startDate by remember { mutableStateOf(todayDateKey()) }
    var endDate by remember { mutableStateOf(todayDateKey()) }
    var reason by remember { mutableStateOf("") }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val daysCount = remember(startDate, endDate) { workingDaysBetweenInclusive(startDate, endDate) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(text = "New Time-Off Request", style = MaterialTheme.typography.headlineSmall)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LeaveType.entries) { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { pickingStart = true },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("From: $startDate")
                }
                OutlinedButton(
                    onClick = { pickingEnd = true },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("To: $endDate")
                }
            }

            Text(
                text = if (daysCount == 0L) {
                    "Selected date(s) fall on Monday (Weekly Off) — no leave needed."
                } else {
                    "Duration: $daysCount working day${if (daysCount > 1) "s" else ""} (Mondays excluded • Weekly Off)"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )

            OutlinedTextField(
                value = reason,
                onValueChange = {
                    reason = it.take(500)
                    validationError = null
                },
                label = { Text("Reason for leave") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("leave_reason_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    when {
                        reason.trim().length < 2 -> validationError = "Please enter a brief reason."
                        endDate < startDate -> validationError = "End date cannot be earlier than start date."
                        daysCount == 0L -> validationError = "Monday is the weekly off — select at least one working day (Tue–Sun)."
                        daysCount > 90 -> validationError = "Maximum single leave request is 90 days."
                        else -> onSubmit(selectedType, startDate, endDate, daysCount, reason)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("submit_leave_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Submit for Manager Approval")
            }
        }
    }

    if (pickingStart) {
        DatePickerModal(
            initialDateKey = startDate,
            onDateSelected = {
                startDate = it
                if (endDate < it) endDate = it
                pickingStart = false
            },
            onDismiss = { pickingStart = false }
        )
    }
    if (pickingEnd) {
        DatePickerModal(
            initialDateKey = endDate,
            onDateSelected = {
                endDate = it
                pickingEnd = false
            },
            onDismiss = { pickingEnd = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerModal(
    initialDateKey: String,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = remember(initialDateKey) {
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(initialDateKey)?.time
        } catch (_: Exception) {
            null
        }
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) {
                    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    onDateSelected(fmt.format(Date(millis)))
                } else onDismiss()
            }) { Text("Select") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(state = state)
    }
}

@Composable
fun PayslipsScreen(
    payslips: List<Payslip>,
    modifier: Modifier = Modifier,
    title: String = "My Payslips",
    headerNote: String = "Official Shubhyog Associates monthly salary slips",
    documents: List<EmployeeDocument> = emptyList(),
    showDocumentsTab: Boolean = false,
    isBusy: Boolean = false,
    onDownloadDocument: (EmployeeDocument) -> Unit = {},
    onShareDocument: (EmployeeDocument) -> Unit = {},
    onExportFeedback: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var selectedPayslip by remember { mutableStateOf<Payslip?>(null) }
    var activeSubTab by remember { mutableIntStateOf(0) }

    fun triggerPdfExport(slip: Payslip) {
        val result = exportAndSharePayslipPdf(context, slip)
        result.onSuccess {
            onExportFeedback("Payslip PDF ready to save or share", false)
        }.onFailure { e ->
            onExportFeedback(e.localizedMessage ?: "Failed to generate PDF payslip", true)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (showDocumentsTab) {
            SecondaryTabRow(selectedTabIndex = activeSubTab) {
                Tab(
                    selected = activeSubTab == 0,
                    onClick = { activeSubTab = 0 },
                    text = { Text("Payslips (${payslips.size})") },
                    modifier = Modifier.testTag("employee_tab_payslips")
                )
                Tab(
                    selected = activeSubTab == 1,
                    onClick = { activeSubTab = 1 },
                    text = { Text("Documents (${documents.size})") },
                    modifier = Modifier.testTag("employee_tab_documents")
                )
            }
        }

        if (showDocumentsTab && activeSubTab == 1) {
            DocumentsListContent(
                documents = documents,
                title = "My Documents",
                subtitle = "Salary slips, offer letters, appointment letters & company policies",
                isAdminView = false,
                isBusy = isBusy,
                onDownload = onDownloadDocument,
                onShare = onShareDocument
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(title = title, subtitle = headerNote)
                }
                if (payslips.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.ReceiptLong,
                            title = "No payslips published yet",
                            message = "Once HR publishes your monthly salary slip, you can preview the breakdown and download a branded PDF here."
                        )
                    }
                } else {
                    items(payslips, key = { it.id.ifBlank { it.periodKey } }) { slip ->
                        PayslipCard(
                            payslip = slip,
                            onClick = { selectedPayslip = slip },
                            onDownload = { triggerPdfExport(slip) }
                        )
                    }
                }
            }
        }
    }

    selectedPayslip?.let { slip ->
        AlertDialog(
            onDismissRequest = { selectedPayslip = null },
            title = {
                Column {
                    Text(slip.periodMonth, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${slip.employeeName} • ${slip.employeeCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayslipLineItem("Basic Pay", formatCurrency(slip.basicPay))
                    PayslipLineItem("House Rent Allowance (HRA)", formatCurrency(slip.hra))
                    PayslipLineItem("Special / Site Allowances", formatCurrency(slip.allowances))
                    PayslipLineItem("Deductions (PF / Tax)", "- ${formatCurrency(slip.deductions)}", isNegative = true)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    PayslipLineItem("Net Payable", formatCurrency(slip.netPay), isBold = true)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Attendance: ${slip.daysPresent} present • ${slip.daysAbsent} absent",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!slip.notes.isNullOrBlank()) {
                        Text(
                            text = "Remarks: ${slip.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { triggerPdfExport(slip) }) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download PDF")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedPayslip = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PayslipCard(
    payslip: Payslip,
    onClick: () -> Unit,
    onDownload: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = payslip.periodMonth,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Net: ${formatCurrency(payslip.netPay)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusEmerald,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${payslip.daysPresent}d present • ${payslip.parsedPaymentStatus.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onDownload,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Outlined.Download, contentDescription = "Download PDF", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("PDF")
            }
        }
    }
}

@Composable
private fun PayslipLineItem(
    label: String,
    value: String,
    isBold: Boolean = false,
    isNegative: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (isBold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            style = if (isBold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.SemiBold,
            color = when {
                isNegative -> MaterialTheme.colorScheme.error
                isBold -> StatusEmerald
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}
